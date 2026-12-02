package com.chromecastdebloat.launcher

import android.content.Intent
import android.os.Bundle
import android.provider.Settings
import android.text.InputType
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.EditText
import android.widget.TextView
import android.widget.Toast
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AlertDialog
import androidx.appcompat.app.AppCompatActivity
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.RecyclerView
import java.util.concurrent.Executors

/**
 * Revamped tvOS-style settings screen with Home Screen Apps, Clock & Widgets, Wallpaper, and System Settings.
 */
class SettingsActivity : AppCompatActivity() {

    private data class SettingItem(
        val title: String,
        val summary: String,
        val trailing: String,
        val onClick: () -> Unit
    )

    private lateinit var wallpaperManager: WallpaperManager
    private lateinit var widgetPrefs: WidgetPreferences
    private lateinit var repository: AppRepository
    private lateinit var recyclerView: RecyclerView
    private val ioExecutor = Executors.newSingleThreadExecutor()

    private val requestStoragePermission = registerForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { granted ->
        if (granted) {
            openDeviceImagePicker()
        } else {
            Toast.makeText(this, R.string.storage_permission_needed, Toast.LENGTH_LONG).show()
        }
    }

    private fun openDeviceImagePicker() {
        if (!DeviceImagePicker.hasPermission(this)) {
            requestStoragePermission.launch(DeviceImagePicker.requiredPermission())
            return
        }
        DeviceImagePicker.show(this) { uri ->
            ioExecutor.execute {
                val ok = wallpaperManager.saveFromUri(uri)
                runOnUiThread {
                    if (ok) {
                        Toast.makeText(this, R.string.wallpaper_updated, Toast.LENGTH_SHORT).show()
                        refreshItems()
                    } else {
                        Toast.makeText(this, R.string.wallpaper_error, Toast.LENGTH_SHORT).show()
                    }
                }
            }
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_settings)

        wallpaperManager = WallpaperManager(this)
        widgetPrefs = WidgetPreferences(this)
        repository = AppRepository(this)
        recyclerView = findViewById(R.id.rvSettings)
        recyclerView.layoutManager = LinearLayoutManager(this)

        refreshItems()
    }

    override fun onResume() {
        super.onResume()
        refreshItems()
    }

    override fun onDestroy() {
        super.onDestroy()
        ioExecutor.shutdownNow()
    }

    private fun refreshItems() {
        val homeCount = repository.loadHomeApps().size
        val dimLabel = when {
            wallpaperManager.getDimAlpha() < 0.25f -> getString(R.string.dim_light)
            wallpaperManager.getDimAlpha() < 0.55f -> getString(R.string.dim_medium)
            else -> getString(R.string.dim_dark)
        }
        val activeTheme = when (wallpaperManager.getActivePreset()) {
            WallpaperManager.PRESET_CUSTOM -> getString(R.string.theme_custom)
            WallpaperManager.PRESET_OCEAN -> getString(R.string.theme_ocean)
            WallpaperManager.PRESET_AURORA -> getString(R.string.theme_aurora)
            WallpaperManager.PRESET_OLED -> getString(R.string.theme_oled)
            WallpaperManager.PRESET_SUNSET -> getString(R.string.theme_sunset)
            WallpaperManager.PRESET_VIOLET -> getString(R.string.theme_violet)
            WallpaperManager.PRESET_FOREST -> getString(R.string.theme_forest)
            WallpaperManager.PRESET_CYBER -> getString(R.string.theme_cyber)
            WallpaperManager.PRESET_MOCHA -> getString(R.string.theme_mocha)
            WallpaperManager.PRESET_ARCTIC -> getString(R.string.theme_arctic)
            else -> getString(R.string.theme_midnight)
        }
        val clockLabel = when (widgetPrefs.getClockStyle()) {
            WidgetPreferences.CLOCK_BOLD_LARGE -> getString(R.string.clock_bold_large)
            WidgetPreferences.CLOCK_CLASSIC_DATE -> getString(R.string.clock_classic_date)
            WidgetPreferences.CLOCK_HIDDEN -> getString(R.string.clock_hidden)
            else -> getString(R.string.clock_minimal)
        }
        val mediaStatus = when {
            !widgetPrefs.isShowMedia() -> getString(R.string.status_off)
            !hasNotificationAccess() -> getString(R.string.status_needs_access)
            else -> getString(R.string.status_on)
        }

        val items = listOf(
            SettingItem(
                title = getString(R.string.manage_apps_title),
                summary = getString(R.string.manage_apps_row_summary),
                trailing = getString(R.string.apps_count_badge, homeCount)
            ) {
                startActivity(Intent(this, ManageAppsActivity::class.java))
            },
            SettingItem(
                title = getString(R.string.clock_style_title),
                summary = getString(R.string.clock_style_summary),
                trailing = clockLabel
            ) {
                showClockStyleDialog()
            },
            SettingItem(
                title = getString(R.string.widget_date_title),
                summary = getString(R.string.widget_date_summary),
                trailing = getString(if (widgetPrefs.isShowDate()) R.string.status_on else R.string.status_off)
            ) {
                widgetPrefs.setShowDate(!widgetPrefs.isShowDate())
                refreshItems()
            },
            SettingItem(
                title = getString(R.string.widget_media_title),
                summary = getString(R.string.widget_media_summary),
                trailing = mediaStatus
            ) {
                if (!hasNotificationAccess()) {
                    try {
                        startActivity(Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS))
                    } catch (_: Exception) {
                        Toast.makeText(this, R.string.media_access_hint, Toast.LENGTH_LONG).show()
                        try {
                            startActivity(Intent(Settings.ACTION_SETTINGS))
                        } catch (_: Exception) {
                        }
                    }
                } else {
                    widgetPrefs.setShowMedia(!widgetPrefs.isShowMedia())
                    refreshItems()
                }
            },
            SettingItem(
                title = getString(R.string.widget_storage_title),
                summary = getString(R.string.widget_storage_summary),
                trailing = getString(if (widgetPrefs.isShowStorage()) R.string.status_on else R.string.status_off)
            ) {
                widgetPrefs.setShowStorage(!widgetPrefs.isShowStorage())
                refreshItems()
            },
            SettingItem(
                title = getString(R.string.widget_note_title),
                summary = getString(R.string.widget_note_summary),
                trailing = widgetPrefs.getCustomNote().ifBlank { getString(R.string.status_off) }
            ) {
                showCustomNoteDialog()
            },
            SettingItem(
                title = getString(R.string.wp_pick_file),
                summary = getString(R.string.wp_pick_file_summary),
                trailing = activeTheme
            ) {
                openDeviceImagePicker()
            },
            SettingItem(
                title = getString(R.string.wp_from_url),
                summary = getString(R.string.wp_from_url_summary),
                trailing = ">"
            ) {
                showUrlInputDialog()
            },
            SettingItem(
                title = getString(R.string.wp_cycle_dim_title),
                summary = getString(R.string.wp_cycle_dim_summary),
                trailing = dimLabel
            ) {
                val nextAlpha = when {
                    wallpaperManager.getDimAlpha() < 0.25f -> 0.40f
                    wallpaperManager.getDimAlpha() < 0.55f -> 0.65f
                    else -> 0.15f
                }
                wallpaperManager.setDimAlpha(nextAlpha)
                refreshItems()
            },
            SettingItem(
                title = getString(R.string.wp_theme_title),
                summary = getString(R.string.wp_theme_summary),
                trailing = activeTheme
            ) {
                showThemePickerDialog()
            },
            SettingItem(
                title = getString(R.string.system_settings_title),
                summary = getString(R.string.system_settings_summary),
                trailing = ">"
            ) {
                startActivity(Intent(Settings.ACTION_SETTINGS))
            }
        )

        recyclerView.adapter = SettingsAdapter(items)
    }

    private fun hasNotificationAccess(): Boolean {
        val enabled = Settings.Secure.getString(contentResolver, "enabled_notification_listeners") ?: return false
        return enabled.contains(packageName)
    }

    private fun showClockStyleDialog() {
        val labels = arrayOf(
            getString(R.string.clock_minimal),
            getString(R.string.clock_bold_large),
            getString(R.string.clock_classic_date),
            getString(R.string.clock_hidden)
        )
        val styles = arrayOf(
            WidgetPreferences.CLOCK_MINIMAL,
            WidgetPreferences.CLOCK_BOLD_LARGE,
            WidgetPreferences.CLOCK_CLASSIC_DATE,
            WidgetPreferences.CLOCK_HIDDEN
        )
        AlertDialog.Builder(this)
            .setTitle(R.string.clock_style_title)
            .setItems(labels) { _, which ->
                widgetPrefs.setClockStyle(styles[which])
                refreshItems()
            }
            .show()
    }

    private fun showCustomNoteDialog() {
        val input = EditText(this).apply {
            hint = getString(R.string.widget_note_hint)
            setText(widgetPrefs.getCustomNote())
            setSingleLine(true)
        }
        AlertDialog.Builder(this)
            .setTitle(R.string.widget_note_title)
            .setView(input)
            .setPositiveButton(R.string.wp_download_apply) { _, _ ->
                widgetPrefs.setCustomNote(input.text.toString())
                refreshItems()
            }
            .setNeutralButton(R.string.action_clear) { _, _ ->
                widgetPrefs.setCustomNote("")
                refreshItems()
            }
            .setNegativeButton(android.R.string.cancel, null)
            .show()
    }

    private fun showThemePickerDialog() {
        val labels = arrayOf(
            getString(R.string.theme_midnight),
            getString(R.string.theme_ocean),
            getString(R.string.theme_aurora),
            getString(R.string.theme_oled),
            getString(R.string.theme_sunset),
            getString(R.string.theme_violet),
            getString(R.string.theme_forest),
            getString(R.string.theme_cyber),
            getString(R.string.theme_mocha),
            getString(R.string.theme_arctic)
        )
        val presets = arrayOf(
            WallpaperManager.PRESET_MIDNIGHT,
            WallpaperManager.PRESET_OCEAN,
            WallpaperManager.PRESET_AURORA,
            WallpaperManager.PRESET_OLED,
            WallpaperManager.PRESET_SUNSET,
            WallpaperManager.PRESET_VIOLET,
            WallpaperManager.PRESET_FOREST,
            WallpaperManager.PRESET_CYBER,
            WallpaperManager.PRESET_MOCHA,
            WallpaperManager.PRESET_ARCTIC
        )

        AlertDialog.Builder(this)
            .setTitle(R.string.wp_theme_title)
            .setItems(labels) { _, which ->
                wallpaperManager.setPreset(presets[which])
                refreshItems()
            }
            .show()
    }

    private fun showUrlInputDialog() {
        val input = EditText(this).apply {
            hint = getString(R.string.wp_url_hint)
            inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_VARIATION_URI
            setSingleLine(true)
        }

        AlertDialog.Builder(this)
            .setTitle(R.string.wp_from_url)
            .setView(input)
            .setPositiveButton(R.string.wp_download_apply) { _, _ ->
                val url = input.text.toString().trim()
                if (url.startsWith("http://") || url.startsWith("https://")) {
                    Toast.makeText(this, R.string.wp_downloading, Toast.LENGTH_SHORT).show()
                    ioExecutor.execute {
                        val ok = wallpaperManager.saveFromUrl(url)
                        runOnUiThread {
                            if (ok) {
                                Toast.makeText(this, R.string.wallpaper_updated, Toast.LENGTH_SHORT).show()
                                refreshItems()
                            } else {
                                Toast.makeText(this, R.string.wallpaper_error, Toast.LENGTH_SHORT).show()
                            }
                        }
                    }
                } else {
                    Toast.makeText(this, R.string.wallpaper_invalid_url, Toast.LENGTH_SHORT).show()
                }
            }
            .setNegativeButton(android.R.string.cancel, null)
            .show()
    }

    private class SettingsAdapter(
        private val items: List<SettingItem>
    ) : RecyclerView.Adapter<SettingsAdapter.ViewHolder>() {

        override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): ViewHolder {
            val view = LayoutInflater.from(parent.context)
                .inflate(R.layout.item_setting_row, parent, false)
            return ViewHolder(view)
        }

        override fun onBindViewHolder(holder: ViewHolder, position: Int) {
            holder.bind(items[position])
        }

        override fun getItemCount(): Int = items.size

        class ViewHolder(itemView: View) : RecyclerView.ViewHolder(itemView) {
            private val title: TextView = itemView.findViewById(R.id.tvTitle)
            private val summary: TextView = itemView.findViewById(R.id.tvSummary)
            private val trailing: TextView = itemView.findViewById(R.id.tvTrailing)

            fun bind(item: SettingItem) {
                title.text = item.title
                summary.text = item.summary
                trailing.text = item.trailing
                itemView.setOnClickListener { item.onClick() }
                itemView.setOnFocusChangeListener { _, hasFocus ->
                    title.setTextColor(if (hasFocus) 0xFF0D1117.toInt() else 0xFFFFFFFF.toInt())
                    summary.setTextColor(if (hasFocus) 0xFF334155.toInt() else 0x99FFFFFF.toInt())
                    trailing.setTextColor(if (hasFocus) 0xFF0D1117.toInt() else 0xAAFFFFFF.toInt())
                }
            }
        }
    }
}
