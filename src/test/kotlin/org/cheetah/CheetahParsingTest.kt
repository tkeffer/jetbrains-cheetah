package org.cheetah

import com.intellij.lang.html.HTMLLanguage
import com.intellij.psi.PsiErrorElement
import com.intellij.psi.PsiFile
import com.intellij.psi.util.PsiTreeUtil
import com.intellij.testFramework.fixtures.BasePlatformTestCase
import java.io.File

class CheetahParsingTest : BasePlatformTestCase() {
    private fun cheetahRoot(file: PsiFile): PsiFile =
        file.viewProvider.getPsi(CheetahLanguage) as PsiFile

    private fun errors(file: PsiFile) =
        PsiTreeUtil.findChildrenOfType(cheetahRoot(file), PsiErrorElement::class.java).map { it.errorDescription }

    fun testFileTypeRecognized() {
        for (name in listOf("a.tmpl", "a.html.tmpl", "b.inc")) {
            val file = myFixture.configureByText(name, "x")
            assertEquals(CheetahFileType.INSTANCE, file.fileType)
        }
    }

    fun testOuterLanguageFromInnerExtension() {
        val html = myFixture.configureByText("index.html.tmpl", "<p>\$x</p>")
        val provider = html.viewProvider as CheetahFileViewProvider
        assertEquals(HTMLLanguage.INSTANCE, provider.templateDataLanguage)
        val xml = myFixture.configureByText("data.xml.tmpl", "<a/>")
        assertEquals("XML", (xml.viewProvider as CheetahFileViewProvider).templateDataLanguage.id)
        val plain = myFixture.configureByText("notes.tmpl", "hi")
        assertEquals(HTMLLanguage.INSTANCE, (plain.viewProvider as CheetahFileViewProvider).templateDataLanguage)
    }

    fun testSampleParsesWithoutErrors() {
        val text = File("src/test/testData/index.html.tmpl").readText()
        val file = myFixture.configureByText("index.html.tmpl", text)
        assertEmpty(errors(file))
    }

    fun testUnclosedBlock() {
        val file = myFixture.configureByText("a.html.tmpl", "#if \$x\n<p/>\n")
        assertEquals(listOf("Unclosed #if block: '#end if' expected"), errors(file))
    }

    fun testUnexpectedEnd() {
        val file = myFixture.configureByText("a.html.tmpl", "<p/>\n#end for\n")
        assertEquals(listOf("Unexpected #end for"), errors(file))
    }

    fun testMismatchedEnd() {
        val file = myFixture.configureByText("a.html.tmpl", "#for \$i in \$x\n#if \$i\n#end for\n")
        assertEquals(listOf("Unclosed #if block: '#end if' expected"), errors(file))
    }

    fun testElseOutsideIf() {
        val file = myFixture.configureByText("a.html.tmpl", "#else\n")
        assertEquals(listOf("Unexpected #else"), errors(file))
    }

    fun testUnclosedBrace() {
        val file = myFixture.configureByText("a.html.tmpl", "\${a.b\n")
        assertEquals(listOf("'}' expected"), errors(file))
    }

    fun testErrorsAreHighlighted() {
        myFixture.configureByText("a.html.tmpl", "#if \$x\n<p/>\n")
        val infos = myFixture.doHighlighting()
        assertTrue(infos.any { it.description?.contains("Unclosed #if") == true })
    }
}
