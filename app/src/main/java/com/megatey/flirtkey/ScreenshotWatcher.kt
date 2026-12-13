package com.megatey.flirtkey

import android.Manifest
import android.content.ContentUris
import android.content.Context
import android.content.pm.PackageManager
import android.database.ContentObserver
import android.net.Uri
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.provider.MediaStore
import java.io.File

/**
 * Watches the phone's photos for new screenshots while the keyboard is running,
 * copies each one into FlirtKey's private clips folder and reports its file name.
 */
class ScreenshotWatcher(private val ctx: Context, private val onNew: (String) -> Unit) {

    companion object {
        fun permission(): String =
            if (Build.VERSION.SDK_INT >= 33) Manifest.permission.READ_MEDIA_IMAGES
            else Manifest.permission.READ_EXTERNAL_STORAGE

        fun hasPermission(ctx: Context): Boolean =
            ctx.checkSelfPermission(permission()) == PackageManager.PERMISSION_GRANTED
    }

    private val handler = Handler(Looper.getMainLooper())
    private var started = false
    @Volatile private var lastId = -1L
    private val seen = HashSet<Long>()

    private val observer = object : ContentObserver(handler) {
        override fun onChange(selfChange: Boolean) = schedule()
        override fun onChange(selfChange: Boolean, uri: Uri?) = schedule()
    }
    private val scanRunnable = Runnable { Thread { scan() }.start() }

    val isRunning: Boolean get() = started

    /** Starts watching if allowed. Safe to call again (e.g. after permission is granted). */
    fun start() {
        if (started || !hasPermission(ctx)) return
        try {
            ctx.contentResolver.registerContentObserver(
                MediaStore.Images.Media.EXTERNAL_CONTENT_URI, true, observer
            )
            started = true
            // Don't pick up screenshots taken before we started.
            Thread { lastId = latestId() }.start()
        } catch (_: Exception) {}
    }

    fun stop() {
        if (!started) return
        try { ctx.contentResolver.unregisterContentObserver(observer) } catch (_: Exception) {}
        handler.removeCallbacks(scanRunnable)
        started = false
    }

    private fun schedule() {
        // Wait a moment: the screenshot file may still be being written.
        handler.removeCallbacks(scanRunnable)
        handler.postDelayed(scanRunnable, 800)
    }

    private fun latestId(): Long = try {
        ctx.contentResolver.query(
            MediaStore.Images.Media.EXTERNAL_CONTENT_URI,
            arrayOf(MediaStore.Images.Media._ID), null, null,
            MediaStore.Images.Media._ID + " DESC"
        )?.use { c -> if (c.moveToFirst()) c.getLong(0) else -1L } ?: -1L
    } catch (_: Exception) { -1L }

    @Synchronized
    private fun scan() {
        if (!hasPermission(ctx)) return
        val since = System.currentTimeMillis() / 1000 - 60
        val pathCol = if (Build.VERSION.SDK_INT >= 29) MediaStore.Images.Media.RELATIVE_PATH
        else @Suppress("DEPRECATION") MediaStore.Images.Media.DATA
        try {
            ctx.contentResolver.query(
                MediaStore.Images.Media.EXTERNAL_CONTENT_URI,
                arrayOf(MediaStore.Images.Media._ID, MediaStore.Images.Media.DISPLAY_NAME, pathCol),
                MediaStore.Images.Media.DATE_ADDED + " >= ?", arrayOf(since.toString()),
                MediaStore.Images.Media._ID + " DESC"
            )?.use { c ->
                var n = 0
                while (c.moveToNext() && n++ < 5) {
                    val id = c.getLong(0)
                    if (id <= lastId || id in seen) continue
                    val name = c.getString(1).orEmpty()
                    val path = c.getString(2).orEmpty()
                    if (!(path + "/" + name).lowercase().contains("screenshot")) continue
                    val saved = copy(id, name) ?: continue // not finished yet: try on the next change
                    seen.add(id)
                    if (id > lastId) lastId = id
                    handler.post { onNew(saved) }
                }
            }
        } catch (_: Exception) {}
    }

    private fun copy(id: Long, name: String): String? {
        val ext = if (name.lowercase().endsWith(".jpg") || name.lowercase().endsWith(".jpeg")) "jpg" else "png"
        val fileName = "shot_$id.$ext"
        val out = File(ClipHistory.imageDir(ctx), fileName)
        return try {
            val uri = ContentUris.withAppendedId(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, id)
            ctx.contentResolver.openInputStream(uri)?.use { input ->
                out.outputStream().use { input.copyTo(it) }
            } ?: return null
            if (out.length() < 1000) { out.delete(); null } else fileName
        } catch (_: Exception) {
            out.delete()
            null
        }
    }
}
