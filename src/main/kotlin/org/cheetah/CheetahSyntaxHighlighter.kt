package org.cheetah

import com.intellij.lexer.Lexer
import com.intellij.openapi.editor.DefaultLanguageHighlighterColors
import com.intellij.openapi.editor.colors.EditorColorsScheme
import com.intellij.openapi.editor.colors.TextAttributesKey
import com.intellij.openapi.editor.colors.TextAttributesKey.createTextAttributesKey
import com.intellij.openapi.editor.ex.util.LayerDescriptor
import com.intellij.openapi.editor.ex.util.LayeredLexerEditorHighlighter
import com.intellij.openapi.fileTypes.EditorHighlighterProvider
import com.intellij.openapi.fileTypes.FileType
import com.intellij.openapi.fileTypes.LanguageFileType
import com.intellij.openapi.fileTypes.SyntaxHighlighter
import com.intellij.openapi.fileTypes.SyntaxHighlighterBase
import com.intellij.openapi.fileTypes.SyntaxHighlighterFactory
import com.intellij.openapi.editor.highlighter.EditorHighlighter
import com.intellij.openapi.options.colors.AttributesDescriptor
import com.intellij.openapi.options.colors.ColorDescriptor
import com.intellij.openapi.options.colors.ColorSettingsPage
import com.intellij.openapi.project.Project
import com.intellij.openapi.vfs.VirtualFile
import com.intellij.psi.tree.IElementType
import org.cheetah.CheetahElementTypes as T
import javax.swing.Icon

object CheetahColors {
    val COMMENT = createTextAttributesKey("CHEETAH_COMMENT", DefaultLanguageHighlighterColors.LINE_COMMENT)
    val DIRECTIVE = createTextAttributesKey("CHEETAH_DIRECTIVE", DefaultLanguageHighlighterColors.KEYWORD)
    val DIRECTIVE_ARGS = createTextAttributesKey("CHEETAH_DIRECTIVE_ARGS", DefaultLanguageHighlighterColors.IDENTIFIER)
    val PLACEHOLDER_START = createTextAttributesKey("CHEETAH_PLACEHOLDER_START", DefaultLanguageHighlighterColors.METADATA)
    val IDENT = createTextAttributesKey("CHEETAH_IDENTIFIER", DefaultLanguageHighlighterColors.INSTANCE_FIELD)
    val DOT = createTextAttributesKey("CHEETAH_DOT", DefaultLanguageHighlighterColors.DOT)
    val BRACES = createTextAttributesKey("CHEETAH_BRACES", DefaultLanguageHighlighterColors.BRACES)
    val EXPR = createTextAttributesKey("CHEETAH_EXPRESSION", DefaultLanguageHighlighterColors.IDENTIFIER)
    val STRING = createTextAttributesKey("CHEETAH_STRING", DefaultLanguageHighlighterColors.STRING)
}

class CheetahSyntaxHighlighter : SyntaxHighlighterBase() {
    override fun getHighlightingLexer(): Lexer = CheetahLexer()

    override fun getTokenHighlights(tokenType: IElementType?): Array<TextAttributesKey> = when (tokenType) {
        T.COMMENT -> arrayOf(CheetahColors.COMMENT)
        T.DIRECTIVE -> arrayOf(CheetahColors.DIRECTIVE)
        T.ARG_TEXT, T.ARG_IDENT -> arrayOf(CheetahColors.DIRECTIVE_ARGS)
        T.ARG_STRING -> arrayOf(CheetahColors.STRING)
        T.PLACEHOLDER_START -> arrayOf(CheetahColors.PLACEHOLDER_START)
        T.IDENT -> arrayOf(CheetahColors.IDENT)
        T.DOT -> arrayOf(CheetahColors.DOT)
        T.RBRACE -> arrayOf(CheetahColors.BRACES)
        T.PLACEHOLDER_ARGS, T.PLACEHOLDER_EXPR -> arrayOf(CheetahColors.EXPR)
        else -> emptyArray()
    }
}

class CheetahSyntaxHighlighterFactory : SyntaxHighlighterFactory() {
    override fun getSyntaxHighlighter(project: Project?, virtualFile: VirtualFile?): SyntaxHighlighter =
        CheetahSyntaxHighlighter()
}

/** Layers the outer language's highlighting over the Cheetah template text. */
class CheetahEditorHighlighter(
    project: Project?,
    virtualFile: VirtualFile?,
    colors: EditorColorsScheme,
) : LayeredLexerEditorHighlighter(CheetahSyntaxHighlighter(), colors) {
    init {
        val outerLanguage = CheetahOuterLanguage.forFileName(virtualFile?.name ?: "")
        val outerType = outerLanguage.associatedFileType
        val outer = if (outerType != null) {
            SyntaxHighlighterFactory.getSyntaxHighlighter(outerType, project, virtualFile)
        } else null
        if (outer != null) {
            registerLayer(T.TEMPLATE_TEXT, LayerDescriptor(outer, ""))
        }
    }
}

class CheetahEditorHighlighterProvider : EditorHighlighterProvider {
    override fun getEditorHighlighter(
        project: Project?,
        fileType: FileType,
        virtualFile: VirtualFile?,
        colors: EditorColorsScheme,
    ): EditorHighlighter = CheetahEditorHighlighter(project, virtualFile, colors)
}

class CheetahColorSettingsPage : ColorSettingsPage {
    private val descriptors = arrayOf(
        AttributesDescriptor("Comment", CheetahColors.COMMENT),
        AttributesDescriptor("Directive", CheetahColors.DIRECTIVE),
        AttributesDescriptor("Directive arguments", CheetahColors.DIRECTIVE_ARGS),
        AttributesDescriptor("String in directive", CheetahColors.STRING),
        AttributesDescriptor("Placeholder start (\$)", CheetahColors.PLACEHOLDER_START),
        AttributesDescriptor("Placeholder name", CheetahColors.IDENT),
        AttributesDescriptor("Dot", CheetahColors.DOT),
        AttributesDescriptor("Braces", CheetahColors.BRACES),
        AttributesDescriptor("Placeholder expression", CheetahColors.EXPR),
    )

    override fun getDisplayName() = "Cheetah"
    override fun getIcon(): Icon = CheetahFileType.ICON
    override fun getAttributeDescriptors() = descriptors
    override fun getColorDescriptors(): Array<ColorDescriptor> = ColorDescriptor.EMPTY_ARRAY
    override fun getHighlighter(): SyntaxHighlighter = CheetahSyntaxHighlighter()
    override fun getAdditionalHighlightingTagToDescriptorMap(): Map<String, TextAttributesKey>? = null

    override fun getDemoText() = """## A comment
#set ${'$'}title = "Hello"
#if ${'$'}title
<h1>${'$'}title</h1>
<p>${'$'}{station.location} ${'$'}!current.outTemp.format("%.1f")</p>
#else
<p>No title</p>
#end if
"""
}
