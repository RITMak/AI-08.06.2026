package com.aichat.core.domain.service

data class ChatResult(
    val fullText: String,
    val promptTokens: Int,
    val completionTokens: Int,
    val costUsd: Double
)