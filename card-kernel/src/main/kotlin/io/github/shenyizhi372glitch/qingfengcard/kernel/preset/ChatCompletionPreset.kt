package io.github.shenyizhi372glitch.qingfengcard.kernel.preset

import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.doubleOrNull
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.jsonObject

@Serializable
data class PresetPromptItem(
    val identifier: String,
    val name: String,
    val role: String = "system",
    val content: String = "",
    val marker: Boolean = false,
    val enabled: Boolean = true,
    val injectionPosition: Int = 0,
    val injectionDepth: Int = 4,
)

@Serializable
data class ChatCompletionPreset(
    val id: String,
    val fileName: String,
    val importedAtMillis: Long,
    val temperature: Double = 0.7,
    val topP: Double = 1.0,
    val maxContext: Int = 8192,
    val maxTokens: Int = 1024,
    val prompts: List<PresetPromptItem>,
    val orderedIdentifiers: List<String>,
) {
    fun orderedEnabledPrompts(): List<PresetPromptItem> {
        if (orderedIdentifiers.isEmpty()) {
            return prompts.filter { it.enabled }
        }
        val byId = prompts.associateBy { it.identifier }
        val ordered = orderedIdentifiers.mapNotNull { id -> byId[id]?.takeIf { it.enabled } }
        val seen = ordered.map { it.identifier }.toSet()
        val extras = prompts.filter { it.enabled && it.identifier !in seen }
        return ordered + extras
    }
}

object ChatCompletionPresetParser {
    private val json = Json { ignoreUnknownKeys = true }

    fun parse(
        jsonText: String,
        fileName: String,
        id: String = fileName.removeSuffix(".json"),
        importedAtMillis: Long = System.currentTimeMillis(),
    ): ChatCompletionPreset {
        val root = json.parseToJsonElement(jsonText).jsonObject

        val temperature = (root["temperature"] as? JsonPrimitive)?.doubleOrNull ?: 0.7
        val topP = (root["top_p"] as? JsonPrimitive)?.doubleOrNull ?: 1.0
        val maxContext = (root["openai_max_context"] as? JsonPrimitive)?.intOrNull ?: 8192
        val maxTokens = (root["openai_max_tokens"] as? JsonPrimitive)?.intOrNull ?: 1024

        val orderMap = mutableMapOf<String, Boolean>()
        val orderedIds = mutableListOf<String>()

        val promptOrderArr = root["prompt_order"] as? JsonArray
        if (promptOrderArr != null) {
            val orderGroups = promptOrderArr.mapNotNull { it as? JsonObject }
            val chosenGroup = orderGroups.firstOrNull {
                (it["character_id"] as? JsonPrimitive)?.intOrNull == 100001
            } ?: orderGroups.firstOrNull()

            val orderEntries = chosenGroup?.get("order") as? JsonArray
            orderEntries?.mapNotNull { it as? JsonObject }?.forEach { entry ->
                val identifier = (entry["identifier"] as? JsonPrimitive)?.content ?: return@forEach
                val enabled = (entry["enabled"] as? JsonPrimitive)?.booleanOrNull ?: true
                orderedIds += identifier
                orderMap[identifier] = enabled
            }
        }

        val promptsArr = root["prompts"] as? JsonArray ?: JsonArray(emptyList())
        val prompts = promptsArr.mapNotNull { element ->
            val obj = element as? JsonObject ?: return@mapNotNull null
            val identifier = (obj["identifier"] as? JsonPrimitive)?.content ?: return@mapNotNull null
            val name = (obj["name"] as? JsonPrimitive)?.content ?: identifier
            val role = (obj["role"] as? JsonPrimitive)?.content ?: "system"
            val content = (obj["content"] as? JsonPrimitive)?.content ?: ""
            val marker = (obj["marker"] as? JsonPrimitive)?.booleanOrNull ?: false
            val selfEnabled = (obj["enabled"] as? JsonPrimitive)?.booleanOrNull ?: true
            val effectiveEnabled = orderMap[identifier] ?: selfEnabled
            val injPos = (obj["injection_position"] as? JsonPrimitive)?.intOrNull ?: 0
            val injDepth = (obj["injection_depth"] as? JsonPrimitive)?.intOrNull ?: 4

            PresetPromptItem(
                identifier = identifier,
                name = name,
                role = role,
                content = content,
                marker = marker,
                enabled = effectiveEnabled,
                injectionPosition = injPos,
                injectionDepth = injDepth,
            )
        }

        return ChatCompletionPreset(
            id = id,
            fileName = fileName,
            importedAtMillis = importedAtMillis,
            temperature = temperature,
            topP = topP,
            maxContext = maxContext,
            maxTokens = maxTokens,
            prompts = prompts,
            orderedIdentifiers = orderedIds,
        )
    }

    fun buildAuditSummary(preset: ChatCompletionPreset): String {
        val enabled = preset.orderedEnabledPrompts()
        val markers = enabled.filter { it.marker }.map { it.identifier }
        val nonMarkers = enabled.filter { !it.marker && it.content.isNotBlank() }
        return buildString {
            appendLine("目标预设：${preset.fileName}（共 ${preset.prompts.size} 条，启用 ${enabled.size} 条）")
            appendLine("生成参数：temp=${preset.temperature}, top_p=${preset.topP}, max_context=${preset.maxContext}, max_tokens=${preset.maxTokens}")
            if (markers.isNotEmpty()) {
                appendLine("启用标记位(markers)：${markers.joinToString(", ")}")
            }
            if (nonMarkers.isNotEmpty()) {
                appendLine("预设主 CoT / 规则条目摘要（写卡只写增量，勿与之冲突）：")
                nonMarkers.take(12).forEach { item ->
                    val preview = item.content.replace("\n", " ").take(80)
                    appendLine("- [${item.name}] ($preview)")
                }
            }
        }.trim()
    }
}
