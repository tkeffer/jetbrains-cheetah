package org.cheetah

import com.intellij.lang.Language
import com.intellij.lang.LanguageParserDefinitions
import com.intellij.lang.html.HTMLLanguage
import com.intellij.openapi.fileTypes.FileTypeRegistry
import com.intellij.openapi.fileTypes.LanguageFileType
import com.intellij.openapi.project.Project
import com.intellij.openapi.vfs.VirtualFile
import com.intellij.psi.FileViewProvider
import com.intellij.psi.FileViewProviderFactory
import com.intellij.psi.MultiplePsiFilesPerDocumentFileViewProvider
import com.intellij.psi.PsiFile
import com.intellij.psi.PsiManager
import com.intellij.psi.SingleRootFileViewProvider
import com.intellij.psi.impl.source.PsiFileImpl
import com.intellij.psi.templateLanguages.ConfigurableTemplateLanguageFileViewProvider
import com.intellij.psi.templateLanguages.TemplateDataElementType
import com.intellij.psi.templateLanguages.TemplateDataLanguageMappings
import com.intellij.psi.tree.IElementType
import com.intellij.lang.LanguageUtil

/** Picks the outer (template data) language from the inner extension, e.g. `index.html.tmpl` -> HTML. */
object CheetahOuterLanguage {
    fun forFileName(name: String): Language {
        val base = name.substringBeforeLast('.', "")
        val inner = base.substringAfterLast('.', "")
        if (inner.isEmpty()) return HTMLLanguage.INSTANCE
        val type = FileTypeRegistry.getInstance().getFileTypeByExtension(inner)
        val lang = (type as? LanguageFileType)?.language
        return if (lang == null || lang is CheetahLanguage) HTMLLanguage.INSTANCE else lang
    }
}

class CheetahFileViewProvider(
    manager: PsiManager,
    file: VirtualFile,
    eventSystemEnabled: Boolean,
    private val baseLanguage: Language,
) : MultiplePsiFilesPerDocumentFileViewProvider(manager, file, eventSystemEnabled),
    ConfigurableTemplateLanguageFileViewProvider {

    private val templateLanguage: Language = run {
        val mapped = TemplateDataLanguageMappings.getInstance(manager.project)?.getMapping(file)
        val chosen = mapped ?: CheetahOuterLanguage.forFileName(file.name)
        if (LanguageParserDefinitions.INSTANCE.forLanguage(chosen) == null) HTMLLanguage.INSTANCE else chosen
    }

    override fun getBaseLanguage(): Language = baseLanguage
    override fun getTemplateDataLanguage(): Language = templateLanguage
    override fun getLanguages(): Set<Language> = setOf(baseLanguage, templateLanguage)

    override fun supportsIncrementalReparse(rootLanguage: Language) = false

    override fun cloneInner(copy: VirtualFile): MultiplePsiFilesPerDocumentFileViewProvider =
        CheetahFileViewProvider(manager, copy, false, baseLanguage)

    override fun createFile(lang: Language): PsiFile? {
        val parserDefinition = LanguageParserDefinitions.INSTANCE.forLanguage(lang) ?: return null
        return when {
            lang === templateLanguage -> {
                val file = parserDefinition.createFile(this) as PsiFileImpl
                file.contentElementType = CheetahElementTypes.TEMPLATE_DATA
                file
            }
            lang === baseLanguage -> parserDefinition.createFile(this)
            else -> null
        }
    }
}

class CheetahFileViewProviderFactory : FileViewProviderFactory {
    override fun createFileViewProvider(
        file: VirtualFile,
        language: Language,
        manager: PsiManager,
        eventSystemEnabled: Boolean,
    ): FileViewProvider = CheetahFileViewProvider(manager, file, eventSystemEnabled, language)
}
