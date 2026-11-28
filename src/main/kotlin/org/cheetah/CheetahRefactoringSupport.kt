package org.cheetah

import com.intellij.lang.cacheBuilder.DefaultWordsScanner
import com.intellij.lang.cacheBuilder.WordsScanner
import com.intellij.lang.findUsages.FindUsagesProvider
import com.intellij.lang.refactoring.NamesValidator
import com.intellij.openapi.project.Project
import com.intellij.psi.PsiElement
import com.intellij.psi.PsiNamedElement
import com.intellij.psi.search.SearchScope
import com.intellij.psi.tree.TokenSet
import com.intellij.refactoring.rename.RenamePsiElementProcessor
import org.cheetah.CheetahElementTypes as T

class CheetahFindUsagesProvider : FindUsagesProvider {
    override fun getWordsScanner(): WordsScanner = DefaultWordsScanner(
        CheetahLexer(),
        TokenSet.create(T.IDENT, T.ARG_IDENT),
        TokenSet.create(T.COMMENT),
        TokenSet.create(T.ARG_STRING),
    )

    override fun canFindUsagesFor(psiElement: PsiElement) = psiElement is PsiNamedElement
    override fun getHelpId(psiElement: PsiElement): String? = null
    override fun getType(element: PsiElement): String =
        (element as? CheetahDeclaration)?.kind()?.label ?: "name"
    override fun getDescriptiveName(element: PsiElement): String = (element as? PsiNamedElement)?.name ?: ""
    override fun getNodeText(element: PsiElement, useFullName: Boolean): String = getDescriptiveName(element)
}

class CheetahNamesValidator : NamesValidator {
    override fun isKeyword(name: String, project: Project?) = false
    override fun isIdentifier(name: String, project: Project?) = Regex("[A-Za-z_]\\w*").matches(name)
}

/** Renaming one declaration also renames every other declaration of the same name visible from it. */
class CheetahRenameProcessor : RenamePsiElementProcessor() {
    override fun canProcessElement(element: PsiElement) = element is CheetahDeclaration

    override fun prepareRenaming(
        element: PsiElement,
        newName: String,
        allRenames: MutableMap<PsiElement, String>,
        scope: SearchScope,
    ) {
        val decl = element as CheetahDeclaration
        val name = decl.name ?: return
        for (other in CheetahDeclarations.visible(decl.containingFile)) {
            val psi = other.psi ?: continue
            if (psi != decl && other.name == name) allRenames[psi] = newName
        }
    }
}
