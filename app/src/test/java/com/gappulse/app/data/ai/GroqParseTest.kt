package com.gappulse.app.data.ai

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class GroqParseTest {

    private val summary =
        "A startup raised money to build photonic chips. The team says fabrication yield is the main limit, " +
            "and it plans a pilot line next year to prove the process."

    @Test
    fun parsesItemsObjectWithStrayTextAround() {
        val reply = """
            Sure! Here you go:
            {"items":[{"ref":"c1","summary":"$summary","gap":"Fab yield limits photonic qubits.",
            "angle":"Yield analytics for photonic fabs.","twist":"In 12 months, packaging becomes the gap."}]}
            Hope this helps.
        """.trimIndent()
        val out = GroqEnricher.parse(reply)
        assertEquals(1, out.size)
        val e = out.getValue("c1")
        assertTrue(e.gap.startsWith("Fab yield"))
        assertTrue(e.twist.startsWith("In 12 months"))
    }

    @Test
    fun parsesBareArrayAndSkipsThinItems() {
        val reply = """[{"ref":"c1","summary":"$summary","gap":"Gap.","angle":"","twist":""},
            {"ref":"c2","summary":"too short","gap":"x"}]"""
        val out = GroqEnricher.parse(reply)
        assertEquals(setOf("c1"), out.keys)
    }

    @Test
    fun garbageGivesEmptyMap() {
        assertTrue(GroqEnricher.parse("no json here").isEmpty())
    }
}
