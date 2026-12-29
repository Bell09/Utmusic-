package com.usic.player.data

import android.content.Context
import android.media.MediaMetadataRetriever
import android.net.Uri
import java.io.File

data class LocalAudioMetadata(
    val title: String?,
    val artist: String?,
    val album: String?,
    val durationMs: Long?,
    val artworkFile: File?,
)

/** Reads embedded title/artist/album/duration/artwork from a local audio file. */
object LocalMetadataReader {
    fun read(context: Context, file: File, fallbackName: String): LocalAudioMetadata {
        val retriever = MediaMetadataRetriever()
        return try {
            retriever.setDataSource(file.absolutePath)
            val title = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_TITLE)?.trim()?.takeIf { it.isNotEmpty() }
            val artist = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_ARTIST)?.trim()?.takeIf { it.isNotEmpty() }
                ?: retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_ALBUMARTIST)?.trim()?.takeIf { it.isNotEmpty() }
            val album = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_ALBUM)?.trim()?.takeIf { it.isNotEmpty() }
            val duration = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)?.toLongOrNull()?.takeIf { it > 0L }
            val artBytes = retriever.embeddedPicture
            val artFile = if (artBytes != null && artBytes.isNotEmpty()) {
                runCatching {
                    val dir = File(context.filesDir, "local_art").apply { mkdirs() }
                    val out = File(dir, "art_${file.nameWithoutExtension}.jpg")
                    out.writeBytes(artBytes)
                    out
                }.getOrNull()
            } else null
            LocalAudioMetadata(title, artist, album, duration, artFile)
        } catch (_: Exception) {
            LocalAudioMetadata(null, null, null, null, null)
        } finally {
            runCatching { retriever.release() }
        }
    }
}
