package com.example.data.repository

import com.example.database.MemoryDao
import com.example.database.MemoryEntryEntity
import kotlinx.coroutines.flow.Flow
import java.util.UUID

class MemoryRepository(
    private val memoryDao: MemoryDao
) {
    fun observeMemories(): Flow<List<MemoryEntryEntity>> = memoryDao.observeAll()

    suspend fun getEnabledMemories(): List<MemoryEntryEntity> = memoryDao.getEnabledMemories()

    suspend fun saveMemory(
        category: String,
        title: String,
        content: String,
        existingId: String? = null,
        isEnabled: Boolean = true
    ) {
        val cleanTitle = title.trim().ifBlank { "Memory Note" }
        val cleanContent = content.trim()
        if (cleanContent.isEmpty()) return

        memoryDao.upsert(
            MemoryEntryEntity(
                id = existingId ?: UUID.randomUUID().toString(),
                category = category.trim().ifBlank { "Preference" },
                title = cleanTitle.take(64),
                content = cleanContent.take(500),
                isEnabled = isEnabled,
                updatedAtMillis = System.currentTimeMillis()
            )
        )
    }

    suspend fun toggleMemory(entry: MemoryEntryEntity) {
        memoryDao.upsert(
            entry.copy(
                isEnabled = !entry.isEnabled,
                updatedAtMillis = System.currentTimeMillis()
            )
        )
    }

    suspend fun deleteMemory(id: String) {
        memoryDao.deleteById(id)
    }

    suspend fun clearAllMemories() {
        memoryDao.clearAll()
    }

    /**
     * Builds a bounded prompt block from active Room memories to personalize
     * every Gemini chat and voice interaction.
     */
    suspend fun buildPromptMemoryBlock(maxEntries: Int = 12): String? {
        val active = runCatching { memoryDao.getEnabledMemories() }
            .getOrDefault(emptyList())
            .take(maxEntries)
        if (active.isEmpty()) return null

        val lines = active.joinToString("\n") { mem ->
            "- [${mem.category}] ${mem.title}: ${mem.content}"
        }
        return "Persistent User Memory (respect and recall naturally when relevant):\n$lines"
    }
}
