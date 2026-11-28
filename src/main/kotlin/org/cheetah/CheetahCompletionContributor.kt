package org.cheetah

import com.intellij.codeInsight.completion.CompletionContributor
import com.intellij.codeInsight.completion.CompletionParameters
import com.intellij.codeInsight.completion.CompletionProvider
import com.intellij.codeInsight.completion.CompletionResultSet
import com.intellij.codeInsight.completion.CompletionType
import com.intellij.codeInsight.lookup.LookupElementBuilder
import com.intellij.patterns.PlatformPatterns
import com.intellij.util.ProcessingContext

class CheetahCompletionContributor : CompletionContributor() {
    init {
        extend(CompletionType.BASIC, PlatformPatterns.psiElement(), object : CompletionProvider<CompletionParameters>() {
            override fun addCompletions(
                parameters: CompletionParameters,
                context: ProcessingContext,
                result: CompletionResultSet,
            ) {
                val file = parameters.originalFile
                if (file.viewProvider.baseLanguage !is CheetahLanguage) return
                val text = parameters.editor.document.charsSequence
                val lineStart = text.lastIndexOf('\n', parameters.offset - 1) + 1
                val before = text.subSequence(lineStart, parameters.offset).toString()

                DIRECTIVE_BEFORE.find(before)?.let { m ->
                    val rs = result.withPrefixMatcher(m.groupValues[1])
                    for (d in CheetahDirectives.ALL.sorted()) {
                        rs.addElement(LookupElementBuilder.create(d).withTypeText("directive", true))
                    }
                    return
                }
                PLACEHOLDER_BEFORE.find(before)?.let { m ->
                    val rs = result.withPrefixMatcher(m.groupValues[1])
                    val seen = HashSet<String>()
                    for (decl in CheetahDeclarations.visible(file, includeUsed = true)) {
                        if (!seen.add(decl.name)) continue
                        rs.addElement(LookupElementBuilder.create(decl.name).withTypeText(decl.kind.label, true))
                    }
                }
            }
        })
    }

    companion object {
        private val DIRECTIVE_BEFORE = Regex("(?<![#\\\\])#(\\w*)$")
        private val PLACEHOLDER_BEFORE = Regex("(?<!\\\\)\\$!?\\{?(\\w*)$")
    }
}
