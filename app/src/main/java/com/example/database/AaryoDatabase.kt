package com.example.database

import android.content.Context
import androidx.room.Dao
import androidx.room.Database
import androidx.room.Entity
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.PrimaryKey
import androidx.room.Query
import androidx.room.Room
import androidx.room.RoomDatabase
import com.example.core.constants.AppConstants
import kotlinx.coroutines.flow.Flow
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.UUID

@Entity(tableName = "daily_usage")
data class DailyUsageEntity(
    @PrimaryKey val dateKey: String,
    val messagesSent: Int = 0,
    val voiceCommands: Int = 0,
    val agentActions: Int = 0,
    val lastUpdatedMillis: Long = System.currentTimeMillis()
)

@Entity(tableName = "notifications")
data class NotificationEntryEntity(
    @PrimaryKey val id: String = UUID.randomUUID().toString(),
    val title: String,
    val body: String,
    val category: String = "SYSTEM",
    val timestampMillis: Long = System.currentTimeMillis(),
    val isRead: Boolean = false
)

@Entity(tableName = "ai_memories")
data class MemoryEntryEntity(
    @PrimaryKey val id: String = UUID.randomUUID().toString(),
    val category: String = "Preference",
    val title: String,
    val content: String,
    val isEnabled: Boolean = true,
    val updatedAtMillis: Long = System.currentTimeMillis()
)

@Dao
interface DailyUsageDao {
    @Query("SELECT * FROM daily_usage WHERE dateKey = :dateKey LIMIT 1")
    fun observeDay(dateKey: String): Flow<DailyUsageEntity?>

    @Query("SELECT * FROM daily_usage WHERE dateKey = :dateKey LIMIT 1")
    suspend fun getDay(dateKey: String): DailyUsageEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(entity: DailyUsageEntity)

    @Query("DELETE FROM daily_usage")
    suspend fun clearAll()
}

@Dao
interface NotificationDao {
    @Query("SELECT * FROM notifications ORDER BY timestampMillis DESC LIMIT 30")
    fun observeRecent(): Flow<List<NotificationEntryEntity>>

    @Query("SELECT COUNT(*) FROM notifications WHERE isRead = 0")
    fun observeUnreadCount(): Flow<Int>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(entry: NotificationEntryEntity)

    @Query("UPDATE notifications SET isRead = 1")
    suspend fun markAllRead()

    @Query("DELETE FROM notifications")
    suspend fun clearAll()
}

@Dao
interface MemoryDao {
    @Query("SELECT * FROM ai_memories ORDER BY updatedAtMillis DESC")
    fun observeAll(): Flow<List<MemoryEntryEntity>>

    @Query("SELECT * FROM ai_memories WHERE isEnabled = 1 ORDER BY updatedAtMillis DESC")
    suspend fun getEnabledMemories(): List<MemoryEntryEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(entry: MemoryEntryEntity)

    @Query("DELETE FROM ai_memories WHERE id = :id")
    suspend fun deleteById(id: String)

    @Query("DELETE FROM ai_memories")
    suspend fun clearAll()
}

@Database(
    entities = [
        DailyUsageEntity::class,
        NotificationEntryEntity::class,
        MemoryEntryEntity::class
    ],
    version = 1,
    exportSchema = false
)
abstract class AaryoDatabase : RoomDatabase() {
    abstract fun dailyUsageDao(): DailyUsageDao
    abstract fun notificationDao(): NotificationDao
    abstract fun memoryDao(): MemoryDao

    companion object {
        fun todayKey(): String =
            SimpleDateFormat("yyyy-MM-dd", Locale.US).format(Date())

        fun build(context: Context): AaryoDatabase {
            return Room.databaseBuilder(
                context.applicationContext,
                AaryoDatabase::class.java,
                AppConstants.ROOM_DATABASE_NAME
            ).fallbackToDestructiveMigration(dropAllTables = true).build()
        }
    }
}

class UsageStatsRepository(
    private val usageDao: DailyUsageDao,
    private val notificationDao: NotificationDao
) {
    fun observeTodayUsage(): Flow<DailyUsageEntity?> =
        usageDao.observeDay(AaryoDatabase.todayKey())

    fun observeNotifications(): Flow<List<NotificationEntryEntity>> =
        notificationDao.observeRecent()

    fun observeUnreadCount(): Flow<Int> =
        notificationDao.observeUnreadCount()

    suspend fun recordMessageSent() {
        val key = AaryoDatabase.todayKey()
        val existing = usageDao.getDay(key) ?: DailyUsageEntity(dateKey = key)
        usageDao.upsert(
            existing.copy(
                messagesSent = existing.messagesSent + 1,
                lastUpdatedMillis = System.currentTimeMillis()
            )
        )
    }

    suspend fun recordVoiceCommand() {
        val key = AaryoDatabase.todayKey()
        val existing = usageDao.getDay(key) ?: DailyUsageEntity(dateKey = key)
        usageDao.upsert(
            existing.copy(
                voiceCommands = existing.voiceCommands + 1,
                lastUpdatedMillis = System.currentTimeMillis()
            )
        )
    }

    suspend fun recordAgentAction() {
        val key = AaryoDatabase.todayKey()
        val existing = usageDao.getDay(key) ?: DailyUsageEntity(dateKey = key)
        usageDao.upsert(
            existing.copy(
                agentActions = existing.agentActions + 1,
                lastUpdatedMillis = System.currentTimeMillis()
            )
        )
    }

    suspend fun addNotification(title: String, body: String, category: String = "SYSTEM") {
        notificationDao.insert(
            NotificationEntryEntity(
                title = title,
                body = body,
                category = category
            )
        )
    }

    suspend fun markAllNotificationsRead() {
        notificationDao.markAllRead()
    }
}
