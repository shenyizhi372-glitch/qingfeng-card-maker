package io.github.shenyizhi372glitch.qingfengcard.kernel.preview

/**
 * Simple SillyTavern macro replacement renderer for offline preview.
 */
object MacroPreviewRenderer {
    private val charMacro = Regex("""\{\{char\}\}|<char>""", RegexOption.IGNORE_CASE)
    private val userMacro = Regex("""\{\{user\}\}|<user>""", RegexOption.IGNORE_CASE)

    fun render(
        text: String,
        charName: String,
        userName: String = "User",
    ): String {
        val safeChar = charName.ifBlank { "Character" }
        val safeUser = userName.ifBlank { "User" }
        return text
            .replace(charMacro) { safeChar }
            .replace(userMacro) { safeUser }
    }
}
