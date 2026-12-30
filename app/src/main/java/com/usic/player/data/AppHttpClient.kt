package com.usic.player.data

import okhttp3.Cache
import okhttp3.ConnectionPool
import okhttp3.Interceptor
import okhttp3.OkHttpClient
import java.io.File
import java.io.IOException
import java.util.concurrent.TimeUnit

/**
 * Shared OkHttpClient with bounded HTTP disk cache, connection pooling,
 * and conservative timeouts tuned for mobile music streaming & metadata.
 */
object AppHttpClient {
    private const val HTTP_CACHE_SIZE_BYTES = 20L * 1024L * 1024L // 20 MB

    @Volatile
    private var initializedClient: OkHttpClient? = null

    fun init(cacheDir: File) {
        if (initializedClient != null) return
        synchronized(this) {
            if (initializedClient != null) return
            val httpCacheDir = File(cacheDir, "utmusic_http_cache").apply { mkdirs() }
            val cache = runCatching { Cache(httpCacheDir, HTTP_CACHE_SIZE_BYTES) }.getOrNull()
            initializedClient = OkHttpClient.Builder()
                .connectionPool(ConnectionPool(8, 5, TimeUnit.MINUTES))
                .connectTimeout(12, TimeUnit.SECONDS)
                .readTimeout(18, TimeUnit.SECONDS)
                .writeTimeout(15, TimeUnit.SECONDS)
                .callTimeout(25, TimeUnit.SECONDS)
                .retryOnConnectionFailure(true)
                .addInterceptor(OfflineModeInterceptor)
                .apply { if (cache != null) cache(cache) }
                .build()
        }
    }

    val client: OkHttpClient
        get() = initializedClient ?: synchronized(this) {
            initializedClient ?: OkHttpClient.Builder()
                .connectionPool(ConnectionPool(6, 3, TimeUnit.MINUTES))
                .connectTimeout(12, TimeUnit.SECONDS)
                .readTimeout(18, TimeUnit.SECONDS)
                .writeTimeout(15, TimeUnit.SECONDS)
                .callTimeout(25, TimeUnit.SECONDS)
                .retryOnConnectionFailure(true)
                .addInterceptor(OfflineModeInterceptor)
                .build()
                .also { initializedClient = it }
        }

    private object OfflineModeInterceptor : Interceptor {
        override fun intercept(chain: Interceptor.Chain): okhttp3.Response {
            if (OfflineMode.enabled) throw IOException("Offline mode is enabled")
            return chain.proceed(chain.request())
        }
    }
}
