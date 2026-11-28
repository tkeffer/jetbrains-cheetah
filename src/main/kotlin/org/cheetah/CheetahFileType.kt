package org.cheetah

import com.intellij.openapi.fileTypes.LanguageFileType
import com.intellij.openapi.util.IconLoader
import javax.swing.Icon

class CheetahFileType private constructor() : LanguageFileType(CheetahLanguage) {
    override fun getName() = "Cheetah"
    override fun getDescription() = "Cheetah template"
    override fun getDefaultExtension() = "tmpl"
    override fun getIcon(): Icon = ICON

    companion object {
        @JvmField
        val INSTANCE = CheetahFileType()
        val ICON: Icon = IconLoader.getIcon("/icons/cheetah.svg", CheetahFileType::class.java)
    }
}
