/*
 * Metrolist Project (C) 2026
 * Licensed under GPL-3.0 | See git history for contributors
 *
 * OkHttp transport for Utmusic lyrics lookups.
 */
package com.usic.player.data.lyrics

import com.usic.player.data.AppHttpClient
import kotlinx.coroutines.delay
import kotlinx.coroutines.suspendCancellableCoroutine
import okhttp3.Call
import okhttp3.Callback
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody
import okhttp3.RequestBody.Companion.toRequestBody
import okhttp3.Response
import java.io.IOException
import java.time.ZoneOffset
import java.time.ZonedDateTime
import java.time.format.DateTimeFormatter
import java.util.Locale
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException

internal data class LyricsHttpResponse(
    val status: Int,
    val headers: Map<String, String>,
    val body: String?,
)

internal class LyricsHttpStatusException(val statusCode: Int) : IllegalStateException("Lyrics request failed with HTTP $statusCode")

internal object LyricsHttp {
    private val JSON_MEDIA = "application/json; charset=utf-8".toMediaType()

    private suspend fun call(client: OkHttpClient, request: Request): Response =
        suspendCancellableCoroutine { cont ->
            val call = client.newCall(request)
            cont.invokeOnCancellation {
                try {
                    call.cancel()
                } catch (_: Throwable) {
                }
            }
            call.enqueue(
                object : Callback {
                    override fun onFailure(call: Call, e: IOException) {
                        if (cont.isActive) cont.resumeWithException(e)
                    }

                    override fun onResponse(call: Call, response: Response) {
                        if (cont.isActive) {
                            cont.resume(response)
                        } else {
                            try {
                                response.close()
                            } catch (_: Throwable) {
                            }
                        }
                    }
                },
            )
        }

    private fun Response.headerMap(): Map<String, String> {
        val out = mutableMapOf<String, String>()
        for (name in headers.names()) {
            val value = headers[name] ?: continue
            out[name.lowercase(Locale.US)] = value
        }
        return out
    }

    private suspend fun executeRaw(
        client: OkHttpClient,
        request: Request,
        maxBytes: Int,
    ): LyricsHttpResponse {
        call(client, request).use { response ->
            val headers = response.headerMap()
            val bytes = response.body.bytes()
            if (bytes.size > maxBytes) return LyricsHttpResponse(response.code, headers, null)
            return LyricsHttpResponse(response.code, headers, bytes.toString(Charsets.UTF_8))
        }
    }

    suspend fun get(
        url: String,
        headers: Map<String, String> = emptyMap(),
        maxBytes: Int = 1024 * 1024,
        singleAttempt: Boolean = false,
        client: OkHttpClient = AppHttpClient.client,
        userAgent: String = "UsicAndroid/1.0",
    ): String? {
        val builder = Request.Builder().url(url).get().header("User-Agent", userAgent)
        headers.forEach { (k, v) -> builder.header(k, v) }
        val request = builder.build()
        var waitedMs = 0L
        for (attempt in 0..2) {
            val response = executeRaw(client, request, maxBytes)
            if (response.status == 503 && !singleAttempt && attempt < 2) {
                val retryAfter = response.headers["retry-after"]
                val seconds = retryAfter?.trim()?.toLongOrNull()
                val requestedDelay =
                    if (seconds != null) {
                        if (seconds !in 0..5) throw LyricsHttpStatusException(503)
                        seconds * 1_000L
                    } else {
                        if (!retryAfter.isNullOrBlank() && retryAfter.all { it.isDigit() }) {
                            throw LyricsHttpStatusException(503)
                        }
                        parseRetryAfter(retryAfter) ?: 0L
                    }
                val waitMs = maxOf(500L shl attempt, requestedDelay)
                if (waitMs > 5_000L - waitedMs) throw LyricsHttpStatusException(503)
                delay(waitMs)
                waitedMs += waitMs
                continue
            }
            if (response.status == 404 || response.status == 204) return null
            if (response.status !in 200..299) throw LyricsHttpStatusException(response.status)
            return response.body ?: error("Lyrics response exceeds size limit")
        }
        error("Lyrics retry budget exhausted")
    }

    suspend fun getJson(
        url: String,
        headers: Map<String, String> = emptyMap(),
        maxBytes: Int = 1024 * 1024,
        singleAttempt: Boolean = false,
        client: OkHttpClient = AppHttpClient.client,
        userAgent: String = "UsicAndroid/1.0",
    ): String? = get(url, headers, maxBytes, singleAttempt, client, userAgent)

    suspend fun postRaw(
        url: String,
        body: String,
        headers: Map<String, String> = emptyMap(),
        maxBytes: Int = 8 * 1024 * 1024,
        client: OkHttpClient = AppHttpClient.client,
        followRedirects: Boolean = true,
    ): LyricsHttpResponse {
        val builder = Request.Builder().url(url).post(body.toRequestBody(JSON_MEDIA))
        headers.forEach { (k, v) -> builder.header(k, v) }
        val effectiveClient =
            if (followRedirects) client else client.newBuilder().followRedirects(false).build()
        return executeRaw(effectiveClient, builder.build(), maxBytes)
    }

    suspend fun getRaw(
        url: String,
        headers: Map<String, String> = emptyMap(),
        maxBytes: Int = 1024 * 1024,
        client: OkHttpClient = AppHttpClient.client,
        userAgent: String = "UsicAndroid/1.0",
    ): LyricsHttpResponse {
        val builder = Request.Builder().url(url).get().header("User-Agent", userAgent)
        headers.forEach { (k, v) -> builder.header(k, v) }
        return executeRaw(client, builder.build(), maxBytes)
    }
}

internal fun parseRetryAfter(value: String?): Long? {
    val text = value?.trim().orEmpty()
    text.toLongOrNull()?.let { return it.coerceAtLeast(0L) * 1000L }
    val parts = text.split(' ')
    if (parts.size != 6 || parts[5] != "GMT") return null
    val months = listOf("Jan", "Feb", "Mar", "Apr", "May", "Jun", "Jul", "Aug", "Sep", "Oct", "Nov", "Dec")
    val month = months.indexOf(parts[2]).takeIf { it >= 0 } ?: return null
    val time = parts[4].split(':').map { it.toIntOrNull() ?: return null }
    if (time.size != 3) return null
    val target =
        runCatching {
            ZonedDateTime.of(
                parts[3].toInt(),
                month + 1,
                parts[1].toInt(),
                time[0],
                time[1],
                time[2],
                0,
                ZoneOffset.UTC,
            ).toInstant().toEpochMilli()
        }.getOrNull() ?: return null
    return (target - System.currentTimeMillis()).coerceAtLeast(0L)
}

internal fun formatRetryAfterGmt(epochMs: Long): String =
    DateTimeFormatter.RFC_1123_DATE_TIME.withLocale(Locale.US).format(
        ZonedDateTime.ofInstant(java.time.Instant.ofEpochMilli(epochMs), ZoneOffset.UTC),
    )
