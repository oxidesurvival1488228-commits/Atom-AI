package com.atomai

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class AtomCodeAgentsTest {
    @Test fun codeModeUsesMaxAsArchitectWhenInstalled() {
        val pair = AtomCodeAgents.resolve("atom-code", setOf("atom-code", "atom-max-4"))
        assertNotNull(pair)
        assertEquals("atom-max-4", pair?.architectModelId)
        assertEquals("atom-code", pair?.executorModelId)
        assertTrue(pair?.usesTwoModels == true)
    }

    @Test fun miniIsFallbackArchitectWhenMaxIsMissing() {
        val pair = AtomCodeAgents.resolve("atom-code", setOf("atom-code", "atom-mini"))
        assertEquals("atom-mini", pair?.architectModelId)
    }

    @Test fun missingArchitectFallsBackToOneModel() {
        val pair = AtomCodeAgents.resolve("atom-code", setOf("atom-code"))
        assertNull(pair?.architectModelId)
        assertFalse(pair?.usesTwoModels == true)
    }

    @Test fun otherChatModelsDoNotEnableCodePipeline() {
        assertNull(AtomCodeAgents.resolve("atom-mini", setOf("atom-mini", "atom-code")))
    }
}
