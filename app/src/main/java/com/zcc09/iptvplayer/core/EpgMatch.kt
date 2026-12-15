package com.zcc09.iptvplayer.core

import java.text.Normalizer

/**
 * Matches a playlist channel to a guide channel by name.
 *
 * Dispatcharr panels publish `tvg-id="1".."37"` while public feeds use their own
 * ids (`Dubai.ae`, `en:.Abu.Dhabi.TV.ae`), so an id join finds nothing. The
 * display names still describe the same channel once decoration is stripped.
 *
 * The rules below were tuned against the user's real 37-channel lineup and two
 * real feeds (912 + 82 channels), not against invented samples:
 *  - `AR: Al Emarat TV 4K` -> `Emarat HD`          (prefix, quality tokens, `TV`)
 *  - `8K: beIN SP⚽RTS 1 ᴴᴰ` -> `beIN_SPORTS1_DIGITAL_Mono_AR` (emoji inside a
 *    word, modifier-letter `ᴴᴰ`, underscores, `sports1` run together)
 *  - `F: ALKASS 1 ᴴᴰ` -> `Alkass_1_AR` / `Alkass One` (number words)
 * and the guards matter as much: `beIN SPORTS 1` must NOT match `One TV`, and
 * `Abu Dhabi Sport TV` must NOT match `Abu Dhabi HD`. Those two were observed
 * false positives and are pinned by tests. Pure JVM so it is unit tested.
 */
object EpgMatch {

    private val DROP = setOf(
        "4k", "uhd", "hd", "fhd", "sd", "hdr", "hevc", "h265", "h264",
        "tv", "channel", "live", "plus",
        // Feed decoration: "beIN_SPORTS1_DIGITAL_Mono_AR".
        "digital", "mono", "new", "ar", "en", "feed"
    )

    private val NUMBER_WORDS = mapOf(
        "one" to "1", "two" to "2", "three" to "3", "four" to "4", "five" to "5",
        "six" to "6", "seven" to "7", "eight" to "8", "nine" to "9", "ten" to "10"
    )

    /** Below this a shared word is coincidence, not identity. */
    private const val MIN_SCORE = 0.70

    /** `ar:`, `en:`, and the panel's own `8K:` / `F:` / `SPO:` prefixes. */
    private val LANG_PREFIX = Regex("^[a-z0-9]{1,3}\\s*:\\s*")
    private val LEADING_SEPARATORS = Regex("^[\\s:._|-]+")

    private val VOWELS = setOf('a', 'e', 'i', 'o', 'u')

    /** Normalised token sequence; callers that only need the set use [tokens]. */
    private fun normalizedTokens(raw: String): List<String> {
        // NFKD folds modifier letters (ᴴᴰ -> HD) and full-width forms; the
        // combining marks it leaves behind are removed, not turned into spaces.
        val folded = Normalizer.normalize(raw, Normalizer.Form.NFKD)
        val sb = StringBuilder(folded.length)
        for (ch in folded) {
            if (Character.getType(ch) == Character.NON_SPACING_MARK.toInt()) continue
            sb.append(ch.lowercaseChar())
        }
        var s = LANG_PREFIX.replace(sb.toString(), "")
        s = LEADING_SEPARATORS.replace(s, "")

        val words = ArrayList<String>(8)
        val word = StringBuilder()
        for (ch in s) {
            when {
                ch.isLetterOrDigit() -> word.append(ch)
                // Symbols (the ⚽ in "SP⚽RTS") are decoration inside a word:
                // delete them, so "SP" + "RTS" stays one token instead of two.
                isSymbol(ch) -> Unit
                else -> {
                    if (word.isNotEmpty()) {
                        words += word.toString()
                        word.setLength(0)
                    }
                }
            }
        }
        if (word.isNotEmpty()) words += word.toString()

        val out = ArrayList<String>(words.size + 2)
        for (w in words) {
            // Whole-token fillers first: splitting "4k" would yield "4" + "k"
            // and neither is in the set, which silently blocks every match.
            if (w in DROP) continue
            for (part in splitAlphaNumeric(w)) {
                if (part in DROP) continue
                // Single letters are noise ("Mono-d-1"); digits stay, they are
                // the channel number.
                if (part.length == 1 && part[0].isLetter()) continue
                var t = when (part) {
                    "national" -> "nat"
                    "geographic" -> "geo"
                    else -> part
                }
                // No plural fold here: a trailing-s rule turns "News" into
                // "new". Plural agreement lives in [sameToken], on the skeleton.
                out += NUMBER_WORDS[t] ?: t
            }
        }
        // The Arabic article is an article only at the front.
        if (out.isNotEmpty() && out[0] == "al") out.removeAt(0)
        return out
    }

    private fun isSymbol(ch: Char): Boolean = when (Character.getType(ch)) {
        Character.OTHER_SYMBOL.toInt(),
        Character.MODIFIER_SYMBOL.toInt(),
        Character.MATH_SYMBOL.toInt(),
        Character.FORMAT.toInt() -> true
        else -> false
    }

    /** "sports1" -> ["sports", "1"]; plain words come back as one part. */
    private fun splitAlphaNumeric(w: String): List<String> {
        val parts = ArrayList<String>(3)
        val sb = StringBuilder()
        for (ch in w) {
            val digit = ch.isDigit()
            if (sb.isNotEmpty() && sb[0].isDigit() != digit) {
                parts += sb.toString()
                sb.setLength(0)
            }
            sb.append(ch)
        }
        if (sb.isNotEmpty()) parts += sb.toString()
        return parts
    }

    fun normalize(raw: String): String = normalizedTokens(raw).joinToString(" ")

    fun tokens(raw: String): Set<String> = normalizedTokens(raw).toSet()

    private fun skeleton(t: String): String = t.filter { it !in VOWELS }

    /**
     * Two tokens name the same thing when they are equal, or when both are at
     * least four letters and share a consonant skeleton ("sprts" from the
     * ⚽-mangled "SP⚽RTS" is "sports"). Digits only ever match digits: 1 and 2
     * are different channels.
     */
    private fun sameToken(a: String, b: String): Boolean {
        if (a == b) return true
        if (a[0].isDigit() || b[0].isDigit()) return false
        if (a.length < 4 || b.length < 4) return false
        // Trailing consonants pluralise ("sports"/"sport", "sprts" from the
        // ⚽-mangled name); comparing them is safe, rewriting the tokens is not.
        val sa = skeleton(a).trimEnd('s')
        val sb = skeleton(b).trimEnd('s')
        return sa.length >= 3 && sa == sb
    }

    /**
     * Containment counts strongly only when what is left over is just a number
     * ("Dubai" vs "Dubai 1" is a different channel, so not it; "Sports" vs
     * "Sports 1" is the same family and the number is already in both). Plain
     * Jaccard otherwise, so a shorter name can never absorb a longer one.
     * A shared number alone never establishes identity.
     */
    fun score(a: Set<String>, b: Set<String>): Double {
        if (a.isEmpty() || b.isEmpty()) return 0.0
        val shared = a.filter { t -> b.any { sameToken(t, it) } }
        if (shared.isEmpty()) return 0.0
        if (shared.all { it[0].isDigit() }) return 0.0
        val intersection = shared.size.toDouble()
        val union = a.size + b.size - intersection
        val jaccard = intersection / union
        val (smaller, larger) = if (a.size <= b.size) a to b else b to a
        val contained = smaller.all { t -> larger.any { sameToken(t, it) } }
        val extra = larger.filter { l -> smaller.none { sameToken(l, it) } }
        return if (contained && (extra.isEmpty() || extra.all { it[0].isDigit() })) {
            0.8 + 0.2 * jaccard
        } else {
            jaccard
        }
    }

    /**
     * The guide id whose display name scores highest, or null when nothing
     * clears [MIN_SCORE]. Ties prefer the shorter display name, then the
     * smaller id, so the same feed always resolves to the same channel.
     */
    fun best(channelName: String, guideNames: Map<String, String>): Pair<String, Double>? {
        if (guideNames.isEmpty()) return null
        val channel = tokens(channelName)
        if (channel.isEmpty()) return null
        var bestId: String? = null
        var bestScore = 0.0
        var bestLen = 0
        for ((id, displayName) in guideNames) {
            val s = score(channel, tokens(displayName))
            if (s < MIN_SCORE) continue
            val current = bestId
            val better = current == null || s > bestScore ||
                (s == bestScore && (displayName.length < bestLen ||
                    (displayName.length == bestLen && id < current)))
            if (better) {
                bestId = id
                bestScore = s
                bestLen = displayName.length
            }
        }
        return bestId?.let { it to bestScore }
    }
}
