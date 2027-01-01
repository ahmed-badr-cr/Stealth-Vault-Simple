# AGENTS.md — Stealth Vault Simple

> Shared operating rules for all AI coding agents (Am Chat / remote GitHub coding agents, Antigravity, Gemini / Cloud Agents) working on this repository. Follow every rule strictly.

## 1. Operating Rules (Remote GitHub, Quota & Safety)
- **NO LOCAL BUILDS, EMULATORS, OR ADB:** NEVER run `gradle`, `./gradlew`, `assembleDebug`, `assembleRelease`, `test`, or `adb` locally (there is no Gradle wrapper in this repo, and signing secrets live only in GitHub Actions). All unit tests, R8 minification, and APK signing run exclusively in GitHub Actions CI.
- **STATIC VERIFICATION ONLY:** Before every commit, statically verify all imports, types, nullability, Compose syntax, ProGuard/R8 rules, and symbol references across modified files.
- **PR VERIFICATION HONESTY:** Never fabricate test results. Include these exact two lines in every PR description:
  - `Local Gradle verification: skipped (remote GitHub-only environment; relying on PR CI)`
  - `Instrumentation tests: skipped (emulator disabled by default)`
- **READ-ONLY LOCK:** On any Read-Only Discovery or CI Failure Inspection turn, NEVER edit files, create branches, commit, push, or open PRs. Return exact verbatim lines with line numbers, imports, and full CI error logs, and confirm `0 files changed`.
- **GIT, WAVE & COMMIT DISCIPLINE:**
  - NEVER commit or push directly to `main`. Always work on the requested `feat/...` or `fix/...` branch.
  - Sequential single-file commits on the active feature branch are allowed and preferred.
  - Append `[skip ci]` to EVERY intermediate commit message; omit `[skip ci]` ONLY on the very last commit of the final Wave (or a CI fixup commit).
  - On later Waves of a multi-wave PR, inspect the current files on the active feature branch (NOT `main`) before editing.
  - NEVER open a PR on non-final Waves, and NEVER merge any PR (the owner performs Squash and merge).
- **MONOLITHIC FILE DISCIPLINE:** `VaultScreens.kt` (~4,208 lines), `RichEditorComponent.kt` (~3,543 lines), and `MainActivity.kt` (~1,256 lines) are large files. NEVER dump or read them end-to-end when a targeted line-range read suffices. Keep edits strictly surgical within the requested contiguous region and leave untouched code byte-for-byte intact.
- **SCOPE LOCK:** Touch ONLY files explicitly required for the current Wave/task. NEVER upgrade SDK, AGP, Kotlin, Compose, or dependency versions unless explicitly requested.
- **MULTI-AGENT HANDOFF (`CURRENT_TASK.md`):** Before starting non-trivial work, check whether `CURRENT_TASK.md` exists from another agent and do not overwrite an active plan unless asked. Delete `CURRENT_TASK.md` once the task is completed.
- **CONCISE ARABIC CHAT REPLIES:** Do not paste full files or long code dumps in chat (except verbatim snippets explicitly requested in Read-Only Discovery / CI Inspection). Reply concisely in clear, simple Egyptian Arabic with: active branch name, a compact commit table (Commit SHA, file, message, `[skip ci]` status), total changed files count, and PR link (when opened).

## 2. Project Identity, UI Context & Verified Stack
- **Repo:** `ahmed-badr-cr/Stealth-Vault-Simple` (default branch: `main`)
- **Gradle Root Project:** `StealthVaultNotes` | **App Name:** `Stealth Vault Simple`
- **Stealth Launcher Labels:** `المفكرة` (`.MainActivityArabic`, enabled by default) / `Notes` (`.MainActivityEnglish`, disabled by default — switched via `activity-alias` in `onStop()`).
- **Namespace:** `com.stealth.vaultnotes`
- **Application ID:** `com.stealth.vaultsimple` *(MUST stay distinct from namespace)*
- **Toolchain:** JDK `17` (Temurin), AGP `8.5.2`, Gradle `8.7` (system `gradle` in CI, no wrapper), Kotlin `1.9.24`, `minSdk = 26`, `compileSdk = 34`, `targetSdk = 34`, Build Tools `34.0.0`, `buildConfig = true`.
- **Release Config:** `isMinifyEnabled = true`, `isShrinkResources = true`, ProGuard config at `app/proguard-rules.pro`, `dependenciesInfo { includeInApk = false; includeInBundle = false }`.
- **Dependencies:** Compose BOM `2024.06.00` (Compiler `1.5.14`), Material 3, Material Icons Extended, `androidx.core:core-ktx:1.13.1`, `lifecycle-runtime-ktx:2.8.2`, `activity-compose:1.9.0`, `documentfile:1.0.1`, `gson:2.11.0`, `media3-exoplayer:1.3.1`, `media3-ui:1.3.1`, test `junit:4.13.2`.
- **Versioning:** `versionCode` from `GITHUB_RUN_NUMBER` (fallback `1`), `versionName = "1.0.0"`.
- **Primary Test Display Context:** `Smallest Width = 597 dp`, Transparent Navigation Bar enabled, true-black AMOLED dark theme (`#000000` canvas).
- **CI Pipeline (`.github/workflows/build.yml` — `Build Stealth Vault Simple APK`):** Triggers on `workflow_dispatch` and `pull_request` to `main` (`paths-ignore: ['**.md']`). Runs `gradle testDebugUnitTest --stacktrace`, `gradle assembleRelease --stacktrace`, persistent keystore signing, `apksigner verify`, and uploads Release APK + R8 mapping artifacts.

## 3. Non-Negotiable Security & Build Invariants
- **Offline & Zero-Backup:** NEVER add `android.permission.INTERNET` or any network/telemetry SDK. Preserve `android:allowBackup="false"`, `android:fullBackupContent="false"`, and `res/xml/data_extraction_rules.xml`.
- **Stealth & Privacy:**
  - Keep `FLAG_SECURE` active whenever the vault is unlocked (`MainActivity.syncWindowSecurityFlag()`).
  - Never expose vault/secret terms in launcher labels, public search bar UI, foreground service notifications (`VISIBILITY_SECRET` + generic text only), or local crash logs (`CrashReportManager` must keep redacting paths/URIs).
  - Preserve full isolation between `VaultMode.PRIMARY` and `VaultMode.DECOY` (separate keys, separate `decoy_` files/blob folders, passcode collision checks, zero UI cues leaking decoy existence in decoy mode).
  - Never replace or regenerate a missing vault AES key when encrypted vault files already exist on disk.
- **Release Signing & Secrets:** Preserve keystore signing via `VAULT_KEYSTORE_BASE64`, `VAULT_KEYSTORE_PASSWORD`, `VAULT_KEY_ALIAS`, `VAULT_KEY_PASSWORD`. Never fall back to unsigned release APKs and never log secrets.
- **R8 & ProGuard Safety:** Any new Gson-serialized data class/enum or WebView `@JavascriptInterface` method MUST be kept in `app/proguard-rules.pro`. Never disable R8 unless explicitly requested.
- **Red-Line Protected Files** *(DO NOT touch unless explicitly targeted)*:
  - `SecurityCrypto.kt` (passcode PBKDF2, Android Keystore key wrapping, primary/decoy AES-GCM, SAF import/restore, preview cleanup)
  - `VaultTransferService.kt` (encrypted-journal foreground transfers & crash recovery)
  - `PanicSensor.kt` (flip/shake emergency lock & auto-lock settings)
  - `AndroidManifest.xml`, `app/build.gradle.kts`, `app/proguard-rules.pro`, `res/xml/data_extraction_rules.xml`, `.github/workflows/build.yml`

## 4. Source Map
- **Main Source (`app/src/main/java/com/stealth/vaultnotes/`):**
  - `MainActivity.kt` (~1,256 lines) — public notes home, first-run setup, search-bar vault unlock, lifecycle/auto-lock, `FLAG_SECURE`
  - `VaultScreens.kt` (~4,208 lines) — secret vault UI, bottom dock, folders/trash, settings & decoy dialogs, `InAppMediaPagerViewer` (single ExoPlayer, single-page decrypt), `InAppPdfViewer` (`PdfRenderer` + `.txt`)
  - `RichEditorComponent.kt` (~3,543 lines) — sandboxed WebView HTML editor, `sanitizeEditorHtml`, formatting toolbar, PDF print export
  - `SecurityCrypto.kt` (~816 lines) | `VaultTransferService.kt` (~848 lines) | `DataModels.kt` (~633 lines)
  - `CrashReportManager.kt` (~406 lines) | `PanicSensor.kt` (~169 lines) | `AppLanguage.kt` (~156 lines) | `UiTheme.kt` (~109 lines) | `VaultApplication.kt` (12 lines)
- **Unit Tests (`app/src/test/java/com/stealth/vaultnotes/`):**
  - `AppLanguageTest.kt`, `DataModelsTest.kt`, `VaultTransferProgressTest.kt` *(add pure-JVM tests here for new logic; CI runs `gradle testDebugUnitTest` on every PR).*

## 5. Audit Rules (When Auditing Is Requested)
- Cap findings at **15 actionable items max**, sorted by real user impact:
  - **P1 (Critical):** Crash, data loss, key/vault exposure, plaintext leaks, stealth/decoy breach.
  - **P2 (Major):** Broken UX/lifecycle, wrong state, main-thread blocking I/O, broken access control or R8/ProGuard breakage.
  - **P3 (Minor):** Meaningful performance win or safe cleanup.
- Skip theoretical edge cases and style nitpicks.
