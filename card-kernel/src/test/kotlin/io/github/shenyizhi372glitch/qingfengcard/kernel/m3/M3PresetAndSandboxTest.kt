package io.github.shenyizhi372glitch.qingfengcard.kernel.m3

import io.github.shenyizhi372glitch.qingfengcard.kernel.ai.AiFeatureType
import io.github.shenyizhi372glitch.qingfengcard.kernel.ai.AiPromptAssembler
import io.github.shenyizhi372glitch.qingfengcard.kernel.ai.ChatMessage
import io.github.shenyizhi372glitch.qingfengcard.kernel.model.CardDocument
import io.github.shenyizhi372glitch.qingfengcard.kernel.model.WorldbookEntry
import io.github.shenyizhi372glitch.qingfengcard.kernel.preset.ChatCompletionPresetParser
import io.github.shenyizhi372glitch.qingfengcard.kernel.preset.PromptAssemblyEngine
import io.github.shenyizhi372glitch.qingfengcard.kernel.sandbox.MvuAndEjsSimulator
import io.github.shenyizhi372glitch.qingfengcard.kernel.worldbook.WorldbookActivationEngine
import kotlinx.coroutines.runBlocking
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Assumptions.assumeTrue
import org.junit.jupiter.api.Test
import java.io.File

class M3PresetAndSandboxTest {

    private val samplePresetJson = """
        {
          "temperature": 0.85,
          "top_p": 0.92,
          "openai_max_context": 16384,
          "openai_max_tokens": 1500,
          "prompts": [
            {"identifier": "mainCoT", "name": "主CoT", "role": "system", "content": "遵守叙事节奏。", "marker": false},
            {"identifier": "charDescription", "name": "Char Desc", "marker": true},
            {"identifier": "worldInfoBefore", "name": "WI Before", "marker": true},
            {"identifier": "chatHistory", "name": "Chat History", "marker": true},
            {"identifier": "jailbreak", "name": "Post History", "marker": true},
            {"identifier": "depthNote", "name": "深度提醒", "role": "system", "content": "注意{{char}}口癖", "injection_position": 1, "injection_depth": 1}
          ],
          "prompt_order": [
            {
              "character_id": 100001,
              "order": [
                {"identifier": "mainCoT", "enabled": true},
                {"identifier": "charDescription", "enabled": true},
                {"identifier": "worldInfoBefore", "enabled": true},
                {"identifier": "chatHistory", "enabled": true},
                {"identifier": "jailbreak", "enabled": true},
                {"identifier": "depthNote", "enabled": true}
              ]
            }
          ]
        }
    """.trimIndent()

    @Test
    fun `ChatCompletionPresetParser parses preset and injects summary into AiPromptAssembler`() {
        val preset = ChatCompletionPresetParser.parse(samplePresetJson, "sample-preset.json")
        assertEquals(0.85, preset.temperature)
        assertEquals(1500, preset.maxTokens)
        assertEquals(6, preset.orderedEnabledPrompts().size)

        val card = CardDocument.createBlank("沈清风")
        val req = AiPromptAssembler.assemble(
            feature = AiFeatureType.AUDIT_CARD,
            card = card,
            style = null,
            userInput = "检查卡片",
            preset = preset,
        )
        assertTrue(req.messages[1].content.contains("目标对话补全预设摘要"))
        assertTrue(req.messages[1].content.contains("主CoT"))
    }

    @Test
    fun `WorldbookActivationEngine and PromptAssemblyEngine assemble markers and CJK entries`() {
        val card = CardDocument.createBlank("清风")
            .withDescription("{{char}}是茶馆老板。")
            .withPostHistoryInstructions("保持简短回复。")
            .withWorldbookEntries(
                listOf(
                    WorldbookEntry(1, emptyList(), "常驻规则", "蓝灯", constant = true, enabled = true, insertionOrder = 10),
                    WorldbookEntry(2, listOf("龙井茶"), "茶馆招牌是龙井茶", "茶叶", constant = false, enabled = true, insertionOrder = 20),
                    WorldbookEntry(3, listOf("龙井茶"), "被禁用条目", "禁用", constant = false, enabled = false, insertionOrder = 5),
                ),
            )

        val activated = WorldbookActivationEngine.activate(card, "我想点一壶龙井茶")
        assertEquals(2, activated.size)
        assertEquals("常驻规则", activated[0].entry.content)
        assertEquals("茶馆招牌是龙井茶", activated[1].entry.content)

        val preset = ChatCompletionPresetParser.parse(samplePresetJson, "sample-preset.json")
        val assembled = PromptAssemblyEngine.assemble(
            card = card,
            preset = preset,
            chatHistory = listOf(
                ChatMessage("user", "老板，来一壶龙井茶"),
                ChatMessage("assistant", "好嘞，稍等。"),
            ),
            userName = "阿明",
        )
        assertTrue(assembled.estimatedTotalTokens > 20)
        assertTrue(assembled.messages.any { it.content.contains("清风是茶馆老板。") })
        assertTrue(assembled.messages.any { it.content.contains("茶馆招牌是龙井茶") })
        assertTrue(assembled.messages.any { it.content.contains("注意清风口癖") })
    }

    @Test
    fun `MvuAndEjsSimulator renders EJS with getvar and applies JSON Patch update in QuickJS`() = runBlocking {
        val initialStat = """{"角色":{"好感度":60,"关系":"同门"}}"""
        val ejsTemplate = """好感度：<%= getvar('stat_data.角色.好感度') %> <% if (getvar('stat_data.角色.好感度') >= 60) { %>[信任]<% } %>"""

        val rendered = MvuAndEjsSimulator.renderEjs(ejsTemplate, initialStat)
        assertEquals("好感度：60 [信任]", rendered)

        val aiOutput = """
            她微笑着递过茶盏。
            <update>
            [{"op":"replace","path":"/角色/好感度","value":75}]
            </update>
        """.trimIndent()
        val updateResult = MvuAndEjsSimulator.applyMvuUpdate(initialStat, aiOutput)
        assertEquals(1, updateResult.appliedOpsCount)

        val renderedAfter = MvuAndEjsSimulator.renderEjs(ejsTemplate, updateResult.updatedStatDataJson)
        assertEquals("好感度：75 [信任]", renderedAfter)
    }

    @Test
    fun `read-only compatibility against real local SillyTavern OpenAI presets`() {
        val presetDir = File("D:\\SillyTavern\\data\\default-user\\OpenAI Settings")
        assumeTrue(presetDir.isDirectory, "Local SillyTavern OpenAI Settings dir not present; skipping.")

        val presetFiles = presetDir.listFiles { f -> f.isFile && f.extension.equals("json", ignoreCase = true) }
            ?.sortedBy { it.name }
            ?.take(3)
            .orEmpty()
        assumeTrue(presetFiles.isNotEmpty(), "No preset JSON files found; skipping.")

        for (file in presetFiles) {
            val preset = ChatCompletionPresetParser.parse(file.readText(Charsets.UTF_8), file.name)
            val summary = ChatCompletionPresetParser.buildAuditSummary(preset)
            assertTrue(summary.isNotBlank())
            println("[PRESET_PASS] file=${file.name} | prompts=${preset.prompts.size} | enabled=${preset.orderedEnabledPrompts().size}")
        }
    }
}
