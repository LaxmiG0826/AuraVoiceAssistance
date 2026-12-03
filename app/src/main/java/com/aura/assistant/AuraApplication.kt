package com.aura.assistant

import android.app.Application
import com.aura.assistant.actions.ActionExecutorRegistry
import com.aura.assistant.actions.AppLauncherResolver
import com.aura.assistant.actions.ContactResolver
import com.aura.assistant.actions.WebhookSmartHomeGateway
import com.aura.assistant.actions.handlers.AdjustVolumeHandler
import com.aura.assistant.actions.handlers.CalculateHandler
import com.aura.assistant.actions.handlers.CallContactHandler
import com.aura.assistant.actions.handlers.CreateCalendarEventHandler
import com.aura.assistant.actions.handlers.CreateReminderHandler
import com.aura.assistant.actions.handlers.GetDateHandler
import com.aura.assistant.actions.handlers.GetTimeHandler
import com.aura.assistant.actions.handlers.MediaControlHandler
import com.aura.assistant.actions.handlers.NavigateHandler
import com.aura.assistant.actions.handlers.OpenAppHandler
import com.aura.assistant.actions.handlers.OpenCameraHandler
import com.aura.assistant.actions.handlers.OpenSettingsHandler
import com.aura.assistant.actions.handlers.ReadNotificationsHandler
import com.aura.assistant.actions.handlers.SearchContactsHandler
import com.aura.assistant.actions.handlers.SendSmsHandler
import com.aura.assistant.actions.handlers.SetAlarmHandler
import com.aura.assistant.actions.handlers.SetTimerHandler
import com.aura.assistant.actions.handlers.SmartHomeActionHandler
import com.aura.assistant.actions.handlers.StopCancelHandler
import com.aura.assistant.actions.handlers.WebSearchHandler
import com.aura.assistant.ai.AIService
import com.aura.assistant.ai.ConversationContextManager
import com.aura.assistant.ai.HybridAIEngine
import com.aura.assistant.ai.OfflineNaturalLanguageEngine
import com.aura.assistant.ai.RemoteAIService
import com.aura.assistant.data.local.AuraDatabase
import com.aura.assistant.data.preferences.SettingsDataStore
import com.aura.assistant.data.repository.ConversationRepositoryImpl
import com.aura.assistant.data.repository.SettingsRepositoryImpl
import com.aura.assistant.domain.repository.ConversationRepository
import com.aura.assistant.domain.repository.SettingsRepository
import com.aura.assistant.util.NetworkConnectivityObserver
import com.aura.assistant.voice.SpeechToTextManager
import com.aura.assistant.voice.TextToSpeechManager

class AppContainer(application: Application) {
    val database: AuraDatabase = AuraDatabase.getInstance(application)
    val settingsDataStore = SettingsDataStore(application)
    val settingsRepository: SettingsRepository = SettingsRepositoryImpl(settingsDataStore)
    val conversationRepository: ConversationRepository =
        ConversationRepositoryImpl(database.conversationDao())

    val connectivityObserver = NetworkConnectivityObserver(application)
    val speechToTextManager = SpeechToTextManager(application)
    val textToSpeechManager = TextToSpeechManager(application)

    val contextManager = ConversationContextManager()
    val offlineEngine = OfflineNaturalLanguageEngine()
    val remoteAIService = RemoteAIService(settingsRepository, contextManager)
    val aiService: AIService = HybridAIEngine(
        offlineEngine = offlineEngine,
        remoteService = remoteAIService,
        contextManager = contextManager,
        connectivityObserver = connectivityObserver
    )

    private val contactResolver = ContactResolver(application)
    private val appLauncherResolver = AppLauncherResolver(application)
    private val smartHomeGateway = WebhookSmartHomeGateway(settingsRepository)

    val actionRegistry = ActionExecutorRegistry(
        listOf(
            CallContactHandler(application, contactResolver, settingsRepository),
            SendSmsHandler(application, contactResolver, settingsRepository),
            SearchContactsHandler(application, contactResolver),
            ReadNotificationsHandler(),
            SetAlarmHandler(application),
            SetTimerHandler(application),
            CreateReminderHandler(application, database.reminderDao()),
            CreateCalendarEventHandler(application),
            GetTimeHandler(),
            GetDateHandler(),
            OpenAppHandler(application, appLauncherResolver),
            OpenCameraHandler(application),
            MediaControlHandler(application),
            AdjustVolumeHandler(application),
            OpenSettingsHandler(application),
            WebSearchHandler(application),
            CalculateHandler(),
            NavigateHandler(application),
            StopCancelHandler(),
            SmartHomeActionHandler(smartHomeGateway)
        )
    )
}

class AuraApplication : Application() {
    lateinit var container: AppContainer
        private set

    override fun onCreate() {
        super.onCreate()
        container = AppContainer(this)
    }

    override fun onTerminate() {
        container.textToSpeechManager.shutdown()
        super.onTerminate()
    }
}
