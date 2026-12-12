package com.akita.app.data.remote

import okhttp3.MediaType.Companion.toMediaTypeOrNull
import okhttp3.OkHttpClient
import okhttp3.RequestBody.Companion.toRequestBody
import org.schabi.newpipe.extractor.downloader.Downloader
import org.schabi.newpipe.extractor.downloader.Request
import org.schabi.newpipe.extractor.downloader.Response

/**
 * NewPipeExtractor used to ship its own HTTP stack assumptions; it now asks the host app for a
 * [Downloader]. This is the only networking bridge between Akitafy and the extractor.
 */
internal class OkHttpDownloader(
    private val client: OkHttpClient,
) : Downloader() {

    override fun execute(request: Request): Response {
        val contentType = request.headers()["Content-Type"]?.firstOrNull()
        val body = request.dataToSend()?.toRequestBody(contentType?.toMediaTypeOrNull())
        val builder = okhttp3.Request.Builder()
            .url(request.url())
            .method(request.httpMethod(), body)

        request.headers().forEach { (name, values) ->
            if (!name.equals("Content-Length", ignoreCase = true)) {
                values.forEach { value -> builder.addHeader(name, value) }
            }
        }
        if (request.headers()["User-Agent"].isNullOrEmpty()) {
            builder.header("User-Agent", USER_AGENT)
        }

        client.newCall(builder.build()).execute().use { response ->
            val text = try {
                response.body?.string().orEmpty()
            } catch (_: Exception) {
                ""
            }
            return Response(
                response.code,
                response.message,
                response.headers.toMultimap(),
                text,
                response.request.url.toString(),
            )
        }
    }

    companion object {
        const val USER_AGENT =
            "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 " +
                "(KHTML, like Gecko) Chrome/124.0.0.0 Safari/537.36"
    }
}
