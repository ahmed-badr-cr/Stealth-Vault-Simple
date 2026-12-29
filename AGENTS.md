# AGENTS.md — Stealth Vault Simple

> Shared operating rules for **all AI coding agents** working on this repository (**Google Antigravity**, **Gemini / Cloud Agents**, etc.). Follow every rule strictly.

## 1. Agent Operating Rules (Strict — Multi-Agent, Quota & Safety)
- **NO LOCAL BUILDS, EMULATORS, OR BROWSER TOOLS:** NEVER run `gradle`, `./gradlew`, `assembleDebug`, `assembleRelease`, `test`, `adb`, or any Android compile/emulator/SDK-install command locally (there is no Gradle wrapper in this repo and signing secrets live only in GitHub Actions). All compilation, unit tests, R8 minification, and APK signing run externally via GitHub Actions CI.
- **STATIC VERIFICATION ONLY:** Before committing/pushing, statically verify all imports, types, nullability, Compose syntax, ProGuard rules, and symbol references across modified files.
- **LARGE-FILE TOKEN DISCIPLINE (Antigravity & Cloud Agents):** `VaultScreens.kt` (~4,045 lines) and `RichEditorComponent.kt` (~2,158 lines) are large files. NEVER dump or read them end-to-end when a targeted search/line-range read suffices. Keep edits surgical and minimal.
- **MULTI-AGENT HANDOFF & `CURRENT_TASK.md`:**
  - Before starting work, check `git status`, active branch, and whether `CURRENT_TASK.md` already exists from another agent (Antigravity vs. Gemini). Do not overwrite an active in-progress plan from another agent unless the user asks you to take over.
  - For any multi-step task or new feature, create/update `CURRENT_TASK.md` in the repo root with: goal, target files, and numbered checklist steps (`[ ]` / `[x]`). Skip it for tiny 1–2 line fixes.
  - **Auto-Cleanup:** Delete `CURRENT_TASK.md` once the task is completed and confirmed (or before starting a new unrelated task) so the repository stays clean.
- **SILENT CHAT — SIMPLE ARABIC ONLY (NO CODE DUMPS):** The repository owner is non-technical and prefers simple Arabic. Edit files directly in the repository and NEVER paste full files or long code blocks in chat. Reply in **3–5 short lines in plain, simple Arabic** stating:
  1. What changed (in simple, non-technical terms).
  2. Which files were modified.
  3. The Git branch name (and whether a PR/CI build is ready).
- **GIT HYGIENE:** NEVER commit or push directly to `main`. Always create a dedicated `feat/...` or `fix/...` branch per task. Opening a PR to `main` automatically runs CI tests and Release APK verification.
- **SCOPE LOCK:** Touch ONLY files strictly required for the requested task. NEVER upgrade SDK, AGP, Kotlin, Compose, or dependency versions unless explicitly requested.

## 2. Project Identity & Verified Stack
- **Repo:** `ahmed-badr-cr/Stealth-Vault-Simple` (default branch: `main`)
- **Gradle Root Project:** `StealthVaultNotes` | **App Name:** `Stealth Vault Simple`
- **Stealth Launcher Labels:** `المفكرة` (`.MainActivityArabic`, enabled by default) / `Notes` (`.MainActivityEnglish`, disabled by default — switched via `activity-alias` in `onStop()`).
- **Namespace:** `com.stealth.vaultnotes`
- **Application ID:** `com.stealth.vaultsimple` *(MUST stay distinct from namespace)*
- **Toolchain:** JDK `17` (Temurin), AGP `8.5.2`, Gradle `8.7` (system `gradle` in CI, no wrapper), Kotlin `1.9.24`, `minSdk = 26`, `compileSdk = 34`, `targetSdk = 34`, Build Tools `34.0.0`, `buildConfig = true`.
- **Release Build Config:** `isMinifyEnabled = true`, `isShrinkResources = true`, ProGuard config at `app/proguard-rules.pro`, `dependenciesInfo { includeInApk = false; includeInBundle = false }`.
- **Dependencies:** Compose BOM `2024.06.00` (Compiler `1.5.14`), Material 3, Material Icons Extended, `androidx.core:core-ktx:1.13.1`, `lifecycle-runtime-ktx:2.8.2`, `activity-compose:1.9.0`, `documentfile:1.0.1`, `gson:2.11.0`, `media3-exoplayer:1.3.1`, `media3-ui:1.3.1`, test `junit:4.13.2`.
- **Versioning:** `versionCode` from `GITHUB_RUN_NUMBER` (fallback `1`), `versionName = "1.0.0"`.
- **CI Pipeline (`.github/workflows/build.yml`):** Triggers on `workflow_dispatch` AND `pull_request` to `main` (`paths-ignore: ['**.md']`). Runs `gradle testDebugUnitTest --stacktrace`, then `gradle assembleRelease --stacktrace`, signs with persistent keystore secrets, verifies via `apksigner`, and uploads both `Stealth-Vault-Simple-v<version>-Release-APK` and `Stealth-Vault-Simple-v<version>-R8-Mapping`.

## 3. Non-Negotiable Security & Build Invariants
- **Offline & Zero-Backup Guarantee:** NEVER add `android.permission.INTERNET` or any network/telemetry SDK. Preserve `android:allowBackup="false"`, `android:fullBackupContent="false"`, and `res/xml/data_extraction_rules.xml`.
- **Stealth & Privacy Guarantee:**
  - Keep `FLAG_SECURE` active whenever the vault is unlocked (`MainActivity.syncWindowSecurityFlag()`).
  - Never expose vault/secret terms in launcher labels, foreground service notifications (`VISIBILITY_SECRET` + generic text only), or local crash logs (`CrashReportManager` must keep redacting paths/URIs).
  - Preserve full isolation between `VaultMode.PRIMARY` and `VaultMode.DECOY` (separate keys, separate `decoy_` files/blob folders, passcode collision checks).
  - Never replace or regenerate a missing vault AES key when encrypted vault files already exist on disk.
- **Release Signing & Secrets:** Preserve keystore signing via `VAULT_KEYSTORE_BASE64`, `VAULT_KEYSTORE_PASSWORD`, `VAULT_KEY_ALIAS`, `VAULT_KEY_PASSWORD`. Never fall back to unsigned release APKs and never log or print secrets.
- **R8 & ProGuard Safety:** Because Release uses `isMinifyEnabled = true` and `isShrinkResources = true`, ANY new Gson-serialized data class/enum or WebView `@JavascriptInterface` method MUST be kept in `app/proguard-rules.pro`. Never disable R8 unless explicitly requested.
- **Red-Line Protected Files** *(do not modify unless the task explicitly targets them)*:
  - `SecurityCrypto.kt` (passcode PBKDF2, Android Keystore key wrapping, primary/decoy AES-GCM, SAF import/restore, preview cleanup)
  - `VaultTransferService.kt` (encrypted-journal foreground background transfers & crash recovery)
  - `PanicSensor.kt` (flip/shake emergency lock & auto-lock settings)
  - `AndroidManifest.xml`, `app/build.gradle.kts`, `app/proguard-rules.pro`, `res/xml/data_extraction_rules.xml`, `.github/workflows/build.yml`

## 4. Source Map
- **Main Source (`app/src/main/java/com/stealth/vaultnotes/`):**
  - **Security & Panic:** `SecurityCrypto.kt` (816 lines), `PanicSensor.kt` (169 lines)
  - **App Entry & Navigation:** `MainActivity.kt` (1,256 lines — public notes, search-bar vault unlock, lifecycle/auto-lock, `FLAG_SECURE`), `VaultApplication.kt` (12 lines)
  - **Vault UI & Media Viewers:** `VaultScreens.kt` (4,045 lines — secret vault grid/folders/trash, ExoPlayer video viewer, `PdfRenderer` viewer, thumbnail cache, settings/decoy dialogs)
  - **Rich Note Editor:** `RichEditorComponent.kt` (2,158 lines — sandboxed WebView HTML editor, `sanitizeEditorHtml`, drawing paths, reading time)
  - **Theme & Localization:** `UiTheme.kt` (109 lines — AMOLED palette & Material 3 color scheme), `AppLanguage.kt` (156 lines — AR/EN locale & launcher alias switching)
  - **Storage & Transfers:** `DataModels.kt` (633 lines — `NoteItem`, `VaultFileItem`, `StorageRepository` atomic `.bak` persistence), `VaultTransferService.kt` (725 lines)
  - **Diagnostics:** `CrashReportManager.kt` (406 lines — local-only redacted crash reports & breadcrumbs)
- **Unit Tests (`app/src/test/java/com/stealth/vaultnotes/`):**
  - `AppLanguageTest.kt`, `DataModelsTest.kt` *(add pure-JVM unit tests here for any new logic; CI runs `gradle testDebugUnitTest` on every PR).*

## 5. Audit Rules (When Auditing Is Requested)
- Cap findings at **15 actionable items max**, sorted by real user impact:
  - **P1 (Critical):** Crash, data loss, key/vault exposure, plaintext leaks, stealth/decoy breach.
  - **P2 (Major):** Broken UX/lifecycle, wrong state, main-thread blocking I/O, broken access control or R8/ProGuard breakage.
  - **P3 (Minor):** Meaningful performance win or targeted cleanup (e.g., splitting oversized UI files safely).
- Skip theoretical edge cases and style nitpicks.
