# Aura — Smart Android AI Voice Assistant

A complete, modular Android voice assistant built with **Kotlin**, **Jetpack Compose (Material 3)**, **MVVM / Clean Architecture**, **Coroutines & StateFlow**, **Room**, **DataStore**, **EncryptedSharedPreferences**, **Retrofit/OkHttp**, **WorkManager**, **Android SpeechRecognizer**, and **Android TextToSpeech**.

## Architecture Pipeline

```
Voice Input (Mic Button / Quick Settings Tile / Opt-in Wake Word Service)
  -> SpeechToTextManager (Partial + Final Results + RMS Audio Level)
  -> HybridAIEngine (AIService)
       ├── ConversationContextManager (Slot-Filling & Pronoun Memory)
       ├── OfflineNaturalLanguageEngine (Instant Offline Device Commands)
       └── RemoteAIService (Retrofit -> Secure Backend Proxy -> Gemini / OpenAI)
  -> ActionExecutorRegistry (Extensible IntentType -> ActionHandler Map)
  -> Android Device APIs (Calls, SMS, Contacts, Alarms, Timers, WorkManager Reminders,
       Calendar, Camera, Apps, Media, Volume, Settings, Maps, Web Search, Notifications, Smart Home)
  -> Confirmation / Disambiguation / Permission Rationale Flow
  -> ConversationRepository (Room DB) + TextToSpeechManager (Voice + Text Response)
```

## Security & Privacy Design

1. **Zero Hard-Coded API Keys**: LLM API keys (`GEMINI_API_KEY` or `OPENAI_API_KEY`) live strictly on the backend proxy (`backend-proxy/.env`), never inside the Android APK.
2. **Encrypted Client Credentials**: The app-to-proxy bearer token is stored via AndroidX `EncryptedSharedPreferences` (`AES256-GCM`).
3. **Transparent Microphone Usage**: Wake-word detection is off by default and runs only as a visible `FOREGROUND_SERVICE_MICROPHONE` with an ongoing notification and one-tap **Stop** action. When the app is backgrounded or the screen locks, active listening is immediately stopped.
4. **Least-Privilege Runtime Permissions**: Contacts, Phone Call, SMS, and Notification permissions are requested only when the user invokes an action requiring them, with clear rationale dialogs.
5. **Sensitive Action Confirmation**: Calls and SMS prompt for user confirmation before execution (configurable in **Settings & Privacy**).

## Backend Proxy Setup (For Online AI Q&A, Weather, Translation)

1. Open a terminal in `backend-proxy/`:
   ```bash
   cd backend-proxy
   cp .env.example .env
   ```
2. Edit `.env` and add your `GEMINI_API_KEY` (or `OPENAI_API_KEY`) and a strong `AURA_CLIENT_TOKEN`.
3. Install dependencies and start the proxy:
   ```bash
   npm install
   npm start
   ```
4. In the Aura Android app, open **Settings & Privacy -> AI Backend & Smart Home**:
   - Set **Backend Proxy Base URL** to `http://10.0.2.2:8080/` (Android Emulator) or `https://your-server-domain/` (physical phone).
   - Enter the matching **Backend Client Bearer Token**.


## Real-Time Data (Live Weather & Google Search Grounding)

The included `backend-proxy/server.js` supports live real-time data out of the box:
- **Live Weather (Open-Meteo)**: Weather queries (*"What's the weather today?"*, *"Weather in Visakhapatnam"*) fetch real-time temperature, feels-like temperature, humidity, conditions, and daily high/low from Open-Meteo with no extra API key required. Set `DEFAULT_WEATHER_CITY` in `backend-proxy/.env` for your default location.
- **Live Web Search Grounding (Gemini)**: With `AI_PROVIDER=gemini` and `ENABLE_SEARCH_GROUNDING=true` in `backend-proxy/.env`, Gemini uses `google_search` grounding to answer real-time questions about breaking news, ISRO updates, sports, and current events.

## Building in Android Studio

1. Extract `AuraVoiceAssistant-Android.zip`.
2. Open **Android Studio (Ladybug 2024.2+)** and select **Open -> AuraVoiceAssistant**.
3. Ensure **JDK 17** is configured under **Settings -> Build, Execution, Deployment -> Build Tools -> Gradle**.
4. Wait for Gradle Sync to download dependencies from Google Maven and Maven Central.
5. Connect an Android device (Android 8.0 / API 26+) or start an Android Emulator and click **Run**.

## Running Unit Tests

Run all JVM unit tests (`SafeMathEvaluatorTest`, `OfflineNaturalLanguageEngineTest`, `ConversationContextManagerTest`):

```bash
./gradlew testDebugUnitTest
```

## Generating an APK

### Debug APK (for direct sideloading & testing)
```bash
./gradlew assembleDebug
```
Output APK: `app/build/outputs/apk/debug/app-debug.apk`

### Signed Release APK (for distribution)
1. Generate a keystore if you do not have one:
   ```bash
   keytool -genkey -v -keystore aura-release.jks -keyalg RSA -keysize 2048 -validity 10000 -alias aura
   ```
2. Add a `signingConfigs` block in `app/build.gradle.kts` (referencing credentials from `local.properties` or environment variables—never commit passwords to Git).
3. Build the release APK or Play Store App Bundle:
   ```bash
   ./gradlew assembleRelease
   # or for Google Play:
   ./gradlew bundleRelease
   ```
Output APK: `app/build/outputs/apk/release/app-release.apk`

## Adding New Languages (Telugu, Hindi, etc.)

Aura's STT (`SpeechToTextManager`), TTS (`TextToSpeechManager`), and Settings (`SettingsScreen`) already support BCP-47 language tags (`en-IN`, `en-US`, `te-IN`, `hi-IN`). To expand offline NLU patterns for Telugu or Hindi, add localized pattern tables alongside `OfflineNaturalLanguageEngine` while online AI automatically responds in the selected language tag.
