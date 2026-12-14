package com.megatey.flirtkey

import android.app.Activity
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.net.Uri
import android.os.Bundle
import android.provider.Settings
import android.text.InputType
import android.util.TypedValue
import android.view.Gravity
import android.view.ViewGroup
import android.view.inputmethod.InputMethodManager
import android.widget.Button
import android.widget.CheckBox
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.RadioButton
import android.widget.RadioGroup
import android.widget.ScrollView
import android.widget.SeekBar
import android.widget.TextView
import android.widget.Toast

class MainActivity : Activity() {

    private lateinit var keyboardStatus: TextView
    private lateinit var readerStatus: TextView
    private lateinit var keyInput: EditText
    private lateinit var aboutInput: EditText
    private lateinit var modelGroup: RadioGroup
    private lateinit var engineGroup: RadioGroup
    private lateinit var liveCheck: CheckBox
    private lateinit var geminiKeyInput: EditText
    private lateinit var geminiModelInput: EditText
    private lateinit var themeGroup: RadioGroup
    private lateinit var vibrateCheck: CheckBox
    private lateinit var soundCheck: CheckBox
    private lateinit var popupCheck: CheckBox
    private lateinit var wordsCheck: CheckBox
    private lateinit var numberRowCheck: CheckBox
    private lateinit var clipCheck: CheckBox
    private lateinit var shotCheck: CheckBox
    private lateinit var shotStatus: TextView
    private lateinit var typingGroup: RadioGroup
    private lateinit var layoutGroup: RadioGroup
    private lateinit var heightGroup: RadioGroup
    private lateinit var trailCheck: CheckBox
    private lateinit var autocorrectCheck: CheckBox
    private lateinit var periodCheck: CheckBox
    private lateinit var emojiPredictCheck: CheckBox
    private lateinit var hintsCheck: CheckBox
    private lateinit var longPressBar: SeekBar
    private lateinit var volumeBar: SeekBar
    private lateinit var strengthBar: SeekBar
    private lateinit var statsText: TextView

    private val bg = Color.parseColor("#141418")
    private val card = Color.parseColor("#22222A")
    private val accent = Color.parseColor("#E91E63")
    private val sub = Color.parseColor("#B8B8C4")

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        window.statusBarColor = bg

        val col = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(18), dp(24), dp(18), dp(40))
        }

        col.addView(text("💘 FlirtKey", 28f, Color.WHITE, bold = true))
        col.addView(text("AI reply ideas for your WhatsApp chats.", 15f, sub).withBottom(16))

        // Step 1: engine
        val s0 = section(col, "1. Which AI writes the ✨ Suggest ideas?")
        engineGroup = RadioGroup(this)
        engineGroup.addView(radio("Gemini (free, daily limit)", 11))
        engineGroup.addView(radio("Claude API (needs paid credit)", 12))
        engineGroup.check(if (Prefs.engine(this) == Prefs.ENGINE_CLAUDE) 12 else 11)
        s0.addView(engineGroup)
        s0.addView(text(
            "The orange \"Claude ↗\" button on the keyboard always works with your Claude app subscription, whichever you pick here.",
            13f, sub
        ))

        // Step 2: Gemini key
        val sg = section(col, "2. Free Gemini API key")
        sg.addView(text(
            "Sign in at aistudio.google.com with your Google account and tap \"Create API key\". No card needed.\n\n" +
                "Note: on Google's free tier, Google may use what you send (including the other person's messages) to improve its products.",
            13f, sub
        ))
        geminiKeyInput = EditText(this).apply {
            hint = "AIza..."
            setText(Prefs.geminiKey(this@MainActivity))
            inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_VARIATION_PASSWORD
            setTextColor(Color.WHITE)
            setHintTextColor(Color.GRAY)
            isSingleLine = true
        }
        sg.addView(geminiKeyInput)
        sg.addView(button("Get a free Gemini key", outline = true) {
            startActivity(Intent(Intent.ACTION_VIEW, Uri.parse("https://aistudio.google.com/apikey")))
        })
        sg.addView(text("Gemini model (change only if you get a \"model not found\" error):", 12f, sub).withTop(10))
        geminiModelInput = EditText(this).apply {
            setText(Prefs.geminiModel(this@MainActivity))
            setTextColor(Color.WHITE)
            isSingleLine = true
        }
        sg.addView(geminiModelInput)

        // Step 3: Claude API key
        val s1 = section(col, "3. Claude API key (optional, paid)")
        s1.addView(text("Only needed if you pick Claude API above. Get one at console.anthropic.com → API Keys and add credit. This is billed separately from a Claude app subscription.", 13f, sub))
        keyInput = EditText(this).apply {
            hint = "sk-ant-..."
            setText(Prefs.apiKey(this@MainActivity))
            inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_VARIATION_PASSWORD
            setTextColor(Color.WHITE)
            setHintTextColor(Color.GRAY)
            isSingleLine = true
        }
        s1.addView(keyInput)
        s1.addView(button("Open Anthropic console", outline = true) {
            startActivity(Intent(Intent.ACTION_VIEW, Uri.parse("https://console.anthropic.com/settings/keys")))
        })

        s1.addView(text("Claude model:", 12f, sub).withTop(10))
        modelGroup = RadioGroup(this)
        val fast = radio("Fast (Claude Haiku) — recommended", 1)
        val smart = radio("Smarter (Claude Sonnet) — a bit slower", 2)
        modelGroup.addView(fast)
        modelGroup.addView(smart)
        modelGroup.check(if (Prefs.model(this) == Prefs.MODEL_SMART) 2 else 1)
        s1.addView(modelGroup)

        // Step 4: about me
        val s3 = section(col, "4. About you & typing suggestions")
        s3.addView(text("Helps the replies sound like you. E.g. \"I'm 26, from Lagos. I text short, use Pidgin sometimes, not too many emojis.\"", 13f, sub))
        aboutInput = EditText(this).apply {
            setText(Prefs.aboutMe(this@MainActivity))
            hint = "How you text…"
            minLines = 3
            gravity = Gravity.TOP
            setTextColor(Color.WHITE)
            setHintTextColor(Color.GRAY)
        }
        s3.addView(aboutInput)
        liveCheck = CheckBox(this).apply {
            text = "Suggest ways to finish my message while I type (uses more of the free daily limit)"
            setTextColor(Color.WHITE)
            isChecked = Prefs.liveSuggest(this@MainActivity)
        }
        s3.addView(liveCheck, LinearLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT
        ).apply { topMargin = dp(10) })

        // Keyboard look & feel
        val sk = section(col, "Keyboard look & feel")
        sk.addView(text("Theme:", 12f, sub))
        themeGroup = RadioGroup(this)
        Prefs.THEMES.forEachIndexed { i, th -> themeGroup.addView(radio(Prefs.THEME_NAMES[th] ?: th, 60 + i)) }
        sk.addView(themeGroup)
        sk.addView(button("🖼 Use my photo as the keyboard background", outline = true) {
            startActivityForResult(Intent(Intent.ACTION_GET_CONTENT).setType("image/*"), REQ_PHOTO)
        })
        sk.addView(text("Keyboard size:", 12f, sub).withTop(10))
        heightGroup = RadioGroup(this).apply { orientation = RadioGroup.HORIZONTAL }
        Prefs.KEY_HEIGHTS.forEachIndexed { i, _ -> heightGroup.addView(radio(Prefs.KEY_HEIGHT_NAMES[i], 50 + i)) }
        sk.addView(heightGroup)
        vibrateCheck = checkBox("Vibrate on key press", Prefs.vibrate(this))
        soundCheck = checkBox("Sound on key press (follows your phone's volume and silent mode)", Prefs.sound(this))
        popupCheck = checkBox("Show the letter in a bubble when pressed", Prefs.keyPopup(this))
        wordsCheck = checkBox("Word suggestions while typing", Prefs.wordSuggest(this))
        numberRowCheck = checkBox("Number row on top", Prefs.numberRow(this))
        listOf(vibrateCheck, soundCheck, popupCheck, wordsCheck, numberRowCheck).forEach { sk.addView(it) }
        volumeBar = slider(sk, "Key sound volume", 0, 100, Prefs.soundVolume(this), "%")
        strengthBar = slider(sk, "Vibration strength", 0, 100, Prefs.vibrateStrength(this), "%")
        sk.addView(text("Tip: tap ＋ at the left of the word bar for the toolbar: emoji, clipboard, text editing, translate, one-handed mode, size, themes, incognito and voice typing.", 13f, sub).withTop(6))

        // Typing, SwiftKey-style
        val st = section(col, "Typing")
        st.addView(text("How to type:", 12f, sub))
        typingGroup = RadioGroup(this)
        typingGroup.addView(radio("Swipe typing: slide across the letters to write a word", 31))
        typingGroup.addView(radio("Gestures: swipe left = delete word, down = hide keyboard, up = capital", 32))
        typingGroup.addView(radio("Tap only", 33))
        typingGroup.check(when (Prefs.typingMode(this)) {
            Prefs.TYPING_GESTURES -> 32
            Prefs.TYPING_TAP -> 33
            else -> 31
        })
        st.addView(typingGroup)
        trailCheck = checkBox("Show the swipe trail", Prefs.swipeTrail(this))
        autocorrectCheck = checkBox("Autocorrect typos when you press space (backspace undoes it)", Prefs.autocorrect(this))
        periodCheck = checkBox("Double-tap space for a full stop", Prefs.quickPeriod(this))
        emojiPredictCheck = checkBox("Suggest emojis for words", Prefs.emojiPredict(this))
        hintsCheck = checkBox("Show symbols on keys (long-press a letter for symbols and accents)", Prefs.keyHints(this))
        listOf(trailCheck, autocorrectCheck, periodCheck, emojiPredictCheck, hintsCheck).forEach { st.addView(it) }
        longPressBar = slider(st, "Long-press delay", 150, 1000, Prefs.longPressMs(this), " ms")
        st.addView(text("Layout:", 12f, sub).withTop(10))
        layoutGroup = RadioGroup(this).apply { orientation = RadioGroup.HORIZONTAL }
        KeyLayouts.LAYOUTS.keys.forEachIndexed { i, l -> layoutGroup.addView(radio(KeyLayouts.NAMES[l] ?: l, 40 + i)) }
        layoutGroup.check(40 + KeyLayouts.LAYOUTS.keys.indexOf(Prefs.layout(this)).coerceAtLeast(0))
        st.addView(layoutGroup)
        st.addView(text("Other tricks: slide on the space bar to move the cursor, swipe left from ⌫ to delete words, hold space to change keyboard.", 13f, sub).withTop(6))

        // Stats
        val ss = section(col, "Your typing stats")
        statsText = text("", 14f, Color.WHITE)
        ss.addView(statsText)
        ss.addView(button("Reset stats", outline = true) { Stats.reset(this); refreshStats() })

        // Clipboard
        val sc = section(col, "Clipboard")
        sc.addView(text("Tap 📋 on the keyboard to see what you copied and paste it again. Just-copied text or a new screenshot also shows in the word bar for one-tap paste. Everything stays on your phone.", 13f, sub))
        clipCheck = checkBox("Keep clipboard history", Prefs.clipHistory(this))
        shotCheck = checkBox("Copy screenshots to the clipboard", Prefs.screenshotClips(this))
        sc.addView(clipCheck)
        sc.addView(shotCheck)
        shotStatus = text("", 14f, Color.WHITE).withTop(6)
        sc.addView(shotStatus)
        sc.addView(button("Allow access to screenshots", outline = true) {
            if (ScreenshotWatcher.hasPermission(this)) {
                Toast.makeText(this, "Already allowed", Toast.LENGTH_SHORT).show()
            } else {
                requestPermissions(arrayOf(ScreenshotWatcher.permission()), 7)
            }
        })
        sc.addView(text("If your phone asks, pick \"Allow all\" (not \"Select photos\"), or new screenshots won't be seen. If it no longer asks, allow Photos in App info → Permissions.", 12f, sub).withTop(6))

        col.addView(button("Save settings") { save() }.withTop(8))

        // Step 4: keyboard
        val s4 = section(col, "5. Turn on the keyboard")
        keyboardStatus = text("", 14f, Color.WHITE)
        s4.addView(keyboardStatus)
        s4.addView(button("Enable FlirtKey keyboard", outline = true) {
            startActivity(Intent(Settings.ACTION_INPUT_METHOD_SETTINGS))
        })
        s4.addView(button("Switch to FlirtKey now", outline = true) {
            (getSystemService(Context.INPUT_METHOD_SERVICE) as InputMethodManager).showInputMethodPicker()
        })

        // Step 5: chat reading
        val s5 = section(col, "6. Turn on chat reading")
        readerStatus = text("", 14f, Color.WHITE)
        s5.addView(readerStatus)
        s5.addView(text(
            "Settings → Accessibility → Installed apps (or Downloaded apps) → FlirtKey chat reader → On.\n\n" +
                "If the switch is greyed out (\"Restricted setting\"): open App info for FlirtKey below, tap ⋮ (top right) → \"Allow restricted settings\", then try again.\n\n" +
                "It only reads WhatsApp, only when you tap ✨ Suggest, and stores nothing.",
            13f, sub
        ))
        s5.addView(button("Open Accessibility settings", outline = true) {
            startActivity(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS))
        })
        s5.addView(button("Open FlirtKey App info", outline = true) {
            startActivity(Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.parse("package:$packageName")))
        })

        // Step 6: try it
        val s6 = section(col, "7. Try it")
        s6.addView(text("In a WhatsApp chat, tap the message box, pick a tone, then tap ✨ Suggest. Want a specific kind of reply? Tap ✎ Hint first, type what it should say (e.g. \"ask her out for Friday\"), then tap ✨ Go. Tap an idea to put it in the box, edit if you like, then send. Or tap \"Claude ↗\" to send the chat to your Claude app, copy a reply there, come back and tap Paste. Tap 😊 for emojis and 🌐 to go back to your normal keyboard.", 13f, sub))
        s6.addView(EditText(this).apply {
            hint = "Test the keyboard here"
            setTextColor(Color.WHITE)
            setHintTextColor(Color.GRAY)
        })

        val scroll = ScrollView(this).apply {
            setBackgroundColor(bg)
            addView(col)
        }
        setContentView(scroll)
    }

    override fun onResume() {
        super.onResume()
        // The keyboard's toolbar can change these, so show the current values.
        themeGroup.check(60 + Prefs.THEMES.indexOf(Prefs.theme(this)).coerceAtLeast(0))
        heightGroup.check(50 + Prefs.KEY_HEIGHTS.indexOf(Prefs.keyHeight(this)).let { if (it < 0) 1 else it })
        refreshStatus()
        refreshStats()
    }

    private fun refreshStats() {
        fun n(k: String) = Stats.get(this, k)
        val metres = n(Stats.SWIPE_MM) / 1000.0
        statsText.text = buildString {
            append("⌨️ Letters tapped: ${n(Stats.KEYS)}\n")
            append("📝 Words typed: ${n(Stats.WORDS)}\n")
            append("〰️ Words swiped: ${n(Stats.SWIPED)} (${String.format("%.1f", metres)} m of swiping)\n")
            append("✅ Typos fixed: ${n(Stats.CORRECTED)}\n")
            append("💡 Suggestions used: ${n(Stats.PREDICTED)}\n")
            append("⚡ Keystrokes saved: ${n(Stats.SAVED)}\n")
            append("😊 Emojis sent: ${n(Stats.EMOJIS)}")
        }
    }

    @Deprecated("Deprecated in Java")
    override fun onActivityResult(requestCode: Int, resultCode: Int, data: Intent?) {
        super.onActivityResult(requestCode, resultCode, data)
        if (requestCode != REQ_PHOTO || resultCode != RESULT_OK) return
        val uri = data?.data ?: return
        if (savePhoto(uri)) {
            Prefs.setTheme(this, Prefs.THEME_PHOTO)
            themeGroup.check(60 + Prefs.THEMES.indexOf(Prefs.THEME_PHOTO))
            Toast.makeText(this, "Photo set as your keyboard background", Toast.LENGTH_SHORT).show()
        } else {
            Toast.makeText(this, "Couldn't open that picture", Toast.LENGTH_SHORT).show()
        }
    }

    /** Saves a smaller copy of the picture for the keyboard background. */
    private fun savePhoto(uri: Uri): Boolean = try {
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        contentResolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, bounds) }
        var sample = 1
        while (bounds.outWidth / (sample * 2) >= 1080) sample *= 2
        val bmp = contentResolver.openInputStream(uri)?.use {
            BitmapFactory.decodeStream(it, null, BitmapFactory.Options().apply { inSampleSize = sample })
        }
        if (bmp == null) false else {
            Prefs.photoFile(this).outputStream().use { bmp.compress(Bitmap.CompressFormat.JPEG, 85, it) }
            true
        }
    } catch (_: Exception) { false }

    private fun slider(parent: LinearLayout, label: String, min: Int, max: Int, value: Int, unit: String): SeekBar {
        val tv = text("$label: $value$unit", 14f, Color.WHITE).withTop(8)
        parent.addView(tv)
        val bar = SeekBar(this).apply {
            this.max = max - min
            progress = (value - min).coerceIn(0, max - min)
            setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener {
                override fun onProgressChanged(s: SeekBar?, p: Int, fromUser: Boolean) { tv.text = "$label: ${p + min}$unit" }
                override fun onStartTrackingTouch(s: SeekBar?) {}
                override fun onStopTrackingTouch(s: SeekBar?) {}
            })
        }
        parent.addView(bar)
        return bar
    }

    companion object {
        private const val REQ_PHOTO = 9
    }

    private fun save(showToast: Boolean = true) {
        Prefs.setEngine(this, if (engineGroup.checkedRadioButtonId == 12) Prefs.ENGINE_CLAUDE else Prefs.ENGINE_GEMINI)
        Prefs.setGeminiKey(this, geminiKeyInput.text.toString())
        Prefs.setGeminiModel(this, geminiModelInput.text.toString())
        Prefs.setApiKey(this, keyInput.text.toString())
        Prefs.setModel(this, if (modelGroup.checkedRadioButtonId == 2) Prefs.MODEL_SMART else Prefs.MODEL_FAST)
        Prefs.setAboutMe(this, aboutInput.text.toString())
        Prefs.setLiveSuggest(this, liveCheck.isChecked)
        Prefs.THEMES.getOrNull(themeGroup.checkedRadioButtonId - 60)?.let { th ->
            if (th != Prefs.THEME_PHOTO || Prefs.photoFile(this).exists()) Prefs.setTheme(this, th)
        }
        Prefs.KEY_HEIGHTS.getOrNull(heightGroup.checkedRadioButtonId - 50)?.let { Prefs.setKeyHeight(this, it) }
        Prefs.setTypingMode(this, when (typingGroup.checkedRadioButtonId) {
            32 -> Prefs.TYPING_GESTURES
            33 -> Prefs.TYPING_TAP
            else -> Prefs.TYPING_SWIPE
        })
        KeyLayouts.LAYOUTS.keys.toList().getOrNull(layoutGroup.checkedRadioButtonId - 40)?.let { Prefs.setLayout(this, it) }
        Prefs.setSwipeTrail(this, trailCheck.isChecked)
        Prefs.setAutocorrect(this, autocorrectCheck.isChecked)
        Prefs.setQuickPeriod(this, periodCheck.isChecked)
        Prefs.setEmojiPredict(this, emojiPredictCheck.isChecked)
        Prefs.setKeyHints(this, hintsCheck.isChecked)
        Prefs.setLongPressMs(this, longPressBar.progress + 150)
        Prefs.setSoundVolume(this, volumeBar.progress)
        Prefs.setVibrateStrength(this, strengthBar.progress)
        Prefs.setVibrate(this, vibrateCheck.isChecked)
        Prefs.setSound(this, soundCheck.isChecked)
        Prefs.setKeyPopup(this, popupCheck.isChecked)
        Prefs.setWordSuggest(this, wordsCheck.isChecked)
        Prefs.setNumberRow(this, numberRowCheck.isChecked)
        Prefs.setClipHistory(this, clipCheck.isChecked)
        Prefs.setScreenshotClips(this, shotCheck.isChecked)
        if (showToast) Toast.makeText(this, "Saved", Toast.LENGTH_SHORT).show()
    }

    override fun onRequestPermissionsResult(requestCode: Int, permissions: Array<out String>, grantResults: IntArray) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults)
        refreshStatus()
    }

    override fun onPause() {
        super.onPause()
        // Keep what was typed even if the user forgets to tap Save.
        if (::keyInput.isInitialized) save(showToast = false)
    }

    private fun refreshStatus() {
        val imm = getSystemService(Context.INPUT_METHOD_SERVICE) as InputMethodManager
        val kbOn = imm.enabledInputMethodList.any { it.packageName == packageName }
        keyboardStatus.text = if (kbOn) "✅ Keyboard is enabled" else "⚪ Keyboard is not enabled yet"

        val enabled = Settings.Secure.getString(contentResolver, Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES).orEmpty()
        val readerOn = enabled.contains("$packageName/")
        readerStatus.text = if (readerOn) "✅ Chat reading is on" else "⚪ Chat reading is off"

        shotStatus.text = if (ScreenshotWatcher.hasPermission(this)) "✅ Screenshot access allowed"
        else "⚪ Screenshot access not allowed yet"
    }

    // ---------- UI helpers ----------

    private fun section(parent: LinearLayout, title: String): LinearLayout {
        val box = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(14), dp(12), dp(14), dp(12))
            background = GradientDrawable().apply { setColor(card); cornerRadius = dp(14).toFloat() }
        }
        box.addView(text(title, 17f, Color.WHITE, bold = true).withBottom(6))
        parent.addView(box, LinearLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT
        ).apply { topMargin = dp(12) })
        return box
    }

    private fun text(s: String, size: Float, color: Int, bold: Boolean = false) = TextView(this).apply {
        text = s
        textSize = size
        setTextColor(color)
        if (bold) setTypeface(typeface, Typeface.BOLD)
    }

    private fun checkBox(label: String, value: Boolean) = CheckBox(this).apply {
        text = label
        setTextColor(Color.WHITE)
        isChecked = value
    }

    private fun radio(label: String, id: Int) = RadioButton(this).apply {
        this.id = id
        text = label
        setTextColor(Color.WHITE)
    }

    private fun button(label: String, outline: Boolean = false, onClick: () -> Unit) = Button(this).apply {
        text = label
        isAllCaps = false
        setTextColor(Color.WHITE)
        background = GradientDrawable().apply {
            cornerRadius = dp(10).toFloat()
            if (outline) {
                setColor(Color.TRANSPARENT)
                setStroke(dp(1), accent)
            } else {
                setColor(accent)
            }
        }
        setOnClickListener { onClick() }
        layoutParams = LinearLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT
        ).apply { topMargin = dp(8) }
    }

    private fun <T : android.view.View> T.withBottom(d: Int): T = apply { setPadding(paddingLeft, paddingTop, paddingRight, dp(d)) }
    private fun <T : android.view.View> T.withTop(d: Int): T = apply {
        val lp = (layoutParams as? LinearLayout.LayoutParams) ?: LinearLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT
        )
        lp.topMargin = dp(d)
        layoutParams = lp
    }

    private fun dp(v: Int): Int =
        TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_DIP, v.toFloat(), resources.displayMetrics).toInt()
}
