package org.cheetah

import com.intellij.extapi.psi.ASTWrapperPsiElement
import com.intellij.lang.ASTNode
import com.intellij.openapi.util.TextRange
import com.intellij.psi.PsiElement
import com.intellij.psi.PsiFile
import com.intellij.psi.PsiNameIdentifierOwner
import com.intellij.psi.PsiReference
import com.intellij.psi.PsiReferenceBase
import com.intellij.psi.impl.source.tree.Factory
import org.cheetah.CheetahElementTypes as T

private fun replaceLeaf(owner: PsiElement, old: ASTNode, newText: String) {
    val leaf = Factory.createSingleLeafElement(old.elementType, newText, null, owner.manager)
    old.treeParent.replaceChild(old, leaf)
}

/** `$name.attr(...)`: the first identifier is a reference to a declaration. */
class CheetahPlaceholder(node: ASTNode) : ASTWrapperPsiElement(node) {
    override fun getReferences(): Array<PsiReference> {
        val id = node.findChildByType(T.IDENT) ?: return PsiReference.EMPTY_ARRAY
        return arrayOf(
            CheetahReference(this, TextRange.from(id.startOffset - node.startOffset, id.textLength))
        )
    }

    override fun getReference(): PsiReference? = references.firstOrNull()
}

class CheetahReference(element: CheetahPlaceholder, range: TextRange) :
    PsiReferenceBase<CheetahPlaceholder>(element, range) {

    private val name: String get() = rangeInElement.substring(element.text)

    override fun resolve(): PsiElement? =
        CheetahDeclarations.visible(element.containingFile).firstOrNull { it.psi != null && it.name == name }?.psi

    override fun getVariants(): Array<Any> = emptyArray()

    override fun isReferenceTo(element: PsiElement): Boolean =
        element is CheetahDeclaration && element.name == name &&
            CheetahDeclarations.visible(this.element.containingFile).any { it.psi == element }

    override fun handleElementRename(newElementName: String): PsiElement {
        val id = element.node.findChildByType(T.IDENT) ?: return element
        replaceLeaf(element, id, newElementName)
        return element
    }
}

/** A name introduced by `#set`, `#attr`, `#def`, `#block` or `#for`. */
class CheetahDeclaration(node: ASTNode) : ASTWrapperPsiElement(node), PsiNameIdentifierOwner {
    private fun nameNode(): ASTNode? =
        node.getChildren(null).firstOrNull { it.elementType == T.IDENT || it.elementType == T.ARG_IDENT }

    override fun getName(): String? = nameNode()?.text

    override fun setName(name: String): PsiElement {
        nameNode()?.let { replaceLeaf(this, it, name) }
        return this
    }

    override fun getNameIdentifier(): PsiElement? = nameNode()?.psi

    override fun getTextOffset(): Int = nameNode()?.startOffset ?: super.getTextOffset()

    fun kind(): DeclKind {
        val directive = parent?.node?.findChildByType(T.DIRECTIVE)?.text?.substring(1)
        return when (directive) {
            "def", "block" -> DeclKind.METHOD
            "for" -> DeclKind.LOOP_VARIABLE
            else -> DeclKind.VARIABLE
        }
    }
}

/** The target of `#include "file"` or `#extends module`. */
class CheetahFileRef(node: ASTNode) : ASTWrapperPsiElement(node) {
    val isExtends: Boolean
        get() = parent?.node?.findChildByType(T.DIRECTIVE)?.text == "#extends"

    fun targetText(): String = text.trim().trim('"', '\'')

    override fun getReferences(): Array<PsiReference> {
        val full = text
        val trimmed = full.trim()
        if (trimmed.isEmpty()) return PsiReference.EMPTY_ARRAY
        var start = full.indexOf(trimmed)
        var len = trimmed.length
        if (trimmed.length >= 2 && (trimmed[0] == '"' || trimmed[0] == '\'')) {
            start += 1
            len -= if (trimmed.last() == trimmed[0]) 2 else 1
        }
        return arrayOf(CheetahFileReference(this, TextRange.from(start, maxOf(len, 0))))
    }

    override fun getReference(): PsiReference? = references.firstOrNull()
}

class CheetahFileReference(element: CheetahFileRef, range: TextRange) :
    PsiReferenceBase<CheetahFileRef>(element, range) {

    override fun resolve(): PsiElement? {
        val file = element.containingFile
        val target = element.targetText()
        return if (element.isExtends) CheetahDeclarations.resolveExtends(file, target)
        else CheetahDeclarations.resolveInclude(file, target)
    }

    override fun getVariants(): Array<Any> = emptyArray()

    override fun handleElementRename(newElementName: String): PsiElement {
        val old = rangeInElement.substring(element.text)
        val newValue = if (element.isExtends) {
            val dotted = old.substringBeforeLast('.', "")
            val base = newElementName.substringBeforeLast('.')
            if (dotted.isEmpty()) base else "$dotted.$base"
        } else {
            val dir = old.substringBeforeLast('/', "")
            if (dir.isEmpty()) newElementName else "$dir/$newElementName"
        }
        val text = element.text
        val r = rangeInElement
        val updated = text.substring(0, r.startOffset) + newValue + text.substring(r.endOffset)
        val first = element.node.firstChildNode
        val kind = first?.elementType ?: T.ARG_TEXT
        var child = element.node.firstChildNode
        while (child != null) {
            val next = child.treeNext
            element.node.removeChild(child)
            child = next
        }
        element.node.addChild(Factory.createSingleLeafElement(kind, updated, null, element.manager))
        return element
    }

    override fun bindToElement(element: PsiElement): PsiElement =
        if (element is PsiFile) handleElementRename(element.name) else this.element
}
