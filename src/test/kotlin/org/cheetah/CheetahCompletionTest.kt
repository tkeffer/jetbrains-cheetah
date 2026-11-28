package org.cheetah

import com.intellij.testFramework.fixtures.BasePlatformTestCase

class CheetahCompletionTest : BasePlatformTestCase() {
    private fun variants(name: String, text: String): List<String> {
        myFixture.configureByText(name, text)
        myFixture.completeBasic()
        return myFixture.lookupElementStrings ?: emptyList()
    }

    fun testDirectives() {
        val v = variants("a.html.tmpl", "#<caret>")
        assertContainsElements(v, "set", "if", "for", "include", "def", "end")
    }

    fun testDirectivePrefix() {
        val v = variants("a.html.tmpl", "#el<caret>")
        assertContainsElements(v, "else", "elif")
        assertDoesntContain(v, "set")
    }

    fun testVariablesFromSetDefAndFor() {
        val v = variants(
            "a.html.tmpl",
            "#set \$title = 1\n#set global \$other = 2\n#def render(\$a)\n#end def\n" +
                "#for item, idx in \$items\n#end for\n\$<caret>"
        )
        assertContainsElements(v, "title", "other", "render", "item", "idx", "items")
    }

    fun testPrefixFilters() {
        val v = variants("a.html.tmpl", "#set \$title = 1\n#set \$tail = 2\n#set \$zed = 3\n\${t<caret>}")
        assertContainsElements(v, "title", "tail")
        assertDoesntContain(v, "zed")
    }

    fun testNamesFromIncludedFile() {
        myFixture.addFileToProject("macros.inc", "#set \$shared = 1\n#def helper()\n#end def\n")
        val v = variants("a.html.tmpl", "#include \"macros.inc\"\n\$<caret>")
        assertContainsElements(v, "shared", "helper")
    }

    fun testNoCompletionAfterDot() {
        val v = variants("a.html.tmpl", "#set \$title = 1\n#set \$tail = 2\n\$title.<caret>")
        assertDoesntContain(v, "tail")
    }
}
