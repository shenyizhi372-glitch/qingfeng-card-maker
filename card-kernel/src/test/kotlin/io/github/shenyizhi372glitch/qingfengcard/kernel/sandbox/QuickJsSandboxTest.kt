package io.github.shenyizhi372glitch.qingfengcard.kernel.sandbox

import kotlinx.coroutines.runBlocking
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

class QuickJsSandboxTest {

    private val sampleSchemaTs = """
        import { z } from 'zod';

        export interface ExtraNote {
          note: string;
        }

        const MoodValues = ['平静', '开心', '警惕'] as const;

        export const CharacterSchema = z.object({
          好感度: z.number().int().min(0).max(100),
          心情: z.enum(MoodValues),
          标签: z.array(z.string()).default([]),
        });

        export type CharacterState = z.infer<typeof CharacterSchema>;

        export const Schema = z.object({
          角色: CharacterSchema,
          回合数: z.number().int().min(1),
        });
    """.trimIndent()

    @Test
    fun `strips TypeScript schema and validates valid stat_data in QuickJS`() = runBlocking {
        val validJson = """
            {
              "角色": {
                "好感度": 65,
                "心情": "开心",
                "标签": ["同门", "茶馆"]
              },
              "回合数": 3
            }
        """.trimIndent()

        val result = QuickJsSandbox.validateMvuSchema(
            schemaTsSource = sampleSchemaTs,
            rootSchemaSymbol = "Schema",
            statDataJson = validJson,
        )

        assertTrue(result.success, "Expected valid stat_data to pass, errors=${result.errors}")
        assertTrue(result.errors.isEmpty())
    }

    @Test
    fun `reports field paths when invalid stat_data fails Zod validation in QuickJS`() = runBlocking {
        val invalidJson = """
            {
              "角色": {
                "好感度": 120,
                "心情": "暴走"
              },
              "回合数": 0
            }
        """.trimIndent()

        val result = QuickJsSandbox.validateMvuSchema(
            schemaTsSource = sampleSchemaTs,
            rootSchemaSymbol = "Schema",
            statDataJson = invalidJson,
        )

        assertFalse(result.success)
        assertTrue(result.errors.any { it.contains("角色.好感度") }, "Missing 好感度 error: ${result.errors}")
        assertTrue(result.errors.any { it.contains("角色.心情") }, "Missing 心情 error: ${result.errors}")
        assertTrue(result.errors.any { it.contains("回合数") }, "Missing 回合数 error: ${result.errors}")
    }

    @Test
    fun `executes ES2020 JS RegExp with Chinese text and lookbehind in QuickJS`() = runBlocking {
        val output = QuickJsSandbox.evaluateJsRegexReplace(
            input = "好感度：+5，心情：开心",
            pattern = """(?<=好感度：)\+\d+""",
            flags = "g",
            replacement = "+10",
        )
        assertEquals("好感度：+10，心情：开心", output)
    }
}
