package com.atomai

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class AtomToolProtocolTest {
    @Test
    fun parsesToolCallMarkerAndArguments() {
        val call = AtomToolProtocol.parse(
            """<atom_tool_call>{"tool":"project.read_file","arguments":{"file_id":"file-123"}}</atom_tool_call>"""
        )

        assertEquals("project.read_file", call?.name)
        assertEquals("file-123", call?.arguments?.optString("file_id"))
    }

    @Test
    fun ignoresOrdinaryAssistantText() {
        assertNull(AtomToolProtocol.parse("I can help inspect the project files."))
    }

    @Test
    fun ignoresMalformedToolJson() {
        assertNull(AtomToolProtocol.parse("<atom_tool_call>{not-json}</atom_tool_call>"))
    }

    @Test
    fun parsesStagedEditToolCall() {
        val call = AtomToolProtocol.parse(
            """<atom_tool_call>{"tool":"project.propose_edit","arguments":{"file_id":"f-1","summary":"Update screen","content":"Text"}}</atom_tool_call>"""
        )
        assertEquals("project.propose_edit", call?.name)
        assertEquals("f-1", call?.arguments?.optString("file_id"))
        assertEquals("Text", call?.arguments?.optString("content"))
    }

    @Test
    fun parsesNewFileProposalToolCall() {
        val call = AtomToolProtocol.parse(
            """<atom_tool_call>{"tool":"project.propose_create","arguments":{"path":"src/Main.kt","summary":"Add entry point","content":"fun main() {}"}}</atom_tool_call>"""
        )
        assertEquals("project.propose_create", call?.name)
        assertEquals("src/Main.kt", call?.arguments?.optString("path"))
    }

    @Test
    fun parsesMarkerInsideSurroundingText() {
        val call = AtomToolProtocol.parse(
            """Preparing inspection. <atom_tool_call>{"tool":"project.list_files","arguments":{}}</atom_tool_call>"""
        )

        assertTrue(call != null)
        assertEquals("project.list_files", call?.name)
    }
}
