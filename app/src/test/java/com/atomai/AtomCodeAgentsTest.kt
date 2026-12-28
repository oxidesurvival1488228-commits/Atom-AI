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


class AgentTaskCheckpointAgentPipelineTest {
    @Test fun architectBriefSurvivesCheckpointSerialization() {
        val planned = AgentTaskCheckpoint.start("chat-1", "Измени экран")
            .advance(AgentTaskStage.ARCHITECTING)
            .advance(AgentTaskStage.PLANNED, "План: проверить экран и тесты")
        val restored = AgentTaskCheckpoint.fromJson(planned.toJson())
        assertEquals(planned.chatId, restored?.chatId)
        assertEquals(planned.task, restored?.task)
        assertEquals(AgentTaskStage.PLANNED, restored?.stage)
        assertEquals("План: проверить экран и тесты", restored?.architectBrief)
    }

    @Test fun failedExecutorRetainsArchitectBrief() {
        val failed = AgentTaskCheckpoint.start("chat-1", "Задача")
            .advance(AgentTaskStage.ARCHITECTING)
            .advance(AgentTaskStage.PLANNED, "Сохранённый план")
            .advance(AgentTaskStage.EXECUTING)
            .fail("Runtime stopped")
        assertEquals(AgentTaskStage.FAILED, failed.stage)
        assertEquals("Сохранённый план", failed.architectBrief)
        assertEquals("Runtime stopped", failed.error)
    }

    @Test fun invalidStageTransitionIsRejected() {
        val started = AgentTaskCheckpoint.start("chat-1", "Задача")
        org.junit.Assert.assertThrows(IllegalArgumentException::class.java) {
            started.advance(AgentTaskStage.COMPLETED)
        }
    }

    @Test fun completedTaskCannotBeFailedAgain() {
        val completed = AgentTaskCheckpoint.start("chat-1", "Задача")
            .advance(AgentTaskStage.EXECUTING)
            .advance(AgentTaskStage.COMPLETED)
        org.junit.Assert.assertThrows(IllegalArgumentException::class.java) {
            completed.fail("late error")
        }
    }

    @Test fun failedExecutorResumesAtPlannedWhenArchitectBriefExists() {
        val failed = AgentTaskCheckpoint.start("chat-1", "Задача")
            .advance(AgentTaskStage.ARCHITECTING)
            .advance(AgentTaskStage.PLANNED, "Сохранённый план")
            .advance(AgentTaskStage.EXECUTING)
            .fail("Runtime stopped")
        val resumed = failed.resumeAfterFailure()
        assertEquals(AgentTaskStage.PLANNED, resumed.stage)
        assertEquals("Сохранённый план", resumed.architectBrief)
        assertEquals("", resumed.error)
        assertEquals(AgentTaskStage.EXECUTING, resumed.advance(AgentTaskStage.EXECUTING).stage)
    }

    @Test fun failedArchitectRestartsAtStartedWithoutBrief() {
        val failed = AgentTaskCheckpoint.start("chat-1", "Задача")
            .advance(AgentTaskStage.ARCHITECTING)
            .fail("Architect stopped")
        assertEquals(AgentTaskStage.STARTED, failed.resumeAfterFailure().stage)
    }

    @Test fun onlyFailedTasksCanBeResumed() {
        val planned = AgentTaskCheckpoint.start("chat-1", "Задача")
            .advance(AgentTaskStage.PLANNED)
        org.junit.Assert.assertThrows(IllegalArgumentException::class.java) {
            planned.resumeAfterFailure()
        }
    }
}
