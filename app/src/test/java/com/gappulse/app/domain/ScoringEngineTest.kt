package com.gappulse.app.domain

import com.gappulse.app.domain.model.Category
import com.gappulse.app.domain.model.FitTag
import com.gappulse.app.domain.scoring.SectorExtractor
import com.gappulse.app.domain.model.Gap
import com.gappulse.app.domain.model.RawSignal
import com.gappulse.app.domain.model.SourceKind
import com.gappulse.app.domain.remix.RemixGenerator
import com.gappulse.app.domain.scoring.FundingExtractor
import com.gappulse.app.domain.scoring.ScoringEngine
import com.gappulse.app.domain.scoring.SimHash
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ScoringEngineTest {

    private val now = 1_800_000_000_000L
    private val engine = ScoringEngine(clock = { now })

    private fun raw(
        title: String,
        text: String,
        kind: SourceKind = SourceKind.NEWS,
        engagement: Int = 0,
        ageHours: Long = 2,
        tags: List<String> = emptyList(),
    ) = RawSignal(
        source = "test",
        kind = kind,
        sourceId = title,
        title = title,
        rawText = text,
        url = "https://example.org",
        tags = tags,
        engagement = engagement,
        publishedAtMillis = now - ageHours * 3_600_000L,
    )

    @Test
    fun gapClue_picksSentenceWithStrongestFrictionCue() {
        val s = engine.score(
            raw(
                "New retrieval method",
                "We present a method. Index rebuilds are the main bottleneck and remain costly. Results look good.",
            ),
            emptyList(),
        )
        assertTrue(s.gapClue.contains("bottleneck"))
        assertTrue(s.gapScore > 0)
    }

    @Test
    fun categorise_bySourceKindAndKeywords() {
        assertEquals(Category.PATENT, engine.score(raw("Method for X", "A system.", SourceKind.PATENT), emptyList()).category)
        assertEquals(Category.QUANTUM_AI, engine.score(raw("Qubit control with RL", "Quantum pulses."), emptyList()).category)
        assertEquals(Category.FORUM, engine.score(raw("Ask HN: tools for logs?", "Help.", SourceKind.FORUM), emptyList()).category)
        assertEquals(
            Category.DEFENSE_AI,
            engine.score(raw("Drone autonomy", "Military drone tests by defense agencies."), emptyList()).category,
        )
        assertEquals(
            Category.CUSTOMER_AI,
            engine.score(raw("Agents for support", "Contact center teams adopt agents."), emptyList()).category,
        )
        assertEquals(Category.AI_CODE, engine.score(raw("Faster compiler", "A new compiler."), emptyList()).category)
    }

    @Test
    fun funding_isExtractedAndMakesItMarket() {
        val s = engine.score(raw("Acme raises \$34M Series A for chips", "The round was led by a fund."), emptyList())
        assertEquals("\$34M Series A", s.fundingTag)
        assertEquals(Category.MARKET, s.category)
        assertEquals("\$16.5M Seed", FundingExtractor.extract("Startup lands \$16.5M Seed round"))
        assertEquals("\$1.2B raise", FundingExtractor.extract("Company raised \$1.2 billion"))
        assertNull(FundingExtractor.extract("Costs fell by \$5M last year"))
    }

    @Test
    fun velocity_risesWithEngagementAndFallsWithAge() {
        assertTrue(engine.velocity(300, now - 2 * 3_600_000L) > engine.velocity(10, now - 2 * 3_600_000L))
        assertTrue(engine.velocity(0, now - 1 * 3_600_000L) > engine.velocity(0, now - 200 * 3_600_000L))
    }

    @Test
    fun novelty_dropsForRepeatedTopics() {
        val first = engine.score(raw("Sparse attention kernels for long context", "Text."), emptyList())
        val seen = listOf(setOf("sparse", "attention", "kernels", "long", "context", "text"))
        val repeat = engine.score(raw("Sparse attention kernels for long context", "Text."), seen)
        assertTrue(repeat.novelty < first.novelty)
    }

    @Test
    fun simhash_flagsNearDuplicatesOnly() {
        val a = SimHash.of("OpenFoo releases fast vector database for edge devices")
        val same = SimHash.of("OpenFoo releases fast vector database for edge devices")
        val other = SimHash.of("Superconducting qubit calibration with reinforcement learning")
        assertEquals(0, SimHash.hamming(a, same))
        assertTrue(SimHash.isNearDuplicate(same, "OpenFoo releases fast vector database for edge devices", listOf(a)))
        assertFalse(SimHash.isNearDuplicate(other, "Superconducting qubit calibration with reinforcement learning", listOf(a)))
    }

    @Test
    fun twistAndHypothesis_areShortAndFilled() {
        val s = engine.score(raw("Photonic chip yields", "Fabrication yield is the bottleneck."), emptyList())
        assertTrue(s.twist.startsWith("In 12 months"))
        assertTrue(s.hypothesis.length <= 120)
    }

    @Test
    fun summary_takesWholeLeadingSentencesUpToAboutSixtyWords() {
        val sentence = "This sentence has exactly ten words in it for testing."
        val body = List(10) { sentence }.joinToString(" ")
        val summary = engine.summarize("Title", body)
        val words = summary.split(' ').size
        assertTrue(words in 40..70)
        assertTrue(summary.endsWith("testing."))
        assertEquals("", engine.summarize("Title", ""))
    }

    @Test
    fun sector_isTaggedFromKeywords() {
        assertEquals("Chips", SectorExtractor.extract("new gpu interconnect for training", emptyList()))
        assertEquals("Robotics", SectorExtractor.extract("humanoid robot hands", emptyList()))
        assertEquals("Quantum", SectorExtractor.extract("photonic qubit yields", emptyList()))
        assertEquals("Fintech", SectorExtractor.extract("ai for invoice matching", emptyList()))
        assertNull(SectorExtractor.extract("a quiet day for storage drawers", emptyList()))
    }

    @Test
    fun fitTag_isSuggestedFromLane() {
        assertEquals(FitTag.QUANTUM, FitTag.suggest(Category.QUANTUM_AI, SourceKind.PAPER))
        assertEquals(FitTag.MARKET_INFRA, FitTag.suggest(Category.MARKET, SourceKind.MARKET))
        assertEquals(FitTag.DEVTOOL, FitTag.suggest(Category.AI_CODE, SourceKind.CODE))
        assertEquals(FitTag.AI_AGENTS, FitTag.suggest(Category.CUSTOMER_AI, SourceKind.NEWS))
    }

    @Test
    fun remix_combinesTwoGapsAndPrefersCrossCategory() {
        fun gap(id: Long, cat: Category, title: String) = Gap(
            id = id, signalId = "s$id", title = title, gapClue = "clue $id", hypothesis = "", category = cat,
            fundingTag = null, tags = emptyList(), note = "", isMashup = false, url = "", createdAt = id,
        )
        val g1 = gap(1, Category.QUANTUM_AI, "Qubit calibration drift")
        val g2 = gap(2, Category.QUANTUM_AI, "Quantum compiler gaps")
        val g3 = gap(3, Category.MARKET, "Seed rounds for robotics")
        val pairs = RemixGenerator.pairs(listOf(g1, g2, g3), 1)
        assertTrue(pairs.first().first.category != pairs.first().second.category)

        val remix = RemixGenerator.remix(g1, g3)
        assertTrue(remix.prompt.contains("Qubit calibration drift"))
        assertTrue(remix.prompt.contains("Seed rounds for robotics"))
        assertTrue(remix.title.contains("×"))
    }
}
