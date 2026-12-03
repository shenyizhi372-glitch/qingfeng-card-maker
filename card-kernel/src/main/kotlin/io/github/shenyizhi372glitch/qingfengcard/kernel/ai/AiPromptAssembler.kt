package io.github.shenyizhi372glitch.qingfengcard.kernel.ai

import io.github.shenyizhi372glitch.qingfengcard.kernel.inspect.RuntimeDependencyScanner
import io.github.shenyizhi372glitch.qingfengcard.kernel.model.CardDocument
import io.github.shenyizhi372glitch.qingfengcard.kernel.preset.ChatCompletionPreset
import io.github.shenyizhi372glitch.qingfengcard.kernel.preset.ChatCompletionPresetParser
import io.github.shenyizhi372glitch.qingfengcard.kernel.style.StyleProfile
import kotlinx.serialization.Serializable

@Serializable
data class ChatMessage(
    val role: String,
    val content: String,
)

data class AssembledAiRequest(
    val feature: AiFeatureType,
    val messages: List<ChatMessage>,
    val estimatedInputTokens: Int,
    val loadedSkillSources: List<String>,
    val appliedStyleName: String?,
)

/**
 * Packs trimmed skill methodology + selected [StyleProfile] + card context into a single-shot request.
 */
object AiPromptAssembler {
    fun assemble(
        feature: AiFeatureType,
        card: CardDocument,
        style: StyleProfile?,
        userInput: String,
        preset: ChatCompletionPreset? = null,
    ): AssembledAiRequest {
        val bundle = SkillBundleRegistry.getBundle(feature)
        val useStyle = style != null && (
            feature == AiFeatureType.POLISH_TEXT ||
                feature == AiFeatureType.GENERATE_OPENING ||
                feature == AiFeatureType.GENERATE_ENTRY ||
                feature == AiFeatureType.AUDIT_CARD
            )

        val systemPrompt = buildString {
            appendLine("你是「清风制卡器」内置的角色卡编写辅助专家。")
            appendLine()
            appendLine(bundle.methodologyPrompt)
            if (useStyle) {
                appendLine()
                appendLine("【目标文风档案：${style!!.name}】")
                appendLine("风格描述：${style.description}")
                appendLine("正面要求：")
                style.positiveRules.forEach { appendLine("- $it") }
                appendLine("负面禁区：")
                style.negativeRules.forEach { appendLine("- $it") }
                style.sampleParagraphs.firstOrNull()?.let { sample ->
                    appendLine("文风示例段落：")
                    appendLine(sample)
                }
            }
        }.trim()

        val cardSummary = buildCardContextSummary(card)
        val attachPreset = preset != null && (
            feature == AiFeatureType.AUDIT_CARD ||
                feature == AiFeatureType.GENERATE_ENTRY ||
                feature == AiFeatureType.GENERATE_OPENING
            )
        val userMessage = buildString {
            appendLine("【当前角色卡摘要】")
            appendLine(cardSummary)
            if (attachPreset && preset != null) {
                appendLine()
                appendLine("【目标对话补全预设摘要】")
                appendLine(ChatCompletionPresetParser.buildAuditSummary(preset))
            }
            if (userInput.isNotBlank()) {
                appendLine()
                appendLine("【本次具体指令 / 待处理文本】")
                appendLine(userInput.trim())
            }
        }.trim()

        val messages = listOf(
            ChatMessage(role = "system", content = systemPrompt),
            ChatMessage(role = "user", content = userMessage),
        )
        val estimatedTokens = TokenEstimator.estimateMessagesTokens(messages)

        return AssembledAiRequest(
            feature = feature,
            messages = messages,
            estimatedInputTokens = estimatedTokens,
            loadedSkillSources = bundle.skillSources,
            appliedStyleName = if (useStyle) style?.name else null,
        )
    }

    private fun buildCardContextSummary(card: CardDocument): String {
        val deps = RuntimeDependencyScanner.scan(card)
        return buildString {
            appendLine("角色名：${card.name.ifBlank { "未命名" }}")
            if (card.tags.isNotEmpty()) appendLine("标签：${card.tags.joinToString(", ")}")
            if (card.description.isNotBlank()) appendLine("描述：${card.description.take(600)}")
            if (card.personality.isNotBlank()) appendLine("性格：${card.personality.take(400)}")
            if (card.scenario.isNotBlank()) appendLine("场景：${card.scenario.take(400)}")
            if (card.firstMes.isNotBlank()) appendLine("主开场白：${card.firstMes.take(800)}")
            appendLine("世界书条目数：${card.characterBookEntriesCount}")
            appendLine("运行时依赖：${deps.summaryLines.joinToString("；")}")
        }.trim()
    }
}
