package io.github.shenyizhi372glitch.qingfengcard.kernel.model

import kotlinx.serialization.Serializable
import java.util.UUID

/**
 * Character-local SillyTavern regex script (`extensions.regex_scripts[]`).
 */
@Serializable
data class RegexScript(
    val id: String = UUID.randomUUID().toString(),
    val scriptName: String,
    val findRegex: String,
    val replaceString: String,
    val placement: List<Int> = listOf(2),
    val disabled: Boolean = false,
    val markdownOnly: Boolean = false,
    val promptOnly: Boolean = false,
    val runOnEdit: Boolean = true,
    val minDepth: Int? = null,
    val maxDepth: Int? = null,
) {
    companion object {
        /**
         * Creates a standard SillyTavern paired regex set:
         * 1. Hidden script (`promptOnly = true`): strips matched block before sending prompt to AI.
         * 2. Render script (`markdownOnly = true`): transforms matched block into display HTML for the user.
         */
        fun createHiddenAndRenderPair(
            baseName: String,
            tagRegex: String,
            htmlReplacement: String,
        ): List<RegexScript> {
            val cleanBase = baseName.trim().ifBlank { "正则配对" }
            return listOf(
                RegexScript(
                    id = UUID.randomUUID().toString(),
                    scriptName = "$cleanBase（隐藏-对AI）",
                    findRegex = tagRegex,
                    replaceString = "",
                    placement = listOf(2),
                    disabled = false,
                    markdownOnly = false,
                    promptOnly = true,
                    runOnEdit = false,
                ),
                RegexScript(
                    id = UUID.randomUUID().toString(),
                    scriptName = "$cleanBase（渲染-对用户）",
                    findRegex = tagRegex,
                    replaceString = htmlReplacement,
                    placement = listOf(2),
                    disabled = false,
                    markdownOnly = true,
                    promptOnly = false,
                    runOnEdit = true,
                ),
            )
        }
    }
}
