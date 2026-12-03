package com.gappulse.app.data.fixtures

import com.gappulse.app.domain.model.RawSignal
import com.gappulse.app.domain.model.SourceKind

/**
 * Offline seed data so the feed is never empty on first launch (no network, no keys).
 * Companies and items here are fictional and shown with a SAMPLE label in the UI.
 */
object SampleSignals {

    private const val HOUR = 3_600_000L

    fun all(now: Long): List<RawSignal> = listOf(
        s(
            "s01", SourceKind.PAPER, now - 5 * HOUR, 0,
            "Variational quantum circuits for small-molecule property prediction",
            "We train hybrid quantum-classical models on 20-qubit simulators. Barren plateaus remain the main bottleneck " +
                "beyond 40 qubits, and gradient estimation is costly on real hardware.",
            "https://arxiv.org/list/quant-ph/new", listOf("quant-ph", "cs.LG"),
        ),
        s(
            "s02", SourceKind.CODE, now - 30 * HOUR, 640,
            "evalforge: regression tests for LLM agents in CI",
            "Agent behaviour drifts between model versions. There is no existing standard way to snapshot tool-call " +
                "traces, so teams rely on manual spot checks that are slow and error-prone.",
            "https://github.com/trending", listOf("llm", "agents", "testing"),
        ),
        s(
            "s03", SourceKind.FORUM, now - 3 * HOUR, 210,
            "Ask HN: Is there a tool that explains why my RAG pipeline answers wrong?",
            "We keep debugging retrieval by hand. Logs show the chunks but not why the model ignored them. " +
                "Every workaround we tried is brittle.",
            "https://news.ycombinator.com/ask", listOf("ask_hn"),
        ),
        s(
            "s04", SourceKind.MARKET, now - 8 * HOUR, 0,
            "Qubitline raises \$34M Series A to build error-corrected photonic chips",
            "The round was led by a deep-tech fund. Qubitline says fabrication yield is the bottleneck for photonic " +
                "qubits and plans a pilot line in 2027.",
            "https://news.crunchbase.com/", listOf("funding", "quantum"),
        ),
        s(
            "s05", SourceKind.MARKET, now - 20 * HOUR, 0,
            "Ledgerloop lands \$16.5M Seed for AI bookkeeping agents",
            "Small businesses still reconcile invoices by hand. Ledgerloop's agents read receipts and bank feeds; " +
                "accuracy on messy scans remains a challenge.",
            "https://news.crunchbase.com/", listOf("funding", "fintech"),
        ),
        s(
            "s06", SourceKind.PATENT, now - 72 * HOUR, 0,
            "Method for calibrating superconducting qubits using reinforcement learning",
            "A controller learns pulse shapes that reduce decoherence during two-qubit gates. Manual calibration is " +
                "slow and limited by drift over hours.",
            "https://patents.google.com/", listOf("patent", "quantum"),
        ),
        s(
            "s07", SourceKind.PATENT, now - 96 * HOUR, 0,
            "System for detecting hallucinated citations in generated text",
            "The system cross-checks generated references against an index. Existing approaches fail to catch " +
                "plausible but non-existent sources.",
            "https://patents.google.com/", listOf("patent", "llm"),
        ),
        s(
            "s08", SourceKind.NEWS, now - 10 * HOUR, 0,
            "Defense agencies test autonomous drone swarms with on-device vision models",
            "Military pilots ran ISR missions with drones that navigate without GPS. Edge compute and battery " +
                "life are the limitation, and auditability of targeting decisions is unsolved.",
            "https://defensescoop.com/", listOf("defense", "drones"),
        ),
        s(
            "s09", SourceKind.NEWS, now - 14 * HOUR, 0,
            "Contact center AI agents now resolve half of tier-1 tickets, survey says",
            "Customer support leaders report faster resolution, but escalations to humans lack context and " +
                "customers are frustrated by repeated questions.",
            "https://www.cxtoday.com/", listOf("customer service", "agents"),
        ),
        s(
            "s10", SourceKind.FORUM, now - 6 * HOUR, 95,
            "Our GPU bill tripled after adding embeddings to search",
            "Re-embedding on every content change is expensive. We need incremental indexing but nothing " +
                "off-the-shelf handles deletes well.",
            "https://lobste.rs/", listOf("ml", "databases"),
        ),
        s(
            "s11", SourceKind.CODE, now - 50 * HOUR, 1200,
            "tinyqc: run quantum circuit simulations in the browser with WebGPU",
            "Lets students simulate up to 24 qubits locally. Memory overhead grows fast and noisy-device " +
                "models are missing.",
            "https://github.com/trending", listOf("quantum", "webgpu"),
        ),
        s(
            "s12", SourceKind.PAPER, now - 26 * HOUR, 0,
            "Small reasoning models match larger ones on code repair with search-time compute",
            "A 3B model with tree search fixes as many bugs as a 70B model. Latency is the trade-off, " +
                "which limits interactive use in editors.",
            "https://arxiv.org/list/cs.SE/new", listOf("cs.SE", "cs.LG"),
        ),
        // ---- structured market / funding records (fictional), with stage + sector + bottleneck
        s(
            "s13", SourceKind.MARKET, now - 4 * HOUR, 0,
            "Haulmind raises \$22M Series A for autonomous yard trucks",
            "Logistics yards still move trailers by hand. Haulmind says lidar cost is the bottleneck for " +
                "scaling to mid-size warehouses.",
            "https://news.crunchbase.com/", listOf("funding", "robotics", "logistics"),
        ),
        s(
            "s14", SourceKind.MARKET, now - 40 * HOUR, 0,
            "Tracebit closes \$9M Seed to stop prompt-injection in enterprise agents",
            "Security teams lack visibility into what tools an LLM agent calls. Existing scanners fail to " +
                "catch indirect prompt injection.",
            "https://news.crunchbase.com/", listOf("funding", "security", "agents"),
        ),
        s(
            "s15", SourceKind.MARKET, now - 60 * HOUR, 0,
            "Gridwise lands \$48M Series B for AI battery storage forecasting",
            "Utilities struggle to predict battery degradation. Manual planning is slow and the grid " +
                "interconnect queue is the real barrier.",
            "https://news.crunchbase.com/", listOf("funding", "energy"),
        ),
        s(
            "s16", SourceKind.NEWS, now - 18 * HOUR, 0,
            "Contact center vendors race to add voice agents with live compliance checks",
            "Customer service teams in regulated industries need call audit logs. Latency over 800ms makes " +
                "voice agents feel unnatural, which remains a challenge.",
            "https://www.cxtoday.com/", listOf("customer service", "voice"),
        ),
        s(
            "s17", SourceKind.PATENT, now - 30 * HOUR, 0,
            "Patent filings for on-device LLM compression surge as chip makers stake claims",
            "Several filings cover quantization schemes for edge chips. Startups face a growing barrier as " +
                "overlapping claims make freedom-to-operate costly to verify.",
            "https://ipwatchdog.com/", listOf("patent", "chips"),
        ),
        s(
            "s18", SourceKind.FORUM, now - 9 * HOUR, 140,
            "Ask HN: Founders, how do you find design partners for deep-tech B2B?",
            "We have a working prototype but every enterprise pilot takes 9 months. Is there a better way? " +
                "The sales cycle is the bottleneck, not the tech.",
            "https://news.ycombinator.com/ask", listOf("ask_hn", "founders"),
        ),
    )

    private fun s(
        id: String,
        kind: SourceKind,
        published: Long,
        engagement: Int,
        title: String,
        text: String,
        url: String,
        tags: List<String>,
    ) = RawSignal(
        source = "sample",
        kind = kind,
        sourceId = id,
        title = title,
        rawText = text,
        url = url,
        tags = tags,
        engagement = engagement,
        publishedAtMillis = published,
    )
}
