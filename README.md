# Sparking Pathshala Android App

Production Android learning & institute management client (`com.sparkingpathshala.app`), targeting Android 17 (API 37, minSdk 26).

---

## Repository Structure (Sorted by Use & Importance)

### 1. Application Core & Infrastructure (`app/src/main/java/com/sparkingpathshala/app/`)
1. **Entry & Bootstrap**
   - `SparkingPathshalaApplication.kt` — App initialization, crash/foreground hooks, encrypted DB, HTTP client & Tink store setup
   - `MainActivity.kt` — Single-Activity Compose host, `FLAG_SECURE` screen protection, and navigation graph
   - `di/ViewModelFactory.kt` — Type-safe ViewModel factory
2. **Core Runtime (`core/`)**
   - `AuthSessionManager.kt` — 7-day session expiration, 401 token/cache revocation, multi-user storage purge
   - `AppForegroundMonitor.kt` — Foreground lifecycle tracking (`StateFlow<Boolean>`) for battery-safe background gating
   - `AppCrashHandler.kt` — Diagnostic crash logger chained cleanly to Play Vitals / system handler
   - `AppMemoryManager.kt` & `BitmapMemoryCache.kt` — Modern Android 14+ trim eviction and bounded LruCache
3. **Security & Attestation (`security/`)**
   - `SecurityUtils.kt` — StrongBox/TEE AES-256-GCM encryption, error redaction, and input sanitization
   - `SecurePreferencesStore.kt` — Jetpack DataStore + Tink AEAD keyset management with deterministic recovery
   - `PlayIntegrityManager.kt` — Google Play Integrity request hash binding and token header provider
4. **Data & Networking (`data/`)**
   - `local/` — SQLCipher-encrypted Room DB (`AppDatabase.kt`, `DatabaseEncryptionHelper.kt`, `Entities.kt`, `QuestionBank.kt`)
   - `remote/` — Hardened OkHttp/Retrofit builder (`NetworkClientFactory.kt`), API contracts (`ApiService.kt`), DTOs (`Models.kt`)
   - `repository/` — Single source of truth repository (`AppRepository.kt`) with user-scoped queries, streaming transfers, and delta sync
5. **Utilities (`utils/`)**
   - `AppConstants.kt`, `DateUtils.kt`, `FileUtils.kt` (Okio streaming downloads, chunked Base64 fallback, multipart uploads, `RGB_565` compression)
6. **Presentation Layer (`ui/`)**
   - **Shared Foundations:** `navigation/`, `theme/`, `common/`
   - **Primary Flows:** `auth/`, `dashboard/` (`DashboardScreen`, `DashboardViewModel`, `components/`)
   - **Student Modules:** `attendance/`, `downloads/`, `fees/`, `homework/`, `material/`, `notifications/`, `ondemand/`, `profile/`, `quiz/`, `results/`
   - **Admin Modules (`ui/admin/`):** `AdminApprovalsScreen`, `AdminEnquiriesScreen`, `AdminGuestUsersScreen`, `AdminHomeworkScreen`, `AdminQuizzesScreen`, `AdminRecordsScreen`, `AdminStudentsScreen`, `AdminStudyMaterialScreen`

### 2. Test Suites (`app/src/test/java/com/sparkingpathshala/app/` & `app/src/androidTest/`)
- `security/` — `Phase0SecurityTest.kt`, `Phase1ACryptoAndStorageTest.kt`
- `data/` — `RepositoryTest.kt`, `Phase1BUserScopingAndQuizTest.kt`, `remote/{MockInterceptor.kt, MockInterceptorTest.kt}`
- `compliance/` — `Phase1CPrivacyAndIntegrityTest.kt`
- `lifecycle/` — `Phase2PerformanceAndLifecycleTest.kt`
- `androidTest/.../ui/` — `FakeAppRepository.kt`, `LoginFlowTest.kt`, `QuizFlowTest.kt`

### 3. Documentation & Store Assets
- `docs/architecture/` — System & API architecture (`SYSTEM_DESIGN.md`)
- `docs/compliance/` — Play Policy & DPDP Act documentation (`PRIVACY_POLICY.md`, `TERMS_AND_CONDITIONS.md`, `ACCOUNT_DELETION.md`, `DATA_SAFETY_DISCLOSURE.md`)
- `docs/web/` — Static HTML policy pages (`privacy-policy.html`, `terms.html`)
- `playstore_assets/` — Release checklist (`PLAY_STORE_DEPLOYMENT_GUIDE.md`), store graphics, and screenshots

---

## Verification

```bash
./gradlew assembleDebug assembleRelease compileDebugAndroidTestKotlin testDebugUnitTest lintDebug --warning-mode all
```
