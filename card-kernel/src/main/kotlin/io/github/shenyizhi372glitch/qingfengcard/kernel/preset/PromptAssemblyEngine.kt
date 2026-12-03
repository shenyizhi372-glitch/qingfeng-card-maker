package io.github.shenyizhi372glitch.qingfengcard.kernel.preset

import io.github.shenyizhi372glitch.qingfengcard.kernel.ai.ChatMessage
import io.github.shenyizhi372glitch.qingfengcard.kernel.ai.TokenEstimator
import io.github.shenyizhi372glitch.qingfengcard.kernel.model.CardDocument
import io.github.shenyizhi372glitch.qingfengcard.kernel.preview.MacroPreviewRenderer
import io.github.shenyizhi372glitch.qingfengcard.kernel.worldbook.ActivatedWorldbookEntry
import io.github.shenyizhi372glitch.qingfengcard.kernel.worldbook.WorldbookActivationEngine

data class AssembledTrialPrompt(
    val messages: List<ChatMessage>,
    val activatedWorldbook: List<ActivatedWorldbookEntry>,
    val estimatedTotalTokens: Int,
)

/**
 * High-fidelity prompt assembler combining [ChatCompletionPreset], [CardDocument],
 * [WorldbookActivationEngine], and chat history.
 */
object PromptAssemblyEngine {
    fun assemble(
        card: CardDocument,
        preset: ChatCompletionPreset?,
        chatHistory: List<ChatMessage>,
        userName: String = "User",
    ): AssembledTrialPrompt {
        val charName = card.name.ifBlank { "Character" }
        val recentText = buildString {
            chatHistory.takeLast(6).forEach { appendLine(it.content) }
        }
        val activatedWb = WorldbookActivationEngine.activate(card, recentText)
        val wbText = activatedWb.joinToString("\n\n") {
            MacroPreviewRenderer.render(it.entry.content, charName, userName)
        }

        if (preset == null) {
            val fallbackMessages = buildList {
                val sys = buildString {
                    if (card.systemPrompt.isNotBlank()) appendLine(card.systemPrompt)
                    if (card.description.isNotBlank()) appendLine("角色描述：${card.description}")
                    if (card.personality.isNotBlank()) appendLine("性格：${card.personality}")
                    if (card.scenario.isNotBlank()) appendLine("场景：${card.scenario}")
                    if (wbText.isNotBlank()) appendLine("世界书设定：\n$wbText")
                }.trim()
                if (sys.isNotBlank()) {
                    add(ChatMessage("system", MacroPreviewRenderer.render(sys, charName, userName)))
                }
                addAll(chatHistory)
                if (card.postHistoryInstructions.isNotBlank()) {
                    add(ChatMessage("system", MacroPreviewRenderer.render(card.postHistoryInstructions, charName, userName)))
                }
            }
            return AssembledTrialPrompt(
                messages = fallbackMessages,
                activatedWorldbook = activatedWb,
                estimatedTotalTokens = TokenEstimator.estimateMessagesTokens(fallbackMessages),
            )
        }

        val ordered = preset.orderedEnabledPrompts()
        val relativeItems = ordered.filter { it.injectionPosition == 0 }
        val depthItems = ordered.filter { it.injectionPosition == 1 }

        val assembled = mutableListOf<ChatMessage>()
        val historyWithDepth = chatHistory.toMutableList()
        depthItems.sortedByDescending { it.injectionDepth }.forEach { item ->
            val rendered = MacroPreviewRenderer.render(item.content, charName, userName)
            if (rendered.isNotBlank()) {
                val insertIdx = (historyWithDepth.size - item.injectionDepth).coerceIn(0, historyWithDepth.size)
                historyWithDepth.add(insertIdx, ChatMessage(item.role, rendered))
            }
        }

        var wbInserted = false
        for (item in relativeItems) {
            if (!item.marker) {
                val content = MacroPreviewRenderer.render(item.content, charName, userName)
                if (content.isNotBlank()) {
                    assembled += ChatMessage(item.role, content)
                }
                continue
            }

            when (item.identifier) {
                "charDescription" -> if (card.description.isNotBlank()) {
                    assembled += ChatMessage("system", MacroPreviewRenderer.render(card.description, charName, userName))
                }
                "charPersonality" -> if (card.personality.isNotBlank()) {
                    assembled += ChatMessage("system", MacroPreviewRenderer.render(card.personality, charName, userName))
                }
                "scenario" -> if (card.scenario.isNotBlank()) {
                    assembled += ChatMessage("system", MacroPreviewRenderer.render(card.scenario, charName, userName))
                }
                "worldInfoBefore", "worldInfoAfter" -> if (!wbInserted && wbText.isNotBlank()) {
                    wbInserted = true
                    assembled += ChatMessage("system", wbText)
                }
                "dialogueExamples" -> if (card.mesExample.isNotBlank()) {
                    assembled += ChatMessage("system", MacroPreviewRenderer.render(card.mesExample, charName, userName))
                }
                "chatHistory" -> assembled += historyWithDepth
                "jailbreak" -> if (card.postHistoryInstructions.isNotBlank()) {
                    assembled += ChatMessage("system", MacroPreviewRenderer.render(card.postHistoryInstructions, charName, userName))
                }
                "main" -> if (card.systemPrompt.isNotBlank()) {
                    assembled += ChatMessage("system", MacroPreviewRenderer.render(card.systemPrompt, charName, userName))
                }
            }
        }

        if (ordered.none { it.marker && it.identifier == "chatHistory" }) {
            assembled += historyWithDepth
        }

        return AssembledTrialPrompt(
            messages = assembled,
            activatedWorldbook = activatedWb,
            estimatedTotalTokens = TokenEstimator.estimateMessagesTokens(assembled),
        )
    }
}
