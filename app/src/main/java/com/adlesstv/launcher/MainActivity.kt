package com.adlesstv.launcher

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.graphics.Color
import android.graphics.drawable.GradientDrawable
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import android.view.KeyEvent
import android.view.View
import android.widget.ImageButton
import android.widget.ImageView
import android.widget.TextView
import android.widget.Toast
import androidx.appcompat.app.AlertDialog
import androidx.appcompat.app.AppCompatActivity
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.RecyclerView

/**
 * Ad-free tvOS-inspired Android TV / Google TV home launcher with a bottom app dock.
 */
class MainActivity : AppCompatActivity() {

    private lateinit var repository: AppRepository
    private lateinit var wallpaperManager: WallpaperManager
    private lateinit var adapter: AppAdapter
    private lateinit var recyclerView: RecyclerView
    private lateinit var deviceNameText: TextView
    private lateinit var emptyHintText: TextView
    private lateinit var settingsButton: ImageButton
    private lateinit var wallpaperImage: ImageView
    private lateinit var wallpaperScrim: View

    private val packageReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context?, intent: Intent?) {
            refreshApps()
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_main)

        repository = AppRepository(this)
        wallpaperManager = WallpaperManager(this)

        recyclerView = findViewById(R.id.rvApps)
        deviceNameText = findViewById(R.id.tvDeviceName)
        emptyHintText = findViewById(R.id.tvEmptyHint)
        settingsButton = findViewById(R.id.btnSettings)
        wallpaperImage = findViewById(R.id.ivWallpaper)
        wallpaperScrim = findViewById(R.id.vWallpaperScrim)

        settingsButton.setOnFocusChangeListener { _, hasFocus ->
            settingsButton.setColorFilter(if (hasFocus) 0xFF0D1117.toInt() else Color.WHITE)
        }
        settingsButton.setOnClickListener {
            startActivity(Intent(this, SettingsActivity::class.java))
        }

        adapter = AppAdapter(
            onAppClick = { app -> launchApp(app) },
            onAppLongClick = { app -> showAppOptionsDialog(app) }
        )

        recyclerView.layoutManager = LinearLayoutManager(this, RecyclerView.HORIZONTAL, false)
        recyclerView.adapter = adapter
        recyclerView.setHasFixedSize(true)

        updateDeviceName()
        applyWallpaper()
        refreshApps()
        registerPackageReceiver()
    }

    override fun onResume() {
        super.onResume()
        updateDeviceName()
        applyWallpaper()
        refreshApps()
    }

    override fun onDestroy() {
        super.onDestroy()
        unregisterReceiver(packageReceiver)
    }

    override fun onKeyDown(keyCode: Int, event: KeyEvent?): Boolean {
        if (keyCode == KeyEvent.KEYCODE_BACK) {
            return true
        }
        return super.onKeyDown(keyCode, event)
    }

    private fun updateDeviceName() {
        val name = Settings.Global.getString(contentResolver, Settings.Global.DEVICE_NAME)
            ?.takeIf { it.isNotBlank() }
            ?: Settings.Secure.getString(contentResolver, "bluetooth_name")
                ?.takeIf { it.isNotBlank() }
            ?: Build.MODEL
        deviceNameText.text = name
    }

    private fun registerPackageReceiver() {
        val filter = IntentFilter().apply {
            addAction(Intent.ACTION_PACKAGE_ADDED)
            addAction(Intent.ACTION_PACKAGE_REMOVED)
            addAction(Intent.ACTION_PACKAGE_CHANGED)
            addDataScheme("package")
        }
        registerReceiver(packageReceiver, filter)
    }

    private fun applyWallpaper() {
        val customBitmap = wallpaperManager.loadCustomBitmap()
        if (customBitmap != null) {
            wallpaperImage.setImageBitmap(customBitmap)
            wallpaperScrim.alpha = wallpaperManager.getDimAlpha()
            return
        }

        val colors = when (wallpaperManager.getActivePreset()) {
            WallpaperManager.PRESET_OCEAN -> intArrayOf(0xFF0A192F.toInt(), 0xFF112240.toInt(), 0xFF1D3557.toInt())
            WallpaperManager.PRESET_AURORA -> intArrayOf(0xFF0F172A.toInt(), 0xFF1E1B4B.toInt(), 0xFF064E3B.toInt())
            WallpaperManager.PRESET_OLED -> intArrayOf(Color.BLACK, Color.BLACK)
            else -> intArrayOf(0xFF0B0F17.toInt(), 0xFF151C28.toInt(), 0xFF1F2937.toInt())
        }

        val gradient = GradientDrawable(GradientDrawable.Orientation.TL_BR, colors)
        wallpaperImage.setImageDrawable(gradient)
        wallpaperScrim.alpha = 0.15f
    }

    private fun refreshApps() {
        val apps = repository.loadHomeApps()
        adapter.submitList(apps)
        emptyHintText.visibility = if (apps.isEmpty()) View.VISIBLE else View.GONE
    }

    private fun launchApp(app: AppInfo) {
        try {
            app.launchIntent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            startActivity(app.launchIntent)
        } catch (e: Exception) {
            Toast.makeText(this, getString(R.string.error_launch, app.label), Toast.LENGTH_SHORT).show()
        }
    }

    private fun showAppOptionsDialog(app: AppInfo) {
        val pinLabel = if (app.isPinned) getString(R.string.action_unpin) else getString(R.string.action_pin)
        val options = arrayOf(
            getString(R.string.action_open),
            pinLabel,
            getString(R.string.action_remove_from_home),
            getString(R.string.action_app_info)
        )

        AlertDialog.Builder(this)
            .setTitle(app.label)
            .setItems(options) { _, which ->
                when (which) {
                    0 -> launchApp(app)
                    1 -> {
                        repository.togglePinned(app.packageName)
                        refreshApps()
                    }
                    2 -> {
                        repository.setOnHome(app.packageName, false)
                        refreshApps()
                    }
                    3 -> {
                        val infoIntent = Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS).apply {
                            data = Uri.parse("package:${app.packageName}")
                        }
                        startActivity(infoIntent)
                    }
                }
            }
            .show()
    }
}
