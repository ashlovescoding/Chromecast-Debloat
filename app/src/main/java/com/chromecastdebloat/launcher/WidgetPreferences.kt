package com.chromecastdebloat.launcher

import android.content.Context

/**
 * Stores clock style and home screen widget preferences.
 */
class WidgetPreferences(private val context: Context) {

    private val prefs = context.getSharedPreferences("adless_launcher_prefs", Context.MODE_PRIVATE)

    companion object {
        private const val KEY_CLOCK_STYLE = "clock_style"
        private const val KEY_SHOW_DATE = "widget_show_date"
        private const val KEY_SHOW_MEDIA = "widget_show_media"
        private const val KEY_SHOW_STORAGE = "widget_show_storage"
        private const val KEY_CUSTOM_NOTE = "widget_custom_note"

        const val CLOCK_MINIMAL = "minimal"
        const val CLOCK_BOLD_LARGE = "bold_large"
        const val CLOCK_CLASSIC_DATE = "classic_date"
        const val CLOCK_HIDDEN = "hidden"
    }

    fun getClockStyle(): String =
        prefs.getString(KEY_CLOCK_STYLE, CLOCK_MINIMAL) ?: CLOCK_MINIMAL

    fun setClockStyle(style: String) {
        prefs.edit().putString(KEY_CLOCK_STYLE, style).commit()
        SettingsBackup.save(context)
    }

    fun isShowDate(): Boolean = prefs.getBoolean(KEY_SHOW_DATE, true)
    fun setShowDate(show: Boolean) {
        prefs.edit().putBoolean(KEY_SHOW_DATE, show).commit()
        SettingsBackup.save(context)
    }

    fun isShowMedia(): Boolean = prefs.getBoolean(KEY_SHOW_MEDIA, true)
    fun setShowMedia(show: Boolean) {
        prefs.edit().putBoolean(KEY_SHOW_MEDIA, show).commit()
        SettingsBackup.save(context)
    }

    fun isShowStorage(): Boolean = prefs.getBoolean(KEY_SHOW_STORAGE, false)
    fun setShowStorage(show: Boolean) {
        prefs.edit().putBoolean(KEY_SHOW_STORAGE, show).commit()
        SettingsBackup.save(context)
    }

    fun getCustomNote(): String = prefs.getString(KEY_CUSTOM_NOTE, "") ?: ""
    fun setCustomNote(note: String) {
        prefs.edit().putString(KEY_CUSTOM_NOTE, note.trim()).commit()
        SettingsBackup.save(context)
    }
}
