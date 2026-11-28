package org.cheetah

import com.intellij.lexer.LexerBase
import com.intellij.psi.tree.IElementType

object CheetahDirectives {
    val ALL = setOf(
        "assert", "attr", "block", "break", "breakpoint", "cache", "call", "capture", "compiler",
        "continue", "def", "del", "echo", "elif", "else", "encoding", "end", "errorCatcher", "except",
        "extends", "filter", "finally", "for", "from", "if", "implements", "import", "include", "indent",
        "pass", "raw", "return", "set", "shBang", "silent", "slurp", "stop", "super", "try", "unless",
        "while", "yield",
    )

    /** Directives that never take arguments. */
    val NO_ARGS = setOf("break", "continue", "pass", "stop", "slurp", "try", "finally", "super")

    /** Directives that open a block closed by `#end <name>`. */
    val BLOCKS = setOf("if", "unless", "for", "while", "def", "block", "try", "raw", "cache", "capture", "call")

    /** Continuation directives and the blocks they may appear in. */
    val CONTINUATIONS = mapOf(
        "else" to setOf("if", "unless", "for", "while", "try"),
        "elif" to setOf("if", "unless"),
        "except" to setOf("try"),
        "finally" to setOf("try"),
    )
}

/**
 * Hand-written Cheetah lexer. Every token boundary has a well-defined state so the editor
 * can restart lexing at any token.
 */
class CheetahLexer : LexerBase() {
    private var buffer: CharSequence = ""
    private var end = 0
    private var pos = 0
    private var state = S_TEXT

    private var tokenType: IElementType? = null
    private var tokenEnd = 0
    private var nextState = S_TEXT

    override fun start(buffer: CharSequence, startOffset: Int, endOffset: Int, initialState: Int) {
        this.buffer = buffer
        this.end = endOffset
        this.pos = startOffset
        this.state = initialState
        locate()
    }

    override fun getState() = state
    override fun getTokenType() = tokenType
    override fun getTokenStart() = pos
    override fun getTokenEnd() = tokenEnd
    override fun getBufferSequence() = buffer
    override fun getBufferEnd() = end

    override fun advance() {
        if (tokenType == null) return
        pos = tokenEnd
        state = nextState
        locate()
    }

    private fun at(i: Int): Char = if (i in 0 until end) buffer[i] else '\u0000'
    private fun isIdentStart(c: Char) = c == '_' || Character.isLetter(c)
    private fun isIdentPart(c: Char) = c == '_' || Character.isLetterOrDigit(c)

    private fun identEnd(from: Int): Int {
        var i = from
        while (i < end && isIdentPart(buffer[i])) i++
        return i
    }

    private fun eol(from: Int): Int {
        var i = from
        while (i < end && buffer[i] != '\n' && buffer[i] != '\r') i++
        return i
    }

    private fun indexOf(s: String, from: Int): Int {
        var i = from
        while (i + s.length <= end) {
            var ok = true
            for (k in s.indices) if (buffer[i + k] != s[k]) { ok = false; break }
            if (ok) return i
            i++
        }
        return -1
    }

    /** End (exclusive) of a balanced `(...)` or `[...]` group starting at [from], or -1. */
    private fun balancedEnd(from: Int): Int {
        var depth = 0
        var i = from
        while (i < end) {
            val c = buffer[i]
            when {
                c == '\n' || c == '\r' -> return -1
                c == '"' || c == '\'' -> {
                    i++
                    while (i < end && buffer[i] != c && buffer[i] != '\n') {
                        if (buffer[i] == '\\') i++
                        i++
                    }
                }
                c == '(' || c == '[' -> depth++
                c == ')' || c == ']' -> {
                    depth--
                    if (depth == 0) return i + 1
                }
            }
            i++
        }
        return -1
    }

    private fun emit(type: IElementType, tokEnd: Int, next: Int) {
        tokenType = type
        tokenEnd = tokEnd
        nextState = next
    }

    private fun locate() {
        while (true) {
            if (pos >= end) {
                tokenType = null
                tokenEnd = pos
                return
            }
            when (state) {
                S_COMMENT -> {
                    val e = indexOf("*#", pos)
                    if (e < 0) emit(CheetahElementTypes.COMMENT, end, S_COMMENT)
                    else emit(CheetahElementTypes.COMMENT, e + 2, S_TEXT)
                    return
                }
                S_ARGS -> {
                    val c = at(pos)
                    if (c == '\n' || c == '\r') {
                        state = S_TEXT
                        continue
                    }
                    val len = placeholderStartLength(pos)
                    if (c == '$' && len > 0 && at(pos + len - 1) != '{') {
                        emit(CheetahElementTypes.PLACEHOLDER_START, pos + len, S_A_IDENT)
                        return
                    }
                    if (c == '"' || c == '\'') {
                        var i = pos + 1
                        while (i < end && buffer[i] != c && buffer[i] != '\n' && buffer[i] != '\r') {
                            if (buffer[i] == '\\') i++
                            i++
                        }
                        if (i < end && buffer[i] == c) i++
                        emit(CheetahElementTypes.ARG_STRING, minOf(i, end), S_ARGS)
                        return
                    }
                    if (isIdentStart(c)) {
                        emit(CheetahElementTypes.ARG_IDENT, identEnd(pos), S_ARGS)
                        return
                    }
                    var i = pos + 1
                    while (i < end) {
                        val ch = buffer[i]
                        if (ch == '\n' || ch == '\r' || ch == '"' || ch == '\'' || isIdentStart(ch)) break
                        if (ch == '$') {
                            val l = placeholderStartLength(i)
                            if (l > 0 && at(i + l - 1) != '{') break
                        }
                        i++
                    }
                    emit(CheetahElementTypes.ARG_TEXT, i, S_ARGS)
                    return
                }
                S_RAW -> {
                    val e = findRawEnd(pos)
                    if (e == pos) {
                        state = S_TEXT
                        continue
                    }
                    if (e < 0) emit(CheetahElementTypes.TEMPLATE_TEXT, end, S_RAW)
                    else emit(CheetahElementTypes.TEMPLATE_TEXT, e, S_TEXT)
                    return
                }
                S_PH_IDENT, S_BR_IDENT, S_A_IDENT -> {
                    if (isIdentStart(at(pos))) {
                        emit(
                            CheetahElementTypes.IDENT, identEnd(pos),
                            when (state) {
                                S_PH_IDENT -> S_PH_AFTER
                                S_BR_IDENT -> S_BR_AFTER
                                else -> S_A_AFTER
                            }
                        )
                        return
                    }
                    state = when (state) {
                        S_PH_IDENT -> S_TEXT
                        S_BR_IDENT -> S_BR_AFTER
                        else -> S_ARGS
                    }
                    continue
                }
                S_PH_AFTER, S_BR_AFTER, S_A_AFTER -> {
                    val braced = state == S_BR_AFTER
                    val c = at(pos)
                    val after = state
                    val fallback = if (state == S_A_AFTER) S_ARGS else S_TEXT
                    val identState = when (state) {
                        S_BR_AFTER -> S_BR_IDENT
                        S_A_AFTER -> S_A_IDENT
                        else -> S_PH_IDENT
                    }
                    if (c == '.' && isIdentStart(at(pos + 1))) {
                        emit(CheetahElementTypes.DOT, pos + 1, identState)
                        return
                    }
                    if (c == '(' || c == '[') {
                        var e = balancedEnd(pos)
                        if (e < 0) e = eol(pos)
                        emit(CheetahElementTypes.PLACEHOLDER_ARGS, e, after)
                        return
                    }
                    if (braced) {
                        if (c == '}') {
                            emit(CheetahElementTypes.RBRACE, pos + 1, S_TEXT)
                            return
                        }
                        if (c == '\n' || c == '\r') {
                            state = S_TEXT
                            continue
                        }
                        var i = pos
                        while (i < end && buffer[i] != '}' && buffer[i] != '\n' && buffer[i] != '\r') i++
                        emit(CheetahElementTypes.PLACEHOLDER_EXPR, i, S_BR_AFTER)
                        return
                    }
                    state = fallback
                    continue
                }
                else -> {
                    lexText()
                    return
                }
            }
        }
    }

    private fun findRawEnd(from: Int): Int {
        var i = from
        while (true) {
            val e = indexOf("#end", i)
            if (e < 0) return -1
            var j = e + 4
            val ws = j
            while (j < end && (buffer[j] == ' ' || buffer[j] == '\t')) j++
            if (j > ws && identEnd(j) - j == 3 && buffer.subSequence(j, j + 3).toString() == "raw") return e
            i = e + 4
        }
    }

    private fun directiveNameAt(hashPos: Int): String? {
        if (at(hashPos) != '#') return null
        val s = hashPos + 1
        if (!isIdentStart(at(s))) return null
        val name = buffer.subSequence(s, identEnd(s)).toString()
        return if (name in CheetahDirectives.ALL) name else null
    }

    /** Length of a placeholder start (`$`, `$!`, `${`, `$!{`) at [i], or 0 if there is none. */
    private fun placeholderStartLength(i: Int): Int {
        if (at(i) != '$') return 0
        var p = i + 1
        if (at(p) == '!') p++
        if (at(p) == '{') return p + 1 - i
        if (isIdentStart(at(p))) return p - i
        return 0
    }

    private fun startsConstruct(i: Int): Boolean {
        val c = at(i)
        if (c == '#') {
            val n = at(i + 1)
            return n == '#' || n == '*' || directiveNameAt(i) != null
        }
        if (c == '$') return placeholderStartLength(i) > 0
        return false
    }

    private fun lexText() {
        val c = at(pos)
        if (c == '#') {
            val n = at(pos + 1)
            if (n == '#') {
                emit(CheetahElementTypes.COMMENT, eol(pos), S_TEXT)
                return
            }
            if (n == '*') {
                val e = indexOf("*#", pos + 2)
                if (e < 0) emit(CheetahElementTypes.COMMENT, end, S_COMMENT)
                else emit(CheetahElementTypes.COMMENT, e + 2, S_TEXT)
                return
            }
            val name = directiveNameAt(pos)
            if (name != null) {
                val next = when {
                    name == "raw" -> S_RAW
                    name in CheetahDirectives.NO_ARGS -> S_TEXT
                    else -> S_ARGS
                }
                emit(CheetahElementTypes.DIRECTIVE, pos + 1 + name.length, next)
                return
            }
        }
        if (c == '$') {
            val len = placeholderStartLength(pos)
            if (len > 0) {
                val braced = at(pos + len - 1) == '{'
                emit(CheetahElementTypes.PLACEHOLDER_START, pos + len, if (braced) S_BR_IDENT else S_PH_IDENT)
                return
            }
        }
        var i = pos
        do {
            if (at(i) == '\\' && i + 1 < end) i += 2 else i++
        } while (i < end && !startsConstruct(i))
        emit(CheetahElementTypes.TEMPLATE_TEXT, minOf(i, end), S_TEXT)
    }

    companion object {
        const val S_TEXT = 0
        const val S_ARGS = 1
        const val S_COMMENT = 2
        const val S_RAW = 3
        const val S_PH_IDENT = 4
        const val S_PH_AFTER = 5
        const val S_BR_IDENT = 6
        const val S_BR_AFTER = 7
        const val S_A_IDENT = 8
        const val S_A_AFTER = 9
    }
}
