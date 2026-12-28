package com.usic.player.audio

import android.net.Uri
import androidx.media3.common.C
import androidx.media3.common.util.UnstableApi
import androidx.media3.datasource.BaseDataSource
import androidx.media3.datasource.DataSpec

/**
 * Media3 DataSource adapter over [SabrInputStream]. Closing the DataSource ends the current
 * Media3 transfer but keeps the SABR input alive for seeks and subsequent opens.
 */
@UnstableApi
class SabrDataSource(
    private val source: SabrInputStream,
) : BaseDataSource(/* isNetwork = */ true) {
    private var opened = false
    private var uri = Uri.EMPTY
    private var readPosition = 0L
    private var bytesRemaining = C.LENGTH_UNSET.toLong()

    override fun open(dataSpec: DataSpec): Long {
        uri = dataSpec.uri
        transferInitializing(dataSpec)
        source.seekToMediaPosition(dataSpec.position)
        readPosition = dataSpec.position
        val available = source.mediaSize?.minus(dataSpec.position)?.coerceAtLeast(0L)
        bytesRemaining =
            when {
                dataSpec.length != C.LENGTH_UNSET.toLong() ->
                    available?.let { minOf(it, dataSpec.length) } ?: dataSpec.length
                available != null -> available
                else -> C.LENGTH_UNSET.toLong()
            }
        opened = true
        transferStarted(dataSpec)
        return bytesRemaining
    }

    override fun read(
        buffer: ByteArray,
        offset: Int,
        length: Int,
    ): Int {
        if (length == 0) return 0
        if (bytesRemaining == 0L) return C.RESULT_END_OF_INPUT
        val requested =
            if (bytesRemaining == C.LENGTH_UNSET.toLong()) {
                length
            } else {
                minOf(length.toLong(), bytesRemaining).toInt()
            }
        val count = source.readAtMediaPosition(readPosition, buffer, offset, requested)
        if (count <= 0) return C.RESULT_END_OF_INPUT
        readPosition += count
        if (bytesRemaining != C.LENGTH_UNSET.toLong()) bytesRemaining -= count
        bytesTransferred(count)
        return count
    }

    override fun close() {
        if (opened) {
            opened = false
            transferEnded()
        }
    }

    override fun getUri(): Uri = uri
}
