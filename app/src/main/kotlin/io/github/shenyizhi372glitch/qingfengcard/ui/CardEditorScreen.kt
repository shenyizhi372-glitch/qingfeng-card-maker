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
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.PrimaryScrollableTabRow
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Switch
import androidx.compose.material3.Tab
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import io.github.shenyizhi372glitch.qingfengcard.kernel.inspect.RuntimeDependencyScanner
import io.github.shenyizhi372glitch.qingfengcard.kernel.model.CardDocument
import io.github.shenyizhi372glitch.qingfengcard.kernel.model.WorldbookEntry
import io.github.shenyizhi372glitch.qingfengcard.kernel.preview.MacroPreviewRenderer
import kotlinx.coroutines.delay

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun CardEditorScreen(
    initialCard: CardDocument,
    initialSnapshotCount: Int,
    exportStatusMessage: String?,
    onAutoSaveDraft: (CardDocument) -> Unit,
    onSaveSnapshot: (CardDocument) -> Int,
    onRestoreSnapshot: () -> CardDocument?,
    onExportPng: (String) -> Unit,
    onExportJson: (String) -> Unit,
    onBack: () -> Unit,
) {
    var card by remember { mutableStateOf(initialCard) }
    var selectedTab by remember { mutableIntStateOf(0) }
    var draftStateLabel by remember { mutableStateOf("已同步") }
    var snapshotCount by remember { mutableIntStateOf(initialSnapshotCount) }
    var showExportDialog by remember { mutableStateOf(false) }
    var editingEntry by remember { mutableStateOf<WorldbookEntry?>(null) }
    var isNewEntry by remember { mutableStateOf(false) }
    var previewUserName by remember { mutableStateOf("User") }

    val tabs = listOf("基础", "开场白", "世界书", "高级", "预览")

    // Debounced auto-save draft to disk so background kills never lose edits.
    LaunchedEffect(card) {
        draftStateLabel = "保存中..."
        delay(350)
        onAutoSaveDraft(card)
        draftStateLabel = "草稿已自动保存"
    }

    val dependencyReport = remember(card) { RuntimeDependencyScanner.scan(card) }

    Scaffold(
        topBar = {
            TopAppBar(
                title = {
                    Column {
                        Text(
                            text = card.name.ifBlank { "未命名角色卡" },
                            style = MaterialTheme.typography.titleMedium,
                        )
                        Text(
                            text = "$draftStateLabel · 快照 $snapshotCount",
                            style = MaterialTheme.typography.labelSmall,
                        )
                    }
                },
                navigationIcon = {
                    TextButton(onClick = {
                        onAutoSaveDraft(card)
                        onBack()
                    }) {
                        Text("返回")
                    }
                },
                actions = {
                    TextButton(onClick = {
                        snapshotCount = onSaveSnapshot(card)
                        draftStateLabel = "已保存快照"
                    }) {
                        Text("快照")
                    }
                    if (snapshotCount > 0) {
                        TextButton(onClick = {
                            val restored = onRestoreSnapshot()
                            if (restored != null) {
                                card = restored
                                snapshotCount = (snapshotCount - 1).coerceAtLeast(0)
                                draftStateLabel = "已回滚到上个快照"
                            }
                        }) {
                            Text("回滚")
                        }
                    }
                    TextButton(onClick = {
                        onAutoSaveDraft(card)
                        showExportDialog = true
                    }) {
                        Text("导出")
                    }
                },
            )
        },
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding),
        ) {
            PrimaryScrollableTabRow(selectedTabIndex = selectedTab) {
                tabs.forEachIndexed { index, title ->
                    Tab(
                        selected = selectedTab == index,
                        onClick = { selectedTab = index },
                        text = { Text(title) },
                    )
                }
            }

            if (!exportStatusMessage.isNullOrBlank()) {
                Card(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 8.dp),
                ) {
                    Text(
                        text = exportStatusMessage,
                        style = MaterialTheme.typography.bodySmall,
                        modifier = Modifier.padding(12.dp),
                    )
                }
            }

            when (selectedTab) {
                0 -> BasicInfoTab(card = card, onChange = { card = it })
                1 -> GreetingsTab(card = card, onChange = { card = it })
                2 -> WorldbookTab(
                    entries = card.readWorldbookEntries(),
                    onAddClick = {
                        val nextId = (card.readWorldbookEntries().maxOfOrNull { it.id } ?: 0) + 1
                        editingEntry = WorldbookEntry(
                            id = nextId,
                            keys = emptyList(),
                            content = "",
                            comment = "",
                        )
                        isNewEntry = true
                    },
                    onEditClick = { entry ->
                        editingEntry = entry
                        isNewEntry = false
                    },
                    onDeleteClick = { entry ->
                        val updated = card.readWorldbookEntries().filterNot { it.id == entry.id }
                        card = card.withWorldbookEntries(updated)
                    },
                )
                3 -> AdvancedTab(card = card, dependencyLines = dependencyReport.summaryLines, onChange = { card = it })
                4 -> PreviewTab(
                    card = card,
                    userName = previewUserName,
                    onUserNameChange = { previewUserName = it },
                )
            }
        }
    }

    editingEntry?.let { entry ->
        WorldbookEntryDialog(
            entry = entry,
            isNew = isNewEntry,
            onDismiss = { editingEntry = null },
            onConfirm = { saved ->
                val current = card.readWorldbookEntries().toMutableList()
                val idx = current.indexOfFirst { it.id == saved.id }
                if (idx >= 0) current[idx] = saved else current.add(saved)
                card = card.withWorldbookEntries(current)
                editingEntry = null
            },
        )
    }

    if (showExportDialog) {
        val baseFileName = card.name.ifBlank { "character_card" }.replace(Regex("""[\\/:*?"<>|]"""), "_")
        AlertDialog(
            onDismissRequest = { showExportDialog = false },
            title = { Text("导出角色卡") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        text = "运行时依赖台账：",
                        style = MaterialTheme.typography.titleSmall,
                    )
                    dependencyReport.summaryLines.forEach { line ->
                        Text("• $line", style = MaterialTheme.typography.bodySmall)
                    }
                    Spacer(modifier = Modifier.height(4.dp))
                    Text(
                        text = "防丢元数据提醒：请以「文件 / 原图」方式传输 PNG，切勿通过微信/QQ 直接发压缩图，否则 tEXt 元数据会被剥离。",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.error,
                    )
                }
            },
            confirmButton = {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedButton(onClick = {
                        showExportDialog = false
                        onExportJson("$baseFileName.json")
                    }) {
                        Text("导出 JSON")
                    }
                    Button(onClick = {
                        showExportDialog = false
                        onExportPng("$baseFileName.png")
                    }) {
                        Text("导出 PNG")
                    }
                }
            },
            dismissButton = {
                TextButton(onClick = { showExportDialog = false }) {
                    Text("取消")
                }
            },
        )
    }
}

@Composable
private fun BasicInfoTab(
    card: CardDocument,
    onChange: (CardDocument) -> Unit,
) {
    val tagsText = remember(card.tags) { card.tags.joinToString(", ") }
    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        OutlinedTextField(
            value = card.name,
            onValueChange = { onChange(card.withName(it)) },
            label = { Text("角色名称 (name)") },
            singleLine = true,
            modifier = Modifier.fillMaxWidth(),
        )
        OutlinedTextField(
            value = card.description,
            onValueChange = { onChange(card.withDescription(it)) },
            label = { Text("角色描述 (description)") },
            minLines = 4,
            modifier = Modifier.fillMaxWidth(),
        )
        OutlinedTextField(
            value = card.personality,
            onValueChange = { onChange(card.withPersonality(it)) },
            label = { Text("性格摘要 (personality)") },
            minLines = 3,
            modifier = Modifier.fillMaxWidth(),
        )
        OutlinedTextField(
            value = card.scenario,
            onValueChange = { onChange(card.withScenario(it)) },
            label = { Text("场景设定 (scenario)") },
            minLines = 3,
            modifier = Modifier.fillMaxWidth(),
        )
        OutlinedTextField(
            value = tagsText,
            onValueChange = { raw ->
                val list = raw.split(",", "，").map { it.trim() }.filter { it.isNotEmpty() }
                onChange(card.withTags(list))
            },
            label = { Text("标签（逗号分隔）") },
            singleLine = true,
            modifier = Modifier.fillMaxWidth(),
        )
        OutlinedTextField(
            value = card.creatorNotes,
            onValueChange = { onChange(card.withCreatorNotes(it)) },
            label = { Text("作者备注 (creator_notes)") },
            minLines = 3,
            modifier = Modifier.fillMaxWidth(),
        )
    }
}

@Composable
private fun GreetingsTab(
    card: CardDocument,
    onChange: (CardDocument) -> Unit,
) {
    val alternates = card.alternateGreetings
    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        OutlinedTextField(
            value = card.firstMes,
            onValueChange = { onChange(card.withFirstMes(it)) },
            label = { Text("主开场白 (first_mes)") },
            minLines = 6,
            modifier = Modifier.fillMaxWidth(),
        )

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = "备选开场白 (${alternates.size})",
                style = MaterialTheme.typography.titleSmall,
            )
            OutlinedButton(onClick = {
                onChange(card.withAlternateGreetings(alternates + ""))
            }) {
                Text("新增备选")
            }
        }

        alternates.forEachIndexed { index, text ->
            Card(modifier = Modifier.fillMaxWidth()) {
                Column(modifier = Modifier.padding(12.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text("备选 #${index + 1}", style = MaterialTheme.typography.labelLarge)
                        TextButton(onClick = {
                            val updated = alternates.toMutableList().apply { removeAt(index) }
                            onChange(card.withAlternateGreetings(updated))
                        }) {
                            Text("删除")
                        }
                    }
                    OutlinedTextField(
                        value = text,
                        onValueChange = { newText ->
                            val updated = alternates.toMutableList().apply { set(index, newText) }
                            onChange(card.withAlternateGreetings(updated))
                        },
                        minLines = 3,
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
            }
        }
    }
}

@Composable
private fun WorldbookTab(
    entries: List<WorldbookEntry>,
    onAddClick: () -> Unit,
    onEditClick: (WorldbookEntry) -> Unit,
    onDeleteClick: (WorldbookEntry) -> Unit,
) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text("世界书条目 (${entries.size})", style = MaterialTheme.typography.titleSmall)
            Button(onClick = onAddClick) {
                Text("新增条目")
            }
        }

        if (entries.isEmpty()) {
            Card(modifier = Modifier.fillMaxWidth()) {
                Text(
                    text = "暂无世界书条目，点击右上角「新增条目」添加设定。",
                    style = MaterialTheme.typography.bodyMedium,
                    modifier = Modifier.padding(16.dp),
                )
            }
        } else {
            entries.forEach { entry ->
                Card(modifier = Modifier.fillMaxWidth()) {
                    Column(modifier = Modifier.padding(12.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            val badge = if (entry.constant) "蓝灯常驻" else "绿灯关键词"
                            val stateText = if (entry.enabled) "启用" else "禁用"
                            Text(
                                text = "${entry.comment.ifBlank { "条目 #${entry.id}" }} · $badge · $stateText",
                                style = MaterialTheme.typography.titleSmall,
                                modifier = Modifier.weight(1f),
                            )
                            TextButton(onClick = { onEditClick(entry) }) { Text("编辑") }
                            TextButton(onClick = { onDeleteClick(entry) }) { Text("删除") }
                        }
                        if (entry.keys.isNotEmpty()) {
                            Text(
                                text = "关键词：${entry.keys.joinToString(", ")}",
                                style = MaterialTheme.typography.labelMedium,
                            )
                        }
                        Spacer(modifier = Modifier.height(4.dp))
                        Text(
                            text = entry.content.take(160) + if (entry.content.length > 160) "..." else "",
                            style = MaterialTheme.typography.bodySmall,
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun AdvancedTab(
    card: CardDocument,
    dependencyLines: List<String>,
    onChange: (CardDocument) -> Unit,
) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        OutlinedTextField(
            value = card.systemPrompt,
            onValueChange = { onChange(card.withSystemPrompt(it)) },
            label = { Text("系统提示词覆盖 (system_prompt)") },
            minLines = 4,
            modifier = Modifier.fillMaxWidth(),
        )
        OutlinedTextField(
            value = card.postHistoryInstructions,
            onValueChange = { onChange(card.withPostHistoryInstructions(it)) },
            label = { Text("历史后指令 (post_history_instructions)") },
            minLines = 4,
            modifier = Modifier.fillMaxWidth(),
        )
        Card(modifier = Modifier.fillMaxWidth()) {
            Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text("运行时依赖台账", style = MaterialTheme.typography.titleSmall)
                dependencyLines.forEach { line ->
                    Text("• $line", style = MaterialTheme.typography.bodySmall)
                }
            }
        }
    }
}

@Composable
private fun PreviewTab(
    card: CardDocument,
    userName: String,
    onUserNameChange: (String) -> Unit,
) {
    val charName = card.name.ifBlank { "Character" }
    val renderedFirstMes = remember(card.firstMes, charName, userName) {
        MacroPreviewRenderer.render(card.firstMes, charName = charName, userName = userName)
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        OutlinedTextField(
            value = userName,
            onValueChange = onUserNameChange,
            label = { Text("预览 {{user}} 名称") },
            singleLine = true,
            modifier = Modifier.fillMaxWidth(),
        )
        Card(modifier = Modifier.fillMaxWidth()) {
            Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("开场白宏替换预览", style = MaterialTheme.typography.titleSmall)
                Text(
                    text = renderedFirstMes.ifBlank { "（主开场白为空）" },
                    style = MaterialTheme.typography.bodyMedium,
                )
                Text(
                    text = "字数统计：${renderedFirstMes.length} 字符",
                    style = MaterialTheme.typography.labelSmall,
                )
            }
        }
    }
}

@Composable
private fun WorldbookEntryDialog(
    entry: WorldbookEntry,
    isNew: Boolean,
    onDismiss: () -> Unit,
    onConfirm: (WorldbookEntry) -> Unit,
) {
    var comment by remember { mutableStateOf(entry.comment) }
    var keysText by remember { mutableStateOf(entry.keys.joinToString(", ")) }
    var content by remember { mutableStateOf(entry.content) }
    var constant by remember { mutableStateOf(entry.constant) }
    var enabled by remember { mutableStateOf(entry.enabled) }
    var orderText by remember { mutableStateOf(entry.insertionOrder.toString()) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(if (isNew) "新增世界书条目" else "编辑世界书条目") },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                OutlinedTextField(
                    value = comment,
                    onValueChange = { comment = it },
                    label = { Text("条目备注 / 标题") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
                OutlinedTextField(
                    value = keysText,
                    onValueChange = { keysText = it },
                    label = { Text("关键词（逗号分隔）") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
                OutlinedTextField(
                    value = orderText,
                    onValueChange = { orderText = it.filter { c -> c.isDigit() } },
                    label = { Text("插入顺序 (insertion_order)") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text("蓝灯常驻 (constant)")
                    Switch(checked = constant, onCheckedChange = { constant = it })
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text("启用条目")
                    Switch(checked = enabled, onCheckedChange = { enabled = it })
                }
                OutlinedTextField(
                    value = content,
                    onValueChange = { content = it },
                    label = { Text("条目正文") },
                    minLines = 5,
                    modifier = Modifier.fillMaxWidth(),
                )
            }
        },
        confirmButton = {
            Button(onClick = {
                val parsedKeys = keysText.split(",", "，").map { it.trim() }.filter { it.isNotEmpty() }
                val parsedOrder = orderText.toIntOrNull() ?: 100
                onConfirm(
                    entry.copy(
                        comment = comment.trim(),
                        keys = parsedKeys,
                        content = content,
                        constant = constant,
                        enabled = enabled,
                        insertionOrder = parsedOrder,
                    ),
                )
            }) {
                Text("保存")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("取消")
            }
        },
    )
}
