# Stealth Vault Simple

Stealth Vault Simple is a private Android notes app built with Kotlin, Jetpack Compose, Material 3, Media3 ExoPlayer, and Gson.

## Build and test

Run the JVM unit tests with the Gradle wrapper:

```bash
./gradlew testDebugUnitTest
```

The **Build Stealth Vault Simple APK** GitHub Actions workflow runs the unit tests and builds a release APK. It can be started manually from the Actions tab or runs for pull requests targeting `main` (subject to the workflow's path filters). The generated APK is published as a workflow artifact.

## Repository layout

- `app/src/main/` — Android application source and resources.
- `app/src/test/` — JVM unit tests.
- `app/src/androidTest/` — Android instrumentation tests.
- `.github/workflows/` — GitHub Actions workflows.
- Gradle build files — project and module build configuration.
