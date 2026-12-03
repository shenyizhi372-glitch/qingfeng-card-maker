package io.github.shenyizhi372glitch.qingfengcard.ui

import androidx.compose.foundation.horizontalScroll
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
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import io.github.shenyizhi372glitch.qingfengcard.ai.DailyUsageState
import io.github.shenyizhi372glitch.qingfengcard.kernel.ai.AiFeatureType
import io.github.shenyizhi372glitch.qingfengcard.kernel.ai.AiSettingsState
import io.github.shenyizhi372glitch.qingfengcard.kernel.ai.FeatureRouteConfig
import io.github.shenyizhi372glitch.qingfengcard.kernel.ai.ProviderProfile
import io.github.shenyizhi372glitch.qingfengcard.kernel.ai.SkillBundleRegistry
import kotlinx.coroutines.launch

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SettingsScreen(
    settings: AiSettingsState,
    usage: DailyUsageState,
    hasKeyProvider: (String) -> Boolean,
    onFetchModels: suspend (providerId: String, baseUrl: String, typedApiKey: String) -> Result<List<String>>,
    onToggleAiEnabled: (Boolean) -> Unit,
    onSaveProvider: (ProviderProfile, String?) -> Unit,
    onUpdateRoute: (FeatureRouteConfig) -> Unit,
    onBack: () -> Unit,
) {
    var editingProvider by remember { mutableStateOf<ProviderProfile?>(null) }
    var editingRoute by remember { mutableStateOf<FeatureRouteConfig?>(null) }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("设置 · AI 助手（可选）") },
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
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            Card(modifier = Modifier.fillMaxWidth()) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(14.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text("启用可选 AI 助手", style = MaterialTheme.typography.titleMedium)
                        Text(
                            text = "关闭或未配置 API 密钥时，编辑器不出现任何 AI 入口。所有密钥使用 Android Keystore AES-256-GCM 加密存本机。",
                            style = MaterialTheme.typography.bodySmall,
                        )
                    }
                    Switch(
                        checked = settings.enabled,
                        onCheckedChange = onToggleAiEnabled,
                    )
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text("供应商档案", style = MaterialTheme.typography.titleSmall)
                OutlinedButton(onClick = {
                    editingProvider = ProviderProfile(
                        id = "custom_${System.currentTimeMillis()}",
                        name = "自定义中转站",
                        baseUrl = "https://api.openai.com/v1",
                        defaultModel = "gpt-4o-mini",
                        rpmLimit = 10,
                        rpdLimit = 100,
                    )
                }) {
                    Text("新增供应商")
                }
            }

            settings.providers.forEach { provider ->
                val configured = hasKeyProvider(provider.id)
                val todayUsed = usage.byProvider[provider.id] ?: 0
                val modelsHint = if (provider.availableModels.isNotEmpty()) {
                    " · 已缓存 ${provider.availableModels.size} 个模型"
                } else {
                    ""
                }
                Card(modifier = Modifier.fillMaxWidth()) {
                    Column(modifier = Modifier.padding(12.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text(
                                text = provider.name,
                                style = MaterialTheme.typography.titleSmall,
                                modifier = Modifier.weight(1f),
                            )
                            TextButton(onClick = { editingProvider = provider }) {
                                Text(if (configured) "编辑 / 拉取模型" else "配置 Key")
                            }
                        }
                        Text(
                            text = "默认模型：${provider.defaultModel} · 密钥：${if (configured) "已加密保存" else "未配置"}$modelsHint",
                            style = MaterialTheme.typography.bodySmall,
                        )
                        Text(
                            text = "今日已用：$todayUsed / ${provider.rpdLimit} 次 · 限流 ${provider.rpmLimit} 次/分",
                            style = MaterialTheme.typography.labelSmall,
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.height(4.dp))
            Text("功能路由与 Skill 绑定表（单次输出模式）", style = MaterialTheme.typography.titleSmall)

            AiFeatureType.entries.forEach { feature ->
                val route = settings.routeFor(feature)
                val providerName = settings.providerById(route.providerId)?.name ?: route.providerId
                val bundle = SkillBundleRegistry.getBundle(feature)
                val usedCount = usage.byFeature[feature.name] ?: 0
                Card(modifier = Modifier.fillMaxWidth()) {
                    Column(modifier = Modifier.padding(12.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text(
                                text = "${feature.displayName}（今日 $usedCount 次）",
                                style = MaterialTheme.typography.titleSmall,
                                modifier = Modifier.weight(1f),
                            )
                            TextButton(onClick = { editingRoute = route }) {
                                Text("修改路由")
                            }
                        }
                        Text(
                            text = "绑定：$providerName → ${route.model}（温度 ${route.temperature}）",
                            style = MaterialTheme.typography.bodySmall,
                        )
                        Text(
                            text = "加载 Skill：${bundle.skillSources.joinToString(" + ")}",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.primary,
                        )
                    }
                }
            }
        }
    }

    editingProvider?.let { provider ->
        ProviderEditDialog(
            provider = provider,
            alreadyHasKey = hasKeyProvider(provider.id),
            onFetchModels = { baseUrl, typedKey ->
                onFetchModels(provider.id, baseUrl, typedKey)
            },
            onDismiss = { editingProvider = null },
            onSave = { updated, newKey ->
                onSaveProvider(updated, newKey)
                editingProvider = null
            },
        )
    }

    editingRoute?.let { route ->
        RouteEditDialog(
            route = route,
            providers = settings.providers,
            onDismiss = { editingRoute = null },
            onSave = { updated ->
                onUpdateRoute(updated)
                editingRoute = null
            },
        )
    }
}

@Composable
private fun ProviderEditDialog(
    provider: ProviderProfile,
    alreadyHasKey: Boolean,
    onFetchModels: suspend (baseUrl: String, typedApiKey: String) -> Result<List<String>>,
    onDismiss: () -> Unit,
    onSave: (ProviderProfile, String?) -> Unit,
) {
    var name by remember { mutableStateOf(provider.name) }
    var baseUrl by remember { mutableStateOf(provider.baseUrl) }
    var defaultModel by remember { mutableStateOf(provider.defaultModel) }
    var rpmText by remember { mutableStateOf(provider.rpmLimit.toString()) }
    var rpdText by remember { mutableStateOf(provider.rpdLimit.toString()) }
    var apiKey by remember { mutableStateOf("") }
    var availableModels by remember { mutableStateOf(provider.availableModels) }
    var isFetchingModels by remember { mutableStateOf(false) }
    var fetchMessage by remember { mutableStateOf<String?>(null) }

    val scope = rememberCoroutineScope()

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("配置供应商：${provider.name}") },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it },
                    label = { Text("名称") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
                OutlinedTextField(
                    value = baseUrl,
                    onValueChange = { baseUrl = it },
                    label = { Text("Base URL（OpenAI 兼容）") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
                OutlinedTextField(
                    value = apiKey,
                    onValueChange = { apiKey = it },
                    label = {
                        Text(if (alreadyHasKey) "新 API Key（留空则沿用已保存密钥）" else "API Key（将加密保存）")
                    },
                    visualTransformation = PasswordVisualTransformation(),
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )

                OutlinedButton(
                    enabled = !isFetchingModels,
                    onClick = {
                        isFetchingModels = true
                        fetchMessage = null
                        scope.launch {
                            val result = onFetchModels(baseUrl, apiKey)
                            isFetchingModels = false
                            result
                                .onSuccess { models ->
                                    availableModels = models
                                    fetchMessage = "拉取成功：共 ${models.size} 个模型（点选下方即可填入）"
                                    if (defaultModel.isBlank() && models.isNotEmpty()) {
                                        defaultModel = models.first()
                                    }
                                }
                                .onFailure { err ->
                                    fetchMessage = err.message ?: "拉取模型失败"
                                }
                        }
                    },
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Text(if (isFetchingModels) "正在拉取模型列表..." else "拉取模型列表 (/models)")
                }

                fetchMessage?.let { msg ->
                    Text(
                        text = msg,
                        style = MaterialTheme.typography.labelSmall,
                        color = if (availableModels.isNotEmpty() && !msg.contains("失败")) {
                            MaterialTheme.colorScheme.primary
                        } else {
                            MaterialTheme.colorScheme.error
                        },
                    )
                }

                if (availableModels.isNotEmpty()) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        availableModels.forEach { modelId ->
                            FilterChip(
                                selected = modelId == defaultModel,
                                onClick = { defaultModel = modelId },
                                label = { Text(modelId) },
                            )
                        }
                    }
                }

                OutlinedTextField(
                    value = defaultModel,
                    onValueChange = { defaultModel = it },
                    label = { Text("默认模型") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = rpmText,
                        onValueChange = { rpmText = it.filter { c -> c.isDigit() } },
                        label = { Text("每分钟上限") },
                        singleLine = true,
                        modifier = Modifier.weight(1f),
                    )
                    OutlinedTextField(
                        value = rpdText,
                        onValueChange = { rpdText = it.filter { c -> c.isDigit() } },
                        label = { Text("每日上限") },
                        singleLine = true,
                        modifier = Modifier.weight(1f),
                    )
                }
            }
        },
        confirmButton = {
            Button(onClick = {
                val updated = provider.copy(
                    name = name.trim().ifBlank { provider.name },
                    baseUrl = baseUrl.trim().ifBlank { provider.baseUrl },
                    defaultModel = defaultModel.trim().ifBlank { provider.defaultModel },
                    rpmLimit = rpmText.toIntOrNull() ?: provider.rpmLimit,
                    rpdLimit = rpdText.toIntOrNull() ?: provider.rpdLimit,
                    availableModels = availableModels,
                )
                onSave(updated, apiKey.takeIf { it.isNotBlank() })
            }) {
                Text("保存")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("取消") }
        },
    )
}

@Composable
private fun RouteEditDialog(
    route: FeatureRouteConfig,
    providers: List<ProviderProfile>,
    onDismiss: () -> Unit,
    onSave: (FeatureRouteConfig) -> Unit,
) {
    var selectedProviderId by remember { mutableStateOf(route.providerId) }
    var model by remember { mutableStateOf(route.model) }
    var tempText by remember { mutableStateOf(route.temperature.toString()) }

    val selectedProvider = providers.firstOrNull { it.id == selectedProviderId }
    val candidateModels = selectedProvider?.availableModels.orEmpty()

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("路由设置：${route.feature.displayName}") },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Text("选择供应商：", style = MaterialTheme.typography.labelMedium)
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    providers.forEach { p ->
                        FilterChip(
                            selected = p.id == selectedProviderId,
                            onClick = {
                                selectedProviderId = p.id
                                model = p.defaultModel
                            },
                            label = { Text(p.name) },
                        )
                    }
                }
                if (candidateModels.isNotEmpty()) {
                    Text("已拉取模型（点选）：", style = MaterialTheme.typography.labelMedium)
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        candidateModels.forEach { m ->
                            FilterChip(
                                selected = m == model,
                                onClick = { model = m },
                                label = { Text(m) },
                            )
                        }
                    }
                }
                OutlinedTextField(
                    value = model,
                    onValueChange = { model = it },
                    label = { Text("模型名") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
                OutlinedTextField(
                    value = tempText,
                    onValueChange = { tempText = it },
                    label = { Text("Temperature (0.0 - 2.0)") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
            }
        },
        confirmButton = {
            Button(onClick = {
                onSave(
                    route.copy(
                        providerId = selectedProviderId,
                        model = model.trim().ifBlank { route.model },
                        temperature = tempText.toDoubleOrNull()?.coerceIn(0.0, 2.0) ?: route.temperature,
                    ),
                )
            }) {
                Text("保存")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("取消") }
        },
    )
}
