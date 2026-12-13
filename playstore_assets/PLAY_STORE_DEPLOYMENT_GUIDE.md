# 🚀 Sparking Pathshala — Google Play Store Deployment Kit
**Release Version:** `3.5` (Build `35`)  
**Package Name:** `com.sparkingpathshala.app`  
**Target SDK:** `37` (Android 17) | **Min SDK:** `26` (Android 8.0)  
**Keystore:** Signed with official `sparkingpathshala.jks` (`v2SigningEnabled = true`, `v1SigningEnabled = false`)

---

## 📁 Pre-Packaged Release Artifacts & Assets Checklist

| Asset | File Location | Specifications |
| :--- | :--- | :--- |
| **Production App Bundle (AAB)** | [`app-release.aab`](file:///Users/sajjanmallik/Desktop/Android%20App/app/build/outputs/bundle/release/app-release.aab) (staged at [`playstore_assets/app-release.aab`](file:///Users/sajjanmallik/Desktop/Android%20App/playstore_assets/app-release.aab)) | **12 MB** signed release AAB (R8 full mode + native debug symbols) |
| **R8 De-obfuscation Mapping** | [`mapping.txt`](file:///Users/sajjanmallik/Desktop/Android%20App/app/build/outputs/mapping/release/mapping.txt) | **73 MB** — upload under *App bundle explorer > Downloads > ReTrace mapping file* |
| **Side-Load Test APK** | [`app-release.apk`](file:///Users/sajjanmallik/Desktop/Android%20App/app/build/outputs/apk/release/app-release.apk) | Signed release APK for direct device verification |
| **Store App Icon** | [`icon_512x512.png`](file:///Users/sajjanmallik/Desktop/Android%20App/playstore_assets/icon_512x512.png) | 512 × 512 PNG, 32-bit |
| **Feature Graphic Banner** | [`feature_graphic_1024x500.png`](file:///Users/sajjanmallik/Desktop/Android%20App/playstore_assets/feature_graphic_1024x500.png) | 1024 × 500 PNG |
| **Phone Screenshots** | [`screenshots/`](file:///Users/sajjanmallik/Desktop/Android%20App/playstore_assets/screenshots/) | 8 screenshots (`01_home_dashboard.png` – `08_login_screen.png`) |

> **Pre-Upload Check (`PLAY_INTEGRITY_PROJECT_NUMBER`):** Verify whether `PLAY_INTEGRITY_PROJECT_NUMBER` is set in `local.properties` or CI env before building the production AAB. If unset, `BuildConfig.PLAY_INTEGRITY_CLOUD_PROJECT_NUMBER` compiles as `0L` (sending `X-Play-Integrity-Hash` without `X-Play-Integrity-Token`).

---

## 📝 1. Store Listing Details (Copy & Paste)

### App Name (18 / 30 characters)
```text
Sparking Pathshala
```

### Short Description (78 / 80 characters)
```text
CBSE Class 1-12 coaching: quizzes, homework tracker, study notes & attendance.
```

### Full Description (Formatted for Google Play)
```text
Sparking Pathshala (॥ इतः सम्भवति ॥) is the official academic and coaching portal dedicated to empowering CBSE Classes 1 to 12 students with structured coaching, chapter-wise practice quizzes, homework tracking, and digital study material.

Designed with a responsive Material 3 architecture and Light/Dark theme support, the app provides an all-in-one digital companion for students, parents, and faculty.

🔥 KEY FEATURES:

🎯 CBSE QUIZ ARENA & PRACTICE BANK
• Practice chapter-wise and subject-wise MCQs aligned with the CBSE curriculum (Classes 1–12).
• Authoritative scheduled slot quizzes with live countdown timers and detailed post-submission explanations.
• Offline NCERT/CBSE fallback practice bank when internet connectivity is unavailable.

📚 DIGITAL STUDY MATERIAL & LIBRARY
• Instant access to verified lecture notes, reference guides, question banks, test series, and premium material.
• Filter materials by your enrolled class and subject.
• Secure offline PDF/material downloads scoped per student account.

📝 HOMEWORK & ASSIGNMENT TRACKER
• View upcoming assignments with teacher topics, instructions, and attachments.
• Offline download support and automatic 30-day cache hygiene.

📊 ACADEMIC VITALS & FEE LEDGER
• Real-time attendance percentage with date-wise logs and exam marksheet breakdowns.
• 12-month fee ledger with scannable UPI QR payment, UTR verification status, and CSV export.
• Doubt-clearing forum with image/document attachments and faculty replies.

🛡️ GUEST EXPLORER MODE
• Prospective students can preview curriculum quizzes and library materials without behavioral tracking.

🔒 PRIVACY & STATUTORY COMPLIANCE:
• Built for compliance with India's Digital Personal Data Protection (DPDP) Act, 2023 (including minor guardian OTP consent and one-tap in-app account deletion).
• Hardware-backed Keystore AES-256-GCM token encryption and SQLCipher-encrypted local database.
• TLS 1.3 + Certificate Transparency in transit with zero third-party ad tracking.

Join Sparking Pathshala today and ignite your academic journey!
॥ इतः सम्भवति ॥
```

---

## ⚙️ 2. App Content Declarations (Play Console Setup)

### A. Privacy Policy & Account Deletion
- **Privacy Policy URL:** `https://sparkingpathshala.in/privacy-policy` (hosted from `docs/web/privacy-policy.html`)
- **Account Deletion URL:** `https://sparkingpathshala.in/delete-account` (plus instant in-app deletion under **Profile > Danger Zone > Delete Account**)
- **Designated Grievance Officer:** `privacy@sparkingpathshala.in` / `sajjanmallik@sparkingpathshala.in`
- **Resolution Timeline:** 24-hour acknowledgment, 15-day maximum statutory redressal.

### B. App Access (For Google Reviewers)
- Select: **"All or some functionality in my app is restricted"** -> **"Add instructions"**:
  - Provide an active reviewer demo account (`Email` & `Password`) configured on `api.sparkingpathshala.in` (do not commit live passwords to git).
  - **Notes:** *"Reviewers can also tap 'Explore as Guest' on the Login/Signup screen to inspect public library materials and practice quizzes without entering credentials."*

### C. Ads Declaration
- Select: **"No, my app does not contain ads"**

### D. Content Rating Questionnaire
- **Category:** Education / Utility
- **Violence, Sexual Content, Offensive Language, Controlled Substances:** **"No"** to all -> **PEGI 3 / Everyone (3+)**

### E. Target Audience & Content (Families Policy)
- **Target Age Groups:** Select the exact grade bands served (e.g., **13–15**, **16–17**, **18 and over** — include younger age bands only if Play Families self-certification and teacher-approved/child-directed disclosures are completed).
- **Zero AAID / Ad SDKs:** Confirmed (`NO` Advertising ID, `NO` ad SDKs).

### F. Data Safety Form (Matches `docs/compliance/DATA_SAFETY_DISCLOSURE.md`)
| Category | Question | Answer |
| :--- | :--- | :--- |
| **Data Collection** | Does your app collect or share user data? | **Yes** (Account & Academic functionality) |
| **Encryption** | Is all user data encrypted in transit? | **Yes** (HTTPS / TLS 1.3 + Certificate Transparency) |
| **Account Deletion** | Do you provide a way for users to delete their account & data? | **Yes** (In-app **Profile > Delete Account** + `https://sparkingpathshala.in/delete-account`) |
| **Data Types** | • Name, Email, Phone (Student & Guardian)<br>• Files/Docs (Doubts & Homework)<br>• Fee Payment Refs (UTR/Receipts)<br>• App Activity (Quizzes, Attendance) & Crash Diagnostics | **Collected:** Yes<br>**Shared:** **No** (Zero 3rd-party sharing)<br>**Purpose:** App functionality, Account management & Diagnostics |

### G. Financial, Health & Government Declarations
- **Financial Features:** No (Tuition ledger displays institutional receipts and generates UPI intent/QR for manual UTR verification; no lending, banking, or card processing).
- **Government App / Health:** No.

---

## 📲 3. Step-by-Step Play Console Upload Guide

1. Open **[Google Play Console](https://play.google.com/console)** and select **Sparking Pathshala** (`com.sparkingpathshala.app`).
2. Confirm **Store presence > Main store listing** matches Section 1 (icon `512×512`, feature graphic `1024×500`, 8 screenshots from [`playstore_assets/screenshots/`](file:///Users/sajjanmallik/Desktop/Android%20App/playstore_assets/screenshots/)).
3. Confirm **Policy and programs > App content** declarations match Section 2 (including `https://sparkingpathshala.in/delete-account` and reviewer demo credentials).
4. Go to **Release > Testing > Internal testing** (recommended smoke check) or **Release > Production** -> **Create new release**:
   - Upload [`app-release.aab`](file:///Users/sajjanmallik/Desktop/Android%20App/playstore_assets/app-release.aab) (`versionCode = 36`, `versionName = "3.6"`).
   - Upload [`mapping.txt`](file:///Users/sajjanmallik/Desktop/Android%20App/app/build/outputs/mapping/release/mapping.txt) so Play Console Vitals de-obfuscates crash traces.
   - **Release name:** `3.6 (Build 36)`
   - **Release notes:**
     ```text
     • Restored authentic adaptive & themed app launcher icons across all Android devices
     • Enhanced Android 15+ edge-to-edge layout, display cutouts, and keyboard resizing
     • Added sorting and progressive pagination across Study Material, Homework, Quizzes, and Admin hubs
     • Improved Light/Dark theme contrast, quiz sync reliability, and Play Integrity cold-start performance
     • Strengthened encrypted local persistence and security refinements
     ```
5. Click **Next / Save** -> resolve any pre-launch warnings -> **Start rollout**.
