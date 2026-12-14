package com.megatey.flirtkey

import android.content.Context
import android.os.Handler
import android.os.Looper
import org.json.JSONArray
import org.json.JSONObject
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL
import java.util.concurrent.Executors

/** Talks to the AI engine the user picked: Gemini (free tier) or the Claude API. */
object AiClient {
    private val executor = Executors.newSingleThreadExecutor()
    private val main = Handler(Looper.getMainLooper())

    private val TONE_GUIDE = mapOf(
        "Flirty" to "charming and teasing, with a bit of romantic tension, but classy, not crude",
        "Playful" to "light, cheeky banter that keeps the conversation fun",
        "Sweet" to "warm, caring and affectionate",
        "Bold" to "confident and direct about the interest, e.g. suggesting a call or a date",
        "Funny" to "witty and makes them laugh",
        "Chill" to "relaxed and low-pressure, easy to reply to"
    )

    private const val RULES = """- You write as "Me", replying to "Them". Speaker labels are guessed from bubble position, so use common sense if one looks wrong.
- Match the chat's language, slang and vibe (English, Nigerian Pidgin, a mix, etc.).
- Sound like a real person texting on WhatsApp: short and natural. No cheesy pickup lines or poetry. Use emojis only if the chat already does.
- React to what Them actually said last. Ask a question or leave a hook when it keeps the conversation going.
- Give options with clearly different angles.
- If Me has started a draft, build on it or finish it.
- Be confident, never needy or pushy. If Them seems uninterested, uncomfortable or says no, suggest a respectful, low-pressure reply instead of escalating.
- Never invent facts about either person."""

    fun engineName(ctx: Context): String =
        if (Prefs.engine(ctx) == Prefs.ENGINE_CLAUDE) "Claude" else "Gemini"

    fun suggest(
        ctx: Context,
        chat: ChatSnapshot?,
        draft: String,
        tone: String,
        hint: String,
        callback: (Result<List<String>>) -> Unit
    ) {
        askAi(ctx, systemPrompt(Prefs.aboutMe(ctx)), userPrompt(chat, draft, tone, hint), 700, callback)
    }

    /** Ways to finish the message the user is typing right now. */
    fun complete(
        ctx: Context,
        chat: ChatSnapshot?,
        draft: String,
        tone: String,
        hint: String,
        callback: (Result<List<String>>) -> Unit
    ) {
        val sb = StringBuilder()
        sb.append("You are the autocomplete in the user's phone keyboard. The user is in the middle of typing a WhatsApp message.\n\n")
        sb.append("Give 3 different ways to FINISH the message they are typing. Each option must be the FULL message: start with exactly what they have typed so far (keep their words as they are), then continue naturally. If they stopped mid-word, finish the word.\n")
        sb.append("Keep additions short: usually finish the sentence or add one short sentence. Match their language, slang and style.\n\n")
        sb.append("Rules:\n").append(RULES)
        sb.append("\n\nReply with ONLY this JSON and nothing else: {\"suggestions\": [\"full message 1\", \"full message 2\", \"full message 3\"]}")
        val about = Prefs.aboutMe(ctx)
        if (about.isNotBlank()) sb.append("\n\nAbout the user and how they text:\n").append(about.trim())

        val u = StringBuilder()
        u.append(contextBlock(chat, tone, hint))
        u.append("\nWhat I've typed so far: \"").append(draft).append("\"\n")
        u.append("\nGive 3 ways to finish it.")
        askAi(ctx, sb.toString(), u.toString(), 400, callback)
    }

    /** Translates a message into [language] (the keyboard's 🌍 Translate). */
    fun translate(ctx: Context, text: String, language: String, callback: (Result<List<String>>) -> Unit) {
        val system = "You translate chat messages typed on a phone keyboard into $language. " +
            "Keep the meaning, tone, warmth, slang level, names and emojis. Sound natural, like a native speaker texting. " +
            "If the message is already in $language, return it unchanged. " +
            "Reply with ONLY this JSON and nothing else: {\"suggestions\": [\"the translation\"]}"
        askAi(ctx, system, text, 800, callback)
    }

    private fun askAi(ctx: Context, system: String, user: String, maxTokens: Int, callback: (Result<List<String>>) -> Unit) {
        val engine = Prefs.engine(ctx)
        val claudeKey = Prefs.apiKey(ctx)
        val claudeModel = Prefs.model(ctx)
        val geminiKey = Prefs.geminiKey(ctx)
        val geminiModel = Prefs.geminiModel(ctx)
        executor.execute {
            val result = runCatching {
                val raw = if (engine == Prefs.ENGINE_CLAUDE) {
                    if (claudeKey.isEmpty()) throw IllegalStateException("Open the FlirtKey app and add your Claude API key, or switch to Gemini (free).")
                    callClaude(claudeKey, claudeModel, system, user, maxTokens)
                } else {
                    if (geminiKey.isEmpty()) throw IllegalStateException("Open the FlirtKey app and add your free Gemini API key.")
                    callGemini(geminiKey, geminiModel, system, user)
                }
                parse(raw)
            }
            main.post { callback(result) }
        }
    }

    /** A plain-language request to paste into the Claude app. */
    fun claudeAppPrompt(ctx: Context, chat: ChatSnapshot?, draft: String, tone: String, hint: String): String {
        val about = Prefs.aboutMe(ctx)
        val sb = StringBuilder()
        sb.append("Help me write my next WhatsApp message. Give me 3 short options I can copy and send, each on its own line, with no extra commentary.\n\n")
        sb.append("Guidelines:\n").append(RULES).append("\n")
        if (about.isNotBlank()) sb.append("\nAbout me and how I text:\n").append(about.trim()).append("\n")
        sb.append("\n").append(userPrompt(chat, draft, tone, hint))
        return sb.toString()
    }

    private fun systemPrompt(about: String): String {
        val sb = StringBuilder()
        sb.append("You are a texting wingman built into the user's phone keyboard. You write the user's NEXT message in a chat, in the user's own voice.\n\nRules:\n")
        sb.append(RULES)
        sb.append("\n\nReply with ONLY this JSON and nothing else: {\"suggestions\": [\"option 1\", \"option 2\", \"option 3\"]}")
        if (about.isNotBlank()) {
            sb.append("\n\nAbout the user and how they text:\n").append(about.trim())
        }
        return sb.toString()
    }

    private fun contextBlock(chat: ChatSnapshot?, tone: String, hint: String): String {
        val sb = StringBuilder()
        sb.append("Tone: ").append(tone)
        TONE_GUIDE[tone]?.let { sb.append(" (").append(it).append(")") }
        sb.append("\n")
        if (hint.isNotBlank()) {
            sb.append("IMPORTANT - what I want this message to say or do: ").append(hint.trim()).append("\n")
        }
        if (chat != null) {
            chat.contact?.let { sb.append("Chatting with: ").append(it).append("\n") }
            sb.append("\nRecent chat (oldest first):\n")
            chat.lines.forEach { sb.append(it.speaker).append(": ").append(it.text).append("\n") }
        } else {
            sb.append("\n(No chat history available.)\n")
        }
        return sb.toString()
    }

    private fun userPrompt(chat: ChatSnapshot?, draft: String, tone: String, hint: String): String {
        val sb = StringBuilder()
        sb.append(contextBlock(chat, tone, hint))
        if (draft.isNotBlank()) {
            sb.append("\nMy draft so far: \"").append(draft.trim()).append("\"\n")
        }
        sb.append("\nWrite 3 options for my next message.")
        return sb.toString()
    }

    // ---------- Claude API ----------

    private fun callClaude(key: String, model: String, system: String, user: String, maxTokens: Int): String {
        val body = JSONObject()
            .put("model", model)
            .put("max_tokens", maxTokens)
            .put("system", system)
            .put("messages", JSONArray().put(JSONObject().put("role", "user").put("content", user)))
        val (code, text) = post(
            "https://api.anthropic.com/v1/messages",
            mapOf("x-api-key" to key, "anthropic-version" to "2023-06-01"),
            body.toString()
        )
        if (code !in 200..299) {
            val msg = errorMessage(text)
            val hint = when (code) {
                401 -> " Check your Claude API key in the FlirtKey app."
                400, 402, 403 -> " Add credit in the Anthropic console, or switch to Gemini (free) in the FlirtKey app."
                404 -> " Try the other Claude model in the FlirtKey app."
                429 -> " Too many requests, wait a moment."
                else -> ""
            }
            throw IOException("Claude error $code: ${msg.trimEnd('.')}.$hint")
        }
        val content = JSONObject(text).getJSONArray("content")
        val out = StringBuilder()
        for (i in 0 until content.length()) {
            val part = content.getJSONObject(i)
            if (part.optString("type") == "text") out.append(part.optString("text"))
        }
        return out.toString()
    }

    // ---------- Gemini API ----------

    private fun callGemini(key: String, model: String, system: String, user: String): String {
        val body = JSONObject()
            .put("systemInstruction", JSONObject().put("parts", JSONArray().put(JSONObject().put("text", system))))
            .put(
                "contents",
                JSONArray().put(
                    JSONObject().put("role", "user")
                        .put("parts", JSONArray().put(JSONObject().put("text", user)))
                )
            )
            .put(
                "generationConfig",
                JSONObject()
                    .put("responseMimeType", "application/json")
                    .put("maxOutputTokens", 2048)
            )
        val (code, text) = post(
            "https://generativelanguage.googleapis.com/v1beta/models/$model:generateContent",
            mapOf("x-goog-api-key" to key),
            body.toString()
        )
        if (code !in 200..299) {
            val msg = errorMessage(text)
            val hint = when (code) {
                400, 401, 403 -> " Check your Gemini key in the FlirtKey app."
                404 -> " The Gemini model name may have changed; update it in the FlirtKey app."
                429 -> " Free limit reached for now. Wait a minute (or until tomorrow), or use \"Claude app\"."
                else -> ""
            }
            throw IOException("Gemini error $code: ${msg.trimEnd('.')}.$hint")
        }
        val candidates = JSONObject(text).optJSONArray("candidates")
            ?: throw IOException("Gemini sent back no answer (it may have been blocked). Try again or use \"Claude app\".")
        val out = StringBuilder()
        if (candidates.length() > 0) {
            val parts = candidates.getJSONObject(0).optJSONObject("content")?.optJSONArray("parts")
            if (parts != null) {
                for (i in 0 until parts.length()) {
                    val p = parts.getJSONObject(i)
                    if (!p.optBoolean("thought", false)) out.append(p.optString("text"))
                }
            }
        }
        return out.toString()
    }

    // ---------- Shared ----------

    private fun post(url: String, headers: Map<String, String>, body: String): Pair<Int, String> {
        val conn = URL(url).openConnection() as HttpURLConnection
        try {
            conn.requestMethod = "POST"
            conn.connectTimeout = 15_000
            conn.readTimeout = 60_000
            conn.doOutput = true
            conn.setRequestProperty("content-type", "application/json")
            headers.forEach { (k, v) -> conn.setRequestProperty(k, v) }
            conn.outputStream.use { it.write(body.toByteArray(Charsets.UTF_8)) }
            val code = conn.responseCode
            val stream = if (code in 200..299) conn.inputStream else conn.errorStream
            val text = stream?.bufferedReader(Charsets.UTF_8)?.use { it.readText() }.orEmpty()
            return code to text
        } finally {
            conn.disconnect()
        }
    }

    private fun errorMessage(text: String): String =
        runCatching { JSONObject(text).getJSONObject("error").getString("message") }
            .getOrDefault(text.take(200))

    private fun parse(raw: String): List<String> {
        val start = raw.indexOf('{')
        val end = raw.lastIndexOf('}')
        if (start >= 0 && end > start) {
            val parsed = runCatching {
                val arr = JSONObject(raw.substring(start, end + 1)).getJSONArray("suggestions")
                (0 until arr.length()).map { arr.getString(it).trim() }.filter { it.isNotEmpty() }
            }.getOrNull()
            if (!parsed.isNullOrEmpty()) return parsed.take(4)
        }
        val lines = raw.lines()
            .map { it.trim().trimStart('-', '*', '•', ' ').replace(Regex("^\\d+[.)]\\s*"), "").trim('"', ' ') }
            .filter { it.isNotEmpty() && it != "{" && it != "}" }
        if (lines.isEmpty()) throw IOException("The AI sent back an empty answer. Try again.")
        return lines.take(4)
    }
}
