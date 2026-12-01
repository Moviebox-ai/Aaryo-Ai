package com.example.core.di

import android.content.Context
import com.example.core.network.AndroidNetworkConnectivityMonitor
import com.example.core.network.NetworkConnectivityMonitor
import com.example.data.local.AppSettingsDataStore
import com.example.data.local.ChatDataSource
import com.example.data.local.InMemoryChatDataSource
import com.example.data.local.SecureApiKeyStorage
import com.example.data.remote.GeminiApiService
import com.example.data.remote.GeminiRemoteDataSource
import com.example.data.remote.GeminiResponseParser
import com.example.data.repository.ApiKeyRepositoryImpl
import com.example.data.repository.GeminiRepositoryImpl
import com.example.data.repository.SettingsRepositoryImpl
import com.example.domain.repository.ApiKeyRepository
import com.example.domain.repository.GeminiRepository
import com.example.domain.repository.SettingsRepository
import com.example.domain.usecase.SendMessageUseCase
import com.example.domain.usecase.ValidateApiKeyUseCase

/**
 * Clean constructor-injection dependency container assembling Core, Data, and Domain
 * layers without heavy annotation-processor coupling.
 */
interface AppContainer {
    val connectivityMonitor: NetworkConnectivityMonitor
    val settingsRepository: SettingsRepository
    val apiKeyRepository: ApiKeyRepository
    val geminiRepository: GeminiRepository
    val sendMessageUseCase: SendMessageUseCase
    val validateApiKeyUseCase: ValidateApiKeyUseCase
}

class DefaultAppContainer(context: Context) : AppContainer {
    private val appContext = context.applicationContext

    private val moshi by lazy { NetworkModule.provideMoshi() }
    private val okHttpClient by lazy { NetworkModule.provideOkHttpClient() }
    private val retrofit by lazy { NetworkModule.provideRetrofit(okHttpClient, moshi) }
    private val geminiApiService: GeminiApiService by lazy {
        NetworkModule.provideGeminiApiService(retrofit)
    }

    override val connectivityMonitor: NetworkConnectivityMonitor by lazy {
        AndroidNetworkConnectivityMonitor(appContext)
    }

    private val responseParser by lazy { GeminiResponseParser() }

    private val geminiRemoteDataSource by lazy {
        GeminiRemoteDataSource(
            apiService = geminiApiService,
            responseParser = responseParser,
            connectivityMonitor = connectivityMonitor
        )
    }

    private val secureApiKeyStorage by lazy { SecureApiKeyStorage(appContext) }
    private val chatDataSource: ChatDataSource by lazy { InMemoryChatDataSource() }
    private val appSettingsDataStore by lazy { AppSettingsDataStore(appContext) }

    override val settingsRepository: SettingsRepository by lazy {
        SettingsRepositoryImpl(appSettingsDataStore)
    }

    override val apiKeyRepository: ApiKeyRepository by lazy {
        ApiKeyRepositoryImpl(
            secureStorage = secureApiKeyStorage,
            remoteDataSource = geminiRemoteDataSource,
            settingsRepository = settingsRepository
        )
    }

    override val geminiRepository: GeminiRepository by lazy {
        GeminiRepositoryImpl(
            remoteDataSource = geminiRemoteDataSource,
            chatDataSource = chatDataSource,
            apiKeyRepository = apiKeyRepository,
            settingsRepository = settingsRepository
        )
    }

    override val sendMessageUseCase: SendMessageUseCase by lazy {
        SendMessageUseCase(geminiRepository)
    }

    override val validateApiKeyUseCase: ValidateApiKeyUseCase by lazy {
        ValidateApiKeyUseCase(apiKeyRepository)
    }
}
