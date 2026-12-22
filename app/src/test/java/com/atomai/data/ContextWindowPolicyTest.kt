package com.atomai.data

import org.junit.Assert.assertEquals
import org.junit.Test

class ContextWindowPolicyTest {
    @Test
    fun effectiveContextNeverExceedsModelLimit() {
        assertEquals(2048, ContextWindowPolicy.effectiveContextLength(8192, 2048))
        assertEquals(1024, ContextWindowPolicy.effectiveContextLength(1024, 4096))
    }

    @Test
    fun effectiveContextClampsInvalidValuesToOne() {
        assertEquals(1, ContextWindowPolicy.effectiveContextLength(0, 4096))
        assertEquals(1, ContextWindowPolicy.effectiveContextLength(4096, -1))
    }

    @Test
    fun tokenEstimateUsesConservativeThreeCharacterFallback() {
        assertEquals(0, ContextWindowPolicy.estimateTokens(""))
        assertEquals(3, ContextWindowPolicy.estimateTokens("12345678"))
        assertEquals(3, ContextWindowPolicy.estimateTokens("123456789"))
        assertEquals(4, ContextWindowPolicy.estimateTokens("Привет, мир!"))
    }

    @Test
    fun continuityChunksStayWithinPracticalModelInputBudget() {
        assertEquals(1_536, ContextWindowPolicy.continuityChunkCharacters(1024))
        assertEquals(6_144, ContextWindowPolicy.continuityChunkCharacters(4096))
        assertEquals(9_000, ContextWindowPolicy.continuityChunkCharacters(32768))
    }

    @Test
    fun continuitySplitPreservesAllTextAndPrefersLineBoundaries() {
        val source = "user: first message\\nassistant: answer\\nuser: " + "x".repeat(40) + "\\n"
        val chunks = ContextWindowPolicy.splitContinuityText(source, 24)

        assertEquals(source, chunks.joinToString(""))
        assert(chunks.all { it.length <= 24 })
        assert(chunks.dropLast(1).all { it.endsWith("\\n") })
    }

    @Test
    fun continuitySplitHandlesLongLinesAndEmptyInput() {
        val source = "a".repeat(31)
        val chunks = ContextWindowPolicy.splitContinuityText(source, 10)

        assertEquals(listOf(10, 10, 10, 1), chunks.map { it.length })
        assertEquals(source, chunks.joinToString(""))
        assertEquals(emptyList<String>(), ContextWindowPolicy.splitContinuityText("", 10))
    }

    @Test
    fun rolloverThresholdReservesResponseBudget() {
        assertEquals(1228, ContextWindowPolicy.rolloverThreshold(2048, 512, 80))
    }

    @Test
    fun rolloverThresholdClampsPercentToSafeRange() {
        assertEquals(768, ContextWindowPolicy.rolloverThreshold(2048, 512, 0))
        assertEquals(1459, ContextWindowPolicy.rolloverThreshold(2048, 512, 100))
    }

    @Test
    fun rolloverThresholdNeverBecomesZeroForTinyContext() {
        assertEquals(1, ContextWindowPolicy.rolloverThreshold(128, 512, 80))
    }
}
