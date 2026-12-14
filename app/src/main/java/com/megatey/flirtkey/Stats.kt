package com.megatey.flirtkey

import android.content.Context

/** Typing stats shown in the app (like SwiftKey's). Counted on the phone only. */
object Stats {
    const val KEYS = "keys"            // letters tapped
    const val WORDS = "words"          // words finished
    const val SWIPED = "swiped"        // words swiped
    const val SWIPE_MM = "swipe_mm"    // distance swiped, millimetres
    const val CORRECTED = "corrected"  // typos autocorrected
    const val PREDICTED = "predicted"  // word suggestions tapped
    const val SAVED = "saved"          // keystrokes saved by predictions and swiping
    const val EMOJIS = "emojis"        // emojis sent

    private val pending = HashMap<String, Long>()

    private fun sp(ctx: Context) = ctx.getSharedPreferences("flirtkey_stats", Context.MODE_PRIVATE)

    @Synchronized
    fun add(key: String, n: Long = 1) {
        if (n <= 0) return
        pending[key] = (pending[key] ?: 0) + n
    }

    @Synchronized
    fun save(ctx: Context) {
        if (pending.isEmpty()) return
        val p = sp(ctx)
        val e = p.edit()
        for ((k, v) in pending) e.putLong(k, p.getLong(k, 0) + v)
        e.apply()
        pending.clear()
    }

    @Synchronized
    fun get(ctx: Context, key: String): Long = sp(ctx).getLong(key, 0) + (pending[key] ?: 0)

    @Synchronized
    fun reset(ctx: Context) {
        pending.clear()
        sp(ctx).edit().clear().apply()
    }
}
