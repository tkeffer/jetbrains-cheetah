package org.cheetah

import com.intellij.extapi.psi.ASTWrapperPsiElement
import com.intellij.extapi.psi.PsiFileBase
import com.intellij.lang.ASTNode
import com.intellij.lang.ParserDefinition
import com.intellij.lang.PsiBuilder
import com.intellij.lang.PsiParser
import com.intellij.lexer.Lexer
import com.intellij.openapi.project.Project
import com.intellij.psi.FileViewProvider
import com.intellij.psi.PsiElement
import com.intellij.psi.PsiFile
import com.intellij.psi.tree.IElementType
import com.intellij.psi.tree.IFileElementType
import com.intellij.psi.tree.TokenSet
import org.cheetah.CheetahElementTypes as T

class CheetahFile(viewProvider: FileViewProvider) : PsiFileBase(viewProvider, CheetahLanguage) {
    override fun getFileType() = CheetahFileType.INSTANCE
}

class CheetahParser : PsiParser {
    override fun parse(root: IElementType, builder: PsiBuilder): ASTNode {
        val marker = builder.mark()
        CheetahParserImpl(builder).parseItems(null)
        marker.done(root)
        return builder.treeBuilt
    }
}

private class CheetahParserImpl(private val b: PsiBuilder) {
    private val stack = ArrayList<String>()
    private val assignment = Regex("^\\s*[-+*/%]?=(?!=)")

    private fun isArgToken(t: IElementType?) =
        t == T.ARG_TEXT || t == T.ARG_IDENT || t == T.ARG_STRING || t == T.PLACEHOLDER_START

    /** Parses until the end of the enclosing [ctx] block; returns true if that block was closed by `#end`. */
    fun parseItems(ctx: String?): Boolean {
        while (!b.eof()) {
            when (b.tokenType) {
                T.DIRECTIVE -> {
                    val name = b.tokenText!!.substring(1)
                    when {
                        name == "end" -> {
                            val m = b.mark()
                            b.advanceLexer()
                            var word = ""
                            while (isArgToken(b.tokenType)) {
                                if (word.isEmpty() && b.tokenType == T.ARG_IDENT) word = b.tokenText!!
                                b.advanceLexer()
                            }
                            if (ctx != null && (word.isEmpty() || word == ctx)) {
                                m.done(T.END_DIRECTIVE)
                                return true
                            }
                            if (ctx != null && word in stack) {
                                m.rollbackTo()
                                return false
                            }
                            m.error("Unexpected #end" + if (word.isEmpty()) "" else " $word")
                        }
                        name in CheetahDirectives.CONTINUATIONS -> {
                            val allowed = ctx != null && ctx in CheetahDirectives.CONTINUATIONS.getValue(name)
                            val m = b.mark()
                            parseDirectiveBody(name)
                            if (allowed) m.done(T.DIRECTIVE_STATEMENT) else m.error("Unexpected #$name")
                        }
                        name in CheetahDirectives.BLOCKS -> parseBlock(name)
                        else -> {
                            val m = b.mark()
                            parseDirectiveBody(name)
                            m.done(T.DIRECTIVE_STATEMENT)
                        }
                    }
                }
                T.PLACEHOLDER_START -> parsePlaceholder(MODE_PLAIN)
                else -> b.advanceLexer()
            }
        }
        return false
    }

    private fun parseBlock(name: String) {
        val block = b.mark()
        val header = b.mark()
        parseDirectiveBody(name)
        header.done(T.DIRECTIVE_STATEMENT)
        stack.add(name)
        val closed = parseItems(name)
        stack.removeAt(stack.size - 1)
        if (!closed) b.error("Unclosed #$name block: '#end $name' expected")
        block.done(T.BLOCK)
    }

    private fun skipWhitespace() {
        while (b.tokenType == T.ARG_TEXT && b.tokenText!!.isBlank()) b.advanceLexer()
    }

    private fun parseRest() {
        while (isArgToken(b.tokenType)) {
            if (b.tokenType == T.PLACEHOLDER_START) parsePlaceholder(MODE_PLAIN) else b.advanceLexer()
        }
    }

    private fun followedByAssignment() =
        b.tokenType == T.ARG_TEXT && assignment.containsMatchIn(b.tokenText!!)

    private fun declareBareName() {
        val m = b.mark()
        b.advanceLexer()
        m.done(T.DECLARATION)
    }

    /** Consumes the directive token and its arguments. */
    private fun parseDirectiveBody(name: String) {
        b.advanceLexer()
        when (name) {
            "set", "attr" -> {
                skipWhitespace()
                if (name == "set" && b.tokenType == T.ARG_IDENT &&
                    b.tokenText in setOf("global", "local", "module")
                ) {
                    b.advanceLexer()
                    skipWhitespace()
                }
                when (b.tokenType) {
                    T.ARG_IDENT -> {
                        val m = b.mark()
                        b.advanceLexer()
                        if (followedByAssignment()) m.done(T.DECLARATION) else m.drop()
                    }
                    T.PLACEHOLDER_START -> parsePlaceholder(MODE_DECLARE_IF_ASSIGNED)
                }
                parseRest()
            }
            "def", "block" -> {
                skipWhitespace()
                when (b.tokenType) {
                    T.ARG_IDENT -> declareBareName()
                    T.PLACEHOLDER_START -> parsePlaceholder(MODE_DECLARE)
                }
                parseRest()
            }
            "for" -> {
                var afterIn = false
                while (isArgToken(b.tokenType)) {
                    when {
                        afterIn -> if (b.tokenType == T.PLACEHOLDER_START) parsePlaceholder(MODE_PLAIN) else b.advanceLexer()
                        b.tokenType == T.ARG_IDENT && b.tokenText == "in" -> {
                            afterIn = true
                            b.advanceLexer()
                        }
                        b.tokenType == T.ARG_IDENT -> declareBareName()
                        b.tokenType == T.PLACEHOLDER_START -> parsePlaceholder(MODE_DECLARE)
                        else -> b.advanceLexer()
                    }
                }
            }
            "include" -> {
                var done = false
                while (isArgToken(b.tokenType)) {
                    if (!done && b.tokenType == T.ARG_STRING) {
                        val m = b.mark()
                        b.advanceLexer()
                        m.done(T.FILE_REF)
                        done = true
                    } else if (b.tokenType == T.PLACEHOLDER_START) parsePlaceholder(MODE_PLAIN)
                    else b.advanceLexer()
                }
            }
            "extends" -> {
                skipWhitespace()
                val m = b.mark()
                var count = 0
                while (isArgToken(b.tokenType)) {
                    b.advanceLexer()
                    count++
                }
                if (count > 0) m.done(T.FILE_REF) else m.drop()
            }
            else -> parseRest()
        }
    }

    private fun parsePlaceholder(mode: Int) {
        val m = b.mark()
        val braced = b.tokenText!!.endsWith("{")
        b.advanceLexer()
        var simple = true
        var identCount = 0
        while (b.tokenType == T.IDENT || b.tokenType == T.DOT ||
            b.tokenType == T.PLACEHOLDER_ARGS || b.tokenType == T.PLACEHOLDER_EXPR
        ) {
            if (b.tokenType == T.IDENT) identCount++ else simple = false
            b.advanceLexer()
        }
        if (braced) {
            simple = false
            if (b.tokenType == T.RBRACE) b.advanceLexer() else b.error("'}' expected")
        }
        val declaration = simple && identCount == 1 && when (mode) {
            MODE_DECLARE -> true
            MODE_DECLARE_IF_ASSIGNED -> followedByAssignment()
            else -> false
        }
        m.done(if (declaration) T.DECLARATION else T.PLACEHOLDER)
    }

    companion object {
        const val MODE_PLAIN = 0
        const val MODE_DECLARE = 1
        const val MODE_DECLARE_IF_ASSIGNED = 2
    }
}

class CheetahParserDefinition : ParserDefinition {
    override fun createLexer(project: Project?): Lexer = CheetahLexer()
    override fun createParser(project: Project?): PsiParser = CheetahParser()
    override fun getFileNodeType(): IFileElementType = T.FILE
    override fun getCommentTokens(): TokenSet = TokenSet.create(T.COMMENT)
    override fun getStringLiteralElements(): TokenSet = TokenSet.create(T.ARG_STRING)
    override fun createElement(node: ASTNode): PsiElement = when (node.elementType) {
        T.PLACEHOLDER -> CheetahPlaceholder(node)
        T.DECLARATION -> CheetahDeclaration(node)
        T.FILE_REF -> CheetahFileRef(node)
        else -> ASTWrapperPsiElement(node)
    }
    override fun createFile(viewProvider: FileViewProvider): PsiFile = CheetahFile(viewProvider)
}
