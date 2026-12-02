# Adless TV Launcher

A lightweight, ad-free, **Apple TV (tvOS)-inspired** custom Android TV / Google TV launcher built for the **Chromecast with Google TV (HD)**.

## Features
- **Zero ads, zero recommendations, zero telemetry**
- **tvOS-Style Design**: 5-column rounded-corner 16:9 tiles, smooth focus scaling, crisp white focus ring, frosted pill buttons, and clean typography
- **Custom Wallpapers**:
  - Pick an image file from your device
  - Download & apply any wallpaper from an `http://` or `https://` image URL
  - Cycle background dim (Light / Medium / Dark) for readability
  - Built-in gradient themes: **Midnight**, **Deep Ocean**, **Aurora**, and **Pure OLED Black**
- **Shows both TV & sideloaded apps** (e.g., SmartTube)
- **Pin to Top & Hide Apps** (long-press **OK** on any app tile)

## How to Build the APK

### Option A: Android Studio (Local)
1. Open this folder in **Android Studio**.
2. Let Gradle sync and download the Android SDK 34 platform if prompted.
3. Click **Build → Build Bundle(s) / APK(s) → Build APK(s)**.
4. Your APK will be at `app/build/outputs/apk/debug/app-debug.apk`.

### Option B: GitHub Actions (No local Android Studio needed)
1. Push this folder to a GitHub repository.
2. Go to the **Actions** tab and run **Build APK** (or it runs automatically on push).
3. Download `adless-tv-launcher-debug` from the workflow artifacts.

## How to Install & Set as Default on Chromecast with Google TV (HD)

1. On your Chromecast, enable **Developer options**:
   - **Settings → System → About → Android TV OS build** (click 7 times).
2. Go to **Settings → System → Developer options** and enable **USB debugging / Wireless debugging** (note your Chromecast's IP address, e.g. `192.168.1.50`).
3. From your PC with [Android Platform Tools (`adb`)](https://developer.android.com/tools/releases/platform-tools):
   ```bash
   adb connect <CHROMECAST_IP>:5555
   adb install app-debug.apk
   ```
4. Disable the stock Google TV launcher so the **Home** button opens **Adless TV** directly:
   ```bash
   adb shell pm disable-user --user 0 com.google.android.apps.tv.launcherx
   ```
   *(To restore the stock Google TV launcher anytime, run: `adb shell pm enable com.google.android.apps.tv.launcherx`)*
