package org.cheetah

import com.intellij.psi.templateLanguages.TemplateDataElementType
import com.intellij.psi.tree.IElementType
import com.intellij.psi.tree.IFileElementType
import com.intellij.psi.tree.OuterLanguageElementType

class CheetahTokenType(debugName: String) : IElementType(debugName, CheetahLanguage)

class CheetahCompositeType(debugName: String) : IElementType(debugName, CheetahLanguage)

object CheetahElementTypes {
    val FILE = IFileElementType(CheetahLanguage)

    // Tokens
    /** Everything that is not Cheetah code; handed to the outer (template data) language. */
    val TEMPLATE_TEXT = CheetahTokenType("TEMPLATE_TEXT")
    val OUTER_ELEMENT_TYPE = OuterLanguageElementType("CHEETAH_OUTER_ELEMENT", CheetahLanguage)
    val COMMENT = CheetahTokenType("COMMENT")
    val DIRECTIVE = CheetahTokenType("DIRECTIVE")

    /** Argument text of a directive that is neither an identifier, a string nor a placeholder. */
    val ARG_TEXT = CheetahTokenType("ARG_TEXT")
    val ARG_IDENT = CheetahTokenType("ARG_IDENT")
    val ARG_STRING = CheetahTokenType("ARG_STRING")

    /** `$`, `$!`, `${` or `$!{` */
    val PLACEHOLDER_START = CheetahTokenType("PLACEHOLDER_START")
    val IDENT = CheetahTokenType("IDENT")
    val DOT = CheetahTokenType("DOT")
    val PLACEHOLDER_ARGS = CheetahTokenType("PLACEHOLDER_ARGS")
    val PLACEHOLDER_EXPR = CheetahTokenType("PLACEHOLDER_EXPR")
    val RBRACE = CheetahTokenType("RBRACE")

    // Composite elements
    val PLACEHOLDER = CheetahCompositeType("PLACEHOLDER")
    val DIRECTIVE_STATEMENT = CheetahCompositeType("DIRECTIVE_STATEMENT")
    val BLOCK = CheetahCompositeType("BLOCK")
    val END_DIRECTIVE = CheetahCompositeType("END_DIRECTIVE")
    val DECLARATION = CheetahCompositeType("DECLARATION")
    val FILE_REF = CheetahCompositeType("FILE_REF")

    val TEMPLATE_DATA = TemplateDataElementType(
        "CHEETAH_TEMPLATE_DATA", CheetahLanguage, TEMPLATE_TEXT, OUTER_ELEMENT_TYPE
    )
}
