package io.github.shenyizhi372glitch.qingfengcard.kernel.model

import io.github.shenyizhi372glitch.qingfengcard.kernel.preview.MacroPreviewRenderer
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

class CardEditorKernelTest {

    @Test
    fun `createBlank produces valid V3 card and supports full field edits`() {
        val card = CardDocument.createBlank("林清风")
            .withPersonality("温润克制")
            .withScenario("江南茶馆")
            .withFirstMes("{{char}}抬眼看向{{user}}。")
            .withAlternateGreetings(listOf("备用开场1", "备用开场2"))
            .withSystemPrompt("保持人设")
            .withPostHistoryInstructions("推进剧情")
            .withTags(listOf("原耽", "古风"))

        assertEquals("chara_card_v3", card.spec)
        assertEquals("林清风", card.name)
        assertEquals("温润克制", card.personality)
        assertEquals("江南茶馆", card.scenario)
        assertEquals(listOf("备用开场1", "备用开场2"), card.alternateGreetings)
        assertEquals(listOf("原耽", "古风"), card.tags)

        val v2Compat = CardDocument.parse(card.toV2CompatJsonString())
        assertEquals("chara_card_v2", v2Compat.spec)
        assertEquals("林清风", v2Compat.raw["name"]?.jsonPrimitive?.content)
        assertEquals("江南茶馆", v2Compat.raw["data"]?.jsonObject?.get("scenario")?.jsonPrimitive?.content)
    }

    @Test
    fun `worldbook entries update preserves unknown book and entry fields`() {
        val initial = CardDocument.parse(
            """
            {
              "spec": "chara_card_v3",
              "data": {
                "name": "测试角色",
                "character_book": {
                  "name": "主世界书",
                  "scan_depth": 4,
                  "entries": [
                    {
                      "id": 10,
                      "keys": ["茶馆"],
                      "content": "旧内容",
                      "comment": "地点",
                      "constant": false,
                      "enabled": true,
                      "insertion_order": 50,
                      "extensions": {"depth": 4, "probability": 100}
                    }
                  ]
                }
              }
            }
            """.trimIndent(),
        )

        val existing = initial.readWorldbookEntries()
        assertEquals(1, existing.size)
        assertEquals(10, existing.first().id)

        val updated = initial.withWorldbookEntries(
            listOf(
                existing.first().copy(content = "新茶馆设定", constant = true),
                WorldbookEntry(
                    id = 11,
                    keys = listOf("剑"),
                    content = "佩剑设定",
                    comment = "武器",
                    constant = false,
                    enabled = true,
                    insertionOrder = 80,
                ),
            ),
        )

        val reparsedEntries = updated.readWorldbookEntries()
        assertEquals(2, reparsedEntries.size)
        assertEquals("新茶馆设定", reparsedEntries[0].content)
        assertTrue(reparsedEntries[0].constant)
        assertEquals(4, updated.characterBookObject?.get("scan_depth")?.jsonPrimitive?.content?.toInt())
    }

    @Test
    fun `MacroPreviewRenderer replaces char and user macros case-insensitively`() {
        val rendered = MacroPreviewRenderer.render(
            text = "{{CHAR}}对<user>笑了笑：\"{{user}}，请坐。\" <CHAR>递来茶盏。",
            charName = "清风",
            userName = "阿明",
        )
        assertEquals("清风对阿明笑了笑：\"阿明，请坐。\" 清风递来茶盏。", rendered)
    }
}
