package io.github.shenyizhi372glitch.qingfengcard.kernel.sandbox

import kotlinx.serialization.json.JsonPrimitive

data class MvuSimulationResult(
    val updatedStatDataJson: String,
    val appliedOpsCount: Int,
    val notes: String,
)

/**
 * Clean-room EJS renderer and MVU `<update>` JSON Patch simulator running inside QuickJS.
 * Does not execute full SillyTavern Tavern-Helper runtime scripts.
 */
object MvuAndEjsSimulator {
    private val ejsTagRegex = Regex("""<%([=-]?)([\s\S]*?)%>""")
    private val updateBlockRegex = Regex("""<update>([\s\S]*?)</update>""", RegexOption.IGNORE_CASE)

    suspend fun renderEjs(
        template: String,
        statDataJson: String,
    ): String {
        val compiledBody = compileEjsToJsBody(template)
        val statLiteral = JsonPrimitive(statDataJson.ifBlank { "{}" }).toString()

        val script = """
            (() => {
                const stat_data = JSON.parse($statLiteral);
                const vars = { stat_data };

                function resolvePath(pathStr) {
                    const parts = String(pathStr).split('.').filter(Boolean);
                    if (parts.length === 0) return undefined;
                    let cur = parts[0] === 'stat_data' ? stat_data : vars[parts[0]];
                    const start = parts[0] === 'stat_data' || parts[0] in vars ? 1 : 0;
                    if (start === 0) cur = stat_data;
                    for (let i = start; i < parts.length; i++) {
                        if (cur == null || typeof cur !== 'object') return undefined;
                        cur = cur[parts[i]];
                    }
                    return cur;
                }

                function getvar(pathStr, defaultVal) {
                    const v = resolvePath(pathStr);
                    return v === undefined ? defaultVal : v;
                }

                function setvar(pathStr, value) {
                    const parts = String(pathStr).split('.').filter(Boolean);
                    if (parts.length === 0) return;
                    let cur = parts[0] === 'stat_data' ? stat_data : vars;
                    const start = parts[0] === 'stat_data' ? 1 : 0;
                    for (let i = start; i < parts.length - 1; i++) {
                        if (typeof cur[parts[i]] !== 'object' || cur[parts[i]] === null) {
                            cur[parts[i]] = {};
                        }
                        cur = cur[parts[i]];
                    }
                    cur[parts[parts.length - 1]] = value;
                }

                const __out = [];
                $compiledBody
                return __out.join('');
            })()
        """.trimIndent()

        return QuickJsSandbox.evaluateString(script)
    }

    suspend fun applyMvuUpdate(
        statDataJson: String,
        aiOutputWithUpdateTag: String,
    ): MvuSimulationResult {
        val matches = updateBlockRegex.findAll(aiOutputWithUpdateTag).toList()
        if (matches.isEmpty()) {
            return MvuSimulationResult(
                updatedStatDataJson = statDataJson,
                appliedOpsCount = 0,
                notes = "未检测到 <update>...</update> 变量更新块",
            )
        }

        val patchPayloads = matches.map { it.groupValues[1].trim() }
        val statLiteral = JsonPrimitive(statDataJson.ifBlank { "{}" }).toString()
        val patchesLiteral = JsonPrimitive(
            patchPayloads.joinToString(prefix = "[", postfix = "]", separator = ",") { raw ->
                if (raw.startsWith("[")) raw else "[$raw]"
            },
        ).toString()

        val script = """
            (() => {
                const statData = JSON.parse($statLiteral);
                const patchBatches = JSON.parse($patchesLiteral);
                let count = 0;

                function applyOp(root, opObj) {
                    if (!opObj || typeof opObj !== 'object') return;
                    const op = opObj.op || 'replace';
                    const rawPath = String(opObj.path || '');
                    const segs = rawPath.split('/').filter(Boolean).map(s => s.replace(/~1/g, '/').replace(/~0/g, '~'));
                    if (segs.length === 0) return;

                    let cur = root;
                    for (let i = 0; i < segs.length - 1; i++) {
                        const k = segs[i];
                        if (typeof cur[k] !== 'object' || cur[k] === null) {
                            if (op === 'add' || op === 'replace') {
                                cur[k] = {};
                            } else {
                                return;
                            }
                        }
                        cur = cur[k];
                    }
                    const leaf = segs[segs.length - 1];
                    if (op === 'remove') {
                        if (Array.isArray(cur)) {
                            const idx = Number(leaf);
                            if (!Number.isNaN(idx)) cur.splice(idx, 1);
                        } else {
                            delete cur[leaf];
                        }
                        count++;
                    } else if (op === 'add' || op === 'replace') {
                        if (Array.isArray(cur) && leaf === '-') {
                            cur.push(opObj.value);
                        } else {
                            cur[leaf] = opObj.value;
                        }
                        count++;
                    }
                }

                for (const batch of patchBatches) {
                    if (Array.isArray(batch)) {
                        for (const op of batch) applyOp(statData, op);
                    }
                }
                return JSON.stringify({ count, json: JSON.stringify(statData, null, 2) });
            })()
        """.trimIndent()

        val resultJson = QuickJsSandbox.evaluateString(script)
        val parsed = kotlinx.serialization.json.Json.parseToJsonElement(resultJson)
            .let { it as kotlinx.serialization.json.JsonObject }
        val count = (parsed["count"] as? JsonPrimitive)?.content?.toIntOrNull() ?: 0
        val updated = (parsed["json"] as? JsonPrimitive)?.content ?: statDataJson
        return MvuSimulationResult(
            updatedStatDataJson = updated,
            appliedOpsCount = count,
            notes = "已应用 $count 条 JSON Patch 更新到 stat_data（本地近似模拟）",
        )
    }

    private fun compileEjsToJsBody(template: String): String {
        val sb = StringBuilder()
        var cursor = 0
        for (match in ejsTagRegex.findAll(template)) {
            if (match.range.first > cursor) {
                val literal = template.substring(cursor, match.range.first)
                sb.append("__out.push(").append(JsonPrimitive(literal).toString()).append(");\n")
            }
            val modifier = match.groupValues[1]
            val code = match.groupValues[2].trim()
            if (modifier == "=" || modifier == "-") {
                sb.append("__out.push(String(").append(code).append(" ?? ''));\n")
            } else {
                sb.append(code).append('\n')
            }
            cursor = match.range.last + 1
        }
        if (cursor < template.length) {
            val tail = template.substring(cursor)
            sb.append("__out.push(").append(JsonPrimitive(tail).toString()).append(");\n")
        }
        return sb.toString()
    }
}
