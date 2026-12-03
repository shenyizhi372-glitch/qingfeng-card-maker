package io.github.shenyizhi372glitch.qingfengcard.ui

import android.webkit.WebView
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import io.github.shenyizhi372glitch.qingfengcard.kernel.ai.ChatMessage
import io.github.shenyizhi372glitch.qingfengcard.kernel.ai.ParsedAiResponse
import io.github.shenyizhi372glitch.qingfengcard.kernel.model.CardDocument
import io.github.shenyizhi372glitch.qingfengcard.kernel.preset.ChatCompletionPreset
import io.github.shenyizhi372glitch.qingfengcard.kernel.preset.PromptAssemblyEngine
import io.github.shenyizhi372glitch.qingfengcard.kernel.sandbox.MvuAndEjsSimulator
import kotlinx.coroutines.launch

@Composable
fun SandboxTrialTab(
    card: CardDocument,
    activePreset: ChatCompletionPreset?,
    onSendTrialMessages: (suspend (List<ChatMessage>, ChatCompletionPreset?) -> Result<ParsedAiResponse>)?,
) {
    var userInput by remember { mutableStateOf("你好，请介绍一下你自己。") }
    var userName by remember { mutableStateOf("User") }
    var showFullPrompt by remember { mutableStateOf(false) }
    var isSendingTrial by remember { mutableStateOf(false) }
    var trialReply by remember { mutableStateOf<String?>(null) }

    var statDataJson by remember { mutableStateOf("""{"角色":{"好感度":60,"心情":"平静"}}""") }
    var ejsTemplate by remember {
        mutableStateOf("""当前好感度：<%= getvar('stat_data.角色.好感度') %> <% if (getvar('stat_data.角色.好感度') >= 70) { %>[亲近]<% } %>""")
    }
    var mvuUpdateText by remember {
        mutableStateOf("""<update>[{"op":"replace","path":"/角色/好感度","value":75}]</update>""")
    }
    var sandboxOutput by remember { mutableStateOf("点击下方按钮在 QuickJS 沙箱执行（仅手动触发）") }

    var statusHtml by remember {
        mutableStateOf(
            """
            <div style="font-family:sans-serif;padding:12px;border-radius:10px;background:#f4f6f8;border:1px solid #d0d7de;">
              <div style="font-weight:bold;color:#1f2328;margin-bottom:6px;">清风状态栏预览</div>
              <div style="font-size:13px;color:#57606a;">好感度：60 / 100 · 心情：平静</div>
            </div>
            """.trimIndent(),
        )
    }
    var renderedWebHtml by remember { mutableStateOf<String?>(null) }

    val scope = rememberCoroutineScope()

    val assembled = remember(card, activePreset, userInput, userName) {
        val history = buildList {
            if (card.firstMes.isNotBlank()) add(ChatMessage("assistant", card.firstMes))
            if (userInput.isNotBlank()) add(ChatMessage("user", userInput))
        }
        PromptAssemblyEngine.assemble(
            card = card,
            preset = activePreset,
            chatHistory = history,
            userName = userName,
        )
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Card(modifier = Modifier.fillMaxWidth()) {
            Text(
                text = "注意：此处为本地 QuickJS 近似模拟（非真实酒馆验收），导入卡脚本绝不会自动执行。",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.error,
                modifier = Modifier.padding(12.dp),
            )
        }

        Text("1. 高保真试聊与世界书激活模拟", style = MaterialTheme.typography.titleSmall)
        Text(
            text = if (activePreset != null) {
                "当前挂载预设：${activePreset.fileName}（temp=${activePreset.temperature}, maxTokens=${activePreset.maxTokens}）"
            } else {
                "未挂载预设（按基础结构组装；可在首页「预设」导入酒馆预设）"
            },
            style = MaterialTheme.typography.labelMedium,
        )

        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedTextField(
                value = userName,
                onValueChange = { userName = it },
                label = { Text("{{user}}") },
                singleLine = true,
                modifier = Modifier.weight(0.35f),
            )
            OutlinedTextField(
                value = userInput,
                onValueChange = { userInput = it },
                label = { Text("模拟用户发言（触发世界书）") },
                modifier = Modifier.weight(0.65f),
            )
        }

        Card(modifier = Modifier.fillMaxWidth()) {
            Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(
                    text = "激活世界书 (${assembled.activatedWorldbook.size} 条) · 组装后预计 ${assembled.estimatedTotalTokens} tokens（估算值）",
                    style = MaterialTheme.typography.labelLarge,
                )
                assembled.activatedWorldbook.forEach { hit ->
                    Text(
                        text = "• [${hit.entry.comment.ifBlank { "#${hit.entry.id}" }}] ${hit.reason}",
                        style = MaterialTheme.typography.bodySmall,
                    )
                }
                OutlinedButton(onClick = { showFullPrompt = !showFullPrompt }) {
                    Text(if (showFullPrompt) "收起组装 Prompt (${assembled.messages.size} 条)" else "展开查看组装 Prompt (${assembled.messages.size} 条)")
                }
                if (showFullPrompt) {
                    assembled.messages.forEachIndexed { idx, msg ->
                        Text(
                            text = "#${idx + 1} [${msg.role}] ${msg.content.take(260)}",
                            style = MaterialTheme.typography.bodySmall,
                        )
                    }
                }
            }
        }

        if (onSendTrialMessages != null) {
            Button(
                enabled = !isSendingTrial,
                onClick = {
                    isSendingTrial = true
                    scope.launch {
                        val res = onSendTrialMessages(assembled.messages, activePreset)
                        isSendingTrial = false
                        trialReply = res.fold(
                            onSuccess = { it.content },
                            onFailure = { "试聊请求失败：${it.message}" },
                        )
                    }
                },
                modifier = Modifier.fillMaxWidth(),
            ) {
                Text(if (isSendingTrial) "试聊请求中..." else "按预设组装发送单次试聊")
            }
            trialReply?.let { reply ->
                Card(modifier = Modifier.fillMaxWidth()) {
                    Text(
                        text = reply,
                        style = MaterialTheme.typography.bodySmall,
                        modifier = Modifier.padding(12.dp),
                    )
                }
            }
        }

        Text("2. QuickJS EJS / MVU 变量链路沙箱", style = MaterialTheme.typography.titleSmall)
        OutlinedTextField(
            value = statDataJson,
            onValueChange = { statDataJson = it },
            label = { Text("stat_data JSON") },
            minLines = 2,
            modifier = Modifier.fillMaxWidth(),
        )
        OutlinedTextField(
            value = ejsTemplate,
            onValueChange = { ejsTemplate = it },
            label = { Text("EJS 模板 (<% %>)") },
            minLines = 2,
            modifier = Modifier.fillMaxWidth(),
        )
        OutlinedTextField(
            value = mvuUpdateText,
            onValueChange = { mvuUpdateText = it },
            label = { Text("模拟 AI <update> JSON Patch") },
            minLines = 2,
            modifier = Modifier.fillMaxWidth(),
        )
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedButton(
                onClick = {
                    scope.launch {
                        sandboxOutput = runCatching {
                            "EJS 渲染结果：\n" + MvuAndEjsSimulator.renderEjs(ejsTemplate, statDataJson)
                        }.getOrElse { "EJS 执行失败：${it.message}" }
                    }
                },
                modifier = Modifier.weight(1f),
            ) {
                Text("渲染 EJS")
            }
            Button(
                onClick = {
                    scope.launch {
                        runCatching {
                            MvuAndEjsSimulator.applyMvuUpdate(statDataJson, mvuUpdateText)
                        }.onSuccess { res ->
                            statDataJson = res.updatedStatDataJson
                            sandboxOutput = res.notes
                        }.onFailure { err ->
                            sandboxOutput = "MVU 更新失败：${err.message}"
                        }
                    }
                },
                modifier = Modifier.weight(1f),
            ) {
                Text("应用 <update>")
            }
        }
        Card(modifier = Modifier.fillMaxWidth()) {
            Text(
                text = sandboxOutput,
                style = MaterialTheme.typography.bodySmall,
                modifier = Modifier.padding(12.dp),
            )
        }

        Text("3. 前端状态栏 HTML 预览（隔离断网 WebView）", style = MaterialTheme.typography.titleSmall)
        Text(
            text = "断网、禁 JS、禁文件访问隔离渲染；仅在点击下方按钮后手动预览，绝不自动执行导入卡前端脚本。",
            style = MaterialTheme.typography.labelSmall,
        )
        OutlinedTextField(
            value = statusHtml,
            onValueChange = { statusHtml = it },
            label = { Text("状态栏 HTML / 内联 CSS") },
            minLines = 3,
            modifier = Modifier.fillMaxWidth(),
        )
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedButton(
                onClick = { renderedWebHtml = null },
                modifier = Modifier.weight(1f),
            ) {
                Text("清空预览")
            }
            Button(
                onClick = { renderedWebHtml = statusHtml },
                modifier = Modifier.weight(1f),
            ) {
                Text("在隔离 WebView 渲染")
            }
        }
        renderedWebHtml?.let { html ->
            Card(modifier = Modifier.fillMaxWidth()) {
                AndroidView(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(180.dp),
                    factory = { ctx ->
                        WebView(ctx).apply {
                            settings.javaScriptEnabled = false
                            settings.allowFileAccess = false
                            settings.allowContentAccess = false
                            settings.blockNetworkLoads = true
                            loadDataWithBaseURL(null, html, "text/html", "utf-8", null)
                        }
                    },
                    update = { webView ->
                        webView.loadDataWithBaseURL(null, html, "text/html", "utf-8", null)
                    },
                )
            }
        }
    }
}
