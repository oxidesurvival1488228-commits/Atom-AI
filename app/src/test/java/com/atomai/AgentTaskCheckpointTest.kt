package com.atomai

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

class AgentTaskCheckpointTest {
    @Test
    fun architectExecutorWorkflowPersistsEveryStage() {
        val started = AgentTaskCheckpoint.start("chat-1", "Implement feature")
        val architecting = started.advance(AgentTaskStage.ARCHITECTING)
        val planned = architecting.advance(AgentTaskStage.PLANNED, "Implement and test the feature")
        val executing = planned.advance(AgentTaskStage.EXECUTING)
        val completed = executing.advance(AgentTaskStage.COMPLETED)

        assertEquals(AgentTaskStage.COMPLETED, completed.stage)
        assertEquals("Implement and test the feature", completed.architectBrief)
        assertEquals("chat-1", completed.chatId)
    }

    @Test
    fun failedExecutionResumesFromSavedArchitectBrief() {
        val failed = AgentTaskCheckpoint.start("chat-2", "Refactor module")
            .advance(AgentTaskStage.ARCHITECTING)
            .advance(AgentTaskStage.PLANNED, "Refactor module A, preserve API")
            .advance(AgentTaskStage.EXECUTING)
            .fail("Network interrupted")

        val resumed = failed.resumeAfterFailure()

        assertEquals(AgentTaskStage.PLANNED, resumed.stage)
        assertEquals("Refactor module A, preserve API", resumed.architectBrief)
        assertTrue(resumed.error.isBlank())
    }

    @Test
    fun failedTaskWithoutPlanRestartsAtStart() {
        val failed = AgentTaskCheckpoint.start("chat-3", "Inspect project")
            .advance(AgentTaskStage.ARCHITECTING)
            .fail("Stopped by user")

        assertEquals(AgentTaskStage.STARTED, failed.resumeAfterFailure().stage)
    }

    @Test
    fun checkpointJsonRoundTrips() {
        val original = AgentTaskCheckpoint.start("chat-4", "Build app")
            .advance(AgentTaskStage.ARCHITECTING)
            .advance(AgentTaskStage.PLANNED, "Build and verify")

        val restored = AgentTaskCheckpoint.fromJson(original.toJson())

        assertNotNull(restored)
        assertEquals(original.chatId, restored?.chatId)
        assertEquals(original.task, restored?.task)
        assertEquals(original.stage, restored?.stage)
        assertEquals(original.architectBrief, restored?.architectBrief)
    }

    @Test
    fun completedTasksCannotBeMarkedFailed() {
        val completed = AgentTaskCheckpoint.start("chat-5", "Done")
            .advance(AgentTaskStage.PLANNED)
            .advance(AgentTaskStage.EXECUTING)
            .advance(AgentTaskStage.COMPLETED)

        val rejected = runCatching { completed.fail("late cancellation") }.isFailure
        assertTrue(rejected)
    }
}
