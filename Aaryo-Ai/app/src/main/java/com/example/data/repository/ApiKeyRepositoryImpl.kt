package com.example.data.repository

import com.example.core.config.ApiConnectionStatus
import com.example.core.config.AppConfig
import com.example.core.error.AppError
import com.example.data.local.SecureApiKeyStorage
import com.example.data.remote.GeminiRemoteDataSource
import com.example.domain.model.GeminiResult
import com.example.domain.repository.ApiKeyRepository
import com.example.domain.repository.SettingsRepository
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first

class ApiKeyRepositoryImpl(
    private val secureStorage: SecureApiKeyStorage,
    private val remoteDataSource: GeminiRemoteDataSource,
    private val settingsRepository: SettingsRepository
) : ApiKeyRepository {

    private val initialHasKey = secureStorage.hasKeySync()

    private val _hasApiKey = MutableStateFlow(initialHasKey)
    override val hasApiKey: StateFlow<Boolean> = _hasApiKey.asStateFlow()

    private val _connectionStatus = MutableStateFlow(
        if (initialHasKey) ApiConnectionStatus.SAVED_UNVERIFIED else ApiConnectionStatus.NOT_CONFIGURED
    )
    override val connectionStatus: StateFlow<ApiConnectionStatus> = _connectionStatus.asStateFlow()

    override suspend fun saveApiKey(rawApiKey: String) {
        secureStorage.saveKey(rawApiKey)
        _hasApiKey.value = true
        _connectionStatus.value = ApiConnectionStatus.SAVED_UNVERIFIED
    }

    override suspend fun getApiKey(): String? {
        val key = secureStorage.readKey()
        _hasApiKey.value = !key.isNullOrBlank()
        if (key.isNullOrBlank()) {
            _connectionStatus.value = ApiConnectionStatus.NOT_CONFIGURED
        }
        return key
    }

    override suspend fun getMaskedApiKey(): String? {
        val key = secureStorage.readKey() ?: return null
        return SecureApiKeyStorage.maskKey(key)
    }

    override suspend fun deleteApiKey() {
        secureStorage.clearKey()
        _hasApiKey.value = false
        _connectionStatus.value = ApiConnectionStatus.NOT_CONFIGURED
    }

    override suspend fun validateApiKey(candidateKey: String?, modelId: String): GeminiResult<String> {
        val keyToCheck = candidateKey ?: secureStorage.readKey()
        if (keyToCheck.isNullOrBlank()) {
            _connectionStatus.value = ApiConnectionStatus.NOT_CONFIGURED
            return GeminiResult.Failure(AppError.MissingApiKey)
        }

        _connectionStatus.value = ApiConnectionStatus.VALIDATING
        val settings = settingsRepository.userSettings.first()
        val result = remoteDataSource.verifyConnection(
            baseUrl = settings.effectiveBaseUrl,
            apiKey = keyToCheck,
            modelId = modelId
        )

        return when (result) {
            is GeminiResult.Success -> {
                _connectionStatus.value = ApiConnectionStatus.CONNECTED
                val liveModels = result.data
                val cleanSelected = AppConfig.normalizeModelId(modelId)
                val matchingModel = liveModels.firstOrNull { it.id == cleanSelected }
                val activeDisplay = if (matchingModel != null) {
                    matchingModel.displayName
                } else {
                    val best = liveModels.firstOrNull()
                    if (best != null) {
                        settingsRepository.setSelectedModel(best.id)
                        best.displayName
                    } else {
                        cleanSelected
                    }
                }
                GeminiResult.Success(activeDisplay)
            }
            is GeminiResult.Failure -> {
                _connectionStatus.value = when (result.error) {
                    is AppError.InvalidApiKey, is AppError.Unauthorized -> ApiConnectionStatus.INVALID
                    else -> if (_hasApiKey.value) ApiConnectionStatus.SAVED_UNVERIFIED else ApiConnectionStatus.NOT_CONFIGURED
                }
                result
            }
        }
    }

    override fun markConnectionStatus(status: ApiConnectionStatus) {
        _connectionStatus.value = status
    }
}
