package com.megatey.flirtkey

import android.annotation.SuppressLint
import android.content.ClipData
import android.content.ClipDescription
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.content.res.Configuration
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.Drawable
import android.graphics.drawable.GradientDrawable
import android.graphics.drawable.LayerDrawable
import android.graphics.drawable.StateListDrawable
import android.inputmethodservice.InputMethodService
import android.media.AudioManager
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager
import android.text.InputType
import android.text.TextUtils
import android.util.TypedValue
import android.view.Gravity
import android.view.KeyEvent
import android.view.MotionEvent
import android.view.View
import android.view.ViewGroup
import android.view.inputmethod.EditorInfo
import android.view.inputmethod.InputConnection
import android.view.inputmethod.InputContentInfo
import android.view.inputmethod.InputMethodManager
import android.widget.HorizontalScrollView
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.PopupWindow
import android.widget.ScrollView
import android.widget.TextView

class FlirtKeyboardService : InputMethodService() {

    private enum class Shift { OFF, ONCE, LOCK }

    /** Colours for one keyboard theme. */
    private data class KbTheme(
        val name: String,
        val bg: Int,
        val key: Int,
        val keySpecial: Int,
        val keyShadow: Int,     // 0 = flat keys
        val text: Int,
        val subText: Int,
        val accent: Int,
        val enter: Int,
        val chipSelected: Int,
        val card: Int,
        val hintActive: Int,
        val popup: Int,
        val divider: Int,
        val light: Boolean,
    )

    private val themeFlirt = KbTheme(
        "flirt", c("#1B1B21"), c("#3A3A44"), c("#2A2A32"), 0, Color.WHITE, c("#B8B8C4"),
        c("#E91E63"), c("#5A2A40"), c("#7A1F45"), c("#2E2E38"), c("#3D5A80"), c("#4A4A56"), c("#33333C"), false
    )
    private val themeLight = KbTheme(
        "light", c("#E8EAED"), Color.WHITE, c("#CDD1D6"), c("#B3B7BC"), c("#202124"), c("#5F6368"),
        c("#1A73E8"), c("#1A73E8"), c("#1A73E8"), Color.WHITE, c("#1A73E8"), Color.WHITE, c("#C4C7CC"), true
    )
    private val themeDark = KbTheme(
        "dark", c("#202124"), c("#3C4043"), c("#2D2E31"), c("#151618"), c("#E8EAED"), c("#9AA0A6"),
        c("#1A73E8"), c("#1A73E8"), c("#1967D2"), c("#3C4043"), c("#1967D2"), c("#5F6368"), c("#3C4043"), false
    )
    private var t = themeFlirt

    private lateinit var topBar: LinearLayout
    private lateinit var toneRow: LinearLayout
    private lateinit var panel: LinearLayout
    private lateinit var keysArea: LinearLayout

    private lateinit var liveScroll: HorizontalScrollView
    private lateinit var liveRow: LinearLayout
    private lateinit var hintBtn: TextView

    private lateinit var wordStrip: LinearLayout
    private lateinit var aiToggle: TextView
    private val wordSlots = arrayOfNulls<TextView>(3)
    private val slotActions = arrayOfNulls<(() -> Unit)>(3)
    private lateinit var clipBtn: TextView

    private var shift = Shift.OFF
    private var symbols = false
    private var symbolsPage2 = false
    private var emojiMode = false
    private var clipMode = false
    /** Emoji or clipboard panel is showing in place of the letters. */
    private val overlay: Boolean get() = emojiMode || clipMode
    private var emojiCat = 0 // -1 = recent
    private var requestId = 0

    // Hint ("what should the reply be about?") typed on this keyboard
    private var hintMode = false
    private val hintText = StringBuilder()

    // Live suggestions while typing
    private var liveRequestId = 0
    private var lastLiveDraft = ""
    private val liveRunnable = Runnable { runLiveSuggest() }
    private val handler = Handler(Looper.getMainLooper())

    // Feel settings (read when the keyboard opens)
    private var vibrateOn = true
    private var soundOn = true
    private var popupOn = true
    private var wordsOn = true
    private var wordsAllowed = true // false in password / number fields
    private var builtStyle = ""

    private var vibrator: Vibrator? = null
    private var audio: AudioManager? = null

    // Key preview bubble
    private var popup: PopupWindow? = null
    private var popupText: TextView? = null
    private val hidePopup = Runnable { popup?.dismiss() }

    // Clipboard
    private var screenshots: ScreenshotWatcher? = null
    private var freshClip: ClipHistory.Item? = null   // just copied: offered in the word bar
    private var freshClipTime = 0L
    private val thumbs = HashMap<String, Bitmap>()
    private val clipListener = ClipboardManager.OnPrimaryClipChangedListener { captureClipboard(true) }

    private val letterRows = listOf("qwertyuiop", "asdfghjkl", "zxcvbnm")
    private val symbolRows = listOf("1234567890", "@#₦&_-+()/", "*\"':;!?")
    private val symbolRows2 = listOf("~`|•√π÷×¶∆", "£€$¢^°={}\\", "%©®™✓[]<>")
    private val numbers = "1234567890"

    private val rowH = 46      // key height (dp)
    private val numRowH = 40   // number row key height (dp)
    private val stripH = 40    // word suggestion strip height (dp)

    override fun onCreate() {
        super.onCreate()
        vibrator = try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S)
                (getSystemService(Context.VIBRATOR_MANAGER_SERVICE) as VibratorManager).defaultVibrator
            else @Suppress("DEPRECATION") (getSystemService(Context.VIBRATOR_SERVICE) as Vibrator)
        } catch (_: Exception) { null }
        audio = getSystemService(Context.AUDIO_SERVICE) as? AudioManager
        WordPredictor.load(this)
        try { clipboard().addPrimaryClipChangedListener(clipListener) } catch (_: Exception) {}
        screenshots = ScreenshotWatcher(this) { onScreenshot(it) }
        if (Prefs.screenshotClips(this)) screenshots?.start()
    }

    override fun onDestroy() {
        WordPredictor.save()
        try { clipboard().removePrimaryClipChangedListener(clipListener) } catch (_: Exception) {}
        screenshots?.stop()
        super.onDestroy()
    }

    private fun resolveTheme(): KbTheme = when (Prefs.theme(this)) {
        Prefs.THEME_FLIRT -> themeFlirt
        Prefs.THEME_LIGHT -> themeLight
        Prefs.THEME_DARK -> themeDark
        else -> {
            val night = (resources.configuration.uiMode and Configuration.UI_MODE_NIGHT_MASK) ==
                Configuration.UI_MODE_NIGHT_YES
            if (night) themeDark else themeLight
        }
    }

    private fun styleKey() = resolveTheme().name + "|" + Prefs.numberRow(this)

    override fun onCreateInputView(): View {
        t = resolveTheme()
        builtStyle = styleKey()
        popup?.dismiss()
        popup = null
        popupText = null

        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setBackgroundColor(t.bg)
            setPadding(dp(4), dp(4), dp(4), dp(6))
        }

        // AI bar: tones + Hint + Claude + Suggest
        topBar = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(0, 0, 0, dp(4))
        }
        val scroll = HorizontalScrollView(this).apply { isHorizontalScrollBarEnabled = false }
        toneRow = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
        scroll.addView(toneRow)
        topBar.addView(scroll, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))

        hintBtn = TextView(this).apply {
            text = "✎ Hint"
            setTextColor(t.text)
            textSize = 13f
            gravity = Gravity.CENTER
            setPadding(dp(10), dp(8), dp(10), dp(8))
            background = rounded(t.keySpecial, 20)
            setOnClickListener { it.haptic(); if (hintMode) finishHint() else startHint() }
        }
        topBar.addView(hintBtn, LinearLayout.LayoutParams(
            ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT
        ).apply { marginStart = dp(6) })

        val claudeBtn = TextView(this).apply {
            text = "Claude ↗"
            setTextColor(Color.WHITE)
            textSize = 13f
            gravity = Gravity.CENTER
            setPadding(dp(10), dp(8), dp(10), dp(8))
            background = rounded(c("#C15F3C"), 20)
            setOnClickListener { it.haptic(); onAskClaudeApp() }
        }
        topBar.addView(claudeBtn, LinearLayout.LayoutParams(
            ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT
        ).apply { marginStart = dp(6) })

        val suggestBtn = TextView(this).apply {
            text = "✨ Suggest"
            setTextColor(Color.WHITE)
            setTypeface(typeface, Typeface.BOLD)
            textSize = 15f
            gravity = Gravity.CENTER
            setPadding(dp(14), dp(8), dp(14), dp(8))
            background = rounded(t.accent, 20)
            setOnClickListener { it.haptic(); onSuggest() }
        }
        topBar.addView(suggestBtn, LinearLayout.LayoutParams(
            ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT
        ).apply { marginStart = dp(6) })
        topBar.visibility = if (Prefs.aiBar(this)) View.VISIBLE else View.GONE
        root.addView(topBar)

        // Live "finish my message" strip
        liveScroll = HorizontalScrollView(this).apply {
            isHorizontalScrollBarEnabled = false
            visibility = View.GONE
            setPadding(0, dp(2), 0, dp(4))
        }
        liveRow = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
        liveScroll.addView(liveRow)
        root.addView(liveScroll)

        panel = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            visibility = View.GONE
            setPadding(0, dp(2), 0, dp(4))
        }
        root.addView(panel)

        // Word suggestion strip (like a normal keyboard)
        wordStrip = buildWordStrip()
        root.addView(wordStrip, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(stripH)))

        keysArea = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(0, dp(2), 0, 0)
        }
        root.addView(keysArea)

        renderTones()
        renderKeys()
        updateWords()
        return root
    }

    override fun onStartInputView(info: EditorInfo?, restarting: Boolean) {
        super.onStartInputView(info, restarting)
        vibrateOn = Prefs.vibrate(this)
        soundOn = Prefs.sound(this)
        popupOn = Prefs.keyPopup(this)
        wordsOn = Prefs.wordSuggest(this)
        wordsAllowed = suggestionsAllowed(info)
        WordPredictor.load(this)
        if (Prefs.screenshotClips(this)) screenshots?.start() else screenshots?.stop()
        captureClipboard(false)

        // Theme or layout changed in settings: rebuild the keyboard.
        if (::keysArea.isInitialized && styleKey() != builtStyle) setInputView(onCreateInputView())

        if (!restarting) {
            symbols = false
            symbolsPage2 = false
            emojiMode = false
            clipMode = false
            hintMode = false
            hintText.setLength(0)
            hidePanel()
            clearLive()
            if (::hintBtn.isInitialized) updateHintButton()
            if (::keysArea.isInitialized) renderKeys()
        }
        if (::toneRow.isInitialized) renderTones()
        if (::topBar.isInitialized) {
            topBar.visibility = if (Prefs.aiBar(this)) View.VISIBLE else View.GONE
            styleAiToggle()
        }
        autoShift()
        updateWords()
        if (awaitingClaude && ::panel.isInitialized) showPasteFromClaude()
    }

    override fun onFinishInputView(finishingInput: Boolean) {
        super.onFinishInputView(finishingInput)
        handler.removeCallbacks(hidePopup)
        popup?.dismiss()
        WordPredictor.save()
    }

    private fun suggestionsAllowed(info: EditorInfo?): Boolean {
        val type = info?.inputType ?: return true
        val cls = type and InputType.TYPE_MASK_CLASS
        if (cls != InputType.TYPE_CLASS_TEXT) return false
        val variation = type and InputType.TYPE_MASK_VARIATION
        if (variation == InputType.TYPE_TEXT_VARIATION_PASSWORD ||
            variation == InputType.TYPE_TEXT_VARIATION_VISIBLE_PASSWORD ||
            variation == InputType.TYPE_TEXT_VARIATION_WEB_PASSWORD ||
            variation == InputType.TYPE_TEXT_VARIATION_EMAIL_ADDRESS ||
            variation == InputType.TYPE_TEXT_VARIATION_WEB_EMAIL_ADDRESS ||
            variation == InputType.TYPE_TEXT_VARIATION_URI
        ) return false
        return true
    }

    // ---------- Tones ----------

    private fun renderTones() {
        toneRow.removeAllViews()
        val current = Prefs.tone(this)
        for (tone in Prefs.TONES) {
            val selected = tone == current
            val chip = TextView(this).apply {
                text = tone
                textSize = 13f
                setTextColor(if (selected) Color.WHITE else t.subText)
                setPadding(dp(12), dp(6), dp(12), dp(6))
                background = if (selected) rounded(t.chipSelected, 16) else rounded(t.keySpecial, 16)
                setOnClickListener {
                    it.haptic()
                    Prefs.setTone(this@FlirtKeyboardService, tone)
                    renderTones()
                }
            }
            toneRow.addView(chip, LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT
            ).apply { marginEnd = dp(6) })
        }
    }

    // ---------- Suggestions ----------

    private fun currentDraft(): Pair<String, String> {
        val ic = currentInputConnection ?: return "" to ""
        val before = ic.getTextBeforeCursor(2000, 0)?.toString().orEmpty()
        val after = ic.getTextAfterCursor(2000, 0)?.toString().orEmpty()
        return before to after
    }

    /** Reads the chat and draft; shows a message and returns null if there's nothing to work with. */
    private fun gatherContext(): Triple<ChatSnapshot?, String, ChatReaderService?>? {
        val (before, after) = currentDraft()
        val draft = before + after
        val reader = ChatReaderService.instance
        val chat = try { reader?.readChat() } catch (_: Exception) { null }
        if (chat == null && draft.isBlank()) {
            val msg = if (reader == null)
                "Chat reading is off. Open the FlirtKey app and turn on \"Chat reading\" (turn it off and on again if it already shows on), or type a draft first."
            else
                "I couldn't see a WhatsApp chat. Open a chat with some messages on screen, or type a draft and try again."
            showStatus(msg, null)
            return null
        }
        return Triple(chat, draft, reader)
    }

    private fun onSuggest() {
        val (chat, draft, reader) = gatherContext() ?: return
        val tone = Prefs.tone(this)
        val engine = AiClient.engineName(this)
        val note = when {
            chat != null -> "Reading ${chat.lines.size} messages${chat.contact?.let { " with $it" } ?: ""}… ($tone · $engine)"
            reader == null -> "Working from your draft only (chat reading is off)… ($tone · $engine)"
            else -> "No chat found, working from your draft… ($tone · $engine)"
        }
        showStatus(note, null)

        val id = ++requestId
        AiClient.suggest(this, chat, draft, tone, hintText.toString()) { result ->
            if (id != requestId || !::panel.isInitialized) return@suggest
            result.onSuccess { showSuggestions(it, tone) }
                .onFailure { showStatus(it.message ?: "Something went wrong.", "Retry") }
        }
    }

    // ---------- Claude app (uses the user's Claude subscription) ----------

    private var awaitingClaude = false
    private var lastClaudePrompt = ""

    private fun onAskClaudeApp() {
        val (chat, draft, _) = gatherContext() ?: return
        val tone = Prefs.tone(this)
        val prompt = AiClient.claudeAppPrompt(this, chat, draft, tone, hintText.toString())
        lastClaudePrompt = prompt

        // Always keep a copy on the clipboard in case the app doesn't accept shared text.
        val cm = getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
        cm.setPrimaryClip(ClipData.newPlainText(LABEL_REQUEST, prompt))

        val share = Intent(Intent.ACTION_SEND).apply {
            type = "text/plain"
            putExtra(Intent.EXTRA_TEXT, prompt)
            setPackage(Prefs.CLAUDE_APP_PACKAGE)
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        val opened = try {
            startActivity(share); true
        } catch (_: Exception) {
            val launch = packageManager.getLaunchIntentForPackage(Prefs.CLAUDE_APP_PACKAGE)
            if (launch != null) {
                launch.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                try { startActivity(launch); true } catch (_: Exception) { false }
            } else false
        }

        if (opened) {
            awaitingClaude = true
            showStatus("Opened Claude. If the request isn't filled in, paste it (it's copied). Copy the reply you like, come back here and tap Paste.", null)
        } else {
            showStatus("Couldn't find the Claude app. Your request is copied: open Claude, paste it, copy a reply, then come back.", null)
            awaitingClaude = true
        }
    }

    private fun showPasteFromClaude() {
        panel.removeAllViews()
        panel.visibility = View.VISIBLE
        val row = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }
        row.addView(TextView(this).apply {
            text = "Back from Claude? Copy a reply there, then tap Paste."
            setTextColor(t.subText)
            textSize = 13f
            setPadding(dp(6), dp(6), dp(6), dp(6))
        }, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
        row.addView(smallButton("📋 Paste") { pasteFromClipboard() })
        row.addView(smallButton("✕") { awaitingClaude = false; hidePanel() })
        panel.addView(row)
    }

    private fun pasteFromClipboard() {
        val cm = getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
        val text = cm.primaryClip?.takeIf { it.itemCount > 0 }
            ?.getItemAt(0)?.coerceToText(this)?.toString()?.trim().orEmpty()
        when {
            text.isEmpty() -> showStatus("Clipboard is empty. In Claude, long-press a reply and tap Copy.", null)
            text == lastClaudePrompt.trim() -> showStatus("That's still the request. In Claude, long-press the reply you like and tap Copy, then come back.", null)
            else -> {
                awaitingClaude = false
                useSuggestion(text.trim('"'))
            }
        }
    }

    private fun showStatus(msg: String, action: String?) {
        panel.removeAllViews()
        panel.visibility = View.VISIBLE
        val row = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }
        row.addView(TextView(this).apply {
            text = msg
            setTextColor(t.subText)
            textSize = 13f
            setPadding(dp(6), dp(6), dp(6), dp(6))
        }, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
        if (action != null) {
            row.addView(smallButton(action) { onSuggest() })
        }
        row.addView(smallButton("✕") { hidePanel() })
        panel.addView(row)
    }

    private fun showSuggestions(options: List<String>, tone: String) {
        panel.removeAllViews()
        panel.visibility = View.VISIBLE
        val header = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }
        header.addView(TextView(this).apply {
            text = if (hintText.isBlank()) "$tone ideas · tap one to use it" else "$tone · hint: $hintText"
            setTextColor(t.subText)
            textSize = 12f
            setPadding(dp(6), 0, 0, 0)
        }, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
        header.addView(smallButton("↻") { onSuggest() })
        header.addView(smallButton("✕") { hidePanel() })
        panel.addView(header)

        for (opt in options) {
            val tv = TextView(this).apply {
                text = opt
                setTextColor(t.text)
                textSize = 15f
                maxLines = 4
                ellipsize = TextUtils.TruncateAt.END
                setPadding(dp(12), dp(9), dp(12), dp(9))
                background = rounded(t.card, 12)
                setOnClickListener { it.haptic(); useSuggestion(opt) }
            }
            panel.addView(tv, LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT
            ).apply { topMargin = dp(5) })
        }
    }

    private fun useSuggestion(text: String) {
        val ic = currentInputConnection ?: return
        val (before, after) = currentDraft()
        ic.beginBatchEdit()
        ic.deleteSurroundingText(before.length, after.length)
        ic.commitText(text, 1)
        ic.endBatchEdit()
        hidePanel()
        clearLive()
    }

    private fun hidePanel() {
        requestId++
        if (::panel.isInitialized) {
            panel.removeAllViews()
            panel.visibility = View.GONE
        }
    }

    // ---------- Word suggestions ----------

    private fun buildWordStrip(): LinearLayout {
        val strip = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }
        aiToggle = TextView(this).apply {
            text = "✨"
            textSize = 17f
            gravity = Gravity.CENTER
            setOnClickListener {
                it.haptic()
                val show = !Prefs.aiBar(this@FlirtKeyboardService)
                Prefs.setAiBar(this@FlirtKeyboardService, show)
                topBar.visibility = if (show) View.VISIBLE else View.GONE
                styleAiToggle()
            }
        }
        strip.addView(aiToggle, LinearLayout.LayoutParams(dp(44), dp(34)).apply { marginEnd = dp(2) })
        styleAiToggle()

        for (i in 0 until 3) {
            if (i > 0) strip.addView(View(this).apply { setBackgroundColor(t.divider) },
                LinearLayout.LayoutParams(dp(1), dp(20)))
            val slot = TextView(this).apply {
                textSize = 16f
                setTextColor(t.text)
                gravity = Gravity.CENTER
                maxLines = 1
                ellipsize = TextUtils.TruncateAt.END
                setPadding(dp(4), 0, dp(4), 0)
                background = pressable(Color.TRANSPARENT, 8)
                setOnClickListener {
                    val action = slotActions[i] ?: return@setOnClickListener
                    keyFeedback(AudioManager.FX_KEYPRESS_STANDARD)
                    action()
                }
            }
            wordSlots[i] = slot
            strip.addView(slot, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.MATCH_PARENT, 1f))
        }

        clipBtn = TextView(this).apply {
            text = "📋"
            textSize = 17f
            gravity = Gravity.CENTER
            background = pressable(Color.TRANSPARENT, 17)
            setOnClickListener { it.haptic(); openClipboard() }
        }
        strip.addView(clipBtn, LinearLayout.LayoutParams(dp(44), dp(34)).apply { marginStart = dp(2) })
        return strip
    }

    private fun styleAiToggle() {
        if (!::aiToggle.isInitialized) return
        val on = Prefs.aiBar(this)
        aiToggle.background = rounded(if (on) t.chipSelected else t.keySpecial, 17)
        aiToggle.alpha = if (on) 1f else 0.8f
    }

    private fun isWordChar(ch: Char) = ch.isLetter() || ch == '\''

    /** Splits text before the cursor into (previous word or null, word being typed). */
    private fun splitWords(before: CharSequence): Pair<String?, String> {
        var i = before.length
        while (i > 0 && isWordChar(before[i - 1])) i--
        val cur = before.subSequence(i, before.length).toString()
        var j = i
        while (j > 0 && before[j - 1] == ' ') j--
        if (j == i && i > 0) return null to cur // no space before (e.g. "@word")
        var k = j
        while (k > 0 && isWordChar(before[k - 1])) k--
        val prev = if (k < j) before.subSequence(k, j).toString() else null
        return prev to cur
    }

    private fun textBeforeCursor(): CharSequence =
        if (hintMode) hintText else currentInputConnection?.getTextBeforeCursor(64, 0) ?: ""

    private fun updateWords() {
        if (!::wordStrip.isInitialized) return
        if (overlay) { wordStrip.visibility = View.GONE; return }
        wordStrip.visibility = View.VISIBLE
        var list: List<String> = emptyList()
        var cur = ""
        if (wordsOn && (wordsAllowed || hintMode) && !symbols) {
            val split = splitWords(textBeforeCursor())
            cur = split.second
            list = WordPredictor.suggest(split.first, cur, 3)
            if (cur.isEmpty() && shift != Shift.OFF) list = list.map { w -> w.replaceFirstChar { it.uppercase() } }
        }
        // Something just copied: offer it in the middle, like Gboard.
        val fresh = freshClip?.takeIf {
            !hintMode && cur.isEmpty() && System.currentTimeMillis() - freshClipTime < 90_000
        }
        // Best word in the middle, like most keyboards.
        val order = listOf(1, 0, 2)
        for (s in 0 until 3) {
            val slot = wordSlots[s] ?: continue
            if (s == 1 && fresh != null) {
                slot.text = if (fresh.isImage) "🖼 Paste screenshot" else "📋 " + fresh.text.replace('\n', ' ').trim()
                slot.setTypeface(null, Typeface.BOLD)
                slot.background = rounded(t.keySpecial, 10)
                slotActions[s] = { freshClip = null; pasteClip(fresh) }
                slot.isClickable = true
                continue
            }
            slot.background = pressable(Color.TRANSPARENT, 8)
            val w = list.getOrNull(order[s]).orEmpty()
            slot.text = w
            slot.setTypeface(null, if (s == 1) Typeface.BOLD else Typeface.NORMAL)
            slotActions[s] = if (w.isNotEmpty()) ({ pickWord(w) }) else null
            slot.isClickable = w.isNotEmpty()
        }
    }

    private fun pickWord(w: String) {
        if (hintMode) {
            val (_, cur) = splitWords(hintText)
            hintText.setLength(hintText.length - cur.length)
            if (hintText.isNotEmpty() && !hintText.last().isWhitespace()) hintText.append(' ')
            hintText.append(w).append(' ')
            showHintPanel()
            updateWords()
            return
        }
        val ic = currentInputConnection ?: return
        val before = ic.getTextBeforeCursor(64, 0) ?: ""
        val (prev, cur) = splitWords(before)
        ic.beginBatchEdit()
        if (cur.isNotEmpty()) ic.deleteSurroundingText(cur.length, 0)
        else if (before.isNotEmpty() && !before.last().isWhitespace()) ic.commitText(" ", 1)
        ic.commitText("$w ", 1)
        ic.endBatchEdit()
        WordPredictor.learn(prev, w)
        autoShift()
        scheduleLive()
        updateWords()
    }

    // ---------- Keyboard ----------

    private fun renderKeys() {
        keysArea.removeAllViews()
        if (emojiMode) { renderEmoji(); return }
        if (clipMode) { renderClipboard(); return }
        val rows = when {
            !symbols -> letterRows
            symbolsPage2 -> symbolRows2
            else -> symbolRows
        }

        if (!symbols && Prefs.numberRow(this)) keysArea.addView(charRow(numbers, 0f, numRowH))

        keysArea.addView(charRow(rows[0], 0f, rowH, longPressDigits = !symbols))
        keysArea.addView(charRow(rows[1], if (symbols) 0f else 0.5f, rowH))

        // Row 3: shift (or symbol page) + keys + backspace
        val r3 = newRow()
        if (symbols) {
            r3.addView(specialKey(if (symbolsPage2) "?123" else "=\\<", 1.5f) {
                symbolsPage2 = !symbolsPage2; renderKeys()
            })
        } else {
            val label = when (shift) { Shift.OFF -> "⇧"; Shift.ONCE -> "⬆"; Shift.LOCK -> "⇪" }
            r3.addView(specialKey(label, 1.5f, bgColor = if (shift == Shift.LOCK) t.chipSelected else t.keySpecial) {
                shift = when (shift) { Shift.OFF -> Shift.ONCE; Shift.ONCE -> Shift.LOCK; Shift.LOCK -> Shift.OFF }
                renderKeys()
                updateWords()
            })
        }
        for (ch in rows[2]) r3.addView(charKey(ch.toString(), 1f))
        r3.addView(backspaceKey(1.5f))
        keysArea.addView(r3)

        // Row 4: mode, comma, emoji, switch keyboard, space, period, enter
        val r4 = newRow()
        r4.addView(specialKey(if (symbols) "ABC" else "?123", 1.3f) {
            symbols = !symbols; symbolsPage2 = false; renderKeys(); updateWords()
        })
        r4.addView(charKey(",", 1f, special = true))
        r4.addView(specialKey("😊", 1f) { openEmoji() })
        r4.addView(specialKey("🌐", 1f, onLong = { showPicker() }) { switchKeyboard() })
        r4.addView(spaceKey(3.4f))
        r4.addView(charKey(".", 1f, special = true))
        r4.addView(specialKey("⏎", 1.4f, bgColor = t.enter, textColor = Color.WHITE,
            fx = AudioManager.FX_KEYPRESS_RETURN) { enter() })
        keysArea.addView(r4)
    }

    private fun newRow() = LinearLayout(this).apply {
        orientation = LinearLayout.HORIZONTAL
        gravity = Gravity.CENTER
    }

    private fun charRow(chars: String, sidePad: Float, height: Int, longPressDigits: Boolean = false): LinearLayout {
        val row = newRow()
        if (sidePad > 0) row.addView(View(this), LinearLayout.LayoutParams(0, dp(height), sidePad))
        chars.forEachIndexed { i, ch ->
            val digit = if (longPressDigits && i < numbers.length) numbers[i].toString() else null
            row.addView(charKey(ch.toString(), 1f, height = height, longPress = digit))
        }
        if (sidePad > 0) row.addView(View(this), LinearLayout.LayoutParams(0, dp(height), sidePad))
        return row
    }

    private fun keyView(label: String, weight: Float, bgColor: Int, height: Int = rowH, textColor: Int = t.text): TextView =
        TextView(this).apply {
            text = label
            setTextColor(textColor)
            textSize = if (label.length > 1 && !isEmoji(label)) 14f else if (height < rowH) 18f else 22f
            gravity = Gravity.CENTER
            background = pressable(bgColor, 7)
            layoutParams = LinearLayout.LayoutParams(0, dp(height), weight).apply {
                setMargins(dp(3), dp(3), dp(3), dp(3))
            }
        }

    private fun isEmoji(s: String) = s.codePointAt(0) > 0x2100

    /** Vibration, click sound and the letter bubble when a key is touched. */
    @SuppressLint("ClickableViewAccessibility")
    private fun onPress(v: View, bubble: String?, fx: Int) {
        v.setOnTouchListener { view, ev ->
            when (ev.actionMasked) {
                MotionEvent.ACTION_DOWN -> {
                    keyFeedback(fx)
                    if (bubble != null) showKeyPopup(view, bubble)
                }
                MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> hideKeyPopupSoon()
            }
            false // let the normal click happen too
        }
    }

    private fun charKey(
        ch: String, weight: Float, height: Int = rowH, special: Boolean = false, longPress: String? = null
    ): TextView {
        val shown = if (!symbols && shift != Shift.OFF) ch.uppercase() else ch
        return keyView(shown, weight, if (special) t.keySpecial else t.key, height).apply {
            onPress(this, shown, AudioManager.FX_KEYPRESS_STANDARD)
            setOnClickListener {
                commit(shown)
                if (shift == Shift.ONCE && !symbols) { shift = Shift.OFF; renderKeys(); updateWords() }
            }
            if (longPress != null) setOnLongClickListener { v ->
                keyFeedback(AudioManager.FX_KEYPRESS_STANDARD)
                showKeyPopup(v, longPress)
                hideKeyPopupSoon(250)
                commit(longPress)
                true
            }
        }
    }

    private fun spaceKey(weight: Float): TextView = keyView("", weight, t.key).apply {
        onPress(this, null, AudioManager.FX_KEYPRESS_SPACEBAR)
        setOnClickListener { commit(" ") }
        setOnLongClickListener { showPicker(); true }
    }

    private fun specialKey(
        label: String,
        weight: Float,
        bgColor: Int = t.keySpecial,
        textColor: Int = t.text,
        fx: Int = AudioManager.FX_KEYPRESS_STANDARD,
        onLong: (() -> Unit)? = null,
        onClick: () -> Unit
    ): TextView = keyView(label, weight, bgColor, textColor = textColor).apply {
        onPress(this, null, fx)
        setOnClickListener { onClick() }
        if (onLong != null) setOnLongClickListener { onLong(); true }
    }

    @SuppressLint("ClickableViewAccessibility")
    private fun backspaceKey(weight: Float, height: Int = rowH): TextView {
        val key = keyView("⌫", weight, t.keySpecial, height)
        val repeat = object : Runnable {
            override fun run() {
                deleteOne()
                handler.postDelayed(this, 60)
            }
        }
        key.setOnTouchListener { v, ev ->
            when (ev.actionMasked) {
                MotionEvent.ACTION_DOWN -> {
                    v.isPressed = true
                    keyFeedback(AudioManager.FX_KEYPRESS_DELETE)
                    deleteOne()
                    handler.postDelayed(repeat, 400)
                }
                MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> {
                    v.isPressed = false
                    handler.removeCallbacks(repeat)
                    autoShift()
                }
            }
            true
        }
        return key
    }

    private fun deleteOne() {
        if (hintMode) {
            if (hintText.isNotEmpty()) {
                val cut = Character.offsetByCodePoints(hintText, hintText.length, -1)
                hintText.setLength(cut)
            }
            showHintPanel()
            updateWords()
            return
        }
        sendDownUpKeyEvents(KeyEvent.KEYCODE_DEL)
        scheduleLive()
    }

    private fun commit(s: String) {
        if (hintMode) {
            hintText.append(s)
            showHintPanel()
            updateWords()
            return
        }
        val ic = currentInputConnection
        // A space or punctuation ends a word: remember it for suggestions.
        if (ic != null && wordsAllowed && s.isNotEmpty() && !isWordChar(s[0])) {
            val (prev, cur) = splitWords(ic.getTextBeforeCursor(64, 0) ?: "")
            if (cur.isNotEmpty()) WordPredictor.learn(prev, cur)
        }
        ic?.commitText(s, 1)
        if (s == " " || s == ".") autoShift()
        scheduleLive()
    }

    // ---------- Emoji ----------

    private fun openEmoji() {
        clipMode = false
        emojiMode = true
        emojiCat = if (Prefs.recentEmojis(this).isNotEmpty()) -1 else 0
        renderKeys()
        updateWords()
    }

    private fun closeEmoji() {
        emojiMode = false
        renderKeys()
        autoShift()
        updateWords()
    }

    private fun renderEmoji() {
        val numRow = Prefs.numberRow(this)
        // Same total height as the letters (the word strip is hidden here).
        val lettersH = 4 * (rowH + 6) + (if (numRow) numRowH + 6 else 0) + stripH
        val tabsH = 40
        val bottomH = rowH + 6
        val gridH = lettersH - tabsH - bottomH

        // Category tabs
        val tabs = newRow()
        val icons = listOf("🕘") + Emojis.CATEGORIES.map { it.icon }
        icons.forEachIndexed { idx, icon ->
            val cat = idx - 1
            tabs.addView(TextView(this).apply {
                text = icon
                textSize = 18f
                gravity = Gravity.CENTER
                background = if (cat == emojiCat) rounded(t.keySpecial, 10) else null
                alpha = if (cat == emojiCat) 1f else 0.6f
                setOnClickListener { it.haptic(); emojiCat = cat; renderKeys() }
            }, LinearLayout.LayoutParams(0, dp(tabsH - 6), 1f).apply { setMargins(dp(1), dp(2), dp(1), dp(4)) })
        }
        keysArea.addView(tabs)

        // Emoji grid
        val list = if (emojiCat < 0) Prefs.recentEmojis(this) else Emojis.CATEGORIES[emojiCat].emojis
        val grid = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        if (list.isEmpty()) {
            grid.addView(TextView(this).apply {
                text = "Emojis you use will show here."
                setTextColor(t.subText)
                textSize = 14f
                gravity = Gravity.CENTER
                setPadding(0, dp(30), 0, 0)
            })
        }
        val perRow = 8
        list.chunked(perRow).forEach { chunk ->
            val row = newRow()
            for (e in chunk) {
                row.addView(TextView(this).apply {
                    text = e
                    textSize = 26f
                    gravity = Gravity.CENTER
                    background = pressable(Color.TRANSPARENT, 8)
                    onPress(this, null, AudioManager.FX_KEYPRESS_STANDARD)
                    setOnClickListener {
                        Prefs.addRecentEmoji(this@FlirtKeyboardService, e)
                        commit(e)
                    }
                }, LinearLayout.LayoutParams(0, dp(44), 1f))
            }
            repeat(perRow - chunk.size) { row.addView(View(this), LinearLayout.LayoutParams(0, dp(44), 1f)) }
            grid.addView(row)
        }
        val scroll = ScrollView(this).apply {
            isVerticalScrollBarEnabled = false
            addView(grid)
        }
        keysArea.addView(scroll, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(gridH)))

        // Bottom row
        val bottom = newRow()
        bottom.addView(specialKey("ABC", 1.5f) { closeEmoji() })
        bottom.addView(spaceKey(5f))
        bottom.addView(backspaceKey(1.5f))
        bottom.addView(specialKey("⏎", 1.5f, bgColor = t.enter, textColor = Color.WHITE,
            fx = AudioManager.FX_KEYPRESS_RETURN) { enter() })
        keysArea.addView(bottom)
    }

    // ---------- Clipboard ----------

    private fun clipboard() = getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager

    /** Saves newly copied text into the history. [live] = the clipboard just changed. */
    private fun captureClipboard(live: Boolean) {
        if (!Prefs.clipHistory(this)) return
        val clip = try { clipboard().primaryClip } catch (_: Exception) { null } ?: return
        if (clip.itemCount == 0) return
        val desc = clip.description
        val label = desc.label?.toString()
        if (label == LABEL_REQUEST || label == LABEL_SCREENSHOT) return
        if (desc.hasMimeType("image/*")) return
        if (Build.VERSION.SDK_INT >= 33 &&
            desc.extras?.getBoolean(ClipDescription.EXTRA_IS_SENSITIVE) == true) return // passwords etc.
        val text = clip.getItemAt(0).text?.toString()?.trim().orEmpty()
        if (text.isEmpty()) return
        if (ClipHistory.add(this, text)) {
            val stamp = if (live) System.currentTimeMillis() else desc.timestamp
            if (System.currentTimeMillis() - stamp < 90_000) {
                freshClip = ClipHistory.items(this).firstOrNull()
                freshClipTime = stamp
            }
            if (clipMode) renderKeys() else updateWords()
        }
    }

    private fun onScreenshot(fileName: String) {
        if (!Prefs.screenshotClips(this)) return
        ClipHistory.addImage(this, fileName)
        val item = ClipHistory.items(this).firstOrNull { it.image == fileName } ?: return
        copyImageToClipboard(item)
        freshClip = item
        freshClipTime = System.currentTimeMillis()
        if (clipMode && ::keysArea.isInitialized) renderKeys() else updateWords()
    }

    private fun imageMime(item: ClipHistory.Item) =
        if (item.image.orEmpty().endsWith(".jpg")) "image/jpeg" else "image/png"

    /** Puts the screenshot on the phone's clipboard so long-press → Paste works in any app. */
    private fun copyImageToClipboard(item: ClipHistory.Item) {
        val name = item.image ?: return
        val uri = ClipFileProvider.uriFor(this, name)
        try {
            val clip = ClipData(LABEL_SCREENSHOT, arrayOf(imageMime(item)), ClipData.Item(uri))
            clipboard().setPrimaryClip(clip)
        } catch (_: Exception) {}
    }

    private fun pasteClip(item: ClipHistory.Item) {
        if (item.isImage) { pasteImage(item); return }
        if (hintMode) {
            hintText.append(item.text)
            showHintPanel()
            updateWords()
            return
        }
        currentInputConnection?.commitText(item.text, 1)
        if (clipMode) closeClipboard()
        scheduleLive()
        updateWords()
    }

    /** Sends the screenshot straight into the app (WhatsApp etc.) if it accepts pictures from keyboards. */
    private fun pasteImage(item: ClipHistory.Item) {
        val name = item.image ?: return
        val ic = currentInputConnection
        val mime = imageMime(item)
        val accepted = currentInputEditorInfo?.contentMimeTypes
            ?.any { ClipDescription.compareMimeTypes(mime, it) } == true
        if (ic != null && accepted && !hintMode) {
            val uri = ClipFileProvider.uriFor(this, name)
            val info = InputContentInfo(uri, ClipDescription("Screenshot", arrayOf(mime)), null)
            val ok = try {
                ic.commitContent(info, InputConnection.INPUT_CONTENT_GRANT_READ_URI_PERMISSION, null)
            } catch (_: Exception) { false }
            if (ok) {
                if (clipMode) closeClipboard()
                return
            }
        }
        // App doesn't take pictures from keyboards: use the normal Paste instead.
        copyImageToClipboard(item)
        if (clipMode) closeClipboard()
        showStatus("This box doesn't take pictures from keyboards. The screenshot is copied: long-press the message box and tap Paste (or use 📎 → Gallery).", null)
    }

    private fun openClipboard() {
        emojiMode = false
        clipMode = true
        renderKeys()
        updateWords()
    }

    private fun closeClipboard() {
        clipMode = false
        renderKeys()
        autoShift()
        updateWords()
    }

    private fun thumbnail(item: ClipHistory.Item): Bitmap? {
        val name = item.image ?: return null
        thumbs[name]?.let { return it }
        val f = ClipHistory.imageFile(this, item) ?: return null
        return try {
            val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            BitmapFactory.decodeFile(f.path, bounds)
            var sample = 1
            while (bounds.outWidth / (sample * 2) >= 240) sample *= 2
            val bmp = BitmapFactory.decodeFile(f.path, BitmapFactory.Options().apply { inSampleSize = sample })
            if (bmp != null) thumbs[name] = bmp
            bmp
        } catch (_: Exception) { null }
    }

    private fun renderClipboard() {
        val numRow = Prefs.numberRow(this)
        val lettersH = 4 * (rowH + 6) + (if (numRow) numRowH + 6 else 0) + stripH
        val headH = 40
        val bottomH = rowH + 6
        val listH = lettersH - headH - bottomH

        // Header
        val head = newRow().apply { setPadding(dp(6), 0, dp(2), 0) }
        head.addView(TextView(this).apply {
            text = "📋 Clipboard"
            setTextColor(t.text)
            textSize = 15f
            setTypeface(null, Typeface.BOLD)
            gravity = Gravity.CENTER_VERTICAL
        }, LinearLayout.LayoutParams(0, dp(headH - 6), 1f))
        if (Prefs.screenshotClips(this) && !ScreenshotWatcher.hasPermission(this)) {
            head.addView(smallButton("🖼 Allow screenshots") { openSettings() })
        }
        head.addView(smallButton("Clear") {
            ClipHistory.clear(this)
            thumbs.clear()
            freshClip = null
            renderKeys()
        })
        keysArea.addView(head, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(headH)))

        // Items, two per row
        val list = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        val items = if (Prefs.clipHistory(this)) ClipHistory.items(this) else emptyList()
        if (items.isEmpty()) {
            list.addView(TextView(this).apply {
                text = when {
                    !Prefs.clipHistory(this@FlirtKeyboardService) ->
                        "Clipboard history is off. Turn it on in the FlirtKey app."
                    else -> "Text you copy and screenshots you take will show here.\nLong-press the message box and tap Paste works too."
                }
                setTextColor(t.subText)
                textSize = 14f
                gravity = Gravity.CENTER
                setPadding(dp(16), dp(28), dp(16), 0)
            })
        }
        items.chunked(2).forEach { pair ->
            val row = newRow().apply { gravity = Gravity.TOP }
            for (item in pair) row.addView(clipCard(item), LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f).apply {
                setMargins(dp(3), dp(3), dp(3), dp(3))
            })
            if (pair.size == 1) row.addView(View(this), LinearLayout.LayoutParams(0, dp(1), 1f))
            list.addView(row)
        }
        val scroll = ScrollView(this).apply {
            isVerticalScrollBarEnabled = false
            addView(list)
        }
        keysArea.addView(scroll, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(listH)))

        // Bottom row
        val bottom = newRow()
        bottom.addView(specialKey("ABC", 1.5f) { closeClipboard() })
        bottom.addView(spaceKey(5f))
        bottom.addView(backspaceKey(1.5f))
        bottom.addView(specialKey("⏎", 1.5f, bgColor = t.enter, textColor = Color.WHITE,
            fx = AudioManager.FX_KEYPRESS_RETURN) { enter() })
        keysArea.addView(bottom)
    }

    private fun clipCard(item: ClipHistory.Item): View {
        val card = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            background = pressable(t.card, 10)
            setPadding(dp(8), dp(6), dp(2), dp(6))
            onPress(this, null, AudioManager.FX_KEYPRESS_STANDARD)
            setOnClickListener { pasteClip(item) }
        }
        val content: View = if (item.isImage) {
            ImageView(this).apply {
                setImageBitmap(thumbnail(item))
                scaleType = ImageView.ScaleType.CENTER_CROP
                isClickable = false
            }
        } else {
            TextView(this).apply {
                text = item.text
                setTextColor(t.text)
                textSize = 13f
                maxLines = 3
                ellipsize = TextUtils.TruncateAt.END
            }
        }
        card.addView(content, LinearLayout.LayoutParams(
            0, if (item.isImage) dp(84) else ViewGroup.LayoutParams.WRAP_CONTENT, 1f
        ))
        val actions = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        actions.addView(TextView(this).apply {
            text = "📌"
            textSize = 13f
            gravity = Gravity.CENTER
            alpha = if (item.pinned) 1f else 0.35f
            setOnClickListener { it.haptic(); ClipHistory.togglePin(this@FlirtKeyboardService, item); renderKeys() }
        }, LinearLayout.LayoutParams(dp(30), dp(28)))
        actions.addView(TextView(this).apply {
            text = "✕"
            textSize = 13f
            setTextColor(t.subText)
            gravity = Gravity.CENTER
            setOnClickListener {
                it.haptic()
                item.image?.let { n -> thumbs.remove(n) }
                if (freshClip?.key == item.key) freshClip = null
                ClipHistory.remove(this@FlirtKeyboardService, item)
                renderKeys()
            }
        }, LinearLayout.LayoutParams(dp(30), dp(28)))
        card.addView(actions)
        return card
    }

    private fun openSettings() {
        try {
            startActivity(Intent(this, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
        } catch (_: Exception) {}
    }

    // ---------- Key feedback ----------

    private fun keyFeedback(fx: Int) {
        if (vibrateOn) vibrate()
        if (soundOn) try { audio?.playSoundEffect(fx, 0.6f) } catch (_: Exception) {}
    }

    private fun vibrate() {
        val v = vibrator ?: return
        try {
            if (!v.hasVibrator()) return
            val amp = if (v.hasAmplitudeControl()) 140 else VibrationEffect.DEFAULT_AMPLITUDE
            v.vibrate(VibrationEffect.createOneShot(18, amp))
        } catch (_: Exception) {}
    }

    private fun showKeyPopup(key: View, label: String) {
        if (!popupOn || key.width == 0) return
        handler.removeCallbacks(hidePopup)
        val tv = popupText ?: TextView(this).apply {
            gravity = Gravity.CENTER
            textSize = 28f
            includeFontPadding = false
            setPadding(0, 0, 0, dp(6))
        }.also { popupText = it }
        tv.text = label
        tv.setTextColor(t.text)
        tv.background = rounded(t.popup, 10).apply { if (t.light) setStroke(dp(1), t.keyShadow) }

        val w = key.width + dp(12)
        val h = key.height + dp(18)
        val loc = IntArray(2)
        key.getLocationInWindow(loc)
        val x = loc[0] - dp(6)
        val y = loc[1] - h + dp(2)

        val pw = popup ?: PopupWindow(tv, w, h, false).apply {
            isTouchable = false
            isClippingEnabled = false
            animationStyle = 0
            elevation = dp(4).toFloat()
        }.also { popup = it }
        try {
            if (pw.isShowing) pw.update(x, y, w, h)
            else {
                pw.width = w
                pw.height = h
                pw.showAtLocation(key, Gravity.NO_GRAVITY, x, y)
            }
        } catch (_: Exception) {}
    }

    private fun hideKeyPopupSoon(delay: Long = 70) {
        handler.removeCallbacks(hidePopup)
        handler.postDelayed(hidePopup, delay)
    }

    // ---------- Hint ----------

    private fun startHint() {
        hintMode = true
        clearLive()
        emojiMode = false
        clipMode = false
        if (shift != Shift.LOCK) shift = Shift.ONCE
        renderKeys()
        updateHintButton()
        showHintPanel()
        updateWords()
    }

    /** Leaves hint mode and goes straight to suggestions using the hint. */
    private fun finishHint() {
        hintMode = false
        updateHintButton()
        autoShift()
        updateWords()
        onSuggest()
    }

    private fun cancelHint() {
        hintMode = false
        hintText.setLength(0)
        updateHintButton()
        hidePanel()
        autoShift()
        updateWords()
    }

    private fun updateHintButton() {
        hintBtn.text = when {
            hintMode -> "✓ Done"
            hintText.isNotBlank() -> "✎ Hint ✓"
            else -> "✎ Hint"
        }
        val active = hintMode || hintText.isNotBlank()
        hintBtn.setTextColor(if (active) Color.WHITE else t.text)
        hintBtn.background = rounded(if (active) t.hintActive else t.keySpecial, 20)
    }

    private fun showHintPanel() {
        panel.removeAllViews()
        panel.visibility = View.VISIBLE
        panel.addView(TextView(this).apply {
            text = "What should the reply say or do? Type it below. It won't go into the chat."
            setTextColor(t.subText)
            textSize = 12f
            setPadding(dp(6), 0, dp(6), dp(4))
        })
        val row = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }
        row.addView(TextView(this).apply {
            text = if (hintText.isEmpty()) "e.g. ask her out for Friday" else "$hintText▏"
            setTextColor(if (hintText.isEmpty()) Color.GRAY else t.text)
            textSize = 15f
            maxLines = 3
            setPadding(dp(12), dp(9), dp(12), dp(9))
            background = rounded(t.card, 12)
        }, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
        row.addView(smallButton("✨ Go") { finishHint() })
        row.addView(smallButton("✕") { cancelHint() })
        panel.addView(row)
    }

    // ---------- Live suggestions while typing ----------

    private fun scheduleLive() {
        handler.removeCallbacks(liveRunnable)
        if (!Prefs.liveSuggest(this) || hintMode) return
        handler.postDelayed(liveRunnable, 1500)
    }

    private fun clearLive() {
        handler.removeCallbacks(liveRunnable)
        liveRequestId++
        lastLiveDraft = ""
        if (::liveRow.isInitialized) {
            liveRow.removeAllViews()
            liveScroll.visibility = View.GONE
        }
    }

    private fun runLiveSuggest() {
        if (hintMode || !::liveRow.isInitialized) return
        val (before, after) = currentDraft()
        val draft = before + after
        if (draft.trim().length < 3) { clearLive(); return }
        if (draft == lastLiveDraft) return
        lastLiveDraft = draft

        val chat = try { ChatReaderService.instance?.readChat() } catch (_: Exception) { null }
        showLive(listOf("…"), draft, loading = true)
        val id = ++liveRequestId
        AiClient.complete(this, chat, draft, Prefs.tone(this), hintText.toString()) { result ->
            if (id != liveRequestId) return@complete
            val nowDraft = currentDraft().let { it.first + it.second }
            if (nowDraft != draft) return@complete // user kept typing
            result.onSuccess { showLive(it, draft, loading = false) }
                .onFailure {
                    val msg = it.message.orEmpty()
                    if (msg.contains("429")) showLive(listOf("⚠ Free limit reached, try later"), draft, loading = true)
                    else clearLive()
                }
        }
    }

    private fun showLive(options: List<String>, draft: String, loading: Boolean) {
        liveRow.removeAllViews()
        liveScroll.visibility = View.VISIBLE
        for (opt in options) {
            // Show only the new part when the option continues the draft.
            val shown = if (!loading && opt.startsWith(draft.trimEnd()) && opt.length > draft.trimEnd().length)
                "…" + opt.substring(draft.trimEnd().length).trimEnd()
            else opt
            val chip = TextView(this).apply {
                text = shown
                setTextColor(if (loading) t.subText else t.text)
                textSize = 14f
                maxLines = 1
                maxWidth = dp(260)
                ellipsize = TextUtils.TruncateAt.END
                setPadding(dp(12), dp(7), dp(12), dp(7))
                background = rounded(t.card, 16)
                if (!loading) setOnClickListener {
                    it.haptic()
                    useSuggestion(opt)
                    clearLive()
                }
            }
            liveRow.addView(chip, LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT
            ).apply { marginEnd = dp(6) })
        }
    }

    override fun onUpdateSelection(
        oldSelStart: Int, oldSelEnd: Int, newSelStart: Int, newSelEnd: Int,
        candidatesStart: Int, candidatesEnd: Int
    ) {
        super.onUpdateSelection(oldSelStart, oldSelEnd, newSelStart, newSelEnd, candidatesStart, candidatesEnd)
        // Message sent / box cleared: drop stale live ideas.
        if (newSelStart == 0 && newSelEnd == 0 && ::liveRow.isInitialized && liveRow.childCount > 0) {
            val (b, a) = currentDraft()
            if ((b + a).isBlank()) clearLive()
        }
        if (newSelStart == 0 && newSelEnd == 0) autoShift()
        if (!hintMode) updateWords()
    }

    private fun enter() {
        if (hintMode) { finishHint(); return }
        val ic = currentInputConnection ?: return
        val ei = currentInputEditorInfo
        val action = (ei?.imeOptions ?: 0) and EditorInfo.IME_MASK_ACTION
        val noEnterAction = ((ei?.imeOptions ?: 0) and EditorInfo.IME_FLAG_NO_ENTER_ACTION) != 0
        val multiLine = ((ei?.inputType ?: 0) and InputType.TYPE_TEXT_FLAG_MULTI_LINE) != 0
        if (!multiLine && !noEnterAction &&
            action != EditorInfo.IME_ACTION_NONE && action != EditorInfo.IME_ACTION_UNSPECIFIED
        ) {
            ic.performEditorAction(action)
        } else {
            commit("\n")
            autoShift()
        }
    }

    private fun autoShift() {
        if (!::keysArea.isInitialized || symbols || overlay || shift == Shift.LOCK || hintMode) return
        val ic = currentInputConnection ?: return
        val ei = currentInputEditorInfo ?: return
        val caps = ic.getCursorCapsMode(ei.inputType) != 0
        val wanted = if (caps) Shift.ONCE else Shift.OFF
        if (wanted != shift) {
            shift = wanted
            renderKeys()
            updateWords()
        }
    }

    private fun switchKeyboard() {
        val switched = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            switchToPreviousInputMethod()
        } else false
        if (!switched) showPicker()
    }

    private fun showPicker() {
        (getSystemService(Context.INPUT_METHOD_SERVICE) as InputMethodManager).showInputMethodPicker()
    }

    // ---------- Helpers ----------

    private fun smallButton(label: String, onClick: () -> Unit) = TextView(this).apply {
        text = label
        setTextColor(t.text)
        textSize = 14f
        gravity = Gravity.CENTER
        setPadding(dp(10), dp(4), dp(10), dp(4))
        background = rounded(t.keySpecial, 12)
        setOnClickListener { it.haptic(); onClick() }
        layoutParams = LinearLayout.LayoutParams(
            ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT
        ).apply { marginStart = dp(4) }
    }

    private fun rounded(color: Int, radiusDp: Int) = GradientDrawable().apply {
        setColor(color)
        cornerRadius = dp(radiusDp).toFloat()
    }

    /** Key background with a pressed state (and a soft bottom edge on classic themes). */
    private fun pressable(color: Int, radiusDp: Int): Drawable {
        val pressedColor = if (color == Color.TRANSPARENT) {
            if (t.light) Color.argb(40, 0, 0, 0) else Color.argb(50, 255, 255, 255)
        } else if (t.light) blend(color, Color.BLACK, 0.12f) else blend(color, Color.WHITE, 0.16f)

        fun face(c: Int): Drawable =
            if (t.keyShadow != 0 && color != Color.TRANSPARENT) {
                LayerDrawable(arrayOf(rounded(t.keyShadow, radiusDp), rounded(c, radiusDp))).apply {
                    setLayerInset(1, 0, 0, 0, dp(1))
                }
            } else rounded(c, radiusDp)

        return StateListDrawable().apply {
            addState(intArrayOf(android.R.attr.state_pressed), face(pressedColor))
            addState(intArrayOf(), face(color))
        }
    }

    private fun blend(a: Int, b: Int, ratio: Float): Int {
        val r = 1 - ratio
        return Color.argb(
            Color.alpha(a),
            (Color.red(a) * r + Color.red(b) * ratio).toInt(),
            (Color.green(a) * r + Color.green(b) * ratio).toInt(),
            (Color.blue(a) * r + Color.blue(b) * ratio).toInt()
        )
    }

    private fun dp(v: Int): Int =
        TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_DIP, v.toFloat(), resources.displayMetrics).toInt()

    private fun View.haptic() {
        if (vibrateOn) vibrate()
    }

    companion object {
        private fun c(hex: String) = Color.parseColor(hex)
        private const val LABEL_REQUEST = "FlirtKey request"
        private const val LABEL_SCREENSHOT = "FlirtKey screenshot"
    }
}
