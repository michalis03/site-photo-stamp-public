# Site Photo Stamp

![Site Photo Stamp](docs/banner.png)

An Android camera for construction sites. It writes the date, time and exact place, such as `L38 · Core A · Zone 2`, along the bottom of every photo. It works fully offline.

![Setup, camera, drawing and photo screens](docs/screens.png)

## What it does

- **Your own sections.** 1 to 5 per project, with any names: Level, Core, Zone, Room. Leave one empty and it stays off the photo and out of the file name.
- **Several projects**, each with its own lists. Fill a list from a range, such as L00 to L50.
- **Camera.** Live stamp preview, zoom, tap to focus, focus and brightness lock, flash, torch, timer, grid, level line. The volume buttons take the photo.
- **Photos.** Browse by day, share or delete several at once, and draw arrows, boxes, circles and lines. A drawing is saved as a copy; the original is kept.
- **Clear file names**, such as `L38_CoreA_Zone2_2026-12-29_1435.jpg`, in the `Pictures/Site Photos` album.
- **Private.** No internet permission, account, ads or tracking.

Needs Android 10 or newer. Some camera functions depend on the phone. The app is in English.

## Build it

You need JDK 17 or newer and the Android SDK with platform 36 and build-tools 36.0.0. Set `ANDROID_HOME`, or put `sdk.dir=<path to the SDK>` in `local.properties`. Then:

```
./gradlew assembleDebug
```

The app is then in `app/build/outputs/apk/debug/`. On Windows, use `gradlew.bat`.

Run the tests with `./gradlew testDebugUnitTest`. They run on the computer, without a phone, and also draw the app's screens to `app/build/screens/`.

To sign release builds with your own key, add `signing.file=<path>` to `local.properties`. That file holds `storeFile`, `storePassword`, `keyAlias` and `keyPassword`. Keep it and the key out of the repository.

## How it is built

Kotlin, Jetpack Compose and CameraX. The main files, in `app/src/main/java/app/sitephotostamp/`:

- `Sites.kt`, `SitesStore.kt`: projects, sections and how they are saved
- `StampText.kt`, `StampLayout.kt`, `StampRenderer.kt`: what the stamp says and how it is drawn
- `CameraPilot.kt`: everything that talks to the camera
- `PhotoStore.kt`, `PhotoLibrary.kt`: saving and reading photos
- `Marks.kt`: drawing on photos

Made with the help of [Claude Code](https://claude.com/claude-code). Most button icons are Google's [Material Icons](https://github.com/google/material-design-icons), under the Apache License 2.0.

## Licence

[MIT](LICENSE)
