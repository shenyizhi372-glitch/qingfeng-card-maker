package io.github.shenyizhi372glitch.qingfengcard.kernel.model

/**
 * Editable view of a SillyTavern character_book (worldbook) entry.
 */
data class WorldbookEntry(
    val id: Int,
    val keys: List<String>,
    val content: String,
    val comment: String = "",
    val constant: Boolean = false,
    val enabled: Boolean = true,
    val insertionOrder: Int = 100,
)
