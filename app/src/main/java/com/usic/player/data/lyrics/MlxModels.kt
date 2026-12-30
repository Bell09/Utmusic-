/*
 * Metrolist Project (C) 2026
 * Licensed under GPL-3.0 | See git history for contributors
 */
package com.usic.player.data.lyrics

import kotlinx.serialization.Serializable
import kotlinx.serialization.Transient

@Serializable
data class WordTimestamp(
    val text: String,
    val startTime: Double,
    val endTime: Double,
    val hasTrailingSpace: Boolean = true,
    val isBackground: Boolean = false,
    val isLineTimed: Boolean = false,
    @Transient val romanizationPending: Boolean = false,
)

@Serializable
data class LyricsEntry(
    val time: Long,
    val text: String,
    val words: List<WordTimestamp>? = null,
    val agent: String? = null,
    val endTime: Long? = null,
    val isBackground: Boolean = false,
    val translatedText: String? = null,
    val romanizedText: String? = null,
    val romanizedWords: List<WordTimestamp>? = null,
    val songPart: String? = null,
    val backgroundText: String? = null,
    val backgroundTranslatedText: String? = null,
    val translationLanguage: String? = null,
    val translationMode: String = "Literal",
    @Transient val isAiTranslation: Boolean = false,
) : Comparable<LyricsEntry> {
    val hasTranslation: Boolean get() = !translatedText.isNullOrBlank() || !backgroundTranslatedText.isNullOrBlank()

    override fun compareTo(other: LyricsEntry): Int = (time - other.time).toInt()
}

enum class AgentType {
    PERSON,
    GROUP,
    OTHER,
    ;

    companion object {
        fun fromString(value: String): AgentType =
            when (value.trim().lowercase()) {
                "group" -> GROUP
                "other" -> OTHER
                else -> PERSON
            }
    }
}

@Serializable
data class AgentInfo(
    val id: String,
    val type: AgentType,
    val name: String? = null,
    val color: String? = null,
)

@Serializable
data class MlxMeta(
    val version: String = "1.0",
    val lyricSource: String? = null,
    val lastFetched: String? = null,
    val ignoreRetiming: Boolean = false,
    val provider: String? = null,
    val subprovider: String? = null,
    val sourceFormat: String? = null,
    val syncType: String? = null,
    val sourceId: String? = null,
    val curator: String? = null,
    val lyricsCurator: String? = null,
    val lyricsCuratorId: String? = null,
    val copyright: String? = null,
)

@Serializable
data class MlxSong(
    val title: String? = null,
    val artist: String? = null,
    val youtubeId: String? = null,
    val songwriters: List<String> = emptyList(),
    val album: String? = null,
    val durationMs: Long? = null,
    val isrc: String? = null,
    val platformId: String? = null,
    val language: String? = null,
    val romanizationLanguage: String? = null,
    val translationLanguage: String? = null,
)

@Serializable
data class MlxColors(
    val background: String? = null,
    val text: String? = null,
    val highlight: String? = null,
)

@Serializable
data class MlxSongPart(
    val name: String,
    val startMs: Long,
    val endMs: Long? = null,
)

data class MlxDocument(
    val meta: MlxMeta = MlxMeta(),
    val song: MlxSong = MlxSong(),
    val agents: Map<String, AgentInfo> = emptyMap(),
    val lines: List<LyricsEntry> = emptyList(),
    val songParts: List<MlxSongPart> = emptyList(),
    val colors: MlxColors? = null,
)

