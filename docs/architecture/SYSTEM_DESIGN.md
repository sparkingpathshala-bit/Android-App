# Sparking Pathshala — Comprehensive System Design Document (SDD)

**System Architecture, Frontend, Backend Contracts, Adaptive UI/UX, Security, DPDP Compliance & Release Engineering Blueprint**  
**Version:** 3.3 (Build Code: 33) | **Platform:** Android Native (`minSdk = 26`, `targetSdk = 37`, `compileSdk = 37`)  
**Namespace:** `com.sparkingpathshala.app` | **Base Domain:** `https://api.sparkingpathshala.in`  
**Toolchain:** Gradle `9.9.3` · AGP `9.5.3` · Kotlin Compose `2.4.21` · KSP `2.3.14` · JVM `17`  
**Classification:** Codebase-Matched Architecture & Target Evolution Specification (`Major` / `Minor` Priority Tagged) | **Updated:** December 2, 2026

> **Scope & Truthfulness Note `[Major]`:** Only the Android client, build/resource configurations, unit/UI tests, and compliance/store documentation live inside this repository. Backend services behind `https://api.sparkingpathshala.in` reside externally; backend requirements and contracts documented here are derived strictly from client implementations in `ApiService.kt`, `Models.kt`, `NetworkClientFactory.kt`, and `AppRepository.kt`, augmented with Android 17 (`targetSdk = 37`) and India DPDP Act/Rules compliance obligations. Any target enhancement not yet implemented in the current v3.3 (`d84696e`) source tree is explicitly tagged **`[Planned]`**.

---

## Table of Contents
1. [Executive Summary & Version 3.3 Evolutions](#1-executive-summary--version-33-evolutions)
2. [High-Level End-to-End Architecture](#2-high-level-end-to-end-architecture)
3. [Repository & Package Organization](#3-repository--package-organization)
4. [Frontend Software Architecture & Dependency Injection](#4-frontend-software-architecture--dependency-injection)
5. [Data Layer, Encrypted Persistence & Shared-Device Retention (`Room v14` + `SQLCipher`)](#5-data-layer-encrypted-persistence--shared-device-retention-room-v14--sqlcipher)
6. [Network Engine, Edge Resiliency & Streaming Transfers](#6-network-engine-edge-resiliency--streaming-transfers)
7. [Security Architecture, Threat Model, Attestation & DPDP Compliance](#7-security-architecture-threat-model-attestation--dpdp-compliance)
8. [Sandboxing, FileProvider & Cloud Backup Exclusion](#8-sandboxing-fileprovider--cloud-backup-exclusion)
9. [Memory Management, Lifecycle, Notifications & Crash/Exit Telemetry](#9-memory-management-lifecycle-notifications--crashexit-telemetry)
10. [Theme System, Visual Design Tokens & Android 17 Adaptive Layouts](#10-theme-system-visual-design-tokens--android-17-adaptive-layouts)
11. [UI Components, Navigation & Core UX Flows](#11-ui-components-navigation--core-ux-flows)
12. [REST, Streaming, Multipart & SSE API Contracts](#12-rest-streaming-multipart--sse-api-contracts)
13. [Backend Architecture Requirements & Compliance Obligations](#13-backend-architecture-requirements--compliance-obligations)
14. [Build System, Release Guardrails & CI/CD Engineering](#14-build-system-release-guardrails--cicd-engineering)
15. [Non-Functional Budgets, Verification Matrix & Known Limitations](#15-non-functional-budgets-verification-matrix--known-limitations)

---

## 1. Executive Summary & Version 3.3 Evolutions

**Sparking Pathshala** is an offline-first K–12 academic coaching and institutional governance Android client serving Classes 1–12 across entry-level (2 GB RAM) smartphones, foldables, tablets, and flagship Android devices.

* **`[Major]` Hardware-Encrypted Persistence (`Room v14` + `SQLCipher 4.20.0`) & Shared-Device Isolation:** Uses **Room v14** (`MIGRATION_12_13` + `MIGRATION_13_14`) backed by **SQLCipher `4.20.0`** (`libsqlcipher.so`) with a 256-bit passphrase wrapped in **Jetpack DataStore + Google Tink AEAD** (`SecurePreferencesStore`). `MIGRATION_12_13` introduces composite `(userId, ...)` primary keys to isolate siblings sharing a device; `MIGRATION_13_14` permanently drops `guest_telemetry`. `DatabaseEncryptionHelper` executes atomic plaintext-to-SQLCipher export and deterministic recovery if a Tink keyset resets across OEM OS upgrades.
* **`[Major]` Zero-Store Authenticated Caching, Streaming I/O & Legacy Fallbacks:** `NetworkClientFactory` restricts the 25 MB HTTP disk cache exclusively to unauthenticated `GET api/app-version`, enforcing `Cache-Control: no-store` on both requests and network responses for all authenticated traffic. File transfers use `@Streaming` Okio disk piping (with an 8 KB chunked JSON-Base64 decoder fallback) and `@Multipart` streaming uploads (with automatic HTTP `400`/`415`/`422` JSON-Base64 fallback for legacy Express backends lacking `multer`).
* **`[Major]` Cryptography, Play Integrity Remediation, Screen Guards & DPDP Act §9 / Rule 10:** Enforces hardware `AndroidKeyStore` AES-256-GCM (`v3:`) with single-attempt self-healing and fail-closed `SecurityException`; adds rate-limited Play Integrity warm-up (`5/min`), `INTEGRITY_TOKEN_PROVIDER_INVALID` recovery, and Play remediation dialogs (`GET_INTEGRITY` / `GET_LICENSED`); centralizes `FLAG_SECURE` and Android 14+ `ACCESSIBILITY_DATA_SENSITIVE_YES` via `ScreenSecurityPolicy`; enforces minor onboarding age-gate + guardian OTP consent (with backend Rule 10 identity verification requirements documented for May 13, 2027); and removes legacy email-based RBAC/VPA hardcodes and guest telemetry.
* **`[Major]` Android 17 (`targetSdk = 37`) Platform Alignment:** Targets `API 37` in `app/build.gradle`—adhering to zero SMS-read permissions (3-hour SMS OTP delay avoidance), strict two-alias Keystore hygiene, `FileProvider` scoped URI grants, `allowBackup="false"`, and system-CA + Certificate Transparency transport security—while documenting **`[Planned]`** adaptive `WindowSizeClass`/`NavigationRail` layouts and `ApplicationExitInfo` (`MemoryLimiter:AnonSwap`) telemetry.
* **`[Major]` Persistent Notification Tombstones, Dynamic Theming & Real ZXing UPI QR:** `NotificationStateStore` persists deleted, cleared, and read tombstones under opaque SHA-256 user prefixes so 3-minute foreground polling (`180_000L`) never resurrects dismissed alerts. `MainActivity` and `ProfileScreen` support live `ThemeMode` (`SYSTEM`, `LIGHT`, `DARK`) switching, and `FeesScreen` renders scannable UPI QR codes via `com.google.zxing:core:3.5.4`.
* **`[Minor]` Modular UI Kit, Typed DTOs & Unified Admin Package:** Replaced monolithic `HybridComponents.kt` with `AppButtons.kt`, `AppCards.kt`, `AppMedia.kt`, `AppTextFields.kt`, and `LegalTermsDialog.kt`; consolidated 7 active admin screens under `ui/admin/` (removing `AdminGuestUsersScreen`); converted untyped admin maps into strongly typed DTOs; and reorganized `107` JVM unit tests into domain-aligned packages.

---

## 2. High-Level End-to-End Architecture

```mermaid
flowchart TD
    subgraph Client["Android Native Client (com.sparkingpathshala.app v3.3 / targetSdk 37)"]
        UI["Jetpack Compose UI (Material 3 / Dynamic ThemeMode / Edge-to-Edge)"]
        SecPol["ScreenSecurityPolicy & SensitiveAccessibilityGuard"]
        VM["AuthViewModel & DashboardViewModel (StateFlow / UDF)"]
        DI["di.ViewModelFactory (Reflection-Free Type Dispatch)"]
        Repo["AppRepositoryImpl (SSOT, Sync Mutex, Delta Cursors, SSE)"]
        NotifStore["NotificationStateStore (Opaque SHA-256 Tombstones)"]
        Room["Room v14 + SQLCipher 4.20.0 AES-256 (WAL Mode)"]
        Tink["SecurePreferencesStore (DataStore + Tink AEAD)"]
        HSM["SecurityUtils (Keystore AES-256-GCM v3 Only)"]
        Net["NetworkClientFactory (OkHttp 5.5.1 + Retrofit 3.0.0)"]
        Life["Core Monitors (Foreground, Memory, CrashHandler, AuthSessionManager)"]
    end

    subgraph Edge["Cloudflare Edge Perimeter (Inferred via Interceptors)"]
        WAF["WAF / Bot Shield & Universal SSL (TLS 1.3 + CT)"]
        CF52x["HTML Challenge / HTTP 403/429/520-526 JSON Normalization"]
    end

    subgraph Backend["External Backend Services (api.sparkingpathshala.in)"]
        AuthSvc["Auth, RBAC, Erasure & Guardian OTP"]
        AcadSvc["Dashboard, Homework, Attendance & Results"]
        QuizSvc["Slot Quiz, Practice AI Quiz, History & Server Grading"]
        LibSvc["Study Material Streaming & Multipart Upload"]
        PaySvc["UPI Ledger Init, Config & Manual UTR Verification"]
        NotifSvc["Notifications & Enquiries SSE Stream"]
    end

    UI -->|Window / Accessibility Flags| SecPol
    UI -->|Events| VM
    VM -->|StateFlow| UI
    DI -->|Constructs| VM
    VM -->|Coroutines| Repo
    Repo -->|Encrypted SQLite| Room
    Repo -->|Tombstones| NotifStore
    Repo -->|Token Encryption| HSM
    Room -->|256-bit Key| Tink
    Repo -->|REST / Streaming / Multipart / SSE| Net
    Life -.->|3m Foreground Gate / Trim / Vitals| VM
    Life -.->|401 Atomic Revoke / Pool Evict| Net
    Net -->|HTTPS + CT + Play Integrity| WAF
    WAF --> CF52x
    CF52x --> AuthSvc
    CF52x --> AcadSvc
    CF52x --> QuizSvc
    CF52x --> LibSvc
    CF52x --> PaySvc
    CF52x --> NotifSvc
```

---

## 3. Repository & Package Organization

Organized strictly by architectural layer, runtime lifecycle ownership, and user domain:

| Path | Importance | Purpose |
| :--- | :--- | :--- |
| [SparkingPathshalaApplication.kt](file:///Users/sajjanmallik/Desktop/Android%20App/app/src/main/java/com/sparkingpathshala/app/SparkingPathshalaApplication.kt) | **`[Major]`** | Process bootstrap: installs `AppCrashHandler`, `AppForegroundMonitor`, `PlayIntegrityManager.warmUp`; opens SQLCipher `AppDatabase`; configures `NetworkClientFactory`, `AppMemoryManager`, `AppRepositoryImpl`, and `SecurePreferencesStore` version tracking. |
| [MainActivity.kt](file:///Users/sajjanmallik/Desktop/Android%20App/app/src/main/java/com/sparkingpathshala/app/MainActivity.kt) | **`[Major]`** | Single-Activity Compose host: `installSplashScreen` handoff, edge-to-edge + API 35 cutout setup, release tamper detection, `ThemeMode` (`SYSTEM`/`LIGHT`/`DARK`) wiring, `ScreenSecurityPolicy` enforcement, `AuthSessionManager` 401 listener, `PlayIntegrityManager` remediation dialog observer, hoisted `currentTab`, and `NavHost`. |
| [di/ViewModelFactory.kt](file:///Users/sajjanmallik/Desktop/Android%20App/app/src/main/java/com/sparkingpathshala/app/di/ViewModelFactory.kt) | **`[Major]`** | Reflection-free `ViewModelProvider.Factory` dispatching `AuthViewModel` and `DashboardViewModel` via `isAssignableFrom` and `modelClass.cast(...)`. |
| `.../core/` (`AuthSessionManager`, `AppForegroundMonitor`, `AppMemoryManager`, `BitmapMemoryCache`, `AppCrashHandler`) | **`[Major]`** | Atomic 401 revocation + DPDP user-scoped erasure (`AuthSessionManager`), Activity foreground `StateFlow` (`AppForegroundMonitor`), modern trim cache/pool eviction (`AppMemoryManager`), bounded `LruCache` (`BitmapMemoryCache`), and redacted crash log chained to Play Vitals (`AppCrashHandler`). |
| `.../security/` (`SecurityUtils`, `SecurePreferencesStore`, `PlayIntegrityManager`, `ScreenSecurityPolicy`) | **`[Major]`** | Keystore AES-256-GCM (`v3:`) + error/PII redaction, DataStore + Tink AEAD keyset management, Play Integrity Standard tokens + rate-limited re-warm + remediation dialogs, and centralized `FLAG_SECURE` / `ACCESSIBILITY_DATA_SENSITIVE_YES` policy. |
| `.../data/local/` (`AppDatabase`, `Entities`, `DatabaseEncryptionHelper`, `QuestionBank`) | **`[Major]`** | Room v14 schema (with `v15` `[Planned]` UTR extension), 9 user-scoped entities & DAOs, SQLCipher 256-bit passphrase factory + plaintext export + corruption recovery, `MIGRATION_12_13` & `MIGRATION_13_14`, and offline NCERT/CBSE question bank. |
| `.../data/remote/` (`NetworkClientFactory`, `ApiService`, `Models`) | **`[Major]`** | Hardened OkHttp interceptor pipeline (`no-store` enforcement, Play Integrity headers, Cloudflare HTML normalization, 401 handler), Retrofit API contracts (`@Streaming`, `@Multipart`, paginated/delta queries), and typed Gson DTOs. |
| `.../data/repository/` (`AppRepository`, `NotificationStateStore`) | **`[Major]`** | SSOT repository orchestrating Room flows, `dashboardSyncMutex`, retry backoff, per-user delta cursors, streaming file I/O with JSON fallback, foreground-gated SSE stream, authoritative slot quiz grading, and persistent notification tombstones. |
| `.../utils/` (`FileUtils`, `DateUtils`, `AppConstants`) | **`[Minor]`** | Okio streaming downloads, 8 KB chunked Base64 JSON decoder, streaming multipart builders, `RGB_565` image subsampling, device-aware/IST date formatters, and class/subject/category constants. |
| `.../ui/theme/` (`Theme.kt`, `AppButtons.kt`, `AppCards.kt`, `AppMedia.kt`, `AppTextFields.kt`, `LegalTermsDialog.kt`) | **`[Major]`** | Material 3 Light/Dark schemes, `ThemeMode` persistence, Typography & Shapes, spring-animated tactile buttons, `AppScreenBackground`/`AppCard`/`SparkingIconBox`, `AsyncBase64Image`, `AppTextField`, and `LegalTermsDialog`. |
| `.../ui/common/` (`CommonComponents.kt`) & `.../ui/navigation/` (`Navigation.kt`) | **`[Minor]`** | Confirmation dialogs (`LogoutConfirmationDialog`, `DeleteAccountConfirmationDialog`), `EmptyStateView`, `RequiredFieldLabel`, `isClassMatch`, `getDirectorySize`, and whitelisted `Screen.resolveNotificationTarget(...)`. |
| `.../ui/auth/` & `.../ui/dashboard/` (`DashboardScreen`, `DashboardViewModel`, `components/`) | **`[Major]`** | Login, DPDP §9 minor-consent Signup (`GuardianOtpUiState`), Guest entry, `ModalNavigationDrawer` + role-adaptive `NavigationBar`, 3-minute foreground-only notification poller, version/force-update check, and `InstitutionUpiConfig`. |
| Student modules (`attendance`, `downloads`, `fees`, `homework`, `material`, `notifications`, `ondemand`, `profile`, `quiz`, `results`) | **`[Major]`** | Domain-scoped student Compose screens, including ZXing UPI QR rendering (`FeesScreen`) and `ThemeMode` selector (`ProfileScreen`). |
| `.../ui/admin/` (`AdminApprovals`, `AdminEnquiries`, `AdminHomework`, `AdminQuizzes`, `AdminRecords`, `AdminStudents`, `AdminStudyMaterial`) | **`[Major]`** | Unified 7-screen administrative control plane (`AdminHomeworkScreen` consolidated here; `AdminEnquiriesScreen` foreground-gated SSE stream). |
| `app/src/test/.../{compliance, data, lifecycle, security}/` & `app/src/androidTest/.../ui/` | **`[Minor]`** | 9 JVM unit test suites (107 tests) + `MockInterceptor`, and Compose UI instrumentation tests (`LoginFlowTest`, `QuizFlowTest`, `FakeAppRepository`). |
| `docs/{architecture, compliance, web}/` & `playstore_assets/` | **`[Minor]`** | System design, Play Store / DPDP compliance docs, HTML policy exports, and store graphics/deployment guide. |

---

## 4. Frontend Software Architecture & Dependency Injection

```mermaid
graph LR
    subgraph Presentation["Presentation Layer (Jetpack Compose)"]
        View["Screens & Dialogs (Collect StateFlow)"]
        Event["User Intentions"]
        State["Immutable StateFlows (SyncState, AuthUiState, GuardianOtpUiState, Entity Lists)"]
    end

    subgraph ViewModels["ViewModel Layer"]
        DI["di.ViewModelFactory (Explicit Type Dispatch)"]
        VM["AuthViewModel & DashboardViewModel"]
    end

    subgraph Repository["Data Layer (AppRepositoryImpl)"]
        Mutex["dashboardSyncMutex (3000ms Debounce) & Retry Backoff"]
        Cursors["Per-User Delta Cursors (Homework, Notifications)"]
        Tombstones["NotificationStateStore (Deleted / Read / Cleared)"]
        SSOT["Room Reactive Flows (activeUserFlow)"]
    end

    View -->|User Events| Event --> VM
    VM --> State -->|Recomposition| View
    DI -->|Constructs| VM
    VM -->|Suspend Calls| Repository
    Repository <-->|SQLCipher Encrypted DB| SSOT
    Repository <-->|SharedPrefs Hash Keys| Tombstones
    Repository <-->|Network| Retrofit["Retrofit ApiService + OkHttp"]
```

* **`[Major]` Single Source of Truth (SSOT) & Unidirectional Data Flow:** UI composables collect `StateFlow` streams derived from `activeUserFlow`, which reacts to `userDao.getUserFlow().distinctUntilChangedBy { it?.id }.flatMapLatest { ... }`. Network mutations and sync jobs persist atomically into Room; the UI recomposes reactively without imperative list patching.
* **`[Major]` Configuration-Change & Multi-Window State Preservation:** Screen-critical state in `ViewModel` `StateFlow`s, hoisted `currentTab` in `MainActivity`, and `rememberSaveable` savers (such as `DoubtViewSaver` in `OnDemandScreen`, which deliberately omits large `fileData` Base64 fields to prevent `TransactionTooLargeException` across `Bundle` serialization) survive configuration and multi-window resizes.
* **`[Minor]` Reflection-Free Dependency Injection:** [ViewModelFactory.kt](file:///Users/sajjanmallik/Desktop/Android%20App/app/src/main/java/com/sparkingpathshala/app/di/ViewModelFactory.kt) constructs `AuthViewModel` and `DashboardViewModel` explicitly via `isAssignableFrom` and `modelClass.cast(...)`, avoiding `@Suppress("UNCHECKED_CAST")` and reflection constructor mismatches caused by `DashboardViewModel`'s test-injected defaults (`isAppInForeground`, `pollingIntervalMs`, `clockMs`).

---

## 5. Data Layer, Encrypted Persistence & Shared-Device Retention (`Room v14` + `SQLCipher`)

### 5.1 Database Configuration, Encryption & Migrations `[Major]`

* **Engine & Schema:** `sparking_pathshala_db`, Room `2.8.5`, **`version = 14`**, `exportSchema = true` (exported JSON schemas `12.json`, `13.json`, `14.json` under `app/schemas/`), `JournalMode.WRITE_AHEAD_LOGGING`.
* **Encryption & Recovery (`DatabaseEncryptionHelper`):**
  1. Loads `libsqlcipher.so` (`System.loadLibrary("sqlcipher")`).
  2. Obtains or generates a 256-bit passphrase wrapped by Tink AEAD (`SecurePreferencesStore.getOrCreateDatabasePassphrase()`).
  3. **Legacy Plaintext Migration:** Detects `"SQLite format 3\u0000"` header on existing unencrypted DBs, flushes WAL (`PRAGMA journal_mode=DELETE`), exports via `sqlcipher_export('encrypted')` into a temporary file, and atomically swaps the DB.
  4. **Deterministic Corruption Recovery:** If Tink keyset corruption occurred (`keyWasRegenerated == true`) or `canDecryptSqlCipherDatabase` fails (`SELECT count(*) FROM sqlite_master`), deletes the unreadable DB plus `-wal`/`-shm`/`-journal` files, clears `cacheDir/http_cache`, and resets `is_logged_in = false` in `app_prefs` so the user re-authenticates cleanly instead of crash-looping.
  5. Returns `net.zetetic.database.sqlcipher.SupportOpenHelperFactory(passphrase)`.
* **Schema Migrations:**
  * `MIGRATION_12_13`: Non-destructively rebuilds `attendance`, `fees`, `results`, `study_materials`, `quizzes`, `questions`, `homework`, and `notifications` with composite `(userId, ...)` primary keys, maps existing rows to the active `users.id`, and purges `guest_telemetry`.
  * `MIGRATION_13_14`: Permanently drops the legacy `guest_telemetry` table (`DROP TABLE IF EXISTS guest_telemetry`).
  * `MIGRATION_14_15` **`[Planned]`**: Adds nullable `pendingTxnRefId TEXT` and `pendingUtrNumber TEXT` columns to `fees` to persist in-flight UTR submissions offline during `Pending Verification`.

### 5.2 Entity Schema & User Scoping (Room v14 — 9 Entities / 9 DAOs) `[Major]`

```mermaid
erDiagram
    users {
        string id PK
        string name
        string email
        string rollNo
        string classLevel
        string token "Keystore v3 AES-256-GCM"
        string role "student | admin | billing_admin | owner | guest"
        long loginTimestamp
    }
    attendance {
        string userId PK
        string date PK "yyyy-MM-dd"
        boolean isPresent
        string remarks
    }
    fees {
        string userId PK
        string id PK
        string title
        double amount
        string dueDate
        boolean isPaid
        string paidDate
        string receiptUrl
        string status "Paid | Unpaid | Partially Paid | Adjusted / Waiver | Pending Approval | Rejected"
        string month
        double amountPaid
        double adjustedAmount
        string remarks
        string paymentMode
    }
    results {
        string userId PK
        string id PK
        string subject
        double marksObtained
        double maxMarks
        string examType
        string date
    }
    study_materials {
        string userId PK
        string id PK
        string title
        string description
        string subject
        string fileUrl
        string localPath "filesDir/users/uid/downloads"
        boolean isDownloaded
        string classLevel
        string category
        string status
        string allowedEmails
    }
    quizzes {
        string userId PK
        string id PK
        string title
        string description
        string subject
        int numQuestions
        string classLevel
        boolean attempted
        int score
        int totalQuestions
    }
    questions {
        string userId PK
        string id PK
        string quizId
        string questionText
        string optionA
        string optionB
        string optionC
        string optionD
        int correctAnswer "-1 when withheld on unattempted slot quiz"
        string explanation
    }
    homework {
        string userId PK
        string id PK
        string title
        string description
        string subject
        string classLevel
        string topic
        string batch
        string fileUrl
        string fileType "IMAGE | PDF | DOCX | TEXT"
        string localPath "filesDir/users/uid/homework"
        boolean isDownloaded
        long createdAt
        string dueDate
        int maxMarks
    }
    notifications {
        string userId PK
        string id PK
        string recipientRole "student | admin | all"
        string targetClass
        string targetUserId
        string title
        string message
        string category
        long timestamp
        boolean isRead
        string actionRoute
        string priority "HIGH | NORMAL | LOW"
    }

    users ||--o{ attendance : scopes
    users ||--o{ fees : scopes
    users ||--o{ results : scopes
    users ||--o{ study_materials : scopes
    users ||--o{ quizzes : scopes
    quizzes ||--o{ questions : contains
    users ||--o{ homework : scopes
    users ||--o{ notifications : scopes
```

### 5.3 Shared-Device Data Lifecycle & Retention Matrix `[Major]`

Because siblings share devices using composite `(userId, ...)` primary keys under a single device SQLCipher passphrase, every session termination path in [AuthSessionManager.kt](file:///Users/sajjanmallik/Desktop/Android%20App/app/src/main/java/com/sparkingpathshala/app/core/AuthSessionManager.kt) and [AppRepository.kt](file:///Users/sajjanmallik/Desktop/Android%20App/app/src/main/java/com/sparkingpathshala/app/data/repository/AppRepository.kt) enforces an explicit retention boundary:

| Storage Surface | Manual Logout (`LogoutConfirmationDialog`) | 7-Day Session Expiry (`getUser()`) | HTTP 401 Revocation (`AuthSessionManager`) | Account Erasure (`DELETE api/auth/delete-account`) |
| :--- | :--- | :--- | :--- | :--- |
| **`users` Table (Auth Token)** | `userDao.clearUser()` + `app_prefs.is_logged_in = false` | Triggers `logout()` (`userDao.clearUser()`, `is_logged_in = false`) | **Immediate atomic wipe** via `AuthSessionManager.handleUnauthorizedRevocation` | **Permanent deletion** via `purgeAllDataForUser` |
| **User-Scoped Room Child Tables (8 Tables)** | `clearLocalSessionLocked`: deletes `fees`, `results`, `attendance`, `quizzes`, `questions`, `notifications`, and **non-downloaded** (`isDownloaded = 0`) `study_materials` & `homework` for active `uid`; preserves `isDownloaded = 1` rows and other users' rows | Same `clearLocalSessionLocked` behavior via `logout()` (cached downloads preserved under `uid`, inaccessible until `uid` logs back in) | Same atomic `clearLocalSessionLocked` inside `sessionClearMutex` | **Permanent deletion** of all rows matching `uid` across all 8 child tables (including downloaded materials & homework) |
| **Sandboxed Files (`filesDir/users/{uid}/`)** | Retained isolated under `users/{safeUid}/` (invisible to other `userId`s) | Retained until `uid` re-logs in or 30-day expiry | Retained isolated under `users/{safeUid}/` | **Recursive deletion** of `filesDir/users/{safeUid}/` |
| **HTTP Disk Cache (`cacheDir/http_cache`)** | `okHttpClient.cache.evictAll()` | `okHttpClient.cache.evictAll()` | **`httpCache.evictAll()`** inside `Auth401Interceptor` & `AuthSessionManager` | `okHttpClient.cache.evictAll()` |
| **Notification Tombstones (`sparking_notif_state_prefs`)** | Retained under hashed `uid` prefix so re-login never resurrects dismissed alerts | Retained under hashed `uid` prefix | Retained under hashed `uid` prefix | **Delete all keys** matching hashed `uid` prefix (`notificationStateStore.clearUser(uid)`) |
| **Quiz History Prefs (`sparking_quiz_prefs`)** | Retained under `seen_questions_{hashedUid}_*` | Retained under `seen_questions_{hashedUid}_*` | Retained under `seen_questions_{hashedUid}_*` | **Delete all keys** matching `seen_questions_{hashedUid}_*` and `seen_questions_{uid}_*` |
| **Tink DataStore (`SecurePreferencesStore`) & `app_prefs`** | `app_prefs.is_logged_in = false`; preserves SQLCipher passphrase, `version_code`, and `theme_mode` | `app_prefs.is_logged_in = false`; preserves passphrase and `theme_mode` | `app_prefs.is_logged_in = false`; preserves passphrase and `theme_mode` | `app_prefs.is_logged_in = false`; preserves passphrase and `theme_mode` |

---

## 6. Network Engine, Edge Resiliency & Streaming Transfers

### 6.1 OkHttp Interceptor Pipeline (`NetworkClientFactory`) `[Major]`

```mermaid
sequenceDiagram
    participant App as AppRepository / ApiService
    participant CacheReq as CacheControlInterceptor (25MB Cache)
    participant Hdr as HeaderInterceptor
    participant Integrity as PlayIntegrityInterceptor
    participant CF as CloudflareErrorInterceptor
    participant Auth as Auth401Interceptor
    participant NetInt as NoStoreResponseNetworkInterceptor
    participant Net as Cloudflare + Backend (TLS 1.3 + CT)

    App->>CacheReq: HTTP Request
    alt isPublicCacheableRequest (GET api/app-version, no Authorization)
        alt Offline
            CacheReq->>CacheReq: Cache-Control = public, only-if-cached, max-stale=7d
        end
    else All Other Requests (Authenticated / Mutations / PII)
        CacheReq->>CacheReq: Cache-Control = no-store, Pragma = no-cache
    end
    CacheReq->>Hdr: Set sanitized ASCII User-Agent & Accept
    Hdr->>Integrity: If non-GET sensitive endpoint, attach X-Play-Integrity-Hash (+ Token if available)
    Integrity->>CF: Forward
    CF->>Auth: Forward
    Auth->>NetInt: Forward over Modern/Compatible TLS (15s/25s/25s)
    NetInt->>Net: Wire Request
    Net-->>NetInt: Wire Response
    alt Not isPublicCacheableRequest
        NetInt->>NetInt: Strip Pragma/Expires/ETag; set Cache-Control: no-store, no-cache, must-revalidate, max-age=0
    end
    NetInt-->>Auth: Response
    alt HTTP 401 AND Has Authorization AND Not login/signup
        Auth->>Auth: httpCache.evictAll() + async AuthSessionManager.handleUnauthorizedRevocation()
    end
    Auth-->>CF: Response
    alt Non-2xx AND Content-Type contains text/html
        CF->>CF: Normalize HTTP 403/429/520-526 HTML into {"error": "..."} JSON
    end
    CF-->>App: Normalized Response or HttpException
```

* **`[Major]` Strict Cache Isolation (`isPublicCacheableRequest`):** Only unauthenticated `GET` calls to `api/app-version` can use `cacheDir/http_cache` (25 MB cap, `max-stale = 7 days` offline). All authenticated endpoints force `no-store` on both outbound requests and inbound network responses (`buildNoStoreResponseNetworkInterceptor()`), preventing PII/token leakage into unencrypted HTTP disk caches.
* **`[Major]` Atomic 401 Revocation (`AuthSessionManager`):** Uses an `AtomicBoolean` (`expiryHandlingActive`) and `Mutex` (`sessionClearMutex`) so concurrent 401 responses trigger exactly one DB/cache wipe and one `sessionExpiredEvent` emission. *(Connecting `sessionExpiredEvent` directly to cancel any active background SSE `Call` immediately on 401 is a **`[Planned]`** hardening step; today SSE terminates on `401`/`403` from the stream response itself or on UI backgrounding/disposal.)*
* **`[Major]` Transport Anchoring (System CA + CT, No Static Leaf Pins):** Avoids brittle leaf-certificate pins in favor of Android's system CA trust store (`cleartextTrafficPermitted="false"`), explicit `<certificate-transparency enabled="true" />` in [network_security_config.xml](file:///Users/sajjanmallik/Desktop/Android%20App/app/src/main/res/xml/network_security_config.xml) (also enabled by default on Android 17 along with Encrypted Client Hello (ECH) on supported TLS paths), and `ConnectionSpec.MODERN_TLS` / `COMPATIBLE_TLS`.
* **`[Major]` Retry & Debounce Strategy:** `retryWithExponentialBackoff` retries up to 3 attempts (`500 ms` -> `1,000 ms`, capped at `2,000 ms`) on transient I/O and 5xx errors while aborting immediately on 4xx responses or `CancellationException`. `dashboardSyncMutex` debounces duplicate `syncDashboard()` calls within `3,000 ms`.
* **`[Major]` Streaming Downloads & Multipart Uploads (`FileUtils` + `AppRepositoryImpl`):**
  * **Downloads (`writeStreamOrJsonBase64ToFile`):** Peeks up to 32 bytes to distinguish raw binary streams from JSON envelopes. Binary streams pipe via `source.use { sink.writeAll(src) }`; legacy `{ "fileData": "..." }` payloads stream through `streamBase64FieldFromJsonReader` (8 KB character chunks) directly to disk with flat heap usage.
  * **Uploads (`createStreamingMultipartPart`, `compressImageUriToTempFile`, JSON Fallback):** Enforces `MAX_FILE_SIZE_MB = 20.0f`; streams documents directly from `ContentResolver` via Okio; subsamples images into temp JPEGs using `Bitmap.Config.RGB_565` (max 1,024 px, 80% quality). On HTTP `400`, `415`, or `422` from legacy Express endpoints lacking `multer`, `submitDoubtMultipart`, `submitDoubtReplyMultipart`, `uploadStudyMaterialMultipart`, and `uploadHomeworkMultipart` retry via typed JSON DTOs (enforcing a 10 MB pre-encoded file cap in `encodeAttachmentToBase64`, yielding up to ~13.3 MB Base64 JSON).

---

## 7. Security Architecture, Threat Model, Attestation & DPDP Compliance `[Major]`

### 7.1 Cryptographic & Platform Controls
* **Hardware-Backed Token Encryption (`SecurityUtils`):** Uses `AndroidKeyStore` (`sparking_hw_auth_key`, `AES/GCM/NoPadding`, 256-bit key with 128-bit fallback on restricted Keymaster hardware, 12-byte hardware-randomized IV, 128-bit auth tag). Enforces strict `v3:` ciphertext prefixing; legacy `v2:`/CBC/ECB/plaintext tokens return `""` and trigger forced logout. Single-attempt self-healing regeneration on `GeneralSecurityException`/`ProviderException` before failing closed with `SecurityException`.
* **Tink AEAD DataStore (`SecurePreferencesStore`):** Replaces deprecated `EncryptedSharedPreferences` (cleaning up legacy `app_secure_prefs.xml`). Encrypts preferences under `AES256_GCM` keyset (`sparking_tink_keyset` in `sparking_tink_keyset_prefs`, master key `android-keystore://sparking_tink_master_key`) with associated data bound to the preference key name (anti-key-swapping). On corruption/OEM Keystore invalidation, sets `db_recovery_pending` in `sparking_recovery_prefs`, resets keyset/master key, and coordinates clean database recovery.
* **Keystore Key Quota Hygiene (Android 17):** Android 17 enforces tighter per-app Keystore limits; the app maintains strictly two singleton Keystore aliases (`sparking_hw_auth_key` and `sparking_tink_master_key`)—never per-user or per-session keys.
* **Play Integrity Standard (`PlayIntegrityManager`):** Computes deterministic SHA-256 `requestHash = Base64Url(SHA-256("$action|$subjectId|$payloadRef"))` and attaches `X-Play-Integrity-Hash` and `X-Play-Integrity-Token` on non-GET requests matching `api/auth/login`, `api/auth/delete-account`, `api/payments/`, `api/student/quiz/submit`, and `api/admin/`. Includes a thread-safe `WarmUpRateLimiter` (`MAX_WARMUPS_PER_MINUTE = 5`), one-time recovery on `INTEGRITY_TOKEN_PROVIDER_INVALID`, and `remediationEvents` driving Play `GET_INTEGRITY` / `GET_LICENSED` dialogs in `MainActivity`. Release tamper checks (`detectSecurityThreats`) terminate attached debuggers or repacked `FLAG_DEBUGGABLE` builds (`finishAffinity()`).
* **Window & Accessibility Scraping Protection (`ScreenSecurityPolicy` & `SensitiveAccessibilityGuard`):** Applies `WindowManager.LayoutParams.FLAG_SECURE` to `Fees`, `QuizPlay`, all 7 `Admin*` screens, and `Dashboard` (`PROFILE` tab, plus `ATTENDANCE` tab for admins). On Android 14+ (API 34+), marks those screens plus `Login` and `Signup` with `View.ACCESSIBILITY_DATA_SENSITIVE_YES` to block third-party accessibility services from reading credentials, OTPs, payment UTRs, and exam questions.
* **PII & Error Redaction (`SecurityUtils`):** `redactSensitiveText` strips Bearer tokens, JWTs, emails, IPv4 addresses, URLs, and `sparkingpathshala.in` hostnames. `isSafeUserErrorMessage`, `extractSafeHttpErrorMessage`, and `maskErrorMessage` block stack traces, SQL keywords, SSL internals, and library names. `opaquePrefsKeySuffix(identifier)` hashes user IDs to 24-hex-char SHA-256 prefixes in `SharedPreferences` keys.

### 7.2 Threat Model Summary (STRIDE)

| Threat Category | Attack Surface / Scenario | Client & Target Backend Mitigation |
| :--- | :--- | :--- |
| **Spoofing** | Forged login/quiz/payment mutations from tampered APKs or bots | Play Integrity Standard SHA-256 request-hash binding + `detectSecurityThreats()` + backend token verification (`[Planned]` Gradle `verifyReleaseSecurityConfig` guard) |
| **Tampering** | Offline slot quiz answer-key extraction or fee status manipulation | Server withholds `correct_option`/`explanation` until submission; Room DB encrypted with SQLCipher AES-256; authoritative server grading & UTR verification |
| **Repudiation** | Disputed minor consent or duplicate UTR fee claims | Consent timestamp + guardian OTP token on client (`[Planned]` backend Rule 10 identity audit & idempotent `(txnRefId, utrNumber)` `409 Conflict` enforcement) |
| **Information Disclosure** | Shared-device sibling snooping, HTTP cache leaks, accessibility scraping, backups | Composite `(userId, ...)` keys + non-downloaded logout purge; `no-store` HTTP policy; `FLAG_SECURE` + `ACCESSIBILITY_DATA_SENSITIVE_YES`; `allowBackup="false"` |
| **Denial of Service** | 401 request storms, OOM on large PDFs/Base64 uploads, SSE reconnect floods | Atomic `AuthSessionManager` lock; Okio streaming + 8 KB chunked Base64 + `RGB_565` subsampling; SSE exponential backoff (`1s–30s`) + foreground gate |
| **Elevation of Privilege** | Student invoking `/api/admin/*` routes or spoofing email-based RBAC | Legacy email RBAC hardcodes removed; server enforces role claims on every admin route; whitelisted notification deep-linking |

### 7.3 DPDP Act 2023, DPDP Rules 2025 & Play Families Compliance
* **Operative Deadline:** Operational duties under India's DPDP Rules, 2025 (G.S.R. 846(E))—including notice (Rule 3), safeguards (Rule 6), breach reporting (Rule 7), retention/erasure (Rule 8), and verifiable parental consent for children (Section 9 / Rule 10)—take full effect on **May 13, 2027**.
* **Client Minor Gate (`SignupScreen` + `AuthViewModel`):** Defaults `isMinor = true`, requiring verified guardian mobile OTP (`GuardianOtpUiState.Verified`) prior to registration. Provides accessible privacy notices (`LegalTermsDialog`) linking to `sparkingpathshala.in/privacy-policy` and `sparkingpathshala.in/terms`.
* **Zero-Telemetry Guest Mode:** `loginAsGuest("guest_local")` operates strictly locally with zero IP, geolocation, device profiling, targeted ads, or behavioral tracking (`guest_telemetry` permanently dropped in Room v14).
* **Right to Erasure & 7-Day Session Expiry:** `DELETE api/auth/delete-account` wipes `NotificationStateStore`, active session, all user Room rows, `filesDir/users/{uid}`, and `sparking_quiz_prefs` keys. `AppRepositoryImpl.getUser()` enforces 7-day automatic session expiration.

---

## 8. Sandboxing, FileProvider & Cloud Backup Exclusion `[Major]`

* **`FileProvider` ([file_paths.xml](file:///Users/sajjanmallik/Desktop/Android%20App/app/src/main/res/xml/file_paths.xml)):** Authority `com.sparkingpathshala.app.fileprovider`, `exported="false"`, `grantUriPermissions="true"`, strictly scoped to `users/` (`user_files`), `downloads/`, `homework/`, and `.` (`cache`). File sharing intents use explicit `Intent.FLAG_GRANT_READ_URI_PERMISSION`.
* **Backup & Device Transfer Exclusion ([AndroidManifest.xml](file:///Users/sajjanmallik/Desktop/Android%20App/app/src/main/AndroidManifest.xml), [backup_rules.xml](file:///Users/sajjanmallik/Desktop/Android%20App/app/src/main/res/xml/backup_rules.xml), [data_extraction_rules.xml](file:///Users/sajjanmallik/Desktop/Android%20App/app/src/main/res/xml/data_extraction_rules.xml)):** `android:allowBackup="false"`, and both `<cloud-backup>` and `<device-transfer>` explicitly exclude `root`, `file`, `database`, `sharedpref`, and `external`.
* **Cross-Profile Loopback Isolation:** Android 17 blocks loopback traffic between personal and work profiles by default; the client uses exclusively HTTPS to `api.sparkingpathshala.in` with zero loopback IPC.

---

## 9. Memory Management, Lifecycle, Notifications & Crash/Exit Telemetry

* **`[Major]` Foreground-Gated 3-Minute Notification Poller (`DashboardViewModel` + `AppForegroundMonitor`):**
  * `AppForegroundMonitor` tracks active activities via `Application.ActivityLifecycleCallbacks` (`startedActivities` `AtomicInteger` driving `isForeground` `StateFlow`).
  * `DashboardViewModel` applies `flatMapLatest` over `isAppInForeground`, running `delay(180_000L)` sync cycles strictly while foregrounded, canceling immediately on backgrounding, and running an immediate catch-up sync if returning after `>= 180,000 ms` elapsed.
  * Startup hygiene auto-purges homework older than 30 days and notifications older than 30 days or exceeding 100 items per user.
* **`[Major]` Persistent Notification Tombstones (`NotificationStateStore`):** Normalizes numeric Gson IDs (`"42.0"` -> `"42"`), parses ISO-8601/SQL timestamps, and tracks up to `500` deleted IDs, `500` read IDs, `clearedBeforeMs`, and `markedAllReadBeforeMs` per hashed user prefix in `sparking_notif_state_prefs`, preventing alert resurrection across restarts or offline syncs.
* **`[Minor]` Modern Trim Handling (`AppMemoryManager` + `BitmapMemoryCache`):** Responds to `TRIM_MEMORY_UI_HIDDEN`, `TRIM_MEMORY_BACKGROUND` (and higher trim levels), and `onLowMemory` by evicting `BitmapMemoryCache` (`androidx.collection.LruCache`, 1/8th heap bounded `4–16 MB`, 16-char MD5 keys) and `okHttpClient.connectionPool.evictAll()` with zero `System.gc()` calls.
* **`[Major]` Play Vitals Crash Reporting (`AppCrashHandler`) & Exit Telemetry:** Persists redacted crash stacks (`512 KB` cap on `filesDir/crash_reports.log`) and chains cleanly to `defaultHandler?.uncaughtException(...)`, preserving Google Play Vitals telemetry without Background Activity Launch (BAL) restart loops.
  * **`[Planned]` Android 17 `ApplicationExitInfo` Telemetry:** Because Android 17 `MemoryLimiter:AnonSwap` kills outlier processes without invoking `UncaughtExceptionHandler`, adding an API 30+ startup check in `SparkingPathshalaApplication` (`ActivityManager.getHistoricalProcessExitReasons`) to log redacted `MemoryLimiter:AnonSwap` / `REASON_LOW_MEMORY` records to `crash_reports.log` is planned.

---

## 10. Theme System, Visual Design Tokens & Android 17 Adaptive Layouts

### 10.1 Dynamic `ThemeMode` & Material 3 Color Schemes `[Major]`

`ThemeMode` (`SYSTEM`, `LIGHT`, `DARK`) is persisted under `theme_mode` in `app_prefs`, toggled via `ProfileScreen` (`AppearanceSettingsCard`), and observed reactively in `MainActivity` to update `SparkingPathshalaTheme(darkTheme)`, `window.setBackgroundDrawable(...)`, and light/dark system bar icons via `WindowCompat.getInsetsController`.

| Token Category | Light Mode (`LightColorScheme`) | Dark Mode (`DarkColorScheme`) | Hex Values (Light -> Dark) |
| :--- | :--- | :--- | :--- |
| **Primary / Brand** | `BrandPrimary` | Electric Blue | `#2563EB` -> `#3B82F6` |
| **Primary Container** | `BrandPrimaryContainer` / `#1E40AF` text | `BrandPrimaryDark` / `#DBEAFE` text | `#EFF6FF` -> `#1E3A8A` |
| **Secondary / Accent** | `BrandAccent` (`BrandAccentBg` `#FEF3C7`) | Warm Amber (`#78350F` container) | `#F59E0B` -> `#FBBF24` |
| **Tertiary / Success** | `StatusSuccess` | Mint Emerald | `#10B981` -> `#34D399` |
| **Error / Alert** | `StatusError` | Soft Rose | `#EF4444` -> `#F87171` |
| **Background / Canvas** | `SurfaceCanvasLight` (`BackgroundGradientLight`) | `SurfaceCanvasDark` (`BackgroundGradientDark`) | `#F8FAFC` -> `#090D16` |
| **Card Surface** | `SurfaceCardLight` / `SurfaceSubtleLight` | `SurfaceCardDark` / `#1F2937` | `#FFFFFF` (`#F1F5F9`) -> `#111827` (`#1F2937`) |
| **Borders** | `BorderSubtleLight` / `#CBD5E1` | Slate Borders | `#E2E8F0` -> `#374151` (`#1F2937`) |
| **Brand Ribbon Gradient** | `BrandGradient` (`BrandCrimson` -> `BrandRuby` -> `#BE123C`) | Shared horizontal crimson | `#881337 -> #9F1239 -> #BE123C` |

### 10.2 Typography, Shapes, Window Geometry & Android 17 Adaptive Blueprint `[Major]`

* **Typography (`Typography`):** Full 15-style Material 3 scale (`FontFamily.SansSerif`), spanning `displayLarge` (`32.sp` / `40.sp` line height, `Bold`) through `headlineMedium` (`19.sp`, `SemiBold`), `bodyLarge` (`15.sp`), and `labelSmall` (`11.sp`, `Medium`).
* **Shapes (`Shapes`):** `extraSmall = 6.dp`, `small = 10.dp`, `medium = 16.dp`, `large = 22.dp`, `extraLarge = 28.dp`.
* **Window & Launcher Branding:** `enableEdgeToEdge()`, Android 15+ `LAYOUT_IN_DISPLAY_CUTOUT_MODE_ALWAYS`, `android:enableOnBackInvokedCallback="true"`, `isForceDarkAllowed = false`, day/night starting themes ([values/themes.xml](file:///Users/sajjanmallik/Desktop/Android%20App/app/src/main/res/values/themes.xml) `#FFFFFF` / [values-night/themes.xml](file:///Users/sajjanmallik/Desktop/Android%20App/app/src/main/res/values-night/themes.xml) `#090D16`), adaptive icons in `mipmap-anydpi/` (`#D6D6D6` background, Android 13+ monochrome vector), and `drawable-nodpi/brand_logo.png`.
* **Android 17 (`targetSdk = 37`) Mandatory Large-Screen Resizability:** On displays `>= 600dp` smallest width (tablets, unfolded foldables, desktop windowing), Android 17 ignores `screenOrientation`, `resizeableActivity="false"`, and aspect-ratio locks (with the Android 16 opt-out removed). Current `DashboardScreen` uses `NavigationBar` + `ModalNavigationDrawer` across all widths; **`[Planned]`** adaptive `WindowSizeClass` breakpoints will swap `NavigationBar` for a `NavigationRail` at `>= 600dp` and constrain single-pane forms (`LoginScreen`, `SignupScreen`, `FeesScreen`) to `widthIn(max = 600.dp)`.
* **IME Rotation Behavior (Android 17):** Android 17 does not automatically restore the soft keyboard after unhandled configuration changes; Compose handles layout resizes smoothly without Activity recreation.

---

## 11. UI Components, Navigation & Core UX Flows

### 11.1 Component Library `[Minor]`
* **Modular Theme Primitives (`ui/theme/`):**
  * [AppButtons.kt](file:///Users/sajjanmallik/Desktop/Android%20App/app/src/main/java/com/sparkingpathshala/app/ui/theme/AppButtons.kt): `AppPrimaryButton`, `AppOutlinedButton`, `AppCircleIconButton` (spring press motion via `rememberPressMotionState`, optional badges).
  * [AppCards.kt](file:///Users/sajjanmallik/Desktop/Android%20App/app/src/main/java/com/sparkingpathshala/app/ui/theme/AppCards.kt): `AppScreenBackground`, `AppCard`, `SparkingIconBox`.
  * [AppMedia.kt](file:///Users/sajjanmallik/Desktop/Android%20App/app/src/main/java/com/sparkingpathshala/app/ui/theme/AppMedia.kt): `AsyncBase64Image` (background `Dispatchers.IO` decode into `BitmapMemoryCache` with `RGB_565` subsampling to `384 px`).
  * [AppTextFields.kt](file:///Users/sajjanmallik/Desktop/Android%20App/app/src/main/java/com/sparkingpathshala/app/ui/theme/AppTextFields.kt): `AppTextField`.
  * [LegalTermsDialog.kt](file:///Users/sajjanmallik/Desktop/Android%20App/app/src/main/java/com/sparkingpathshala/app/ui/theme/LegalTermsDialog.kt): Tabbed modal (`Privacy`, `Terms`, `Data Consent`) linking to `sparkingpathshala.in`.
* **Shared UX Widgets ([CommonComponents.kt](file:///Users/sajjanmallik/Desktop/Android%20App/app/src/main/java/com/sparkingpathshala/app/ui/common/CommonComponents.kt)):** `LogoutConfirmationDialog`, `DeleteAccountConfirmationDialog`, `EmptyStateView`, `RequiredFieldLabel`, `isClassMatch`, and `getDirectorySize`.

### 11.2 Navigation, Role Adaptation & Core UX Flows `[Major]`

```mermaid
flowchart TD
    Launch["Cold Start (Theme.SparkingPathshala.Starting -> Frame-1 Handoff)"] --> Splash["SparkingSplashScreen (1.2s Halo Pulse + Spring Icon)"]
    Splash -->|is_logged_in = true| Dash["DashboardScreen"]
    Splash -->|is_logged_in = false| Login["LoginScreen (SensitiveAccessibilityGuard)"]

    Login <--> Signup["SignupScreen (DPDP Under-18 Age Gate + Guardian OTP + Guard)"]
    Login & Signup -->|Explore as Guest| Dash

    Dash -->|Student BottomBar| SBar["HOME · MATERIAL · HOMEWORK · QUIZ · PROFILE"]
    Dash -->|Admin BottomBar| ABar["HOME · MATERIAL · HOMEWORK · ATTENDANCE (AdminRecords) · PROFILE"]
    Dash -->|Guest BottomBar| GBar["HOME · QUIZ · MATERIAL · PROFILE"]

    Dash -->|Student Subscreens| SSubs["Fees [FLAG_SECURE + ZXing QR] · Results · Attendance · OnDemand · Downloads · PremiumMaterial · QuizList -> QuizPlay [FLAG_SECURE] · Notifications"]
    Dash -->|Admin Subscreens| ASubs["AdminApprovals · AdminStudents · AdminRecords · AdminQuizzes · AdminStudyMaterial · AdminEnquiries (SSE) · AdminHomework [All FLAG_SECURE]"]
    SSubs -->|Notification Tap| Target["Screen.resolveNotificationTarget() -> NavRoute or DashboardTab"]
```

* **Role-Adaptive Navigation & 3-Tier Back Handling `[Major]`:** `DashboardScreen` swaps visible `NavigationBarItem` sets across `student`, `admin`/`billing_admin`/`owner`, and `guest`. Back press cascades: close `ModalNavigationDrawer` -> return to `HOME` tab -> double-back toast exit. Network restoration via `ConnectivityManager.NetworkCallback` triggers silent background `syncAll()`.
* **Whitelisted Notification Deep-Linking `[Minor]`:** `Screen.resolveNotificationTarget(rawRoute)` maps normalized tokens (`fees`/`fee`/`payments`/`payment`, `results`/`result`/`marks`/`scores`, `attendance`/`attendance_tab`, `homework`/`homework_tab`, `doubts`/`doubt`/`ondemand`, `downloads`/`download`, `premium`/`premium_material`, `quiz`/`quiz_list`/`quizzes`, `library`/`material`/`materials`/`study_material` -> `DashboardTab(MATERIAL)`, `profile` -> `DashboardTab(PROFILE)`) and safely falls back to `DashboardTab(HOME)`.
* **SMS OTP Protection Compliance (`SignupScreen`) `[Major]`:** Android 17 delays SMS OTPs by 3 hours for apps targeting API 37 that use general SMS read permissions. The app never requests `READ_SMS` or `RECEIVE_SMS`; guardian OTP uses manual entry (compatible with Play Services SMS Retriever / SMS User Consent API if added).
* **3-Tier Offline Practice Quiz UX `[Major]`:** Practice quizzes (`practice_*`) attempt remote generation (`POST api/student/quiz/practice`, 3-second timeout), fall back to cached Room offline banks (`offline_bank_${class}_${subject}`), and finally draw from local NCERT/CBSE [QuestionBank.kt](file:///Users/sajjanmallik/Desktop/Android%20App/app/src/main/java/com/sparkingpathshala/app/data/local/QuestionBank.kt) tracked via `sparking_quiz_prefs`. Graded slot quizzes disallow offline grading and submit authoritatively to `POST api/student/quiz/submit`.
* **Fees & ZXing UPI QR Workflow (`FeesScreen`) `[Major]`:** [FeesScreen.kt](file:///Users/sajjanmallik/Desktop/Android%20App/app/src/main/java/com/sparkingpathshala/app/ui/fees/FeesScreen.kt) reads `institutionUpiConfig` from `GET api/app-version`, computes carry-over balances across the 12-month ledger, renders a real scannable ZXing QR matrix (`QRCodeWriter`, `ErrorCorrectionLevel.M`), launches UPI intent apps (`upi://pay?...`), exports CSVs, and submits manual 12-digit UTRs via `POST api/payments/verify`. *(Target `Pending Verification` offline state machine below reflects the **`[Planned]`** Room v15 + backend reconciliation workflow; current UI maps `Paid`, `Partially Paid`, `Adjusted / Waiver`, `Pending Approval`/`Pending`, `Rejected`, and `Unpaid`.)*

```mermaid
stateDiagram-v2
    [*] --> Unpaid
    Unpaid --> PendingVerification : "[Planned] Student pays via ZXing QR / UPI Intent & submits UTR (POST api/payments/verify)"
    PendingVerification --> Paid : Admin verifies full UTR payment
    PendingVerification --> PartiallyPaid : Admin verifies partial UTR payment
    PendingVerification --> Unpaid : Admin rejects invalid/unmatched UTR (with remarks)
    PartiallyPaid --> PendingVerification : Student submits balance UTR
    Unpaid --> AdjustedWaiver : Admin applies scholarship or fee waiver
    PartiallyPaid --> AdjustedWaiver : Admin waives remaining balance
```

---

## 12. REST, Streaming, Multipart & SSE API Contracts

All traffic targets `https://api.sparkingpathshala.in/` with Bearer JWT in `@Header("Authorization")` on authenticated endpoints.

| Domain | Method & Path | Params / Request Body | Response / Protocol | Importance |
| :--- | :--- | :--- | :--- | :--- |
| **Auth** | `POST api/auth/login` | `LoginRequest(email, password)` | `AuthResponse(token, user)` | **`[Major]`** |
| | `POST api/auth/signup` | `SignupRequest(name, email, class, classSelection, mobile, password, parentsMobile?, isMinor, guardianConsentVerified, guardianOtpToken?, consentTimestamp?)` | `SimpleMessageResponse` | **`[Major]`** |
| | `POST api/auth/guardian-otp/send` & `/verify` | `GuardianOtpSendRequest` / `GuardianOtpVerifyRequest` | `SimpleMessageResponse` / `GuardianOtpVerifyResponse(verified, consentToken)` | **`[Major]`** |
| | `PUT api/auth/update-password`, `DELETE api/auth/delete-account` | `UpdatePasswordRequest` / Bearer only | `SimpleMessageResponse` | **`[Major]`** |
| **System** | `GET api/app-version` | Public (only cacheable endpoint) | `AppVersionResponse(latestVersionCode, latestVersionName, minSupportedVersionCode, forceUpdate, sessionLifetimeDays, upiVpa, upiPayeeName)` | **`[Major]`** |
| **Dashboard** | `GET api/student/dashboard` | `?updatedAfter&limit` | `DashboardResponse(attendance, results, fees)` | **`[Major]`** |
| **Library** | `GET api/library/resources/{category}` & `api/admin/library/resources` | `?page&limit` | `LibraryResourcesResponse` | **`[Major]`** |
| | `GET api/library/resources/{id}/download` | `@Streaming` | Binary `ResponseBody` stream or streamed legacy JSON Base64 | **`[Major]`** |
| | `POST api/library/resources`, `PUT/DELETE api/admin/library/resources/{id}` | `@Multipart` (`title, category, classSelection, subject, fileSize, allowedEmails?, file`) + JSON fallback (`UploadStudyMaterialRequest`), `UpdateLibraryResourceRequest` | `SimpleMessageResponse` | **`[Major]`** |
| **Homework** | `GET api/student/homework` & `api/admin/homework` | `?page&limit&updatedAfter` | `StudentHomeworkResponse` / `AdminHomeworkResponse` | **`[Major]`** |
| | `POST api/admin/homework`, `PUT/DELETE .../homework/{id}` | `@Multipart` (`class, subject, topic?, question_text?, assigned_date, file?`) + JSON fallback (`CreateHomeworkRequest`), `UpdateHomeworkRequest` | `SimpleMessageResponse` | **`[Major]`** |
| **Quizzes** | `GET api/student/quiz/active`, `POST api/student/quiz/submit` | Bearer / `SubmitQuizRequest(quizId, quiz_id, answers)` | `ActiveQuizResponse` / `SubmitQuizResponse(score, totalQuestions, questions)` | **`[Major]`** |
| | `POST api/student/quiz/practice`, `GET api/student/quiz/history` | `PracticeQuizRequest(class, subject, numQuestions)` | `ActiveQuizResponse` / `QuizHistoryResponse` | **`[Minor]`** |
| | `GET api/admin/quizzes`, `POST .../quiz/manual`, `.../quiz/generate-ai`, `DELETE .../quizzes/{id}` & `.../quiz/{id}`, `POST .../launch`, `.../launch-multiple`, `POST .../quiz/refresh-fallback-bank`, `GET .../quiz/fallback-bank-stats` | `ManualQuizRequest`, `AiQuizRequest`, `LaunchMultipleQuizzesRequest`, `RefreshFallbackBankRequest` | `AdminQuizzesResponse`, `SimpleMessageResponse`, `FallbackBankStatsResponse` | **`[Major]`** |
| **Doubts** | `GET api/doubts/student`, `api/admin/doubts`, `api/doubts/{id}/replies` | Bearer | `DoubtsListResponse` / `DoubtRepliesResponse` | **`[Minor]`** |
| | `POST api/doubts`, `POST api/doubts/{id}/replies` | `@Multipart` (`title?, subject?, message, file?`) + JSON fallback (`DoubtRequest` / `DoubtReplyRequest`) | `SimpleMessageResponse` | **`[Minor]`** |
| | `PUT api/admin/doubts/{id}/status`, `DELETE api/admin/doubts/{id}` | `UpdateDoubtStatusRequest(status)` | `SimpleMessageResponse` | **`[Minor]`** |
| **Payments** | `POST api/payments/initialize` | `InitializePaymentRequest(month, amount)` | `InitializePaymentResponse(txnRefId, upiUri?, upiVpa?, upiPayeeName?)` | **`[Major]`** |
| | `POST api/payments/verify` | `VerifyPaymentRequest(txnRefId, utrNumber)` (`[Planned]` `Idempotency-Key` header) | `SimpleMessageResponse` (`[Planned]` idempotent `200` / `409 Conflict` on cross-txn UTR reuse) | **`[Major]`** |
| | `GET api/payments/transactions` | Bearer | `List<TransactionResponse>` | **`[Major]`** |
| **Notifications** | `GET api/notifications` | `?page&limit&updatedAfter` | `NotificationsListResponse(notifications, unreadCount)` | **`[Minor]`** |
| | `POST api/admin/notifications/send`, `PUT .../read`, `.../read-all`, `DELETE .../notifications/{id}`, `.../clear-all` | `SendCustomNotificationRequest` | `SimpleMessageResponse` | **`[Minor]`** |
| **Admin Ops** | `GET api/admin/students`, `pending-students`, `records/{type}` | `?page&limit&updatedAfter` | `AdminStudentsResponse`, `PendingStudentsResponse`, `AdminRecordResponse` | **`[Major]`** |
| | `POST/PUT/DELETE api/admin/{students, approve-student, reject-student, records/{type}}` | `AdminRecordRequest`, `UpdateStudentRequest`, `UpdateStudentStatusRequest` | `SimpleMessageResponse` | **`[Major]`** |
| **Enquiries & SSE** | `GET api/enquiries`, `PUT api/enquiries/{id}/status`, `DELETE api/enquiries/{id}` | `UpdateEnquiryRequest(status, remarks?)` | Raw array or `{enquiries: [...]}` / `SimpleMessageResponse` | **`[Minor]`** |
| | `GET api/enquiries/stream` | `Accept: text/event-stream`, `Cache-Control: no-store`, `Last-Event-ID`, `readTimeout(0)` | SSE stream (`id:`, `retry:`, `data: reload`), backoff `1s–30s`, stops on `401`/`403` & foreground leave | **`[Minor]`** |

---

## 13. Backend Architecture Requirements & Compliance Obligations

Because the server codebase resides outside this repository, production security, reliability, and statutory compliance depend on the external backend satisfying these contracts:

1. **`[Major]` Server-Side Play Integrity & RBAC Verification:** Verify `X-Play-Integrity-Token` and `X-Play-Integrity-Hash` via Google's Play Integrity API on sensitive mutations (`api/auth/login`, `api/auth/delete-account`, `api/payments/*`, `api/student/quiz/submit`, `api/admin/*`), enforce JWT lifetimes `<= 7` days, and authorize every `/api/admin/*` route strictly from server-side role claims.
2. **`[Major]` DPDP Act §9 & Rule 10 Verifiable Parental Consent (Enforceable May 13, 2027):**
   * **Verified Adult Identity (Beyond Standalone SMS OTP):** Under Section 9(1) and Rule 10 of the DPDP Rules, 2025, a standalone OTP sent to a self-entered `parentsMobile` only proves handset possession, not adulthood or guardianship. Before approving a minor account, the backend should verify adult identity via either:
     1. Reliable parent identity and age details already verified and held by Sparking Pathshala during institutional admission; or
     2. An authorized virtual token mapped to identity/age (such as DigiLocker) issued by an authorized entity.
   * **Data Minimization, Withdrawal & Breach Readiness:** Persist only the verified-adult boolean, verification method (`INSTITUTION_RECORD` or `DIGILOCKER_TOKEN`), privacy notice version, consent timestamp, and audit hash—never raw ID scans. Support parent consent withdrawal, adult re-consent at age 18, and breach reporting workflows (notify affected principals and the Data Protection Board without delay, with a detailed Board report within 72 hours, alongside CERT-In's 6-hour cyber incident reporting requirement).
3. **`[Major]` Native `multipart/form-data`, Binary Streaming & Legacy `16 MB` Fallback Limit:** Serve `GET api/library/resources/{id}/download` as raw binary streams and accept native `multipart/form-data` (up to `20 MB`) on upload endpoints. Because the client's Base64 JSON fallback allows up to `10 MB` binary (~`13.3 MB` after Base64 inflation), legacy Express routes without `multer` must configure `express.json({ limit: '16mb' })` and align Cloudflare's body ceiling to avoid HTTP `413` failures.
4. **`[Major]` Quiz Answer Key Withholding & Authoritative Grading:** `GET api/student/quiz/active` must omit `correct_option` and `explanation` while `attempted == false`, revealing them exclusively in `POST api/student/quiz/submit`.
5. **`[Major]` Manual UTR State Machine & Idempotency:** Persist verification status server-side upon `POST api/payments/verify`, enforce uniqueness on `utrNumber` across transactions (`409 Conflict` on cross-transaction reuse), return `200 OK` idempotently on retries of the same `(txnRefId, utrNumber)`, and expose admin approve/reject transitions with remarks.
6. **`[Major]` Pagination & `updatedAfter` Delta Filtering:** Index and filter `student/dashboard`, `student/homework`, `admin/homework`, `notifications`, `admin/students`, and `admin/records/{type}` on `page`, `limit`, and ISO-8601 `updatedAfter`.
7. **`[Major]` Future Payments & Push Evolution:** Migrate manual UTR reconciliation to webhook-verified payment gateways and supplement 3-minute foreground polling with Firebase Cloud Messaging (FCM).

---

## 14. Build System, Release Guardrails & CI/CD Engineering

### 14.1 Build Configuration & Strict Quality Gates `[Major]`
* **SDK & Compiler ([app/build.gradle](file:///Users/sajjanmallik/Desktop/Android%20App/app/build.gradle), [gradle.properties](file:///Users/sajjanmallik/Desktop/Android%20App/gradle.properties)):** `compileSdk = 37`, `minSdk = 26`, `targetSdk = 37`, `versionCode = 33`, `versionName = "3.3"`, Kotlin `JVM_17` with `allWarningsAsErrors = true`, Android Lint with `abortOnError = true` and `warningsAsErrors = true`.
* **R8 & Packaging:** `minifyEnabled = true`, `shrinkResources = true`, `android.enableR8.fullMode=true`, `android.enableResourceOptimizations=true`, `android.enableResourceShrinking=true`, `ndk { debugSymbolLevel = 'FULL' }`, `-repackageclasses 'com.sparkingpathshala.app.a'`, and `0` ProGuard `-dontwarn` suppressions in [proguard-rules.pro](file:///Users/sajjanmallik/Desktop/Android%20App/app/proguard-rules.pro). Release signing uses `v1SigningEnabled = false`, `v2SigningEnabled = true` (`sparkingpathshala.jks`).
* **Key Dependencies `[Minor]`:** `core-ktx:1.19.1`, `core-splashscreen:1.2.0`, `profileinstaller:1.4.1`, `lifecycle-*:2.11.1`, `activity-compose:1.13.0`, `compose-bom:2026.09.00`, `navigation-compose:2.10.2`, `room-*:2.8.5`, `retrofit:3.0.0`, `gson:2.15.0`, `okhttp:5.5.1`, `kotlinx-coroutines-android:1.11.0`, `datastore-preferences:1.3.0`, `tink-android:1.24.0`, `sqlcipher-android:4.20.0`, `sqlite-ktx:2.7.1`, `play:integrity:1.6.0`, `zxing:core:3.5.4`.
* **Lint Exception:** [lint.xml](file:///Users/sajjanmallik/Desktop/Android%20App/app/lint.xml) isolates a single `GradleDependency` ignore to `androidx.compose:compose-bom` because `2026.11.01` requires SDK `37.1` while the build host runs SDK `37.0`.

### 14.2 `[Planned]` Gradle Release Security Guardrail (`app/build.gradle`) `[Major]`

Currently `PLAY_INTEGRITY_PROJECT_NUMBER` defaults to `"0"` in `app/build.gradle` when unset in `System.getenv` or `local.properties` (causing `PlayIntegrityManager.attestAction` to return `AttestationResult.Unavailable`). Adding the guardrail task below is planned so release artifacts cannot ship with `0L`:

```groovy
tasks.register("verifyReleaseSecurityConfig") {
    doLast {
        def projectNumber = (
            System.getenv("PLAY_INTEGRITY_PROJECT_NUMBER")
                ?: localProps.getProperty("PLAY_INTEGRITY_PROJECT_NUMBER")
                ?: "0"
        ).trim().toLong()
        if (projectNumber <= 0L) {
            throw new GradleException(
                "Release build blocked: PLAY_INTEGRITY_PROJECT_NUMBER must be a positive Google Cloud project number."
            )
        }
    }
}
```

### 14.3 `[Planned]` Target CI/CD Release Pipeline Blueprint `[Minor]`

1. **PR Quality Gate:** `./gradlew testDebugUnitTest lintDebug` (zero Kotlin warnings, zero Lint warnings, all `107` JVM unit tests passing).
2. **Instrumentation & Adaptive Gate:** Execute `LoginFlowTest` and `QuizFlowTest` on API 26 phone + API 37 tablet/foldable emulators.
3. **Signed Release Gate:** Inject `PLAY_INTEGRITY_PROJECT_NUMBER` and keystore secrets from CI vault -> run `verifyReleaseSecurityConfig bundleRelease` -> archive R8 `mapping.txt` and native debug symbols -> upload signed AAB to Google Play Internal Testing.

---

## 15. Non-Functional Budgets, Verification Matrix & Known Limitations

### 15.1 Operational Performance & Reliability Budgets `[Minor]`

| Metric | Target Budget | Current / Target Enforcing Mechanism |
| :--- | :--- | :--- |
| **Cold Start to Frame-1** | Under 1,200 ms on 2 GB RAM devices | `core-splashscreen:1.2.0` (`setKeepOnScreenCondition { false }`) + `profileinstaller:1.4.1` + async Tink/DB init |
| **Bitmap Cache Footprint** | 4–16 MB (1/8th heap cap) | `BitmapMemoryCache` (`LruCache`) + `RGB_565` subsampling + `AppMemoryManager` trim eviction |
| **Streaming File Download Heap** | Flat (~8 KB chunk buffer) | Okio `@Streaming` disk pipe + `streamBase64FieldFromJsonReader` |
| **Dashboard Sync Debounce** | Minimum 3,000 ms between syncs | `dashboardSyncMutex` + `updatedAfter` delta cursors |
| **Background Battery / Radio Impact** | Zero polling while backgrounded | `AppForegroundMonitor` + `flatMapLatest` `180,000 ms` foreground-only poller + foreground-gated SSE |
| **Crash Log Cap** | Maximum 512 KB on disk | Rolling truncation in `AppCrashHandler` + PII redaction (`[Planned]` `ApplicationExitInfo` logger) |

### 15.2 Verification Matrix & Open Action Items

| Area | Verification Scope & Test Suites | Importance | Recorded Status (Build v33 / `d84696e`) |
| :--- | :--- | :--- | :--- |
| **Security & Crypto** | `SecurityUtilsAndSessionTest` (9), `SecurePreferencesAndRecoveryTest` (5) | **`[Major]`** | **14/14 passing** in `app/build/test-results/testDebugUnitTest/*.xml`: `v3:` Keystore GCM encryption, no CBC/ECB downgrade, URL/IP/JWT/SQL redaction, Tink DataStore AEAD & corruption recovery, SQLCipher migration + recovery, atomic 401 HTTP cache eviction, Vitals-chained crash handler. |
| **Database & Quiz/SSE** | `DatabaseMigrationAndScopingTest` (3), `SlotQuizAndSseTest` (2) | **`[Major]`** | **5/5 passing** in `app/build/test-results/testDebugUnitTest/*.xml`: real SQLite `MIGRATION_12_13` & `MIGRATION_13_14` verification against `13.json`/`14.json`, sibling isolation, slot quiz answer withholding (`-1`), SSE backoff (`1s–30s`). |
| **DPDP Privacy & Integrity** | `GuardianConsentAndIntegrityTest` (5) | **`[Major]`** | **5/5 passing** in `app/build/test-results/testDebugUnitTest/*.xml`: minor guardian OTP gate, guest zero-telemetry enforcement, Play Integrity SHA-256 request hash binding, `WarmUpRateLimiter`, sensitive route matcher. |
| **Lifecycle, Streaming & Repo** | `DashboardPollingAndLifecycleTest` (1), `StreamingFileIoAndNavigationTest` (6), `RepositoryTest` (75), `MockInterceptorTest` (1) | **`[Major]`** | **83/83 passing (`107` total unit tests)** in `app/build/test-results/testDebugUnitTest/*.xml`: 3m (`180_000L`) foreground polling + catch-up sync, Okio streaming + chunked Base64 + multipart/JSON fallback, `NotificationStateStore` persistence, whitelisted notification routing, strict RBAC, server-configured UPI config, reflection-free `ViewModelFactory`. |
| **Instrumentation UI Tests** | `LoginFlowTest` (1), `QuizFlowTest` (1), `FakeAppRepository` | **`[Minor]`** | Present under `app/src/androidTest/`; requires a connected Android device/emulator to execute. |
| **Open Action Items (`[Planned]`)** | Room v15 `Pending Verification` + `Idempotency-Key`, `WindowSizeClass`/`NavigationRail` 600dp+ adaptive UI, `ApplicationExitInfo` startup logger, `AuthSessionManager` active SSE cancellation, `verifyReleaseSecurityConfig` Gradle task, CI/CD workflow, backend Rule 10 identity verification, FCM push & gateway webhooks, `README.md` sync | **`[Major]` / `[Minor]`** | Documented as `[Planned]` targets across Sections 5, 6, 9, 10, 11, 13, and 14; `README.md` also retains legacy `Phase0SecurityTest` and `AdminGuestUsersScreen` references pending cleanup. |
