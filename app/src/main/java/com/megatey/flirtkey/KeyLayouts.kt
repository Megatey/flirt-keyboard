package com.megatey.flirtkey

/** Letter layouts, the small symbols shown on keys, and long-press alternatives. */
object KeyLayouts {

    val LAYOUTS: Map<String, List<String>> = linkedMapOf(
        "qwerty" to listOf("qwertyuiop", "asdfghjkl", "zxcvbnm"),
        "qwertz" to listOf("qwertzuiop", "asdfghjkl", "yxcvbnm"),
        "azerty" to listOf("azertyuiop", "qsdfghjklm", "wxcvbn"),
        "colemak" to listOf("qwfpgjluy'", "arstdhneio", "zxcvbkm"),
    )

    val NAMES = mapOf("qwerty" to "QWERTY", "qwertz" to "QWERTZ", "azerty" to "AZERTY", "colemak" to "Colemak")

    fun rows(layout: String): List<String> = LAYOUTS[layout] ?: LAYOUTS.getValue("qwerty")

    /** Symbol shown in the corner of a letter key (long-press types it), like SwiftKey. */
    private val SYMBOLS = mapOf(
        'a' to "@", 's' to "#", 'd' to "₦", 'f' to "&", 'g' to "*", 'h' to "-", 'j' to "+", 'k' to "(", 'l' to ")",
        'z' to "_", 'x' to "$", 'c' to "\"", 'v' to "'", 'b' to ":", 'n' to ";", 'm' to "/",
    )

    private val ACCENTS = mapOf(
        'a' to "àáâäæãåā", 'c' to "çćč", 'e' to "èéêëēęė", 'i' to "ìíîïī", 'n' to "ñń",
        'o' to "òóôöõøōœ", 's' to "ßśš", 'u' to "ùúûüū", 'y' to "ýÿ", 'z' to "žźż", 'l' to "ł", 'g' to "ğ",
    )

    const val DIGITS = "1234567890"

    /** The corner hint: digits on the top row, symbols elsewhere. */
    fun hint(ch: Char, row: Int, index: Int): String? =
        if (row == 0 && index < DIGITS.length) DIGITS[index].toString() else SYMBOLS[ch]

    /** What long-pressing a letter offers: its hint first, then accented letters. */
    fun alternates(ch: Char, row: Int, index: Int): List<String> {
        val out = ArrayList<String>()
        hint(ch, row, index)?.let { out.add(it) }
        ACCENTS[ch]?.forEach { out.add(it.toString()) }
        return out
    }

    val PERIOD_ALTS = listOf(".", ",", "?", "!", "'", "\"", ":", ";", "-", "…")
    val COMMA_ALTS = listOf(",", ";", ":", "😊")
}
