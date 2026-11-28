package org.cheetah

import junit.framework.TestCase

class CheetahLexerTest : TestCase() {
    private fun lex(text: String): List<String> {
        val lexer = CheetahLexer()
        lexer.start(text)
        val result = ArrayList<String>()
        while (lexer.tokenType != null) {
            result.add("${lexer.tokenType}:${text.substring(lexer.tokenStart, lexer.tokenEnd)}")
            lexer.advance()
        }
        return result
    }

    fun testPlainText() {
        assertEquals(listOf("TEMPLATE_TEXT:<p>hi</p>"), lex("<p>hi</p>"))
    }

    fun testComments() {
        assertEquals(listOf("COMMENT:## hello", "TEMPLATE_TEXT:\nx"), lex("## hello\nx"))
        assertEquals(listOf("COMMENT:#* a\n b *#", "TEMPLATE_TEXT:x"), lex("#* a\n b *#x"))
    }

    fun testDirective() {
        assertEquals(
            listOf(
                "DIRECTIVE:#set", "ARG_TEXT: ", "PLACEHOLDER_START:$", "IDENT:x", "ARG_TEXT: = 1",
                "TEMPLATE_TEXT:\nrest"
            ),
            lex("#set \$x = 1\nrest")
        )
    }

    fun testNonDirectiveHashIsText() {
        assertEquals(listOf("TEMPLATE_TEXT:color: #fff; #foo"), lex("color: #fff; #foo"))
    }

    fun testPlaceholder() {
        assertEquals(
            listOf(
                "TEMPLATE_TEXT:<b>", "PLACEHOLDER_START:$", "IDENT:a", "DOT:.", "IDENT:b",
                "PLACEHOLDER_ARGS:(1, 'x)')", "TEMPLATE_TEXT:.</b>"
            ),
            lex("<b>\$a.b(1, 'x)').</b>")
        )
    }

    fun testBracedAndSilentPlaceholder() {
        assertEquals(
            listOf("PLACEHOLDER_START:\${", "IDENT:a", "DOT:.", "IDENT:b", "RBRACE:}", "TEMPLATE_TEXT:x"),
            lex("\${a.b}x")
        )
        assertEquals(listOf("PLACEHOLDER_START:\$!", "IDENT:a"), lex("\$!a"))
    }

    fun testLoneDollarIsText() {
        assertEquals(listOf("TEMPLATE_TEXT:cost \$5 \\\$x"), lex("cost \$5 \\\$x"))
    }

    fun testRawBlock() {
        assertEquals(
            listOf("DIRECTIVE:#raw", "TEMPLATE_TEXT:\n\$x #if\n", "DIRECTIVE:#end", "ARG_TEXT: ", "ARG_IDENT:raw"),
            lex("#raw\n\$x #if\n#end raw")
        )
    }

    fun testSampleLexesWithoutGaps() {
        val text = java.io.File("src/test/testData/index.html.tmpl").readText()
        val lexer = CheetahLexer()
        lexer.start(text)
        var offset = 0
        while (lexer.tokenType != null) {
            assertEquals(offset, lexer.tokenStart)
            assertTrue(lexer.tokenEnd > lexer.tokenStart)
            offset = lexer.tokenEnd
            lexer.advance()
        }
        assertEquals(text.length, offset)
    }
}
