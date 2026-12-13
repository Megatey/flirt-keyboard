package com.megatey.flirtkey

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject
import java.io.File

/**
 * Clipboard history kept on the phone only: copied text and screenshots.
 * Pinned items stay; otherwise the latest [MAX] are kept.
 */
object ClipHistory {

    /** [image] is a file name in [imageDir] for screenshots; [text] is empty then. */
    data class Item(val text: String, val time: Long, val pinned: Boolean, val image: String? = null) {
        val key: String get() = image ?: text
        val isImage: Boolean get() = image != null
    }

    private const val MAX = 25
    private const val MAX_LEN = 5000

    private fun sp(ctx: Context) = ctx.getSharedPreferences("flirtkey_clips", Context.MODE_PRIVATE)

    fun imageDir(ctx: Context): File = File(ctx.cacheDir, "clips").apply { mkdirs() }

    fun imageFile(ctx: Context, item: Item): File? = item.image?.let { File(imageDir(ctx), it) }

    @Synchronized
    fun items(ctx: Context): List<Item> {
        val raw = sp(ctx).getString("items", "").orEmpty()
        if (raw.isEmpty()) return emptyList()
        return try {
            val arr = JSONArray(raw)
            (0 until arr.length()).map { i ->
                val o = arr.getJSONObject(i)
                Item(o.optString("t"), o.optLong("d"), o.optBoolean("p"), o.optString("i").ifEmpty { null })
            }.filter { it.image == null || File(imageDir(ctx), it.image).exists() }
        } catch (_: Exception) { emptyList() }
    }

    @Synchronized
    private fun write(ctx: Context, list: List<Item>) {
        val arr = JSONArray()
        list.forEach {
            val o = JSONObject().put("t", it.text).put("d", it.time).put("p", it.pinned)
            if (it.image != null) o.put("i", it.image)
            arr.put(o)
        }
        sp(ctx).edit().putString("items", arr.toString()).apply()
    }

    private fun addItem(ctx: Context, item: Item): Boolean {
        val list = items(ctx)
        if (list.firstOrNull()?.key == item.key) return false
        val old = list.firstOrNull { it.key == item.key }
        val rest = list.filter { it.key != item.key }
        val pinned = rest.filter { it.pinned }
        val unpinned = rest.filter { !it.pinned }
        val kept = unpinned.take(MAX)
        // Delete screenshot files that fell off the list.
        unpinned.drop(MAX).forEach { imageFile(ctx, it)?.delete() }
        val newItem = item.copy(pinned = old?.pinned ?: false)
        write(ctx, listOf(newItem) + (pinned + kept).sortedByDescending { it.time })
        return true
    }

    /** Adds copied text to the top. Returns true if it was new. */
    fun add(ctx: Context, text: String): Boolean {
        val clean = text.take(MAX_LEN)
        if (clean.isBlank()) return false
        return addItem(ctx, Item(clean, System.currentTimeMillis(), false))
    }

    /** Adds a saved screenshot (file already in [imageDir]). */
    fun addImage(ctx: Context, fileName: String): Boolean =
        addItem(ctx, Item("", System.currentTimeMillis(), false, fileName))

    fun remove(ctx: Context, item: Item) {
        write(ctx, items(ctx).filter { it.key != item.key })
        imageFile(ctx, item)?.delete()
    }

    fun togglePin(ctx: Context, item: Item) =
        write(ctx, items(ctx).map { if (it.key == item.key) it.copy(pinned = !it.pinned) else it })

    /** Clears everything except pinned items. */
    fun clear(ctx: Context) {
        val list = items(ctx)
        list.filter { !it.pinned }.forEach { imageFile(ctx, it)?.delete() }
        write(ctx, list.filter { it.pinned })
    }
}
