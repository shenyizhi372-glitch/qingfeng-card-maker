package io.github.shenyizhi372glitch.qingfengcard.kernel.ai

import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.jsonObject

@Serializable
data class ProviderProfile(
    val id: String,
    val name: String,
    val baseUrl: String,
    val defaultModel: String,
    val rpmLimit: Int = 10,
    val rpdLimit: Int = 100,
    val isGeminiCompat: Boolean = false,
    val availableModels: List<String> = emptyList(),
)

@Serializable
data class FeatureRouteConfig(
    val feature: AiFeatureType,
    val providerId: String,
    val model: String,
    val temperature: Double = 0.7,
    val maxTokens: Int = 2048,
)

@Serializable
data class AiSettingsState(
    val enabled: Boolean = false,
    val providers: List<ProviderProfile> = defaultProviders(),
    val routes: List<FeatureRouteConfig> = defaultRoutes(),
) {
    fun routeFor(feature: AiFeatureType): FeatureRouteConfig =
        routes.firstOrNull { it.feature == feature }
            ?: defaultRoutes().first { it.feature == feature }

    fun providerById(id: String): ProviderProfile? =
        providers.firstOrNull { it.id == id }

    companion object {
        fun defaultProviders(): List<ProviderProfile> = listOf(
            ProviderProfile(
                id = "deepseek",
                name = "DeepSeek",
                baseUrl = "https://api.deepseek.com/v1",
                defaultModel = "deepseek-chat",
                rpmLimit = 30,
                rpdLimit = 500,
                isGeminiCompat = false,
            ),
            ProviderProfile(
                id = "gemini",
                name = "Google Gemini (OpenAI 兼容)",
                baseUrl = "https://generativelanguage.googleapis.com/v1beta/openai",
                defaultModel = "gemini-2.5-flash",
                rpmLimit = 5,
                rpdLimit = 50,
                isGeminiCompat = true,
            ),
        )

        fun defaultRoutes(): List<FeatureRouteConfig> = AiFeatureType.entries.map { feature ->
            val model = if (feature.recommendsStrongModel) "deepseek-reasoner" else "deepseek-chat"
            FeatureRouteConfig(
                feature = feature,
                providerId = "deepseek",
                model = model,
                temperature = if (feature == AiFeatureType.AUDIT_CARD) 0.3 else 0.7,
                maxTokens = 2048,
            )
        }
    }
}

sealed interface QuotaDecision {
    data object Allowed : QuotaDecision
    data class Blocked(val reason: String) : QuotaDecision
}

/**
 * Local RPM/RPD quota limiter to protect per-request quotas (no silent retries).
 */
class QuotaGuard {
    private val minuteBuckets = mutableMapOf<String, MutableList<Long>>()

    fun check(
        provider: ProviderProfile,
        usedTodayCount: Int,
        nowMillis: Long = System.currentTimeMillis(),
    ): QuotaDecision {
        if (provider.rpdLimit > 0 && usedTodayCount >= provider.rpdLimit) {
            return QuotaDecision.Blocked("已达到「${provider.name}」今日配额上限（$usedTodayCount/${provider.rpdLimit}），请明天再试或调高上限。")
        }
        val bucket = minuteBuckets.getOrPut(provider.id) { mutableListOf() }
        bucket.removeAll { nowMillis - it >= 60_000L }
        if (provider.rpmLimit > 0 && bucket.size >= provider.rpmLimit) {
            val oldest = bucket.minOrNull() ?: nowMillis
            val waitSec = (((oldest + 60_000L) - nowMillis) / 1000L).coerceAtLeast(1L)
            return QuotaDecision.Blocked("触发本地每分钟限流（${provider.rpmLimit} 次/分），请等待约 $waitSec 秒后手动重试。")
        }
        return QuotaDecision.Allowed
    }

    fun recordRequest(providerId: String, nowMillis: Long = System.currentTimeMillis()) {
        val bucket = minuteBuckets.getOrPut(providerId) { mutableListOf() }
        bucket.removeAll { nowMillis - it >= 60_000L }
        bucket.add(nowMillis)
    }
}

data class ParsedAiResponse(
    val content: String,
    val reasoningContent: String?,
    val isRawFallback: Boolean,
)

/**
 * Parses OpenAI-compatible chat completion JSON responses, including DeepSeek `reasoning_content`.
 * On malformed JSON or unexpected shapes, preserves the full raw response string as fallback.
 */
object OpenAiResponseParser {
    private val json = Json { ignoreUnknownKeys = true }

    fun parse(rawBody: String): ParsedAiResponse {
        val trimmed = rawBody.trim()
        if (trimmed.isEmpty()) {
            return ParsedAiResponse(content = "", reasoningContent = null, isRawFallback = true)
        }
        return runCatching {
            val root = json.parseToJsonElement(trimmed).jsonObject
            val choices = root["choices"] as? JsonArray
                ?: error("Missing choices array")
            val firstChoice = choices.firstOrNull()?.jsonObject
                ?: error("Empty choices array")
            val message = firstChoice["message"] as? JsonObject
                ?: error("Missing message object")

            val content = (message["content"] as? JsonPrimitive)?.content
                ?: error("Missing message.content")
            val reasoning = (message["reasoning_content"] as? JsonPrimitive)?.content
                ?.takeIf { it.isNotBlank() }

            ParsedAiResponse(
                content = content,
                reasoningContent = reasoning,
                isRawFallback = false,
            )
        }.getOrElse {
            ParsedAiResponse(
                content = trimmed,
                reasoningContent = null,
                isRawFallback = true,
            )
        }
    }
}

/**
 * Parses OpenAI `/models` (`data[].id`) and Gemini-style (`models[].name`) model list responses.
 */
object OpenAiModelListParser {
    private val json = Json { ignoreUnknownKeys = true }

    fun parse(rawBody: String): List<String> {
        val trimmed = rawBody.trim()
        if (trimmed.isEmpty()) return emptyList()

        return runCatching {
            val root = json.parseToJsonElement(trimmed).jsonObject
            val openAiData = root["data"] as? JsonArray
            if (openAiData != null) {
                return@runCatching openAiData.mapNotNull { item ->
                    ((item as? JsonObject)?.get("id") as? JsonPrimitive)?.content?.trim()
                }.filter { it.isNotEmpty() }.distinct().sorted()
            }

            val geminiModels = root["models"] as? JsonArray
            if (geminiModels != null) {
                return@runCatching geminiModels.mapNotNull { item ->
                    ((item as? JsonObject)?.get("name") as? JsonPrimitive)?.content
                        ?.removePrefix("models/")
                        ?.trim()
                }.filter { it.isNotEmpty() }.distinct().sorted()
            }

            emptyList()
        }.getOrElse { emptyList() }
    }
}
