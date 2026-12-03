package io.github.shenyizhi372glitch.qingfengcard.kernel.lint

import io.github.shenyizhi372glitch.qingfengcard.kernel.style.StyleProfile

enum class LintCategory(val label: String) {
    EM_DASH("破折号过密"),
    VAGUE_WORD("模糊词"),
    NEGATION_PIVOT("否定转折套话"),
    META_NARRATIVE("元叙事标记"),
    LONG_SENTENCE("单句分句过长"),
    BANNED_PHRASE("禁用套话"),
}

data class LintIssue(
    val category: LintCategory,
    val message: String,
    val matchedText: String,
    val startIndex: Int,
    val endIndex: Int,
)

/**
 * Zero-cost offline mechanical prose linter parameterized by [StyleProfile].
 */
object MechanicalLintEngine {
    private val emDashRegex = Regex("""——|--""")
    private val sentenceSplitRegex = Regex("""[。！？!?]+""")
    private val clauseSplitRegex = Regex("""[，,、；;：:]""")

    fun lint(text: String, profile: StyleProfile): List<LintIssue> {
        if (text.isBlank()) return emptyList()
        val cfg = profile.lintConfig
        val issues = mutableListOf<LintIssue>()

        // 1. Em-dash density check
        val emMatches = emDashRegex.findAll(text).toList()
        val allowedEmDashes = ((text.length / 1000.0) * cfg.maxEmDashPer1000Chars).toInt()
            .coerceAtLeast(cfg.maxEmDashPer1000Chars)
        if (emMatches.size > allowedEmDashes) {
            val firstOverflow = emMatches[allowedEmDashes]
            issues += LintIssue(
                category = LintCategory.EM_DASH,
                message = "破折号出现 ${emMatches.size} 次（${profile.name}建议上限 $allowedEmDashes 次）",
                matchedText = firstOverflow.value,
                startIndex = firstOverflow.range.first,
                endIndex = firstOverflow.range.last + 1,
            )
        }

        // 2. Banned phrases
        for (phrase in cfg.bannedPhrases) {
            if (phrase.isBlank()) continue
            var idx = text.indexOf(phrase)
            while (idx >= 0) {
                issues += LintIssue(
                    category = LintCategory.BANNED_PHRASE,
                    message = "命中套话「$phrase」",
                    matchedText = phrase,
                    startIndex = idx,
                    endIndex = idx + phrase.length,
                )
                idx = text.indexOf(phrase, idx + phrase.length)
            }
        }

        // 3. Vague words
        for (word in cfg.vagueWords) {
            if (word.isBlank()) continue
            var idx = text.indexOf(word)
            while (idx >= 0) {
                issues += LintIssue(
                    category = LintCategory.VAGUE_WORD,
                    message = "模糊修饰词「$word」，可替换为具体动作或细节",
                    matchedText = word,
                    startIndex = idx,
                    endIndex = idx + word.length,
                )
                idx = text.indexOf(word, idx + word.length)
            }
        }

        // 4. Negation pivot patterns
        for (pattern in cfg.negationPivotPatterns) {
            val regex = Regex(pattern)
            for (match in regex.findAll(text)) {
                issues += LintIssue(
                    category = LintCategory.NEGATION_PIVOT,
                    message = "疑似否定转折套话「${match.value}」",
                    matchedText = match.value,
                    startIndex = match.range.first,
                    endIndex = match.range.last + 1,
                )
            }
        }

        // 5. Meta-narrative markers
        for (marker in cfg.metaNarrativeMarkers) {
            if (marker.isBlank()) continue
            var idx = text.indexOf(marker, ignoreCase = true)
            while (idx >= 0) {
                val matched = text.substring(idx, idx + marker.length)
                issues += LintIssue(
                    category = LintCategory.META_NARRATIVE,
                    message = "出现元叙事/出戏标记「$matched」",
                    matchedText = matched,
                    startIndex = idx,
                    endIndex = idx + marker.length,
                )
                idx = text.indexOf(marker, idx + marker.length, ignoreCase = true)
            }
        }

        // 6. Long sentence clause count
        var cursor = 0
        for (sentenceMatch in sentenceSplitRegex.findAll(text)) {
            val sentence = text.substring(cursor, sentenceMatch.range.first).trim()
            if (sentence.isNotEmpty()) {
                val clauseCount = clauseSplitRegex.split(sentence).count { it.isNotBlank() }
                if (clauseCount > cfg.maxClausesPerSentence) {
                    issues += LintIssue(
                        category = LintCategory.LONG_SENTENCE,
                        message = "单句含 $clauseCount 个分句（${profile.name}上限 ${cfg.maxClausesPerSentence}），建议拆短",
                        matchedText = sentence.take(24) + if (sentence.length > 24) "..." else "",
                        startIndex = cursor,
                        endIndex = sentenceMatch.range.first,
                    )
                }
            }
            cursor = sentenceMatch.range.last + 1
        }
        if (cursor < text.length) {
            val tail = text.substring(cursor).trim()
            if (tail.isNotEmpty()) {
                val clauseCount = clauseSplitRegex.split(tail).count { it.isNotBlank() }
                if (clauseCount > cfg.maxClausesPerSentence) {
                    issues += LintIssue(
                        category = LintCategory.LONG_SENTENCE,
                        message = "单句含 $clauseCount 个分句（${profile.name}上限 ${cfg.maxClausesPerSentence}），建议拆短",
                        matchedText = tail.take(24) + if (tail.length > 24) "..." else "",
                        startIndex = cursor,
                        endIndex = text.length,
                    )
                }
            }
        }

        return issues.sortedBy { it.startIndex }
    }
}
