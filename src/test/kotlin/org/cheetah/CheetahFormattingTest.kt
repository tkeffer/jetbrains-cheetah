package org.cheetah

import com.intellij.openapi.command.WriteCommandAction
import com.intellij.psi.codeStyle.CodeStyleManager
import com.intellij.testFramework.fixtures.BasePlatformTestCase

class CheetahFormattingTest : BasePlatformTestCase() {
    private fun reformat(text: String): String {
        myFixture.configureByText("a.html.tmpl", text)
        WriteCommandAction.runWriteCommandAction(project) {
            CodeStyleManager.getInstance(project).reformat(myFixture.file)
        }
        return myFixture.editor.document.text
    }

    fun testNestedBlocks() {
        val out = reformat(
            "#if \$a\n  #for \$x in \$xs\n<li>\$x</li>\n#end for\n    #else\n#set \$y = 1\n  #end if\n"
        )
        assertEquals(
            "#if \$a\n    #for \$x in \$xs\n<li>\$x</li>\n    #end for\n#else\n    #set \$y = 1\n#end if\n",
            out
        )
    }

    fun testIdempotentAndTextUntouched() {
        val src = "<div>\n  <b>hi</b>\n#if \$a\n    #set \$y = 1\n#end if\n</div>\n"
        assertEquals(src, reformat(src))
    }
}
