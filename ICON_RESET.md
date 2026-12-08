# Icon system reset

This project uses the standard Google Compose Material Icons API only:

- `androidx.compose.material.icons.Icons`
- `Icons.Rounded.*`
- `Icons.AutoMirrored.Rounded.*`

The Gradle dependency is declared in `app/build.gradle.kts`:

```kotlin
implementation("androidx.compose.material:material-icons-extended")
```

There is no `OwlyIcons.kt`, no `cubicTo`-based custom vector icon object, and no Feather/third-party icon pack.

**Important when updating an existing checkout:** delete the old file if it remains from an earlier extraction:
`app/src/main/java/com/amir/movieapp/ui/icons/OwlyIcons.kt`

Prefer extracting this archive into a new, empty directory rather than overwriting an older project directory. Then run Gradle Sync so Android Studio resolves `material-icons-extended`.
