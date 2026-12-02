# Sparking Pathshala — Comprehensive System Design Document (SDD)
**System Architecture, Frontend, Backend Contracts, UI/UX, Themes, Security & API Blueprint**  
**Version:** 3.2 (Build Code: 32) | **Platform:** Android Native (`minSdk = 26`, `targetSdk = 37`, `compileSdk = 37`)  
**Namespace:** `com.sparkingpathshala.app` | **Base Domain:** `https://api.sparkingpathshala.in`  
**Toolchain:** Gradle `9.9.3` · AGP `9.5.3` · Kotlin Compose `2.4.21` · KSP `2.3.14` · JVM `17`  
**Classification:** Current Codebase Specification (`Major` / `Minor` Priority Tagged) | **Updated:** November 30, 2026

> **Scope Note `[Major]`:** Only the Android client, build/resource configurations, tests, and compliance/store documentation live inside this repository. The backend services behind `https://api.sparkingpathshala.in` reside externally; backend requirements and assumptions documented here are derived strictly from the client API contracts in `ApiService.kt`, `Models.kt`, and `NetworkClientFactory.kt`.

---

## Table of Contents
1. [Executive Summary & Change Classifications](#1-executive-summary--change-classifications)
2. [High-Level End-to-End Architecture](#2-high-level-end-to-end-architecture)
3. [Repository & Package Organization](#3-repository--package-organization)
4. [Frontend Software Architecture & DI](#4-frontend-software-architecture--di)
5. [Data Layer & Encrypted Persistence (`Room v13` + `SQLCipher`)](#5-data-layer--encrypted-persistence-room-v13--sqlcipher)
6. [Network Engine, Edge Resiliency & Streaming Transfers](#6-network-engine-edge-resiliency--streaming-transfers)
7. [Security, Cryptography, Attestation & Statutory Compliance](#7-security-cryptography-attestation--statutory-compliance)
8. [Sandboxing, FileProvider & Cloud Backup Exclusion](#8-sandboxing-fileprovider--cloud-backup-exclusion)
9. [Memory Management, Lifecycle & Crash Handling](#9-memory-management-lifecycle--crash-handling)
10. [Theme System & Visual Design Tokens](#10-theme-system--visual-design-tokens)
11. [UI Components & UX Architecture](#11-ui-components--ux-architecture)
12. [REST, Streaming, Multipart & SSE API Contracts](#12-rest-streaming-multipart--sse-api-contracts)
13. [Backend Architecture Requirements & Known Gaps](#13-backend-architecture-requirements--known-gaps)
14. [Build System, Strict Quality Gates & Release Engineering](#14-build-system-strict-quality-gates--release-engineering)
15. [Verification Matrix & Known Limitations](#15-verification-matrix-known-limitations)

---

## 1. Executive Summary & Change Classifications

**Sparking Pathshala** is an offline-first K–12 academic coaching and institutional governance Android client serving Grades 1–12 across budget (2 GB RAM) through flagship Android devices.

* **`[Major]` Hardware-Encrypted Persistence & Shared-Device Isolation:** Migrated non-destructively from unencrypted Room v12 to **Room v13** (`MIGRATION_12_13`) backed by **SQLCipher `4.20.0`** with a 256-bit Tink AEAD passphrase stored in **Jetpack DataStore** (`SecurePreferencesStore`), plus composite `(userId, ...)` primary keys isolating sibling data and offline downloads on shared smartphones.
* **`[Major]` Zero-OOM File Transfers & Battery-Safe Foreground Sync:** Replaced in-memory Base64 JSON downloads and Base64 image strings with Retrofit `@Streaming` + Okio disk piping (with chunked Base64 JSON fallback) and `@Multipart` streaming uploads; replaced 12-second continuous polling (`12_000L`) with a 3-minute (`180_000L`) foreground-only updater gated on `AppForegroundMonitor.isForeground`.
* **`[Major]` Cryptography, Integrity & DPDP Act §9 Hardening:** Removed `v2:`/AES-ECB/plaintext fallbacks (enforcing hardware Keystore AES-256-GCM `v3:` only), replaced client root/`su` heuristics with **Play Integrity Standard** request hash binding, added `FLAG_SECURE` to `QuizPlay`, removed email-based RBAC backdoors and hardcoded personal UPI VPAs, eliminated guest IP/location/device telemetry, and added minor age-gate + guardian OTP verification.
* **`[Minor]` Hygiene, Theme Clarity & Code Organization:** Removed `System.gc()`, deprecated `TRIM_MEMORY_RUNNING_*` branches, BAL-violating crash auto-restart loops, blanket Lint/compiler suppressions, consolidated admin screens under `ui/admin/`, extracted `NetworkClientFactory`, moved `ViewModelFactory` into `di/`, grouped unit tests by domain, and enabled strict `allWarningsAsErrors` + `warningsAsErrors`.

---

## 2. High-Level End-to-End Architecture

```mermaid
flowchart TD
    subgraph Client["Android Native Client (com.sparkingpathshala.app)"]
        UI["Jetpack Compose UI (Material 3 / Edge-to-Edge)"]
        VM["AuthViewModel & DashboardViewModel (StateFlow / UDF)"]
        DI["di.ViewModelFactory (Type-safe DI)"]
        Repo["AppRepositoryImpl (SSOT, Sync Mutex, Delta Cursors)"]
        Room["Room v13 + SQLCipher AES-256 (WAL Mode)"]
        Tink["SecurePreferencesStore (DataStore + Tink AEAD)"]
        HSM["SecurityUtils (Keystore AES-256-GCM v3 Only)"]
        Net["NetworkClientFactory (OkHttp 5.5.1 + Retrofit 3.0.0)"]
        Life["Core Monitors (Foreground, Memory, CrashHandler)"]
    end

    subgraph Edge["Cloudflare Edge Perimeter (Inferred via Interceptors)"]
        WAF["WAF / Bot Shield & Universal SSL (TLS 1.3 + CT)"]
        CF52x["HTML Challenge / HTTP 520-526 JSON Normalization"]
    end

    subgraph Backend["External Backend Services (api.sparkingpathshala.in)"]
        AuthSvc["Auth, RBAC, Erasure & Guardian OTP"]
        AcadSvc["Dashboard, Homework, Attendance & Results"]
        QuizSvc["Slot Quiz, Practice AI Quiz & Server Grading"]
        LibSvc["Study Material Streaming & Multipart Upload"]
        PaySvc["UPI Ledger Init & Manual UTR Verification"]
        NotifSvc["Notifications & Enquiries SSE Stream"]
    end

    UI -->|Events| VM
    VM -->|StateFlow| UI
    DI -->|Constructs| VM
    VM -->|Coroutines| Repo
    Repo -->|Encrypted SQLite| Room
    Repo -->|Token Encryption| HSM
    Room -->|256-bit Key| Tink
    Repo -->|REST / Streaming / Multipart / SSE| Net
    Life -.->|3m Foreground Gate / Trim / Vitals| VM
    Life -.->|ConnectionPool Evict| Net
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

Organized strictly by architectural layer, runtime usage, and domain ownership:

| Path | Importance | Purpose |
| :--- | :--- | :--- |
| `app/src/main/java/com/sparkingpathshala/app/SparkingPathshalaApplication.kt` | **`[Major]`** | Process bootstrap: installs `AppCrashHandler`, `AppForegroundMonitor`, `PlayIntegrityManager.warmUp`, initializes SQLCipher `AppDatabase`, `NetworkClientFactory`, `AppMemoryManager`, `AppRepositoryImpl`, and `SecurePreferencesStore`. |
| `app/src/main/java/com/sparkingpathshala/app/MainActivity.kt` | **`[Major]`** | Single-Activity Compose host: edge-to-edge + display cutout setup, release tamper detection, `FLAG_SECURE` destination guard, hoisted `currentTab`, NavHost routes, 401 expiration listener, and notification target dispatch. |
| `.../di/ViewModelFactory.kt` | **`[Major]`** | Explicit type-safe `ViewModelProvider.Factory` using `isAssignableFrom` + `modelClass.cast(...)`. |
| `.../core/` (`AuthSessionManager`, `AppForegroundMonitor`, `AppMemoryManager`, `BitmapMemoryCache`, `AppCrashHandler`) | **`[Major]`** | Runtime lifecycle, session revocation + user-scoped disk wipe, foreground state tracking, bounded LruCache (`4–16 MB`), redacted crash logs chained to OS Vitals. |
| `.../security/` (`SecurityUtils`, `SecurePreferencesStore`, `PlayIntegrityManager`) | **`[Major]`** | Keystore AES-256-GCM (`v3:`), DataStore + Tink AEAD keyset management, Play Integrity tokens/request hashes, URL/token/SQL error redaction. |
| `.../data/local/` (`AppDatabase`, `Entities`, `DatabaseEncryptionHelper`, `QuestionBank`) | **`[Major]`** | Room v13 schema, 10 user-scoped DAOs, SQLCipher passphrase factory + legacy plaintext export, `MIGRATION_12_13`, offline CBSE fallback questions. |
| `.../data/remote/` (`NetworkClientFactory`, `ApiService`, `Models`) | **`[Major]`** | Hardened OkHttp interceptor pipeline, Retrofit API interfaces (`@Streaming`, `@Multipart`, paginated/delta queries), Gson DTOs. |
| `.../data/repository/AppRepository.kt` | **`[Major]`** | Single source of truth repository orchestrating Room flows, sync mutex/retries, streaming file I/O, per-user delta cursors, and server-authoritative slot quiz grading. |
| `.../utils/` (`FileUtils`, `DateUtils`, `AppConstants`) | **`[Minor]`** | Okio streaming downloads, chunked Base64 JSON fallback decoder, multipart body builders, `RGB_565` subsampling, IST formatters, class/subject constants. |
| `.../ui/theme/` (`Theme.kt`, `HybridComponents.kt`) | **`[Major]`** | Material 3 Light/Dark color schemes, typography, shapes, gradients, GlassCard, realistic buttons, `NeumorphicTextField`, `AsyncBase64Image`, `SparkingLegalModal`. |
| `.../ui/common/` (`CommonComponents.kt`), `.../ui/navigation/` (`Navigation.kt`) | **`[Minor]`** | Shared confirmation modals, `EmptyStateView`, `RequiredFieldLabel`, whitelisted `Screen.resolveNotificationTarget(...)`. |
| `.../ui/auth/`, `.../ui/dashboard/` (`DashboardScreen`, `DashboardViewModel`, `components/`) | **`[Major]`** | Login, DPDP §9 minor-consent Signup, Guest entry, Drawer + role-adaptive BottomBar, 3-minute foreground-only notification polling, server-synced `institutionUpiConfig`. |
| Student modules (`attendance`, `downloads`, `fees`, `homework`, `material`, `notifications`, `ondemand`, `profile`, `quiz`, `results`) | **`[Major]`** | Domain-scoped student Compose screens. |
| `.../ui/admin/` (`AdminApprovals`, `AdminEnquiries`, `AdminGuestUsers`, `AdminHomework`, `AdminQuizzes`, `AdminRecords`, `AdminStudents`, `AdminStudyMaterial`) | **`[Major]`** | Consolidated administrative control plane (`AdminGuestUsersScreen` and `AdminHomeworkScreen` unified under `ui/admin/`). |
| `app/src/test/.../{security, data, compliance, lifecycle}/` & `app/src/androidTest/` | **`[Minor]`** | Domain-sorted JVM unit test suites (93 tests) and Compose UI instrumentation test doubles/tests. |
| `docs/{architecture, compliance, web}/` & `playstore_assets/` | **`[Minor]`** | Separated system design, Play/DPDP policy docs, HTML web exports, and release deployment assets. |

---

## 4. Frontend Software Architecture & DI

```mermaid
graph LR
    subgraph Presentation["Presentation Layer (Jetpack Compose)"]
        View["Screens & Dialogs (Collect StateFlow)"]
        Event["User Intentions"]
        State["Immutable StateFlows (SyncState, AuthUiState, Entity Lists)"]
    end

    subgraph ViewModels["ViewModel Layer"]
        DI["ViewModelFactory (Explicit Type Dispatch)"]
        VM["AuthViewModel & DashboardViewModel"]
    end

    subgraph Repository["Data Layer (AppRepositoryImpl)"]
        Mutex["dashboardSyncMutex (3000ms Debounce) & Retry Backoff"]
        Cursors["Per-User Delta Cursors (Homework, Notifications)"]
        SSOT["Room Reactive Flows (activeUserFlow)"]
    end

    View -->|User Events| Event --> VM
    VM --> State -->|Recomposition| View
    DI -->|Constructs| VM
    VM -->|Suspend Calls| Repository
    Repository <-->|SQLCipher Encrypted DB| SSOT
    Repository <-->|Network| Retrofit["Retrofit ApiService + OkHttp"]
```

* **`[Major]` Single Source of Truth (SSOT) & Unidirectional Flow:** UI Composables observe `StateFlow` mapped from Room `Flow` queries scoped to `activeUserFlow`. Network fetches write into Room atomically; UI updates reactively without manual view mutation.
* **`[Minor]` DI Without Reflection:** `ViewModelFactory` avoids `@Suppress("UNCHECKED_CAST")` and JVM constructor reflection mismatches (essential because `DashboardViewModel` carries injected default `isAppInForeground`, `pollingIntervalMs`, and `clockMs` test hooks).

---

## 5. Data Layer & Encrypted Persistence (`Room v13` + `SQLCipher`)

### 5.1 Database Configuration `[Major]`
* **File Name:** `sparking_pathshala_db` (`Room v2.8.5`, `version = 13`, `exportSchema = true`).
* **Encryption (`DatabaseEncryptionHelper`):** Loads `libsqlcipher.so`, obtains/generates a 256-bit passphrase wrapped by Tink AEAD (`SecurePreferencesStore`), migrates legacy plaintext SQLite files atomically via `PRAGMA journal_mode=DELETE` + `sqlcipher_export`, and uses `SupportOpenHelperFactory(passphrase)`.
* **Non-Destructive `MIGRATION_12_13`:** Rebuilds all user-owned tables with `(userId, ...)` composite primary keys, maps existing cached rows to the active `users.id` (preserving offline downloads and auth state), and runs `DELETE FROM guest_telemetry`.

### 5.2 Entity Schema & Scoping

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
        string status "Paid | Unpaid"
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
        string subject
        string localPath "users/uid/downloads"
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
        int correctAnswer "-1 until submitted on slot quizzes"
        string explanation
    }
    homework {
        string userId PK
        string id PK
        string title
        string subject
        string classLevel
        string topic
        string fileType
        string localPath "users/uid/homework"
        boolean isDownloaded
        long createdAt
        string dueDate
    }
    notifications {
        string userId PK
        string id PK
        string recipientRole
        string targetClass
        string targetUserId
        string title
        string category
        long timestamp
        boolean isRead
        string actionRoute
        string priority
    }
    guest_telemetry {
        string id PK
        string guestId "Legacy empty table; DPDP purged"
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

---

## 6. Network Engine, Edge Resiliency & Streaming Transfers

### 6.1 OkHttp Interceptor Pipeline (`NetworkClientFactory`) `[Major]`

```mermaid
sequenceDiagram
    participant App as Repository / ApiService
    participant Cache as CacheControlInterceptor (25MB Cache)
    participant Hdr as HeaderInterceptor
    participant Integrity as PlayIntegrityInterceptor
    participant CF as CloudflareErrorInterceptor
    participant Auth as Auth401Interceptor
    participant Net as Cloudflare + Backend (TLS 1.3 + CT)

    App->>Cache: HTTP Request
    alt path contains api/auth/
        Cache->>Cache: Cache-Control = no-store
    else Offline AND GET
        Cache-->>App: Serve cached response (max-stale = 7 days)
    end
    Cache->>Hdr: Add User-Agent & Accept
    Hdr->>Integrity: If POST/PUT/DELETE sensitive route, attach X-Play-Integrity-Token & Hash
    Integrity->>CF: Proceed to network stack
    CF->>Auth: Forward
    Auth->>Net: HTTPS Modern TLS (15s/25s/25s)
    Net-->>Auth: HTTP Response
    alt HTTP 401 AND Authenticated Non-Login Route
        Auth->>Auth: Evict 25MB HTTP Cache + AuthSessionManager.clearLocalSession + notifySessionExpired()
    end
    Auth-->>CF: Response
    alt Non-2xx AND text/html
        CF->>CF: Normalize HTTP 403/429/520-526 HTML into JSON error
    end
    CF-->>App: Normalized Response or HttpException
```

* **`[Major]` Transport Anchoring (No Static Leaf Pin):** Static leaf/intermediate certificate pins were removed in favor of Android's system CA store (`cleartextTrafficPermitted="false"`) paired with Android `<certificate-transparency enabled="true" />` in `network_security_config.xml` and `ConnectionSpec.MODERN_TLS`—eliminating Universal SSL rotation lockouts.
* **`[Major]` Retry & Mutex Strategy:** `retryWithExponentialBackoff` retries up to 3 times (`500 ms * 2^n`, capped `2,000 ms`) on transient transport/5xx errors, immediately aborting on 4xx or `CancellationException`. `dashboardSyncMutex` debounces concurrent UI refreshes within 3,000 ms.
* **`[Major]` Streaming Downloads & Multipart Uploads (`FileUtils`):**
  * **Downloads (`writeStreamOrJsonBase64ToFile`):** Detects non-JSON binary streams and copies directly via Okio `source.use { sink.writeAll(src) }`; if a server still wraps a file in JSON `fileData`, an 8 KB buffered character reader (`streamBase64FieldFromJsonReader`) decodes Base64 directly to disk without allocating multi-megabyte Strings or ByteArrays in JVM heap.
  * **Uploads (`createStreamingMultipartPart`, `compressImageUriToTempFile`):** Enforces 20 MB cap (`MAX_FILE_SIZE_MB`), streams documents directly from `ContentResolver` via Okio, and subsamples images into temp JPEG files with `Bitmap.Config.RGB_565` (max 1,024 px, 80% quality).

---

## 7. Security, Cryptography, Attestation & Statutory Compliance `[Major]`

* **Hardware-Backed Token Encryption (`SecurityUtils`):** Uses `AndroidKeyStore` (`sparking_hw_auth_key`, AES-256-GCM, randomized 12-byte IV, 128-bit auth tag). Ciphertexts use strict `v3:` prefixing; legacy `v2:` (AES-CBC) and AES-ECB fallbacks were removed and now return `""` to force clean re-authentication. Fails closed with `SecurityException` on Android if Keystore is unavailable (ephemeral AES-256-GCM key used solely during JVM unit tests).
* **Tink AEAD DataStore (`SecurePreferencesStore`):** Replaces deprecated `EncryptedSharedPreferences`. Stores values encrypted with key-name associated data (`sparking_tink_keyset` / `sparking_secure_prefs`). On Keystore/AEAD corruption across OEM upgrades, wipes keyset via `deleteSharedPreferences(KEYSET_PREF_FILE)` and deletes/re-initializes unreadable encrypted files cleanly.
* **Play Integrity Standard (`PlayIntegrityManager`):** Binds SHA-256 `requestHash(method|path|payloadLen)` and prepares Standard Integrity tokens for `POST`/`PUT`/`DELETE` calls matching `api/auth/login`, `api/auth/delete-account`, `api/payments/`, `api/student/quiz/submit`, and `api/admin/`. Replaced fragile client-side `su`/`Build.TAGS` root heuristics. *(Server-side token verification requires backend Google Play Integrity API decoding and `PLAY_INTEGRITY_PROJECT_NUMBER` to be set at build time.)*
* **Tamper & Screen Guards:** Release builds detect attached debuggers or repacked `FLAG_DEBUGGABLE` (`finishAffinity()`); `MainActivity` enforces `WindowManager.LayoutParams.FLAG_SECURE` on `Fees`, `QuizPlay`, `AdminApprovals`, `AdminStudents`, `AdminRecords`, `AdminQuizzes`, `AdminStudyMaterial`, and `AdminEnquiries`.
* **Error Redaction (`SecurityUtils`):** `maskErrorMessage` and `extractSafeHttpErrorMessage` strip/block JWTs, Bearer tokens, emails, IPv4 addresses, URLs, internal hostnames (`sparkingpathshala.in`), SQL keywords, stack frames, and library names before UI display.
* **DPDP Act §9 & Play Families Compliance:**
  * Signup defaults `isUnder18 = true` (`Classes 1–12`), requiring verified guardian mobile OTP (`api/auth/guardian-otp/{send,verify}`) + `consentToken` before account creation.
  * Guest mode assigns ephemeral `"guest_local"` with **zero** IP, geo-location, device profile, or behavioral tracking (`MIGRATION_12_13`, `loginAsGuest`, and `clearGuestTelemetry` purge legacy rows).
  * One-tap account deletion calls `DELETE api/auth/delete-account` and invokes `AuthSessionManager.purgeAllDataForUser` (clearing DB rows and `filesDir/users/<uid>` recursively).

---

## 8. Sandboxing, FileProvider & Cloud Backup Exclusion `[Major]`

* **`FileProvider` (`app/src/main/res/xml/file_paths.xml`):** `exported="false"`, `grantUriPermissions="true"`, restricting shared URIs to `users/` (`user_files`), `downloads/`, `homework/`, and `cache/`.
* **Backup Quarantine (`backup_rules.xml`, `data_extraction_rules.xml`, `AndroidManifest.xml`):** `android:allowBackup="false"`, and both `<cloud-backup>` and `<device-transfer>` exclude `root`, `file`, `database`, `sharedpref`, and `external` so encrypted tokens, DB keys, and student records cannot leave the device over ADB or cloud backup.

---

## 9. Memory Management, Lifecycle & Crash Handling

* **`[Major]` Foreground-Gated 3-Minute Notification Poller (`DashboardViewModel` + `AppForegroundMonitor`):** Uses `Application.ActivityLifecycleCallbacks` (`startedActivities` `AtomicInteger` -> `isForeground: StateFlow<Boolean>`). `flatMapLatest` runs `delay(180_000L)` notification sync **only** while foregrounded, canceling immediately on backgrounding and running a catch-up sync if returning after `>= 3` minutes offline/backgrounded.
* **`[Minor]` Modern Trim Handling (`AppMemoryManager` + `BitmapMemoryCache`):** Responds to Android 14+ non-visible signals (`TRIM_MEMORY_UI_HIDDEN` and `level >= TRIM_MEMORY_BACKGROUND`), evicting all cached `BitmapMemoryCache` entries (`androidx.collection.LruCache`, 1/8th heap bounded `4–16 MB`, MD5-hashed keys) and `okHttpClient.connectionPool.evictAll()`, with zero `System.gc()` calls.
* **`[Major]` Play Vitals Crash Reporting (`AppCrashHandler`):** Appends redacted crash entries (`512 KB` cap on `filesDir/crash_reports.log`) and chains cleanly to Android's default `UncaughtExceptionHandler` (`defaultHandler?.uncaughtException(...)`), eliminating restart loops and Android 15/16 Background Activity Launch (BAL) violations.

---

## 10. Theme System & Visual Design Tokens

Defined in `Theme.kt` and `HybridComponents.kt`:

### 10.1 Color Schemes (`Major` Visual Identity / `Minor` Dark-Mode Wiring Gap)

| Token Category | Light Mode (`LightColorScheme`, Active) | Dark Mode (`DarkColorScheme`, Defined) | Hex Values (Light -> Dark) |
| :--- | :--- | :--- | :--- |
| **Primary / Brand** | `PrimaryBlue` / `ModernSapphire` | Electric Blue | `#2563EB` -> `#3B82F6` |
| **Primary Container** | `ModernSoftBlue` / `ModernDeepIndigo` text | Deep Indigo / Sky text | `#EFF6FF` (`#1E40AF`) -> `#1E3A8A` (`#DBEAFE`) |
| **Secondary / Accent** | `ModernAmber` / `SecondaryGold` | Warm Amber | `#F59E0B` -> `#FBBF24` |
| **Tertiary / Success** | `ModernEmerald` | Mint Emerald | `#10B981` -> `#34D399` |
| **Error / Alert** | `ModernRose` / `ErrorRed` | Soft Rose | `#EF4444` -> `#F87171` |
| **Background / Canvas** | `ModernCanvasLight` (`CosmicGradientLight`) | `DarkCanvas` (`CosmicGradientDark`) | `#F8FAFC` -> `#090D16` |
| **Card Surface** | `ModernSurfaceLight` / `ModernSurfaceSubtleLight` | `DarkCardBg` | `#FFFFFF` (`#F1F5F9`) -> `#111827` (`#1F2937`) |
| **Borders** | `ModernBorderLight` / `outlineVariant` | Slate Borders | `#E2E8F0` (`#CBD5E1`) -> `#374151` (`#1F2937`) |
| **Brand Ribbon Gradient** | `BrandGradient` (`BrandCrimson` -> `BrandRuby`) | Shared horizontal crimson | `#881337 -> #9F1239 -> #BE123C` |

> **Theme Limitation `[Minor]`:** `MainActivity.kt` currently passes `SparkingPathshalaTheme(darkTheme = false)` directly instead of binding `isSystemInDarkTheme()` or a user preference, keeping the UI locked to Light mode despite complete dark tokens in `Theme.kt`.

### 10.2 Typography, Shapes & Edge-to-Edge Window Geometry `[Minor]`
* **Typography (`Typography`):** Full 15-style Material 3 hierarchy using `FontFamily.SansSerif`, spanning `displayLarge` (`32.sp` / `40.sp` line height, `Bold`) through `headlineMedium` (`19.sp`, `SemiBold`), `bodyLarge` (`15.sp`), and `labelSmall` (`11.sp`, `Medium`).
* **Shapes (`Shapes`):** `extraSmall = 6.dp`, `small = 10.dp`, `medium = 16.dp`, `large = 22.dp`, `extraLarge = 28.dp` rounded corners.
* **Window & Launcher Branding:** `enableEdgeToEdge()`, Android 15+ `LAYOUT_IN_DISPLAY_CUTOUT_MODE_ALWAYS`, `isForceDarkAllowed = false`, adaptive icons in `mipmap-anydpi/` (`#D6D6D6` background, `drawable-nodpi/ic_launcher_foreground.png`, Android 13+ monochrome vector `ic_launcher_monochrome.xml`), and density-independent `drawable-nodpi/brand_logo.png` used in splash and auth screens.

---

## 11. UI Components & UX Architecture

### 11.1 Component Library `[Minor]`
* **Design-System Primitives (`HybridComponents.kt`):** `AnimatedGradientBackground`, `GlassCard`, `SparkingIconBox`, `RealisticButton` / `RealisticOutlinedButton` / `RealisticTactileIconButton` (spring press animation via `MutableInteractionSource`), `NeumorphicTextField`, `AsyncBase64Image` (background `Dispatchers.Default`/`IO` decode into `BitmapMemoryCache` with `RGB_565`), `SparkingLegalModal`.
* **Shared UX Widgets (`CommonComponents.kt`):** `LogoutConfirmationDialog`, `DeleteAccountConfirmationDialog`, idiomatic `EmptyStateView(title, modifier = Modifier, ...)`, `RequiredFieldLabel`.

### 11.2 Navigation, Role Adaptation & Core UX Flows `[Major]`

```mermaid
flowchart TD
    Launch["Cold Start (Theme.SparkingPathshala.Starting -> Instant Handoff)"] --> Splash["SparkingSplashScreen (1.2s Radial Pulse + Spring Icon)"]
    Splash -->|is_logged_in = true| Dash["DashboardScreen"]
    Splash -->|is_logged_in = false| Login["LoginScreen"]

    Login <--> Signup["SignupScreen (DPDP Under-18 Age Gate + Guardian OTP)"]
    Login & Signup -->|Explore as Guest| Dash

    Dash -->|Student BottomBar| SBar["HOME · LIBRARY · HOMEWORK · QUIZ · PROFILE"]
    Dash -->|Admin BottomBar| ABar["HOME · LIBRARY · HOMEWORK · ATTENDANCE · PROFILE"]
    Dash -->|Guest BottomBar| GBar["HOME · QUIZ · LIBRARY · PROFILE"]

    Dash -->|Student Subscreens| SSubs["Fees [FLAG_SECURE] · Results · Attendance · Doubts · Downloads · PremiumMaterial · QuizList -> QuizPlay [FLAG_SECURE] · Notifications"]
    Dash -->|Admin Subscreens| ASubs["Approvals · Students · Records · Quizzes · StudyMaterial · Enquiries [All FLAG_SECURE] · AdminHomework · AdminGuests"]
    SSubs -->|Notification Tap| Target["Screen.resolveNotificationTarget() -> NavRoute or DashboardTab"]
```

* **Role-Adaptive Navigation & 3-Tier Back Handling `[Major]`:** `DashboardScreen` swaps visible `NavigationBarItem` sets dynamically between `student`, `admin`/`billing_admin`/`owner`, and `guest`. Back press cascades cleanly: close open `ModalNavigationDrawer` -> return to `HOME` tab -> double-back toast exit. Network restoration via `ConnectivityManager.NetworkCallback` triggers silent background `syncAll()`.
* **Whitelisted Notification Deep-Linking `[Minor]`:** `Screen.resolveNotificationTarget(rawRoute)` maps normalized tokens (`fees`/`payment`, `results`, `attendance`, `homework`, `doubts`, `downloads`, `premium`, `quiz`, `library` -> `DashboardTab(MATERIAL)`, `profile` -> `DashboardTab(PROFILE)`) and safely falls back to `DashboardTab(HOME)` on unrecognized strings (`currentTab` hoisted in `MainActivity`).
* **3-Tier Offline Practice Quiz UX `[Major]`:** Practice quizzes attempt remote generation (`POST api/student/quiz/practice`), fall back to cached Room questions, and finally draw from the local NCERT/CBSE [QuestionBank.kt](file:///Users/sajjanmallik/Desktop/Android%20App/app/src/main/java/com/sparkingpathshala/app/data/local/QuestionBank.kt) using `sparking_quiz_prefs` (`seen_questions_${userId}_${quizId}`) to minimize repetition. Graded slot quizzes disallow offline/local grading and submit authoritatively to `POST api/student/quiz/submit`.
* **Fees & UPI UX Limitation `[Major]`:** [FeesScreen.kt](file:///Users/sajjanmallik/Desktop/Android%20App/app/src/main/java/com/sparkingpathshala/app/ui/fees/FeesScreen.kt#L90-L116) reads `institutionUpiConfig` from `GET api/app-version` and launches external UPI intents (`ACTION_VIEW`) + manual 12-digit UTR submission (`POST api/payments/verify`). However, `UpiQrCode` currently draws a deterministic hash-seeded finder placeholder rather than a ZXing-encoded QR matrix (only UPI deep-link intent + manual UTR verification work end-to-end today).

---

## 12. REST, Streaming, Multipart & SSE API Contracts

All traffic targets `https://api.sparkingpathshala.in/` with Bearer JWT in `@Header("Authorization")` on authenticated endpoints.

| Domain | Method & Path | Params / Request Body | Response / Protocol | Importance |
| :--- | :--- | :--- | :--- | :--- |
| **Auth** | `POST api/auth/login` | `LoginRequest(email, password)` | `AuthResponse(token, user)` | **`[Major]`** |
| | `POST api/auth/signup` | `SignupRequest(name, email, class, mobile, password, parentsMobile, isMinor, guardianConsentVerified, guardianOtpToken, consentTimestamp)` | `SimpleMessageResponse` | **`[Major]`** |
| | `POST api/auth/guardian-otp/send` & `/verify` | `GuardianOtpSendRequest` / `GuardianOtpVerifyRequest` | `SimpleMessageResponse` / `GuardianOtpVerifyResponse(verified, consentToken)` | **`[Major]`** |
| | `PUT api/auth/update-password`, `DELETE api/auth/delete-account` | `UpdatePasswordRequest` / Bearer only | `SimpleMessageResponse` | **`[Major]`** |
| **System** | `GET api/app-version` | Public | `AppVersionResponse(latestVersionCode, latestVersionName, minSupportedVersionCode, forceUpdate, sessionLifetimeDays, upiVpa, upiPayeeName)` | **`[Major]`** |
| **Dashboard** | `GET api/student/dashboard` | `?updatedAfter&limit` | `DashboardResponse(attendance, results, fees)` | **`[Major]`** |
| **Library** | `GET api/library/resources/{category}` | `?page&limit` | `LibraryResourcesResponse` | **`[Major]`** |
| | `GET api/library/resources/{id}/download` | `@Streaming` | `Response<ResponseBody>` (raw binary or legacy JSON Base64 streamed) | **`[Major]`** |
| | `POST api/library/resources` | JSON `Map` (legacy) or `@Multipart` (`title, category, classSelection, subject, fileSize, allowedEmails?, file`) | `SimpleMessageResponse` | **`[Major]`** |
| **Homework** | `GET api/student/homework` & `api/admin/homework` | `?page&limit&updatedAfter` | `StudentHomeworkResponse` / `AdminHomeworkResponse` | **`[Major]`** |
| | `POST api/admin/homework`, `PUT .../homework/{id}`, `DELETE .../homework/{id}` | JSON or `@Multipart` (`class, subject, topic?, question_text?, assigned_date, file?`) | `SimpleMessageResponse` | **`[Major]`** |
| **Quizzes** | `GET api/student/quiz/active` | Bearer | `ActiveQuizResponse(quiz, questions, attempted, score, totalQuestions)` | **`[Major]`** |
| | `POST api/student/quiz/submit` | `SubmitQuizRequest(quizId, answers)` | `SubmitQuizResponse(score, totalQuestions, questions)` | **`[Major]`** |
| | `POST api/student/quiz/practice`, `GET api/student/quiz/history` | `PracticeQuizRequest(class, subject, numQuestions)` | `ActiveQuizResponse` / `QuizHistoryResponse` | **`[Minor]`** |
| **Doubts** | `GET api/doubts/student`, `api/admin/doubts`, `api/doubts/{id}/replies` | Bearer | `DoubtsListResponse` / `DoubtRepliesResponse` | **`[Minor]`** |
| | `POST api/doubts`, `POST api/doubts/{id}/replies` | JSON or `@Multipart` (`title, subject, message, file?`) | `SimpleMessageResponse` | **`[Minor]`** |
| | `PUT api/admin/doubts/{id}/status`, `DELETE api/admin/doubts/{id}` | `UpdateDoubtStatusRequest(status)` | `SimpleMessageResponse` | **`[Minor]`** |
| **Payments** | `POST api/payments/initialize` | `InitializePaymentRequest(month, amount)` | `InitializePaymentResponse(txnRefId, upiUri?, upiVpa?, upiPayeeName?)` | **`[Major]`** |
| | `POST api/payments/verify`, `GET api/payments/transactions` | `VerifyPaymentRequest(txnRefId, utrNumber, screenshotData?)` | `SimpleMessageResponse` / `List<TransactionResponse>` | **`[Major]`** |
| **Notifications** | `GET api/notifications` | `?page&limit&updatedAfter` | `NotificationsListResponse(notifications, unreadCount)` | **`[Minor]`** |
| | `POST api/admin/notifications/send`, `PUT .../read`, `.../read-all`, `DELETE .../notifications/{id}`, `.../clear-all` | `SendCustomNotificationRequest` | `SimpleMessageResponse` | **`[Minor]`** |
| **Admin Ops** | `GET api/admin/students`, `pending-students`, `records/{type}` | `?page&limit&updatedAfter` | `AdminStudentsResponse`, `PendingStudentsResponse`, `AdminRecordResponse` | **`[Major]`** |
| | `POST/PUT/DELETE api/admin/{students, approve-student, reject-student, records, library/resources, quizzes, quiz/*}` | Typed DTOs or `Map<String, Any>` | `SimpleMessageResponse` / `AdminQuizzesResponse` / `LibraryResourcesResponse` | **`[Major]`** |
| **Enquiries & SSE** | `GET/PUT/DELETE api/enquiries/{id?}` | `Map<String, Any>` | Raw array/wrapper JSON / `SimpleMessageResponse` | **`[Minor]`** |
| | `GET api/enquiries/stream` | `Accept: text/event-stream`, readTimeout `0` | SSE line stream (`data: reload`) | **`[Minor]`** |

---

## 13. Backend Architecture Requirements & Known Gaps

Because the server codebase is external to this repo, production safety depends on the backend satisfying these obligations:

1. **`[Major]` Server-Side Play Integrity & RBAC Verification:** The server must verify `X-Play-Integrity-Token` and `X-Play-Integrity-Hash` with Google Play Integrity API on sensitive mutations, enforce JWT expiration (`<= 7` days), and authorize every `/api/admin/*` route strictly from server-side role claims.
2. **`[Major]` Quiz Answer Key Withholding & Authoritative Grading:** `GET api/student/quiz/active` must omit `correct_option` and `explanation` while `attempted == false`, releasing keys only inside the response to `POST api/student/quiz/submit`.
3. **`[Major]` Binary Streaming & Multipart Ingestion:** `GET api/library/resources/{id}/download` should stream raw PDFs (`application/pdf`), and multipart routes (`doubts`, `replies`, `library/resources`, `admin/homework`) should parse `multipart/form-data` directly to object storage (S3/R2).
4. **`[Major]` Pagination & `updatedAfter` Delta Filtering:** List and sync endpoints receive `page`, `limit`, and ISO-8601 `updatedAfter` parameters; backend queries should index and filter by update timestamp rather than returning full unpaginated histories.
5. **`[Major]` Payments & Push Notifications Evolution:** Current billing relies on manual 12-digit UTR entry without automated gateway webhooks (Razorpay/Cashfree/UPI Intent callback), and student notification delivery relies on 3-minute foreground polling rather than FCM push.
6. **`[Minor]` Typed Admin Contracts:** Several admin mutation routes (`admin/records/*`, `admin/students/*`, `admin/library/resources/*`, `enquiries/*/status`) still pass `Map<String, Any>` rather than strongly typed request DTOs.

---

## 14. Build System, Strict Quality Gates & Release Engineering

* **Build Configuration ([app/build.gradle](file:///Users/sajjanmallik/Desktop/Android%20App/app/build.gradle), [gradle.properties](file:///Users/sajjanmallik/Desktop/Android%20App/gradle.properties)) `[Major]`:**
  * `compileSdk = 37`, `minSdk = 26`, `targetSdk = 37`, `versionCode = 32`, `versionName = "3.2"`.
  * `allWarningsAsErrors = true` on Kotlin compiler options (`JVM_17`).
  * `abortOnError = true` and `warningsAsErrors = true` on Android Lint.
  * `minifyEnabled = true`, `shrinkResources = true`, `android.enableR8.fullMode=true`, `-repackageclasses 'com.sparkingpathshala.app.a'`, with `0` ProGuard `-dontwarn` suppressions in [proguard-rules.pro](file:///Users/sajjanmallik/Desktop/Android%20App/app/proguard-rules.pro).
  * Release keystore (`sparkingpathshala.jks`) configured via environment variables or `local.properties` (`v1SigningEnabled = true`, `v2SigningEnabled = true`).
* **Key Dependencies `[Minor]`:** `core-ktx:1.19.1`, `core-splashscreen:1.2.0`, `profileinstaller:1.4.1`, `lifecycle-*:2.11.1`, `activity-compose:1.13.0`, `compose-bom:2026.09.00`, `navigation-compose:2.10.2`, `room-*:2.8.5`, `retrofit:3.0.0`, `okhttp:5.5.1`, `kotlinx-coroutines-android:1.11.0`, `datastore-preferences:1.3.0`, `tink-android:1.24.0`, `sqlcipher-android:4.20.0`, `sqlite-ktx:2.7.1`, `play:integrity:1.6.0`.
* **Local Environment Constraints `[Minor]`:**
  * [lint.xml](file:///Users/sajjanmallik/Desktop/Android%20App/app/lint.xml) isolates a single `GradleDependency` ignore to `androidx.compose:compose-bom` because `2026.11.01` requires `compileSdk = 37.1` (only `android-37.0` is present locally and `cmdline-tools` is absent).
  * Local builds log `Unable to strip` on the 3 upstream pre-stripped `.so` files because NDK `28.2.13676358` is absent on the build host (retained without `keepDebugSymbols` bypass so CI/NDK environments strip normally).
  * No remote crash-telemetry upload endpoint or CI/CD pipeline configuration exists in this repo yet.

---

## 15. Verification Matrix & Known Limitations

| Area | Verification Scope | Importance | Current Verified Status |
| :--- | :--- | :--- | :--- |
| **Security & Crypto** | `Phase0SecurityTest` (5), `Phase1ACryptoAndStorageTest` (4) | **`[Major]`** | Passing: `v3:` HSM encryption, no CBC/ECB downgrade, URL/IP/JWT redaction, Tink DataStore AEAD & corruption recovery, SQLCipher plaintext migration, 401 HTTP cache eviction, Vitals-chained crash handler. |
| **Multi-User & Quiz Integrity** | `Phase1BUserScopingAndQuizTest` (3) | **`[Major]`** | Passing: real SQLite `MIGRATION_12_13` schema integrity, sibling record & offline file isolation, slot quiz answer withholding (`-1`). |
| **DPDP Privacy & Integrity** | `Phase1CPrivacyAndIntegrityTest` (4) | **`[Major]`** | Passing: minor guardian OTP gate, guest zero-telemetry enforcement, Play Integrity SHA-256 request hash binding & sensitive route matcher. |
| **Performance, Sync & DI** | `Phase2PerformanceAndLifecycleTest` (7), `RepositoryTest` (69), `MockInterceptorTest` (1) | **`[Major]`** | Passing: 3m (`180_000L`) foreground-only polling + catch-up sync, Okio streaming + chunked Base64 + multipart uploads, per-user delta cursor reset, modern trim handling, whitelisted notification routing, strict owner/admin RBAC, server-configured UPI config, non-reflection `ViewModelFactory`. |
| **Builds, Lint & R8** | `assembleDebug`, `assembleRelease`, `compileDebugAndroidTestKotlin`, `lintDebug`, `lintVitalRelease` | **`[Major]`** | `BUILD SUCCESSFUL` with **0 errors**, **0 compiler/Gradle warnings**, and **0 Lint SARIF results** (`task-1299`, `--warning-mode all`). |
| **Remaining Product Gaps** | Real-device `androidTest`, ZXing QR encoding (`FeesScreen`), dynamic dark theme (`MainActivity`), Play Integrity project ID env provisioning, backend contract tightening & CI/CD | **`[Major]` / `[Minor]`** | `androidTest` compiles cleanly but requires an emulator/device to execute; `UpiQrCode` draws a hash-seeded finder placeholder until ZXing is integrated; `darkTheme` is hardcoded `false`. |
