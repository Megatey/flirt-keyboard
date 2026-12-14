package com.megatey.flirtkey

import android.content.Context
import java.io.File

/**
 * Offline word suggestions: an English word list bundled in assets/words.txt
 * (word<TAB>frequency score), plus words and word pairs learned from what you type.
 * Nothing leaves the phone.
 */
object WordPredictor {

    @Volatile private var loaded = false
    @Volatile private var loading = false

    private var dict: HashMap<String, Int> = HashMap()
    private var sorted: Array<String> = emptyArray()

    private val learned = HashMap<String, Int>()
    private val pairs = HashMap<String, HashMap<String, Int>>()
    private var dirty = false
    private var learnedFile: File? = null

    private val STARTERS = listOf("I", "Hey", "Hi")

    /** Misspellings so common they're in the word list, so always fixed. */
    private val MISSPELLINGS = mapOf(
        "teh" to "the", "hte" to "the", "adn" to "and", "taht" to "that", "waht" to "what", "jsut" to "just",
        "knwo" to "know", "yuo" to "you", "tommorow" to "tomorrow", "tomorow" to "tomorrow", "tommorrow" to "tomorrow",
        "becuase" to "because", "beacuse" to "because", "recieve" to "receive", "recieved" to "received",
        "wich" to "which", "untill" to "until", "thier" to "their", "beleive" to "believe", "seperate" to "separate",
        "occured" to "occurred", "accomodate" to "accommodate", "wierd" to "weird", "freind" to "friend",
        "definately" to "definitely", "goverment" to "government", "enviroment" to "environment",
        "tounge" to "tongue", "truely" to "truly", "realy" to "really", "beautifull" to "beautiful",
        "begining" to "beginning", "wether" to "whether", "alot" to "a lot", "noone" to "no one",
        "thanx" to "thanks", "freinds" to "friends", "becasue" to "because", "srry" to "sorry", "beatiful" to "beautiful"
    )

    /** Words people type without the apostrophe. */
    private val CONTRACTIONS = mapOf(
        "i" to "i", "im" to "i'm", "ive" to "i've", "dont" to "don't", "cant" to "can't", "wont" to "won't",
        "didnt" to "didn't", "doesnt" to "doesn't", "isnt" to "isn't", "wasnt" to "wasn't", "werent" to "weren't",
        "arent" to "aren't", "havent" to "haven't", "hasnt" to "hasn't", "hadnt" to "hadn't",
        "couldnt" to "couldn't", "shouldnt" to "shouldn't", "wouldnt" to "wouldn't", "youre" to "you're",
        "youve" to "you've", "theyre" to "they're", "theyve" to "they've", "thats" to "that's",
        "whats" to "what's", "wheres" to "where's", "theres" to "there's", "aint" to "ain't", "yall" to "y'all",
        "shes" to "she's", "hes" to "he's", "itll" to "it'll", "wouldve" to "would've", "couldve" to "could've",
        "shouldve" to "should've"
    )
    private val FOLLOWERS = listOf("the", "to", "and")

    fun load(ctx: Context) {
        if (loaded || loading) return
        loading = true
        val app = ctx.applicationContext
        Thread {
            try {
                val map = HashMap<String, Int>(40000)
                app.assets.open("words.txt").bufferedReader().useLines { lines ->
                    for (line in lines) {
                        val tab = line.indexOf('\t')
                        if (tab <= 0) continue
                        map[line.substring(0, tab)] = line.substring(tab + 1).trim().toIntOrNull() ?: 0
                    }
                }
                val f = File(app.filesDir, "learned_words.txt")
                synchronized(this) {
                    learnedFile = f
                    readLearned(f)
                    dict = map
                    sorted = map.keys.toTypedArray().also { it.sort() }
                }
                loaded = true
            } catch (_: Exception) {
            } finally {
                loading = false
            }
        }.start()
    }

    private fun readLearned(f: File) {
        if (!f.exists()) return
        try {
            f.forEachLine { line ->
                val p = line.split('\t')
                if (p.size == 2) learned[p[0]] = p[1].toIntOrNull() ?: 1
                else if (p.size == 3) pairs.getOrPut(p[0]) { HashMap() }[p[1]] = p[2].toIntOrNull() ?: 1
            }
        } catch (_: Exception) {}
    }

    /** Saves learned words in the background (call when the keyboard closes). */
    fun save() {
        val f = learnedFile ?: return
        val text: String
        synchronized(this) {
            if (!dirty) return
            dirty = false
            val sb = StringBuilder()
            learned.entries.sortedByDescending { it.value }.take(3000)
                .forEach { sb.append(it.key).append('\t').append(it.value).append('\n') }
            pairs.entries.take(3000).forEach { (a, m) ->
                m.entries.sortedByDescending { it.value }.take(8)
                    .forEach { sb.append(a).append('\t').append(it.key).append('\t').append(it.value).append('\n') }
            }
            text = sb.toString()
        }
        Thread { try { f.writeText(text) } catch (_: Exception) {} }.start()
    }

    private fun isWord(w: String) = w.length in 1..24 && w.all { it.isLetter() || it == '\'' }

    /** Records a finished word (and the word before it) so it ranks higher next time. */
    fun learn(prev: String?, word: String) {
        val w = word.lowercase().trim('\'')
        if (!isWord(w) || w.length < 2) return
        synchronized(this) {
            learned[w] = (learned[w] ?: 0) + 1
            val p = prev?.lowercase()?.trim('\'')
            if (p != null && isWord(p)) {
                val m = pairs.getOrPut(p) { HashMap() }
                m[w] = (m[w] ?: 0) + 1
            }
            dirty = true
        }
    }

    /**
     * Up to [limit] suggestions, best first.
     * [prev] is the word before the one being typed (or null), [current] the partial word.
     */
    fun suggest(prev: String?, current: String, limit: Int = 3): List<String> {
        if (!loaded) return emptyList()
        val cur = current.lowercase()
        val p = prev?.lowercase()
        synchronized(this) {
            val next = p?.let { pairs[it] }
            if (cur.isEmpty()) {
                // Next-word prediction from what you've typed before.
                val fromPairs = next?.entries?.sortedByDescending { it.value }?.map { it.key }.orEmpty()
                val base = if (p == null) STARTERS else FOLLOWERS
                return (fromPairs.map { fixCase(it, "") } + base).distinctBy { it.lowercase() }.take(limit)
            }

            val scores = HashMap<String, Double>()
            fun score(w: String): Double {
                val base = dict[w] ?: 0
                val mine = learned[w] ?: 0
                if (base == 0 && mine < 2) return -1.0 // unknown word typed only once: don't suggest yet
                val pairBoost = (next?.get(w) ?: 0) * 60.0
                val own = if (base == 0) 350.0 + mine * 50.0 else mine * 40.0 // your own words (names, slang)
                return base + own + pairBoost
            }

            // Words starting with what's typed.
            var i = lowerBound(cur)
            var scanned = 0
            while (i < sorted.size && sorted[i].startsWith(cur) && scanned < 4000) {
                val w = sorted[i]
                val s = score(w)
                if (s >= 0) scores[w] = s + if (w == cur) 150 else 0
                i++; scanned++
            }
            for ((w, n) in learned) {
                if (w.startsWith(cur) && !scores.containsKey(w)) {
                    val s = score(w)
                    if (s >= 0) scores[w] = s + if (n > 0 && w == cur) 150 else 0
                }
            }

            // A few spelling fixes when there aren't many matches.
            if (cur.length >= 3 && scores.size < limit + 2) {
                for (c in edits(cur)) {
                    if (scores.containsKey(c)) continue
                    val s = score(c)
                    if (s > 0) scores[c] = s - 400 // spelling fixes rank below real completions
                }
            }

            val best = scores.entries.sortedByDescending { it.value }.map { it.key }.take(limit)
            return best.map { fixCase(it, current) }
        }
    }

    /** Every word starting with [c], with a frequency score (for swipe typing). */
    fun wordsStartingWith(c: Char): List<Pair<String, Double>> {
        if (!loaded) return emptyList()
        val first = c.lowercaseChar()
        synchronized(this) {
            val out = ArrayList<Pair<String, Double>>()
            var i = lowerBound(first.toString())
            while (i < sorted.size && sorted[i][0] == first) {
                val w = sorted[i]
                i++
                if (w != "i" && CONTRACTIONS.containsKey(w)) continue // "wasnt": offer "wasn't" instead
                out.add(w to (dict[w] ?: 0) + (learned[w] ?: 0) * 40.0)
            }
            for ((w, n) in learned) {
                if (n >= 2 && w[0] == first && !dict.containsKey(w)) out.add(w to 350.0 + n * 50.0)
            }
            return out
        }
    }

    /** A word in the dictionary, or one you've typed at least twice. */
    fun isKnown(word: String): Boolean {
        val w = word.lowercase()
        synchronized(this) { return dict.containsKey(w) || (learned[w] ?: 0) >= 2 }
    }

    /**
     * The autocorrection for a word you just finished, or null to leave it alone.
     * Only fixes words that aren't real words (one letter off), and missing apostrophes.
     */
    fun correction(prev: String?, word: String, sentenceStart: Boolean): String? {
        if (!loaded || word.isEmpty()) return null
        val l = word.lowercase()
        CONTRACTIONS[l]?.let { return fixCase(it, word).takeIf { f -> f != word } }
        MISSPELLINGS[l]?.let { return fixCase(it, word) }
        if (word.any { it.isDigit() }) return null
        if (l.length < 3) return null
        if (word[0].isUpperCase() && !sentenceStart) return null // probably a name
        if (word.length > 1 && word.all { !it.isLetter() || it.isUpperCase() }) return null // SHOUTING / acronyms
        synchronized(this) {
            if (dict.containsKey(l) || (learned[l] ?: 0) >= 1) return null
            val next = prev?.lowercase()?.let { pairs[it] }
            var best: String? = null
            var bestScore = 0.0
            for (c in edits(l)) {
                val base = dict[c] ?: continue
                val s = base + (learned[c] ?: 0) * 40.0 + (next?.get(c) ?: 0) * 60.0
                if (s > bestScore) { bestScore = s; best = c }
            }
            if (best == null || bestScore < 250) return null
            return fixCase(best, word)
        }
    }

    private fun lowerBound(key: String): Int {
        var lo = 0
        var hi = sorted.size
        while (lo < hi) {
            val mid = (lo + hi) ushr 1
            if (sorted[mid] < key) lo = mid + 1 else hi = mid
        }
        return lo
    }

    private fun edits(w: String): Set<String> {
        val letters = "abcdefghijklmnopqrstuvwxyz"
        val out = HashSet<String>()
        for (i in 0..w.length) {
            if (i < w.length) out.add(w.removeRange(i, i + 1))                               // delete
            if (i < w.length - 1) out.add(w.substring(0, i) + w[i + 1] + w[i] + w.substring(i + 2)) // swap
            for (c in letters) {
                if (i < w.length) out.add(w.substring(0, i) + c + w.substring(i + 1))        // replace
                out.add(w.substring(0, i) + c + w.substring(i))                               // insert
            }
        }
        out.remove(w)
        return out
    }

    /** Matches the capitals of what was typed, and always writes "I", "I'm", etc. */
    private fun fixCase(word: String, typed: String): String {
        if (word == "i" || word.startsWith("i'")) return "I" + word.substring(1)
        return when {
            typed.length > 1 && typed.all { !it.isLetter() || it.isUpperCase() } -> word.uppercase()
            typed.isNotEmpty() && typed[0].isUpperCase() -> word.replaceFirstChar { it.uppercase() }
            else -> word
        }
    }
}
