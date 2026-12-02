package com.adlesstv.launcher

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.graphics.Color
import android.graphics.drawable.GradientDrawable
import android.net.Uri
import android.os.Bundle
import android.provider.Settings
import android.text.InputType
import android.view.KeyEvent
import android.view.View
import android.widget.Button
import android.widget.EditText
import android.widget.ImageView
import android.widget.TextView
import android.widget.Toast
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AlertDialog
import androidx.appcompat.app.AppCompatActivity
import androidx.recyclerview.widget.GridLayoutManager
import androidx.recyclerview.widget.RecyclerView
import java.util.concurrent.Executors

/**
 * Ad-free tvOS-inspired Android TV / Google TV home launcher with custom wallpaper support.
 */
class MainActivity : AppCompatActivity() {

    private lateinit var repository: AppRepository
    private lateinit var wallpaperManager: WallpaperManager
    private lateinit var adapter: AppAdapter
    private lateinit var recyclerView: RecyclerView
    private lateinit var manageButton: Button
    private lateinit var subtitleText: TextView
    private lateinit var wallpaperImage: ImageView
    private lateinit var wallpaperScrim: View

    private val ioExecutor = Executors.newSingleThreadExecutor()
    private var showHiddenApps = false

    private val pickWallpaperLauncher = registerForActivityResult(
        ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) {
            ioExecutor.execute {
                val ok = wallpaperManager.saveFromUri(uri)
                runOnUiThread {
                    if (ok) {
                        applyWallpaper()
                        Toast.makeText(this, R.string.wallpaper_updated, Toast.LENGTH_SHORT).show()
                    } else {
                        Toast.makeText(this, R.string.wallpaper_error, Toast.LENGTH_SHORT).show()
                    }
                }
            }
        }
    }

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
        manageButton = findViewById(R.id.btnManage)
        subtitleText = findViewById(R.id.tvSubtitle)
        wallpaperImage = findViewById(R.id.ivWallpaper)
        wallpaperScrim = findViewById(R.id.vWallpaperScrim)

        findViewById<Button>(R.id.btnWallpaper).setOnClickListener {
            showWallpaperDialog()
        }

        findViewById<Button>(R.id.btnSettings).setOnClickListener {
            startActivity(Intent(Settings.ACTION_SETTINGS))
        }

        manageButton.setOnClickListener {
            showHiddenApps = !showHiddenApps
            updateManageUi()
            refreshApps()
        }

        adapter = AppAdapter(
            onAppClick = { app -> launchApp(app) },
            onAppLongClick = { app -> showAppOptionsDialog(app) }
        )

        recyclerView.layoutManager = GridLayoutManager(this, 5)
        recyclerView.adapter = adapter
        recyclerView.setHasFixedSize(true)

        applyWallpaper()
        updateManageUi()
        refreshApps()
        registerPackageReceiver()
    }

    override fun onResume() {
        super.onResume()
        refreshApps()
    }

    override fun onDestroy() {
        super.onDestroy()
        unregisterReceiver(packageReceiver)
        ioExecutor.shutdownNow()
    }

    override fun onKeyDown(keyCode: Int, event: KeyEvent?): Boolean {
        if (keyCode == KeyEvent.KEYCODE_BACK) {
            return true
        }
        return super.onKeyDown(keyCode, event)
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

    private fun showWallpaperDialog() {
        val options = arrayOf(
            getString(R.string.wp_pick_file),
            getString(R.string.wp_from_url),
            getString(R.string.wp_cycle_dim),
            getString(R.string.wp_preset_midnight),
            getString(R.string.wp_preset_ocean),
            getString(R.string.wp_preset_aurora),
            getString(R.string.wp_preset_oled)
        )

        AlertDialog.Builder(this)
            .setTitle(R.string.wp_dialog_title)
            .setItems(options) { _, which ->
                when (which) {
                    0 -> pickWallpaperLauncher.launch(arrayOf("image/*"))
                    1 -> showUrlInputDialog()
                    2 -> {
                        val nextAlpha = when {
                            wallpaperManager.getDimAlpha() < 0.25f -> 0.40f
                            wallpaperManager.getDimAlpha() < 0.55f -> 0.65f
                            else -> 0.15f
                        }
                        wallpaperManager.setDimAlpha(nextAlpha)
                        applyWallpaper()
                    }
                    3 -> selectPreset(WallpaperManager.PRESET_MIDNIGHT)
                    4 -> selectPreset(WallpaperManager.PRESET_OCEAN)
                    5 -> selectPreset(WallpaperManager.PRESET_AURORA)
                    6 -> selectPreset(WallpaperManager.PRESET_OLED)
                }
            }
            .show()
    }

    private fun selectPreset(preset: String) {
        wallpaperManager.setPreset(preset)
        applyWallpaper()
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
                                applyWallpaper()
                                Toast.makeText(this, R.string.wallpaper_updated, Toast.LENGTH_SHORT).show()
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

    private fun updateManageUi() {
        manageButton.text = getString(
            if (showHiddenApps) R.string.btn_done_managing else R.string.btn_show_hidden
        )
        subtitleText.text = getString(
            if (showHiddenApps) R.string.subtitle_managing else R.string.subtitle_default
        )
    }

    private fun refreshApps() {
        val apps = repository.loadApps(includeHidden = showHiddenApps)
        adapter.submitList(apps)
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
        val hideLabel = if (app.isHidden) getString(R.string.action_unhide) else getString(R.string.action_hide)
        val options = arrayOf(
            getString(R.string.action_open),
            pinLabel,
            hideLabel,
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
                        repository.toggleHidden(app.packageName)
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
