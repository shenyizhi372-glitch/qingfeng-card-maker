package io.github.shenyizhi372glitch.qingfengcard.ai

import android.content.Context
import io.github.shenyizhi372glitch.qingfengcard.kernel.ai.AiFeatureType
import io.github.shenyizhi372glitch.qingfengcard.kernel.ai.AiSettingsState
import io.github.shenyizhi372glitch.qingfengcard.kernel.ai.FeatureRouteConfig
import io.github.shenyizhi372glitch.qingfengcard.kernel.ai.ProviderProfile
import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import java.io.File
import java.time.LocalDate

@Serializable
data class DailyUsageState(
    val dateIso: String,
    val byProvider: Map<String, Int> = emptyMap(),
    val byFeature: Map<String, Int> = emptyMap(),
)

class AiSettingsRepository(private val context: Context) {
    private val json = Json {
        prettyPrint = true
        ignoreUnknownKeys = true
    }

    val keyStore = SecureKeyStore(context)

    private val settingsFile: File
        get() = File(context.filesDir, "ai_settings.json")

    private val usageFile: File
        get() = File(context.filesDir, "ai_usage.json")

    fun loadSettings(): AiSettingsState {
        if (!settingsFile.isFile) return AiSettingsState()
        return runCatching {
            json.decodeFromString<AiSettingsState>(settingsFile.readText(Charsets.UTF_8))
        }.getOrElse { AiSettingsState() }
    }

    fun saveSettings(state: AiSettingsState) {
        settingsFile.writeText(json.encodeToString(state), Charsets.UTF_8)
    }

    fun isAiActiveAndConfigured(state: AiSettingsState): Boolean {
        if (!state.enabled) return false
        return keyStore.hasAnyKey(state.providers.map { it.id })
    }

    fun updateProvider(state: AiSettingsState, updated: ProviderProfile, newApiKey: String?): AiSettingsState {
        val list = state.providers.toMutableList()
        val idx = list.indexOfFirst { it.id == updated.id }
        if (idx >= 0) list[idx] = updated else list.add(updated)
        if (newApiKey != null) {
            keyStore.saveApiKey(updated.id, newApiKey)
        }
        val next = state.copy(providers = list)
        saveSettings(next)
        return next
    }

    fun updateRoute(state: AiSettingsState, updatedRoute: FeatureRouteConfig): AiSettingsState {
        val list = state.routes.toMutableList()
        val idx = list.indexOfFirst { it.feature == updatedRoute.feature }
        if (idx >= 0) list[idx] = updatedRoute else list.add(updatedRoute)
        val next = state.copy(routes = list)
        saveSettings(next)
        return next
    }

    fun loadTodayUsage(): DailyUsageState {
        val today = LocalDate.now().toString()
        if (!usageFile.isFile) return DailyUsageState(dateIso = today)
        val loaded = runCatching {
            json.decodeFromString<DailyUsageState>(usageFile.readText(Charsets.UTF_8))
        }.getOrElse { return DailyUsageState(dateIso = today) }
        return if (loaded.dateIso == today) loaded else DailyUsageState(dateIso = today)
    }

    fun recordUsage(providerId: String, feature: AiFeatureType): DailyUsageState {
        val current = loadTodayUsage()
        val nextProviderMap = current.byProvider.toMutableMap().apply {
            this[providerId] = (this[providerId] ?: 0) + 1
        }
        val nextFeatureMap = current.byFeature.toMutableMap().apply {
            this[feature.name] = (this[feature.name] ?: 0) + 1
        }
        val updated = current.copy(byProvider = nextProviderMap, byFeature = nextFeatureMap)
        usageFile.writeText(json.encodeToString(updated), Charsets.UTF_8)
        return updated
    }
}
