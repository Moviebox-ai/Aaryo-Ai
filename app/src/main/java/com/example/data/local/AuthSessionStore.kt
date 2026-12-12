package com.example.data.local

import android.content.Context
import android.util.Base64
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.emptyPreferences
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.example.core.constants.AppConstants
import com.squareup.moshi.JsonClass
import com.squareup.moshi.Moshi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import java.io.IOException
import java.security.MessageDigest
import java.security.SecureRandom
import java.util.UUID
import javax.crypto.SecretKeyFactory
import javax.crypto.spec.PBEKeySpec

private val Context.authDataStore: DataStore<Preferences> by preferencesDataStore(
    name = AppConstants.AUTH_DATASTORE_NAME
)

@JsonClass(generateAdapter = true)
data class UserProfile(
    val id: String = UUID.randomUUID().toString(),
    val displayName: String = "Operator",
    val callSign: String = "Sir",
    val email: String = "",
    val roleTitle: String = "Personal AI Operator",
    val isGuest: Boolean = false,
    val createdAtMillis: Long = System.currentTimeMillis()
)

@JsonClass(generateAdapter = true)
data class LocalAccountRecord(
    val id: String,
    val displayName: String,
    val callSign: String,
    val email: String,
    val roleTitle: String,
    val saltBase64: String,
    val passwordHashBase64: String,
    val createdAtMillis: Long,
    val hashIterations: Int = 12_000
)

@JsonClass(generateAdapter = true)
data class LocalAccountsEnvelope(
    val accounts: List<LocalAccountRecord> = emptyList()
)

data class AuthSessionState(
    val isAuthenticated: Boolean = false,
    val isGuest: Boolean = false,
    val profileCompleted: Boolean = false,
    val currentUser: UserProfile? = null
) {
    val hasActiveAccess: Boolean get() = isAuthenticated || isGuest
}

sealed interface AuthResult {
    data class Success(val profile: UserProfile) : AuthResult
    data class Error(val message: String) : AuthResult
}

/**
 * Local authentication and user profile persistence backed by Jetpack DataStore
 * and PBKDF2WithHmacSHA256 salted credential hashing.
 */
class AuthSessionStore(
    context: Context,
    private val moshi: Moshi
) {
    private val dataStore = context.applicationContext.authDataStore
    private val profileAdapter = moshi.adapter(UserProfile::class.java)
    private val accountsAdapter = moshi.adapter(LocalAccountsEnvelope::class.java)

    val sessionState: Flow<AuthSessionState> = dataStore.data
        .catch { exception ->
            if (exception is IOException) emit(emptyPreferences()) else throw exception
        }
        .map { prefs ->
            val isAuth = prefs[KEY_IS_AUTHENTICATED] ?: false
            val isGuest = prefs[KEY_IS_GUEST] ?: false
            val profileDone = prefs[KEY_PROFILE_COMPLETED] ?: false
            val userJson = prefs[KEY_ACTIVE_PROFILE_JSON]
            val user = userJson?.let { runCatching { profileAdapter.fromJson(it) }.getOrNull() }
            AuthSessionState(
                isAuthenticated = isAuth && user != null,
                isGuest = isGuest && user != null,
                profileCompleted = profileDone,
                currentUser = user
            )
        }

    suspend fun signUp(
        displayName: String,
        email: String,
        password: String
    ): AuthResult {
        val cleanName = displayName.trim()
        val cleanEmail = email.trim().lowercase()
        if (cleanName.length < 2) {
            return AuthResult.Error("Please enter your name (at least 2 characters).")
        }
        if (!isValidEmail(cleanEmail)) {
            return AuthResult.Error("Please enter a valid email address.")
        }
        if (password.length < 6) {
            return AuthResult.Error("Password must be at least 6 characters long.")
        }

        val prefs = dataStore.data.first()
        val envelope = parseAccounts(prefs[KEY_ACCOUNTS_JSON])
        if (envelope.accounts.any { it.email.equals(cleanEmail, ignoreCase = true) }) {
            return AuthResult.Error("An account with this email already exists. Please log in.")
        }

        val salt = ByteArray(16).also { SecureRandom().nextBytes(it) }
        val hash = hashPassword(password, salt, CURRENT_PBKDF2_ITERATIONS)
        val userId = UUID.randomUUID().toString()
        val now = System.currentTimeMillis()

        val record = LocalAccountRecord(
            id = userId,
            displayName = cleanName,
            callSign = cleanName.split(" ").firstOrNull().orEmpty().ifBlank { "Operator" },
            email = cleanEmail,
            roleTitle = "Aaru Operator",
            saltBase64 = Base64.encodeToString(salt, Base64.NO_WRAP),
            passwordHashBase64 = Base64.encodeToString(hash, Base64.NO_WRAP),
            createdAtMillis = now,
            hashIterations = CURRENT_PBKDF2_ITERATIONS
        )
        val profile = UserProfile(
            id = userId,
            displayName = cleanName,
            callSign = record.callSign,
            email = cleanEmail,
            roleTitle = record.roleTitle,
            isGuest = false,
            createdAtMillis = now
        )

        val updatedAccounts = LocalAccountsEnvelope(envelope.accounts + record)
        dataStore.edit { editPrefs ->
            editPrefs[KEY_ACCOUNTS_JSON] = accountsAdapter.toJson(updatedAccounts)
            editPrefs[KEY_ACTIVE_PROFILE_JSON] = profileAdapter.toJson(profile)
            editPrefs[KEY_IS_AUTHENTICATED] = true
            editPrefs[KEY_IS_GUEST] = false
            editPrefs[KEY_PROFILE_COMPLETED] = false
        }
        return AuthResult.Success(profile)
    }

    suspend fun login(email: String, password: String): AuthResult {
        val cleanEmail = email.trim().lowercase()
        if (!isValidEmail(cleanEmail) || password.isBlank()) {
            return AuthResult.Error("Enter both a valid email and password.")
        }

        val prefs = dataStore.data.first()
        val envelope = parseAccounts(prefs[KEY_ACCOUNTS_JSON])
        val record = envelope.accounts.firstOrNull { it.email.equals(cleanEmail, ignoreCase = true) }
            ?: return AuthResult.Error("No local account found for that email. Try Sign Up or Guest Mode.")

        val salt = runCatching { Base64.decode(record.saltBase64, Base64.NO_WRAP) }.getOrNull()
            ?: return AuthResult.Error("Stored credential record is invalid.")
        val expectedHash = runCatching { Base64.decode(record.passwordHashBase64, Base64.NO_WRAP) }.getOrNull()
            ?: return AuthResult.Error("Stored credential record is invalid.")
        val iterations = record.hashIterations.takeIf { it in LEGACY_PBKDF2_ITERATIONS..CURRENT_PBKDF2_ITERATIONS } ?: LEGACY_PBKDF2_ITERATIONS
        val actualHash = hashPassword(password, salt, iterations)

        if (!MessageDigest.isEqual(expectedHash, actualHash)) {
            return AuthResult.Error("Incorrect password. Please check and try again.")
        }

        val profile = UserProfile(
            id = record.id,
            displayName = record.displayName,
            callSign = record.callSign,
            email = record.email,
            roleTitle = record.roleTitle,
            isGuest = false,
            createdAtMillis = record.createdAtMillis
        )
        val upgradedCredential = if (iterations < CURRENT_PBKDF2_ITERATIONS) {
            val newSalt = ByteArray(16).also { SecureRandom().nextBytes(it) }
            record.copy(
                saltBase64 = Base64.encodeToString(newSalt, Base64.NO_WRAP),
                passwordHashBase64 = Base64.encodeToString(
                    hashPassword(password, newSalt, CURRENT_PBKDF2_ITERATIONS),
                    Base64.NO_WRAP
                ),
                hashIterations = CURRENT_PBKDF2_ITERATIONS
            )
        } else null
        dataStore.edit { editPrefs ->
            if (upgradedCredential != null) {
                val currentEnvelope = parseAccounts(editPrefs[KEY_ACCOUNTS_JSON])
                val upgradedAccounts = currentEnvelope.accounts.map { account ->
                    if (account.id == record.id) upgradedCredential else account
                }
                editPrefs[KEY_ACCOUNTS_JSON] = accountsAdapter.toJson(LocalAccountsEnvelope(upgradedAccounts))
            }
            editPrefs[KEY_ACTIVE_PROFILE_JSON] = profileAdapter.toJson(profile)
            editPrefs[KEY_IS_AUTHENTICATED] = true
            editPrefs[KEY_IS_GUEST] = false
            editPrefs[KEY_PROFILE_COMPLETED] = true
        }
        return AuthResult.Success(profile)
    }

    suspend fun enterGuestMode(): UserProfile {
        val guestProfile = UserProfile(
            id = "guest-${UUID.randomUUID().toString().take(8)}",
            displayName = "Guest Operator",
            callSign = "Operator",
            email = "guest@local.aaryo",
            roleTitle = "Guest Access",
            isGuest = true
        )
        dataStore.edit { editPrefs ->
            editPrefs[KEY_ACTIVE_PROFILE_JSON] = profileAdapter.toJson(guestProfile)
            editPrefs[KEY_IS_AUTHENTICATED] = false
            editPrefs[KEY_IS_GUEST] = true
            editPrefs[KEY_PROFILE_COMPLETED] = true
        }
        return guestProfile
    }

    suspend fun updateProfile(
        displayName: String,
        callSign: String,
        roleTitle: String
    ) {
        val cleanName = displayName.trim().ifBlank { "Operator" }
        val cleanCallSign = callSign.trim().ifBlank { cleanName.split(" ").firstOrNull().orEmpty().ifBlank { "Sir" } }
        val cleanRole = roleTitle.trim().ifBlank { "Personal AI Operator" }

        dataStore.edit { prefs ->
            val existing = prefs[KEY_ACTIVE_PROFILE_JSON]?.let {
                runCatching { profileAdapter.fromJson(it) }.getOrNull()
            } ?: UserProfile()
            val updated = existing.copy(
                displayName = cleanName,
                callSign = cleanCallSign,
                roleTitle = cleanRole
            )
            prefs[KEY_ACTIVE_PROFILE_JSON] = profileAdapter.toJson(updated)
            prefs[KEY_PROFILE_COMPLETED] = true

            if (!existing.isGuest && existing.email.isNotBlank()) {
                val envelope = parseAccounts(prefs[KEY_ACCOUNTS_JSON])
                val updatedList = envelope.accounts.map { acc ->
                    if (acc.id == existing.id) {
                        acc.copy(displayName = cleanName, callSign = cleanCallSign, roleTitle = cleanRole)
                    } else {
                        acc
                    }
                }
                prefs[KEY_ACCOUNTS_JSON] = accountsAdapter.toJson(LocalAccountsEnvelope(updatedList))
            }
        }
    }

    suspend fun logout() {
        dataStore.edit { prefs ->
            prefs.remove(KEY_ACTIVE_PROFILE_JSON)
            prefs[KEY_IS_AUTHENTICATED] = false
            prefs[KEY_IS_GUEST] = false
        }
    }

    private fun parseAccounts(json: String?): LocalAccountsEnvelope {
        if (json.isNullOrBlank()) return LocalAccountsEnvelope()
        return runCatching { accountsAdapter.fromJson(json) }.getOrNull() ?: LocalAccountsEnvelope()
    }

    private fun isValidEmail(email: String): Boolean {
        return email.contains("@") && email.contains(".") && !email.contains(" ") && email.length >= 5
    }

    private fun hashPassword(password: String, salt: ByteArray, iterations: Int): ByteArray {
        val passwordChars = password.toCharArray()
        val spec = PBEKeySpec(passwordChars, salt, iterations, HASH_BITS)
        return try {
            SecretKeyFactory.getInstance("PBKDF2WithHmacSHA256").generateSecret(spec).encoded
        } finally {
            spec.clearPassword()
            passwordChars.fill('\u0000')
        }
    }

    private companion object {
        const val LEGACY_PBKDF2_ITERATIONS = 12_000
        const val CURRENT_PBKDF2_ITERATIONS = 600_000
        const val HASH_BITS = 256
        val KEY_IS_AUTHENTICATED = booleanPreferencesKey("is_authenticated")
        val KEY_IS_GUEST = booleanPreferencesKey("is_guest")
        val KEY_PROFILE_COMPLETED = booleanPreferencesKey("profile_completed")
        val KEY_ACTIVE_PROFILE_JSON = stringPreferencesKey("active_profile_json")
        val KEY_ACCOUNTS_JSON = stringPreferencesKey("local_accounts_json")
    }
}
