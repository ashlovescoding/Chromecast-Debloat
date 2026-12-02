package com.chromecastdebloat.launcher

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import java.io.File
import java.io.FileOutputStream
import java.net.HttpURLConnection
import java.net.URL

/**
 * Manages custom image wallpapers (from local file or URL) and built-in tvOS-style presets.
 */
class WallpaperManager(private val context: Context) {

    private val prefs = context.getSharedPreferences("adless_launcher_prefs", Context.MODE_PRIVATE)
    private val wallpaperFile = File(context.filesDir, "custom_wallpaper.jpg")

    companion object {
        private const val KEY_PRESET = "wallpaper_preset"
        private const val KEY_DIM_ALPHA = "wallpaper_dim_alpha"

        const val PRESET_CUSTOM = "custom"
        const val PRESET_MIDNIGHT = "midnight"
        const val PRESET_OCEAN = "ocean"
        const val PRESET_AURORA = "aurora"
        const val PRESET_OLED = "oled"
        const val PRESET_SUNSET = "sunset"
        const val PRESET_VIOLET = "violet"
        const val PRESET_FOREST = "forest"
        const val PRESET_CYBER = "cyber"
        const val PRESET_MOCHA = "mocha"
        const val PRESET_ARCTIC = "arctic"
    }

    fun getActivePreset(): String =
        prefs.getString(KEY_PRESET, PRESET_MIDNIGHT) ?: PRESET_MIDNIGHT

    fun setPreset(preset: String) {
        prefs.edit().putString(KEY_PRESET, preset).commit()
        SettingsBackup.save(context)
    }

    fun getDimAlpha(): Float = prefs.getFloat(KEY_DIM_ALPHA, 0.35f)

    fun setDimAlpha(alpha: Float) {
        prefs.edit().putFloat(KEY_DIM_ALPHA, alpha.coerceIn(0f, 0.75f)).commit()
        SettingsBackup.save(context)
    }

    fun loadCustomBitmap(): Bitmap? {
        if (getActivePreset() != PRESET_CUSTOM || !wallpaperFile.exists()) return null
        return BitmapFactory.decodeFile(wallpaperFile.absolutePath)
    }

    fun saveFromUri(uri: Uri): Boolean {
        return try {
            context.contentResolver.openInputStream(uri)?.use { input ->
                val bytes = input.readBytes()
                saveScaledBytes(bytes)
            } ?: false
        } catch (_: Exception) {
            false
        }
    }

    fun saveFromUrl(urlString: String): Boolean {
        return try {
            val url = URL(urlString.trim())
            val conn = (url.openConnection() as HttpURLConnection).apply {
                connectTimeout = 10_000
                readTimeout = 15_000
                instanceFollowRedirects = true
            }
            conn.inputStream.use { input ->
                val bytes = input.readBytes()
                saveScaledBytes(bytes)
            }
        } catch (_: Exception) {
            false
        }
    }

    private fun saveScaledBytes(bytes: ByteArray): Boolean {
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeByteArray(bytes, 0, bytes.size, bounds)
        if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return false

        // Keep decoded wallpaper within 1080p to stay light on Chromecast HD RAM
        var sampleSize = 1
        while (bounds.outWidth / sampleSize > 1920 || bounds.outHeight / sampleSize > 1080) {
            sampleSize *= 2
        }

        val decodeOpts = BitmapFactory.Options().apply { inSampleSize = sampleSize }
        val bitmap = BitmapFactory.decodeByteArray(bytes, 0, bytes.size, decodeOpts) ?: return false

        FileOutputStream(wallpaperFile).use { out ->
            bitmap.compress(Bitmap.CompressFormat.JPEG, 90, out)
        }
        bitmap.recycle()
        setPreset(PRESET_CUSTOM)
        return true
    }
}
