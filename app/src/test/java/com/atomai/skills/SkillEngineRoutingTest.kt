package com.atomai.skills

import org.junit.Assert.assertTrue
import org.junit.Test

class SkillEngineRoutingTest {
    @Test
    fun russianUiDesignTaskSelectsDesignCategory() {
        val categories = SkillEngine.categoriesForTask("Сделай редизайн интерфейса: типографика, отступы и доступность")
        assertTrue(categories.contains("design"))
    }

    @Test
    fun interactionPolishTaskSelectsDesignCategory() {
        val categories = SkillEngine.categoriesForTask("Polish button animations and microinteractions")
        assertTrue(categories.contains("design"))
    }
}
