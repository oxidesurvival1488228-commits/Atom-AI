package com.atomai

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class AgentOrchestratorTest {
    @Test
    fun routesCrmpTasksToPawnSpecialist() {
        val plan = AgentOrchestrator.plan(
            task = "Создай CRMP gamemode на Pawn с фракциями",
            projectId = null,
            projectInstructions = ""
        )

        assertEquals(AgentDomain.CRMP, plan.primaryDomain)
        assertTrue(plan.domains.contains(AgentDomain.CRMP))
        assertTrue(plan.skillSearchQuery.contains("CRMP"))
    }

    @Test
    fun combinesSpecialistsForFullGameProject() {
        val plan = AgentOrchestrator.plan(
            task = "Создай CRMP сервер, новую карту, кэш и Android лаунчер",
            projectId = "project-42",
            projectInstructions = "Use existing project conventions"
        )

        assertTrue(plan.domains.contains(AgentDomain.CRMP))
        assertTrue(plan.domains.contains(AgentDomain.WORLD_ASSETS))
        assertTrue(plan.domains.contains(AgentDomain.LAUNCHER))
        assertTrue(plan.systemInstructions.contains("project-42"))
        assertTrue(plan.systemInstructions.contains("Use existing project conventions"))
    }

    @Test
    fun apkBuildRequestsRouteToBuildInsteadOfLauncher() {
        val plan = AgentOrchestrator.plan(
            task = "Собери APK и проверь Gradle build",
            projectId = "project-build",
            projectInstructions = ""
        )

        assertEquals(AgentDomain.BUILD, plan.primaryDomain)
        assertTrue(plan.domains.contains(AgentDomain.BUILD))
        assertTrue(!plan.domains.contains(AgentDomain.LAUNCHER))
    }

    @Test
    fun launcherRequestsStillUseLauncherSpecialist() {
        val plan = AgentOrchestrator.plan(
            task = "Создай Android лаунчер с обновлением клиента",
            projectId = null,
            projectInstructions = ""
        )

        assertEquals(AgentDomain.LAUNCHER, plan.primaryDomain)
        assertTrue(plan.domains.contains(AgentDomain.LAUNCHER))
    }

    @Test
    fun generalQuestionsDoNotInventSpecialistRoute() {
        val plan = AgentOrchestrator.plan(
            task = "Объясни разницу между TCP и UDP",
            projectId = null,
            projectInstructions = ""
        )

        assertEquals(listOf(AgentDomain.GENERAL), plan.domains)
        assertTrue(plan.systemInstructions.contains("No project workspace is attached"))
    }
}
