package org.cheetah

import com.intellij.openapi.vfs.VirtualFile
import com.intellij.psi.PsiElement
import com.intellij.psi.PsiFile
import com.intellij.psi.PsiManager
import com.intellij.psi.tree.IElementType
import org.cheetah.CheetahElementTypes as T

enum class DeclKind(val label: String) {
    VARIABLE("variable"),
    METHOD("method"),
    LOOP_VARIABLE("loop variable"),
    IMPORT("import"),
    USED("used"),
}

/** [psi] is the declaration element, or null for names found only textually (imports, usages). */
data class CheetahDecl(
    val name: String,
    val kind: DeclKind,
    val file: PsiFile,
    val offset: Int,
    val psi: CheetahDeclaration? = null,
)

/** Collects names declared by `#set`, `#def`, `#block`, `#for`, `#attr`, imports, including those of included files. */
object CheetahDeclarations {
    private const val IDENT = "[A-Za-z_]\\w*"
    private val IDENT_RE = Regex(IDENT)
    private val IMPORT_AS = Regex("\\bas\\s+($IDENT)")
    private val INCLUDE = Regex("^\\s*(?:source\\s*=\\s*)?(?:\"([^\"]*)\"|'([^']*)')")

    fun cheetahRoot(file: PsiFile): PsiFile? = file.viewProvider.getPsi(CheetahLanguage)

    private fun collect(element: PsiElement, type: IElementType, out: MutableList<PsiElement>) {
        var child = element.firstChild
        while (child != null) {
            if (child.node?.elementType == type) out.add(child)
            collect(child, type, out)
            child = child.nextSibling
        }
    }

    /** (directive name, argument text, offset of the argument text) for every directive statement. */
    fun directivesOf(file: PsiFile): List<Triple<String, String, Int>> {
        val root = cheetahRoot(file) ?: return emptyList()
        val stmts = ArrayList<PsiElement>()
        collect(root, T.DIRECTIVE_STATEMENT, stmts)
        val result = ArrayList<Triple<String, String, Int>>()
        for (s in stmts) {
            val d = s.node.findChildByType(T.DIRECTIVE) ?: continue
            val argsStart = d.startOffset + d.textLength
            val argsText = s.text.substring(argsStart - s.textRange.startOffset)
            result.add(Triple(d.text.substring(1), argsText, argsStart))
        }
        return result
    }

    /** Names declared directly in [file] (not through includes). */
    fun declared(file: PsiFile): List<CheetahDecl> {
        val out = ArrayList<CheetahDecl>()
        val root = cheetahRoot(file) ?: return out
        val decls = ArrayList<PsiElement>()
        collect(root, T.DECLARATION, decls)
        for (d in decls) {
            val decl = d as? CheetahDeclaration ?: continue
            val name = decl.name ?: continue
            out.add(CheetahDecl(name, decl.kind(), file, decl.textOffset, decl))
        }
        for ((name, args, base) in directivesOf(file)) {
            when (name) {
                "import" -> {
                    val m = IMPORT_AS.find(args)
                    if (m != null) {
                        val g = m.groups[1]!!
                        out.add(CheetahDecl(g.value, DeclKind.IMPORT, file, base + g.range.first))
                    } else IDENT_RE.find(args)?.let {
                        out.add(CheetahDecl(it.value, DeclKind.IMPORT, file, base + it.range.first))
                    }
                }
                "from" -> {
                    val idx = args.indexOf(" import ")
                    if (idx >= 0) {
                        val start = idx + " import ".length
                        for (part in Regex("[^,]+").findAll(args.substring(start))) {
                            val last = IDENT_RE.findAll(part.value).lastOrNull() ?: continue
                            out.add(
                                CheetahDecl(
                                    last.value, DeclKind.IMPORT, file,
                                    base + start + part.range.first + last.range.first
                                )
                            )
                        }
                    }
                }
            }
        }
        return out
    }

    /** Placeholder names used in [file] (first identifier of each `$name...`). */
    fun used(file: PsiFile): List<CheetahDecl> {
        val root = cheetahRoot(file) ?: return emptyList()
        val phs = ArrayList<PsiElement>()
        collect(root, T.PLACEHOLDER, phs)
        return phs.mapNotNull { ph ->
            ph.node.findChildByType(T.IDENT)?.let { CheetahDecl(it.text, DeclKind.USED, file, it.startOffset) }
        }
    }

    private fun resolveRelative(file: PsiFile, relativePath: String): PsiFile? {
        val dir = (file.originalFile.virtualFile ?: file.virtualFile)?.parent
            ?: file.originalFile.containingDirectory?.virtualFile
            ?: return null
        val vf: VirtualFile = dir.findFileByRelativePath(relativePath) ?: return null
        if (vf.isDirectory) return null
        return PsiManager.getInstance(file.project).findFile(vf)
    }

    fun resolveInclude(file: PsiFile, path: String): PsiFile? =
        if (path.isBlank()) null else resolveRelative(file, path)

    fun resolveExtends(file: PsiFile, target: String): PsiFile? {
        if (target.isEmpty()) return null
        val rel = target.replace('.', '/')
        return resolveRelative(file, "$rel.tmpl") ?: resolveRelative(file, "$rel.inc") ?: resolveRelative(file, target)
    }

    /** Files referenced from [file] by `#include "..."` and `#extends`. */
    fun referencedFiles(file: PsiFile): List<PsiFile> {
        val out = ArrayList<PsiFile>()
        for ((name, args, _) in directivesOf(file)) {
            when (name) {
                "include" -> INCLUDE.find(args)?.let { m ->
                    val path = m.groups[1]?.value ?: m.groups[2]?.value
                    if (!path.isNullOrBlank()) resolveInclude(file, path)?.let(out::add)
                }
                "extends" -> resolveExtends(file, args.trim().trim('"', '\''))?.let(out::add)
            }
        }
        return out
    }

    /** Declarations visible in [file]: its own, plus those of included/extended templates (transitively). */
    fun visible(file: PsiFile, includeUsed: Boolean = false): List<CheetahDecl> {
        val out = ArrayList<CheetahDecl>()
        val seen = HashSet<String>()
        fun visit(f: PsiFile) {
            val key = f.originalFile.virtualFile?.path ?: f.name
            if (!seen.add(key)) return
            out.addAll(declared(f))
            if (includeUsed) out.addAll(used(f))
            referencedFiles(f).forEach(::visit)
        }
        visit(file)
        return out
    }
}
