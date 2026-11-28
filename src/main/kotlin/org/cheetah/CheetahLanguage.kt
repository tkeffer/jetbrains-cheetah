package org.cheetah

import com.intellij.lang.Language
import com.intellij.psi.templateLanguages.TemplateLanguage

object CheetahLanguage : Language("Cheetah"), TemplateLanguage {
    private fun readResolve(): Any = CheetahLanguage
    override fun isCaseSensitive() = true
}
