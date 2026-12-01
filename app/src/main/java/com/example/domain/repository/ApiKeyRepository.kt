package com.example.domain.repository

import com.example.core.config.ApiConnectionStatus
import com.example.domain.model.GeminiResult
import kotlinx.coroutines.flow.StateFlow

interface ApiKeyRepository {
    val connectionStatus: StateFlow<ApiConnectionStatus>
    val hasApiKey: StateFlow<Boolean>

    suspend fun saveApiKey(rawApiKey: String)
    suspend fun getApiKey(): String?
    suspend fun getMaskedApiKey(): String?
    suspend fun deleteApiKey()
    suspend fun validateApiKey(candidateKey: String? = null, modelId: String): GeminiResult<String>
    fun markConnectionStatus(status: ApiConnectionStatus)
}
