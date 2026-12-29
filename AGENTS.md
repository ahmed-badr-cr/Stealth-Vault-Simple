# Agent Instructions (`AGENTS.md`)

## Build & Test Policy (GitHub Actions Only)

- **Do NOT run local Gradle builds or local Gradle tests** (`gradle`, `./gradlew`, `assembleDebug`, `assembleRelease`, `testDebugUnitTest`, Android SDK downloads, etc.) inside the agent's local or cloud VM environment.
- **Rely on GitHub Actions CI** (`.github/workflows/build.yml`) for compiling, running unit tests, building, and signing the Release APK.
- **Workflow for every change:**
  1. Make code edits cleanly on a dedicated branch (never push directly to `main` unless explicitly requested).
  2. You may run instant, zero-download checks (e.g., `git status`, `git diff`, or `node --check` on embedded WebView JavaScript) before committing.
  3. Commit only intended source/test files (never commit `.gradle/`, `app/build/`, or temporary files).
  4. Push the branch and open a Pull Request targeting `main` so GitHub Actions runs `testDebugUnitTest` and `assembleRelease`.
  5. Monitor the GitHub Actions workflow via `gh pr checks` / `gh run view` and address any compiler or test errors reported by CI.
