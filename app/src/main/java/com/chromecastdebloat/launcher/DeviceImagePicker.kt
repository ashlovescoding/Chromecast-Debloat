package com.chromecastdebloat.launcher

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import androidx.appcompat.app.AlertDialog
import androidx.core.content.ContextCompat
import java.io.File

/**
 * In-app image picker for Android TV devices where Google's DocumentsUI file picker is stubbed out.
 */
object DeviceImagePicker {

    data class ImageEntry(val label: String, val uri: Uri)

    fun requiredPermission(): String {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            Manifest.permission.READ_MEDIA_IMAGES
        } else {
            Manifest.permission.READ_EXTERNAL_STORAGE
        }
    }

    fun hasPermission(context: Context): Boolean {
        return ContextCompat.checkSelfPermission(
            context,
            requiredPermission()
        ) == PackageManager.PERMISSION_GRANTED
    }

    fun show(context: Context, onPicked: (Uri) -> Unit) {
        val images = findDeviceImages(context)
        if (images.isEmpty()) {
            AlertDialog.Builder(context)
                .setTitle(R.string.wp_pick_file)
                .setMessage(R.string.no_images_found)
                .setPositiveButton(android.R.string.ok, null)
                .show()
            return
        }

        val labels = images.map { it.label }.toTypedArray()
        AlertDialog.Builder(context)
            .setTitle(R.string.pick_image_title)
            .setItems(labels) { _, which ->
                onPicked(images[which].uri)
            }
            .setNegativeButton(android.R.string.cancel, null)
            .show()
    }

    private fun findDeviceImages(context: Context): List<ImageEntry> {
        val seenPaths = HashSet<String>()
        val results = ArrayList<ImageEntry>()

        // 1. Scan common public folders (works for Send files to TV & Downloader)
        val roots = listOf(
            Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOWNLOADS),
            Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_PICTURES),
            Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DCIM)
        )
        for (dir in roots) {
            if (dir != null && dir.exists() && dir.isDirectory) {
                scanDir(dir, 0, seenPaths, results)
            }
        }

        // 2. Also query MediaStore Images
        val projection = arrayOf(
            MediaStore.Images.Media._ID,
            MediaStore.Images.Media.DISPLAY_NAME,
            MediaStore.Images.Media.DATA
        )
        try {
            context.contentResolver.query(
                MediaStore.Images.Media.EXTERNAL_CONTENT_URI,
                projection,
                null,
                null,
                "${MediaStore.Images.Media.DATE_MODIFIED} DESC"
            )?.use { cursor ->
                val idCol = cursor.getColumnIndexOrThrow(MediaStore.Images.Media._ID)
                val nameCol = cursor.getColumnIndexOrThrow(MediaStore.Images.Media.DISPLAY_NAME)
                val dataCol = cursor.getColumnIndex(MediaStore.Images.Media.DATA)
                while (cursor.moveToNext()) {
                    val path = if (dataCol >= 0) cursor.getString(dataCol) else null
                    if (path != null && !seenPaths.add(path)) continue
                    val id = cursor.getLong(idCol)
                    val name = cursor.getString(nameCol) ?: "image_$id"
                    val uri = Uri.withAppendedPath(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, id.toString())
                    results.add(ImageEntry(name, uri))
                }
            }
        } catch (_: Exception) {
        }

        return results
    }

    private fun scanDir(
        dir: File,
        depth: Int,
        seenPaths: MutableSet<String>,
        results: MutableList<ImageEntry>
    ) {
        if (depth > 3) return
        val children = dir.listFiles() ?: return
        for (child in children) {
            if (child.isDirectory) {
                scanDir(child, depth + 1, seenPaths, results)
            } else if (isImageFile(child.name) && seenPaths.add(child.absolutePath)) {
                val folder = dir.name
                results.add(ImageEntry("${child.name} ($folder)", Uri.fromFile(child)))
            }
        }
    }

    private fun isImageFile(name: String): Boolean {
        val lower = name.lowercase()
        return lower.endsWith(".jpg") ||
            lower.endsWith(".jpeg") ||
            lower.endsWith(".png") ||
            lower.endsWith(".webp")
    }
}
