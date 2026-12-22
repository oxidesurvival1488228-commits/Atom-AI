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
    fun parsesChunkedReadArguments() {
        val call = AtomToolProtocol.parse(
            """<atom_tool_call>{"tool":"project.read_file","arguments":{"file_id":"large-file","offset_chars":120000,"limit_chars":60000}}</atom_tool_call>"""
        )
        assertEquals("project.read_file", call?.name)
        assertEquals(120000, call?.arguments?.optInt("offset_chars"))
        assertEquals(60000, call?.arguments?.optInt("limit_chars"))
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
    fun parsesBackupRestoreProposalToolCall() {
        val call = AtomToolProtocol.parse(
            """<atom_tool_call>{"tool":"project.propose_restore","arguments":{"file_id":"f-2","backup_name":"Main.kt.123.bak"}}</atom_tool_call>"""
        )
        assertEquals("project.propose_restore", call?.name)
        assertEquals("Main.kt.123.bak", call?.arguments?.optString("backup_name"))
    }

    @Test
    fun parsesMarkerInsideSurroundingText() {
        val call = AtomToolProtocol.parse(
            """Preparing inspection. <atom_tool_call>{"tool":"project.list_files","arguments":{}}</atom_tool_call>"""
        )

        assertTrue(call != null)
        assertEquals("project.list_files", call?.name)
    }
    @Test
    fun parsesNestedObjectsAndBracesInsideJsonStrings() {
        val call = AtomToolProtocol.parse(
            """<atom_tool_call>{"tool":"project.propose_create","arguments":{"content":"fun main() { return 1 }","metadata":{"nested":true}}}</atom_tool_call>"""
        )
        assertEquals("project.propose_create", call?.name)
        assertEquals("fun main() { return 1 }", call?.arguments?.optString("content"))
        assertEquals(true, call?.arguments?.optJSONObject("metadata")?.optBoolean("nested"))
    }

    @Test
    fun parsesOnlyFirstToolCallWhenModelEmitsSeveral() {
        val call = AtomToolProtocol.parse(
            """<atom_tool_call>{"tool":"project.list_files","arguments":{}}</atom_tool_call>
               <atom_tool_call>{"tool":"project.read_file","arguments":{"file_id":"second"}}</atom_tool_call>"""
        )
        assertEquals("project.list_files", call?.name)
    }

}
