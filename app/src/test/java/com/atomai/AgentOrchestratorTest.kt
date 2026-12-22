package com.atomai

import com.atomai.inference.isMalformedModelOutput
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class AgentOrchestratorTest {
    @Test
    fun standaloneGreetingsUseSimpleChatPath() {
        listOf("привет", "Привет!", "Здравствуйте.", "hello", "Hi!", "как дела?").forEach {
            assertTrue("$it should use the simple chat path",
                SimpleChatIntentPolicy.isSimpleChat(it, hasProject = false, hasAttachments = false))
        }
    }

    @Test
    fun simpleChatPathIsDisabledForTasksProjectsAndAttachments() {
        assertTrue(!SimpleChatIntentPolicy.isSimpleChat(
            "привет, помоги собрать APK", hasProject = false, hasAttachments = false
        ))
        assertTrue(!SimpleChatIntentPolicy.isSimpleChat(
            "привет", hasProject = true, hasAttachments = false
        ))
        assertTrue(!SimpleChatIntentPolicy.isSimpleChat(
            "привет", hasProject = false, hasAttachments = true
        ))
    }

    @Test
    fun malformedControlTokenLeaksAreRejectedButNormalTextIsPreserved() {
        assertTrue(isMalformedModelOutput("end中"))
        assertTrue(isMalformedModelOutput("END\n中"))
        assertTrue(isMalformedModelOutput("  end  "))
        assertTrue(!isMalformedModelOutput("Привет!"))
        assertTrue(!isMalformedModelOutput("The end is near."))
        assertTrue(!isMalformedModelOutput("你好！"))
    }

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
    fun explicitBuildRequestsEnableBuildDispatch() {
        listOf(
            "Собери APK",
            "Скомпилируй проект через Gradle",
            "Запусти сборку AAB",
            "Build the Android project"
        ).forEach { request ->
            assertTrue("Expected build dispatch for: $request", BuildActionIntentPolicy.allowsBuildDispatch(request))
            assertTrue("Expected build tools for: $request", BuildActionIntentPolicy.allowsBuildTools(request))
        }
    }

    @Test
    fun statusAndArtifactRequestsAllowToolsButNotBuildDispatch() {
        listOf(
            "Проверь статус последней сборки",
            "Скачай готовый APK",
            "Download the latest build artifact"
        ).forEach { request ->
            assertTrue("Expected build tools for: $request", BuildActionIntentPolicy.allowsBuildTools(request))
            assertTrue("Did not expect a new build for: $request", !BuildActionIntentPolicy.allowsBuildDispatch(request))
        }
    }

    @Test
    fun explicitBuildNegationsNeverGrantBuildCapabilities() {
        listOf(
            "Не собирай APK",
            "Не надо собирать APK",
            "Не запускай сборку APK",
            "Don't build the APK",
            "Do not compile the Android project",
            "Never assemble an APK"
        ).forEach { request ->
            assertTrue("Negated request must not allow tools: $request", !BuildActionIntentPolicy.allowsBuildTools(request))
            assertTrue("Negated request must not dispatch a build: $request", !BuildActionIntentPolicy.allowsBuildDispatch(request))
        }
    }

    @Test
    fun positiveBuildCommandAfterSeparateNegatedClauseIsStillRecognized() {
        val request = "Не объясняй теорию, собери APK"
        assertTrue(BuildActionIntentPolicy.allowsBuildTools(request))
        assertTrue(BuildActionIntentPolicy.allowsBuildDispatch(request))
    }

    @Test
    fun discussionAndUnrelatedRequestsCannotTriggerBuildTools() {
        listOf(
            "Что такое APK?",
            "Объясни, как работает Gradle",
            "Исправь ошибку в Kotlin",
            "Посмотри структуру проекта"
        ).forEach { request ->
            assertTrue("Unexpected build tools for: $request", !BuildActionIntentPolicy.allowsBuildTools(request))
            assertTrue("Unexpected build dispatch for: $request", !BuildActionIntentPolicy.allowsBuildDispatch(request))
        }
    }


    @Test
    fun explanatoryQuestionsCannotTriggerBuildActions() {
        listOf(
            "Как запустить сборку APK?",
            "Объясни, как собрать Android проект",
            "Explain how to build an APK",
            "Что означает команда compile для Gradle?"
        ).forEach { request ->
            assertTrue("Unexpected build tools for: $request", !BuildActionIntentPolicy.allowsBuildTools(request))
            assertTrue("Unexpected build dispatch for: $request", !BuildActionIntentPolicy.allowsBuildDispatch(request))
        }
    }

    @Test
    fun politeDirectBuildRequestsAreRecognized() {
        listOf(
            "Пожалуйста, собери APK",
            "Можешь собрать APK?",
            "Could you build the Android project?"
        ).forEach { request ->
            assertTrue("Expected build dispatch for: $request", BuildActionIntentPolicy.allowsBuildDispatch(request))
        }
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

    @Test
    fun threeDimensionalModelingUsesDedicatedRoute() {
        val plan = AgentOrchestrator.plan(
            task = "Создай процедурную 3D модель и подготовь экспорт в GLB",
            projectId = null,
            projectInstructions = ""
        )

        assertEquals(AgentDomain.THREE_D, plan.primaryDomain)
        assertTrue(plan.domains.contains(AgentDomain.THREE_D))
    }

    @Test
    fun gameDevelopmentStillSelectsGameRoute() {
        val plan = AgentOrchestrator.plan(
            task = "Создай игру на Godot с несколькими уровнями",
            projectId = null,
            projectInstructions = ""
        )

        assertEquals(AgentDomain.GAME, plan.primaryDomain)
    }


}
