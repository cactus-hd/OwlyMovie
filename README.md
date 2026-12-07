# Owly Movie

![Android](https://img.shields.io/badge/Platform-Android-3DDC84?logo=android&logoColor=white)
![Kotlin](https://img.shields.io/badge/Language-Kotlin-7F52FF?logo=kotlin&logoColor=white)
![Jetpack Compose](https://img.shields.io/badge/UI-Jetpack%20Compose-4285F4?logo=jetpackcompose&logoColor=white)

Owly Movie is an Android movie and series discovery app built with **Kotlin** and **Jetpack Compose**. Browse a streaming-style catalog, search titles, save a personal watchlist, explore title details, and play available movie or episode sources.

## Features

- Browse movies and TV series with paginated catalog loading
- Discover featured, recently added, and highly rated titles
- Filter the catalog by genre and sort order
- Search titles with content-type and genre filters
- Save and manage a local watchlist
- View title information, IMDb ratings, descriptions, seasons, and episodes
- Select an available source quality and play video with AndroidX Media3
- Light and dark themes with Google Sans typography and animated Compose UI
- Immersive edge-to-edge playback with a bundled Lottie loading animation
- Owly custom launcher branding from the supplied cinema-owl artwork

## Tech Stack

- Kotlin
- Jetpack Compose and Material 3
- Navigation Compose
- AndroidX Lifecycle ViewModel Compose
- Coil for image loading
- OkHttp for catalog requests
- Retrofit 2 and Gson (API module)
- AndroidX Media3 ExoPlayer
- Lottie Compose

## Requirements

- Android 13 (API 33) or higher
- Android Studio with a compatible Android Gradle Plugin and SDK

## Getting Started

1. Clone the repository:
   ```bash
   git clone https://github.com/cactus-hd/MovieApp_Compose.git
   ```
2. Open the project in Android Studio.
3. Sync Gradle and run the `app` configuration on an Android device or emulator.

## Latest update

- Added HLS (`.m3u8`) and MPEG-DASH (`.mpd`) playback modules to Media3, matching the upstream CCloud player dependencies.
- Kept the stream URL intact and delegated media-type detection to Media3, following CCloud's `MediaItem.fromUri(...)` playback flow.
- Enabled cleartext traffic to match the upstream manifest for HTTP media sources.
- Added a persisted Light / Dark theme switch.
- Kept the first-run onboarding screen and its `sleeping.json` animation.
- Reworked the main bottom navigation as a floating pill.
- Made playback immersive edge-to-edge: player content ignores browsing-screen safe-area padding and system bars are hidden only while the player is active.
- Added the supplied `Cute Boy Running.json` animation as the in-player buffering/loading state.
- Applied the supplied purple owl cinema logo to the launcher icon and startup screen.
- Enabled AGP 9.3+ R8 code/resource optimization for release builds and removed unused Accompanist dependencies and unreferenced image/Lottie assets.

## Icon pack integration

The Kubai Icons project does not publish a native Jetpack Compose package. It provides static SVG exports and web-framework packages; SVGs can be converted into Android `VectorDrawable` resources for native Compose. The current build does not add the React/JavaScript packages to the Android app, so it avoids shipping an unnecessary web runtime. See [Kubai Icons](https://icons.kubai.design/) for the source and exportable SVG assets.

## Build

Open the project root in Android Studio, sync Gradle, then run the `app` configuration. Playback depends on the availability and compatibility of the external stream URL returned by the CCloud API.
