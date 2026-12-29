# AGENTS.md — Stealth Vault Simple

## 1. Agent Operating Rules (Strict — Quota & Safety)
- **NO LOCAL BUILDS OR TESTS:** NEVER run `gradle`, `./gradlew`, `assembleDebug`, `assembleRelease`, `test`, or any Android compile/emulator commands locally. All builds and verification run externally via GitHub Actions.
- **STATIC VERIFICATION ONLY:** Before pushing, manually verify imports, types, Compose syntax, and references in modified files.
- **TEMPORARY TASK PLAN (`CURRENT_TASK.md`):**
- Before coding any new feature or multi-step task, create/overwrite `CURRENT_TASK.md` in the repo root with the goal, target files, and numbered checklist steps (`[ ]`).
- Use `CURRENT_TASK.md` as your working reference during execution and mark completed steps (`[x]`) as you go.
- **Auto-Cleanup:** Once the feature is fully implemented and confirmed working by the user (or immediately before starting a brand-new unrelated task), **delete `CURRENT_TASK.md`** so the repository stays completely clean.
- *(Skip `CURRENT_TASK.md` for tiny 1-line tweaks to save quota.)*
- **SILENT CHAT (NO CODE DUMPS):** Edit files directly in the repository. NEVER paste full file contents or long code blocks in chat. Reply in **3–5 short lines in simple Arabic** stating:
1. What was changed (in plain non-technical terms).
2. Which files were modified.
3. The branch name pushed to.
- **GIT HYGIENE:** NEVER commit or push directly to `main`. Create a dedicated feature/fix branch per task.
- **SCOPE LOCK:** Touch ONLY the files required for the requested task. NEVER upgrade SDK, AGP, Kotlin, or library versions unless explicitly requested.

## 2. Project Identity & Stack
- **Repo:** `ahmed-badr-cr/Stealth-Vault-Simple` (default branch: `main`)
- **Project Name:** `StealthVaultNotes` | **App Name:** `Stealth Vault Simple`
- **Namespace:** `com.stealth.vaultnotes`
- **Application ID:** `com.stealth.vaultsimple` *(MUST stay distinct from namespace)*
- **Stack:** Kotlin `1.9.24`, Jetpack Compose (`compose = true`, BOM `2024.06.00`, Compiler `1.5.14`), Material 3, Material Icons Extended, `androidx.core:core-ktx:1.13.1`, `lifecycle-runtime-ktx:2.8.2`, `activity-compose:1.9.0`, `documentfile:1.0.1`, `gson:2.11.0`, `media3-exoplayer:1.3.1`, `media3-ui:1.3.1`.
- **Toolchain:** JDK 17, AGP `8.5.2`, `minSdk 26`, `compileSdk / targetSdk 34`, Build Tools `34.0.0`, `buildConfig = true`, `isMinifyEnabled = false`.
- **Versioning:** `versionCode` from `GITHUB_RUN_NUMBER` (fallback `1`), `versionName = "1.0.0"`.
- **CI Pipeline:** `.github/workflows/build.yml` (`workflow_dispatch` manual trigger). Uses system `gradle assembleRelease --no-daemon --stacktrace` (no Gradle wrapper in repo), signs with persistent keystore secrets, verifies via `apksigner`, and uploads `Stealth-Vault-Simple-v1.0.0-Release-APK`.

## 3. Non-Negotiable Invariants
- **Release Signing & Secrets:** Preserve keystore signing via `VAULT_KEYSTORE_BASE64`, `VAULT_KEYSTORE_PASSWORD`, `VAULT_KEY_ALIAS`, `VAULT_KEY_PASSWORD`. Never fall back to unsigned release APKs and never expose secrets in code, logs, or chat.
- **No Speculative Minification:** Do not enable R8 (`isMinifyEnabled = true`) or resource shrinking unless explicitly requested.
- **Red-Line Protected Files** *(do not modify unless the task explicitly targets them)*:
- `SecurityCrypto.kt` (encryption, keys, vault crypto)
- `VaultTransferService.kt` (background vault transfers)
- `PanicSensor.kt` (panic sensor trigger)
- `AndroidManifest.xml`, `app/build.gradle.kts`, `.github/workflows/build.yml`

## 4. Source Map (`app/src/main/java/com/stealth/vaultnotes/`)
- **Security:** `SecurityCrypto.kt`, `PanicSensor.kt`
- **UI & Editor:** `MainActivity.kt`, `VaultScreens.kt`, `RichEditorComponent.kt`, `AppLanguage.kt`
- **Services & Models:** `VaultTransferService.kt`, `ReminderReceiver.kt`, `DataModels.kt`
- **Diagnostics:** `VaultApplication.kt`, `CrashReportManager.kt`

## 5. Audit Rules (When Auditing Is Requested)
- Cap findings at **15 actionable items max**, sorted by real user impact:
- **P1 (Critical):** Crash, data loss, key/vault exposure, plaintext leaks.
- **P2 (Major):** Broken UX/lifecycle, wrong state, main-thread blocking I/O, broken access control.
- **P3 (Minor):** Meaningful performance win or targeted cleanup.
- Skip theoretical edge cases and style nitpicks.
