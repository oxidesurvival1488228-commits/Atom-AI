package com.atomai

import org.json.JSONObject

/** Durable checkpoint for the sequential Architect → Executor workflow. */
enum class AgentTaskStage { STARTED, ARCHITECTING, PLANNED, EXECUTING, COMPLETED, FAILED }

data class AgentTaskCheckpoint(
    val chatId: String,
    val task: String,
    val stage: AgentTaskStage,
    val architectBrief: String = "",
    val error: String = "",
    val updatedAt: Long = System.currentTimeMillis()
) {
    fun advance(next: AgentTaskStage, brief: String? = null): AgentTaskCheckpoint {
        require(next in allowedTransitions[stage].orEmpty()) {
            "Недопустимый переход задачи: $stage → $next"
        }
        return copy(stage = next, architectBrief = brief ?: architectBrief, error = "",
            updatedAt = System.currentTimeMillis())
    }

    fun fail(reason: String): AgentTaskCheckpoint {
        require(stage != AgentTaskStage.COMPLETED && stage != AgentTaskStage.FAILED) {
            "Завершённую задачу нельзя перевести в ошибку."
        }
        return copy(stage = AgentTaskStage.FAILED, error = reason.take(2000),
            updatedAt = System.currentTimeMillis())
    }

    /**
     * Reopens a failed task safely. A saved Architect brief resumes at PLANNED;
     * otherwise the workflow starts over so Architect can rebuild its plan.
     */
    fun resumeAfterFailure(): AgentTaskCheckpoint {
        require(stage == AgentTaskStage.FAILED) {
            "Возобновить можно только задачу, завершившуюся ошибкой."
        }
        return copy(
            stage = if (architectBrief.isNotBlank()) AgentTaskStage.PLANNED else AgentTaskStage.STARTED,
            error = "",
            updatedAt = System.currentTimeMillis()
        )
    }

    fun toJson(): String = JSONObject()
        .put("version", 1).put("chat_id", chatId).put("task", task)
        .put("stage", stage.name).put("architect_brief", architectBrief)
        .put("error", error).put("updated_at", updatedAt).toString()

    companion object {
        private val allowedTransitions = mapOf(
            AgentTaskStage.STARTED to setOf(AgentTaskStage.ARCHITECTING, AgentTaskStage.PLANNED, AgentTaskStage.EXECUTING),
            AgentTaskStage.ARCHITECTING to setOf(AgentTaskStage.PLANNED),
            AgentTaskStage.PLANNED to setOf(AgentTaskStage.EXECUTING),
            AgentTaskStage.EXECUTING to setOf(AgentTaskStage.COMPLETED)
        )

        fun start(chatId: String, task: String) = AgentTaskCheckpoint(
            chatId = chatId, task = task.take(12_000), stage = AgentTaskStage.STARTED
        )

        fun fromJson(source: String): AgentTaskCheckpoint? = runCatching {
            val json = JSONObject(source)
            require(json.optInt("version") == 1)
            AgentTaskCheckpoint(
                chatId = json.getString("chat_id"),
                task = json.getString("task"),
                stage = AgentTaskStage.valueOf(json.getString("stage")),
                architectBrief = json.optString("architect_brief"),
                error = json.optString("error"),
                updatedAt = json.optLong("updated_at")
            )
        }.getOrNull()
    }
}
