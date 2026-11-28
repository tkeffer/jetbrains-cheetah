package org.cheetah

import com.intellij.formatting.Alignment
import com.intellij.formatting.Block
import com.intellij.formatting.ChildAttributes
import com.intellij.formatting.FormattingContext
import com.intellij.formatting.FormattingModel
import com.intellij.formatting.FormattingModelBuilder
import com.intellij.formatting.FormattingModelProvider
import com.intellij.formatting.Indent
import com.intellij.formatting.Spacing
import com.intellij.formatting.Wrap
import com.intellij.lang.Language
import com.intellij.openapi.util.TextRange
import com.intellij.psi.PsiElement
import com.intellij.psi.codeStyle.CodeStyleSettingsCustomizable
import com.intellij.psi.codeStyle.CommonCodeStyleSettings
import com.intellij.psi.codeStyle.LanguageCodeStyleSettingsProvider
import org.cheetah.CheetahElementTypes as T

/**
 * Re-indents Cheetah directive lines according to block nesting (`#if`, `#for`, `#def`, ...).
 * Continuations (`#else`, `#elif`, ...) and `#end` line up with the directive that opened the block.
 * Everything else (the outer, template data text) is left exactly as it is.
 */
class CheetahFormattingModelBuilder : FormattingModelBuilder {
    override fun createModel(formattingContext: FormattingContext): FormattingModel {
        val file = formattingContext.containingFile
        val settings = formattingContext.codeStyleSettings
        val indentSize = settings.getIndentOptions(CheetahFileType.INSTANCE).INDENT_SIZE
        val root = CheetahRootBlock(file.textRange, buildChildren(file, file.text, indentSize))
        return FormattingModelProvider.createFormattingModelForPsiFile(file, root, settings)
    }

    private class Line(val start: Int, val end: Int, val depth: Int)

    private fun buildChildren(file: PsiElement, text: String, indentSize: Int): List<Block> {
        val lines = ArrayList<Line>()
        collectDirectiveLines(file, text, lines, 0)

        val blocks = ArrayList<Block>()
        var gapStart = 0
        var lastEnd = 0
        fun addText(from: Int, to: Int) {
            var s = from
            while (s < to && text[s].isWhitespace()) s++
            if (s >= to) return
            var e = to
            while (e > s && text[e - 1].isWhitespace()) e--
            blocks.add(CheetahLeafBlock(TextRange(lineStart(text, s).coerceAtLeast(from), e), Indent.getNoneIndent()))
        }
        for (line in lines) {
            if (line.start < lastEnd) continue
            addText(gapStart, lineStart(text, line.start))
            blocks.add(
                CheetahLeafBlock(
                    TextRange(line.start, line.end),
                    if (line.depth == 0) Indent.getNoneIndent() else Indent.getSpaceIndent(line.depth * indentSize),
                )
            )
            lastEnd = line.end
            val nl = text.indexOf('\n', line.end)
            gapStart = if (nl < 0) text.length else nl + 1
        }
        addText(gapStart, text.length)
        return blocks
    }

    private fun collectDirectiveLines(element: PsiElement, text: String, out: MutableList<Line>, blockDepth: Int) {
        var child = element.firstChild
        while (child != null) {
            val type = child.node.elementType
            when (type) {
                T.BLOCK -> collectDirectiveLines(child, text, out, blockDepth + 1)
                T.DIRECTIVE_STATEMENT, T.END_DIRECTIVE -> {
                    val parentIsBlock = child.parent.node.elementType == T.BLOCK
                    val isHeader = parentIsBlock && child.parent.firstChild === child
                    val name = child.text.removePrefix("#").takeWhile { it.isLetterOrDigit() }
                    val dedent = parentIsBlock &&
                        (type == T.END_DIRECTIVE || (!isHeader && name in CheetahDirectives.CONTINUATIONS))
                    val depth = if (isHeader || dedent) blockDepth - 1 else blockDepth
                    val start = child.textRange.startOffset
                    val ls = lineStart(text, start)
                    if (text.substring(ls, start).isBlank()) {
                        var end = text.indexOf('\n', child.textRange.endOffset).let { if (it < 0) text.length else it }
                        while (end > start && text[end - 1].isWhitespace()) end--
                        out.add(Line(start, end, depth.coerceAtLeast(0)))
                    }
                }
                else -> if (child.firstChild != null) collectDirectiveLines(child, text, out, blockDepth)
            }
            child = child.nextSibling
        }
    }

    private fun lineStart(text: String, offset: Int): Int = text.lastIndexOf('\n', offset - 1) + 1
}

private class CheetahRootBlock(private val range: TextRange, private val children: List<Block>) : Block {
    override fun getTextRange() = range
    override fun getSubBlocks() = children
    override fun getWrap(): Wrap? = null
    override fun getIndent(): Indent? = Indent.getNoneIndent()
    override fun getAlignment(): Alignment? = null
    override fun getSpacing(child1: Block?, child2: Block): Spacing? = null
    override fun getChildAttributes(newChildIndex: Int) = ChildAttributes(Indent.getNoneIndent(), null)
    override fun isIncomplete() = false
    override fun isLeaf() = false
}

private class CheetahLeafBlock(private val range: TextRange, private val indent: Indent) : Block {
    override fun getTextRange() = range
    override fun getSubBlocks(): List<Block> = emptyList()
    override fun getWrap(): Wrap? = null
    override fun getIndent(): Indent? = indent
    override fun getAlignment(): Alignment? = null
    override fun getSpacing(child1: Block?, child2: Block): Spacing? = null
    override fun getChildAttributes(newChildIndex: Int) = ChildAttributes(Indent.getNoneIndent(), null)
    override fun isIncomplete() = false
    override fun isLeaf() = true
}

class CheetahCodeStyleSettingsProvider : LanguageCodeStyleSettingsProvider() {
    override fun getLanguage(): Language = CheetahLanguage

    override fun customizeSettings(consumer: CodeStyleSettingsCustomizable, settingsType: SettingsType) {
        if (settingsType == SettingsType.INDENT_SETTINGS) {
            consumer.showStandardOptions("INDENT_SIZE", "USE_TAB_CHARACTER", "TAB_SIZE")
        }
    }

    override fun getCodeSample(settingsType: SettingsType): String = """
        #if ${'$'}show
        #for ${'$'}item in ${'$'}items
        <li>${'$'}item</li>
        #end for
        #else
        <p>Nothing</p>
        #end if
    """.trimIndent()

    override fun customizeDefaults(
        commonSettings: CommonCodeStyleSettings,
        indentOptions: CommonCodeStyleSettings.IndentOptions,
    ) {
        indentOptions.INDENT_SIZE = 4
    }
}
