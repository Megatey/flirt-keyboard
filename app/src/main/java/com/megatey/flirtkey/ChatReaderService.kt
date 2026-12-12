package com.megatey.flirtkey

import android.accessibilityservice.AccessibilityService
import android.content.Intent
import android.graphics.Rect
import android.view.accessibility.AccessibilityEvent
import android.view.accessibility.AccessibilityNodeInfo
import android.view.accessibility.AccessibilityWindowInfo

data class ChatLine(val speaker: String, val text: String)
data class ChatSnapshot(val contact: String?, val lines: List<ChatLine>)

/**
 * Reads the WhatsApp chat that is visible on screen, only when the keyboard asks for it.
 * It stores nothing.
 */
class ChatReaderService : AccessibilityService() {

    override fun onServiceConnected() {
        instance = this
    }

    override fun onAccessibilityEvent(event: AccessibilityEvent?) {
        // Nothing to do here: the chat is read on demand.
    }

    override fun onInterrupt() {}

    override fun onUnbind(intent: Intent?): Boolean {
        if (instance === this) instance = null
        return super.onUnbind(intent)
    }

    override fun onDestroy() {
        if (instance === this) instance = null
        super.onDestroy()
    }

    fun readChat(): ChatSnapshot? {
        val root = findWhatsAppRoot() ?: return null
        val snap = ChatParser.parse(root, resources.displayMetrics.widthPixels)
        return if (snap.lines.isEmpty()) null else snap
    }

    private fun findWhatsAppRoot(): AccessibilityNodeInfo? {
        try {
            for (w in windows) {
                if (w.type != AccessibilityWindowInfo.TYPE_APPLICATION) continue
                val r = w.root ?: continue
                val pkg = r.packageName?.toString() ?: continue
                if (pkg in WHATSAPP) return r
            }
        } catch (_: Exception) {
        }
        val r = rootInActiveWindow ?: return null
        val pkg = r.packageName?.toString() ?: return null
        return if (pkg in WHATSAPP) r else null
    }

    companion object {
        @Volatile
        var instance: ChatReaderService? = null
        val WHATSAPP = setOf("com.whatsapp", "com.whatsapp.w4b")
    }
}

object ChatParser {
    private val SKIP_ID_SUFFIXES = listOf(
        ":id/date", ":id/status", ":id/entry", ":id/conversation_contact_status",
        ":id/name_in_group_tv"
    )

    fun parse(root: AccessibilityNodeInfo, screenWidth: Int): ChatSnapshot {
        var contact: String? = null
        val messages = mutableListOf<Pair<Rect, String>>()
        val fallback = mutableListOf<Pair<Rect, String>>()
        // Tick icons (sent/delivered/read) only appear on your own messages.
        val ticks = mutableListOf<Rect>()

        walk(root, 0) { n ->
            val id = n.viewIdResourceName.orEmpty()
            if (id.endsWith(":id/status")) {
                val tr = Rect()
                n.getBoundsInScreen(tr)
                ticks += tr
                return@walk
            }
            val text = n.text?.toString()?.trim().orEmpty()
            if (text.isEmpty()) return@walk
            val r = Rect()
            n.getBoundsInScreen(r)
            when {
                id.endsWith(":id/conversation_contact_name") -> contact = text
                id.endsWith(":id/message_text") -> messages += r to text
                !n.isEditable && SKIP_ID_SUFFIXES.none { id.endsWith(it) } && r.top > 0 ->
                    fallback += r to text
            }
        }

        val source = if (messages.isNotEmpty()) messages else fallback
        val lines = source
            .sortedBy { it.first.top }
            .map { (r, t) -> ChatLine(if (isMine(r, ticks, screenWidth)) "Me" else "Them", t) }
            .filter { it.text != contact }
            .takeLast(30)

        return ChatSnapshot(contact, lines)
    }

    /**
     * Your bubbles (green) sit on the right with a gap on the left; theirs start at the left edge.
     * The text inside a bubble is only as wide as the words, so we look at where the text STARTS,
     * not its centre. A tick icon just below/beside the text also means it's yours.
     */
    private fun isMine(r: Rect, ticks: List<Rect>, screenWidth: Int): Boolean {
        val hasTick = ticks.any { t ->
            t.top >= r.top - 10 && t.top <= r.bottom + 40 && t.left >= r.left
        }
        if (hasTick) return true
        return r.left > screenWidth * 0.15
    }

    private fun walk(n: AccessibilityNodeInfo?, depth: Int, f: (AccessibilityNodeInfo) -> Unit) {
        if (n == null || depth > 60) return
        f(n)
        for (i in 0 until n.childCount) {
            walk(n.getChild(i), depth + 1, f)
        }
    }
}
