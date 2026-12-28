package com.usic.player.audio

import android.net.Uri
import androidx.media3.common.C
import androidx.media3.common.util.UnstableApi
import androidx.media3.datasource.DataSource
import androidx.media3.datasource.DataSpec
import androidx.media3.datasource.TransferListener

/**
 * Reads a remote file as a series of bounded Range requests of at most [chunkSize] bytes.
 * Honors [DataSpec.position]/[DataSpec.length] and never reads past [totalLength] when known.
 */
@UnstableApi
class BoundedRangeDataSource(
    private val upstream: DataSource,
    private val chunkSize: Long,
    private val totalLength: Long?,
) : DataSource {
    private var dataSpec: DataSpec? = null
    private var offsetInSpec = 0L
    private var remaining = C.LENGTH_UNSET.toLong()
    private var chunkRequested = 0L
    private var chunkRead = 0L
    private var chunkOpen = false
    private var ended = false

    init {
        require(chunkSize > 0L) { "chunkSize must be positive" }
        require(totalLength == null || totalLength >= 0L) { "totalLength must not be negative" }
    }

    override fun addTransferListener(transferListener: TransferListener) =
        upstream.addTransferListener(transferListener)

    override fun open(dataSpec: DataSpec): Long {
        require(dataSpec.position >= 0L) { "DataSpec position must not be negative" }
        require(dataSpec.length == C.LENGTH_UNSET.toLong() || dataSpec.length >= 0L) {
            "DataSpec length must be unset or non-negative"
        }
        if (chunkOpen) {
            runCatching { upstream.close() }
            chunkOpen = false
        }
        this.dataSpec = dataSpec
        offsetInSpec = 0L
        chunkRequested = 0L
        chunkRead = 0L
        ended = false

        val available = totalLength?.let { (it - dataSpec.position).coerceAtLeast(0L) }
        remaining =
            when {
                dataSpec.length != C.LENGTH_UNSET.toLong() ->
                    available?.let { minOf(it, dataSpec.length) } ?: dataSpec.length
                available != null -> available
                else -> C.LENGTH_UNSET.toLong()
            }
        if (remaining == 0L) {
            ended = true
        } else {
            openChunk()
        }
        return remaining
    }

    private fun openChunk() {
        val spec = dataSpec ?: error("DataSource is not open")
        chunkRequested =
            if (remaining == C.LENGTH_UNSET.toLong()) chunkSize else minOf(chunkSize, remaining)
        if (chunkRequested <= 0L) {
            ended = true
            return
        }
        chunkRead = 0L
        upstream.open(spec.subrange(offsetInSpec, chunkRequested))
        chunkOpen = true
    }

    private fun closeChunk() {
        if (chunkOpen) {
            chunkOpen = false
            runCatching { upstream.close() }
        }
    }

    override fun read(buffer: ByteArray, offset: Int, length: Int): Int {
        if (length == 0) return 0
        if (ended) return C.RESULT_END_OF_INPUT
        while (!ended) {
            if (!chunkOpen) {
                openChunk()
                if (ended) return C.RESULT_END_OF_INPUT
            }
            val read = upstream.read(buffer, offset, length)
            if (read > 0) {
                chunkRead += read
                offsetInSpec += read
                if (remaining != C.LENGTH_UNSET.toLong()) {
                    remaining = (remaining - read).coerceAtLeast(0L)
                }
                if (chunkRead >= chunkRequested) {
                    closeChunk()
                }
                if (remaining == 0L) {
                    closeChunk()
                    ended = true
                }
                return read
            }
            if (read == 0) return 0

            // EOF from the current bounded request.
            closeChunk()
            if (chunkRead < chunkRequested) {
                // A short chunk means the upstream file ended early; do not issue another request.
                if (remaining != C.LENGTH_UNSET.toLong()) remaining = 0L
                ended = true
                return C.RESULT_END_OF_INPUT
            }
            if (remaining == 0L) {
                ended = true
                return C.RESULT_END_OF_INPUT
            }
            // The chunk completed exactly at the end of the upstream read; loop to open the next one.
        }
        return C.RESULT_END_OF_INPUT
    }

    override fun getUri(): Uri? = upstream.uri

    override fun getResponseHeaders(): Map<String, List<String>> = upstream.responseHeaders

    override fun close() {
        dataSpec = null
        ended = true
        closeChunk()
    }
}
