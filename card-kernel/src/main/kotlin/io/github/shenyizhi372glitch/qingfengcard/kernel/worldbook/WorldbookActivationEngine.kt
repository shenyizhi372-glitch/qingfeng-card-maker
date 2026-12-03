package io.github.shenyizhi372glitch.qingfengcard.kernel.worldbook

import io.github.shenyizhi372glitch.qingfengcard.kernel.model.CardDocument
import io.github.shenyizhi372glitch.qingfengcard.kernel.model.WorldbookEntry

data class ActivatedWorldbookEntry(
    val entry: WorldbookEntry,
    val reason: String,
)

/**
 * Worldbook activation subset simulator (Planning Spec Section 9.3):
 * - Skips disabled entries
 * - Always activates constant (blue-light) entries
 * - Matches green-light keys mirroring SillyTavern CJK substring vs ASCII behavior
 * - Sorts by `insertionOrder`
 *
 * Note: Recursive scan and timed effects (sticky/cooldown/delay) are intentionally out of scope.
 */
object WorldbookActivationEngine {
    private val cjkRegex = Regex("""[\u4E00-\u9FFF\u3040-\u30FF\uAC00-\uD7AF]""")

    fun activate(
        card: CardDocument,
        recentText: String,
    ): List<ActivatedWorldbookEntry> {
        val entries = card.readWorldbookEntries()
        if (entries.isEmpty()) return emptyList()

        val activated = mutableListOf<ActivatedWorldbookEntry>()
        for (entry in entries) {
            if (!entry.enabled) continue
            if (entry.constant) {
                activated += ActivatedWorldbookEntry(entry, "蓝灯常驻 (constant)")
                continue
            }
            val matchedKey = entry.keys.firstOrNull { key ->
                val clean = key.trim()
                clean.isNotEmpty() && matchesKey(recentText, clean)
            }
            if (matchedKey != null) {
                activated += ActivatedWorldbookEntry(entry, "命中关键词「$matchedKey」")
            }
        }
        return activated.sortedBy { it.entry.insertionOrder }
    }

    private fun matchesKey(haystack: String, key: String): Boolean {
        if (haystack.isEmpty()) return false
        return if (cjkRegex.containsMatchIn(key)) {
            haystack.contains(key, ignoreCase = true)
        } else {
            val escaped = Regex.escape(key)
            Regex("""(?i)\b$escaped\b""").containsMatchIn(haystack) || haystack.contains(key, ignoreCase = true)
        }
    }
}
