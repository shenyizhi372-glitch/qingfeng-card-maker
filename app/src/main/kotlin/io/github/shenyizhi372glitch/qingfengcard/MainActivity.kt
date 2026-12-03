package io.github.shenyizhi372glitch.qingfengcard

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.unit.dp
import io.github.shenyizhi372glitch.qingfengcard.ai.AiSettingsRepository
import io.github.shenyizhi372glitch.qingfengcard.ai.OpenAiCompatClient
import io.github.shenyizhi372glitch.qingfengcard.data.CardWorkspaceRepository
import io.github.shenyizhi372glitch.qingfengcard.data.PendingZipImport
import io.github.shenyizhi372glitch.qingfengcard.data.PresetRepository
import io.github.shenyizhi372glitch.qingfengcard.kernel.ai.AiFeatureType
import io.github.shenyizhi372glitch.qingfengcard.kernel.ai.AiPromptAssembler
import io.github.shenyizhi372glitch.qingfengcard.kernel.ai.ChatMessage
import io.github.shenyizhi372glitch.qingfengcard.kernel.ai.ParsedAiResponse
import io.github.shenyizhi372glitch.qingfengcard.kernel.ai.QuotaDecision
import io.github.shenyizhi372glitch.qingfengcard.kernel.ai.QuotaGuard
import io.github.shenyizhi372glitch.qingfengcard.kernel.preset.ChatCompletionPreset
import io.github.shenyizhi372glitch.qingfengcard.kernel.style.StyleProfile
import io.github.shenyizhi372glitch.qingfengcard.ui.CardEditorScreen
import io.github.shenyizhi372glitch.qingfengcard.ui.CardLibraryScreen
import io.github.shenyizhi372glitch.qingfengcard.ui.PresetLibraryScreen
import io.github.shenyizhi372glitch.qingfengcard.ui.SettingsScreen

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        val repository = CardWorkspaceRepository(applicationContext)
        val presetRepo = PresetRepository(applicationContext)
        val aiRepo = AiSettingsRepository(applicationContext)
        val llmClient = OpenAiCompatClient()
        val quotaGuard = QuotaGuard()

        setContent {
            MaterialTheme {
                var projects by remember { mutableStateOf(repository.listProjects()) }
                var activeProjectId by remember { mutableStateOf<String?>(null) }
                var showSettings by remember { mutableStateOf(false) }
                var showPresets by remember { mutableStateOf(false) }
                var libraryMessage by remember { mutableStateOf<String?>(null) }
                var exportMessage by remember { mutableStateOf<String?>(null) }
                var presetMessage by remember { mutableStateOf<String?>(null) }
                var pendingZipImport by remember { mutableStateOf<PendingZipImport?>(null) }

                var presets by remember { mutableStateOf(presetRepo.listPresets()) }
                var activePresetId by remember { mutableStateOf(presetRepo.getActivePresetId()) }
                val activePreset = remember(presets, activePresetId) {
                    presets.firstOrNull { it.id == activePresetId }
                }

                var aiSettings by remember { mutableStateOf(aiRepo.loadSettings()) }
                var dailyUsage by remember { mutableStateOf(aiRepo.loadTodayUsage()) }
                val aiActive = remember(aiSettings) { aiRepo.isAiActiveAndConfigured(aiSettings) }

                val importLauncher = rememberLauncherForActivityResult(
                    contract = ActivityResultContracts.OpenDocument(),
                ) { uri ->
                    if (uri == null) return@rememberLauncherForActivityResult
                    if (repository.isZipUri(uri)) {
                        runCatching { repository.inspectZipFromUri(uri) }
                            .onSuccess { pending ->
                                if (pending.existingConflictProject != null) {
                                    pendingZipImport = pending
                                } else {
                                    val id = repository.commitImportedZip(pending, overwriteProjectId = null)
                                    projects = repository.listProjects()
                                    libraryMessage = "工程 ZIP 导入成功"
                                    activeProjectId = id
                                    exportMessage = null
                                }
                            }
                            .onFailure { err ->
                                libraryMessage = "导入 ZIP 失败：${err.message}"
                            }
                    } else {
                        runCatching { repository.importFromUri(uri) }
                            .onSuccess { result ->
                                projects = repository.listProjects()
                                libraryMessage = result.warningMessage ?: "导入成功"
                                activeProjectId = result.projectId
                                exportMessage = result.warningMessage
                            }
                            .onFailure { err ->
                                libraryMessage = "导入失败：${err.message}"
                            }
                    }
                }

                val importPresetLauncher = rememberLauncherForActivityResult(
                    contract = ActivityResultContracts.OpenDocument(),
                ) { uri ->
                    if (uri == null) return@rememberLauncherForActivityResult
                    runCatching { presetRepo.importPresetFromUri(uri) }
                        .onSuccess { imported ->
                            presets = presetRepo.listPresets()
                            activePresetId = imported.id
                            presetMessage = "已导入并挂载预设：${imported.fileName}（共 ${imported.prompts.size} 条）"
                        }
                        .onFailure { err ->
                            presetMessage = "导入预设失败：${err.message}"
                        }
                }

                val exportPngLauncher = rememberLauncherForActivityResult(
                    contract = ActivityResultContracts.CreateDocument("image/png"),
                ) { uri ->
                    val id = activeProjectId ?: return@rememberLauncherForActivityResult
                    if (uri == null) return@rememberLauncherForActivityResult
                    exportMessage = runCatching { repository.exportPngToUri(id, uri) }
                        .getOrElse { "导出 PNG 失败：${it.message}" }
                }

                val exportJsonLauncher = rememberLauncherForActivityResult(
                    contract = ActivityResultContracts.CreateDocument("application/json"),
                ) { uri ->
                    val id = activeProjectId ?: return@rememberLauncherForActivityResult
                    if (uri == null) return@rememberLauncherForActivityResult
                    exportMessage = runCatching { repository.exportJsonToUri(id, uri) }
                        .getOrElse { "导出 JSON 失败：${it.message}" }
                }

                val exportZipLauncher = rememberLauncherForActivityResult(
                    contract = ActivityResultContracts.CreateDocument("application/zip"),
                ) { uri ->
                    val id = activeProjectId ?: return@rememberLauncherForActivityResult
                    if (uri == null) return@rememberLauncherForActivityResult
                    exportMessage = runCatching { repository.exportZipToUri(id, uri) }
                        .getOrElse { "导出 ZIP 失败：${it.message}" }
                }

                when {
                    showSettings -> {
                        SettingsScreen(
                            settings = aiSettings,
                            usage = dailyUsage,
                            hasKeyProvider = { providerId -> aiRepo.keyStore.hasKey(providerId) },
                            onFetchModels = { providerId, baseUrl, typedApiKey ->
                                runCatching {
                                    val effectiveKey = typedApiKey.trim().ifBlank {
                                        aiRepo.keyStore.getApiKey(providerId).orEmpty()
                                    }
                                    require(baseUrl.isNotBlank()) { "请先填写 Base URL" }
                                    require(effectiveKey.isNotBlank()) { "请先填写 API Key" }
                                    llmClient.fetchModels(baseUrl = baseUrl, apiKey = effectiveKey)
                                }
                            },
                            onToggleAiEnabled = { enabled ->
                                val next = aiSettings.copy(enabled = enabled)
                                aiRepo.saveSettings(next)
                                aiSettings = next
                            },
                            onSaveProvider = { provider, newKey ->
                                aiSettings = aiRepo.updateProvider(aiSettings, provider, newKey)
                            },
                            onUpdateRoute = { route ->
                                aiSettings = aiRepo.updateRoute(aiSettings, route)
                            },
                            onBack = { showSettings = false },
                        )
                    }

                    showPresets -> {
                        PresetLibraryScreen(
                            presets = presets,
                            activePresetId = activePresetId,
                            statusMessage = presetMessage,
                            onImportPresetClick = {
                                importPresetLauncher.launch(arrayOf("application/json", "*/*"))
                            },
                            onSelectActivePreset = { id ->
                                presetRepo.setActivePresetId(id)
                                activePresetId = id
                                presetMessage = if (id == null) "已取消挂载预设" else "已切换当前挂载预设"
                            },
                            onDeletePreset = { id ->
                                presetRepo.deletePreset(id)
                                presets = presetRepo.listPresets()
                                activePresetId = presetRepo.getActivePresetId()
                                presetMessage = "已删除预设"
                            },
                            onBack = { showPresets = false },
                        )
                    }

                    activeProjectId == null -> {
                        CardLibraryScreen(
                            projects = projects,
                            statusMessage = libraryMessage,
                            onCreateProject = { name ->
                                val newId = repository.createBlankProject(name)
                                projects = repository.listProjects()
                                exportMessage = null
                                activeProjectId = newId
                            },
                            onImportClick = {
                                importLauncher.launch(arrayOf("image/png", "application/json", "application/zip", "*/*"))
                            },
                            onOpenProject = { id ->
                                exportMessage = null
                                activeProjectId = id
                            },
                            onDeleteProject = { id ->
                                repository.deleteProject(id)
                                projects = repository.listProjects()
                                libraryMessage = "已删除项目"
                            },
                            onOpenPresets = {
                                presetMessage = null
                                showPresets = true
                            },
                            onOpenSettings = { showSettings = true },
                        )
                    }

                    else -> {
                        val currentId = activeProjectId!!
                        val initialCard = remember(currentId) { repository.loadCard(currentId) }
                        val initialSnapCount = remember(currentId) { repository.listSnapshotCount(currentId) }

                        val aiExecutor: (suspend (AiFeatureType, StyleProfile, String) -> Result<ParsedAiResponse>)? =
                            if (!aiActive) {
                                null
                            } else {
                                { feature, style, input ->
                                    runCatching {
                                        val route = aiSettings.routeFor(feature)
                                        val provider = aiSettings.providerById(route.providerId)
                                            ?: error("找不到路由对应的供应商：${route.providerId}")
                                        val apiKey = aiRepo.keyStore.getApiKey(provider.id)
                                            ?: error("供应商「${provider.name}」尚未配置 API Key，请前往设置页添加。")
                                        val usedToday = dailyUsage.byProvider[provider.id] ?: 0
                                        when (val decision = quotaGuard.check(provider, usedToday)) {
                                            is QuotaDecision.Blocked -> error(decision.reason)
                                            QuotaDecision.Allowed -> Unit
                                        }
                                        val latestCard = repository.loadCard(currentId)
                                        val assembled = AiPromptAssembler.assemble(
                                            feature = feature,
                                            card = latestCard,
                                            style = style,
                                            userInput = input,
                                            preset = activePreset,
                                        )
                                        quotaGuard.recordRequest(provider.id)
                                        val parsed = llmClient.sendSingleShot(
                                            provider = provider,
                                            apiKey = apiKey,
                                            model = route.model,
                                            messages = assembled.messages,
                                            temperature = route.temperature,
                                            maxTokens = route.maxTokens,
                                        )
                                        dailyUsage = aiRepo.recordUsage(provider.id, feature)
                                        parsed
                                    }
                                }
                            }

                        val trialSender: (suspend (List<ChatMessage>, ChatCompletionPreset?) -> Result<ParsedAiResponse>)? =
                            if (!aiActive) {
                                null
                            } else {
                                { messages, preset ->
                                    runCatching {
                                        val route = aiSettings.routeFor(AiFeatureType.GENERATE_OPENING)
                                        val provider = aiSettings.providerById(route.providerId)
                                            ?: error("找不到供应商：${route.providerId}")
                                        val apiKey = aiRepo.keyStore.getApiKey(provider.id)
                                            ?: error("供应商「${provider.name}」尚未配置 API Key")
                                        val usedToday = dailyUsage.byProvider[provider.id] ?: 0
                                        when (val decision = quotaGuard.check(provider, usedToday)) {
                                            is QuotaDecision.Blocked -> error(decision.reason)
                                            QuotaDecision.Allowed -> Unit
                                        }
                                        quotaGuard.recordRequest(provider.id)
                                        val parsed = llmClient.sendSingleShot(
                                            provider = provider,
                                            apiKey = apiKey,
                                            model = route.model,
                                            messages = messages,
                                            temperature = preset?.temperature ?: route.temperature,
                                            maxTokens = preset?.maxTokens ?: route.maxTokens,
                                        )
                                        dailyUsage = aiRepo.recordUsage(provider.id, AiFeatureType.GENERATE_OPENING)
                                        parsed
                                    }
                                }
                            }

                        CardEditorScreen(
                            initialCard = initialCard,
                            initialSnapshotCount = initialSnapCount,
                            exportStatusMessage = exportMessage,
                            onAutoSaveDraft = { doc ->
                                repository.saveDraft(currentId, doc)
                            },
                            onSaveSnapshot = { doc ->
                                repository.saveSnapshot(currentId, doc)
                            },
                            onRestoreSnapshot = {
                                repository.restoreLatestSnapshot(currentId)
                            },
                            onExportPng = { suggestedName ->
                                exportPngLauncher.launch(suggestedName)
                            },
                            onExportJson = { suggestedName ->
                                exportJsonLauncher.launch(suggestedName)
                            },
                            onExportZip = { suggestedName ->
                                exportZipLauncher.launch(suggestedName)
                            },
                            activePreset = activePreset,
                            aiSettings = if (aiActive) aiSettings else null,
                            onExecuteAiSingleShot = aiExecutor,
                            onSendTrialMessages = trialSender,
                            onBack = {
                                activeProjectId = null
                                exportMessage = null
                                projects = repository.listProjects()
                            },
                        )
                    }
                }

                pendingZipImport?.let { pending ->
                    val conflict = pending.existingConflictProject
                    AlertDialog(
                        onDismissRequest = { pendingZipImport = null },
                        title = { Text("检测到同名工程冲突") },
                        text = {
                            Text("本地已存在同名角色卡「${conflict?.name.orEmpty()}」。请选择如何导入该工程 ZIP（覆盖前会自动为旧版留存快照）：")
                        },
                        confirmButton = {
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                OutlinedButton(onClick = {
                                    val id = repository.commitImportedZip(pending, overwriteProjectId = null)
                                    pendingZipImport = null
                                    projects = repository.listProjects()
                                    libraryMessage = "已另存为新副本并打开"
                                    activeProjectId = id
                                }) {
                                    Text("另存为副本")
                                }
                                Button(onClick = {
                                    val id = repository.commitImportedZip(pending, overwriteProjectId = conflict?.id)
                                    pendingZipImport = null
                                    projects = repository.listProjects()
                                    libraryMessage = "已覆盖同名工程（旧版已保存快照）"
                                    activeProjectId = id
                                }) {
                                    Text("覆盖已有")
                                }
                            }
                        },
                        dismissButton = {
                            TextButton(onClick = { pendingZipImport = null }) {
                                Text("取消")
                            }
                        },
                    )
                }
            }
        }
    }
}
