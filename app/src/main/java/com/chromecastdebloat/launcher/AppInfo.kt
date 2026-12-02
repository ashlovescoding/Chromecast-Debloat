package com.chromecastdebloat.launcher

import android.content.Intent
import android.graphics.drawable.Drawable

/**
 * Represents a launchable TV or sideloaded application on the device.
 */
data class AppInfo(
    val packageName: String,
    val label: String,
    val banner: Drawable?,
    val icon: Drawable,
    val launchIntent: Intent,
    val isPinned: Boolean = false,
    val isOnHome: Boolean = false
)
