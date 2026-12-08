# Build and dependency notes

- Android Gradle Plugin: 9.4.1
- Gradle Wrapper: 9.6.0
- Kotlin Gradle Plugin / Compose compiler plugin: 2.5.0
- WorkManager: androidx.work:work-runtime-ktx:2.12.0
- Google Maven and Maven Central are configured in settings.gradle.kts.
- Public export path is a compile-time literal: `Download/Owly Movie/`.

The previous Kotlin plugin version (2.2.10) was outside the fully supported AGP range for AGP 9.4.1. This could prevent Gradle project sync and leave WorkManager types unresolved in the IDE even though the module dependency was declared. The Kotlin plugin is now aligned with AGP 9.4.1.

The build was not executed in the packaging environment because the Gradle distribution and Android SDK are not available there. Run `./gradlew :app:compileDebugKotlin` after Gradle sync on a machine with network access to Google Maven and the Android SDK installed.
