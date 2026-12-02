package io.github.shenyizhi372glitch.qingfengcard.kernel.inspect

import io.github.shenyizhi372glitch.qingfengcard.kernel.model.CardDocument
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive

/**
 * Runtime dependency ledger detected statically from a character card (Planning Spec Section 8.3).
 */
data class RuntimeDependencyReport(
    val needsTavernHelper: Boolean,
    val needsPromptTemplateEjs: Boolean,
    val regexScriptCount: Int,
    val tavernHelperScriptCount: Int,
    val summaryLines: List<String>,
)

object RuntimeDependencyScanner {
    private val ejsPattern = Regex("""<%[\s\S]*?%>""")

    fun scan(card: CardDocument): RuntimeDependencyReport {
        val extensions = card.extensionsObject

        val regexScripts = extensions?.get("regex_scripts") as? JsonArray
        val regexScriptCount = regexScripts?.size ?: 0

        val tavernHelperObj = extensions?.get("tavern_helper") as? JsonObject
        val tavernHelperScripts = tavernHelperObj?.get("scripts") as? JsonArray
        val tavernHelperScriptCount = tavernHelperScripts?.size ?: 0
        val hasTavernHelperData = tavernHelperObj != null && tavernHelperObj.isNotEmpty()
        val needsTavernHelper = hasTavernHelperData

        val needsPromptTemplateEjs = containsEjsInCard(card)

        val summary = buildList {
            if (!needsTavernHelper && !needsPromptTemplateEjs && regexScriptCount == 0) {
                add("纯文本卡：无需额外酒馆扩展")
            } else {
                if (needsTavernHelper) {
                    add("需要安装【酒馆助手 (JS-Slash-Runner)】：检测到 tavern_helper 数据（脚本数：$tavernHelperScriptCount）")
                }
                if (needsPromptTemplateEjs) {
                    add("需要安装【提示词模板 (ST-Prompt-Template)】：检测到 EJS 模板语法 (<% ... %>)")
                }
                if (regexScriptCount > 0) {
                    add("使用酒馆原生正则管道：包含 $regexScriptCount 条角色卡局部正则脚本 (regex_scripts)")
                }
            }
        }

        return RuntimeDependencyReport(
            needsTavernHelper = needsTavernHelper,
            needsPromptTemplateEjs = needsPromptTemplateEjs,
            regexScriptCount = regexScriptCount,
            tavernHelperScriptCount = tavernHelperScriptCount,
            summaryLines = summary,
        )
    }

    private fun containsEjsInCard(card: CardDocument): Boolean {
        val textFields = listOf(
            card.description,
            card.personality,
            card.scenario,
            card.firstMes,
            card.mesExample,
            card.systemPrompt,
            card.postHistoryInstructions,
        )
        if (textFields.any { ejsPattern.containsMatchIn(it) }) return true
        if (card.alternateGreetings.any { ejsPattern.containsMatchIn(it) }) return true

        val entries = card.characterBookObject?.get("entries")
        val entryList = when (entries) {
            is JsonArray -> entries.mapNotNull { it as? JsonObject }
            is JsonObject -> entries.values.mapNotNull { it as? JsonObject }
            else -> emptyList()
        }
        return entryList.any { entry ->
            val content = (entry["content"] as? JsonPrimitive)?.takeIf { it.isString }?.content.orEmpty()
            ejsPattern.containsMatchIn(content)
        }
    }
}
