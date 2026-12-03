package io.github.shenyizhi372glitch.qingfengcard.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import io.github.shenyizhi372glitch.qingfengcard.kernel.preset.ChatCompletionPreset
import io.github.shenyizhi372glitch.qingfengcard.kernel.preset.ChatCompletionPresetParser

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PresetLibraryScreen(
    presets: List<ChatCompletionPreset>,
    activePresetId: String?,
    statusMessage: String?,
    onImportPresetClick: () -> Unit,
    onSelectActivePreset: (String?) -> Unit,
    onDeletePreset: (String) -> Unit,
    onBack: () -> Unit,
) {
    var inspectingPreset by remember { mutableStateOf<ChatCompletionPreset?>(null) }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("对话补全预设（只读消费）") },
                navigationIcon = {
                    TextButton(onClick = onBack) { Text("返回") }
                },
            )
        },
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .verticalScroll(rememberScrollState())
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Button(
                    onClick = onImportPresetClick,
                    modifier = Modifier.weight(1f),
                ) {
                    Text("导入酒馆预设 JSON")
                }
                if (activePresetId != null) {
                    OutlinedButton(onClick = { onSelectActivePreset(null) }) {
                        Text("取消挂载")
                    }
                }
            }

            if (!statusMessage.isNullOrBlank()) {
                Card(modifier = Modifier.fillMaxWidth()) {
                    Text(
                        text = statusMessage,
                        style = MaterialTheme.typography.bodySmall,
                        modifier = Modifier.padding(12.dp),
                    )
                }
            }

            if (presets.isEmpty()) {
                Card(modifier = Modifier.fillMaxWidth()) {
                    Column(modifier = Modifier.padding(16.dp)) {
                        Text("还没有导入任何预设", style = MaterialTheme.typography.titleMedium)
                        Spacer(modifier = Modifier.height(6.dp))
                        Text(
                            text = "可导入酒馆 OpenAI Settings 导出的对话补全预设 JSON，用于「预设感知审计」与「高保真试聊组装」。App 只消费、不修改预设。",
                            style = MaterialTheme.typography.bodySmall,
                        )
                    }
                }
            } else {
                presets.forEach { preset ->
                    val isActive = preset.id == activePresetId
                    val enabledList = preset.orderedEnabledPrompts()
                    Card(modifier = Modifier.fillMaxWidth()) {
                        Column(modifier = Modifier.padding(14.dp)) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Text(
                                    text = if (isActive) "★ ${preset.fileName}（当前挂载）" else preset.fileName,
                                    style = MaterialTheme.typography.titleSmall,
                                    modifier = Modifier.weight(1f),
                                )
                                TextButton(onClick = { inspectingPreset = preset }) {
                                    Text("查看")
                                }
                                TextButton(onClick = { onDeletePreset(preset.id) }) {
                                    Text("删除")
                                }
                            }
                            Text(
                                text = "总条目：${preset.prompts.size} · 启用：${enabledList.size} · temp=${preset.temperature} · maxTokens=${preset.maxTokens}",
                                style = MaterialTheme.typography.bodySmall,
                            )
                            Spacer(modifier = Modifier.height(6.dp))
                            if (!isActive) {
                                OutlinedButton(onClick = { onSelectActivePreset(preset.id) }) {
                                    Text("设为当前激活预设")
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    inspectingPreset?.let { preset ->
        AlertDialog(
            onDismissRequest = { inspectingPreset = null },
            title = { Text("预设快照：${preset.fileName}") },
            text = {
                Column(modifier = Modifier.verticalScroll(rememberScrollState())) {
                    Text(
                        text = ChatCompletionPresetParser.buildAuditSummary(preset),
                        style = MaterialTheme.typography.bodySmall,
                    )
                }
            },
            confirmButton = {
                Button(onClick = { inspectingPreset = null }) { Text("关闭") }
            },
        )
    }
}
