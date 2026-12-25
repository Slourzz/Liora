package com.liora.android.ai

import android.content.Context
import io.ktor.client.HttpClient
import io.ktor.client.engine.okhttp.OkHttp

class EnhancedTranslationRuntime private constructor(context: Context) {

    private val appContext = context.applicationContext

    private val httpClient = HttpClient(OkHttp) {
        followRedirects = true
    }

    val modelManager = EnhancedTranslationModelManager(
        context = appContext,
        httpClient = httpClient,
    )

    val translator = EnhancedLyricTranslator(
        context = appContext,
        modelManager = modelManager,
    )

    companion object {
        @Volatile
        private var instance: EnhancedTranslationRuntime? = null

        fun get(context: Context): EnhancedTranslationRuntime =
            instance ?: synchronized(this) {
                instance ?: EnhancedTranslationRuntime(context).also { instance = it }
            }
    }
}