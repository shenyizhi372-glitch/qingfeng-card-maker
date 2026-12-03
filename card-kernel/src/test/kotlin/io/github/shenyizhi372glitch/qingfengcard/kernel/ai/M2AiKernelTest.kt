package io.github.shenyizhi372glitch.qingfengcard.kernel.ai

import io.github.shenyizhi372glitch.qingfengcard.kernel.model.CardDocument
import io.github.shenyizhi372glitch.qingfengcard.kernel.style.StylePackCatalog
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

class M2AiKernelTest {

    @Test
    fun `TokenEstimator estimates positive BPE token counts for Chinese and English`() {
        val tokens = TokenEstimator.estimateTokens("清风制卡器 Hello World!")
        assertTrue(tokens > 3, "Expected >3 tokens, got $tokens")
    }

    @Test
    fun `AiPromptAssembler injects skill bundle and style without Soul persona terms`() {
        val card = CardDocument.createBlank("沈清风").withDescription("江南茶馆掌柜")
        val style = StylePackCatalog.findById("baimiao")

        val req = AiPromptAssembler.assemble(
            feature = AiFeatureType.POLISH_TEXT,
            card = card,
            style = style,
            userInput = "他微微一笑，心里似乎有些感慨。",
        )

        assertEquals(2, req.messages.size)
        assertEquals("白描", req.appliedStyleName)
        assertTrue(req.estimatedInputTokens > 20)
        assertTrue(req.loadedSkillSources.isNotEmpty())

        val sysPrompt = req.messages.first().content
        assertTrue(sysPrompt.contains("目标文风档案：白描"))
        assertFalse(sysPrompt.contains("阿瞳"))
        assertFalse(sysPrompt.contains("MTTT.sir"))
        assertFalse(sysPrompt.contains("灵魂杀手"))
    }

    @Test
    fun `QuotaGuard enforces both RPM and RPD limits without silent bypass`() {
        val guard = QuotaGuard()
        val provider = ProviderProfile(
            id = "gemini-test",
            name = "Gemini Test",
            baseUrl = "https://example.com",
            defaultModel = "gemini-2.5-flash",
            rpmLimit = 2,
            rpdLimit = 5,
            isGeminiCompat = true,
        )

        assertTrue(guard.check(provider, usedTodayCount = 0, nowMillis = 10_000L) is QuotaDecision.Allowed)
        guard.recordRequest(provider.id, nowMillis = 10_000L)
        assertTrue(guard.check(provider, usedTodayCount = 1, nowMillis = 20_000L) is QuotaDecision.Allowed)
        guard.recordRequest(provider.id, nowMillis = 20_000L)

        val rpmBlocked = guard.check(provider, usedTodayCount = 2, nowMillis = 30_000L)
        assertTrue(rpmBlocked is QuotaDecision.Blocked)
        assertTrue((rpmBlocked as QuotaDecision.Blocked).reason.contains("每分钟限流"))

        val rpdBlocked = guard.check(provider, usedTodayCount = 5, nowMillis = 120_000L)
        assertTrue(rpdBlocked is QuotaDecision.Blocked)
        assertTrue((rpdBlocked as QuotaDecision.Blocked).reason.contains("今日配额上限"))
    }

    @Test
    fun `OpenAiResponseParser extracts reasoning_content and keeps raw fallback on malformed JSON`() {
        val validJson = """
            {
              "choices": [
                {
                  "message": {
                    "role": "assistant",
                    "reasoning_content": "先检查字段边界，再检查宏语法。",
                    "content": "审计通过：未发现越界设定。"
                  }
                }
              ]
            }
        """.trimIndent()

        val parsed = OpenAiResponseParser.parse(validJson)
        assertFalse(parsed.isRawFallback)
        assertEquals("审计通过：未发现越界设定。", parsed.content)
        assertEquals("先检查字段边界，再检查宏语法。", parsed.reasoningContent)

        val brokenPayload = "```yaml\nnot_json_but_valuable_output\n```"
        val fallback = OpenAiResponseParser.parse(brokenPayload)
        assertTrue(fallback.isRawFallback)
        assertEquals(brokenPayload, fallback.content)
    }

    @Test
    fun `OpenAiModelListParser parses OpenAI and Gemini model payloads`() {
        val openAiJson = """
            {
              "object": "list",
              "data": [
                {"id": "deepseek-reasoner"},
                {"id": "deepseek-chat"},
                {"id": "deepseek-chat"}
              ]
            }
        """.trimIndent()
        assertEquals(listOf("deepseek-chat", "deepseek-reasoner"), OpenAiModelListParser.parse(openAiJson))

        val geminiJson = """
            {
              "models": [
                {"name": "models/gemini-2.5-pro"},
                {"name": "models/gemini-2.5-flash"}
              ]
            }
        """.trimIndent()
        assertEquals(listOf("gemini-2.5-flash", "gemini-2.5-pro"), OpenAiModelListParser.parse(geminiJson))

        assertTrue(OpenAiModelListParser.parse("invalid").isEmpty())
    }
}
