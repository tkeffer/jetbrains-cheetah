package org.cheetah

import com.intellij.psi.PsiFile
import com.intellij.psi.PsiNamedElement
import com.intellij.testFramework.fixtures.BasePlatformTestCase

class CheetahNavigationTest : BasePlatformTestCase() {
    private fun resolveAtCaret() = myFixture.getReferenceAtCaretPositionWithAssertion().resolve()

    fun testResolveSetVariable() {
        myFixture.configureByText("a.html.tmpl", "#set \$title = 1\n<p>\$ti<caret>tle</p>\n")
        val target = resolveAtCaret()
        assertInstanceOf(target, CheetahDeclaration::class.java)
        assertEquals("title", (target as PsiNamedElement).name)
        assertEquals("#set \$".length, target.textOffset)
    }

    fun testResolveMethod() {
        myFixture.configureByText("a.html.tmpl", "#def render(\$x)\n#end def\n\$ren<caret>der(1)\n")
        val target = resolveAtCaret() as CheetahDeclaration
        assertEquals("render", target.name)
        assertEquals(DeclKind.METHOD, target.kind())
    }

    fun testResolveLoopVariableInArguments() {
        myFixture.configureByText("a.html.tmpl", "#for \$item in \$items\n#if \$it<caret>em\n#end if\n#end for\n")
        val target = resolveAtCaret() as CheetahDeclaration
        assertEquals(DeclKind.LOOP_VARIABLE, target.kind())
    }

    fun testResolveIntoIncludedFile() {
        myFixture.addFileToProject("macros.inc", "#set \$shared = 1\n")
        myFixture.configureByText("a.html.tmpl", "#include \"macros.inc\"\n\$sha<caret>red\n")
        val target = resolveAtCaret() as CheetahDeclaration
        assertEquals("macros.inc", target.containingFile.name)
    }

    fun testIncludeResolvesToFile() {
        myFixture.addFileToProject("macros.inc", "x")
        myFixture.configureByText("a.html.tmpl", "#include \"mac<caret>ros.inc\"\n")
        val target = resolveAtCaret()
        assertInstanceOf(target, PsiFile::class.java)
        assertEquals("macros.inc", (target as PsiFile).name)
    }

    fun testExtendsResolvesToFile() {
        myFixture.addFileToProject("Base.tmpl", "x")
        myFixture.configureByText("a.html.tmpl", "#extends Ba<caret>se\n")
        assertEquals("Base.tmpl", (resolveAtCaret() as PsiFile).name)
    }

    fun testUnresolvedReference() {
        myFixture.configureByText("a.html.tmpl", "\$mis<caret>sing\n")
        assertNull(resolveAtCaret())
    }

    fun testFindUsages() {
        myFixture.configureByText(
            "a.html.tmpl",
            "#set \$ti<caret>tle = 1\n<p>\$title</p>\n#if \$title\n#end if\n"
        )
        val usages = myFixture.findUsages(myFixture.elementAtCaret)
        assertEquals(2, usages.size)
    }

    fun testRenameVariableFromDeclaration() {
        myFixture.configureByText(
            "a.html.tmpl",
            "#set \$ti<caret>tle = 1\n<p>\$title</p>\n#if \$title\n#end if\n"
        )
        myFixture.renameElementAtCaret("heading")
        myFixture.checkResult("#set \$heading = 1\n<p>\$heading</p>\n#if \$heading\n#end if\n")
    }

    fun testRenameVariableFromUsage() {
        myFixture.configureByText("a.html.tmpl", "#set \$title = 1\n<p>\$ti<caret>tle</p>\n")
        myFixture.renameElementAtCaret("heading")
        myFixture.checkResult("#set \$heading = 1\n<p>\$heading</p>\n")
    }

    fun testRenameMethod() {
        myFixture.configureByText(
            "a.html.tmpl",
            "#def ren<caret>der(\$x)\n#end def\n\$render(1)\n\${render}\n"
        )
        myFixture.renameElementAtCaret("draw")
        myFixture.checkResult("#def draw(\$x)\n#end def\n\$draw(1)\n\${draw}\n")
    }

    fun testRenameBareLoopVariable() {
        myFixture.configureByText(
            "a.html.tmpl",
            "#for it<caret>em in \$items\n\$item.name\n#end for\n"
        )
        myFixture.renameElementAtCaret("entry")
        myFixture.checkResult("#for entry in \$items\n\$entry.name\n#end for\n")
    }

    fun testRenameAlsoRenamesReassignments() {
        myFixture.configureByText(
            "a.html.tmpl",
            "#set \$co<caret>unt = 0\n#set \$count = 1\n\$count\n"
        )
        myFixture.renameElementAtCaret("total")
        myFixture.checkResult("#set \$total = 0\n#set \$total = 1\n\$total\n")
    }
}
