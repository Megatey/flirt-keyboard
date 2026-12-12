package com.megatey.flirtkey

import android.annotation.SuppressLint
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.inputmethodservice.InputMethodService
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.text.TextUtils
import android.util.TypedValue
import android.view.Gravity
import android.view.HapticFeedbackConstants
import android.view.KeyEvent
import android.view.MotionEvent
import android.view.View
import android.view.ViewGroup
import android.view.inputmethod.EditorInfo
import android.view.inputmethod.InputMethodManager
import android.widget.HorizontalScrollView
import android.widget.LinearLayout
import android.widget.TextView

class FlirtKeyboardService : InputMethodService() {

    private enum class Shift { OFF, ONCE, LOCK }

    private lateinit var toneRow: LinearLayout
    private lateinit var panel: LinearLayout
    private lateinit var keysArea: LinearLayout

    private lateinit var liveScroll: HorizontalScrollView
    private lateinit var liveRow: LinearLayout
    private lateinit var hintBtn: TextView

    private var shift = Shift.OFF
    private var symbols = false
    private var requestId = 0

    // Hint ("what should the reply be about?") typed on this keyboard
    private var hintMode = false
    private val hintText = StringBuilder()

    // Live suggestions while typing
    private var liveRequestId = 0
    private var lastLiveDraft = ""
    private val liveRunnable = Runnable { runLiveSuggest() }
    private val handler = Handler(Looper.getMainLooper())

    // Colours
    private val bg = Color.parseColor("#1B1B21")
    private val keyBg = Color.parseColor("#3A3A44")
    private val keyBgSpecial = Color.parseColor("#2A2A32")
    private val accent = Color.parseColor("#E91E63")
    private val textCol = Color.WHITE
    private val subText = Color.parseColor("#B8B8C4")

    private val letterRows = listOf("qwertyuiop", "asdfghjkl", "zxcvbnm")
    private val symbolRows = listOf("1234567890", "@#₦&_-+()/", "*\"':;!?")

    override fun onCreateInputView(): View {
        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setBackgroundColor(bg)
            setPadding(dp(4), dp(4), dp(4), dp(6))
        }

        // Top bar: tones + suggest button
        val topBar = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }
        val scroll = HorizontalScrollView(this).apply { isHorizontalScrollBarEnabled = false }
        toneRow = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
        scroll.addView(toneRow)
        topBar.addView(scroll, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))

        hintBtn = TextView(this).apply {
            text = "✎ Hint"
            setTextColor(Color.WHITE)
            textSize = 13f
            gravity = Gravity.CENTER
            setPadding(dp(10), dp(8), dp(10), dp(8))
            background = rounded(keyBgSpecial, 20)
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
            background = rounded(Color.parseColor("#C15F3C"), 20)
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
            background = rounded(accent, 20)
            setOnClickListener { it.haptic(); onSuggest() }
        }
        topBar.addView(suggestBtn, LinearLayout.LayoutParams(
            ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT
        ).apply { marginStart = dp(6) })
        root.addView(topBar)

        // Live "finish my message" strip
        liveScroll = HorizontalScrollView(this).apply {
            isHorizontalScrollBarEnabled = false
            visibility = View.GONE
            setPadding(0, dp(6), 0, 0)
        }
        liveRow = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
        liveScroll.addView(liveRow)
        root.addView(liveScroll)

        panel = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            visibility = View.GONE
            setPadding(0, dp(6), 0, 0)
        }
        root.addView(panel)

        keysArea = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(0, dp(6), 0, 0)
        }
        root.addView(keysArea)

        renderTones()
        renderKeys()
        return root
    }

    override fun onStartInputView(info: EditorInfo?, restarting: Boolean) {
        super.onStartInputView(info, restarting)
        if (!restarting) {
            symbols = false
            hintMode = false
            hintText.setLength(0)
            hidePanel()
            clearLive()
            if (::hintBtn.isInitialized) updateHintButton()
        }
        if (::toneRow.isInitialized) renderTones()
        autoShift()
        if (awaitingClaude && ::panel.isInitialized) showPasteFromClaude()
    }

    // ---------- Tones ----------

    private fun renderTones() {
        toneRow.removeAllViews()
        val current = Prefs.tone(this)
        for (t in Prefs.TONES) {
            val selected = t == current
            val chip = TextView(this).apply {
                text = t
                textSize = 13f
                setTextColor(if (selected) Color.WHITE else subText)
                setPadding(dp(12), dp(6), dp(12), dp(6))
                background = if (selected) rounded(Color.parseColor("#7A1F45"), 16)
                else rounded(keyBgSpecial, 16)
                setOnClickListener {
                    it.haptic()
                    Prefs.setTone(this@FlirtKeyboardService, t)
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
        cm.setPrimaryClip(ClipData.newPlainText("FlirtKey request", prompt))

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
            setTextColor(subText)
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
            setTextColor(subText)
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
            setTextColor(subText)
            textSize = 12f
            setPadding(dp(6), 0, 0, 0)
        }, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
        header.addView(smallButton("↻") { onSuggest() })
        header.addView(smallButton("✕") { hidePanel() })
        panel.addView(header)

        for (opt in options) {
            val tv = TextView(this).apply {
                text = opt
                setTextColor(textCol)
                textSize = 15f
                maxLines = 4
                ellipsize = TextUtils.TruncateAt.END
                setPadding(dp(12), dp(9), dp(12), dp(9))
                background = rounded(Color.parseColor("#2E2E38"), 12)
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

    // ---------- Keyboard ----------

    private fun renderKeys() {
        keysArea.removeAllViews()
        val rows = if (symbols) symbolRows else letterRows

        // Row 1 and 2: plain keys
        keysArea.addView(charRow(rows[0], 0f))
        keysArea.addView(charRow(rows[1], if (symbols) 0f else 0.5f))

        // Row 3: shift + keys + backspace
        val r3 = newRow()
        if (symbols) {
            r3.addView(specialKey("ABC", 1.5f) { symbols = false; renderKeys() })
        } else {
            val label = when (shift) { Shift.OFF -> "⇧"; Shift.ONCE -> "⬆"; Shift.LOCK -> "⇪" }
            r3.addView(specialKey(label, 1.5f) {
                shift = when (shift) { Shift.OFF -> Shift.ONCE; Shift.ONCE -> Shift.LOCK; Shift.LOCK -> Shift.OFF }
                renderKeys()
            })
        }
        for (c in rows[2]) r3.addView(charKey(c.toString(), 1f))
        r3.addView(backspaceKey(1.5f))
        keysArea.addView(r3)

        // Row 4: mode, switch keyboard, comma, space, period, enter
        val r4 = newRow()
        r4.addView(specialKey(if (symbols) "ABC" else "?123", 1.4f) { symbols = !symbols; renderKeys() })
        r4.addView(specialKey("🌐", 1f, onLong = { showPicker() }) { switchKeyboard() })
        r4.addView(charKey(",", 1f))
        r4.addView(specialKey("space", 4f, bgColor = keyBg) { commit(" ") })
        r4.addView(charKey(".", 1f))
        r4.addView(specialKey("⏎", 1.6f, bgColor = Color.parseColor("#5A2A40")) { enter() })
        keysArea.addView(r4)
    }

    private fun newRow() = LinearLayout(this).apply {
        orientation = LinearLayout.HORIZONTAL
        gravity = Gravity.CENTER
    }

    private fun charRow(chars: String, sidePad: Float): LinearLayout {
        val row = newRow()
        if (sidePad > 0) row.addView(View(this), LinearLayout.LayoutParams(0, dp(46), sidePad))
        for (c in chars) row.addView(charKey(c.toString(), 1f))
        if (sidePad > 0) row.addView(View(this), LinearLayout.LayoutParams(0, dp(46), sidePad))
        return row
    }

    private fun keyView(label: String, weight: Float, bgColor: Int): TextView =
        TextView(this).apply {
            text = label
            setTextColor(textCol)
            textSize = if (label.length > 1) 14f else 20f
            gravity = Gravity.CENTER
            background = rounded(bgColor, 7)
            layoutParams = LinearLayout.LayoutParams(0, dp(46), weight).apply {
                setMargins(dp(2), dp(3), dp(2), dp(3))
            }
        }

    private fun charKey(ch: String, weight: Float): TextView {
        val shown = if (!symbols && shift != Shift.OFF) ch.uppercase() else ch
        return keyView(shown, weight, keyBg).apply {
            setOnClickListener {
                it.haptic()
                commit(shown)
                if (shift == Shift.ONCE) { shift = Shift.OFF; renderKeys() }
            }
        }
    }

    private fun specialKey(
        label: String,
        weight: Float,
        bgColor: Int = keyBgSpecial,
        onLong: (() -> Unit)? = null,
        onClick: () -> Unit
    ): TextView = keyView(label, weight, bgColor).apply {
        setOnClickListener { it.haptic(); onClick() }
        if (onLong != null) setOnLongClickListener { onLong(); true }
    }

    @SuppressLint("ClickableViewAccessibility")
    private fun backspaceKey(weight: Float): TextView {
        val key = keyView("⌫", weight, keyBgSpecial)
        val repeat = object : Runnable {
            override fun run() {
                deleteOne()
                handler.postDelayed(this, 60)
            }
        }
        key.setOnTouchListener { v, ev ->
            when (ev.action) {
                MotionEvent.ACTION_DOWN -> {
                    v.haptic()
                    deleteOne()
                    handler.postDelayed(repeat, 400)
                }
                MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> {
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
            return
        }
        sendDownUpKeyEvents(KeyEvent.KEYCODE_DEL)
        scheduleLive()
    }

    private fun commit(s: String) {
        if (hintMode) {
            hintText.append(s)
            showHintPanel()
            return
        }
        currentInputConnection?.commitText(s, 1)
        if (s == " " || s == ".") autoShift()
        scheduleLive()
    }

    // ---------- Hint ----------

    private fun startHint() {
        hintMode = true
        clearLive()
        if (shift != Shift.LOCK) { shift = Shift.ONCE; renderKeys() }
        updateHintButton()
        showHintPanel()
    }

    /** Leaves hint mode and goes straight to suggestions using the hint. */
    private fun finishHint() {
        hintMode = false
        updateHintButton()
        autoShift()
        onSuggest()
    }

    private fun cancelHint() {
        hintMode = false
        hintText.setLength(0)
        updateHintButton()
        hidePanel()
        autoShift()
    }

    private fun updateHintButton() {
        hintBtn.text = when {
            hintMode -> "✓ Done"
            hintText.isNotBlank() -> "✎ Hint ✓"
            else -> "✎ Hint"
        }
        hintBtn.background = rounded(
            if (hintMode || hintText.isNotBlank()) Color.parseColor("#3D5A80") else keyBgSpecial, 20
        )
    }

    private fun showHintPanel() {
        panel.removeAllViews()
        panel.visibility = View.VISIBLE
        panel.addView(TextView(this).apply {
            text = "What should the reply say or do? Type it below. It won't go into the chat."
            setTextColor(subText)
            textSize = 12f
            setPadding(dp(6), 0, dp(6), dp(4))
        })
        val row = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }
        row.addView(TextView(this).apply {
            text = if (hintText.isEmpty()) "e.g. ask her out for Friday" else "$hintText▏"
            setTextColor(if (hintText.isEmpty()) Color.GRAY else textCol)
            textSize = 15f
            maxLines = 3
            setPadding(dp(12), dp(9), dp(12), dp(9))
            background = rounded(Color.parseColor("#2E2E38"), 12)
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
                setTextColor(if (loading) subText else textCol)
                textSize = 14f
                maxLines = 1
                maxWidth = dp(260)
                ellipsize = TextUtils.TruncateAt.END
                setPadding(dp(12), dp(7), dp(12), dp(7))
                background = rounded(Color.parseColor("#2E2E38"), 16)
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
    }

    private fun enter() {
        if (hintMode) { finishHint(); return }
        val ic = currentInputConnection ?: return
        val ei = currentInputEditorInfo
        val action = (ei?.imeOptions ?: 0) and EditorInfo.IME_MASK_ACTION
        val noEnterAction = ((ei?.imeOptions ?: 0) and EditorInfo.IME_FLAG_NO_ENTER_ACTION) != 0
        val multiLine = ((ei?.inputType ?: 0) and android.text.InputType.TYPE_TEXT_FLAG_MULTI_LINE) != 0
        if (!multiLine && !noEnterAction &&
            action != EditorInfo.IME_ACTION_NONE && action != EditorInfo.IME_ACTION_UNSPECIFIED
        ) {
            ic.performEditorAction(action)
        } else {
            ic.commitText("\n", 1)
            autoShift()
        }
    }

    private fun autoShift() {
        if (!::keysArea.isInitialized || symbols || shift == Shift.LOCK || hintMode) return
        val ic = currentInputConnection ?: return
        val ei = currentInputEditorInfo ?: return
        val caps = ic.getCursorCapsMode(ei.inputType) != 0
        val wanted = if (caps) Shift.ONCE else Shift.OFF
        if (wanted != shift) {
            shift = wanted
            renderKeys()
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
        setTextColor(textCol)
        textSize = 14f
        gravity = Gravity.CENTER
        setPadding(dp(10), dp(4), dp(10), dp(4))
        background = rounded(keyBgSpecial, 12)
        setOnClickListener { it.haptic(); onClick() }
        layoutParams = LinearLayout.LayoutParams(
            ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT
        ).apply { marginStart = dp(4) }
    }

    private fun rounded(color: Int, radiusDp: Int) = GradientDrawable().apply {
        setColor(color)
        cornerRadius = dp(radiusDp).toFloat()
    }

    private fun dp(v: Int): Int =
        TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_DIP, v.toFloat(), resources.displayMetrics).toInt()

    private fun View.haptic() {
        performHapticFeedback(HapticFeedbackConstants.KEYBOARD_TAP)
    }
}
