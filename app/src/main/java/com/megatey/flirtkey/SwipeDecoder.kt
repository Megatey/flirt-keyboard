package com.megatey.flirtkey

import kotlin.math.abs
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min

/**
 * Swipe typing (like SwiftKey Flow): turns the path your finger drew over the
 * letters into the most likely words.
 *
 * For each dictionary word that starts near where the swipe started and ends near
 * where it stopped, it measures how closely the path passes over the word's letters
 * in order, how much the path wanders away from the word's shape, and how common
 * the word is. Lowest cost wins.
 */
object SwipeDecoder {

    class P(val x: Float, val y: Float)

    private const val SAMPLES = 48
    private const val INF = 1e18

    /**
     * @param raw the finger path, in the same coordinates as [keys]
     * @param keys centre of each letter key
     * @param keyW width of one key, in the same units
     * @param words dictionary words starting with a letter, with a frequency score (about 0–1000)
     */
    fun decode(
        raw: List<P>,
        keys: Map<Char, P>,
        keyW: Float,
        words: (Char) -> List<Pair<String, Double>>,
        limit: Int = 3
    ): List<String> {
        if (raw.size < 2 || keys.isEmpty() || keyW <= 0f) return emptyList()
        val pts = resample(raw, SAMPLES)
        val pathLen = length(raw)
        val starts = nearest(keys, pts.first(), keyW * 1.25f, 3)
        val ends = nearest(keys, pts.last(), keyW * 1.4f, 4).toSet()
        if (starts.isEmpty() || ends.isEmpty()) return emptyList()

        val scored = HashMap<String, Double>()
        for (s in starts) {
            for ((word, freq) in words(s)) {
                val letters = word.lowercase().filter { it.isLetter() }
                if (letters.length < 2 || letters.last() !in ends) continue
                if (letters.any { it !in keys }) continue
                val seq = dedupe(letters)
                val ideal = idealLength(seq, keys)
                if (pathLen < ideal * 0.45f - keyW || pathLen > ideal * 2.5f + keyW * 2f) continue

                val align = align(seq, pts, keys) / keyW
                if (align > 0.95) continue
                val dev = deviation(pts, seq, keys) / keyW
                if (dev > 1.1) continue
                val lenPen = abs(pathLen - ideal) / max(ideal, keyW)
                val cost = align * 2.0 + dev * 1.6 + lenPen * 0.6 - freq / 650.0
                val old = scored[word]
                if (old == null || cost < old) scored[word] = cost
            }
        }
        return scored.entries.sortedBy { it.value }.map { it.key }.take(limit)
    }

    /** "hello" → "helo": a double letter is one spot on the path. */
    private fun dedupe(s: String): String {
        val sb = StringBuilder()
        for (c in s) if (sb.isEmpty() || sb.last() != c) sb.append(c)
        return sb.toString()
    }

    private fun dist(a: P, b: P) = hypot((a.x - b.x).toDouble(), (a.y - b.y).toDouble())

    private fun length(p: List<P>): Float {
        var l = 0.0
        for (i in 1 until p.size) l += dist(p[i - 1], p[i])
        return l.toFloat()
    }

    private fun idealLength(seq: String, keys: Map<Char, P>): Float {
        var l = 0.0
        for (i in 1 until seq.length) l += dist(keys.getValue(seq[i - 1]), keys.getValue(seq[i]))
        return l.toFloat()
    }

    /** Evenly spaced points along the path. */
    private fun resample(p: List<P>, n: Int): List<P> {
        val total = length(p)
        if (total <= 0f) return List(n) { p.first() }
        val step = total / (n - 1)
        val out = ArrayList<P>(n)
        out.add(p.first())
        var acc = 0f
        var i = 1
        var prev = p.first()
        while (i < p.size && out.size < n - 1) {
            val cur = p[i]
            val d = dist(prev, cur).toFloat()
            if (acc + d >= step && d > 0f) {
                val t = (step - acc) / d
                val q = P(prev.x + t * (cur.x - prev.x), prev.y + t * (cur.y - prev.y))
                out.add(q)
                prev = q
                acc = 0f
            } else {
                acc += d
                prev = cur
                i++
            }
        }
        while (out.size < n) out.add(p.last())
        return out
    }

    private fun nearest(keys: Map<Char, P>, p: P, radius: Float, max: Int): List<Char> =
        keys.entries.map { it.key to dist(it.value, p) }
            .filter { it.second <= radius }
            .sortedBy { it.second }
            .take(max)
            .map { it.first }

    /**
     * Average distance from each letter to the path, with the letters visited in order
     * (first letter at the start of the path, last letter at the end).
     */
    private fun align(seq: String, pts: List<P>, keys: Map<Char, P>): Double {
        val n = pts.size
        var prev = DoubleArray(n) { j -> if (j <= 2) dist(pts[j], keys.getValue(seq[0])) else INF }
        for (i in 1 until seq.length) {
            val k = keys.getValue(seq[i])
            val cur = DoubleArray(n) { INF }
            var best = INF
            for (j in 0 until n) {
                best = min(best, prev[j])
                if (best < INF) cur[j] = best + dist(pts[j], k)
            }
            prev = cur
        }
        var last = INF
        for (j in n - 3 until n) last = min(last, prev[j])
        return last / seq.length
    }

    /** How far, on average, the path strays from the word's straight-line shape. */
    private fun deviation(pts: List<P>, seq: String, keys: Map<Char, P>): Double {
        var sum = 0.0
        for (p in pts) {
            var best = INF
            for (i in 1 until seq.length) {
                best = min(best, segDist(p, keys.getValue(seq[i - 1]), keys.getValue(seq[i])))
            }
            sum += best
        }
        return sum / pts.size
    }

    private fun segDist(p: P, a: P, b: P): Double {
        val dx = (b.x - a.x).toDouble()
        val dy = (b.y - a.y).toDouble()
        val len2 = dx * dx + dy * dy
        if (len2 == 0.0) return dist(p, a)
        var t = ((p.x - a.x) * dx + (p.y - a.y) * dy) / len2
        t = t.coerceIn(0.0, 1.0)
        return hypot(p.x - (a.x + t * dx), p.y - (a.y + t * dy))
    }
}
