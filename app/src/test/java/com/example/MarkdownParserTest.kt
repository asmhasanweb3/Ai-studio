package com.example

import com.example.ui.components.MarkdownBlock
import com.example.ui.components.parseMarkdownBlocks
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class MarkdownParserTest {

    @Test
    fun parsesHeadingsListsCodeBlocksAndTables() {
        val sample = """
            # Architecture Overview
            Here is an **important** summary with `inlineCode`.

            - First bullet
              - Nested bullet
            - [x] Completed task

            1. Step one
            2. Step two

            > Keep state hoisted above UI leaves.

            ```kotlin
            @Composable
            fun Greeting(name: String) {
                Text("Hello")
            }
            ```

            | Model | Speed |
            | --- | --- |
            | Gemini 3.8 Flash | Fast |
        """.trimIndent()

        val blocks = parseMarkdownBlocks(sample)
        assertTrue(blocks[0] is MarkdownBlock.Heading)
        assertEquals("Architecture Overview", (blocks[0] as MarkdownBlock.Heading).text)

        assertTrue(blocks.any { it is MarkdownBlock.BulletItem && it.checked == true })
        assertTrue(blocks.any { it is MarkdownBlock.OrderedItem && it.number == "2" })
        assertTrue(blocks.any { it is MarkdownBlock.BlockQuote })

        val codeBlock = blocks.filterIsInstance<MarkdownBlock.CodeBlock>().single()
        assertEquals("kotlin", codeBlock.language)
        assertTrue(codeBlock.isClosed)
        assertTrue(codeBlock.code.contains("fun Greeting"))

        val table = blocks.filterIsInstance<MarkdownBlock.TableBlock>().single()
        assertEquals(listOf("Model", "Speed"), table.headers)
        assertEquals(listOf(listOf("Gemini 3.8 Flash", "Fast")), table.rows)
    }

    @Test
    fun parsesStreamingUnclosedCodeBlockGracefully() {
        val streaming = """
            Generating snippet:

            ```json
            {
              "status": "streaming"
        """.trimIndent()

        val blocks = parseMarkdownBlocks(streaming)
        val codeBlock = blocks.filterIsInstance<MarkdownBlock.CodeBlock>().single()
        assertEquals("json", codeBlock.language)
        assertFalse(codeBlock.isClosed)
        assertTrue(codeBlock.code.contains("\"status\": \"streaming\""))
    }
}
