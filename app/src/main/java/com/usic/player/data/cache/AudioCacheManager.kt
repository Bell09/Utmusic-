package com.usic.player.data.cache

import android.content.Context
import com.usic.player.data.AppHttpClient
import com.usic.player.data.ytm.ResolvedStream
import com.usic.player.data.ytm.SabrStreamHandle
import com.usic.player.data.ytm.StreamTransport
import com.usic.player.model.Track
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.collect
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable
import kotlinx.serialization.decodeFromString
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import okhttp3.CacheControl
import okhttp3.Request
import java.io.File
import java.io.IOException
import java.io.RandomAccessFile
import java.security.MessageDigest

@Serializable
data class AudioCacheEntry(
    val track: Track,
    val fileName: String,
    val bytes: Long,
    val mimeType: String = "audio/mp4",
    val savedAtMs: Long = System.currentTimeMillis(),
    val downloaded: Boolean = false,
    val provider: String = "",
)

@Serializable
private data class AudioCacheIndex(
    val entries: Map<String, AudioCacheEntry> = emptyMap(),
)

/**
 * Unified on-device audio store for playback read-through caching and explicit downloads.
 * Files live in filesDir/audio_cache with a small JSON index; cache entries are evicted by
 * LRU against the configured limit while user downloads are never evicted automatically.
 */
class AudioCacheManager(context: Context) {
    private val appContext = context.applicationContext
    private val dir = File(appContext.filesDir, "audio_cache")
    private val indexFile = File(dir, "index.json")
    private val json = Json { ignoreUnknownKeys = true; encodeDefaults = true }
    private val lock = Any()
    private var loaded = false
    private var index = AudioCacheIndex()

    @Volatile
    var cacheLimitBytes: Long = 512L * 1024L * 1024L

    private fun ensureLoadedLocked() {
        if (loaded) return
        loaded = true
        runCatching {
            dir.mkdirs()
            if (indexFile.exists()) {
                index = json.decodeFromString<AudioCacheIndex>(indexFile.readText())
            }
        }
    }

    private fun saveLocked() {
        runCatching {
            dir.mkdirs()
            val tmp = File(dir, "index.json.tmp")
            tmp.writeText(json.encodeToString(index))
            if (!tmp.renameTo(indexFile)) {
                indexFile.writeText(tmp.readText())
                tmp.delete()
            }
        }
    }

    fun findFile(trackId: String): File? = synchronized(lock) {
        ensureLoadedLocked()
        val entry = index.entries[trackId] ?: return@synchronized null
        val file = File(dir, entry.fileName)
        if (file.exists() && file.length() > 0L) file else null
    }

    fun findEntry(trackId: String): AudioCacheEntry? = synchronized(lock) {
        ensureLoadedLocked()
        index.entries[trackId]
    }

    fun cachedTracks(): List<Track> = synchronized(lock) {
        ensureLoadedLocked()
        index.entries.values.sortedByDescending { it.savedAtMs }.map { it.track }
    }

    fun downloadedTracks(): List<Track> = synchronized(lock) {
        ensureLoadedLocked()
        index.entries.values.filter { it.downloaded }.sortedByDescending { it.savedAtMs }.map { it.track }
    }

    fun downloadedIds(): Set<String> = synchronized(lock) {
        ensureLoadedLocked()
        index.entries.values.filter { it.downloaded }.map { it.track.id }.toSet()
    }

    fun cacheCount(): Int = synchronized(lock) {
        ensureLoadedLocked()
        index.entries.size
    }

    fun cacheBytes(): Long = synchronized(lock) {
        ensureLoadedLocked()
        index.entries.values.filter { !it.downloaded }.sumOf { it.bytes }
    }

    fun downloadCount(): Int = synchronized(lock) {
        ensureLoadedLocked()
        index.entries.values.count { it.downloaded }
    }

    fun downloadBytes(): Long = synchronized(lock) {
        ensureLoadedLocked()
        index.entries.values.filter { it.downloaded }.sumOf { it.bytes }
    }

    fun setCacheLimitMb(mb: Int) {
        cacheLimitBytes = mb.coerceIn(64, 8192).toLong() * 1024L * 1024L
        synchronized(lock) {
            ensureLoadedLocked()
            evictCacheLocked()
            saveLocked()
        }
    }

    suspend fun downloadStream(
        track: Track,
        stream: ResolvedStream,
        downloaded: Boolean,
        provider: String = "YouTube Music",
        onProgress: (Float) -> Unit = {},
    ): Result<File> {
        val sabr = stream.sabr
        return when {
            sabr != null -> downloadFromSabr(track, sabr, stream.mimeType, downloaded, provider, onProgress)
            stream.transport == StreamTransport.HLS -> Result.failure(IOException("HLS streams are not cached as files."))
            else -> downloadFromUrl(
                track = track,
                url = stream.audioUrl,
                headers = stream.requestHeaders,
                mimeType = stream.mimeType,
                downloaded = downloaded,
                provider = provider,
                rangeChunkBytes = stream.rangeChunkBytes,
                contentLength = stream.contentLength,
                onProgress = onProgress,
            )
        }
    }

    suspend fun downloadFromUrl(
        track: Track,
        url: String,
        headers: Map<String, String> = emptyMap(),
        mimeType: String = "audio/mp4",
        downloaded: Boolean = false,
        provider: String = "",
        rangeChunkBytes: Long? = null,
        contentLength: Long? = null,
        onProgress: (Float) -> Unit = {},
    ): Result<File> = withContext(Dispatchers.IO) {
        runCatching {
            dir.mkdirs()
            val tmp = File(dir, "tmp_${System.nanoTime()}_${safeBase(track.id)}.${mimeExt(mimeType)}")
            try {
                if (rangeChunkBytes != null && rangeChunkBytes > 0L) {
                    writeChunked(tmp, url, headers, rangeChunkBytes, contentLength, onProgress)
                } else {
                    writeWhole(tmp, url, headers, onProgress)
                }
                if (!tmp.exists() || tmp.length() <= 0L) throw IOException("Empty audio response")
                register(track, tmp, mimeType, downloaded, provider)
            } catch (e: Throwable) {
                tmp.delete()
                throw e
            }
        }
    }

    private fun writeWhole(target: File, url: String, headers: Map<String, String>, onProgress: (Float) -> Unit) {
        val builder = Request.Builder()
            .url(url)
            .cacheControl(CacheControl.Builder().noStore().build())
        headers.forEach { (k, v) -> builder.header(k, v) }
        AppHttpClient.client.newCall(builder.build()).execute().use { res ->
            if (!res.isSuccessful) throw IOException("Download failed with HTTP ${res.code}")
            val body = res.body ?: throw IOException("Download returned an empty body")
            val total = body.contentLength()
            var written = 0L
            body.byteStream().use { input ->
                target.outputStream().use { output ->
                    val buffer = ByteArray(64 * 1024)
                    while (true) {
                        val read = input.read(buffer)
                        if (read < 0) break
                        output.write(buffer, 0, read)
                        written += read
                        if (total > 0L) onProgress((written.toFloat() / total.toFloat()).coerceIn(0f, 1f))
                    }
                }
            }
            onProgress(1f)
        }
    }

    private fun writeChunked(
        target: File,
        url: String,
        headers: Map<String, String>,
        chunkBytes: Long,
        contentLength: Long?,
        onProgress: (Float) -> Unit,
    ) {
        var start = 0L
        var totalWritten = 0L
        val expected = contentLength?.takeIf { it > 0L }
        target.outputStream().use { output ->
            while (true) {
                if (expected != null && start >= expected) break
                val end = if (expected != null) minOf(start + chunkBytes - 1L, expected - 1L) else start + chunkBytes - 1L
                val builder = Request.Builder()
                    .url(url)
                    .header("Range", "bytes=$start-$end")
                    .cacheControl(CacheControl.Builder().noStore().build())
                headers.forEach { (k, v) ->
                    if (!k.equals("Range", ignoreCase = true)) builder.header(k, v)
                }
                var received = 0L
                AppHttpClient.client.newCall(builder.build()).execute().use { res ->
                    if (!res.isSuccessful && res.code != 206) throw IOException("Download failed with HTTP ${res.code}")
                    val body = res.body ?: throw IOException("Download returned an empty body")
                    body.byteStream().use { input ->
                        val buffer = ByteArray(64 * 1024)
                        while (true) {
                            val read = input.read(buffer)
                            if (read < 0) break
                            output.write(buffer, 0, read)
                            received += read
                            totalWritten += read
                            if (expected != null) {
                                onProgress((totalWritten.toFloat() / expected.toFloat()).coerceIn(0f, 1f))
                            }
                        }
                    }
                }
                if (received <= 0L) break
                start += received
                if (expected == null && received < (end - (start - received) + 1L)) break
                if (expected != null && received < chunkBytes && start < expected) break
            }
        }
        onProgress(if (expected != null) 1f else 0f)
    }

    suspend fun downloadFromSabr(
        track: Track,
        handle: SabrStreamHandle,
        mimeType: String = "audio/mp4",
        downloaded: Boolean = false,
        provider: String = "YouTube Music",
        onProgress: (Float) -> Unit = {},
    ): Result<File> = withContext(Dispatchers.IO) {
        runCatching {
            dir.mkdirs()
            val tmp = File(dir, "tmp_${System.nanoTime()}_${safeBase(track.id)}.${mimeExt(mimeType)}")
            val raf = RandomAccessFile(tmp, "rw")
            try {
                var maxEnd = 0L
                val expected = handle.bootstrap.contentLengthBytes?.takeIf { it > 0L }
                handle.chunkFlow(0L) { 0L }.collect { chunk ->
                    val data = chunk.data
                    if (data.isNotEmpty()) {
                        val pos = chunk.startRange.coerceAtLeast(0L)
                        raf.seek(pos)
                        raf.write(data)
                        maxEnd = maxOf(maxEnd, pos + data.size.toLong(), chunk.endRangeExclusive)
                        if (expected != null) onProgress((maxEnd.toFloat() / expected.toFloat()).coerceIn(0f, 1f))
                    }
                }
                raf.setLength(maxEnd)
            } finally {
                runCatching { raf.close() }
            }
            if (!tmp.exists() || tmp.length() <= 0L) throw IOException("SABR download returned no media")
            register(track, tmp, mimeType, downloaded, provider)
        }
    }

    private fun register(
        track: Track,
        temp: File,
        mimeType: String,
        downloaded: Boolean,
        provider: String,
    ): File = synchronized(lock) {
        ensureLoadedLocked()
        dir.mkdirs()
        val existing = index.entries[track.id]
        if (existing != null && existing.downloaded && !downloaded) {
            temp.delete()
            return@synchronized File(dir, existing.fileName)
        }
        val fileName = "${safeBase(track.id)}.${mimeExt(mimeType)}"
        val target = File(dir, fileName)
        if (target.exists() && target != temp) target.delete()
        if (!temp.renameTo(target)) {
            temp.copyTo(target, overwrite = true)
            temp.delete()
        }
        val entry = AudioCacheEntry(
            track = track,
            fileName = fileName,
            bytes = target.length(),
            mimeType = mimeType,
            savedAtMs = System.currentTimeMillis(),
            downloaded = downloaded,
            provider = provider,
        )
        index = index.copy(entries = index.entries + (track.id to entry))
        evictCacheLocked()
        saveLocked()
        target
    }

    private fun evictCacheLocked() {
        val cacheEntries = index.entries.values.filter { !it.downloaded }
        if (cacheEntries.sumOf { it.bytes } <= cacheLimitBytes) return
        val mutable = index.entries.toMutableMap()
        var total = cacheEntries.sumOf { it.bytes }
        for (old in cacheEntries.sortedBy { it.savedAtMs }) {
            if (total <= cacheLimitBytes) break
            mutable.remove(old.track.id)
            total -= old.bytes
            runCatching { File(dir, old.fileName).delete() }
        }
        index = index.copy(entries = mutable)
    }

    fun remove(trackId: String): Boolean = synchronized(lock) {
        ensureLoadedLocked()
        val existing = index.entries[trackId] ?: return@synchronized false
        runCatching { File(dir, existing.fileName).delete() }
        index = index.copy(entries = index.entries - trackId)
        saveLocked()
        true
    }

    fun clearCache(): Int = synchronized(lock) {
        ensureLoadedLocked()
        val cacheEntries = index.entries.values.filter { !it.downloaded }
        cacheEntries.forEach { runCatching { File(dir, it.fileName).delete() } }
        val remaining = index.entries.filterValues { it.downloaded }
        index = index.copy(entries = remaining)
        saveLocked()
        cacheEntries.size
    }

    fun clearDownloads(): Int = synchronized(lock) {
        ensureLoadedLocked()
        val downloads = index.entries.values.filter { it.downloaded }
        downloads.forEach { runCatching { File(dir, it.fileName).delete() } }
        val remaining = index.entries.filterValues { !it.downloaded }
        index = index.copy(entries = remaining)
        saveLocked()
        downloads.size
    }

    fun clearAll() {
        synchronized(lock) {
            ensureLoadedLocked()
            index.entries.values.forEach { runCatching { File(dir, it.fileName).delete() } }
            index = AudioCacheIndex()
            saveLocked()
        }
    }

    private fun safeBase(trackId: String): String {
        val digest = MessageDigest.getInstance("SHA-1").digest(trackId.toByteArray(Charsets.UTF_8))
        return digest.take(10).joinToString("") { "%02x".format(it) }
    }

    private fun mimeExt(mimeType: String): String = when {
        mimeType.contains("webm", true) -> "webm"
        mimeType.contains("mpeg", true) || mimeType.contains("mp3", true) -> "mp3"
        mimeType.contains("ogg", true) || mimeType.contains("opus", true) -> "ogg"
        mimeType.contains("flac", true) -> "flac"
        mimeType.contains("wav", true) -> "wav"
        mimeType.contains("m4a", true) || mimeType.contains("mp4", true) -> "m4a"
        else -> "audio"
    }
}
