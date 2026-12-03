package io.github.shenyizhi372glitch.qingfengcard

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import io.github.shenyizhi372glitch.qingfengcard.data.CardWorkspaceRepository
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

                val importLauncher = rememberLauncherForActivityResult(
                    contract = ActivityResultContracts.OpenDocument(),
                ) { uri ->
                    if (uri == null) return@rememberLauncherForActivityResult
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
                            importLauncher.launch(arrayOf("image/png", "application/json", "*/*"))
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
                        onBack = {
                            activeProjectId = null
                            exportMessage = null
                            projects = repository.listProjects()
                        },
                    )
                }
            }
        }
    }
}
