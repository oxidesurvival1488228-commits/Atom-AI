package com.atomai

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class ProjectBuildInspectorTest {
    @Test
    fun detectsPawnAndGradleWithoutExecutingThem() {
        val profiles = ProjectBuildInspector.inspect(listOf("gamemode/main.pwn", "include/a_samp.inc", "app/build.gradle.kts"))
        assertEquals(listOf("pawn", "gradle"), profiles.map { it.type })
        assertTrue(profiles.all { it.note.isNotBlank() })
    }

    @Test
    fun pawnProfileIncludesCrmpSupportFilesAndStatesRuntimeBoundary() {
        val profile = ProjectBuildInspector.inspect(
            listOf("gamemodes/main.pwn", "pawno/include/crmp.inc", "server.cfg")
        ).single()
        assertEquals("samp", profile.type)
        assertTrue("CRMP include must be detected", profile.detectedFiles.contains("pawno/include/crmp.inc"))
        assertTrue("server.cfg must be detected", profile.detectedFiles.contains("server.cfg"))
        assertTrue(profile.note.contains("runtime"))
    }

    @Test
    fun detectsGodotProjectsAndDocumentsExportPresetRequirement() {
        val profile = ProjectBuildInspector.inspect(
            listOf("project.godot", "scenes/main.tscn", "scripts/player.gd", "shaders/water.gdshader")
        ).single()
        assertEquals("godot", profile.type)
        assertTrue(profile.title.contains("2D / 3D"))
        assertTrue(profile.detectedFiles.contains("project.godot"))
        assertTrue(profile.note.contains("export_presets.cfg"))
    }

    @Test
    fun detectsUnityProjectByProjectVersionMarker() {
        val profiles = ProjectBuildInspector.inspect(listOf("Assets/Scripts/Player.cs", "ProjectSettings/ProjectVersion.txt"))
        assertEquals("unity", profiles.single().type)
    }

    @Test
    fun normalizesWindowsAndRelativePaths() {
        val profiles = ProjectBuildInspector.inspect(listOf(".\\\\gamemode\\\\main.pwn", "./ProjectSettings/ProjectVersion.txt"))
        assertEquals(listOf("pawn", "unity"), profiles.map { it.type })
    }

    @Test
    fun detectsBuildMarkersAfterTheFirstTwentyFiles() {
        val paths = (1..25).map { "docs/file-$it.txt" } + "project.godot"
        val profile = ProjectBuildInspector.inspect(paths).single()
        assertEquals("godot", profile.type)
        assertTrue(profile.detectedFiles.contains("project.godot"))
    }

    @Test
    fun unknownFilesProduceNoBuildProfile() {
        assertTrue(ProjectBuildInspector.inspect(listOf("README.md", "notes.txt")).isEmpty())
    }
}
