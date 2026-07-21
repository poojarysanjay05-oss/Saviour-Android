# Saviour — Android

Kotlin + Jetpack Compose port of the Saviour iOS app. Same Firebase project
(`saviour-494420`), same Gemini AI flow, same India-specific parsers, same
chat-first UX.

## What's inside

```
app/
├── src/main/AndroidManifest.xml
├── src/main/res/                       # strings, colors, themes, launcher icons
└── src/main/java/com/saviour/app/
    ├── SaviourApplication.kt           # holds singletons
    ├── MainActivity.kt                 # tab nav + auth flow
    ├── ui/
    │   ├── theme/                      # Color.kt, Type.kt, Theme.kt — mirrors Theme.swift
    │   └── screens/                    # OnboardingScreen, LoginScreen, ChatHome, AddExpense,
    │                                   #   ExpensesScreen, ProfileScreen, BudgetSettings, ChatViewModel
    └── data/
        ├── models/                     # Category, Expense, ChatMessage, CurrencyFormatter, serializers
        ├── stores/                     # ExpenseStore, CategoryStore, CategoryEmojiStore, CategoryColorStore,
        │                               #   PreferenceStore (UserDefaults equiv), SecureStore (Keychain equiv)
        ├── parsers/                    # SMSTransactionParser, IndiaExpenseParser, ExpenseParser,
        │                               #   MerchantMapping, IndiaSmartResponseService, FinanceQueryService,
        │                               #   BudgetSuggestionService, SavingsCoachEngine, DeleteExpenseParser,
        │                               #   IndiaBudgetInsights, SpendingPersonalityEngine
        └── services/                   # AuthService (Google Sign-In + Firebase Auth via Credential Manager),
                                        #   SyncService (Firestore), AIService (Gemini), NotificationService,
                                        #   SaviourMessagingService (FCM), SpeechRecognizer, ReceiptOCR (ML Kit)
```

## Setup

### 1. Open in Android Studio

Open the `SaviourAndroid/` folder in Android Studio Hedgehog or newer. Gradle
should sync automatically (Gradle 8.7, AGP 8.5.2, Kotlin 2.0).

### 2. Firebase config

The app reuses the existing `saviour-494420` Firebase project.

1. Open [Firebase Console](https://console.firebase.google.com/project/saviour-494420).
2. *Project settings → Your apps → Add app → Android.*
3. **Package name**: `com.saviour.app` (matches `applicationId` in `app/build.gradle.kts`).
4. Download `google-services.json` and drop it at `app/google-services.json`
   (replacing `google-services.json.placeholder`).
5. *Project settings → SHA certificate fingerprints* — add the SHA-1/SHA-256 of
   your debug + release signing keys (required for Google Sign-In).

### 3. Web Client ID for Google Sign-In

Open `AuthService.kt` and set the OAuth Web Client ID (find it in
Firebase Console → Project settings → General → Your apps → look for the
auto-created Web app's client ID, format `…apps.googleusercontent.com`).

Either paste it directly in `fetchWebClientId()`, or expose it via
`BuildConfig.WEB_CLIENT_ID` from `app/build.gradle.kts`:

```kotlin
defaultConfig {
    buildConfigField("String", "WEB_CLIENT_ID", "\"YOUR-WEB-CLIENT-ID\"")
}
```
and read `BuildConfig.WEB_CLIENT_ID` from inside `AuthService`.

### 4. Gemini API key

Same as iOS — published via Firebase Remote Config under the parameter
`gemini_api_key`. No code changes needed on Android. The app reads it via
`AIService.fetchRemoteKey()` on launch and on every chat call.

### 5. DM Sans font (optional but recommended)

Copy these two files from the iOS project root:

| From                                                                         | To                                                  |
| ---------------------------------------------------------------------------- | --------------------------------------------------- |
| `2026-04-21-create-a-swift-ios-app-that/DMSans-VariableFont_opsz,wght.ttf`   | `app/src/main/res/font/dm_sans.ttf`                 |
| `2026-04-21-create-a-swift-ios-app-that/DMSans-Italic-VariableFont_opsz,wght.ttf` (optional) | `app/src/main/res/font/dm_sans_italic.ttf` |

If you skip this, the app falls back to the system font.

## What this port covers vs. the iOS version

| Feature                                  | Status                                                     |
| ---------------------------------------- | ---------------------------------------------------------- |
| Onboarding (3 pages + Google Sign-In CTA) | ✅ Implemented                                              |
| Login screen                              | ✅ Implemented                                              |
| Chat home + composer + send + history    | ✅ Implemented                                              |
| AI dispatcher (SMS → India parser → Gemini fallback) | ✅ Faithful port of ExpenseModels.swift `handleInput` |
| India parsers (UPI, cash, known merchants, terms) | ✅ Core merchants — extend with the full iOS list as you like |
| Bank SMS detection (manual paste)         | ✅ Implemented                                              |
| Local finance queries (today/week/month/top/biggest) | ✅ Implemented                                       |
| Budget commands ("food budget 5k")        | ✅ Implemented                                              |
| Delete commands                           | ✅ Implemented                                              |
| Multi-log via Gemini ("chai 30, auto 50") | ✅ Implemented                                              |
| Add Expense screen                        | ✅ Implemented (numeric + category grid)                    |
| Analytics screen (period filter + breakdown + savings ideas) | ✅ Implemented                                |
| Budget settings (per-category)            | ✅ Implemented                                              |
| Profile + sign out                        | ✅ Implemented                                              |
| Receipt OCR (ML Kit)                      | ✅ Service implemented; wire to a CameraX capture UI        |
| Voice input (Android SpeechRecognizer)    | ✅ Service implemented; wire to a hold-to-talk UI           |
| Firestore real-time sync                  | ✅ Listener + uploadAll + budgets                           |
| Daily summary notification                | ✅ WorkManager periodic worker (9 PM)                       |
| Weekly savings reminder                   | ✅ Per-category weekly worker (Sun 7 PM)                    |
| FCM push                                  | ✅ Service registered; wire backend targeting yourself      |
| Sign in with Apple                        | n/a — Android doesn't require it (iOS-only guideline)      |

### What still needs your hands

These are intentionally scaffolded but want a designer pass / runtime testing:

- **Camera capture UI for receipts** — `ReceiptOCR.process(bitmap)` is ready;
  add a CameraX preview screen and feed it the still capture.
- **Voice composer** — `VoiceRecognizer` is ready; wire it to a press-and-hold
  mic button with a `RECORD_AUDIO` permission request.
- **Pixel-level polish** — the analytics screen is a clean port but doesn't
  replicate every chart from the 75k-line iOS `ExpensesView.swift`. The
  category-breakdown rows and savings cards are present; layered donut charts
  and the savings detail sheet are next on the list.

## Build & run

```bash
./gradlew :app:assembleDebug
# or
./gradlew :app:installDebug
```

Or just use Android Studio's Run button.

## Notes on Play Store readiness

- `applicationId` is currently `com.saviour.app`. Change it to a real reverse-DNS
  you own before publishing.
- Google Play Store requires a Data Safety form analogous to App Store's
  privacy nutrition labels — declare camera, microphone, contacts (none),
  location (none), and that data is encrypted in transit.
- Notification permission on Android 13+ is requested at launch in `MainActivity`.
- ProGuard rules cover Firebase, ML Kit, and kotlinx-serialization.
