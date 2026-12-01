package com.example.feature.memory

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.example.data.repository.MemoryRepository
import com.example.database.MemoryEntryEntity
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class MemoryCenterUiState(
    val allMemories: List<MemoryEntryEntity> = emptyList(),
    val selectedCategory: String = "All",
    val searchQuery: String = ""
) {
    val filteredMemories: List<MemoryEntryEntity>
        get() {
            val query = searchQuery.trim().lowercase()
            return allMemories.filter { entry ->
                val matchesCategory = selectedCategory == "All" ||
                    entry.category.equals(selectedCategory, ignoreCase = true)
                val matchesQuery = query.isEmpty() ||
                    entry.title.lowercase().contains(query) ||
                    entry.content.lowercase().contains(query) ||
                    entry.category.lowercase().contains(query)
                matchesCategory && matchesQuery
            }
        }

    val activeCount: Int
        get() = allMemories.count { it.isEnabled }
}

class MemoryCenterViewModel(
    private val memoryRepository: MemoryRepository
) : ViewModel() {

    private val _uiState = MutableStateFlow(MemoryCenterUiState())
    val uiState: StateFlow<MemoryCenterUiState> = _uiState.asStateFlow()

    init {
        viewModelScope.launch {
            memoryRepository.observeMemories().collect { entries ->
                _uiState.update { it.copy(allMemories = entries) }
            }
        }
    }

    fun selectCategory(category: String) {
        _uiState.update { it.copy(selectedCategory = category) }
    }

    fun onSearchQueryChanged(query: String) {
        _uiState.update { it.copy(searchQuery = query) }
    }

    fun saveMemory(
        category: String,
        title: String,
        content: String,
        existingId: String? = null,
        isEnabled: Boolean = true
    ) {
        viewModelScope.launch {
            memoryRepository.saveMemory(
                category = category,
                title = title,
                content = content,
                existingId = existingId,
                isEnabled = isEnabled
            )
        }
    }

    fun toggleMemory(entry: MemoryEntryEntity) {
        viewModelScope.launch {
            memoryRepository.toggleMemory(entry)
        }
    }

    fun deleteMemory(id: String) {
        viewModelScope.launch {
            memoryRepository.deleteMemory(id)
        }
    }

    fun clearAllMemories() {
        viewModelScope.launch {
            memoryRepository.clearAllMemories()
        }
    }

    companion object {
        val CATEGORIES = listOf("All", "Preference", "Work", "Personal", "Project")
        val EDITABLE_CATEGORIES = listOf("Preference", "Work", "Personal", "Project")

        fun provideFactory(
            memoryRepository: MemoryRepository
        ): ViewModelProvider.Factory = object : ViewModelProvider.Factory {
            @Suppress("UNCHECKED_CAST")
            override fun <T : ViewModel> create(modelClass: Class<T>): T {
                return MemoryCenterViewModel(memoryRepository) as T
            }
        }
    }
}
