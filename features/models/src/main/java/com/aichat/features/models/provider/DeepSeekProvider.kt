package com.aichat.features.models.provider

import android.util.Log
import com.aichat.core.domain.model.MessageDomain
import com.aichat.core.domain.service.AiProviderService
import com.aichat.core.domain.service.ChatResult
import com.aichat.core.model.AiProvider
import com.aichat.core.model.Role
import com.aichat.core.network.AiApiClient
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import javax.inject.Inject
import javax.inject.Named
import javax.inject.Singleton

@Serializable
data class DeepSeekMessage(
    val role: String? = null,
    val content: String? = null
)

@Serializable
data class DeepSeekChatRequest(
    val model: String,
    val messages: List<DeepSeekMessage>,
    val stream: Boolean = false,
    @SerialName("max_tokens") val maxTokens: Int = 4096
)

@Serializable
data class DeepSeekUsage(
    @SerialName("prompt_tokens") val promptTokens: Int = 0,
    @SerialName("completion_tokens") val completionTokens: Int = 0,
    @SerialName("total_tokens") val totalTokens: Int = 0
)

@Serializable
data class DeepSeekChoice(
    val index: Int = 0,
    val message: DeepSeekMessage? = null,
    @SerialName("finish_reason") val finishReason: String? = null
)

@Serializable
data class DeepSeekChatResponse(
    val id: String = "",
    val choices: List<DeepSeekChoice> = emptyList(),
    val usage: DeepSeekUsage? = null
)

@Serializable
data class DeepSeekModelInfo(
    val id: String,
    val owned_by: String = ""
)

@Serializable
data class DeepSeekModelsResponse(
    val data: List<DeepSeekModelInfo> = emptyList()
)

private const val BASE_URL = "https://api.deepseek.com/v1"

@Singleton
class DeepSeekProvider @Inject constructor(
    private val apiClient: AiApiClient,
    private val json: Json,
    @Named("deepseek_default_key") private val defaultApiKey: String
) : AiProviderService {

    override val providerType: AiProvider = AiProvider.DEEPSEEK

    override suspend fun chat(
        apiKey: String,
        modelId: String,
        messages: List<MessageDomain>
    ): ChatResult {
        val effectiveApiKey = apiKey.ifBlank { defaultApiKey }
        val requestMessages = messages.map { msg ->
            DeepSeekMessage(
                role = when (msg.role) {
                    Role.USER -> "user"
                    Role.ASSISTANT -> "assistant"
                },
                content = msg.text
            )
        }

        val request = DeepSeekChatRequest(
            model = modelId,
            messages = requestMessages,
            stream = false
        )

        val response = apiClient.postChatRequest(
            url = "$BASE_URL/chat/completions",
            apiKey = effectiveApiKey,
            body = request
        )

        val parsed = json.decodeFromString<DeepSeekChatResponse>(response)
        val fullText = parsed.choices.firstOrNull()?.message?.content ?: ""
        val usage = parsed.usage ?: DeepSeekUsage()

        Log.d("DeepSeekProvider", "Response, content len=${fullText.length}")

        return ChatResult(
            fullText = fullText,
            promptTokens = usage.promptTokens,
            completionTokens = usage.completionTokens,
            costUsd = calculateCost(modelId, usage.promptTokens, usage.completionTokens)
        )
    }

    private fun calculateCost(modelId: String, promptTokens: Int, completionTokens: Int): Double {
        val inputPrice = 0.0005 / 1000
        val outputPrice = 0.002 / 1000
        return (promptTokens * inputPrice) + (completionTokens * outputPrice)
    }
}