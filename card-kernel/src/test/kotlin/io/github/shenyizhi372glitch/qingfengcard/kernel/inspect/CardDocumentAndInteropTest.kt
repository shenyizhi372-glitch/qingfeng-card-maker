package io.github.shenyizhi372glitch.qingfengcard.kernel.inspect

import io.github.shenyizhi372glitch.qingfengcard.kernel.model.CardDocument
import io.github.shenyizhi372glitch.qingfengcard.kernel.png.PngCardCodec
import kotlinx.serialization.json.jsonPrimitive
import org.junit.jupiter.api.Assertions.assertArrayEquals
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Assumptions.assumeTrue
import org.junit.jupiter.api.Test
import java.io.ByteArrayOutputStream
import java.io.File
import java.nio.ByteBuffer
import java.nio.ByteOrder

class CardDocumentAndInteropTest {

    @Test
    fun `CardDocument reads core fields and counts array or map character_book entries`() {
        val arrayEntriesJson = """
            {
              "spec": "chara_card_v3",
              "spec_version": "3.0",
              "data": {
                "name": "清风",
                "description": "desc",
                "personality": "calm",
                "scenario": "tea house",
                "first_mes": "你好",
                "alternate_greetings": ["早上好", "晚上好"],
                "mes_example": "<START>",
                "system_prompt": "sys",
                "post_history_instructions": "phi",
                "creator_notes": "note",
                "tags": ["原耽", "日常"],
                "character_book": {
                  "entries": [
                    {"keys": ["茶"], "content": "茶馆设定"}
                  ]
                }
              },
              "custom_root": "preserve"
            }
        """.trimIndent()

        val card = CardDocument.parse(arrayEntriesJson)
            .withDescription("updated-desc")
            .withCreatorNotes("updated-note")

        assertEquals("清风", card.name)
        assertEquals("updated-desc", card.description)
        assertEquals("calm", card.personality)
        assertEquals("tea house", card.scenario)
        assertEquals("你好", card.firstMes)
        assertEquals(listOf("早上好", "晚上好"), card.alternateGreetings)
        assertEquals("<START>", card.mesExample)
        assertEquals("sys", card.systemPrompt)
        assertEquals("phi", card.postHistoryInstructions)
        assertEquals("updated-note", card.creatorNotes)
        assertEquals(listOf("原耽", "日常"), card.tags)
        assertEquals(1, card.characterBookEntriesCount)
        assertEquals("preserve", card.raw["custom_root"]?.jsonPrimitive?.content)

        val mapEntriesJson = """
            {
              "name": "V2Card",
              "character_book": {
                "entries": {
                  "0": {"content": "e0"},
                  "1": {"content": "e1"}
                }
              }
            }
        """.trimIndent()
        assertEquals(2, CardDocument.parse(mapEntriesJson).characterBookEntriesCount)
    }

    @Test
    fun `RuntimeDependencyScanner distinguishes plain, tavern_helper, regex, and EJS cards`() {
        val plain = CardDocument.parse("""{"data":{"name":"Plain","first_mes":"Hello"}}""")
        val plainReport = RuntimeDependencyScanner.scan(plain)
        assertFalse(plainReport.needsTavernHelper)
        assertFalse(plainReport.needsPromptTemplateEjs)
        assertEquals(0, plainReport.regexScriptCount)
        assertTrue(plainReport.summaryLines.single().contains("纯文本卡"))

        val mvuAndEjs = CardDocument.parse(
            """
            {
              "spec": "chara_card_v3",
              "data": {
                "name": "MVU",
                "first_mes": "开场",
                "character_book": {
                  "entries": [
                    {"content": "<% if (getvar('stat_data.hp') > 0) { %>alive<% } %>"}
                  ]
                },
                "extensions": {
                  "regex_scripts": [{"id": "r1"}, {"id": "r2"}],
                  "tavern_helper": {"scripts": [{"id": "mvu"}]}
                }
              }
            }
            """.trimIndent(),
        )
        val report = RuntimeDependencyScanner.scan(mvuAndEjs)
        assertTrue(report.needsTavernHelper)
        assertTrue(report.needsPromptTemplateEjs)
        assertEquals(2, report.regexScriptCount)
        assertEquals(1, report.tavernHelperScriptCount)
        assertEquals(3, report.summaryLines.size)
    }

    @Test
    fun `read-only round-trip interop against real local SillyTavern character PNGs`() {
        val charsDir = File("D:\\SillyTavern\\data\\default-user\\characters")
        assumeTrue(charsDir.isDirectory, "Local SillyTavern characters directory not present; skipping.")

        val pngCards = charsDir.listFiles { file ->
            file.isFile && file.extension.equals("png", ignoreCase = true)
        }?.sortedBy { it.name }?.take(5).orEmpty()

        assumeTrue(pngCards.isNotEmpty(), "No PNG character cards found in local SillyTavern; skipping.")

        for (file in pngCards) {
            val originalBytes = file.readBytes()
            val extracted = PngCardCodec.readCardChunks(originalBytes)
            val preferred = extracted.preferredJson
            assertTrue(!preferred.isNullOrBlank(), "Expected card metadata in ${file.name}")

            val doc = CardDocument.parse(preferred!!)
            val deps = RuntimeDependencyScanner.scan(doc)
            assertTrue(deps.summaryLines.isNotEmpty())

            val rewrittenBytes = PngCardCodec.writeCardChunks(
                pngBytes = originalBytes,
                charaJson = extracted.charaJson,
                ccv3Json = extracted.ccv3Json,
            )

            assertTrue(
                PngCardCodec.verifyRoundTrip(rewrittenBytes, extracted.charaJson, extracted.ccv3Json),
                "Metadata round-trip failed for ${file.name}",
            )
            assertArrayEquals(
                collectAllIdatBytes(originalBytes),
                collectAllIdatBytes(rewrittenBytes),
                "IDAT pixel chunks altered for ${file.name}",
            )

            println(
                "[INTEROP_PASS] file=${file.name} | name=${doc.name} | entries=${doc.characterBookEntriesCount} | deps=${deps.summaryLines.joinToString("; ")}",
            )
        }
    }

    private fun collectAllIdatBytes(pngBytes: ByteArray): ByteArray {
        val out = ByteArrayOutputStream()
        val buf = ByteBuffer.wrap(pngBytes).order(ByteOrder.BIG_ENDIAN)
        buf.position(8)
        while (buf.remaining() >= 12) {
            val len = buf.int
            val typeBytes = ByteArray(4)
            buf.get(typeBytes)
            val data = ByteArray(len)
            buf.get(data)
            buf.int
            val type = String(typeBytes, Charsets.ISO_8859_1)
            if (type == "IDAT") {
                out.write(data)
            }
            if (type == "IEND") break
        }
        return out.toByteArray()
    }
}
