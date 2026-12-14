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
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Path
import android.graphics.Typeface
import android.graphics.drawable.Drawable
import android.graphics.drawable.GradientDrawable
import android.graphics.drawable.InsetDrawable
import android.graphics.drawable.LayerDrawable
import android.graphics.drawable.StateListDrawable
import android.inputmethodservice.InputMethodService
import android.media.AudioManager
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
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
import kotlin.math.abs
import kotlin.math.hypot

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
    private val themeOcean = KbTheme(
        "ocean", c("#0F2A3D"), c("#1D4258"), c("#163447"), c("#0A1E2C"), c("#E6F4F1"), c("#9EC9D3"),
        c("#1FB5A8"), c("#1FB5A8"), c("#138F85"), c("#1D4258"), c("#138F85"), c("#2A5670"), c("#1D4258"), false
    )
    private val themeForest = KbTheme(
        "forest", c("#14231A"), c("#24392A"), c("#1B2E21"), c("#0D1811"), c("#E5F2E8"), c("#A3C2AB"),
        c("#3FA35B"), c("#3FA35B"), c("#2E7D46"), c("#24392A"), c("#2E7D46"), c("#335240"), c("#24392A"), false
    )
    private val themeSunset = KbTheme(
        "sunset", c("#2B1838"), c("#46285A"), c("#362047"), c("#1E1028"), c("#FFECE0"), c("#E0B7C8"),
        c("#FF7A45"), c("#FF7A45"), c("#D9542B"), c("#46285A"), c("#D9542B"), c("#5A3570"), c("#46285A"), false
    )
    private val themeRose = KbTheme(
        "rose", c("#F8E1E7"), Color.WHITE, c("#EFC3CF"), c("#D9A8B5"), c("#4A2230"), c("#8A5465"),
        c("#D63A6A"), c("#D63A6A"), c("#D63A6A"), Color.WHITE, c("#D63A6A"), Color.WHITE, c("#E6B9C6"), true
    )
    private val themeMidnight = KbTheme(
        "midnight", Color.BLACK, c("#1A1A1A"), c("#111111"), 0, Color.WHITE, c("#A0A0A0"),
        c("#7C4DFF"), c("#7C4DFF"), c("#5E35B1"), c("#1A1A1A"), c("#5E35B1"), c("#2A2A2A"), c("#222222"), false
    )
    private val themePhoto = KbTheme(
        "photo", Color.BLACK, c("#55FFFFFF"), c("#33FFFFFF"), 0, Color.WHITE, c("#E0E0E0"),
        c("#E91E63"), c("#E91E63"), c("#C2185B"), c("#66000000"), c("#3D5A80"), c("#333333"), c("#40FFFFFF"), false
    )
    private var t = themeFlirt

    private lateinit var topBar: LinearLayout
    private lateinit var toneRow: LinearLayout
    private lateinit var panel: LinearLayout
    private lateinit var keysArea: KeysLayout
    private lateinit var sideLeft: LinearLayout
    private lateinit var sideRight: LinearLayout

    private lateinit var liveScroll: HorizontalScrollView
    private lateinit var liveRow: LinearLayout
    private lateinit var hintBtn: TextView

    private lateinit var wordStrip: LinearLayout
    private lateinit var toolsBtn: TextView
    private val wordSlots = arrayOfNulls<TextView>(3)
    private val slotActions = arrayOfNulls<(() -> Unit)>(3)
    private lateinit var clipBtn: TextView

    private var shift = Shift.OFF
    private var symbols = false
    private var symbolsPage2 = false
    private var emojiMode = false
    private var clipMode = false
    private var toolsMode = false
    private var editMode = false
    /** A panel (emoji, clipboard, toolbar, editing) is showing in place of the letters. */
    private val panelOpen: Boolean get() = emojiMode || clipMode || toolsMode || editMode
    private var emojiCat = 0 // -1 = recent
    private var requestId = 0

    // Hint ("what should the reply be about?") typed on this keyboard
    private var hintMode = false
    private val hintText = StringBuilder()

    // Live suggestions while typing
    private var liveRequestId = 0
    private var lastLiveDraft = ""
    private val liveRunnable = Runnable { runLiveSuggest() }
    private val mainHandler = Handler(Looper.getMainLooper())

    // Feel settings (read when the keyboard opens)
    private var vibrateOn = true
    private var soundOn = true
    private var popupOn = true
    private var wordsOn = true
    private var wordsAllowed = true // false in password / number fields
    private var autocorrectOn = true
    private var quickPeriodOn = true
    private var emojiPredictOn = true
    private var hintsOn = true
    private var trailOn = true
    private var incognito = false
    private var typingMode = Prefs.TYPING_SWIPE
    private var longPressMs = 350L
    private var soundVolume = 0.5f
    private var vibrateStrength = 50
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

    private var letterRows = KeyLayouts.rows("qwerty")
    private val symbolRows = listOf("1234567890", "@#₦&_-+()/", "*\"':;!?")
    private val symbolRows2 = listOf("~`|•√π÷×¶∆", "£€$¢^°={}\\", "%©®™✓[]<>")
    private val numbers = "1234567890"

    private var rowH = 46      // key height (dp)
    private var numRowH = 40   // number row key height (dp)
    private val stripH = 40    // word suggestion strip height (dp)

    // Typing state
    private data class Correction(val original: String, val fixed: String, val sep: String)
    private var lastCorrection: Correction? = null
    private var autoSpace = false          // a space we added after a suggestion or swipe
    private var lastSpaceTime = 0L
    private data class SwipeResult(var committed: String, var word: String, val words: List<String>)
    private var lastSwipe: SwipeResult? = null
    private val letterKeys = ArrayList<Pair<Char, View>>()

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
        Stats.save(this)
        try { clipboard().removePrimaryClipChangedListener(clipListener) } catch (_: Exception) {}
        screenshots?.stop()
        super.onDestroy()
    }

    private fun resolveTheme(): KbTheme = when (Prefs.theme(this)) {
        Prefs.THEME_FLIRT -> themeFlirt
        Prefs.THEME_LIGHT -> themeLight
        Prefs.THEME_DARK -> themeDark
        Prefs.THEME_OCEAN -> themeOcean
        Prefs.THEME_FOREST -> themeForest
        Prefs.THEME_SUNSET -> themeSunset
        Prefs.THEME_ROSE -> themeRose
        Prefs.THEME_MIDNIGHT -> themeMidnight
        Prefs.THEME_PHOTO -> if (Prefs.photoFile(this).exists()) themePhoto else themeDark
        else -> {
            val night = (resources.configuration.uiMode and Configuration.UI_MODE_NIGHT_MASK) ==
                Configuration.UI_MODE_NIGHT_YES
            if (night) themeDark else themeLight
        }
    }

    private fun styleKey() = listOf(
        resolveTheme().name, Prefs.numberRow(this), Prefs.layout(this), Prefs.keyHeight(this),
        Prefs.oneHanded(this), Prefs.keyHints(this), Prefs.photoFile(this).lastModified()
    ).joinToString("|")

    override fun onCreateInputView(): View {
        t = resolveTheme()
        builtStyle = styleKey()
        letterRows = KeyLayouts.rows(Prefs.layout(this))
        rowH = Prefs.keyHeight(this).coerceIn(36, 64)
        numRowH = rowH - 6
        hintsOn = Prefs.keyHints(this)
        popup?.dismiss()
        popup = null
        popupText = null
        altPopup?.dismiss()
        altPopup = null

        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(4), dp(4), dp(4), dp(6))
        }
        if (t === themePhoto) {
            val bmp = try { BitmapFactory.decodeFile(Prefs.photoFile(this).path) } catch (_: Exception) { null }
            if (bmp != null) root.background = PhotoDrawable(bmp, Color.argb(120, 0, 0, 0))
            else root.setBackgroundColor(themeDark.bg)
        } else {
            root.setBackgroundColor(t.bg)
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

        // Keys, with a side panel in one-handed mode
        val keysRow = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
        sideLeft = oneHandedSide()
        sideRight = oneHandedSide()
        keysArea = KeysLayout()
        val oneHanded = Prefs.oneHanded(this)
        sideLeft.visibility = if (oneHanded == "right") View.VISIBLE else View.GONE
        sideRight.visibility = if (oneHanded == "left") View.VISIBLE else View.GONE
        keysRow.addView(sideLeft, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.MATCH_PARENT, 0.2f))
        keysRow.addView(keysArea, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
        keysRow.addView(sideRight, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.MATCH_PARENT, 0.2f))
        root.addView(keysRow)

        renderTones()
        renderKeys()
        updateWords()
        return root
    }

    /** The narrow column beside the keys in one-handed mode. */
    private fun oneHandedSide(): LinearLayout = LinearLayout(this).apply {
        orientation = LinearLayout.VERTICAL
        gravity = Gravity.CENTER
        fun btn(label: String, onClick: () -> Unit) = TextView(this@FlirtKeyboardService).apply {
            text = label
            textSize = 22f
            setTextColor(t.text)
            gravity = Gravity.CENTER
            background = pressable(t.keySpecial, 12)
            setOnClickListener { it.haptic(); onClick() }
        }
        addView(btn("⇆") {
            val now = Prefs.oneHanded(this@FlirtKeyboardService)
            Prefs.setOneHanded(this@FlirtKeyboardService, if (now == "right") "left" else "right")
            rebuild()
        }, LinearLayout.LayoutParams(dp(48), dp(56)).apply { bottomMargin = dp(16) })
        addView(btn("⤢") {
            Prefs.setOneHanded(this@FlirtKeyboardService, "off")
            rebuild()
        }, LinearLayout.LayoutParams(dp(48), dp(56)))
    }

    /** Rebuilds the whole keyboard (after a theme, size or layout change). */
    private fun rebuild() {
        setInputView(onCreateInputView())
        readFeel()
        autoShift()
        updateWords()
    }

    private fun readFeel() {
        vibrateOn = Prefs.vibrate(this)
        soundOn = Prefs.sound(this)
        popupOn = Prefs.keyPopup(this)
        wordsOn = Prefs.wordSuggest(this)
        autocorrectOn = Prefs.autocorrect(this)
        quickPeriodOn = Prefs.quickPeriod(this)
        emojiPredictOn = Prefs.emojiPredict(this)
        trailOn = Prefs.swipeTrail(this)
        incognito = Prefs.incognito(this)
        typingMode = Prefs.typingMode(this)
        longPressMs = Prefs.longPressMs(this).coerceIn(150, 1000).toLong()
        soundVolume = Prefs.soundVolume(this).coerceIn(0, 100) / 100f
        vibrateStrength = Prefs.vibrateStrength(this).coerceIn(0, 100)
    }

    override fun onStartInputView(info: EditorInfo?, restarting: Boolean) {
        super.onStartInputView(info, restarting)
        readFeel()
        wordsAllowed = suggestionsAllowed(info)
        WordPredictor.load(this)
        if (Prefs.screenshotClips(this)) screenshots?.start() else screenshots?.stop()
        captureClipboard(false)

        // Theme, size or layout changed in settings: rebuild the keyboard.
        if (::keysArea.isInitialized && styleKey() != builtStyle) setInputView(onCreateInputView())

        if (!restarting) {
            symbols = false
            symbolsPage2 = false
            emojiMode = false
            clipMode = false
            toolsMode = false
            editMode = false
            editSelecting = false
            hintMode = false
            hintText.setLength(0)
            lastSwipe = null
            lastCorrection = null
            autoSpace = false
            hidePanel()
            clearLive()
            if (::hintBtn.isInitialized) updateHintButton()
            if (::keysArea.isInitialized) renderKeys()
        }
        if (::toneRow.isInitialized) renderTones()
        if (::topBar.isInitialized) topBar.visibility = if (Prefs.aiBar(this)) View.VISIBLE else View.GONE
        autoShift()
        updateWords()
        if (awaitingClaude && ::panel.isInitialized) showPasteFromClaude()
    }

    override fun onFinishInputView(finishingInput: Boolean) {
        super.onFinishInputView(finishingInput)
        mainHandler.removeCallbacks(hidePopup)
        popup?.dismiss()
        altPopup?.dismiss()
        WordPredictor.save()
        Stats.save(this)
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
        // SwiftKey-style "+" toolbar button
        toolsBtn = TextView(this).apply {
            textSize = 18f
            gravity = Gravity.CENTER
            setTextColor(t.text)
            setOnClickListener { it.haptic(); showOverlay(if (toolsMode) null else "tools") }
        }
        strip.addView(toolsBtn, LinearLayout.LayoutParams(dp(44), dp(34)).apply { marginEnd = dp(2) })
        styleToolsBtn()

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

    private fun styleToolsBtn() {
        if (!::toolsBtn.isInitialized) return
        toolsBtn.text = when {
            toolsMode -> "✕"
            incognito -> "🕶"
            else -> "＋"
        }
        toolsBtn.background = rounded(if (incognito || toolsMode) t.chipSelected else t.keySpecial, 17)
        toolsBtn.setTextColor(if (incognito || toolsMode) Color.WHITE else t.text)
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

    private fun setSlot(s: Int, text: String, bold: Boolean, action: (() -> Unit)?, highlight: Boolean = false) {
        val slot = wordSlots[s] ?: return
        slot.text = text
        slot.setTypeface(null, if (bold) Typeface.BOLD else Typeface.NORMAL)
        slot.background = if (highlight) rounded(t.keySpecial, 10) else pressable(Color.TRANSPARENT, 8)
        slotActions[s] = if (text.isEmpty()) null else action
        slot.isClickable = slotActions[s] != null
    }

    private fun updateWords() {
        if (!::wordStrip.isInitialized) return
        styleToolsBtn()
        if (panelOpen) { wordStrip.visibility = View.GONE; return }
        wordStrip.visibility = View.VISIBLE
        val before = textBeforeCursor()

        // Just swiped: offer the other likely words.
        val sw = lastSwipe
        if (sw != null && !hintMode) {
            if (before.endsWith(sw.committed)) {
                val others = sw.words.filter { it != sw.word }
                setSlot(0, others.getOrNull(0).orEmpty(), false, { others.getOrNull(0)?.let { replaceSwipe(it) } })
                setSlot(1, sw.word, true, null)
                setSlot(2, others.getOrNull(1).orEmpty(), false, { others.getOrNull(1)?.let { replaceSwipe(it) } })
                return
            }
            lastSwipe = null
        }

        var list: List<String> = emptyList()
        var cur = ""
        var prev: String? = null
        if (wordsOn && (wordsAllowed || hintMode) && !symbols) {
            val split = splitWords(before)
            prev = split.first
            cur = split.second
            list = WordPredictor.suggest(prev, cur, 3)
            if (cur.isEmpty() && shift != Shift.OFF) list = list.map { w -> w.replaceFirstChar { it.uppercase() } }
        }
        // Something just copied: offer it in the middle, like Gboard.
        val fresh = freshClip?.takeIf {
            !hintMode && cur.isEmpty() && System.currentTimeMillis() - freshClipTime < 90_000
        }
        // An emoji for the word, like SwiftKey.
        val emoji = if (emojiPredictOn && wordsOn && wordsAllowed && !hintMode && !symbols)
            Emojis.predict(cur.ifEmpty { if (before.endsWith(" ")) prev.orEmpty() else "" }) else null

        // Best word in the middle, like most keyboards.
        val order = listOf(1, 0, 2)
        for (s in 0 until 3) {
            if (s == 1 && fresh != null) {
                val label = if (fresh.isImage) "🖼 Paste screenshot" else "📋 " + fresh.text.replace('\n', ' ').trim()
                setSlot(s, label, true, { freshClip = null; pasteClip(fresh) }, highlight = true)
                continue
            }
            if (s == 2 && emoji != null) {
                setSlot(s, emoji, false, { insertEmojiFromStrip(emoji) })
                continue
            }
            val w = list.getOrNull(order[s]).orEmpty()
            setSlot(s, w, s == 1, { pickWord(w) })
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
        if (!incognito) WordPredictor.learn(prev, w)
        Stats.add(Stats.PREDICTED)
        Stats.add(Stats.WORDS)
        Stats.add(Stats.SAVED, (w.length + 1 - cur.length).toLong())
        lastSwipe = null
        lastCorrection = null
        autoSpace = true
        autoShift()
        scheduleLive()
        updateWords()
    }

    private fun insertEmojiFromStrip(e: String) {
        val ic = currentInputConnection ?: return
        val before = ic.getTextBeforeCursor(64, 0) ?: ""
        val (prev, cur) = splitWords(before)
        if (cur.isNotEmpty() && !incognito && wordsAllowed) WordPredictor.learn(prev, cur)
        val text = if (before.isNotEmpty() && !before.last().isWhitespace()) " $e " else "$e "
        ic.commitText(text, 1)
        Prefs.addRecentEmoji(this, e)
        Stats.add(Stats.EMOJIS)
        lastSwipe = null
        autoSpace = true
        scheduleLive()
        updateWords()
    }

    // ---------- Keyboard ----------

    private fun keyboardHeightDp(): Int =
        4 * (rowH + 6) + (if (Prefs.numberRow(this)) numRowH + 6 else 0) + stripH

    private fun renderKeys() {
        keysArea.removeAllViews()
        letterKeys.clear()
        shiftKeyView = null
        heldKey = null
        heldDone = true
        dismissAlt()
        when {
            emojiMode -> { renderEmoji(); return }
            clipMode -> { renderClipboard(); return }
            toolsMode -> { renderTools(); return }
            editMode -> { renderEdit(); return }
        }
        val rows = when {
            !symbols -> letterRows
            symbolsPage2 -> symbolRows2
            else -> symbolRows
        }

        if (!symbols && Prefs.numberRow(this)) keysArea.addView(charRow(numbers, 0f, numRowH, -1))

        keysArea.addView(charRow(rows[0], sidePad(rows[0]), rowH, if (symbols) -1 else 0))
        keysArea.addView(charRow(rows[1], sidePad(rows[1]), rowH, if (symbols) -1 else 1))

        // Row 3: shift (or symbol page) + keys + backspace
        val r3 = newRow()
        if (symbols) {
            r3.addView(specialKey(if (symbolsPage2) "?123" else "=\\<", 1.5f) {
                symbolsPage2 = !symbolsPage2; renderKeys()
            })
        } else {
            val shiftKey = specialKey("⇧", 1.5f) {
                shift = when (shift) { Shift.OFF -> Shift.ONCE; Shift.ONCE -> Shift.LOCK; Shift.LOCK -> Shift.OFF }
                refreshShift()
                updateWords()
            }
            shiftKeyView = shiftKey
            r3.addView(shiftKey)
        }
        rows[2].forEachIndexed { i, ch -> r3.addView(letterKey(ch, 2, i, 1f, rowH)) }
        r3.addView(backspaceKey(1.5f))
        keysArea.addView(r3)

        // Row 4: mode, comma, emoji, switch keyboard, space, period, enter
        val r4 = newRow()
        r4.addView(specialKey(if (symbols) "ABC" else "?123", 1.3f) {
            symbols = !symbols; symbolsPage2 = false; renderKeys(); updateWords()
        })
        r4.addView(charKey(",", 1f, special = true, alts = KeyLayouts.COMMA_ALTS))
        r4.addView(specialKey("😊", 1f) { openEmoji() })
        r4.addView(specialKey("🌐", 1f, onLong = { showPicker() }) { switchKeyboard() })
        r4.addView(spaceKey(3.4f))
        r4.addView(charKey(".", 1f, special = true, alts = KeyLayouts.PERIOD_ALTS))
        r4.addView(specialKey("⏎", 1.4f, bgColor = t.enter, textColor = Color.WHITE,
            fx = AudioManager.FX_KEYPRESS_RETURN) { enter() })
        keysArea.addView(r4)
        refreshShift()
    }

    private fun sidePad(row: String) = if (row.length == 9) 0.5f else 0f

    private fun newRow() = LinearLayout(this).apply {
        orientation = LinearLayout.HORIZONTAL
        gravity = Gravity.CENTER
    }

    /** A row of keys. [rowIndex] is 0–2 for letter rows (for hints and accents), -1 otherwise. */
    private fun charRow(chars: String, sidePad: Float, height: Int, rowIndex: Int): LinearLayout {
        val row = newRow()
        val keys = chars.mapIndexed { i, ch ->
            if (rowIndex >= 0) letterKey(ch, rowIndex, i, 1f, height) else charKey(ch.toString(), 1f, height)
        }
        if (sidePad > 0) row.addView(edgeSpacer(keys.first(), sidePad, height))
        keys.forEach { row.addView(it) }
        if (sidePad > 0) row.addView(edgeSpacer(keys.last(), sidePad, height))
        return row
    }

    /** The half-key space at the end of a row: touching it presses the nearest key, so nothing is missed. */
    @SuppressLint("ClickableViewAccessibility")
    private fun edgeSpacer(key: View, weight: Float, height: Int): View = View(this).apply {
        layoutParams = LinearLayout.LayoutParams(0, dp(height + 6), weight)
        setOnTouchListener { _, ev -> key.dispatchTouchEvent(ev); true }
    }

    private fun letterKey(ch: Char, row: Int, index: Int, weight: Float, height: Int): TextView {
        if (symbols) return charKey(ch.toString(), weight, height)
        return charKey(
            ch.toString(), weight, height,
            hint = KeyLayouts.hint(ch, row, index),
            alts = KeyLayouts.alternates(ch, row, index)
        )
    }

    /** Key background with the gap drawn inside it, so the gap between keys still counts as a touch. */
    private fun keyBg(color: Int): Drawable = InsetDrawable(pressable(color, 7), dp(3))

    private fun keyView(label: String, weight: Float, bgColor: Int, height: Int = rowH, textColor: Int = t.text): KeyView =
        KeyView(this).apply {
            text = label
            setTextColor(textColor)
            hintColor = t.subText
            insetPx = dp(3)
            textSize = if (label.length > 1 && !isEmoji(label)) 14f else if (height < rowH) 18f else 22f
            gravity = Gravity.CENTER
            background = keyBg(bgColor)
            layoutParams = LinearLayout.LayoutParams(0, dp(height + 6), weight)
        }

    private fun isEmoji(s: String) = s.codePointAt(0) > 0x2100

    /** Vibration and click sound when a non-letter key is touched. */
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

    private fun shifted(s: String) = if (!symbols && shift != Shift.OFF) s.uppercase() else s

    private fun charKey(
        ch: String, weight: Float, height: Int = rowH, special: Boolean = false,
        hint: String? = null, alts: List<String>? = null
    ): TextView {
        val key = keyView(shifted(ch), weight, if (special) t.keySpecial else t.key, height)
        if (hintsOn) key.cornerHint = hint
        if (!symbols && ch.length == 1 && ch[0].isLetter()) letterKeys.add(ch[0].lowercaseChar() to key)
        attachKeyTouch(key, ch, alts)
        return key
    }

    private fun typeChar(s: String) {
        Stats.add(Stats.KEYS)
        commit(s)
        if (shift == Shift.ONCE && !symbols) { shift = Shift.OFF; refreshShift(); updateWords() }
    }

    /** The letter key currently held down, typed when it's released (or when the next key is pressed). */
    private var heldKey: View? = null
    private var heldChar = ""
    private var heldDone = true

    /**
     * Letters type when your finger lifts, even if it slid a little off the key.
     * Pressing the next key before lifting the last one types the last one straight away,
     * so fast typing never drops a letter. Hold for accents and symbols (slide to choose).
     */
    @SuppressLint("ClickableViewAccessibility")
    private fun attachKeyTouch(key: View, ch: String, alts: List<String>?) {
        key.setOnTouchListener { view, ev ->
            when (ev.actionMasked) {
                MotionEvent.ACTION_DOWN -> {
                    // A new key while the previous one is still down: type the previous one now.
                    if (!heldDone && heldKey !== view) {
                        heldDone = true
                        heldKey?.isPressed = false
                        dismissAlt()
                        typeChar(shifted(heldChar))
                    }
                    view.isPressed = true
                    keyFeedback(AudioManager.FX_KEYPRESS_STANDARD)
                    showKeyPopup(view, shifted(ch))
                    heldKey = view
                    heldChar = ch
                    heldDone = false
                    pressedKey = view
                    pressedAlts = alts?.map { if (it.length == 1 && it[0].isLetter()) shifted(it) else it }
                    mainHandler.removeCallbacks(longPressRunnable)
                    if (!alts.isNullOrEmpty()) mainHandler.postDelayed(longPressRunnable, longPressMs)
                }
                MotionEvent.ACTION_MOVE -> {
                    if (altPopup != null && view === pressedKey) moveAltSelection(ev.rawX)
                }
                MotionEvent.ACTION_UP -> {
                    view.isPressed = false
                    hideKeyPopupSoon()
                    if (view === heldKey && !heldDone) {
                        heldDone = true
                        mainHandler.removeCallbacks(longPressRunnable)
                        if (altPopup != null && view === pressedKey) {
                            val pick = altOptions.getOrNull(altIndex)
                            dismissAlt()
                            if (pick != null) typeChar(pick)
                        } else {
                            typeChar(shifted(ch))
                        }
                        pressedKey = null
                    }
                }
                MotionEvent.ACTION_CANCEL -> {
                    // A swipe took over: the swipe decides what to type.
                    view.isPressed = false
                    hideKeyPopupSoon()
                    if (view === heldKey) {
                        heldDone = true
                        mainHandler.removeCallbacks(longPressRunnable)
                        dismissAlt()
                        pressedKey = null
                    }
                }
            }
            true
        }
    }

    /** Updates letter case and the shift key in place, without rebuilding (rebuilding mid-typing dropped taps). */
    private var shiftKeyView: TextView? = null

    private fun refreshShift() {
        if (!::keysArea.isInitialized) return
        if (panelOpen || symbols) return
        for ((c, v) in letterKeys) (v as? TextView)?.text = shifted(c.toString())
        shiftKeyView?.let {
            it.text = when (shift) { Shift.OFF -> "⇧"; Shift.ONCE -> "⬆"; Shift.LOCK -> "⇪" }
            it.background = keyBg(if (shift == Shift.LOCK) t.chipSelected else t.keySpecial)
            it.setTextColor(if (shift == Shift.LOCK) Color.WHITE else t.text)
        }
    }

    /** Space bar: tap for space, slide left/right to move the cursor, hold to change keyboard. */
    @SuppressLint("ClickableViewAccessibility")
    private fun spaceKey(weight: Float): TextView {
        val label = if (incognito) "🕶 Incognito" else "English"
        val key = keyView(label, weight, t.key, textColor = t.subText)
        key.textSize = 13f
        var downX = 0f
        var moved = false
        var longDone = false
        val hold = Runnable { if (!moved) { longDone = true; vibrate(); showPicker() } }
        key.setOnTouchListener { v, ev ->
            when (ev.actionMasked) {
                MotionEvent.ACTION_DOWN -> {
                    v.isPressed = true
                    keyFeedback(AudioManager.FX_KEYPRESS_SPACEBAR)
                    downX = ev.x
                    moved = false
                    longDone = false
                    mainHandler.postDelayed(hold, 650)
                }
                MotionEvent.ACTION_MOVE -> {
                    val step = dp(14).toFloat()
                    val n = ((ev.x - downX) / step).toInt()
                    if (n != 0) {
                        if (!moved) mainHandler.removeCallbacks(hold)
                        moved = true
                        moveCursor(n)
                        downX += n * step
                    }
                }
                MotionEvent.ACTION_UP -> {
                    v.isPressed = false
                    mainHandler.removeCallbacks(hold)
                    if (!moved && !longDone) commit(" ")
                }
                MotionEvent.ACTION_CANCEL -> {
                    v.isPressed = false
                    mainHandler.removeCallbacks(hold)
                }
            }
            true
        }
        return key
    }

    private fun moveCursor(n: Int) {
        if (hintMode || n == 0) return
        lastSwipe = null
        autoSpace = false
        lastCorrection = null
        val code = if (n > 0) KeyEvent.KEYCODE_DPAD_RIGHT else KeyEvent.KEYCODE_DPAD_LEFT
        repeat(abs(n)) { sendDownUpKeyEvents(code) }
    }

    private fun specialKey(
        label: String,
        weight: Float,
        bgColor: Int = t.keySpecial,
        textColor: Int = t.text,
        fx: Int = AudioManager.FX_KEYPRESS_STANDARD,
        onLong: (() -> Unit)? = null,
        onClick: () -> Unit
    ): TextView = keyView(label, weight, bgColor, textColor = textColor).also { key ->
        var longDone = false
        val hold = Runnable { longDone = true; vibrate(); onLong?.invoke() }
        key.setOnTouchListener { v, ev ->
            when (ev.actionMasked) {
                MotionEvent.ACTION_DOWN -> {
                    v.isPressed = true
                    keyFeedback(fx)
                    longDone = false
                    if (onLong != null) mainHandler.postDelayed(hold, 500)
                }
                MotionEvent.ACTION_UP -> {
                    v.isPressed = false
                    mainHandler.removeCallbacks(hold)
                    if (!longDone) onClick()
                }
                MotionEvent.ACTION_CANCEL -> {
                    v.isPressed = false
                    mainHandler.removeCallbacks(hold)
                }
            }
            true
        }
    }

    /** Backspace: tap, hold to repeat (speeds up to whole words), or swipe left to delete words. */
    @SuppressLint("ClickableViewAccessibility")
    private fun backspaceKey(weight: Float, height: Int = rowH): TextView {
        val key = keyView("⌫", weight, t.keySpecial, height)
        var startX = 0f
        var swipeDel = false
        var repeats = 0
        val repeater = object : Runnable {
            override fun run() {
                repeats++
                if (repeats > 12) deleteWord() else deleteOne()
                mainHandler.postDelayed(this, if (repeats > 12) 180 else 60)
            }
        }
        key.setOnTouchListener { v, ev ->
            when (ev.actionMasked) {
                MotionEvent.ACTION_DOWN -> {
                    v.isPressed = true
                    keyFeedback(AudioManager.FX_KEYPRESS_DELETE)
                    startX = ev.x
                    swipeDel = false
                    repeats = 0
                    if (!undoAutocorrect()) {
                        deleteOne()
                        mainHandler.postDelayed(repeater, 400)
                    }
                }
                MotionEvent.ACTION_MOVE -> {
                    if (!swipeDel && startX - ev.x > dp(36)) {
                        swipeDel = true
                        mainHandler.removeCallbacks(repeater)
                    }
                }
                MotionEvent.ACTION_UP -> {
                    v.isPressed = false
                    mainHandler.removeCallbacks(repeater)
                    if (swipeDel) {
                        val n = 1 + ((startX - ev.x - dp(36)) / dp(60)).toInt().coerceAtLeast(0)
                        repeat(n.coerceAtMost(8)) { deleteWord() }
                    }
                    autoShift()
                    updateWords()
                }
                MotionEvent.ACTION_CANCEL -> {
                    v.isPressed = false
                    mainHandler.removeCallbacks(repeater)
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
        val ic = currentInputConnection
        val sw = lastSwipe
        lastSwipe = null
        autoSpace = false
        lastCorrection = null
        // Backspace right after a swipe deletes the whole swiped word, like SwiftKey.
        if (ic != null && sw != null) {
            val b = ic.getTextBeforeCursor(sw.committed.length, 0)?.toString()
            if (b == sw.committed) {
                ic.deleteSurroundingText(sw.committed.length, 0)
                scheduleLive()
                return
            }
        }
        sendDownUpKeyEvents(KeyEvent.KEYCODE_DEL)
        scheduleLive()
    }

    /** Deletes the word before the cursor (or one symbol). */
    private fun deleteWord() {
        if (hintMode) {
            var i = hintText.length
            while (i > 0 && hintText[i - 1].isWhitespace()) i--
            while (i > 0 && !hintText[i - 1].isWhitespace()) i--
            hintText.setLength(i)
            showHintPanel()
            updateWords()
            return
        }
        val ic = currentInputConnection ?: return
        lastSwipe = null
        autoSpace = false
        lastCorrection = null
        val sel = ic.getSelectedText(0)
        if (!sel.isNullOrEmpty()) { sendDownUpKeyEvents(KeyEvent.KEYCODE_DEL); return }
        val b = ic.getTextBeforeCursor(64, 0) ?: return
        if (b.isEmpty()) return
        var i = b.length
        while (i > 0 && b[i - 1].isWhitespace()) i--
        if (i > 0 && (b[i - 1].isLetterOrDigit() || b[i - 1] == '\'')) {
            while (i > 0 && (b[i - 1].isLetterOrDigit() || b[i - 1] == '\'')) i--
        } else if (i > 0) {
            i--
            if (i > 0 && Character.isLowSurrogate(b[i]) && Character.isHighSurrogate(b[i - 1])) i--
        }
        ic.deleteSurroundingText(b.length - i, 0)
        scheduleLive()
    }

    /** Backspace straight after an autocorrection puts back what you typed. */
    private fun undoAutocorrect(): Boolean {
        val c = lastCorrection ?: return false
        lastCorrection = null
        if (hintMode) return false
        val ic = currentInputConnection ?: return false
        val tail = c.fixed + c.sep
        if (ic.getTextBeforeCursor(tail.length, 0)?.toString() != tail) return false
        ic.deleteSurroundingText(tail.length, 0)
        ic.commitText(c.original, 1)
        if (!incognito) {
            // Remember it so it isn't "fixed" again.
            WordPredictor.learn(null, c.original)
            WordPredictor.learn(null, c.original)
        }
        return true
    }

    private fun isSeparator(ch: Char) = ch.isWhitespace() || ch in ".,!?;:)]}\""

    private fun commit(s: String) {
        if (hintMode) {
            hintText.append(s)
            showHintPanel()
            updateWords()
            return
        }
        val ic = currentInputConnection ?: return
        val now = SystemClock.uptimeMillis()
        val wasAutoSpace = autoSpace
        autoSpace = false
        lastSwipe = null
        lastCorrection = null

        // Double-tap space for a full stop.
        if (s == " " && quickPeriodOn && (now - lastSpaceTime < 700 || wasAutoSpace)) {
            val b = ic.getTextBeforeCursor(2, 0)?.toString().orEmpty()
            if (b.length == 2 && b[1] == ' ' && (b[0].isLetterOrDigit() || b[0] in ")\"'")) {
                ic.deleteSurroundingText(1, 0)
                ic.commitText(". ", 1)
                lastSpaceTime = 0
                autoShift()
                scheduleLive()
                return
            }
        }
        // Punctuation straight after an automatic space: "word ," becomes "word, ".
        if (wasAutoSpace && s.length == 1 && s[0] in ".,!?;:") {
            if (ic.getTextBeforeCursor(1, 0)?.toString() == " ") {
                ic.deleteSurroundingText(1, 0)
                ic.commitText("$s ", 1)
                autoSpace = true
                if (s[0] in ".!?") autoShift()
                scheduleLive()
                return
            }
        }
        if (s.isNotEmpty() && isSeparator(s[0])) finishWord(ic, s)
        ic.commitText(s, 1)
        lastSpaceTime = if (s == " ") now else 0
        if (s == " " || s == "\n" || (s.length == 1 && s[0] in ".!?")) autoShift()
        scheduleLive()
    }

    /** A word was just finished: autocorrect it and remember it. */
    private fun finishWord(ic: InputConnection, sep: String) {
        if (!wordsAllowed) return
        val before = ic.getTextBeforeCursor(64, 0) ?: return
        val (prev, cur) = splitWords(before)
        if (cur.isEmpty()) return
        var word = cur
        if (autocorrectOn) {
            val head = before.subSequence(0, before.length - cur.length).toString().trimEnd()
            val sentenceStart = head.isEmpty() || head.last() in ".!?\n"
            val fix = WordPredictor.correction(prev, cur, sentenceStart)
            if (fix != null && fix != cur) {
                ic.deleteSurroundingText(cur.length, 0)
                ic.commitText(fix, 1)
                lastCorrection = Correction(cur, fix, sep)
                word = fix
                Stats.add(Stats.CORRECTED)
            }
        }
        if (!incognito) WordPredictor.learn(prev, word)
        Stats.add(Stats.WORDS)
    }

    // ---------- Swipe typing and gestures ----------

    /** The keys area: notices swipes across the letters and draws the swipe trail. */
    @SuppressLint("ViewConstructor")
    private inner class KeysLayout : LinearLayout(this@FlirtKeyboardService) {
        private val pts = ArrayList<SwipeDecoder.P>()
        private var tracking = false
        private var swiping = false
        private var startX = 0f
        private var startY = 0f
        private val trail = Path()
        private val trailPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            strokeCap = Paint.Cap.ROUND
            strokeJoin = Paint.Join.ROUND
        }

        init {
            orientation = VERTICAL
            setPadding(0, dp(2), 0, 0)
            setWillNotDraw(false)
        }

        private fun addPoint(x: Float, y: Float) {
            pts.add(SwipeDecoder.P(x, y))
            if (pts.size == 1) trail.moveTo(x, y) else trail.lineTo(x, y)
        }

        private fun addAll(ev: MotionEvent) {
            for (h in 0 until ev.historySize) addPoint(ev.getHistoricalX(h), ev.getHistoricalY(h))
            addPoint(ev.x, ev.y)
        }

        override fun onInterceptTouchEvent(ev: MotionEvent): Boolean {
            when (ev.actionMasked) {
                MotionEvent.ACTION_DOWN -> {
                    swiping = false
                    pts.clear()
                    trail.reset()
                    startX = ev.x
                    startY = ev.y
                    tracking = typingMode != Prefs.TYPING_TAP && !panelOpen && !symbols && letterAt(ev.x, ev.y) != null
                    if (tracking) addPoint(ev.x, ev.y)
                }
                MotionEvent.ACTION_MOVE -> {
                    if (!tracking) return false
                    if (ev.pointerCount > 1 || altPopup != null) { tracking = false; return false }
                    addAll(ev)
                    val d = hypot(ev.x - startX, ev.y - startY)
                    val slop = if (typingMode == Prefs.TYPING_SWIPE) swipeSlop() else dp(60).toFloat()
                    if (d > slop) {
                        tracking = false
                        swiping = true
                        this@FlirtKeyboardService.mainHandler.removeCallbacks(longPressRunnable)
                        this@FlirtKeyboardService.mainHandler.removeCallbacks(hidePopup)
                        popup?.dismiss()
                        return true
                    }
                }
                MotionEvent.ACTION_POINTER_DOWN, MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> tracking = false
            }
            return false
        }

        @SuppressLint("ClickableViewAccessibility")
        override fun onTouchEvent(ev: MotionEvent): Boolean {
            if (!swiping) return super.onTouchEvent(ev)
            when (ev.actionMasked) {
                MotionEvent.ACTION_MOVE -> {
                    addAll(ev)
                    if (typingMode == Prefs.TYPING_SWIPE && trailOn) invalidate()
                }
                MotionEvent.ACTION_UP -> {
                    addAll(ev)
                    swiping = false
                    invalidate()
                    if (typingMode == Prefs.TYPING_SWIPE) finishSwipe(ArrayList(pts))
                    else finishGesture(ev.x - startX, ev.y - startY)
                }
                MotionEvent.ACTION_CANCEL -> {
                    swiping = false
                    invalidate()
                }
            }
            return true
        }

        override fun dispatchDraw(canvas: Canvas) {
            super.dispatchDraw(canvas)
            if (swiping && typingMode == Prefs.TYPING_SWIPE && trailOn && pts.size > 1) {
                trailPaint.color = t.accent
                trailPaint.alpha = 190
                trailPaint.strokeWidth = dp(5).toFloat()
                canvas.drawPath(trail, trailPaint)
            }
        }
    }

    /** Where a key sits inside the keys area. */
    private fun keyBounds(v: View): FloatArray {
        val a = IntArray(2)
        val k = IntArray(2)
        keysArea.getLocationInWindow(a)
        v.getLocationInWindow(k)
        val x = (k[0] - a[0]).toFloat()
        val y = (k[1] - a[1]).toFloat()
        return floatArrayOf(x, y, x + v.width, y + v.height)
    }

    private fun letterAt(x: Float, y: Float): Char? {
        for ((c, v) in letterKeys) {
            val b = keyBounds(v)
            if (x >= b[0] && x <= b[2] && y >= b[1] && y <= b[3]) return c
        }
        return null
    }

    private fun swipeSlop(): Float {
        val w = letterKeys.firstOrNull()?.second?.width ?: 0
        return maxOf(dp(24).toFloat(), w * 0.7f)
    }

    private fun finishSwipe(path: List<SwipeDecoder.P>) {
        if (letterKeys.isEmpty()) return
        val centres = HashMap<Char, SwipeDecoder.P>()
        var widths = 0f
        for ((c, v) in letterKeys) {
            val b = keyBounds(v)
            centres[c] = SwipeDecoder.P((b[0] + b[2]) / 2, (b[1] + b[3]) / 2)
            widths += b[2] - b[0]
        }
        val keyW = widths / letterKeys.size
        var len = 0.0
        for (i in 1 until path.size) len += hypot(path[i].x - path[i - 1].x, path[i].y - path[i - 1].y)
        // A short slide is a sloppy tap, not a swipe: type the letter it started on.
        val start = letterAt(path.first().x, path.first().y)
        if (len < keyW * 0.85 && start != null) {
            typeChar(shifted(start.toString()))
            return
        }
        Stats.add(Stats.SWIPE_MM, (len / resources.displayMetrics.xdpi * 25.4).toLong())
        val words = SwipeDecoder.decode(path, centres, keyW, { WordPredictor.wordsStartingWith(it) }, 3)
        if (words.isEmpty()) {
            if (start != null && len < keyW * 2.5) typeChar(shifted(start.toString()))
            return
        }
        commitSwipe(words)
    }

    private fun swipeCase(w: String): String {
        val word = if (w == "i" || w.startsWith("i'")) "I" + w.substring(1) else w
        return when (shift) {
            Shift.LOCK -> word.uppercase()
            Shift.ONCE -> word.replaceFirstChar { it.uppercase() }
            Shift.OFF -> word
        }
    }

    private fun commitSwipe(found: List<String>) {
        val words = found.map { swipeCase(it) }
        val w = words[0]
        if (hintMode) {
            if (hintText.isNotEmpty() && !hintText.last().isWhitespace()) hintText.append(' ')
            hintText.append(w).append(' ')
            if (shift == Shift.ONCE) { shift = Shift.OFF; refreshShift() }
            showHintPanel()
            return
        }
        val ic = currentInputConnection ?: return
        val before = ic.getTextBeforeCursor(64, 0) ?: ""
        val prev = splitWords(before).let { if (it.second.isEmpty()) it.first else it.second }
        val last = before.lastOrNull()
        val prefix = if (last != null && !last.isWhitespace() && last !in "([{\"'@#") " " else ""
        val text = "$prefix$w "
        ic.commitText(text, 1)
        lastSwipe = SwipeResult(text, w, words)
        lastCorrection = null
        autoSpace = true
        if (!incognito && wordsAllowed) WordPredictor.learn(prev, w)
        Stats.add(Stats.SWIPED)
        Stats.add(Stats.WORDS)
        Stats.add(Stats.SAVED, w.length.toLong())
        if (shift == Shift.ONCE) { shift = Shift.OFF; refreshShift() }
        scheduleLive()
        updateWords()
    }

    /** Tapping another word in the bar after a swipe swaps it in. */
    private fun replaceSwipe(alt: String) {
        val sw = lastSwipe ?: return
        val ic = currentInputConnection ?: return
        if (ic.getTextBeforeCursor(sw.committed.length, 0)?.toString() != sw.committed) return
        val prefix = if (sw.committed.startsWith(" ")) " " else ""
        val text = "$prefix$alt "
        ic.deleteSurroundingText(sw.committed.length, 0)
        ic.commitText(text, 1)
        if (!incognito && wordsAllowed) WordPredictor.learn(null, alt)
        sw.committed = text
        sw.word = alt
        autoSpace = true
        updateWords()
    }

    /** Gesture mode: swipe left = delete word, down = hide keyboard, up = capital. */
    private fun finishGesture(dx: Float, dy: Float) {
        val far = dp(60)
        when {
            dx < -far && abs(dy) < abs(dx) -> { keyFeedback(AudioManager.FX_KEYPRESS_DELETE); deleteWord(); updateWords() }
            dy > far && abs(dx) < dy -> requestHideSelf(0)
            dy < -far && abs(dx) < -dy -> {
                shift = if (shift == Shift.OFF) Shift.ONCE else Shift.LOCK
                refreshShift()
                updateWords()
            }
        }
    }

    // ---------- Emoji ----------

    private fun openEmoji() {
        emojiCat = if (Prefs.recentEmojis(this).isNotEmpty()) -1 else 0
        showOverlay("emoji")
    }

    private fun closeEmoji() = showOverlay(null)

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
                        Stats.add(Stats.EMOJIS)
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
        if (!Prefs.clipHistory(this) || incognito) return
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

    private fun openClipboard() = showOverlay(if (clipMode) null else "clip")

    private fun closeClipboard() = showOverlay(null)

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

    // ---------- Panels in place of the keys ----------

    /** Shows "emoji", "clip", "tools", "edit", or the letters (null). */
    private fun showOverlay(which: String?) {
        emojiMode = which == "emoji"
        clipMode = which == "clip"
        toolsMode = which == "tools"
        editMode = which == "edit"
        if (!editMode) editSelecting = false
        renderKeys()
        if (!panelOpen) autoShift()
        updateWords()
    }

    private fun bottomRow(): LinearLayout {
        val bottom = newRow()
        bottom.addView(specialKey("ABC", 1.5f) { showOverlay(null) })
        bottom.addView(spaceKey(5f))
        bottom.addView(backspaceKey(1.5f))
        bottom.addView(specialKey("⏎", 1.5f, bgColor = t.enter, textColor = Color.WHITE,
            fx = AudioManager.FX_KEYPRESS_RETURN) { enter() })
        return bottom
    }

    // ---------- Toolbar (the "+" button) ----------

    private class Tool(val icon: String, val label: String, val active: Boolean = false, val run: () -> Unit)

    private fun renderTools() {
        val gridH = keyboardHeightDp() - (rowH + 6)
        val aiOn = Prefs.aiBar(this)
        val oneHanded = Prefs.oneHanded(this)
        val heightIdx = Prefs.KEY_HEIGHTS.indexOf(Prefs.keyHeight(this)).let { if (it < 0) 1 else it }
        val theme = Prefs.theme(this)
        val tools = listOf(
            Tool("😊", "Emoji") { openEmoji() },
            Tool("📋", "Clipboard") { openClipboard() },
            Tool("✂️", "Edit text") { showOverlay("edit") },
            Tool("🌍", "Translate") { showOverlay(null); showTranslatePanel() },
            Tool("✨", if (aiOn) "AI bar on" else "AI bar off", aiOn) {
                Prefs.setAiBar(this, !aiOn)
                topBar.visibility = if (!aiOn) View.VISIBLE else View.GONE
                renderKeys()
            },
            Tool("🕶", if (incognito) "Incognito on" else "Incognito", incognito) {
                incognito = !incognito
                Prefs.setIncognito(this, incognito)
                renderKeys()
                updateWords()
            },
            Tool("✋", when (oneHanded) { "right" -> "One hand: right"; "left" -> "One hand: left"; else -> "One-handed" },
                oneHanded != "off") {
                Prefs.setOneHanded(this, when (oneHanded) { "off" -> "right"; "right" -> "left"; else -> "off" })
                rebuild()
            },
            Tool("↕️", "Size: " + Prefs.KEY_HEIGHT_NAMES[heightIdx]) {
                Prefs.setKeyHeight(this, Prefs.KEY_HEIGHTS[(heightIdx + 1) % Prefs.KEY_HEIGHTS.size])
                rebuild()
            },
            Tool("🎨", Prefs.THEME_NAMES[theme] ?: "Theme") {
                val list = Prefs.THEMES.filter { it != Prefs.THEME_PHOTO || Prefs.photoFile(this).exists() }
                val i = list.indexOf(theme)
                Prefs.setTheme(this, list[(i + 1) % list.size])
                rebuild()
            },
            Tool("🎤", "Voice") { startVoice() },
            Tool("⚙️", "Settings") { openSettings() },
            Tool("⌄", "Hide") { requestHideSelf(0) },
        )
        val cellH = gridH / 3 - 6
        tools.chunked(4).forEach { chunk ->
            val row = newRow()
            for (tool in chunk) {
                val cell = LinearLayout(this).apply {
                    orientation = LinearLayout.VERTICAL
                    gravity = Gravity.CENTER
                    background = pressable(if (tool.active) t.chipSelected else t.keySpecial, 12)
                    onPress(this, null, AudioManager.FX_KEYPRESS_STANDARD)
                    setOnClickListener { tool.run() }
                }
                cell.addView(TextView(this).apply {
                    text = tool.icon
                    textSize = 22f
                    gravity = Gravity.CENTER
                    setTextColor(if (tool.active) Color.WHITE else t.text)
                })
                cell.addView(TextView(this).apply {
                    text = tool.label
                    textSize = 11f
                    gravity = Gravity.CENTER
                    maxLines = 1
                    ellipsize = TextUtils.TruncateAt.END
                    setTextColor(if (tool.active) Color.WHITE else t.subText)
                })
                row.addView(cell, LinearLayout.LayoutParams(0, dp(cellH), 1f).apply { setMargins(dp(3), dp(3), dp(3), dp(3)) })
            }
            keysArea.addView(row)
        }
        keysArea.addView(bottomRow())
    }

    // ---------- Text editing panel ----------

    private var editSelecting = false

    private fun renderEdit() {
        val headH = keyboardHeightDp() - 4 * (rowH + 6)
        keysArea.addView(TextView(this).apply {
            text = if (editSelecting) "✂️ Selecting: move the arrows to select text" else "✂️ Edit text"
            setTextColor(t.subText)
            textSize = 13f
            gravity = Gravity.CENTER_VERTICAL
            setPadding(dp(8), 0, 0, 0)
        }, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(headH)))

        val r1 = newRow()
        r1.addView(repeatKey("⇤", 1f) { sendNav(KeyEvent.KEYCODE_MOVE_HOME) })
        r1.addView(repeatKey("▲", 1f) { sendNav(KeyEvent.KEYCODE_DPAD_UP) })
        r1.addView(repeatKey("⇥", 1f) { sendNav(KeyEvent.KEYCODE_MOVE_END) })
        r1.addView(specialKey("Select all", 1.5f) { currentInputConnection?.performContextMenuAction(android.R.id.selectAll) })
        r1.addView(specialKey("Copy", 1.5f) { currentInputConnection?.performContextMenuAction(android.R.id.copy) })
        keysArea.addView(r1)

        val r2 = newRow()
        r2.addView(repeatKey("◀", 1f) { sendNav(KeyEvent.KEYCODE_DPAD_LEFT) })
        r2.addView(specialKey(if (editSelecting) "Select ✓" else "Select", 1f,
            bgColor = if (editSelecting) t.chipSelected else t.keySpecial,
            textColor = if (editSelecting) Color.WHITE else t.text) {
            editSelecting = !editSelecting
            renderKeys()
        })
        r2.addView(repeatKey("▶", 1f) { sendNav(KeyEvent.KEYCODE_DPAD_RIGHT) })
        r2.addView(specialKey("Cut", 1.5f) { currentInputConnection?.performContextMenuAction(android.R.id.cut) })
        r2.addView(specialKey("Paste", 1.5f) { currentInputConnection?.performContextMenuAction(android.R.id.paste) })
        keysArea.addView(r2)

        val r3 = newRow()
        r3.addView(repeatKey("◀◀", 1f) { sendNav(KeyEvent.KEYCODE_DPAD_LEFT, word = true) })
        r3.addView(repeatKey("▼", 1f) { sendNav(KeyEvent.KEYCODE_DPAD_DOWN) })
        r3.addView(repeatKey("▶▶", 1f) { sendNav(KeyEvent.KEYCODE_DPAD_RIGHT, word = true) })
        r3.addView(backspaceKey(3f))
        keysArea.addView(r3)

        keysArea.addView(bottomRow())
    }

    /** Arrow / Home / End, selecting when "Select" is on, by word when [word]. */
    private fun sendNav(code: Int, word: Boolean = false) {
        val ic = currentInputConnection ?: return
        var meta = 0
        if (editSelecting) meta = meta or KeyEvent.META_SHIFT_ON or KeyEvent.META_SHIFT_LEFT_ON
        if (word) meta = meta or KeyEvent.META_CTRL_ON or KeyEvent.META_CTRL_LEFT_ON
        val now = SystemClock.uptimeMillis()
        ic.sendKeyEvent(KeyEvent(now, now, KeyEvent.ACTION_DOWN, code, 0, meta))
        ic.sendKeyEvent(KeyEvent(now, now, KeyEvent.ACTION_UP, code, 0, meta))
        lastSwipe = null
        autoSpace = false
    }

    /** A key that repeats while held (arrows). */
    @SuppressLint("ClickableViewAccessibility")
    private fun repeatKey(label: String, weight: Float, action: () -> Unit): TextView {
        val key = keyView(label, weight, t.keySpecial)
        val repeater = object : Runnable {
            override fun run() {
                action()
                mainHandler.postDelayed(this, 70)
            }
        }
        key.setOnTouchListener { v, ev ->
            when (ev.actionMasked) {
                MotionEvent.ACTION_DOWN -> {
                    v.isPressed = true
                    keyFeedback(AudioManager.FX_KEYPRESS_STANDARD)
                    action()
                    mainHandler.postDelayed(repeater, 400)
                }
                MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> {
                    v.isPressed = false
                    mainHandler.removeCallbacks(repeater)
                }
            }
            true
        }
        return key
    }

    // ---------- Translator ----------

    private fun showTranslatePanel(result: String? = null, loading: Boolean = false, error: String? = null) {
        panel.removeAllViews()
        panel.visibility = View.VISIBLE
        val head = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }
        head.addView(TextView(this).apply {
            text = "🌍 Translate my message to:"
            setTextColor(t.subText)
            textSize = 13f
            setPadding(dp(6), 0, 0, 0)
        }, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
        head.addView(smallButton("Translate ➜") { doTranslate() })
        head.addView(smallButton("✕") { hidePanel() })
        panel.addView(head)

        val current = Prefs.translateLang(this)
        val chips = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
        for (lang in Prefs.TRANSLATE_LANGS) {
            val sel = lang == current
            chips.addView(TextView(this).apply {
                text = lang
                textSize = 13f
                setTextColor(if (sel) Color.WHITE else t.subText)
                setPadding(dp(12), dp(6), dp(12), dp(6))
                background = rounded(if (sel) t.chipSelected else t.keySpecial, 16)
                setOnClickListener {
                    it.haptic()
                    Prefs.setTranslateLang(this@FlirtKeyboardService, lang)
                    showTranslatePanel(result, loading, error)
                }
            }, LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT
            ).apply { marginEnd = dp(6) })
        }
        panel.addView(HorizontalScrollView(this).apply {
            isHorizontalScrollBarEnabled = false
            setPadding(0, dp(6), 0, dp(2))
            addView(chips)
        })

        val note = when {
            loading -> "Translating…"
            error != null -> error
            result == null -> "Type your message, pick a language, then tap Translate."
            else -> null
        }
        if (note != null) panel.addView(TextView(this).apply {
            text = note
            setTextColor(t.subText)
            textSize = 13f
            setPadding(dp(6), dp(6), dp(6), dp(2))
        })
        if (result != null) panel.addView(TextView(this).apply {
            text = result
            setTextColor(t.text)
            textSize = 15f
            maxLines = 4
            ellipsize = TextUtils.TruncateAt.END
            setPadding(dp(12), dp(9), dp(12), dp(9))
            background = rounded(t.card, 12)
            setOnClickListener { it.haptic(); useSuggestion(result) }
        }, LinearLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT
        ).apply { topMargin = dp(5) })
    }

    private fun doTranslate() {
        val (b, a) = currentDraft()
        val text = (b + a).trim()
        if (text.isEmpty()) {
            showTranslatePanel(error = "Type your message first, then tap Translate.")
            return
        }
        showTranslatePanel(loading = true)
        val id = ++requestId
        AiClient.translate(this, text, Prefs.translateLang(this)) { r ->
            if (id != requestId || !::panel.isInitialized) return@translate
            r.onSuccess { showTranslatePanel(result = it.first() + "") }
                .onFailure { showTranslatePanel(error = it.message ?: "Couldn't translate. Try again.") }
        }
    }

    // ---------- Voice typing ----------

    /** Switches to your phone's voice typing (e.g. Google voice typing), like SwiftKey's mic. */
    private fun startVoice() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            try {
                val imm = getSystemService(Context.INPUT_METHOD_SERVICE) as InputMethodManager
                for (imi in imm.enabledInputMethodList) {
                    if (imi.packageName == packageName) continue
                    for (st in imm.getEnabledInputMethodSubtypeList(imi, true)) {
                        if (st.mode == "voice") {
                            switchInputMethod(imi.id, st)
                            return
                        }
                    }
                }
            } catch (_: Exception) {}
        }
        showOverlay(null)
        showStatus("Voice typing isn't turned on. In your phone's Settings, search \"voice typing\" and turn on Google voice typing, then tap 🎤 again.", null)
    }

    // ---------- Long-press accents and symbols ----------

    private var altPopup: PopupWindow? = null
    private var altRow: LinearLayout? = null
    private var altOptions: List<String> = emptyList()
    private var altIndex = 0
    private var altLeftOnScreen = 0f
    private var altCellW = 1
    private var pressedKey: View? = null
    private var pressedAlts: List<String>? = null
    private val longPressRunnable = Runnable {
        val v = pressedKey
        val a = pressedAlts
        if (v != null && !a.isNullOrEmpty()) {
            mainHandler.removeCallbacks(hidePopup)
            popup?.dismiss()
            showAltPopup(v, a)
        }
    }

    private fun showAltPopup(key: View, options: List<String>) {
        dismissAlt()
        altOptions = options
        altIndex = 0
        val cellW = maxOf(key.width, dp(34))
        altCellW = cellW
        val h = key.height + dp(6)
        val row = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            background = rounded(t.popup, 10).apply { if (t.light) setStroke(dp(1), t.keyShadow) }
        }
        for (o in options) {
            row.addView(TextView(this).apply {
                text = o
                textSize = 20f
                gravity = Gravity.CENTER
                setTextColor(t.text)
            }, LinearLayout.LayoutParams(cellW, h))
        }
        altRow = row
        val totalW = cellW * options.size
        val win = IntArray(2)
        val scr = IntArray(2)
        key.getLocationInWindow(win)
        key.getLocationOnScreen(scr)
        val rootW = keysArea.rootView.width
        var x = win[0]
        if (x + totalW > rootW) x = rootW - totalW
        if (x < 0) x = 0
        val y = win[1] - h - dp(4)
        altLeftOnScreen = (x + scr[0] - win[0]).toFloat()
        val pw = PopupWindow(row, totalW, h, false).apply {
            isTouchable = false
            isClippingEnabled = false
            animationStyle = 0
            elevation = dp(6).toFloat()
        }
        try { pw.showAtLocation(key, Gravity.NO_GRAVITY, x, y) } catch (_: Exception) { return }
        altPopup = pw
        highlightAlt()
        vibrate()
    }

    private fun moveAltSelection(rawX: Float) {
        val i = ((rawX - altLeftOnScreen) / altCellW).toInt().coerceIn(0, altOptions.size - 1)
        if (i != altIndex) {
            altIndex = i
            highlightAlt()
        }
    }

    private fun highlightAlt() {
        val row = altRow ?: return
        for (i in 0 until row.childCount) {
            val tv = row.getChildAt(i) as TextView
            val sel = i == altIndex
            tv.background = if (sel) rounded(t.accent, 8) else null
            tv.setTextColor(if (sel) Color.WHITE else t.text)
        }
    }

    private fun dismissAlt() {
        altPopup?.dismiss()
        altPopup = null
        altRow = null
    }

    // ---------- Key feedback ----------

    private fun keyFeedback(fx: Int) {
        if (vibrateOn) vibrate()
        if (soundOn && soundVolume > 0f) try { audio?.playSoundEffect(fx, soundVolume) } catch (_: Exception) {}
    }

    private fun vibrate() {
        if (vibrateStrength <= 0) return
        val v = vibrator ?: return
        try {
            if (!v.hasVibrator()) return
            val ms = (8 + vibrateStrength * 0.32).toLong()
            val amp = if (v.hasAmplitudeControl()) (40 + vibrateStrength * 2.15).toInt().coerceIn(1, 255)
            else VibrationEffect.DEFAULT_AMPLITUDE
            v.vibrate(VibrationEffect.createOneShot(ms, amp))
        } catch (_: Exception) {}
    }

    private fun showKeyPopup(key: View, label: String) {
        if (!popupOn || key.width == 0) return
        mainHandler.removeCallbacks(hidePopup)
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
        mainHandler.removeCallbacks(hidePopup)
        mainHandler.postDelayed(hidePopup, delay)
    }

    // ---------- Hint ----------

    private fun startHint() {
        hintMode = true
        clearLive()
        emojiMode = false
        clipMode = false
        toolsMode = false
        editMode = false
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
        mainHandler.removeCallbacks(liveRunnable)
        if (!Prefs.liveSuggest(this) || hintMode) return
        mainHandler.postDelayed(liveRunnable, 1500)
    }

    private fun clearLive() {
        mainHandler.removeCallbacks(liveRunnable)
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
        if (!::keysArea.isInitialized || symbols || panelOpen || shift == Shift.LOCK || hintMode) return
        val ic = currentInputConnection ?: return
        val ei = currentInputEditorInfo ?: return
        val caps = ic.getCursorCapsMode(ei.inputType) != 0
        val wanted = if (caps) Shift.ONCE else Shift.OFF
        if (wanted != shift) {
            shift = wanted
            refreshShift()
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
