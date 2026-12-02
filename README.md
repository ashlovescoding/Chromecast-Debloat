# Chromecast Debloater

A lightweight, ad-free custom Android TV / Google TV launcher built for the **Chromecast with Google TV (HD)**.

## Features
- **Zero ads, zero recommendations, zero telemetry**
- **Clean Bottom App Dock**: Single horizontal row of `16:9` rounded app tiles along the bottom, leaving your wallpaper unobstructed (starts empty by default so you only add what you use)
- **Device Name Header & Quick Controls**: Shows your Chromecast's device name alongside **Google Account**, **Wi-Fi**, **Bluetooth**, and **Settings** buttons
  - **Short-press Settings gear** → Chromecast System Settings
  - **Long-press Settings gear** → Chromecast Debloater Settings
- **Spotify / Media Now Playing Bar**: Live playback bar above your apps with album art, track/artist info, and Prev / Play-Pause / Next controls
- **Customizable Clock & Widgets**:
  - Clock styles: **Minimal**, **Bold Large**, **Classic + Date**, or **Hidden**
  - Widgets: **Date Display**, **Now Playing Bar**, **Free Storage**, and **Custom Note**
- **Custom Wallpapers & Themes**:
  - Pick an image file from your device or paste any `http://` / `https://` image URL
  - Cycle background dim (Light / Medium / Dark) for readability
  - Built-in themes: **Midnight**, **Deep Ocean**, **Aurora**, and **Pure OLED Black**
- **Add Apps to Home Screen**: Dedicated Settings page to toggle any TV or sideloaded app (e.g., SmartTube) on or off your home row

## How to Build the APK

### Option A: Android Studio (Local)
1. Open this folder in **Android Studio**.
2. Let Gradle sync and download the Android SDK 34 platform if prompted.
3. Click **Build → Build Bundle(s) / APK(s) → Build APK(s)**.
4. Your APK will be at `app/build/outputs/apk/debug/app-debug.apk`.

### Option B: GitHub Actions (No local Android Studio needed)
1. Go to the **Actions** tab and run **Build APK** (or it runs automatically on push).
2. Download `adless-tv-launcher-debug` from the workflow artifacts.

## How to Install & Set as Default on Chromecast with Google TV (HD)

1. On your Chromecast, enable **Developer options**:
   - **Settings → System → About → Android TV OS build** (click 7 times).
2. Go to **Settings → System → Developer options** and enable **USB debugging** / **Wireless debugging**.
3. From your PC with [Android Platform Tools (`adb`)](https://developer.android.com/tools/releases/platform-tools):
   ```bash
   adb connect <CHROMECAST_IP>:<PORT>
   adb install app-debug.apk
   adb shell cmd role add-role-holder android.app.role.HOME com.chromecastdebloat.launcher
   adb shell cmd notification allow_listener com.chromecastdebloat.launcher/com.chromecastdebloat.launcher.MediaNotificationListener
   ```
4. Disable the stock Google TV launcher so the **Home** button opens **Chromecast Debloater** directly:
   ```bash
   adb shell pm disable-user --user 0 com.google.android.apps.tv.launcherx
   ```
   *(To restore the stock Google TV launcher anytime, run: `adb shell pm enable com.google.android.apps.tv.launcherx`)*
