package io.github.shenyizhi372glitch.qingfengcard.ui

import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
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
import androidx.compose.material3.FilterChip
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
import io.github.shenyizhi372glitch.qingfengcard.kernel.ai.AiFeatureType
import io.github.shenyizhi372glitch.qingfengcard.kernel.ai.AiSettingsState
import io.github.shenyizhi372glitch.qingfengcard.kernel.ai.ChatMessage
import io.github.shenyizhi372glitch.qingfengcard.kernel.ai.ParsedAiResponse
import io.github.shenyizhi372glitch.qingfengcard.kernel.inspect.RuntimeDependencyScanner
import io.github.shenyizhi372glitch.qingfengcard.kernel.lint.LintIssue
import io.github.shenyizhi372glitch.qingfengcard.kernel.lint.MechanicalLintEngine
import io.github.shenyizhi372glitch.qingfengcard.kernel.model.CardDocument
import io.github.shenyizhi372glitch.qingfengcard.kernel.model.RegexScript
import io.github.shenyizhi372glitch.qingfengcard.kernel.model.WorldbookEntry
import io.github.shenyizhi372glitch.qingfengcard.kernel.preset.ChatCompletionPreset
import io.github.shenyizhi372glitch.qingfengcard.kernel.preview.MacroPreviewRenderer
import io.github.shenyizhi372glitch.qingfengcard.kernel.security.CardSecurityAuditor
import io.github.shenyizhi372glitch.qingfengcard.kernel.security.SecuritySeverity
import io.github.shenyizhi372glitch.qingfengcard.kernel.style.StylePackCatalog
import io.github.shenyizhi372glitch.qingfengcard.kernel.style.StyleProfile
import io.github.shenyizhi372glitch.qingfengcard.kernel.template.EntryTemplateCatalog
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
    onExportZip: (String) -> Unit,
    activePreset: ChatCompletionPreset? = null,
    aiSettings: AiSettingsState? = null,
    onExecuteAiSingleShot: (suspend (AiFeatureType, StyleProfile, String) -> Result<ParsedAiResponse>)? = null,
    onSendTrialMessages: (suspend (List<ChatMessage>, ChatCompletionPreset?) -> Result<ParsedAiResponse>)? = null,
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

    var selectedStyle by remember { mutableStateOf(StylePackCatalog.defaultProfile()) }
    var showStyleDetailDialog by remember { mutableStateOf(false) }
    var lintIssues by remember { mutableStateOf<List<LintIssue>>(emptyList()) }
    var showRegexPairWizard by remember { mutableStateOf(false) }
    var showAiDialog by remember { mutableStateOf(false) }

    val tabs = listOf("基础", "开场白", "世界书", "高级", "预览", "试聊/沙箱")

    // Debounced auto-save draft to disk so background kills never lose edits.
    LaunchedEffect(card) {
        draftStateLabel = "保存中..."
        delay(350)
        onAutoSaveDraft(card)
        draftStateLabel = "草稿已自动保存"
    }

    // Debounced offline mechanical lint on opening & description text.
    LaunchedEffect(card.firstMes, card.description, selectedStyle) {
        delay(350)
        val combined = buildString {
            if (card.firstMes.isNotBlank()) appendLine(card.firstMes)
            if (card.description.isNotBlank()) appendLine(card.description)
        }
        lintIssues = MechanicalLintEngine.lint(combined, selectedStyle)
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
                    if (aiSettings != null && onExecuteAiSingleShot != null) {
                        TextButton(onClick = { showAiDialog = true }) {
                            Text("AI")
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

            // Style selector + offline lint status bar (visible on Basic and Greetings tabs)
            if (selectedTab == 0 || selectedTab == 1) {
                StyleAndLintBar(
                    selectedStyle = selectedStyle,
                    lintIssues = lintIssues,
                    onSelectStyle = { selectedStyle = it },
                    onShowStyleDetail = { showStyleDetailDialog = true },
                )
            }

            if (!exportStatusMessage.isNullOrBlank()) {
                Card(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 6.dp),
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
                3 -> AdvancedTab(
                    card = card,
                    dependencyLines = dependencyReport.summaryLines,
                    onChange = { card = it },
                    onOpenRegexWizard = { showRegexPairWizard = true },
                    onToggleRegex = { scriptId ->
                        val updated = card.readRegexScripts().map { s ->
                            if (s.id == scriptId) s.copy(disabled = !s.disabled) else s
                        }
                        card = card.withRegexScripts(updated)
                    },
                    onDeleteRegex = { scriptId ->
                        val updated = card.readRegexScripts().filterNot { it.id == scriptId }
                        card = card.withRegexScripts(updated)
                    },
                )
                4 -> PreviewTab(
                    card = card,
                    userName = previewUserName,
                    onUserNameChange = { previewUserName = it },
                )
                5 -> SandboxTrialTab(
                    card = card,
                    activePreset = activePreset,
                    onSendTrialMessages = onSendTrialMessages,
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

    if (showStyleDetailDialog) {
        StyleDetailDialog(
            profile = selectedStyle,
            lintIssues = lintIssues,
            onDismiss = { showStyleDetailDialog = false },
        )
    }

    if (showRegexPairWizard) {
        RegexPairWizardDialog(
            onDismiss = { showRegexPairWizard = false },
            onConfirm = { newPair ->
                val updated = card.readRegexScripts() + newPair
                card = card.withRegexScripts(updated)
                showRegexPairWizard = false
            },
        )
    }

    if (showAiDialog && aiSettings != null && onExecuteAiSingleShot != null) {
        AiAssistantDialog(
            card = card,
            selectedStyle = selectedStyle,
            activePreset = activePreset,
            settings = aiSettings,
            onExecuteSingleShot = { feature, input ->
                onExecuteAiSingleShot(feature, selectedStyle, input)
            },
            onApplyToFirstMes = { text -> card = card.withFirstMes(text) },
            onApplyToDescription = { text -> card = card.withDescription(text) },
            onDismiss = { showAiDialog = false },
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
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedButton(onClick = {
                            showExportDialog = false
                            onExportJson("$baseFileName.json")
                        }) {
                            Text("导出 JSON")
                        }
                        OutlinedButton(onClick = {
                            showExportDialog = false
                            onExportZip("$baseFileName.zip")
                        }) {
                            Text("导出 ZIP")
                        }
                        Button(onClick = {
                            showExportDialog = false
                            onExportPng("$baseFileName.png")
                        }) {
                            Text("导出 PNG")
                        }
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
private fun StyleAndLintBar(
    selectedStyle: StyleProfile,
    lintIssues: List<LintIssue>,
    onSelectStyle: (StyleProfile) -> Unit,
    onShowStyleDetail: () -> Unit,
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 6.dp),
        verticalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            StylePackCatalog.builtInProfiles.forEach { profile ->
                FilterChip(
                    selected = profile.id == selectedStyle.id,
                    onClick = { onSelectStyle(profile) },
                    label = { Text(profile.name) },
                )
            }
        }

        Card(modifier = Modifier.fillMaxWidth()) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 12.dp, vertical = 8.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                val summary = if (lintIssues.isEmpty()) {
                    "离线检查（${selectedStyle.name}）：未发现机械套话问题"
                } else {
                    "离线检查（${selectedStyle.name}）：命中 ${lintIssues.size} 处 · ${lintIssues.first().message}"
                }
                Text(
                    text = summary,
                    style = MaterialTheme.typography.bodySmall,
                    color = if (lintIssues.isEmpty()) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.error,
                    modifier = Modifier.weight(1f),
                )
                TextButton(onClick = onShowStyleDetail) {
                    Text("详情/示例")
                }
            }
        }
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
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            EntryTemplateCatalog.macroShortcuts.forEach { shortcut ->
                OutlinedButton(
                    onClick = { onChange(card.withFirstMes(card.firstMes + shortcut.token)) },
                ) {
                    Text("+ ${shortcut.label}")
                }
            }
        }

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
                    text = "暂无世界书条目，点击右上角「新增条目」添加设定（内置 8 种骨架模板可一键套用）。",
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
    onOpenRegexWizard: () -> Unit,
    onToggleRegex: (String) -> Unit,
    onDeleteRegex: (String) -> Unit,
) {
    val regexScripts = card.readRegexScripts()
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

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text("角色卡正则脚本 (${regexScripts.size})", style = MaterialTheme.typography.titleSmall)
            Button(onClick = onOpenRegexWizard) {
                Text("配对向导")
            }
        }

        if (regexScripts.isEmpty()) {
            Card(modifier = Modifier.fillMaxWidth()) {
                Text(
                    text = "暂无角色卡正则脚本。可点「配对向导」一键生成标准的「隐藏(对AI)+渲染(对用户)」配对脚本。",
                    style = MaterialTheme.typography.bodySmall,
                    modifier = Modifier.padding(12.dp),
                )
            }
        } else {
            regexScripts.forEach { script ->
                Card(modifier = Modifier.fillMaxWidth()) {
                    Column(modifier = Modifier.padding(12.dp)) {
                        val modeLabel = when {
                            script.promptOnly -> "仅提示词(隐藏)"
                            script.markdownOnly -> "仅显示(渲染)"
                            else -> "常规"
                        }
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text(
                                text = "${script.scriptName} · $modeLabel",
                                style = MaterialTheme.typography.titleSmall,
                                modifier = Modifier.weight(1f),
                            )
                            TextButton(onClick = { onToggleRegex(script.id) }) {
                                Text(if (script.disabled) "启用" else "停用")
                            }
                            TextButton(onClick = { onDeleteRegex(script.id) }) {
                                Text("删除")
                            }
                        }
                        Text(
                            text = "匹配：${script.findRegex}",
                            style = MaterialTheme.typography.bodySmall,
                        )
                    }
                }
            }
        }

        Card(modifier = Modifier.fillMaxWidth()) {
            Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text("运行时依赖台账", style = MaterialTheme.typography.titleSmall)
                dependencyLines.forEach { line ->
                    Text("• $line", style = MaterialTheme.typography.bodySmall)
                }
            }
        }

        val securityFindings = remember(card) { CardSecurityAuditor.audit(card) }
        Card(modifier = Modifier.fillMaxWidth()) {
            Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text("卡片脚本安全审计（静态扫描）", style = MaterialTheme.typography.titleSmall)
                if (securityFindings.isEmpty()) {
                    Text(
                        text = "未检出高/中危脚本安全风险。",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.primary,
                    )
                } else {
                    securityFindings.forEach { finding ->
                        Text(
                            text = "[${finding.severity.label}] ${finding.location} · ${finding.title}",
                            style = MaterialTheme.typography.labelMedium,
                            color = if (finding.severity == SecuritySeverity.HIGH) {
                                MaterialTheme.colorScheme.error
                            } else {
                                MaterialTheme.colorScheme.onSurface
                            },
                        )
                        Text(
                            text = finding.detail,
                            style = MaterialTheme.typography.bodySmall,
                        )
                    }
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

@OptIn(ExperimentalLayoutApi::class)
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
                Text("套用骨架模板：", style = MaterialTheme.typography.labelMedium)
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    EntryTemplateCatalog.templates.forEach { tpl ->
                        FilterChip(
                            selected = false,
                            onClick = {
                                if (comment.isBlank()) comment = tpl.defaultComment
                                if (keysText.isBlank() && tpl.defaultKeys.isNotEmpty()) {
                                    keysText = tpl.defaultKeys.joinToString(", ")
                                }
                                constant = tpl.defaultConstant
                                content = tpl.skeletonContent
                            },
                            label = { Text(tpl.title) },
                        )
                    }
                }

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

@Composable
private fun StyleDetailDialog(
    profile: StyleProfile,
    lintIssues: List<LintIssue>,
    onDismiss: () -> Unit,
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("文风档案：${profile.name}") },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Text(profile.description, style = MaterialTheme.typography.bodySmall)
                Text("建议做法：", style = MaterialTheme.typography.titleSmall)
                profile.positiveRules.forEach { Text("• $it", style = MaterialTheme.typography.bodySmall) }
                Text("避免做法：", style = MaterialTheme.typography.titleSmall)
                profile.negativeRules.forEach { Text("• $it", style = MaterialTheme.typography.bodySmall) }
                Text("示例段落：", style = MaterialTheme.typography.titleSmall)
                profile.sampleParagraphs.forEach { Text(it, style = MaterialTheme.typography.bodySmall) }
                if (lintIssues.isNotEmpty()) {
                    Text("当前检查命中（最多展示 8 条）：", style = MaterialTheme.typography.titleSmall)
                    lintIssues.take(8).forEach { issue ->
                        Text("• [${issue.category.label}] ${issue.message}", style = MaterialTheme.typography.bodySmall)
                    }
                }
            }
        },
        confirmButton = {
            Button(onClick = onDismiss) { Text("知道了") }
        },
    )
}

@Composable
private fun RegexPairWizardDialog(
    onDismiss: () -> Unit,
    onConfirm: (List<RegexScript>) -> Unit,
) {
    var baseName by remember { mutableStateOf("状态栏") }
    var tagRegex by remember { mutableStateOf("""<status>([\s\S]*?)</status>""") }
    var htmlReplacement by remember { mutableStateOf("""<div class="qf-status">$1</div>""") }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("正则配对向导（隐藏 + 渲染）") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    text = "自动生成两条酒馆规范脚本：1) promptOnly 对 AI 隐藏标签；2) markdownOnly 对用户渲染 HTML。",
                    style = MaterialTheme.typography.bodySmall,
                )
                OutlinedTextField(
                    value = baseName,
                    onValueChange = { baseName = it },
                    label = { Text("配对名称") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
                OutlinedTextField(
                    value = tagRegex,
                    onValueChange = { tagRegex = it },
                    label = { Text("匹配正则 (findRegex)") },
                    minLines = 2,
                    modifier = Modifier.fillMaxWidth(),
                )
                OutlinedTextField(
                    value = htmlReplacement,
                    onValueChange = { htmlReplacement = it },
                    label = { Text("替换 HTML (replaceString)") },
                    minLines = 3,
                    modifier = Modifier.fillMaxWidth(),
                )
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    onConfirm(
                        RegexScript.createHiddenAndRenderPair(
                            baseName = baseName,
                            tagRegex = tagRegex,
                            htmlReplacement = htmlReplacement,
                        ),
                    )
                },
            ) {
                Text("生成配对脚本")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("取消") }
        },
    )
}
