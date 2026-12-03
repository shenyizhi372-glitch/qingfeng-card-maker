package io.github.shenyizhi372glitch.qingfengcard.ai

import io.github.shenyizhi372glitch.qingfengcard.kernel.ai.ChatMessage
import io.github.shenyizhi372glitch.qingfengcard.kernel.ai.OpenAiModelListParser
import io.github.shenyizhi372glitch.qingfengcard.kernel.ai.OpenAiResponseParser
import io.github.shenyizhi372glitch.qingfengcard.kernel.ai.ParsedAiResponse
import io.github.shenyizhi372glitch.qingfengcard.kernel.ai.ProviderProfile
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import java.util.concurrent.TimeUnit

@Serializable
private data class OpenAiChatRequest(
    val model: String,
    val messages: List<ChatMessage>,
    val temperature: Double,
    val max_tokens: Int,
    val stream: Boolean = false,
)

/**
 * Lightweight transport abstraction so Gemini can swap to native REST endpoint later if needed
 * without touching UI or prompt assembly logic.
 */
interface LlmTransportAdapter {
    suspend fun fetchModels(
        baseUrl: String,
        apiKey: String,
    ): List<String>

    suspend fun sendSingleShot(
        provider: ProviderProfile,
        apiKey: String,
        model: String,
        messages: List<ChatMessage>,
        temperature: Double,
        maxTokens: Int,
    ): ParsedAiResponse
}

/**
 * Single-shot OpenAI-compatible client (supports DeepSeek, Gemini OpenAI endpoint, and custom relays).
 * Explicitly disables automatic retries to protect per-request quotas.
 */
class OpenAiCompatClient : LlmTransportAdapter {
    private val json = Json { encodeDefaults = true }
    private val client = OkHttpClient.Builder()
        .retryOnConnectionFailure(false)
        .connectTimeout(20, TimeUnit.SECONDS)
        .readTimeout(90, TimeUnit.SECONDS)
        .build()

    override suspend fun fetchModels(
        baseUrl: String,
        apiKey: String,
    ): List<String> = withContext(Dispatchers.IO) {
        val cleanBase = baseUrl.trim().trimEnd('/')
            .removeSuffix("/chat/completions")
            .trimEnd('/')
        val url = if (cleanBase.endsWith("/models")) cleanBase else "$cleanBase/models"

        val request = Request.Builder()
            .url(url)
            .header("Authorization", "Bearer $apiKey")
            .get()
            .build()

        client.newCall(request).execute().use { response ->
            val rawBody = response.body?.string().orEmpty()
            if (!response.isSuccessful) {
                throw IllegalStateException("拉取模型列表失败 HTTP ${response.code}：${rawBody.take(200)}")
            }
            val models = OpenAiModelListParser.parse(rawBody)
            if (models.isEmpty()) {
                throw IllegalStateException("接口返回成功但未解析到可用模型（请检查 URL 是否为 OpenAI 兼容端点）")
            }
            models
        }
    }

    override suspend fun sendSingleShot(
        provider: ProviderProfile,
        apiKey: String,
        model: String,
        messages: List<ChatMessage>,
        temperature: Double,
        maxTokens: Int,
    ): ParsedAiResponse = withContext(Dispatchers.IO) {
        val base = provider.baseUrl.trimEnd('/')
        val url = if (base.endsWith("/chat/completions")) base else "$base/chat/completions"

        val payload = OpenAiChatRequest(
            model = model,
            messages = messages,
            temperature = temperature,
            max_tokens = maxTokens,
            stream = false,
        )
        val body = json.encodeToString(payload)
            .toRequestBody("application/json; charset=utf-8".toMediaType())

        val request = Request.Builder()
            .url(url)
            .header("Authorization", "Bearer $apiKey")
            .header("Content-Type", "application/json")
            .post(body)
            .build()

        client.newCall(request).execute().use { response ->
            val rawBody = response.body?.string().orEmpty()
            if (response.code == 429) {
                val retryAfter = response.header("Retry-After")
                val waitHint = if (!retryAfter.isNullOrBlank()) "（服务端建议等待 ${retryAfter}s）" else ""
                throw IllegalStateException("请求受限 HTTP 429$waitHint：未自动重试，请稍后手动点击重试。")
            }
            if (!response.isSuccessful) {
                throw IllegalStateException("HTTP ${response.code}：${rawBody.take(300)}")
            }
            OpenAiResponseParser.parse(rawBody)
        }
    }
}
