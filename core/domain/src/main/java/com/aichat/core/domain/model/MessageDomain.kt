package com.aichat.core.domain.model

import com.aichat.core.model.Role

data class MessageDomain(
    val id: String,
    val chatId: String,
    val role: Role,
    val text: String,
    val promptTokens: Int = 0,
    val completionTokens: Int = 0,
    val costUsd: Double = 0.0,
    val createdAt: Long
)