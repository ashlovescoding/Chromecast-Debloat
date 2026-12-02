package com.chromecastdebloat.launcher

import android.content.ContentValues
import android.content.Context
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import org.json.JSONArray
import org.json.JSONObject
import java.io.File

/**
 * Mirrors launcher settings (pinned apps, home apps, theme, widgets) to Downloads
 * via MediaStore (Android 10+) and File fallback so preferences survive reinstall.
 */
object SettingsBackup {

    private const val PREFS_NAME = "adless_launcher_prefs"
    private const val BACKUP_FILENAME = "chromecast_debloater_backup.json"

    private fun legacyBackupFile(): File {
        val downloads = Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOWNLOADS)
        return File(downloads, BACKUP_FILENAME)
    }

    fun save(context: Context) {
        try {
            val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            val json = JSONObject()
            for ((key, value) in prefs.all) {
                when (value) {
                    is Boolean -> json.put(key, value)
                    is Float -> json.put(key, value.toDouble())
                    is Int -> json.put(key, value)
                    is Long -> json.put(key, value)
                    is String -> json.put(key, value)
                    is Set<*> -> {
                        val arr = JSONArray()
                        value.filterIsInstance<String>().forEach { arr.put(it) }
                        json.put(key, arr)
                    }
                }
            }
            val payload = json.toString()

            val file = legacyBackupFile()
            if (Build.VERSION.SDK_INT < Build.VERSION_CODES.R || Environment.isExternalStorageManager()) {
                file.parentFile?.mkdirs()
                file.writeText(payload)
                return
            }

            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                val resolver = context.contentResolver
                val existingUri = findMediaStoreUri(context)
                val targetUri = existingUri ?: resolver.insert(
                    MediaStore.Downloads.EXTERNAL_CONTENT_URI,
                    ContentValues().apply {
                        put(MediaStore.Downloads.DISPLAY_NAME, BACKUP_FILENAME)
                        put(MediaStore.Downloads.MIME_TYPE, "application/json")
                        put(MediaStore.Downloads.RELATIVE_PATH, Environment.DIRECTORY_DOWNLOADS)
                    }
                )
                if (targetUri != null) {
                    resolver.openOutputStream(targetUri, "wt")?.use { out ->
                        out.write(payload.toByteArray(Charsets.UTF_8))
                    }
                }
            } else {
                val file = legacyBackupFile()
                file.parentFile?.mkdirs()
                file.writeText(payload)
            }
        } catch (_: Exception) {
        }
    }

    fun restoreIfNeeded(context: Context) {
        try {
            val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            if (prefs.getBoolean("home_initialized", false)) return

            val rawText = readBackupText(context) ?: return
            val json = JSONObject(rawText)
            val editor = prefs.edit()
            val keys = json.keys()
            while (keys.hasNext()) {
                val key = keys.next()
                when (val v = json.get(key)) {
                    is Boolean -> editor.putBoolean(key, v)
                    is Number -> {
                        if (key == "wallpaper_dim_alpha") {
                            editor.putFloat(key, v.toFloat())
                        } else {
                            editor.putInt(key, v.toInt())
                        }
                    }
                    is String -> editor.putString(key, v)
                    is JSONArray -> {
                        val set = HashSet<String>()
                        for (i in 0 until v.length()) {
                            set.add(v.getString(i))
                        }
                        editor.putStringSet(key, set)
                    }
                }
            }
            editor.putBoolean("first_run_guide_shown", true)
            editor.apply()
        } catch (_: Exception) {
        }
    }

    private fun readBackupText(context: Context): String? {
        val file = legacyBackupFile()
        if (file.exists() && file.canRead()) {
            return file.readText()
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            findMediaStoreUri(context)?.let { uri ->
                context.contentResolver.openInputStream(uri)?.use { input ->
                    return input.readBytes().toString(Charsets.UTF_8)
                }
            }
        }
        return null
    }

    private fun findMediaStoreUri(context: Context) =
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            context.contentResolver.query(
                MediaStore.Downloads.EXTERNAL_CONTENT_URI,
                arrayOf(MediaStore.Downloads._ID),
                "${MediaStore.Downloads.DISPLAY_NAME} = ?",
                arrayOf(BACKUP_FILENAME),
                null
            )?.use { cursor ->
                if (cursor.moveToFirst()) {
                    val id = cursor.getLong(0)
                    android.content.ContentUris.withAppendedId(
                        MediaStore.Downloads.EXTERNAL_CONTENT_URI,
                        id
                    )
                } else null
            }
        } else null
}
