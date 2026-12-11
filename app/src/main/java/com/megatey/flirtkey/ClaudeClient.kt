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

object ClaudeClient {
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

    fun suggest(
        ctx: Context,
        chat: ChatSnapshot?,
        draft: String,
        tone: String,
        callback: (Result<List<String>>) -> Unit
    ) {
        val key = Prefs.apiKey(ctx)
        val model = Prefs.model(ctx)
        val about = Prefs.aboutMe(ctx)
        executor.execute {
            val result = runCatching {
                if (key.isEmpty()) {
                    throw IllegalStateException("Open the FlirtKey app and add your Claude API key first.")
                }
                request(key, model, systemPrompt(about), userPrompt(chat, draft, tone))
            }
            main.post { callback(result) }
        }
    }

    private fun systemPrompt(about: String): String {
        val sb = StringBuilder()
        sb.append(
            """
            You are a texting wingman built into the user's phone keyboard. You write the user's NEXT message in a chat, in the user's own voice.

            Rules:
            - You write as "Me", replying to "Them". Speaker labels are guessed from bubble position, so use common sense if one looks wrong.
            - Match the chat's language, slang and vibe (English, Nigerian Pidgin, a mix, etc.).
            - Sound like a real person texting on WhatsApp: short and natural. No cheesy pickup lines or poetry. Use emojis only if the chat already does.
            - React to what Them actually said last. Ask a question or leave a hook when it keeps the conversation going.
            - Give options with clearly different angles.
            - If Me has started a draft, build on it or finish it.
            - Be confident, never needy or pushy. If Them seems uninterested, uncomfortable or says no, suggest a respectful, low-pressure reply instead of escalating.
            - Never invent facts about either person.

            Reply with ONLY this JSON and nothing else: {"suggestions": ["option 1", "option 2", "option 3"]}
            """.trimIndent()
        )
        if (about.isNotBlank()) {
            sb.append("\n\nAbout the user and how they text:\n").append(about.trim())
        }
        return sb.toString()
    }

    private fun userPrompt(chat: ChatSnapshot?, draft: String, tone: String): String {
        val sb = StringBuilder()
        sb.append("Tone: ").append(tone)
        TONE_GUIDE[tone]?.let { sb.append(" (").append(it).append(")") }
        sb.append("\n")
        if (chat != null) {
            chat.contact?.let { sb.append("Chatting with: ").append(it).append("\n") }
            sb.append("\nRecent chat (oldest first):\n")
            chat.lines.forEach { sb.append(it.speaker).append(": ").append(it.text).append("\n") }
        } else {
            sb.append("\n(No chat history available.)\n")
        }
        if (draft.isNotBlank()) {
            sb.append("\nMy draft so far: \"").append(draft.trim()).append("\"\n")
        }
        sb.append("\nWrite 3 options for my next message.")
        return sb.toString()
    }

    private fun request(key: String, model: String, system: String, user: String): List<String> {
        val conn = URL("https://api.anthropic.com/v1/messages").openConnection() as HttpURLConnection
        try {
            conn.requestMethod = "POST"
            conn.connectTimeout = 15_000
            conn.readTimeout = 60_000
            conn.doOutput = true
            conn.setRequestProperty("content-type", "application/json")
            conn.setRequestProperty("x-api-key", key)
            conn.setRequestProperty("anthropic-version", "2023-06-01")

            val body = JSONObject()
                .put("model", model)
                .put("max_tokens", 700)
                .put("system", system)
                .put(
                    "messages",
                    JSONArray().put(JSONObject().put("role", "user").put("content", user))
                )
            conn.outputStream.use { it.write(body.toString().toByteArray(Charsets.UTF_8)) }

            val code = conn.responseCode
            val stream = if (code in 200..299) conn.inputStream else conn.errorStream
            val text = stream?.bufferedReader(Charsets.UTF_8)?.use { it.readText() }.orEmpty()

            if (code !in 200..299) {
                val msg = runCatching {
                    JSONObject(text).getJSONObject("error").getString("message")
                }.getOrDefault(text.take(200))
                val hint = when (code) {
                    401 -> " Check your API key in the FlirtKey app."
                    402, 403 -> " Check your Anthropic account has credit."
                    404 -> " Try the other model in the FlirtKey app."
                    429 -> " Too many requests, wait a moment."
                    else -> ""
                }
                throw IOException("Claude error $code: $msg.$hint")
            }

            val content = JSONObject(text).getJSONArray("content")
            val out = StringBuilder()
            for (i in 0 until content.length()) {
                val part = content.getJSONObject(i)
                if (part.optString("type") == "text") out.append(part.optString("text"))
            }
            return parse(out.toString())
        } finally {
            conn.disconnect()
        }
    }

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
            .filter { it.isNotEmpty() }
        if (lines.isEmpty()) throw IOException("Claude sent back an empty answer. Try again.")
        return lines.take(4)
    }
}
