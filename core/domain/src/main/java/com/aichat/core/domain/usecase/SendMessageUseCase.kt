package com.aichat.core.domain.usecase

import com.aichat.core.domain.model.MessageDomain
import com.aichat.core.domain.repository.MessageRepository
import com.aichat.core.domain.service.AiProviderService
import com.aichat.core.model.AiProvider
import com.aichat.core.model.Role
import java.util.UUID
import javax.inject.Inject

data class SendMessageResult(
    val userMessage: MessageDomain,
    val assistantMessage: MessageDomain
)

class SendMessageUseCase @Inject constructor(
    private val messageRepository: MessageRepository,
    private val aiProviders: Map<String, @JvmSuppressWildcards AiProviderService>
) {
    suspend operator fun invoke(
        chatId: String,
        text: String,
        provider: AiProvider,
        modelId: String,
        messagesHistory: List<MessageDomain>,
        customApiKey: String
    ): SendMessageResult {
        val now = System.currentTimeMillis()

        val userMessage = MessageDomain(
            id = UUID.randomUUID().toString(),
            chatId = chatId,
            role = Role.USER,
            text = text,
            createdAt = now
        )
        messageRepository.insertMessage(userMessage)

        val providerService = aiProviders[provider.name]
            ?: throw IllegalArgumentException("No provider service for ${provider.name}")

        val result = providerService.chat(
            apiKey = customApiKey,
            modelId = modelId,
            messages = messagesHistory + userMessage
        )

        val assistantMessage = MessageDomain(
            id = UUID.randomUUID().toString(),
            chatId = chatId,
            role = Role.ASSISTANT,
            text = result.fullText,
            promptTokens = result.promptTokens,
            completionTokens = result.completionTokens,
            costUsd = result.costUsd,
            createdAt = System.currentTimeMillis()
        )
        messageRepository.insertMessage(assistantMessage)

        return SendMessageResult(userMessage, assistantMessage)
    }
}