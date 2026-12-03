package io.github.shenyizhi372glitch.qingfengcard.kernel.ai

import com.knuddels.jtokkit.Encodings
import com.knuddels.jtokkit.api.Encoding
import com.knuddels.jtokkit.api.EncodingType

/**
 * Offline BPE token estimator based on jtokkit (`cl100k_base`).
 * All outputs are explicitly approximate estimates for pre-flight user visibility.
 */
object TokenEstimator {
    private val encoding: Encoding by lazy {
        Encodings.newLazyEncodingRegistry().getEncoding(EncodingType.CL100K_BASE)
    }

    fun estimateTokens(text: String): Int {
        if (text.isEmpty()) return 0
        return encoding.countTokensOrdinary(text)
    }

    fun estimateMessagesTokens(messages: List<ChatMessage>): Int {
        // Rough OpenAI message framing overhead (~4 tokens per message)
        return messages.sumOf { 4 + estimateTokens(it.role) + estimateTokens(it.content) }
    }
}
