package com.aichat.core.di

import com.aichat.core.network.AiApiClient
import com.aichat.core.network.DeepSeekModelApiService
import com.aichat.core.network.ModelApiService
import com.aichat.core.network.OpenRouterModelApiService
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent
import dagger.multibindings.IntoMap
import dagger.multibindings.StringKey
import android.util.Log
import io.ktor.client.HttpClient
import io.ktor.client.plugins.contentnegotiation.ContentNegotiation
import io.ktor.client.plugins.logging.LogLevel
import io.ktor.client.plugins.logging.Logging
import io.ktor.client.plugins.logging.Logger
import io.ktor.serialization.kotlinx.json.json
import kotlinx.serialization.json.Json
import javax.inject.Singleton

@Module
@InstallIn(SingletonComponent::class)
object NetworkModule {

    @Provides
    @Singleton
    fun provideJson(): Json = Json {
        ignoreUnknownKeys = true
        isLenient = true
        coerceInputValues = true
    }

    @Provides
    @Singleton
    fun provideHttpClient(json: Json): HttpClient = HttpClient {
        install(Logging) {
            logger = object : Logger {
                override fun log(message: String) {
                    Log.d("AiApiClient", "$message")
                }
            }
            level = LogLevel.ALL
        }
        install(ContentNegotiation) {
            json(json)
        }
    }

    @Provides
    @Singleton
    fun provideAiApiClient(
        httpClient: HttpClient
    ): AiApiClient = AiApiClient(httpClient)

    @Provides
    @Singleton
    @IntoMap
    @StringKey("OPENROUTER")
    fun provideOpenRouterModelApiService(service: OpenRouterModelApiService): ModelApiService = service

    @Provides
    @Singleton
    @IntoMap
    @StringKey("DEEPSEEK")
    fun provideDeepSeekModelApiService(service: DeepSeekModelApiService): ModelApiService = service
}
