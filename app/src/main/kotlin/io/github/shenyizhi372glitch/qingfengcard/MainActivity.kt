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
import io.github.shenyizhi372glitch.qingfengcard.data.CardWorkspaceRepository
import io.github.shenyizhi372glitch.qingfengcard.data.PendingZipImport
import io.github.shenyizhi372glitch.qingfengcard.ui.CardEditorScreen
import io.github.shenyizhi372glitch.qingfengcard.ui.CardLibraryScreen

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        val repository = CardWorkspaceRepository(applicationContext)

        setContent {
            MaterialTheme {
                var projects by remember { mutableStateOf(repository.listProjects()) }
                var activeProjectId by remember { mutableStateOf<String?>(null) }
                var libraryMessage by remember { mutableStateOf<String?>(null) }
                var exportMessage by remember { mutableStateOf<String?>(null) }
                var pendingZipImport by remember { mutableStateOf<PendingZipImport?>(null) }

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

                val currentId = activeProjectId
                if (currentId == null) {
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
                    )
                } else {
                    val initialCard = remember(currentId) { repository.loadCard(currentId) }
                    val initialSnapCount = remember(currentId) { repository.listSnapshotCount(currentId) }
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
                        onBack = {
                            activeProjectId = null
                            exportMessage = null
                            projects = repository.listProjects()
                        },
                    )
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
