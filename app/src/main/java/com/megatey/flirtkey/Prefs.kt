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
    const val THEME_OCEAN = "ocean"
    const val THEME_FOREST = "forest"
    const val THEME_SUNSET = "sunset"
    const val THEME_ROSE = "rose"
    const val THEME_MIDNIGHT = "midnight"
    const val THEME_PHOTO = "photo"     // your own photo as the background

    /** Themes in the order the keyboard's 🎨 button cycles through them. */
    val THEMES = listOf(THEME_SYSTEM, THEME_LIGHT, THEME_DARK, THEME_FLIRT, THEME_OCEAN, THEME_FOREST,
        THEME_SUNSET, THEME_ROSE, THEME_MIDNIGHT, THEME_PHOTO)
    val THEME_NAMES = mapOf(
        THEME_SYSTEM to "Classic (follows phone)", THEME_LIGHT to "Classic light", THEME_DARK to "Classic dark",
        THEME_FLIRT to "FlirtKey pink", THEME_OCEAN to "Ocean", THEME_FOREST to "Forest", THEME_SUNSET to "Sunset",
        THEME_ROSE to "Rose", THEME_MIDNIGHT to "Midnight (pure black)", THEME_PHOTO to "My photo"
    )

    fun photoFile(ctx: Context) = java.io.File(ctx.filesDir, "kb_photo.jpg")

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

    // ---------- SwiftKey-style typing ----------

    const val TYPING_SWIPE = "swipe"       // swipe across letters to type words
    const val TYPING_GESTURES = "gestures" // swipe left = delete word, down = hide, up = capital
    const val TYPING_TAP = "tap"           // taps only

    fun typingMode(ctx: Context): String = sp(ctx).getString("kb_typing_mode", TYPING_SWIPE).orEmpty().ifBlank { TYPING_SWIPE }
    fun setTypingMode(ctx: Context, v: String) = sp(ctx).edit().putString("kb_typing_mode", v).apply()

    fun swipeTrail(ctx: Context): Boolean = sp(ctx).getBoolean("kb_swipe_trail", true)
    fun setSwipeTrail(ctx: Context, v: Boolean) = sp(ctx).edit().putBoolean("kb_swipe_trail", v).apply()

    fun autocorrect(ctx: Context): Boolean = sp(ctx).getBoolean("kb_autocorrect", true)
    fun setAutocorrect(ctx: Context, v: Boolean) = sp(ctx).edit().putBoolean("kb_autocorrect", v).apply()

    fun quickPeriod(ctx: Context): Boolean = sp(ctx).getBoolean("kb_quick_period", true)
    fun setQuickPeriod(ctx: Context, v: Boolean) = sp(ctx).edit().putBoolean("kb_quick_period", v).apply()

    fun emojiPredict(ctx: Context): Boolean = sp(ctx).getBoolean("kb_emoji_predict", true)
    fun setEmojiPredict(ctx: Context, v: Boolean) = sp(ctx).edit().putBoolean("kb_emoji_predict", v).apply()

    fun keyHints(ctx: Context): Boolean = sp(ctx).getBoolean("kb_key_hints", true)
    fun setKeyHints(ctx: Context, v: Boolean) = sp(ctx).edit().putBoolean("kb_key_hints", v).apply()

    fun layout(ctx: Context): String = sp(ctx).getString("kb_layout", "qwerty").orEmpty().ifBlank { "qwerty" }
    fun setLayout(ctx: Context, v: String) = sp(ctx).edit().putString("kb_layout", v).apply()

    /** Long-press delay in milliseconds. */
    fun longPressMs(ctx: Context): Int = sp(ctx).getInt("kb_long_press_ms", 450)
    fun setLongPressMs(ctx: Context, v: Int) = sp(ctx).edit().putInt("kb_long_press_ms", v).apply()

    /** Key click volume, 0–100. */
    fun soundVolume(ctx: Context): Int = sp(ctx).getInt("kb_sound_volume", 50)
    fun setSoundVolume(ctx: Context, v: Int) = sp(ctx).edit().putInt("kb_sound_volume", v).apply()

    /** Vibration strength, 0–100. */
    fun vibrateStrength(ctx: Context): Int = sp(ctx).getInt("kb_vibrate_strength", 50)
    fun setVibrateStrength(ctx: Context, v: Int) = sp(ctx).edit().putInt("kb_vibrate_strength", v).apply()

    val KEY_HEIGHTS = listOf(40, 46, 52, 58)
    val KEY_HEIGHT_NAMES = listOf("Small", "Normal", "Large", "Extra large")
    fun keyHeight(ctx: Context): Int = sp(ctx).getInt("kb_key_height", 46)
    fun setKeyHeight(ctx: Context, v: Int) = sp(ctx).edit().putInt("kb_key_height", v).apply()

    /** One-handed mode: "off", "right" or "left". */
    fun oneHanded(ctx: Context): String = sp(ctx).getString("kb_one_handed", "off").orEmpty().ifBlank { "off" }
    fun setOneHanded(ctx: Context, v: String) = sp(ctx).edit().putString("kb_one_handed", v).apply()

    /** Incognito: nothing is learned or saved to clipboard history. */
    fun incognito(ctx: Context): Boolean = sp(ctx).getBoolean("kb_incognito", false)
    fun setIncognito(ctx: Context, v: Boolean) = sp(ctx).edit().putBoolean("kb_incognito", v).apply()

    val TRANSLATE_LANGS = listOf("English", "French", "Spanish", "Portuguese", "German", "Yoruba", "Igbo",
        "Hausa", "Nigerian Pidgin", "Arabic", "Swahili", "Chinese", "Hindi", "Italian")
    fun translateLang(ctx: Context): String = sp(ctx).getString("kb_translate_lang", "French").orEmpty().ifBlank { "French" }
    fun setTranslateLang(ctx: Context, v: String) = sp(ctx).edit().putString("kb_translate_lang", v).apply()
}
