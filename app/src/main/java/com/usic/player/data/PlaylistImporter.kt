package com.usic.player.data

/** A single entry parsed from an M3U or plain-text playlist file. */
data class ImportedPlaylistEntry(
    val title: String,
    val artist: String = "",
    val url: String? = null,
    val durationMs: Long = 0L,
)

data class ImportedPlaylist(
    val name: String? = null,
    val entries: List<ImportedPlaylistEntry> = emptyList(),
)

/**
 * Parses M3U/M3U8 and plain-text playlists into artist/title entries.
 * Inspired by Metrolist's playlist import support (GPL-3.0).
 */
object PlaylistImporter {
    private const val MAX_ENTRIES = 500

    fun parse(raw: String): ImportedPlaylist {
        val lines = raw.lineSequence().map { it.trim() }.filter { it.isNotEmpty() }.toList()
        if (lines.isEmpty()) return ImportedPlaylist()

        val isM3u = lines.any { it.startsWith("#EXTM3U", ignoreCase = true) } ||
            lines.any { it.startsWith("#EXTINF", ignoreCase = true) }
        return if (isM3u) parseM3u(lines) else parsePlain(lines)
    }

    private fun parseM3u(lines: List<String>): ImportedPlaylist {
        var name: String? = null
        val entries = mutableListOf<ImportedPlaylistEntry>()
        var pendingExtInf: ImportedPlaylistEntry? = null

        for (line in lines) {
            when {
                line.startsWith("#PLAYLIST:", ignoreCase = true) -> {
                    name = line.substringAfter(':').trim().takeIf { it.isNotEmpty() }
                }
                line.startsWith("#EXTINF:", ignoreCase = true) -> {
                    val body = line.substringAfter(':')
                    val commaIdx = body.indexOf(',')
                    val durRaw = if (commaIdx >= 0) body.substring(0, commaIdx).trim() else body.trim()
                    val durationSec = durRaw.toLongOrNull()?.takeIf { it > 0L } ?: 0L
                    val display = if (commaIdx >= 0) body.substring(commaIdx + 1).trim() else ""
                    val (artist, title) = splitArtistTitle(display)
                    pendingExtInf = ImportedPlaylistEntry(
                        title = title,
                        artist = artist,
                        durationMs = durationSec * 1_000L,
                    )
                }
                line.startsWith("#") -> Unit
                else -> {
                    val pending = pendingExtInf
                    val entry = if (pending != null) {
                        pending.copy(url = line)
                    } else {
                        val (artist, title) = splitArtistTitle(line)
                        ImportedPlaylistEntry(title = title, artist = artist, url = line.takeIf { isUrl(it) })
                    }
                    if (entry.title.isNotBlank() || entry.url != null) {
                        entries.add(entry)
                        if (entries.size >= MAX_ENTRIES) break
                    }
                    pendingExtInf = null
                }
            }
        }
        return ImportedPlaylist(name = name, entries = entries)
    }

    private fun parsePlain(lines: List<String>): ImportedPlaylist {
        val entries = mutableListOf<ImportedPlaylistEntry>()
        for (line in lines) {
            if (line.startsWith("#")) continue
            val clean = line.trim().trimStart('-', '*', '•').trim()
            if (clean.isEmpty()) continue
            if (isUrl(clean)) {
                entries.add(ImportedPlaylistEntry(title = clean, url = clean))
            } else {
                val (artist, title) = splitArtistTitle(clean)
                entries.add(ImportedPlaylistEntry(title = title, artist = artist))
            }
            if (entries.size >= MAX_ENTRIES) break
        }
        return ImportedPlaylist(entries = entries)
    }

    private fun splitArtistTitle(text: String): Pair<String, String> {
        val clean = text.trim()
        val idx = clean.indexOf(" - ")
        if (idx > 0 && idx < clean.length - 3) {
            return clean.substring(0, idx).trim() to clean.substring(idx + 3).trim()
        }
        return "" to clean
    }

    private fun isUrl(value: String): Boolean =
        value.startsWith("http://", ignoreCase = true) ||
            value.startsWith("https://", ignoreCase = true) ||
            value.startsWith("file://", ignoreCase = true)
}
