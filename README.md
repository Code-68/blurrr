# Widget Blur Control — LSPosed module

An experimental legacy-Xposed module plus a small settings activity. Its intended target is Samsung One UI Home (`com.sec.android.app.launcher`).

## Build

Requirements: JDK 17, Android SDK Platform 34, Android Build Tools 34.0.0, and Gradle 8.7.

### Android Studio

1. Open this project folder in Android Studio.
2. Install Android SDK Platform 34 and Build Tools 34.0.0 when prompted.
3. Sync Gradle, then choose **Build → Build APK(s)**.
4. The debug APK is created at `app/build/outputs/apk/debug/app-debug.apk`.

### GitHub Actions

The included workflow builds a debug APK on every push to `main`/`master`, or when **Build Widget Blur APK → Run workflow** is selected in the repository's Actions tab. Download the `widget-blur-debug-apk` artifact from that run.

## Install and configure

1. Install the APK on the rooted phone with LSPosed active.
2. In LSPosed, enable **Widget Blur Control**.
3. Set its scope to **One UI Home** (`com.sec.android.app.launcher`) only.
4. Reboot, or restart One UI Home after enabling the module.
5. Open **Widget Blur Control** to adjust the settings. Restart One UI Home after changing them.

## Settings

- Enable widget blur: master toggle.
- Bypass low-RAM check: forces the low-RAM test to return false inside One UI Home only.
- Blur radius: 0–50.
- Saturation: 0.00–2.00.

## Important limitations

This is a best-effort experimental module, not a verified One UI 9 / Android 17 widget-blur fix. It hooks candidate Samsung class and method names and logs which hooks are actually found. Samsung may use different internal checks on a particular One UI build. In particular, compiling and installing the APK does **not** guarantee that Samsung's AppWidget host will report wallpaper blur as supported or that widgets will render with blur.

The module is built against the legacy Xposed API 82 and must be used with a framework that supports legacy Xposed modules. The Xposed API is a compile-only dependency and is not bundled in the APK.
