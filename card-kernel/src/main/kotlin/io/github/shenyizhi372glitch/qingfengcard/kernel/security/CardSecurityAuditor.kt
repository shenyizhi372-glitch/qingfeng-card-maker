package io.github.shenyizhi372glitch.qingfengcard.kernel.security

import io.github.shenyizhi372glitch.qingfengcard.kernel.model.CardDocument

enum class SecuritySeverity(val label: String) {
    HIGH("高危"),
    MEDIUM("中危"),
    INFO("提示"),
}

data class SecurityFinding(
    val severity: SecuritySeverity,
    val location: String,
    val title: String,
    val detail: String,
)

/**
 * Offline static security auditor for SillyTavern character cards (Planning Spec Section 8.5).
 * Never executes any untrusted script; inspects text & JSON payloads only.
 */
object CardSecurityAuditor {
    private val dynamicExecRegex = Regex("""\b(?:eval|Function)\s*\(""")
    private val networkCallRegex = Regex("""\b(?:fetch|XMLHttpRequest|WebSocket)\b""")
    private val credentialRegex = Regex("""\b(?:localStorage|sessionStorage|document\.cookie|api_key|apiKey|Authorization)\b""", RegexOption.IGNORE_CASE)
    private val remoteCdnRegex = Regex("""(?:cdn\.jsdelivr\.net|unpkg\.com|cdnjs\.cloudflare\.com|<script[^>]+src\s*=\s*["']https?://)""", RegexOption.IGNORE_CASE)
    private val wildcardPostMessageRegex = Regex("""postMessage\s*\([^)]*,\s*['"]\*['"]\s*\)""")

    fun audit(card: CardDocument): List<SecurityFinding> {
        val findings = mutableListOf<SecurityFinding>()

        val targets = buildList {
            card.extensionsObject?.get("tavern_helper")?.let {
                add("extensions.tavern_helper" to it.toString())
            }
            card.readRegexScripts().forEach { script ->
                add("regex_scripts[${script.scriptName}]" to script.replaceString)
            }
            if (card.firstMes.isNotBlank()) {
                add("first_mes" to card.firstMes)
            }
            card.readWorldbookEntries().forEach { entry ->
                if (entry.content.isNotBlank()) {
                    add("worldbook[${entry.comment.ifBlank { "#${entry.id}" }}]" to entry.content)
                }
            }
        }

        for ((location, payload) in targets) {
            if (dynamicExecRegex.containsMatchIn(payload)) {
                findings += SecurityFinding(
                    severity = SecuritySeverity.HIGH,
                    location = location,
                    title = "检测到动态代码执行 (eval / Function)",
                    detail = "动态执行字符串代码在酒馆助手 iframe 中存在注入风险，导入运行前请人工核验。",
                )
            }
            if (networkCallRegex.containsMatchIn(payload)) {
                findings += SecurityFinding(
                    severity = SecuritySeverity.HIGH,
                    location = location,
                    title = "检测到网络外联 API (fetch / XHR / WebSocket)",
                    detail = "脚本尝试发起外部网络请求，存在将聊天内容或本地信息外传的风险。",
                )
            }
            if (credentialRegex.containsMatchIn(payload)) {
                findings += SecurityFinding(
                    severity = SecuritySeverity.HIGH,
                    location = location,
                    title = "疑似访问本地存储或凭据字段",
                    detail = "命中 localStorage / cookie / api_key / Authorization 等敏感标识。",
                )
            }
            if (remoteCdnRegex.containsMatchIn(payload)) {
                findings += SecurityFinding(
                    severity = SecuritySeverity.MEDIUM,
                    location = location,
                    title = "检测到远程 CDN / 外部脚本加载",
                    detail = "依赖 jsdelivr/unpkg 等外链资源：离线环境无法使用，且远端脚本更新不受控。",
                )
            }
            if (wildcardPostMessageRegex.containsMatchIn(payload)) {
                findings += SecurityFinding(
                    severity = SecuritySeverity.MEDIUM,
                    location = location,
                    title = "通配符跨帧通信 postMessage(..., '*')",
                    detail = "建议收紧 targetOrigin，避免向任意父/子窗口暴露消息。",
                )
            }
        }

        return findings.distinctBy { Triple(it.severity, it.location, it.title) }
            .sortedBy { it.severity.ordinal }
    }
}
