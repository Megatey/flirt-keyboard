package com.megatey.flirtkey

import android.content.Context
import android.content.SharedPreferences

object Prefs {
    const val MODEL_FAST = "claude-haiku-5-5"
    const val MODEL_SMART = "claude-sonnet-5-5"
    const val GEMINI_DEFAULT_MODEL = "gemini-flash-latest"

    const val ENGINE_GEMINI = "gemini"
    const val ENGINE_CLAUDE = "claude"

    const val CLAUDE_APP_PACKAGE = "com.anthropic.claude"

    val TONES = listOf("Flirty", "Playful", "Sweet", "Bold", "Funny", "Chill")

    private fun sp(ctx: Context): SharedPreferences =
        ctx.getSharedPreferences("flirtkey", Context.MODE_PRIVATE)

    fun engine(ctx: Context): String = sp(ctx).getString("engine", ENGINE_GEMINI).orEmpty().ifBlank { ENGINE_GEMINI }
    fun setEngine(ctx: Context, v: String) = sp(ctx).edit().putString("engine", v).apply()

    fun apiKey(ctx: Context): String = sp(ctx).getString("api_key", "").orEmpty().trim()
    fun setApiKey(ctx: Context, v: String) = sp(ctx).edit().putString("api_key", v.trim()).apply()

    fun model(ctx: Context): String = sp(ctx).getString("model", MODEL_FAST).orEmpty().ifBlank { MODEL_FAST }
    fun setModel(ctx: Context, v: String) = sp(ctx).edit().putString("model", v).apply()

    fun geminiKey(ctx: Context): String = sp(ctx).getString("gemini_key", "").orEmpty().trim()
    fun setGeminiKey(ctx: Context, v: String) = sp(ctx).edit().putString("gemini_key", v.trim()).apply()

    fun geminiModel(ctx: Context): String =
        sp(ctx).getString("gemini_model", GEMINI_DEFAULT_MODEL).orEmpty().trim().ifBlank { GEMINI_DEFAULT_MODEL }
    fun setGeminiModel(ctx: Context, v: String) = sp(ctx).edit().putString("gemini_model", v.trim()).apply()

    fun aboutMe(ctx: Context): String = sp(ctx).getString("about_me", "").orEmpty()
    fun setAboutMe(ctx: Context, v: String) = sp(ctx).edit().putString("about_me", v).apply()

    fun liveSuggest(ctx: Context): Boolean = sp(ctx).getBoolean("live_suggest", true)
    fun setLiveSuggest(ctx: Context, v: Boolean) = sp(ctx).edit().putBoolean("live_suggest", v).apply()

    fun tone(ctx: Context): String = sp(ctx).getString("tone", TONES[0]).orEmpty().ifBlank { TONES[0] }
    fun setTone(ctx: Context, v: String) = sp(ctx).edit().putString("tone", v).apply()

    // ---------- Keyboard look & feel ----------

    const val THEME_SYSTEM = "system"   // Classic, follows the phone's dark mode
    const val THEME_LIGHT = "light"     // Classic light
    const val THEME_DARK = "dark"       // Classic dark
    const val THEME_FLIRT = "flirt"     // Original FlirtKey pink

    fun theme(ctx: Context): String = sp(ctx).getString("theme", THEME_SYSTEM).orEmpty().ifBlank { THEME_SYSTEM }
    fun setTheme(ctx: Context, v: String) = sp(ctx).edit().putString("theme", v).apply()

    fun vibrate(ctx: Context): Boolean = sp(ctx).getBoolean("kb_vibrate", true)
    fun setVibrate(ctx: Context, v: Boolean) = sp(ctx).edit().putBoolean("kb_vibrate", v).apply()

    fun sound(ctx: Context): Boolean = sp(ctx).getBoolean("kb_sound", true)
    fun setSound(ctx: Context, v: Boolean) = sp(ctx).edit().putBoolean("kb_sound", v).apply()

    fun keyPopup(ctx: Context): Boolean = sp(ctx).getBoolean("kb_popup", true)
    fun setKeyPopup(ctx: Context, v: Boolean) = sp(ctx).edit().putBoolean("kb_popup", v).apply()

    fun numberRow(ctx: Context): Boolean = sp(ctx).getBoolean("kb_number_row", false)
    fun setNumberRow(ctx: Context, v: Boolean) = sp(ctx).edit().putBoolean("kb_number_row", v).apply()

    fun wordSuggest(ctx: Context): Boolean = sp(ctx).getBoolean("kb_word_suggest", true)
    fun setWordSuggest(ctx: Context, v: Boolean) = sp(ctx).edit().putBoolean("kb_word_suggest", v).apply()

    /** Whether the AI bar (tones, Hint, Claude, Suggest) is shown above the keys. */
    fun aiBar(ctx: Context): Boolean = sp(ctx).getBoolean("kb_ai_bar", true)
    fun setAiBar(ctx: Context, v: Boolean) = sp(ctx).edit().putBoolean("kb_ai_bar", v).apply()

    fun clipHistory(ctx: Context): Boolean = sp(ctx).getBoolean("kb_clip_history", true)
    fun setClipHistory(ctx: Context, v: Boolean) = sp(ctx).edit().putBoolean("kb_clip_history", v).apply()

    /** Copy each new screenshot to the clipboard (needs photo access). */
    fun screenshotClips(ctx: Context): Boolean = sp(ctx).getBoolean("kb_screenshot_clips", true)
    fun setScreenshotClips(ctx: Context, v: Boolean) = sp(ctx).edit().putBoolean("kb_screenshot_clips", v).apply()

    fun recentEmojis(ctx: Context): List<String> =
        sp(ctx).getString("recent_emojis", "").orEmpty().split(' ').filter { it.isNotEmpty() }
    fun addRecentEmoji(ctx: Context, e: String) {
        val list = (listOf(e) + recentEmojis(ctx).filter { it != e }).take(32)
        sp(ctx).edit().putString("recent_emojis", list.joinToString(" ")).apply()
    }
}
