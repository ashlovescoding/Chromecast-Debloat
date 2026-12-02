package com.adlesstv.launcher

import android.content.Context
import android.os.Environment
import org.json.JSONArray
import org.json.JSONObject
import java.io.File

/**
 * Mirrors launcher settings (pinned apps, home apps, theme, widgets) to Download/chromecast_debloater_backup.json
 * so preferences survive uninstall/reinstall.
 */
object SettingsBackup {

    private const val PREFS_NAME = "adless_launcher_prefs"
    private const val BACKUP_FILENAME = "chromecast_debloater_backup.json"

    private fun backupFile(): File {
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
            val file = backupFile()
            file.parentFile?.mkdirs()
            file.writeText(json.toString())
        } catch (_: Exception) {
        }
    }

    fun restoreIfNeeded(context: Context) {
        try {
            val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            if (prefs.getBoolean("home_initialized", false)) return

            val file = backupFile()
            if (!file.exists()) return

            val json = JSONObject(file.readText())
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
}
