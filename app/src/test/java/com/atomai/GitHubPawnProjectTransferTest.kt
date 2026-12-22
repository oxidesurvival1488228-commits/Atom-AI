package com.atomai

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class GitHubPawnProjectTransferTest {
    @Test
    fun acceptsPawnSourceAndIncludeFiles() {
        assertTrue(GitHubPawnProjectTransfer.supportedSource("gamemodes/main.pwn"))
        assertTrue(GitHubPawnProjectTransfer.supportedSource("pawno/include/a_samp.inc"))
        assertTrue(GitHubPawnProjectTransfer.supportedSource("server.pawn"))
    }

    @Test
    fun ignoresGeneratedFilesAndUnrelatedAssets() {
        assertFalse(GitHubPawnProjectTransfer.supportedSource("gamemodes/main.amx"))
        assertFalse(GitHubPawnProjectTransfer.supportedSource("models/player.dff"))
        assertFalse(GitHubPawnProjectTransfer.supportedSource(".git/config.pwn"))
        assertFalse(GitHubPawnProjectTransfer.supportedSource("node_modules/pkg/index.pwn"))
    }

    @Test
    fun normalizesWindowsSeparators() {
        assertTrue(GitHubPawnProjectTransfer.supportedSource("pawno\\include\\a_samp.inc"))
    }

    @Test
    fun rejectsUnsafeOrAmbiguousPaths() {
        assertFalse(GitHubPawnProjectTransfer.supportedSource("../outside.pwn"))
        assertFalse(GitHubPawnProjectTransfer.supportedSource("pawno/../outside.inc"))
        assertFalse(GitHubPawnProjectTransfer.supportedSource("/absolute/main.pwn"))
        assertFalse(GitHubPawnProjectTransfer.supportedSource("pawno//main.pwn"))
        assertFalse(GitHubPawnProjectTransfer.supportedSource("node_modules/pkg/main.pwn"))
    }

    @Test
    fun rejectsOverlongPathSegments() {
        val longName = "a".repeat(256) + ".pwn"
        assertFalse(GitHubPawnProjectTransfer.supportedSource("gamemodes/$longName"))
    }
}
