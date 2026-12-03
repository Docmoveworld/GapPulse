package com.gappulse.app.domain.scoring

/**
 * 64-bit SimHash over title tokens. Near-identical titles (re-posts, v2 papers,
 * the same launch covered by two feeds) land within a small Hamming distance.
 */
object SimHash {

    private const val FNV_OFFSET = -0x340d631b7bdddcdbL // 0xcbf29ce484222325
    private const val FNV_PRIME = 0x100000001b3L

    fun of(text: String): Long {
        val tokens = TextUtils.tokens(text)
        if (tokens.isEmpty()) return 0L
        val weights = IntArray(64)
        for (token in tokens) {
            val h = fnv1a64(token)
            for (bit in 0 until 64) {
                if (((h ushr bit) and 1L) == 1L) weights[bit]++ else weights[bit]--
            }
        }
        var out = 0L
        for (bit in 0 until 64) {
            if (weights[bit] > 0) out = out or (1L shl bit)
        }
        return out
    }

    fun hamming(a: Long, b: Long): Int = java.lang.Long.bitCount(a xor b)

    /** Titles shorter than [minTokens] are too noisy for SimHash; only exact keys dedup them. */
    fun isNearDuplicate(
        candidate: Long,
        candidateTitle: String,
        known: Collection<Long>,
        maxDistance: Int = 3,
        minTokens: Int = 4,
    ): Boolean {
        if (candidate == 0L) return false
        if (TextUtils.tokens(candidateTitle).size < minTokens) return false
        return known.any { it != 0L && hamming(it, candidate) <= maxDistance }
    }

    private fun fnv1a64(s: String): Long {
        var h = FNV_OFFSET
        for (c in s) {
            h = h xor c.code.toLong()
            h *= FNV_PRIME
        }
        return h
    }
}
