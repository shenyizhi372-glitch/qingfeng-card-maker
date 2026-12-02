package io.github.shenyizhi372glitch.qingfengcard.kernel.sandbox

/**
 * Lightweight TypeScript-to-JavaScript stripper tailored for MVU `schema.ts` files.
 *
 * Removes `import` declarations, `type` / `interface` blocks, `export` modifiers, and
 * `as const` assertions so that schema files can execute directly inside an ES2020 QuickJS sandbox.
 */
object TypeScriptStripper {
    private val importRegex = Regex("""(?m)^\s*import\s+[\s\S]*?from\s+['"][^'"]+['"];?\s*$""")
    private val sideEffectImportRegex = Regex("""(?m)^\s*import\s+['"][^'"]+['"];?\s*$""")
    private val singleLineTypeAliasRegex = Regex("""(?m)^\s*(?:export\s+)?type\s+[A-Za-z_$][\w$]*\s*=[^;\n]+;?\s*$""")
    private val interfaceBlockRegex = Regex("""(?m)^\s*(?:export\s+)?interface\s+[A-Za-z_$][\w$]*[^{]*\{[\s\S]*?\n\}\s*$""")
    private val exportPrefixRegex = Regex("""(?m)^(\s*)export\s+(?=(?:const|let|var|function|async\s+function)\b)""")
    private val asConstRegex = Regex("""\s+as\s+const\b""")

    fun strip(tsSource: String): String {
        var js = tsSource.replace("\r\n", "\n")
        js = importRegex.replace(js, "")
        js = sideEffectImportRegex.replace(js, "")
        js = interfaceBlockRegex.replace(js, "")
        js = singleLineTypeAliasRegex.replace(js, "")
        js = exportPrefixRegex.replace(js, "$1")
        js = asConstRegex.replace(js, "")
        return js.trim()
    }
}
