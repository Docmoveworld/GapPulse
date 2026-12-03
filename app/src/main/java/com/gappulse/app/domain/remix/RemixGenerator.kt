package com.gappulse.app.domain.remix

import com.gappulse.app.domain.model.Gap
import com.gappulse.app.domain.model.Remix
import com.gappulse.app.domain.scoring.TextUtils

/** Combines two saved gaps into a mashup idea plus a ready-to-paste AI prompt. Fully offline. */
object RemixGenerator {

    fun remix(a: Gap, b: Gap): Remix {
        val nameA = shortName(a)
        val nameB = shortName(b)
        val clueA = TextUtils.clip(a.gapClue.ifBlank { a.title }, 70)
        val clueB = TextUtils.clip(b.gapClue.ifBlank { b.title }, 70)
        val title = "$nameA × $nameB"
        val pitch = "Take whatever solves \"$clueA\" and point it at \"$clueB\"."
        val prompt = buildString {
            appendLine("You are a deep-tech founder and a sceptical investor in one.")
            appendLine()
            appendLine("GAP A: ${a.title}")
            appendLine("Bottleneck: ${a.gapClue.ifBlank { "n/a" }}")
            if (a.note.isNotBlank()) appendLine("My note: ${a.note}")
            appendLine()
            appendLine("GAP B: ${b.title}")
            appendLine("Bottleneck: ${b.gapClue.ifBlank { "n/a" }}")
            if (b.note.isNotBlank()) appendLine("My note: ${b.note}")
            appendLine()
            appendLine("Combine A and B into 3 startup ideas. For each give:")
            appendLine("1) a one-line pitch, 2) first customer, 3) the riskiest assumption,")
            appendLine("4) a 2-week experiment to test it. Keep each idea under 80 words.")
        }.trim()
        return Remix(a = a, b = b, title = title, pitch = pitch, prompt = prompt)
    }

    /**
     * Deterministic pairs for remix cards in the feed. Cross-category pairs first
     * (they produce more surprising mashups), newest gaps first within each group.
     */
    fun pairs(gaps: List<Gap>, max: Int): List<Pair<Gap, Gap>> {
        if (gaps.size < 2 || max <= 0) return emptyList()
        val candidates = ArrayList<Triple<Int, Int, Pair<Gap, Gap>>>()
        val limited = gaps.take(12)
        for (i in limited.indices) {
            for (j in i + 1 until limited.size) {
                val same = if (limited[i].category == limited[j].category) 1 else 0
                candidates += Triple(same, i + j, limited[i] to limited[j])
            }
        }
        return candidates
            .sortedWith(compareBy({ it.first }, { it.second }))
            .map { it.third }
            .take(max)
    }

    private fun shortName(gap: Gap): String {
        val topic = TextUtils.topic(gap.title, 2)
        return if (topic.isBlank()) TextUtils.clip(gap.title, 24) else topic.replaceFirstChar { it.uppercase() }
    }
}
