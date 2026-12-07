<p align="center">
  <img src="app/src/main/res/drawable-nodpi/owly_logo.webp" alt="Owly Movie logo" width="148" />
</p>

<h1 align="center">Owly Movie</h1>

<p align="center">
  <strong>Discover something worth watching.</strong><br />
  A movie and TV series discovery app for Android.
</p>

<p align="center">
  <img src="https://img.shields.io/badge/Platform-Android%2013%2B-3DDC84?logo=android&logoColor=white" alt="Android 13+" />
  <img src="https://img.shields.io/badge/Language-Kotlin-7F52FF?logo=kotlin&logoColor=white" alt="Kotlin" />
  <img src="https://img.shields.io/badge/UI-Jetpack%20Compose-4285F4?logo=jetpackcompose&logoColor=white" alt="Jetpack Compose" />
  <img src="https://img.shields.io/badge/Player-AndroidX%20Media3-1E293B?logo=android&logoColor=white" alt="AndroidX Media3" />
</p>

---

## 📱 Preview

<p align="center">
  <img src="1.jpg" alt="Owly Movie catalog screen" width="28%" />&nbsp;&nbsp;
  <img src="2.jpg" alt="Movie details screen — The Shawshank Redemption" width="28%" />&nbsp;&nbsp;
  <img src="3.jpg" alt="Movie details screen — The Silence of the Lambs" width="28%" />
</p>

## ✨ What you can do

- Explore a catalog of movies and TV series.
- Search titles and refine results by content type and genre.
- Browse featured, recently added, and highly rated titles.
- Check descriptions, IMDb ratings, cast details, seasons, and episodes.
- Save titles to your personal **My List**.
- Play available movie and episode sources with HLS and MPEG-DASH support.
- Switch between light and dark themes, with an immersive video player and animated loading states.

## 🛠️ Built with

| Area | Technology |
| --- | --- |
| Language & UI | Kotlin · Jetpack Compose · Material 3 |
| App structure | ViewModel · Navigation Compose |
| Networking & data | Retrofit · OkHttp · Gson |
| Image loading | Coil |
| Video playback | AndroidX Media3 ExoPlayer · HLS · DASH |
| Animation | Lottie Compose |

## 🚀 Run locally

**Requirements:** Android Studio, Android SDK 37, and an Android 13+ device or emulator.

```bash
git clone https://github.com/cactus-hd/MovieApp_Compose.git
cd MovieApp_Compose
./gradlew assembleDebug
```

On Windows, use `gradlew.bat assembleDebug`. You can also open the project in Android Studio, sync Gradle, and run the `app` configuration.

> **Streaming note:** Playback depends on the availability and compatibility of the source URLs returned by the upstream service. A source may become unavailable or expire independently of the app.

## 🙏 Credits

Owly Movie is built on and adapts parts of the open-source **[CCloud](https://github.com/code3-dev/CCloud)** project, including its streaming foundation. Our sincere thanks to the CCloud creators and contributors for sharing their work and providing a great starting point.

CCloud is released under the MIT License. The applicable upstream copyright and license notice are included in [`THIRD_PARTY_NOTICES.md`](THIRD_PARTY_NOTICES.md).

---

<p align="center">
  hope ypu enjoy my project. 🎬
</p>
