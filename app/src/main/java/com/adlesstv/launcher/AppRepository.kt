package com.adlesstv.launcher

import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.content.pm.ResolveInfo
import android.os.Build

/**
 * Loads installed TV and sideloaded apps and persists pinned/hidden preferences.
 */
class AppRepository(private val context: Context) {

    private val prefs = context.getSharedPreferences("adless_launcher_prefs", Context.MODE_PRIVATE)

    companion object {
        private const val KEY_PINNED = "pinned_packages"
        private const val KEY_HIDDEN = "hidden_packages"
    }

    fun getPinnedPackages(): Set<String> =
        prefs.getStringSet(KEY_PINNED, emptySet())?.toSet() ?: emptySet()

    fun getHiddenPackages(): Set<String> =
        prefs.getStringSet(KEY_HIDDEN, emptySet())?.toSet() ?: emptySet()

    fun togglePinned(packageName: String) {
        val current = getPinnedPackages().toMutableSet()
        if (!current.add(packageName)) {
            current.remove(packageName)
        }
        prefs.edit().putStringSet(KEY_PINNED, current).apply()
    }

    fun toggleHidden(packageName: String) {
        val current = getHiddenPackages().toMutableSet()
        if (!current.add(packageName)) {
            current.remove(packageName)
        }
        prefs.edit().putStringSet(KEY_HIDDEN, current).apply()
    }

    /**
     * Queries both Leanback (TV) and standard launcher activities, deduplicated by package name.
     */
    fun loadApps(includeHidden: Boolean = false): List<AppInfo> {
        val pm = context.packageManager
        val selfPackage = context.packageName
        val pinned = getPinnedPackages()
        val hidden = getHiddenPackages()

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

                val isHidden = pkg in hidden
                if (isHidden && !includeHidden) continue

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
                        isHidden = isHidden
                    )
                )
            }
        }

        return result.sortedWith(
            compareByDescending<AppInfo> { it.isPinned }
                .thenBy { it.isHidden }
                .thenBy { it.label.lowercase() }
        )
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
