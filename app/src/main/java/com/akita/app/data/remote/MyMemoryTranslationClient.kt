package com.akita.app.data.remote

import com.akita.app.core.AkitaException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import okhttp3.HttpUrl.Companion.toHttpUrl
import okhttp3.OkHttpClient
import okhttp3.Request
import javax.inject.Inject
import javax.inject.Singleton

/**
 * MyMemory accepts anonymous requests for small segments. Lyrics are sent one distinct line at a
 * time so their original LRC timestamps remain unchanged.
 */
@Singleton
class MyMemoryTranslationClient @Inject constructor(
    private val client: OkHttpClient,
) {
    private val json = Json { ignoreUnknownKeys = true; isLenient = true }

    suspend fun translate(text: String, targetLanguage: String): String? = withContext(Dispatchers.IO) {
        if (text.isBlank() || text.toByteArray().size > MAX_SEGMENT_BYTES) return@withContext null
        val url = ENDPOINT.toHttpUrl().newBuilder()
            .addQueryParameter("q", text)
            .addQueryParameter("langpair", "autodetect|$targetLanguage")
            .build()
        val request = Request.Builder()
            .url(url)
            .header("Accept", "application/json")
            .get()
            .build()
        val body = runCatching {
            client.newCall(request).execute().use { response ->
                if (!response.isSuccessful) throw AkitaException.Http(response.code)
                response.body?.string().orEmpty()
            }
        }.getOrElse { error ->
            throw if (error is AkitaException) error else AkitaException.NoNetwork(error)
        }
        val translated = runCatching {
            json.decodeFromString(MyMemoryResponse.serializer(), body)
                .responseData
                ?.translatedText
                ?.trim()
        }.getOrElse { throw AkitaException.Extraction("Could not read the lyric translation.", it) }
        translated?.takeIf { it.isNotBlank() && !it.equals(text, ignoreCase = true) }
    }

    @Serializable
    private data class MyMemoryResponse(
        val responseData: ResponseData? = null,
    )

    @Serializable
    private data class ResponseData(
        val translatedText: String? = null,
    )

    private companion object {
        const val ENDPOINT = "https://api.mymemory.translated.net/get"
        const val MAX_SEGMENT_BYTES = 500
    }
}
