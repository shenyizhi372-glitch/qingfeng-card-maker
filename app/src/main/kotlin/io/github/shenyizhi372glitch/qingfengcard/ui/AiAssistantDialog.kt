package io.github.shenyizhi372glitch.qingfengcard.ui

import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.unit.dp
import io.github.shenyizhi372glitch.qingfengcard.kernel.ai.AiFeatureType
import io.github.shenyizhi372glitch.qingfengcard.kernel.ai.AiPromptAssembler
import io.github.shenyizhi372glitch.qingfengcard.kernel.ai.AiSettingsState
import io.github.shenyizhi372glitch.qingfengcard.kernel.ai.ParsedAiResponse
import io.github.shenyizhi372glitch.qingfengcard.kernel.model.CardDocument
import io.github.shenyizhi372glitch.qingfengcard.kernel.preset.ChatCompletionPreset
import io.github.shenyizhi372glitch.qingfengcard.kernel.style.StyleProfile
import kotlinx.coroutines.launch

@Composable
fun AiAssistantDialog(
    card: CardDocument,
    selectedStyle: StyleProfile,
    activePreset: ChatCompletionPreset?,
    settings: AiSettingsState,
    onExecuteSingleShot: suspend (AiFeatureType, String) -> Result<ParsedAiResponse>,
    onApplyToFirstMes: (String) -> Unit,
    onApplyToDescription: (String) -> Unit,
    onDismiss: () -> Unit,
) {
    var selectedFeature by remember { mutableStateOf(AiFeatureType.POLISH_TEXT) }
    var userInput by remember {
        mutableStateOf(
            if (card.firstMes.isNotBlank()) card.firstMes else "",
        )
    }
    var isRunning by remember { mutableStateOf(false) }
    var errorMessage by remember { mutableStateOf<String?>(null) }
    var response by remember { mutableStateOf<ParsedAiResponse?>(null) }
    var showReasoning by remember { mutableStateOf(false) }

    val scope = rememberCoroutineScope()
    val clipboard = LocalClipboardManager.current

    val previewRequest = remember(selectedFeature, card, selectedStyle, userInput, activePreset) {
        AiPromptAssembler.assemble(
            feature = selectedFeature,
            card = card,
            style = selectedStyle,
            userInput = userInput,
            preset = activePreset,
        )
    }
    val activeRoute = settings.routeFor(selectedFeature)
    val activeProviderName = settings.providerById(activeRoute.providerId)?.name ?: activeRoute.providerId

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("AI 辅助（单次输出 · 无自动重试）") },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    AiFeatureType.entries.forEach { feature ->
                        FilterChip(
                            selected = feature == selectedFeature,
                            onClick = {
                                selectedFeature = feature
                                if (feature == AiFeatureType.POLISH_TEXT && userInput.isBlank()) {
                                    userInput = card.firstMes
                                }
                            },
                            label = { Text(feature.displayName) },
                        )
                    }
                }

                Text(
                    text = "路由：$activeProviderName / ${activeRoute.model}" +
                        (previewRequest.appliedStyleName?.let { " · 文风：$it" } ?: "") +
                        (activePreset?.let { " · 预设：${it.fileName}" } ?: ""),
                    style = MaterialTheme.typography.labelMedium,
                )
                Text(
                    text = "加载 Skill：${previewRequest.loadedSkillSources.joinToString(" + ")}",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.primary,
                )
                Text(
                    text = "预计输入 Token：约 ${previewRequest.estimatedInputTokens}（估算值）",
                    style = MaterialTheme.typography.labelSmall,
                )

                OutlinedTextField(
                    value = userInput,
                    onValueChange = { userInput = it },
                    label = { Text("待处理文本 / 补充指令") },
                    minLines = 3,
                    maxLines = 6,
                    modifier = Modifier.fillMaxWidth(),
                )

                Button(
                    enabled = !isRunning,
                    onClick = {
                        isRunning = true
                        errorMessage = null
                        scope.launch {
                            val result = onExecuteSingleShot(selectedFeature, userInput)
                            isRunning = false
                            result
                                .onSuccess { response = it }
                                .onFailure { errorMessage = it.message ?: "请求失败" }
                        }
                    },
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Text(if (isRunning) "请求中（单次调用）..." else "发送单次请求")
                }

                errorMessage?.let { err ->
                    Card(modifier = Modifier.fillMaxWidth()) {
                        Text(
                            text = err,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.error,
                            modifier = Modifier.padding(10.dp),
                        )
                    }
                }

                response?.let { res ->
                    val reasoning = res.reasoningContent
                    if (!reasoning.isNullOrBlank()) {
                        OutlinedButton(
                            onClick = { showReasoning = !showReasoning },
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Text(if (showReasoning) "收起思考过程 (reasoning_content)" else "展开思考过程 (reasoning_content)")
                        }
                        if (showReasoning) {
                            Card(modifier = Modifier.fillMaxWidth()) {
                                Text(
                                    text = reasoning,
                                    style = MaterialTheme.typography.bodySmall,
                                    modifier = Modifier.padding(10.dp),
                                )
                            }
                        }
                    }

                    Card(modifier = Modifier.fillMaxWidth()) {
                        Column(modifier = Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            if (res.isRawFallback) {
                                Text(
                                    text = "结构化解析未通过，已完整保留原文供手动微调（未重复扣费）：",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.error,
                                )
                            }
                            Text(text = res.content, style = MaterialTheme.typography.bodySmall)
                            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                OutlinedButton(onClick = {
                                    clipboard.setText(AnnotatedString(res.content))
                                }) {
                                    Text("复制")
                                }
                                OutlinedButton(onClick = {
                                    onApplyToFirstMes(res.content)
                                    onDismiss()
                                }) {
                                    Text("填入开场白")
                                }
                                OutlinedButton(onClick = {
                                    onApplyToDescription(res.content)
                                    onDismiss()
                                }) {
                                    Text("填入描述")
                                }
                            }
                        }
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) { Text("关闭") }
        },
    )
}
