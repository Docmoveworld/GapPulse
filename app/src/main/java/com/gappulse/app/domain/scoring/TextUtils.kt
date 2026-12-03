package com.gappulse.app.domain.scoring

/** Small, dependency-free text helpers shared by scoring, dedup and remix. */
object TextUtils {

    private val STOP_WORDS = setOf(
        "the", "and", "for", "with", "from", "that", "this", "are", "was", "were", "has", "have",
        "had", "not", "but", "you", "your", "our", "its", "their", "they", "them", "can", "will",
        "into", "over", "under", "about", "than", "then", "when", "what", "which", "who", "how",
        "why", "all", "any", "more", "most", "some", "such", "only", "also", "very", "just",
        "using", "use", "used", "new", "via", "based", "towards", "toward", "show", "ask",
        "is", "of", "on", "in", "to", "a", "an", "we", "as", "by", "be", "or", "at", "it", "does",
        "there", "here", "these", "those", "been", "being", "each", "other", "one", "two",
    )

    private val NON_WORD = Regex("[^a-z0-9+# ]")
    private val WHITESPACE = Regex("\\s+")
    private val SENTENCE_SPLIT = Regex("(?<=[.!?])\\s+")
    private val HTML_TAG = Regex("<[^>]*>")

    fun tokens(text: String): List<String> =
        text.lowercase()
            .replace(NON_WORD, " ")
            .split(' ')
            .filter { it.length >= 3 && it !in STOP_WORDS }

    fun sentences(text: String): List<String> =
        collapse(text).split(SENTENCE_SPLIT).map { it.trim() }.filter { it.isNotEmpty() }

    fun collapse(text: String): String = text.replace(WHITESPACE, " ").trim()

    fun clip(text: String, max: Int): String {
        val t = collapse(text)
        return if (t.length <= max) t else t.take(max - 1).trimEnd() + "…"
    }

    fun stripHtml(text: String): String = collapse(
        text.replace(HTML_TAG, " ")
            .replace("&amp;", "&")
            .replace("&quot;", "\"")
            .replace("&#x27;", "'")
            .replace("&#39;", "'")
            .replace("&#x2F;", "/")
            .replace("&lt;", "<")
            .replace("&gt;", ">")
            .replace("&nbsp;", " ")
    )

    /** First [n] meaningful keywords of [text], in reading order. */
    fun topic(text: String, n: Int = 3): String =
        tokens(text).distinct().take(n).joinToString(" ")

    fun jaccard(a: Set<String>, b: Set<String>): Double {
        if (a.isEmpty() || b.isEmpty()) return 0.0
        val inter = a.count { it in b }
        val union = a.size + b.size - inter
        return if (union == 0) 0.0 else inter.toDouble() / union
    }

    /** Normalises URLs so the same article from two feeds dedups to one key. */
    fun canonicalUrl(url: String): String =
        url.trim()
            .lowercase()
            .substringBefore('#')
            .replace(Regex("[?&]utm_[^&]*"), "")
            .removePrefix("https://")
            .removePrefix("http://")
            .removePrefix("www.")
            .trimEnd('/', '?')
}
