package com.example.core.di

import android.content.Context
import com.example.core.network.AndroidNetworkConnectivityMonitor
import com.example.core.network.NetworkConnectivityMonitor
import com.example.data.local.AppSettingsDataStore
import com.example.data.local.AttachmentContentResolver
import com.example.data.local.AuthSessionStore
import com.example.data.local.ChatHistoryDataSource
import com.example.data.local.LocalChatHistoryStore
import com.example.data.local.LocalNotesStore
import com.example.data.local.LocalRemindersStore
import com.example.data.local.SecureApiKeyStorage
import com.example.data.remote.GeminiApiService
import com.example.data.remote.GeminiRemoteDataSource
import com.example.data.remote.GeminiResponseParser
import com.example.data.repository.ApiKeyRepositoryImpl
import com.example.data.repository.GeminiRepositoryImpl
import com.example.data.repository.MemoryRepository
import com.example.data.repository.SettingsRepositoryImpl
import com.example.database.AaryoDatabase
import com.example.database.UsageStatsRepository
import com.example.device.DeviceController
import com.example.domain.repository.ApiKeyRepository
import com.example.domain.repository.GeminiRepository
import com.example.domain.repository.SettingsRepository
import com.example.domain.usecase.SendMessageUseCase
import com.example.domain.usecase.ValidateApiKeyUseCase
import com.example.voice.SoundEffectsPlayer
import com.example.voice.SpeechRecognizerController
import com.example.voice.TextToSpeechController
import com.example.voice.VoiceTaskExecutor

/**
 * Clean constructor-injection dependency container assembling Core, Data, Domain,
 * Room Database, Auth, Voice, and Device layers.
 */
interface AppContainer {
    val connectivityMonitor: NetworkConnectivityMonitor
    val settingsRepository: SettingsRepository
    val apiKeyRepository: ApiKeyRepository
    val geminiRepository: GeminiRepository
    val chatHistoryDataSource: ChatHistoryDataSource
    val authSessionStore: AuthSessionStore
    val database: AaryoDatabase
    val usageStatsRepository: UsageStatsRepository
    val memoryRepository: MemoryRepository
    val attachmentContentResolver: AttachmentContentResolver
    val localNotesStore: LocalNotesStore
    val localRemindersStore: LocalRemindersStore
    val deviceController: DeviceController
    val speechRecognizerController: SpeechRecognizerController
    val textToSpeechController: TextToSpeechController
    val soundEffectsPlayer: SoundEffectsPlayer
    val voiceTaskExecutor: VoiceTaskExecutor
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

    override val database: AaryoDatabase by lazy {
        AaryoDatabase.build(appContext)
    }

    override val usageStatsRepository: UsageStatsRepository by lazy {
        UsageStatsRepository(
            usageDao = database.dailyUsageDao(),
            notificationDao = database.notificationDao()
        )
    }

    override val memoryRepository: MemoryRepository by lazy {
        MemoryRepository(database.memoryDao())
    }

    override val attachmentContentResolver: AttachmentContentResolver by lazy {
        AttachmentContentResolver(appContext)
    }

    private val secureApiKeyStorage by lazy { SecureApiKeyStorage(appContext) }
    override val chatHistoryDataSource: ChatHistoryDataSource by lazy {
        LocalChatHistoryStore(appContext, moshi)
    }
    private val appSettingsDataStore by lazy { AppSettingsDataStore(appContext) }

    override val authSessionStore: AuthSessionStore by lazy {
        AuthSessionStore(appContext, moshi)
    }

    override val localNotesStore: LocalNotesStore by lazy {
        LocalNotesStore(appContext, moshi)
    }

    override val localRemindersStore: LocalRemindersStore by lazy {
        LocalRemindersStore(appContext, moshi)
    }

    override val deviceController: DeviceController by lazy {
        DeviceController(appContext)
    }

    override val speechRecognizerController: SpeechRecognizerController by lazy {
        SpeechRecognizerController(appContext)
    }

    override val textToSpeechController: TextToSpeechController by lazy {
        TextToSpeechController(appContext)
    }

    override val soundEffectsPlayer: SoundEffectsPlayer by lazy {
        SoundEffectsPlayer()
    }

    override val voiceTaskExecutor: VoiceTaskExecutor by lazy {
        VoiceTaskExecutor(
            deviceController = deviceController,
            notesStore = localNotesStore,
            remindersStore = localRemindersStore,
            usageStatsRepository = usageStatsRepository
        )
    }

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
            chatDataSource = chatHistoryDataSource,
            apiKeyRepository = apiKeyRepository,
            settingsRepository = settingsRepository,
            usageStatsRepository = usageStatsRepository,
            memoryRepository = memoryRepository,
            authSessionStore = authSessionStore
        )
    }

    override val sendMessageUseCase: SendMessageUseCase by lazy {
        SendMessageUseCase(geminiRepository)
    }

    override val validateApiKeyUseCase: ValidateApiKeyUseCase by lazy {
        ValidateApiKeyUseCase(apiKeyRepository)
    }
}
