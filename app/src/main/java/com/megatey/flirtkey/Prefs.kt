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
}
