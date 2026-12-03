package io.github.shenyizhi372glitch.qingfengcard.kernel.m1b

import io.github.shenyizhi372glitch.qingfengcard.kernel.interop.ProjectZipInterop
import io.github.shenyizhi372glitch.qingfengcard.kernel.lint.LintCategory
import io.github.shenyizhi372glitch.qingfengcard.kernel.lint.MechanicalLintEngine
import io.github.shenyizhi372glitch.qingfengcard.kernel.model.CardDocument
import io.github.shenyizhi372glitch.qingfengcard.kernel.model.RegexScript
import io.github.shenyizhi372glitch.qingfengcard.kernel.style.StylePackCatalog
import io.github.shenyizhi372glitch.qingfengcard.kernel.template.EntryTemplateCatalog
import kotlinx.serialization.json.jsonObject
import org.junit.jupiter.api.Assertions.assertArrayEquals
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

class M1bKernelTest {

    @Test
    fun `builtInProfiles contains 7 styles and round-trips through JSON`() {
        val profiles = StylePackCatalog.builtInProfiles
        assertEquals(7, profiles.size)
        val names = profiles.map { it.name }.toSet()
        assertEquals(
            setOf("白描", "细腻心理", "轻小说", "古风", "硬科幻", "口语日常", "暗黑压抑"),
            names,
        )

        for (profile in profiles) {
            assertTrue(profile.sampleParagraphs.isNotEmpty())
            val encoded = StylePackCatalog.toJson(profile)
            val decoded = StylePackCatalog.fromJson(encoded)
            assertEquals(profile, decoded)
        }
    }

    @Test
    fun `MechanicalLintEngine respects style-specific sentence limits and catches AI cliches`() {
        val sample = "他似乎有些紧张——其实并不是害怕，而是因为系统提示里写着第一分句，第二分句，第三分句，第四分句——嘴角勾起一抹笑。"
        val kouyu = StylePackCatalog.findById("kouyu") // maxClauses=3, maxEmDash=1
        val gufeng = StylePackCatalog.findById("gufeng") // maxClauses=6, maxEmDash=2

        val kouyuIssues = MechanicalLintEngine.lint(sample, kouyu)
        val gufengIssues = MechanicalLintEngine.lint(sample, gufeng)

        assertTrue(kouyuIssues.any { it.category == LintCategory.LONG_SENTENCE })
        assertFalse(gufengIssues.any { it.category == LintCategory.LONG_SENTENCE })
        assertTrue(kouyuIssues.any { it.category == LintCategory.EM_DASH })
        assertTrue(kouyuIssues.any { it.category == LintCategory.VAGUE_WORD })
        assertTrue(kouyuIssues.any { it.category == LintCategory.NEGATION_PIVOT })
        assertTrue(kouyuIssues.any { it.category == LintCategory.META_NARRATIVE })
        assertTrue(kouyuIssues.any { it.category == LintCategory.BANNED_PHRASE })
    }

    @Test
    fun `EntryTemplateCatalog provides 8 non-empty skeleton templates`() {
        assertEquals(8, EntryTemplateCatalog.templates.size)
        assertTrue(EntryTemplateCatalog.templates.all { it.skeletonContent.isNotBlank() && it.title.isNotBlank() })
    }

    @Test
    fun `CardDocument regex pair round-trip preserves tavern_helper extension`() {
        val initial = CardDocument.parse(
            """
            {
              "spec": "chara_card_v3",
              "data": {
                "name": "正则测试卡",
                "extensions": {
                  "tavern_helper": {"scripts": [{"id": "keep-me"}]}
                }
              }
            }
            """.trimIndent(),
        )
        val pair = RegexScript.createHiddenAndRenderPair(
            baseName = "状态栏",
            tagRegex = """<status>([\s\S]*?)</status>""",
            htmlReplacement = """<div class="status">$1</div>""",
        )
        val updated = initial.withRegexScripts(pair)

        val readBack = updated.readRegexScripts()
        assertEquals(2, readBack.size)
        assertTrue(readBack[0].promptOnly && !readBack[0].markdownOnly)
        assertTrue(readBack[1].markdownOnly && !readBack[1].promptOnly)
        assertTrue(updated.extensionsObject?.get("tavern_helper")?.jsonObject?.containsKey("scripts") == true)
    }

    @Test
    fun `ProjectZipInterop exports and imports card and avatar losslessly`() {
        val card = CardDocument.createBlank("茶馆老板").withFirstMes("客官请坐。")
        val fakeAvatar = byteArrayOf(0x89.toByte(), 0x50, 0x4E, 0x47, 1, 2, 3, 4)

        val zipBytes = ProjectZipInterop.exportZip(card, fakeAvatar, updatedAtMillis = 123456789L)
        val imported = ProjectZipInterop.importZip(zipBytes)

        assertEquals("茶馆老板", imported.card.name)
        assertEquals("客官请坐。", imported.card.firstMes)
        assertEquals(123456789L, imported.exportedAtMillis)
        assertArrayEquals(fakeAvatar, imported.avatarPng)
    }
}
