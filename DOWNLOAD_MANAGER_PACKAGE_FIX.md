# Download manager package fix

`OwlyDownloadManager` now lives in the same package as `OwlyDownloadService`:

`com.amir.movieapp.downloads`

This removes the cross-package import from the service and keeps all download-related consumers on one canonical package. The previous `utils/OwlyDownloadManager.kt` file was moved (not duplicated), and `DetailsScreen`, `PlayerScreen`, and `DownloadsScreen` now import the new package.

No Media3 API or download behavior was changed in this fix.

## Files changed
- `app/src/main/java/com/amir/movieapp/downloads/OwlyDownloadManager.kt` (moved and package updated)
- `app/src/main/java/com/amir/movieapp/downloads/OwlyDownloadService.kt` (same-package reference; redundant import removed)
- `app/src/main/java/com/amir/movieapp/navigation/DetailsScreen.kt` (import updated)
- `app/src/main/java/com/amir/movieapp/navigation/PlayerScreen.kt` (import updated)
- `app/src/main/java/com/amir/movieapp/navigation/DownloadsScreen.kt` (import updated)
