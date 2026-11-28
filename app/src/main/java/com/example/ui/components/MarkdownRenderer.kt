package com.example.ui.components

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.CheckBox
import androidx.compose.material.icons.filled.CheckBoxOutlineBlank
import androidx.compose.material.icons.filled.Code
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.LinkAnnotation
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextLinkStyles
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.ui.theme.StudioMonoFontFamily
import kotlinx.coroutines.delay

sealed interface MarkdownBlock {
    data class Heading(val level: Int, val text: String) : MarkdownBlock
    data class CodeBlock(val language: String, val code: String, val isClosed: Boolean) : MarkdownBlock
    data class BulletItem(val indent: Int, val text: String, val checked: Boolean? = null) : MarkdownBlock
    data class OrderedItem(val indent: Int, val number: String, val text: String) : MarkdownBlock
    data class BlockQuote(val lines: List<String>) : MarkdownBlock
    data class TableBlock(val headers: List<String>, val rows: List<List<String>>) : MarkdownBlock
    data object Divider : MarkdownBlock
    data class Paragraph(val text: String) : MarkdownBlock
}

@Composable
fun MarkdownText(
    text: String,
    modifier: Modifier = Modifier,
    baseStyle: TextStyle = MaterialTheme.typography.bodyLarge,
    isJsonDocument: Boolean = false,
    onCodeCopied: (() -> Unit)? = null
) {
    val trimmed = text.trim()
    if (trimmed.isEmpty()) return

    if (isJsonDocument && (trimmed.startsWith("{") || trimmed.startsWith("[")) && !trimmed.contains("```")) {
        MarkdownCodeBlock(
            language = "json",
            code = trimmed,
            isClosed = true,
            onCodeCopied = onCodeCopied,
            modifier = modifier
        )
        return
    }

    val blocks = remember(text) { parseMarkdownBlocks(text) }

    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        blocks.forEach { block ->
            when (block) {
                is MarkdownBlock.Heading -> {
                    val headingStyle = when (block.level) {
                        1 -> MaterialTheme.typography.headlineSmall
                        2 -> MaterialTheme.typography.titleLarge
                        3 -> MaterialTheme.typography.titleMedium
                        else -> MaterialTheme.typography.titleSmall
                    }
                    SelectionContainer {
                        Text(
                            text = rememberInlineMarkdown(block.text, headingStyle),
                            style = headingStyle,
                            color = MaterialTheme.colorScheme.onSurface,
                            modifier = Modifier.padding(top = 4.dp)
                        )
                    }
                }

                is MarkdownBlock.CodeBlock -> {
                    MarkdownCodeBlock(
                        language = block.language,
                        code = block.code,
                        isClosed = block.isClosed,
                        onCodeCopied = onCodeCopied
                    )
                }

                is MarkdownBlock.BulletItem -> {
                    val startPad = (block.indent * 12).dp
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(start = startPad),
                        verticalAlignment = Alignment.Top
                    ) {
                        if (block.checked != null) {
                            Icon(
                                imageVector = if (block.checked) {
                                    Icons.Filled.CheckBox
                                } else {
                                    Icons.Filled.CheckBoxOutlineBlank
                                },
                                contentDescription = if (block.checked) "Checked" else "Unchecked",
                                tint = if (block.checked) {
                                    MaterialTheme.colorScheme.primary
                                } else {
                                    MaterialTheme.colorScheme.onSurfaceVariant
                                },
                                modifier = Modifier
                                    .padding(top = 3.dp, end = 8.dp)
                                    .size(16.dp)
                            )
                        } else {
                            Text(
                                text = "•",
                                style = baseStyle.copy(fontWeight = FontWeight.Bold),
                                color = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.padding(end = 8.dp)
                            )
                        }
                        SelectionContainer(modifier = Modifier.weight(1f)) {
                            Text(
                                text = rememberInlineMarkdown(block.text, baseStyle),
                                style = baseStyle,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                        }
                    }
                }

                is MarkdownBlock.OrderedItem -> {
                    val startPad = (block.indent * 12).dp
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(start = startPad),
                        verticalAlignment = Alignment.Top
                    ) {
                        Text(
                            text = "${block.number}.",
                            style = baseStyle.copy(
                                fontFamily = StudioMonoFontFamily,
                                fontWeight = FontWeight.SemiBold,
                                fontSize = (baseStyle.fontSize.value - 1f).sp
                            ),
                            color = MaterialTheme.colorScheme.secondary,
                            modifier = Modifier.padding(top = 1.dp, end = 8.dp)
                        )
                        SelectionContainer(modifier = Modifier.weight(1f)) {
                            Text(
                                text = rememberInlineMarkdown(block.text, baseStyle),
                                style = baseStyle,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                        }
                    }
                }

                is MarkdownBlock.BlockQuote -> {
                    Surface(
                        color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.25f),
                        shape = MaterialTheme.shapes.small,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(IntrinsicSize.Min)
                        ) {
                            Box(
                                modifier = Modifier
                                    .width(4.dp)
                                    .fillMaxHeight()
                                    .background(MaterialTheme.colorScheme.primary)
                            )
                            Column(
                                modifier = Modifier
                                    .weight(1f)
                                    .padding(horizontal = 12.dp, vertical = 8.dp),
                                verticalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                block.lines.forEach { line ->
                                    SelectionContainer {
                                        Text(
                                            text = rememberInlineMarkdown(line, baseStyle),
                                            style = baseStyle.copy(fontStyle = FontStyle.Italic),
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                }
                            }
                        }
                    }
                }

                is MarkdownBlock.TableBlock -> {
                    MarkdownTable(
                        headers = block.headers,
                        rows = block.rows,
                        baseStyle = baseStyle
                    )
                }

                MarkdownBlock.Divider -> {
                    HorizontalDivider(
                        color = MaterialTheme.colorScheme.outlineVariant,
                        modifier = Modifier.padding(vertical = 4.dp)
                    )
                }

                is MarkdownBlock.Paragraph -> {
                    SelectionContainer {
                        Text(
                            text = rememberInlineMarkdown(block.text, baseStyle),
                            style = baseStyle,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                    }
                }
            }
        }
    }
}

@Composable
fun MarkdownCodeBlock(
    language: String,
    code: String,
    isClosed: Boolean,
    onCodeCopied: (() -> Unit)? = null,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    var copiedRecently by remember { mutableStateOf(false) }

    LaunchedEffect(copiedRecently) {
        if (copiedRecently) {
            delay(1500L)
            copiedRecently = false
        }
    }

    val highlightedCode = rememberHighlightedCode(
        code = code,
        language = language,
        keywordColor = MaterialTheme.colorScheme.primary,
        typeColor = MaterialTheme.colorScheme.secondary,
        stringColor = MaterialTheme.colorScheme.tertiary,
        commentColor = MaterialTheme.colorScheme.onSurfaceVariant,
        defaultColor = MaterialTheme.colorScheme.onSurface
    )

    Surface(
        color = MaterialTheme.colorScheme.surfaceContainerLowest,
        shape = MaterialTheme.shapes.medium,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        modifier = modifier
            .fillMaxWidth()
            .testTag("markdown_code_block")
    ) {
        Column(modifier = Modifier.fillMaxWidth()) {
            // Header bar
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(MaterialTheme.colorScheme.surfaceContainerHigh)
                    .padding(horizontal = 12.dp, vertical = 6.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Icon(
                        imageVector = Icons.Filled.Code,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.secondary,
                        modifier = Modifier.size(14.dp)
                    )
                    Text(
                        text = language.ifBlank { "code" }.uppercase(),
                        style = MaterialTheme.typography.labelSmall.copy(
                            fontFamily = StudioMonoFontFamily
                        ),
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    if (!isClosed) {
                        Text(
                            text = "• streaming",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.primary
                        )
                    }
                }

                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier
                        .clip(MaterialTheme.shapes.extraSmall)
                        .clickable {
                            val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
                            clipboard?.setPrimaryClip(ClipData.newPlainText("Code Snippet", code))
                            copiedRecently = true
                            onCodeCopied?.invoke()
                        }
                        .padding(horizontal = 8.dp, vertical = 4.dp)
                        .testTag("copy_code_block_button")
                ) {
                    Icon(
                        imageVector = if (copiedRecently) Icons.Filled.Check else Icons.Filled.ContentCopy,
                        contentDescription = "Copy code",
                        tint = if (copiedRecently) {
                            MaterialTheme.colorScheme.primary
                        } else {
                            MaterialTheme.colorScheme.onSurfaceVariant
                        },
                        modifier = Modifier.size(13.dp)
                    )
                    Spacer(modifier = Modifier.width(4.dp))
                    Text(
                        text = if (copiedRecently) "Copied" else "Copy",
                        style = MaterialTheme.typography.labelSmall,
                        color = if (copiedRecently) {
                            MaterialTheme.colorScheme.primary
                        } else {
                            MaterialTheme.colorScheme.onSurfaceVariant
                        }
                    )
                }
            }

            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)

            // Horizontally scrollable monospace code body
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState())
                    .padding(12.dp)
            ) {
                SelectionContainer {
                    Text(
                        text = highlightedCode,
                        style = TextStyle(
                            fontFamily = StudioMonoFontFamily,
                            fontSize = 12.5.sp,
                            lineHeight = 19.sp
                        ),
                        softWrap = false
                    )
                }
            }
        }
    }
}

@Composable
private fun MarkdownTable(
    headers: List<String>,
    rows: List<List<String>>,
    baseStyle: TextStyle
) {
    val columnCount = maxOf(headers.size, rows.maxOfOrNull { it.size } ?: 0).coerceAtLeast(1)
    Surface(
        color = MaterialTheme.colorScheme.surfaceContainerLowest,
        shape = MaterialTheme.shapes.small,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState())
        ) {
            Row(
                modifier = Modifier
                    .background(MaterialTheme.colorScheme.surfaceContainerHigh)
                    .padding(vertical = 8.dp, horizontal = 10.dp),
                horizontalArrangement = Arrangement.spacedBy(16.dp)
            ) {
                for (c in 0 until columnCount) {
                    val cellText = headers.getOrElse(c) { "" }
                    Text(
                        text = rememberInlineMarkdown(cellText, baseStyle.copy(fontSize = 13.sp)),
                        style = baseStyle.copy(fontSize = 13.sp, fontWeight = FontWeight.SemiBold),
                        color = MaterialTheme.colorScheme.onSurface,
                        modifier = Modifier.width(128.dp)
                    )
                }
            }
            rows.forEachIndexed { rIdx, row ->
                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                Row(
                    modifier = Modifier
                        .background(
                            if (rIdx % 2 == 1) {
                                MaterialTheme.colorScheme.surfaceContainerLow.copy(alpha = 0.55f)
                            } else {
                                Color.Transparent
                            }
                        )
                        .padding(vertical = 7.dp, horizontal = 10.dp),
                    horizontalArrangement = Arrangement.spacedBy(16.dp)
                ) {
                    for (c in 0 until columnCount) {
                        val cellText = row.getOrElse(c) { "" }
                        SelectionContainer {
                            Text(
                                text = rememberInlineMarkdown(cellText, baseStyle.copy(fontSize = 12.5.sp)),
                                style = baseStyle.copy(fontSize = 12.5.sp),
                                color = MaterialTheme.colorScheme.onSurface,
                                modifier = Modifier.width(128.dp)
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun rememberInlineMarkdown(
    text: String,
    baseStyle: TextStyle
): AnnotatedString {
    val inlineCodeBg = MaterialTheme.colorScheme.surfaceContainerHighest
    val inlineCodeColor = MaterialTheme.colorScheme.secondary
    val linkColor = MaterialTheme.colorScheme.primary
    return remember(text, baseStyle, inlineCodeBg, inlineCodeColor, linkColor) {
        parseInlineMarkdown(
            text = text,
            baseFontSize = baseStyle.fontSize,
            inlineCodeBg = inlineCodeBg,
            inlineCodeColor = inlineCodeColor,
            linkColor = linkColor
        )
    }
}

@Composable
private fun rememberHighlightedCode(
    code: String,
    language: String,
    keywordColor: Color,
    typeColor: Color,
    stringColor: Color,
    commentColor: Color,
    defaultColor: Color
): AnnotatedString {
    return remember(code, language, keywordColor, typeColor, stringColor, commentColor, defaultColor) {
        highlightCode(
            code = code,
            language = language,
            keywordColor = keywordColor,
            typeColor = typeColor,
            stringColor = stringColor,
            commentColor = commentColor,
            defaultColor = defaultColor
        )
    }
}

internal fun parseMarkdownBlocks(input: String): List<MarkdownBlock> {
    val lines = input.replace("\r\n", "\n").lines()
    val blocks = mutableListOf<MarkdownBlock>()
    val paragraphBuffer = mutableListOf<String>()

    fun flushParagraph() {
        if (paragraphBuffer.isNotEmpty()) {
            blocks.add(MarkdownBlock.Paragraph(paragraphBuffer.joinToString("\n")))
            paragraphBuffer.clear()
        }
    }

    var i = 0
    while (i < lines.size) {
        val line = lines[i]
        val trimmed = line.trim()

        // 1. Fenced Code Block (``` or ~~~)
        if (trimmed.startsWith("```") || trimmed.startsWith("~~~")) {
            flushParagraph()
            val fence = if (trimmed.startsWith("```")) "```" else "~~~"
            val lang = trimmed.removePrefix(fence).trim()
            val codeLines = mutableListOf<String>()
            var closed = false
            i++
            while (i < lines.size) {
                val candidate = lines[i]
                if (candidate.trim().startsWith(fence)) {
                    closed = true
                    i++
                    break
                }
                codeLines.add(candidate)
                i++
            }
            blocks.add(
                MarkdownBlock.CodeBlock(
                    language = lang,
                    code = codeLines.joinToString("\n"),
                    isClosed = closed
                )
            )
            continue
        }

        // 2. Blank line
        if (trimmed.isEmpty()) {
            flushParagraph()
            i++
            continue
        }

        // 3. Horizontal Rule
        if (trimmed.matches(Regex("^(-{3,}|\\*{3,}|_{3,})$"))) {
            flushParagraph()
            blocks.add(MarkdownBlock.Divider)
            i++
            continue
        }

        // 4. ATX Heading (# ... ######)
        val headingMatch = Regex("^(#{1,6})\\s+(.+)$").find(trimmed)
        if (headingMatch != null) {
            flushParagraph()
            val level = headingMatch.groupValues[1].length
            val headingText = headingMatch.groupValues[2].trimEnd('#').trim()
            blocks.add(MarkdownBlock.Heading(level, headingText))
            i++
            continue
        }

        // 5. Markdown Table (header + separator row)
        if (trimmed.startsWith("|") && i + 1 < lines.size && isTableSeparatorLine(lines[i + 1])) {
            flushParagraph()
            val headers = parseTableRow(trimmed)
            val rows = mutableListOf<List<String>>()
            i += 2
            while (i < lines.size) {
                val rowTrimmed = lines[i].trim()
                if (!rowTrimmed.startsWith("|") && !rowTrimmed.contains("|")) break
                if (rowTrimmed.isEmpty()) break
                rows.add(parseTableRow(rowTrimmed))
                i++
            }
            blocks.add(MarkdownBlock.TableBlock(headers, rows))
            continue
        }

        // 6. Blockquote
        if (trimmed.startsWith(">")) {
            flushParagraph()
            val quoteLines = mutableListOf<String>()
            while (i < lines.size) {
                val qTrimmed = lines[i].trim()
                if (!qTrimmed.startsWith(">")) break
                quoteLines.add(qTrimmed.removePrefix(">").trimStart())
                i++
            }
            blocks.add(MarkdownBlock.BlockQuote(quoteLines))
            continue
        }

        // 7. Bullet or Task List item
        val bulletMatch = Regex("^(\\s*)[*+-]\\s+(.+)$").find(line)
        if (bulletMatch != null) {
            flushParagraph()
            val indent = (bulletMatch.groupValues[1].length / 2).coerceAtMost(4)
            val content = bulletMatch.groupValues[2]
            val taskMatch = Regex("^\\[([ xX])]\\s+(.+)$").find(content)
            if (taskMatch != null) {
                val checked = taskMatch.groupValues[1].equals("x", ignoreCase = true)
                blocks.add(MarkdownBlock.BulletItem(indent, taskMatch.groupValues[2], checked))
            } else {
                blocks.add(MarkdownBlock.BulletItem(indent, content))
            }
            i++
            continue
        }

        // 8. Ordered List item
        val orderedMatch = Regex("^(\\s*)(\\d+)[.)]\\s+(.+)$").find(line)
        if (orderedMatch != null) {
            flushParagraph()
            val indent = (orderedMatch.groupValues[1].length / 2).coerceAtMost(4)
            blocks.add(
                MarkdownBlock.OrderedItem(
                    indent = indent,
                    number = orderedMatch.groupValues[2],
                    text = orderedMatch.groupValues[3]
                )
            )
            i++
            continue
        }

        // 9. Plain paragraph line
        paragraphBuffer.add(line)
        i++
    }

    flushParagraph()
    return blocks
}

private fun isTableSeparatorLine(line: String): Boolean {
    val trimmed = line.trim()
    if (!trimmed.contains("-")) return false
    return trimmed.matches(Regex("^\\|?(\\s*:?-{3,}:?\\s*\\|)+(\\s*:?-{3,}:?\\s*)?\\|?$"))
}

private fun parseTableRow(line: String): List<String> {
    return line.trim()
        .removePrefix("|")
        .removeSuffix("|")
        .split("|")
        .map { it.trim() }
}

private fun parseInlineMarkdown(
    text: String,
    baseFontSize: androidx.compose.ui.unit.TextUnit,
    inlineCodeBg: Color,
    inlineCodeColor: Color,
    linkColor: Color
): AnnotatedString = buildAnnotatedString {
    var i = 0
    val n = text.length
    val codeFontSize = if (baseFontSize != androidx.compose.ui.unit.TextUnit.Unspecified) {
        (baseFontSize.value * 0.9f).sp
    } else {
        13.sp
    }

    while (i < n) {
        // 1. Inline code: `...`
        if (text[i] == '`') {
            val end = text.indexOf('`', startIndex = i + 1)
            if (end != -1) {
                val codeContent = text.substring(i + 1, end)
                withStyle(
                    SpanStyle(
                        fontFamily = StudioMonoFontFamily,
                        fontSize = codeFontSize,
                        background = inlineCodeBg,
                        color = inlineCodeColor
                    )
                ) {
                    append(" $codeContent ")
                }
                i = end + 1
                continue
            }
        }

        // 2. Link: [label](url)
        if (text[i] == '[') {
            val closeBracket = text.indexOf(']', startIndex = i + 1)
            if (closeBracket != -1 && closeBracket + 1 < n && text[closeBracket + 1] == '(') {
                val closeParen = text.indexOf(')', startIndex = closeBracket + 2)
                if (closeParen != -1) {
                    val label = text.substring(i + 1, closeBracket)
                    val url = text.substring(closeBracket + 2, closeParen).trim()
                    val isSafeWebUrl = url.startsWith("https://", ignoreCase = true) ||
                        url.startsWith("http://", ignoreCase = true)
                    if (isSafeWebUrl) {
                        pushLink(
                            LinkAnnotation.Url(
                                url = url,
                                styles = TextLinkStyles(
                                    style = SpanStyle(
                                        color = linkColor,
                                        textDecoration = TextDecoration.Underline,
                                        fontWeight = FontWeight.Medium
                                    )
                                )
                            )
                        )
                        append(label)
                        pop()
                    } else {
                        withStyle(
                            SpanStyle(
                                color = linkColor,
                                textDecoration = TextDecoration.Underline
                            )
                        ) {
                            append(label)
                        }
                    }
                    i = closeParen + 1
                    continue
                }
            }
        }

        // 3. Bold + Italic: ***...*** or ___...___
        if (i + 2 < n && ((text.startsWith("***", i)) || text.startsWith("___", i))) {
            val marker = text.substring(i, i + 3)
            val end = text.indexOf(marker, startIndex = i + 3)
            if (end != -1) {
                withStyle(SpanStyle(fontWeight = FontWeight.Bold, fontStyle = FontStyle.Italic)) {
                    append(text.substring(i + 3, end))
                }
                i = end + 3
                continue
            }
        }

        // 4. Bold: **...** or __...__
        if (i + 1 < n && (text.startsWith("**", i) || text.startsWith("__", i))) {
            val marker = text.substring(i, i + 2)
            val end = text.indexOf(marker, startIndex = i + 2)
            if (end != -1) {
                withStyle(SpanStyle(fontWeight = FontWeight.Bold)) {
                    append(
                        parseInlineMarkdown(
                            text = text.substring(i + 2, end),
                            baseFontSize = baseFontSize,
                            inlineCodeBg = inlineCodeBg,
                            inlineCodeColor = inlineCodeColor,
                            linkColor = linkColor
                        )
                    )
                }
                i = end + 2
                continue
            }
        }

        // 5. Strikethrough: ~~...~~
        if (i + 1 < n && text.startsWith("~~", i)) {
            val end = text.indexOf("~~", startIndex = i + 2)
            if (end != -1) {
                withStyle(SpanStyle(textDecoration = TextDecoration.LineThrough)) {
                    append(text.substring(i + 2, end))
                }
                i = end + 2
                continue
            }
        }

        // 6. Italic: *...* (and _..._ only on word boundaries so snake_case stays intact)
        if (text[i] == '*') {
            val end = text.indexOf('*', startIndex = i + 1)
            if (end != -1 && end > i + 1 && text[i + 1] != ' ') {
                withStyle(SpanStyle(fontStyle = FontStyle.Italic)) {
                    append(text.substring(i + 1, end))
                }
                i = end + 1
                continue
            }
        }
        if (text[i] == '_' && (i == 0 || !text[i - 1].isLetterOrDigit())) {
            val end = text.indexOf('_', startIndex = i + 1)
            if (end != -1 && end > i + 1 && (end + 1 >= n || !text[end + 1].isLetterOrDigit())) {
                withStyle(SpanStyle(fontStyle = FontStyle.Italic)) {
                    append(text.substring(i + 1, end))
                }
                i = end + 1
                continue
            }
        }

        append(text[i])
        i++
    }
}

private val CODE_KEYWORDS = setOf(
    "fun", "val", "var", "class", "interface", "object", "data", "sealed", "enum",
    "package", "import", "return", "if", "else", "when", "for", "while", "do",
    "try", "catch", "finally", "throw", "suspend", "private", "public", "internal",
    "override", "open", "abstract", "companion", "true", "false", "null",
    "def", "async", "await", "lambda", "from", "as", "with", "yield", "None", "True", "False",
    "const", "let", "function", "export", "default", "type", "extends", "implements",
    "SELECT", "FROM", "WHERE", "INSERT", "INTO", "VALUES", "UPDATE", "DELETE", "JOIN", "ON"
)

private fun highlightCode(
    code: String,
    language: String,
    keywordColor: Color,
    typeColor: Color,
    stringColor: Color,
    commentColor: Color,
    defaultColor: Color
): AnnotatedString = buildAnnotatedString {
    val isJson = language.equals("json", ignoreCase = true)
    val lines = code.lines()

    lines.forEachIndexed { lineIdx, line ->
        var i = 0
        val len = line.length
        while (i < len) {
            // Line comments // or # (non-JSON)
            if (!isJson && ((i + 1 < len && line[i] == '/' && line[i + 1] == '/') ||
                    (line[i] == '#' && (language.equals("python", true) || language.equals("py", true) || language.equals("bash", true) || language.equals("sh", true) || language.equals("yaml", true))))
            ) {
                withStyle(SpanStyle(color = commentColor, fontStyle = FontStyle.Italic)) {
                    append(line.substring(i))
                }
                i = len
                continue
            }

            // String literals "..." or '...'
            if (line[i] == '"' || line[i] == '\'') {
                val quote = line[i]
                var end = i + 1
                while (end < len) {
                    if (line[end] == '\\' && end + 1 < len) {
                        end += 2
                    } else if (line[end] == quote) {
                        end++
                        break
                    } else {
                        end++
                    }
                }
                val literal = line.substring(i, end)
                val isJsonKey = isJson && quote == '"' && line.drop(end).trimStart().startsWith(":")
                withStyle(SpanStyle(color = if (isJsonKey) typeColor else stringColor)) {
                    append(literal)
                }
                i = end
                continue
            }

            // Annotations (@Composable, @Keep, etc.)
            if (line[i] == '@' && i + 1 < len && line[i + 1].isLetter()) {
                var end = i + 1
                while (end < len && (line[end].isLetterOrDigit() || line[end] == '_')) end++
                withStyle(SpanStyle(color = typeColor, fontWeight = FontWeight.Medium)) {
                    append(line.substring(i, end))
                }
                i = end
                continue
            }

            // Numbers
            if (line[i].isDigit() && (i == 0 || !line[i - 1].isLetterOrDigit())) {
                var end = i + 1
                while (end < len && (line[end].isLetterOrDigit() || line[end] == '.' || line[end] == '_')) end++
                withStyle(SpanStyle(color = stringColor)) {
                    append(line.substring(i, end))
                }
                i = end
                continue
            }

            // Identifiers / Keywords / Types
            if (line[i].isLetter() || line[i] == '_') {
                var end = i + 1
                while (end < len && (line[end].isLetterOrDigit() || line[end] == '_')) end++
                val word = line.substring(i, end)
                val color = when {
                    word in CODE_KEYWORDS -> keywordColor
                    word.first().isUpperCase() && word.any { it.isLowerCase() } -> typeColor
                    else -> defaultColor
                }
                val weight = if (word in CODE_KEYWORDS) FontWeight.SemiBold else FontWeight.Normal
                withStyle(SpanStyle(color = color, fontWeight = weight)) {
                    append(word)
                }
                i = end
                continue
            }

            withStyle(SpanStyle(color = defaultColor)) {
                append(line[i])
            }
            i++
        }
        if (lineIdx < lines.lastIndex) {
            append('\n')
        }
    }
}
