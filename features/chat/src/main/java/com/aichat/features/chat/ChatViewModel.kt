package com.aichat.features.chat

import android.util.Log
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.aichat.core.data.datastore.SettingsDataStore
import com.aichat.core.domain.model.ChatDomain
import com.aichat.core.domain.model.MessageDomain
import com.aichat.core.domain.repository.ChatRepository
import com.aichat.core.domain.repository.MessageRepository
import com.aichat.core.domain.repository.ModelRepository
import com.aichat.core.domain.usecase.SendMessageUseCase
import com.aichat.core.model.AiProvider
import com.aichat.core.model.Role
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import java.util.UUID
import javax.inject.Inject

@HiltViewModel
class ChatViewModel @Inject constructor(
    private val chatRepository: ChatRepository,
    private val messageRepository: MessageRepository,
    private val modelRepository: ModelRepository,
    private val sendMessageUseCase: SendMessageUseCase,
    private val settingsDataStore: SettingsDataStore
) : ViewModel() {

    private val _uiState = MutableStateFlow(ChatUiState())
    val uiState: StateFlow<ChatUiState> = _uiState.asStateFlow()

    private var currentChat: ChatDomain? = null
    private var userMessageText: String = ""

    fun loadChat(chatId: String) {
        viewModelScope.launch {
            val chat = chatRepository.getChatById(chatId) ?: return@launch
            currentChat = chat

            val selectedModel = modelRepository.getSelectedModel().first()
            val modelName = selectedModel?.name ?: chat.modelId

            combine(
                messageRepository.getMessagesByChatId(chatId),
                modelRepository.getSelectedModel()
            ) { messages, _ ->
                val totalTokens = messages.sumOf { it.promptTokens + it.completionTokens }
                val totalCost = messages.sumOf { it.costUsd }

                _uiState.value.copy(
                    messages = messages,
                    modelName = modelName,
                    totalTokens = totalTokens,
                    totalCost = totalCost
                )
            }.collect { state ->
                _uiState.value = state
            }
        }
    }

    fun updateMessageText(text: String) {
        userMessageText = text
    }

    fun sendMessage() {
        val text = userMessageText.trim()
        if (text.isEmpty() || currentChat == null) return

        val chat = currentChat!!
        _uiState.value = _uiState.value.copy(isLoading = true, error = null)

        viewModelScope.launch {
            try {
                // Add user message immediately
                val userMsg = MessageDomain(
                    id = UUID.randomUUID().toString(),
                    chatId = chat.id,
                    role = Role.USER,
                    text = text,
                    createdAt = System.currentTimeMillis()
                )
                _uiState.value = _uiState.value.copy(
                    messages = _uiState.value.messages + userMsg
                )

                // Generate chat title from first message if still default
                val currentTitle = chatRepository.getChatById(chat.id)?.title
                if (currentTitle == "New Chat") {
                    val title = text.take(50).replace("\n", " ")
                    chatRepository.updateChatTitle(chat.id, title)
                }

                // Load messages history
                val history = messageRepository.getMessagesByChatId(chat.id).first()

                // Get custom API key from settings
                val customApiKey = when (chat.provider) {
                    AiProvider.OPENROUTER -> settingsDataStore.openRouterApiKey.first() ?: ""
                    AiProvider.DEEPSEEK -> settingsDataStore.deepSeekApiKey.first() ?: ""
                }

                // Send request and wait for full response
                val result = sendMessageUseCase(
                    chatId = chat.id,
                    text = text,
                    provider = chat.provider,
                    modelId = chat.modelId,
                    messagesHistory = history,
                    customApiKey = customApiKey
                )

                // Streaming animation: type text character by character
                val fullText = result.assistantMessage.text
                _uiState.value = _uiState.value.copy(
                    messages = _uiState.value.messages + result.assistantMessage.copy(text = ""),
                    isLoading = false
                )

                for (i in fullText.indices) {
                    val partial = fullText.substring(0, i + 1)
                    val msgs = _uiState.value.messages.toMutableList()
                    msgs[msgs.lastIndex] = result.assistantMessage.copy(text = partial)
                    _uiState.value = _uiState.value.copy(messages = msgs, streamingText = partial)
                    delay(25)
                }

                // Finalize with original message
                val msgs = _uiState.value.messages.toMutableList()
                msgs[msgs.lastIndex] = result.assistantMessage
                _uiState.value = _uiState.value.copy(messages = msgs, streamingText = null)
                userMessageText = ""
            } catch (e: Exception) {
                Log.e("ChatViewModel", "sendMessage failed", e)
                _uiState.value = _uiState.value.copy(
                    isLoading = false,
                    error = e.message ?: "Unknown error"
                )
            }
        }
    }
}