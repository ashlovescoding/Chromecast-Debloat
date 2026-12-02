package com.chromecastdebloat.launcher

import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.content.pm.ResolveInfo
import android.os.Build

/**
 * Loads installed TV/sideloaded apps and persists which apps appear on the home row.
 */
class AppRepository(private val context: Context) {

    private val prefs = context.getSharedPreferences("adless_launcher_prefs", Context.MODE_PRIVATE)

    companion object {
        private const val KEY_PINNED = "pinned_packages"
        private const val KEY_PINNED_CSV = "pinned_packages_csv"
        private const val KEY_HOME_APPS = "home_packages"
        private const val KEY_HOME_APPS_CSV = "home_packages_csv"
        private const val KEY_HOME_INIT = "home_initialized"
    }

    fun getPinnedPackages(): Set<String> {
        val csv = prefs.getString(KEY_PINNED_CSV, null)
        if (csv != null) {
            return csv.split(",").filter { it.isNotBlank() }.toSet()
        }
        return prefs.getStringSet(KEY_PINNED, emptySet())?.toSet() ?: emptySet()
    }

    fun getHomePackages(): Set<String> {
        val csv = prefs.getString(KEY_HOME_APPS_CSV, null)
        if (csv != null) {
            return csv.split(",").filter { it.isNotBlank() }.toSet()
        }
        return prefs.getStringSet(KEY_HOME_APPS, emptySet())?.toSet() ?: emptySet()
    }

    fun togglePinned(packageName: String) {
        val current = getPinnedPackages().toMutableSet()
        if (!current.add(packageName)) {
            current.remove(packageName)
        }
        prefs.edit()
            .putString(KEY_PINNED_CSV, current.joinToString(","))
            .putStringSet(KEY_PINNED, current)
            .commit()
        SettingsBackup.save(context)
    }

    fun toggleOnHome(packageName: String): Boolean {
        val current = getHomePackages().toMutableSet()
        val added = current.add(packageName)
        if (!added) {
            current.remove(packageName)
        }
        prefs.edit()
            .putString(KEY_HOME_APPS_CSV, current.joinToString(","))
            .putStringSet(KEY_HOME_APPS, current)
            .putBoolean(KEY_HOME_INIT, true)
            .commit()
        SettingsBackup.save(context)
        return added
    }

    fun setOnHome(packageName: String, onHome: Boolean) {
        val current = getHomePackages().toMutableSet()
        if (onHome) current.add(packageName) else current.remove(packageName)
        prefs.edit()
            .putString(KEY_HOME_APPS_CSV, current.joinToString(","))
            .putStringSet(KEY_HOME_APPS, current)
            .putBoolean(KEY_HOME_INIT, true)
            .commit()
        SettingsBackup.save(context)
    }

    /**
     * Loads only the apps selected for the home screen bottom row.
     */
    fun loadHomeApps(): List<AppInfo> {
        ensureDefaultsInitialized()
        return loadAllApps().filter { it.isOnHome }
    }

    /**
     * Loads all TV and sideloaded apps, sorted with home-screen apps and pinned apps first.
     */
    fun loadAllApps(): List<AppInfo> {
        ensureDefaultsInitialized()
        val pm = context.packageManager
        val selfPackage = context.packageName
        val pinned = getPinnedPackages()
        val home = getHomePackages()

        val seenPackages = HashSet<String>()
        val result = ArrayList<AppInfo>()

        val categories = listOf(
            Intent.CATEGORY_LEANBACK_LAUNCHER,
            Intent.CATEGORY_LAUNCHER
        )

        for (category in categories) {
            val intent = Intent(Intent.ACTION_MAIN).addCategory(category)
            val resolved = queryActivities(pm, intent)
            for (info in resolved) {
                val pkg = info.activityInfo.packageName
                if (pkg == selfPackage || !seenPackages.add(pkg)) continue

                val launchIntent = pm.getLeanbackLaunchIntentForPackage(pkg)
                    ?: pm.getLaunchIntentForPackage(pkg)
                    ?: continue

                val label = info.loadLabel(pm).toString()
                val banner = info.activityInfo.loadBanner(pm)
                    ?: info.activityInfo.applicationInfo.loadBanner(pm)
                val icon = info.loadIcon(pm)

                result.add(
                    AppInfo(
                        packageName = pkg,
                        label = label,
                        banner = banner,
                        icon = icon,
                        launchIntent = launchIntent,
                        isPinned = pkg in pinned,
                        isOnHome = pkg in home
                    )
                )
            }
        }

        return result.sortedWith(
            compareByDescending<AppInfo> { it.isPinned }
                .thenBy { it.label.lowercase() }
        )
    }

    private fun ensureDefaultsInitialized() {
        if (prefs.getBoolean(KEY_HOME_INIT, false)) return

        prefs.edit()
            .putString(KEY_HOME_APPS_CSV, "")
            .putStringSet(KEY_HOME_APPS, emptySet())
            .putBoolean(KEY_HOME_INIT, true)
            .commit()
    }

    private fun queryActivities(pm: PackageManager, intent: Intent): List<ResolveInfo> {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            pm.queryIntentActivities(intent, PackageManager.ResolveInfoFlags.of(0))
        } else {
            @Suppress("DEPRECATION")
            pm.queryIntentActivities(intent, 0)
        }
    }
}
