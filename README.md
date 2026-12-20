# ExamForge

**Read It. Upload It. Prove You Understand It.**

ExamForge is a native Android AI-powered learning and assessment coach built with **Kotlin**, **Jetpack Compose**, **Material 3**, **Room (offline-first)**, **DataStore**, **WorkManager**, **Firebase Auth (Google Sign-In)**, **Cloud Firestore**, and **Firebase AI Logic (Gemini)**.

---

## Features

- **Google Sign-In Authentication**: Secure authentication via Jetpack `CredentialManager` (`GetSignInWithGoogleOption`) and Firebase Auth with session persistence and clean sign-out.
- **Study Material Upload & Organization**: Import PDF, DOC, DOCX, TXT/MD/CSV documents, pick images via the zero-permission Android Photo Picker, or capture handwritten notes with the camera. Organize materials into subject folders, rename, move, retry failed analysis, and delete.
- **AI Content Analysis & OCR**: Streams structured study summaries, chapters, key topics, definitions, and formulas from Gemini via Firebase AI Logic (`gemini-4-hydrogen` with automatic split-timeout failover to `gemini-3.5-flash-lite`). Includes multimodal OCR for photographed notes.
- **Customizable AI Assessments**: Generate 1–50 grounded questions across **Multiple Choice**, **True/False**, **Fill in the Blank**, **Short Answer**, **Structured**, **Calculation**, or **Mixed** types. Configure difficulty (`Easy`, `Medium`, `Hard`, `Mixed`), scope (`Entire Document`, `Specific Chapter`, `Specific Topic`, `Selected Materials`, `Previously Missed Topics`), and timed/untimed mode.
- **Interactive Quiz Engine**: Live timer with auto-submit, question flag & palette navigation, autosave progress, and system back handling so quizzes can be resumed anytime.
- **Immediate Grading & Performance Analytics**: Instant results with filterable explanations, one-tap Retake and Practice Missed drills, average/best scores, improvement trend chart, subject mastery breakdown, and personalized study recommendations.
- **Offline-First & Background Sync**: Local Room database stores all student data indexed strictly by `userId` with cascade deletes. Changes queue in `sync_queue` and push to Cloud Firestore via `WorkManager` when online.
- **Adaptive Material 3 UI**: Polished light/dark theme (`Plus Jakarta Sans` + `Inter`), adaptive `NavigationRail` on wide screens (`>= 700.dp`), accessible `48.dp` touch targets, and edge-to-edge layout.

---

## Architecture & Tech Stack

- **Package / Application ID**: `com.examforge.student` (resource namespace: `com.example`)
- **UI**: Jetpack Compose + Material 3 + Navigation Compose (`ExamForgeNav.kt`)
- **State**: MVVM (`MainViewModel` with `StateFlow` / `collectAsStateWithLifecycle`)
- **Local Storage**: Room (`ExamForgeDatabase`: 8 entities indexed by `userId`), DataStore Preferences (`UserPreferences`)
- **File Storage**: App-private internal storage (`filesDir/materials/{uid}/`, `filesDir/profiles/{uid}/`) with 25 MB validation
- **Background Sync**: WorkManager (`SyncWorker`) + `ConnectivityManager` (`NetworkMonitor`)
- **Firebase Backend**:
  - Project ID: `gen-lang-client-0939394089`
  - Firestore Database ID: `ai-studio-android-examforg-ee21518f-7ee0-4f45-bdc1-a6c5cb465f39`
  - Firebase Auth: Google Sign-In (`CredentialManager`)
  - Firebase AI Logic (`Firebase.ai`): Gemini structured JSON + streaming + multimodal OCR
  - Firebase App Check: Debug provider in debug builds (launch intent token), reCAPTCHA Enterprise in release builds
  - Security Rules: Deployed zero-trust `firestore.rules` (verified 5/5 against Firestore emulator on port `8085`)

---

## Platform Scope & Known Limitations

- **Authentication**: Only **Google Sign-In** is enabled by this backend environment (Email/Password registration and Anonymous auth are intentionally omitted).
- **File Storage**: Firebase Cloud Storage is not provisioned in this environment; raw uploaded binary files (PDF/DOCX/images) are stored privately inside app internal storage on the device, while extracted analysis, metadata, folders, quizzes, questions, attempts, and settings sync to Cloud Firestore.
- **Push Notifications**: Firebase Cloud Messaging (FCM) is not configured.
- **APK/AAB Build & Export**: To export the project or generate an APK/AAB, use the **settings / export menu in AI Studio** (or export to ZIP/GitHub and open in Android Studio).

---

## Running Tests

### Android Unit & Robolectric Tests
```bash
./gradlew :app:testDebugUnitTest
```
Includes:
- `ExamForgeUnitTest`: `FileFormat` validation and `AnalyticsCalculator` metrics
- `ExampleRobolectricTest` (`@Config(sdk = [36])`): app name, Room CRUD + strict user isolation + cascade deletes, `AssessmentRepository.evaluateAnswer` across question types, and `GeminiAiRepository.parseAndValidateQuestions` JSON validation

### Firestore Security Rules Tests
With the local Firestore emulator running on `127.0.0.1:8085`:
```bash
FIRESTORE_EMULATOR_HOST="127.0.0.1:8085" node --test firestore.test.js
```

---

## Building Locally in Android Studio

1. Export the project from AI Studio as a ZIP or push to GitHub.
2. Open the root directory in Android Studio (Meerkat or newer recommended).
3. Ensure `app/google-services.json` matches your Firebase project and debug keystore SHA-1/SHA-256 fingerprints are registered if building with a different keystore.
4. Run **Build → Build Bundle(s) / APK(s) → Build APK(s)** or click **Run**.
