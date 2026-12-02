package com.adlesstv.launcher

import android.Manifest
import android.accounts.AccountManager
import android.bluetooth.BluetoothAdapter
import android.bluetooth.BluetoothDevice
import android.bluetooth.BluetoothManager
import android.bluetooth.BluetoothProfile
import android.content.BroadcastReceiver
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.PorterDuff
import android.graphics.PorterDuffXfermode
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.media.MediaMetadata
import android.media.session.MediaController
import android.media.session.MediaSessionManager
import android.media.session.PlaybackState
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.os.Environment
import android.os.StatFs
import android.provider.Settings
import android.text.InputType
import android.util.TypedValue
import android.view.KeyEvent
import android.view.View
import android.widget.EditText
import android.widget.FrameLayout
import android.widget.ImageButton
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.TextClock
import android.widget.TextView
import android.widget.Toast
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AlertDialog
import androidx.appcompat.app.AppCompatActivity
import androidx.core.content.ContextCompat
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.RecyclerView
import java.io.File
import java.io.FileOutputStream
import java.net.HttpURLConnection
import java.net.URL
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.concurrent.Executors

/**
 * Ad-free tvOS-inspired Android TV / Google TV home launcher with bottom dock, widgets, and Now Playing bar.
 */
class MainActivity : AppCompatActivity() {

    private lateinit var repository: AppRepository
    private lateinit var wallpaperManager: WallpaperManager
    private lateinit var widgetPrefs: WidgetPreferences
    private lateinit var adapter: AppAdapter
    private lateinit var recyclerView: RecyclerView
    private lateinit var deviceNameText: TextView
    private lateinit var widgetsLineText: TextView
    private lateinit var emptyHintText: TextView
    private lateinit var accountButton: FrameLayout
    private lateinit var accountAvatarImage: ImageView
    private lateinit var accountInitialText: TextView
    private lateinit var clockView: TextClock
    private lateinit var wifiButton: ImageButton
    private lateinit var bluetoothButton: ImageButton
    private lateinit var settingsButton: ImageButton
    private lateinit var wallpaperImage: ImageView
    private lateinit var wallpaperScrim: View

    private lateinit var mediaBar: LinearLayout
    private lateinit var mediaArtImage: ImageView
    private lateinit var mediaInfoArea: View
    private lateinit var mediaTitleText: TextView
    private lateinit var mediaArtistText: TextView
    private lateinit var mediaPrevButton: ImageButton
    private lateinit var mediaPlayPauseButton: ImageButton
    private lateinit var mediaNextButton: ImageButton

    private var mediaSessionManager: MediaSessionManager? = null
    private var activeController: MediaController? = null
    private var lastMediaTrackKey: String? = null
    private var lastMediaHasArt: Boolean = false
    private var lastMediaIsPlaying: Boolean? = null

    private val ioExecutor = Executors.newSingleThreadExecutor()

    private val requestAvatarStoragePermission = registerForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { granted ->
        if (granted) {
            openDeviceAvatarPicker()
        } else {
            Toast.makeText(this, R.string.storage_permission_needed, Toast.LENGTH_LONG).show()
        }
    }

    private fun openDeviceAvatarPicker() {
        if (!DeviceImagePicker.hasPermission(this)) {
            requestAvatarStoragePermission.launch(DeviceImagePicker.requiredPermission())
            return
        }
        DeviceImagePicker.show(this) { uri ->
            ioExecutor.execute {
                val bytes = try {
                    contentResolver.openInputStream(uri)?.use { it.readBytes() }
                } catch (_: Exception) {
                    null
                }
                val ok = if (bytes != null) saveAccountAvatarBytes(bytes) else false
                runOnUiThread {
                    if (ok) {
                        updateAccountButton()
                    } else {
                        Toast.makeText(this, R.string.wallpaper_error, Toast.LENGTH_SHORT).show()
                    }
                }
            }
        }
    }

    private val sessionsListener = MediaSessionManager.OnActiveSessionsChangedListener { controllers ->
        updateActiveMediaController(controllers)
    }

    private val controllerCallback = object : MediaController.Callback() {
        override fun onMetadataChanged(metadata: MediaMetadata?) = renderMediaBar()
        override fun onPlaybackStateChanged(state: PlaybackState?) = renderMediaBar()
        override fun onSessionDestroyed() = refreshMediaSessions()
    }

    private val packageReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context?, intent: Intent?) {
            refreshApps()
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        SettingsBackup.restoreIfNeeded(this)
        setContentView(R.layout.activity_main)

        repository = AppRepository(this)
        wallpaperManager = WallpaperManager(this)
        widgetPrefs = WidgetPreferences(this)

        recyclerView = findViewById(R.id.rvApps)
        deviceNameText = findViewById(R.id.tvDeviceName)
        widgetsLineText = findViewById(R.id.tvWidgetsLine)
        emptyHintText = findViewById(R.id.tvEmptyHint)
        accountButton = findViewById(R.id.btnAccount)
        accountAvatarImage = findViewById(R.id.ivAccountAvatar)
        accountInitialText = findViewById(R.id.tvAccountInitial)
        clockView = findViewById(R.id.tvClock)
        wifiButton = findViewById(R.id.btnWifi)
        bluetoothButton = findViewById(R.id.btnBluetooth)
        settingsButton = findViewById(R.id.btnSettings)
        wallpaperImage = findViewById(R.id.ivWallpaper)
        wallpaperScrim = findViewById(R.id.vWallpaperScrim)

        mediaBar = findViewById(R.id.mediaBar)
        mediaArtImage = findViewById(R.id.ivMediaArt)
        mediaInfoArea = findViewById(R.id.mediaInfoArea)
        mediaTitleText = findViewById(R.id.tvMediaTitle)
        mediaArtistText = findViewById(R.id.tvMediaArtist)
        mediaPrevButton = findViewById(R.id.btnMediaPrev)
        mediaPlayPauseButton = findViewById(R.id.btnMediaPlayPause)
        mediaNextButton = findViewById(R.id.btnMediaNext)

        accountButton.setOnFocusChangeListener { _, hasFocus ->
            accountInitialText.setTextColor(if (hasFocus) 0xFF0D1117.toInt() else Color.WHITE)
        }
        accountButton.setOnClickListener {
            showAccountSwitcherDialog()
        }

        setupIconButton(wifiButton) {
            safeStartActivity(
                Intent(Settings.ACTION_WIFI_SETTINGS),
                Intent(Settings.ACTION_SETTINGS)
            )
        }
        setupIconButton(bluetoothButton) {
            showBluetoothDevicesDialog()
        }
        setupIconButton(settingsButton) {
            safeStartActivity(Intent(Settings.ACTION_SETTINGS))
        }
        settingsButton.setOnLongClickListener {
            startActivity(Intent(this, SettingsActivity::class.java))
            true
        }

        setupMediaControls()

        adapter = AppAdapter(
            onAppClick = { app -> launchApp(app) },
            onAppLongClick = { app -> showAppOptionsDialog(app) }
        )

        recyclerView.layoutManager = LinearLayoutManager(this, RecyclerView.HORIZONTAL, false)
        recyclerView.adapter = adapter
        recyclerView.setHasFixedSize(true)

        updateDeviceName()
        updateAccountButton()
        applyWallpaper()
        applyClockAndWidgets()
        refreshApps()
        registerPackageReceiver()
        initMediaSessionListener()
        showFirstLaunchGuideIfNeeded()
    }

    override fun onResume() {
        super.onResume()
        updateDeviceName()
        updateAccountButton()
        applyWallpaper()
        applyClockAndWidgets()
        refreshApps()
        refreshMediaSessions()
    }

    override fun onDestroy() {
        super.onDestroy()
        unregisterReceiver(packageReceiver)
        activeController?.unregisterCallback(controllerCallback)
        ioExecutor.shutdownNow()
        try {
            mediaSessionManager?.removeOnActiveSessionsChangedListener(sessionsListener)
        } catch (_: Exception) {
        }
    }

    override fun onKeyDown(keyCode: Int, event: KeyEvent?): Boolean {
        if (keyCode == KeyEvent.KEYCODE_BACK) {
            return true
        }
        return super.onKeyDown(keyCode, event)
    }

    private fun showFirstLaunchGuideIfNeeded() {
        val prefs = getSharedPreferences("adless_launcher_prefs", Context.MODE_PRIVATE)
        if (prefs.getBoolean("first_run_guide_shown", false)) return

        val isUpgrade = try {
            val info = packageManager.getPackageInfo(packageName, 0)
            info.lastUpdateTime > info.firstInstallTime
        } catch (_: Exception) {
            false
        }
        if (isUpgrade || prefs.contains("home_initialized")) {
            prefs.edit().putBoolean("first_run_guide_shown", true).apply()
            return
        }

        prefs.edit().putBoolean("first_run_guide_shown", true).apply()
        AlertDialog.Builder(this)
            .setTitle(R.string.guide_title)
            .setMessage(R.string.guide_message)
            .setPositiveButton(R.string.guide_got_it, null)
            .show()
    }

    private val requestBluetoothPermission = registerForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { granted ->
        if (granted) showBluetoothDevicesDialog()
    }

    private fun showBluetoothDevicesDialog() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S &&
            ContextCompat.checkSelfPermission(this, Manifest.permission.BLUETOOTH_CONNECT)
            != PackageManager.PERMISSION_GRANTED
        ) {
            requestBluetoothPermission.launch(Manifest.permission.BLUETOOTH_CONNECT)
            return
        }

        val btManager = getSystemService(Context.BLUETOOTH_SERVICE) as? BluetoothManager
        val adapter = btManager?.adapter
        val bonded: List<BluetoothDevice> = try {
            adapter?.bondedDevices
                ?.filter { device ->
                    val n = device.name?.lowercase() ?: ""
                    !n.contains("remote") && !n.contains("chromecast")
                }
                ?.sortedBy { it.name ?: it.address }
                ?: emptyList()
        } catch (_: SecurityException) {
            emptyList()
        }

        val items = ArrayList<String>()
        if (bonded.isEmpty()) {
            items.add(getString(R.string.bt_none))
        } else {
            for (device in bonded) {
                val isConnected = try {
                    device.javaClass.getMethod("isConnected").invoke(device) as? Boolean ?: false
                } catch (_: Exception) {
                    false
                }
                val status = getString(if (isConnected) R.string.bt_connected else R.string.bt_paired)
                val name = device.name ?: device.address
                items.add("$name  ($status)")
            }
        }
        val pairIdx = items.size
        items.add(getString(R.string.bt_pair_new))
        val settingsIdx = items.size
        items.add(getString(R.string.bt_open_settings))

        AlertDialog.Builder(this)
            .setTitle(R.string.bt_dialog_title)
            .setItems(items.toTypedArray()) { _, which ->
                when (which) {
                    pairIdx -> safeStartActivity(
                        Intent().setComponent(
                            ComponentName(
                                "com.android.tv.settings",
                                "com.android.tv.settings.accessories.AddAccessoryActivity"
                            )
                        ),
                        Intent(Settings.ACTION_SETTINGS)
                    )
                    settingsIdx -> safeStartActivity(Intent(Settings.ACTION_SETTINGS))
                    else -> if (bonded.isNotEmpty() && which < bonded.size) {
                        toggleBluetoothConnection(adapter, bonded[which])
                    }
                }
            }
            .show()
    }

    private fun toggleBluetoothConnection(adapter: BluetoothAdapter?, device: BluetoothDevice) {
        if (adapter == null) return
        val name = try {
            device.name ?: device.address
        } catch (_: SecurityException) {
            device.address
        }
        val isConnected = try {
            device.javaClass.getMethod("isConnected").invoke(device) as? Boolean ?: false
        } catch (_: Exception) {
            false
        }

        val actionMsg = getString(
            if (isConnected) R.string.bt_disconnecting else R.string.bt_connecting,
            name
        )
        Toast.makeText(this, actionMsg, Toast.LENGTH_SHORT).show()

        adapter.getProfileProxy(this, object : BluetoothProfile.ServiceListener {
            override fun onServiceConnected(profile: Int, proxy: BluetoothProfile) {
                try {
                    val methodName = if (isConnected) "disconnect" else "connect"
                    proxy.javaClass.getMethod(methodName, BluetoothDevice::class.java)
                        .invoke(proxy, device)
                } catch (_: Exception) {
                    runOnUiThread {
                        Toast.makeText(
                            this@MainActivity,
                            R.string.bt_connect_failed,
                            Toast.LENGTH_SHORT
                        ).show()
                    }
                } finally {
                    adapter.closeProfileProxy(profile, proxy)
                }
            }

            override fun onServiceDisconnected(profile: Int) {}
        }, BluetoothProfile.A2DP)
    }

    private fun safeStartActivity(vararg intents: Intent) {
        for (intent in intents) {
            try {
                startActivity(intent)
                return
            } catch (_: Exception) {
            }
        }
        Toast.makeText(this, R.string.error_open_settings, Toast.LENGTH_SHORT).show()
    }

    private fun setupIconButton(button: ImageButton, onClick: () -> Unit) {
        button.setOnFocusChangeListener { _, hasFocus ->
            button.setColorFilter(if (hasFocus) 0xFF0D1117.toInt() else Color.WHITE)
        }
        button.setOnClickListener { onClick() }
    }

    private fun setupMediaControls() {
        setupIconButton(mediaPrevButton) {
            activeController?.transportControls?.skipToPrevious()
        }
        setupIconButton(mediaPlayPauseButton) {
            val state = activeController?.playbackState?.state
            if (state == PlaybackState.STATE_PLAYING) {
                activeController?.transportControls?.pause()
            } else {
                activeController?.transportControls?.play()
            }
        }
        setupIconButton(mediaNextButton) {
            activeController?.transportControls?.skipToNext()
        }
        mediaInfoArea.setOnClickListener {
            val pkg = activeController?.packageName ?: return@setOnClickListener
            val launch = packageManager.getLeanbackLaunchIntentForPackage(pkg)
                ?: packageManager.getLaunchIntentForPackage(pkg)
            if (launch != null) {
                launch.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                startActivity(launch)
            }
        }
    }

    private fun initMediaSessionListener() {
        if (!hasNotificationAccess()) return
        try {
            mediaSessionManager = getSystemService(Context.MEDIA_SESSION_SERVICE) as MediaSessionManager
            val listenerComponent = ComponentName(this, MediaNotificationListener::class.java)
            mediaSessionManager?.addOnActiveSessionsChangedListener(sessionsListener, listenerComponent)
            refreshMediaSessions()
        } catch (_: SecurityException) {
        }
    }

    private fun hasNotificationAccess(): Boolean {
        val enabled = Settings.Secure.getString(contentResolver, "enabled_notification_listeners") ?: return false
        return enabled.contains(packageName)
    }

    private fun refreshMediaSessions() {
        if (!widgetPrefs.isShowMedia() || !hasNotificationAccess()) {
            mediaBar.visibility = View.GONE
            return
        }
        if (mediaSessionManager == null) {
            initMediaSessionListener()
            return
        }
        try {
            val listenerComponent = ComponentName(this, MediaNotificationListener::class.java)
            val controllers = mediaSessionManager?.getActiveSessions(listenerComponent)
            updateActiveMediaController(controllers)
        } catch (_: SecurityException) {
            mediaBar.visibility = View.GONE
        }
    }

    private fun updateActiveMediaController(controllers: List<MediaController>?) {
        activeController?.unregisterCallback(controllerCallback)
        activeController = controllers?.firstOrNull { controller ->
            val state = controller.playbackState?.state
            state == PlaybackState.STATE_PLAYING || state == PlaybackState.STATE_PAUSED
        } ?: controllers?.firstOrNull()
        activeController?.registerCallback(controllerCallback)
        renderMediaBar()
    }

    private fun renderMediaBar() {
        if (!widgetPrefs.isShowMedia()) {
            mediaBar.visibility = View.GONE
            return
        }
        val controller = activeController
        val meta = controller?.metadata
        val title = meta?.getString(MediaMetadata.METADATA_KEY_TITLE)
        if (controller == null || title.isNullOrBlank()) {
            mediaBar.visibility = View.GONE
            return
        }

        val artist = meta.getString(MediaMetadata.METADATA_KEY_ARTIST)
            ?: meta.getString(MediaMetadata.METADATA_KEY_ALBUM_ARTIST)
            ?: ""
        mediaArtImage.clipToOutline = true

        val trackKey = "${controller.packageName}|$title|$artist"
        val art = meta.getBitmap(MediaMetadata.METADATA_KEY_ALBUM_ART)
            ?: meta.getBitmap(MediaMetadata.METADATA_KEY_ART)
        val trackChanged = trackKey != lastMediaTrackKey

        if (trackChanged) {
            lastMediaTrackKey = trackKey
            lastMediaHasArt = false
            mediaTitleText.text = title
            mediaArtistText.text = artist
            mediaArtistText.visibility = if (artist.isBlank()) View.GONE else View.VISIBLE
        }

        if (art != null && (!lastMediaHasArt || trackChanged)) {
            mediaArtImage.setImageBitmap(art)
            lastMediaHasArt = true
        } else if (art == null && trackChanged && !lastMediaHasArt) {
            try {
                mediaArtImage.setImageDrawable(packageManager.getApplicationIcon(controller.packageName))
            } catch (_: Exception) {
                mediaArtImage.setImageResource(R.drawable.ic_media_play)
            }
        }

        val isPlaying = controller.playbackState?.state == PlaybackState.STATE_PLAYING
        if (lastMediaIsPlaying != isPlaying) {
            lastMediaIsPlaying = isPlaying
            mediaPlayPauseButton.setImageResource(
                if (isPlaying) R.drawable.ic_media_pause else R.drawable.ic_media_play
            )
        }
        mediaBar.visibility = View.VISIBLE
    }

    private fun applyClockAndWidgets() {
        when (widgetPrefs.getClockStyle()) {
            WidgetPreferences.CLOCK_HIDDEN -> clockView.visibility = View.GONE
            WidgetPreferences.CLOCK_BOLD_LARGE -> {
                clockView.visibility = View.VISIBLE
                clockView.setTextSize(TypedValue.COMPLEX_UNIT_SP, 38f)
                clockView.typeface = Typeface.create("sans-serif-medium", Typeface.BOLD)
                clockView.format12Hour = "h:mm"
                clockView.format24Hour = "HH:mm"
            }
            WidgetPreferences.CLOCK_CLASSIC_DATE -> {
                clockView.visibility = View.VISIBLE
                clockView.setTextSize(TypedValue.COMPLEX_UNIT_SP, 20f)
                clockView.typeface = Typeface.create("sans-serif", Typeface.NORMAL)
                clockView.format12Hour = "h:mm a · MMM d"
                clockView.format24Hour = "HH:mm · MMM d"
            }
            else -> {
                clockView.visibility = View.VISIBLE
                clockView.setTextSize(TypedValue.COMPLEX_UNIT_SP, 24f)
                clockView.typeface = Typeface.create("sans-serif-light", Typeface.NORMAL)
                clockView.format12Hour = "h:mm a"
                clockView.format24Hour = "HH:mm"
            }
        }

        val parts = ArrayList<String>()
        if (widgetPrefs.isShowDate()) {
            parts.add(SimpleDateFormat("EEEE, MMM d", Locale.getDefault()).format(Date()))
        }
        if (widgetPrefs.isShowStorage()) {
            val stat = StatFs(Environment.getDataDirectory().path)
            val freeGb = stat.availableBytes / (1024.0 * 1024.0 * 1024.0)
            parts.add(String.format(Locale.getDefault(), "%.1f GB free", freeGb))
        }
        val note = widgetPrefs.getCustomNote()
        if (note.isNotBlank()) {
            parts.add(note)
        }

        if (parts.isEmpty()) {
            widgetsLineText.visibility = View.GONE
        } else {
            widgetsLineText.text = parts.joinToString("  •  ")
            widgetsLineText.visibility = View.VISIBLE
        }
    }

    private fun getGoogleAccounts(): List<String> {
        return try {
            AccountManager.get(this)
                .getAccountsByType("com.google")
                .map { it.name }
        } catch (_: SecurityException) {
            emptyList()
        }
    }

    private fun getActiveAccountEmail(): String? {
        val prefs = getSharedPreferences("adless_launcher_prefs", Context.MODE_PRIVATE)
        val accounts = getGoogleAccounts()
        val saved = prefs.getString("active_google_account", null)
        return if (saved != null && saved in accounts) saved else accounts.firstOrNull()
    }

    private fun getAvatarFile(email: String?): File {
        val key = (email ?: "default").replace(Regex("[^a-zA-Z0-9._-]"), "_")
        return File(filesDir, "avatar_$key.png")
    }

    private fun saveAccountAvatarBytes(bytes: ByteArray): Boolean {
        val raw = BitmapFactory.decodeByteArray(bytes, 0, bytes.size) ?: return false
        val size = minOf(raw.width, raw.height, 256)
        val scaled = Bitmap.createScaledBitmap(raw, size, size, true)
        val circle = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(circle)
        val paint = Paint(Paint.ANTI_ALIAS_FLAG)
        canvas.drawCircle(size / 2f, size / 2f, size / 2f, paint)
        paint.xfermode = PorterDuffXfermode(PorterDuff.Mode.SRC_IN)
        canvas.drawBitmap(scaled, 0f, 0f, paint)
        val file = getAvatarFile(getActiveAccountEmail())
        FileOutputStream(file).use { out ->
            circle.compress(Bitmap.CompressFormat.PNG, 95, out)
        }
        raw.recycle()
        scaled.recycle()
        circle.recycle()
        return true
    }

    private fun updateAccountButton() {
        val active = getActiveAccountEmail()
        val avatarFile = getAvatarFile(active)
        if (avatarFile.exists()) {
            val bmp = BitmapFactory.decodeFile(avatarFile.absolutePath)
            if (bmp != null) {
                accountAvatarImage.setImageBitmap(bmp)
                accountAvatarImage.visibility = View.VISIBLE
                accountInitialText.visibility = View.GONE
                return
            }
        }
        accountAvatarImage.visibility = View.GONE
        accountInitialText.visibility = View.VISIBLE
        accountInitialText.text = active?.firstOrNull()?.uppercaseChar()?.toString() ?: "G"
    }

    private fun showAccountSwitcherDialog() {
        val prefs = getSharedPreferences("adless_launcher_prefs", Context.MODE_PRIVATE)
        val accounts = getGoogleAccounts()
        val items = ArrayList<String>()
        if (accounts.isEmpty()) {
            items.add(getString(R.string.account_none))
        } else {
            items.addAll(accounts)
        }
        val setFileIdx = items.size
        items.add(getString(R.string.account_set_photo_file))
        val setUrlIdx = items.size
        items.add(getString(R.string.account_set_photo_url))
        val manageIdx = items.size
        items.add(getString(R.string.account_manage))

        AlertDialog.Builder(this)
            .setTitle(R.string.account_dialog_title)
            .setItems(items.toTypedArray()) { _, which ->
                when (which) {
                    setFileIdx -> openDeviceAvatarPicker()
                    setUrlIdx -> showAvatarUrlDialog()
                    manageIdx -> safeStartActivity(
                        Intent(Settings.ACTION_SYNC_SETTINGS),
                        Intent(Settings.ACTION_SETTINGS)
                    )
                    else -> if (accounts.isNotEmpty()) {
                        prefs.edit().putString("active_google_account", accounts[which]).apply()
                        updateAccountButton()
                    }
                }
            }
            .show()
    }

    private fun showAvatarUrlDialog() {
        val input = EditText(this).apply {
            hint = getString(R.string.wp_url_hint)
            inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_VARIATION_URI
            setSingleLine(true)
        }
        AlertDialog.Builder(this)
            .setTitle(R.string.account_set_photo_url)
            .setView(input)
            .setPositiveButton(R.string.wp_download_apply) { _, _ ->
                val urlStr = input.text.toString().trim()
                if (urlStr.startsWith("http://") || urlStr.startsWith("https://")) {
                    ioExecutor.execute {
                        val bytes = try {
                            val conn = (URL(urlStr).openConnection() as HttpURLConnection).apply {
                                connectTimeout = 10_000
                                readTimeout = 15_000
                                instanceFollowRedirects = true
                            }
                            conn.inputStream.use { it.readBytes() }
                        } catch (_: Exception) {
                            null
                        }
                        val ok = if (bytes != null) saveAccountAvatarBytes(bytes) else false
                        runOnUiThread {
                            if (ok) {
                                updateAccountButton()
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
            WallpaperManager.PRESET_SUNSET -> intArrayOf(0xFF2B0B1E.toInt(), 0xFF6B1D2F.toInt(), 0xFF9A3412.toInt())
            WallpaperManager.PRESET_VIOLET -> intArrayOf(0xFF13092B.toInt(), 0xFF2E1065.toInt(), 0xFF4C1D95.toInt())
            WallpaperManager.PRESET_FOREST -> intArrayOf(0xFF071A12.toInt(), 0xFF0F3524.toInt(), 0xFF14532D.toInt())
            WallpaperManager.PRESET_CYBER -> intArrayOf(0xFF090D16.toInt(), 0xFF1E1B4B.toInt(), 0xFF0F766E.toInt())
            WallpaperManager.PRESET_MOCHA -> intArrayOf(0xFF1A120B.toInt(), 0xFF3C2A21.toInt(), 0xFF5C4033.toInt())
            WallpaperManager.PRESET_ARCTIC -> intArrayOf(0xFF0F172A.toInt(), 0xFF1E293B.toInt(), 0xFF334155.toInt())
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
            val intent = Intent(app.launchIntent).apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_RESET_TASK_IF_NEEDED)
            }
            startActivity(intent)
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
                        safeStartActivity(infoIntent, Intent(Settings.ACTION_SETTINGS))
                    }
                }
            }
            .show()
    }
}
