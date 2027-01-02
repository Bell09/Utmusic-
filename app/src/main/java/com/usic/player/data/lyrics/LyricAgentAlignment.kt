/*
 * Metrolist Project (C) 2026
 * Licensed under GPL-3.0 | See git history for contributors
 *
 * Ported from Metrolist's LyricsUtils.assignLineAlignments: singer-aware per-line lyric
 * alignment used for duets, groups/choirs and background vocals.
 */

package com.usic.player.data.lyrics

import com.usic.player.model.LyricLine
import com.usic.player.model.LyricsAlignment

/**
 * Resolves the horizontal [LyricsAlignment] of every lyric line from its singer/agent tag.
 *
 * - Group/choir agents are centered.
 * - Person agents alternate start/end whenever the singer changes (duet call-and-response).
 * - "Other" agents (backing vocals) anchor to one side.
 * - Untagged lines use [base].
 *
 * Mirrors Metrolist's correction pass: with a single singer, or when nearly every tagged line
 * lands on the end side, tagged lines collapse back to [base] (single singer) or are flipped
 * (multiple singers) so the layout never looks one-sided/broken.
 */
fun assignLyricLineAlignments(
    lyrics: List<LyricLine>,
    agents: Map<String, AgentInfo>,
    respectAgentPositioning: Boolean = true,
    base: LyricsAlignment = LyricsAlignment.CENTER,
): Map<Int, LyricsAlignment> {
    val assignments = mutableMapOf<Int, LyricsAlignment>()
    var currentSideIsLeft = true
    var lastPersonId: String? = null
    var multipleSingers = false
    var rightCount = 0
    var totalCount = 0

    lyrics.forEachIndexed { index, line ->
        val singerId = line.agent
        var textAlign: LyricsAlignment

        if (singerId != null) {
            val agentInfo = agents[singerId]
            val type =
                when {
                    agentInfo?.type == AgentType.GROUP -> "group"
                    agentInfo?.type == AgentType.OTHER -> "other"
                    agentInfo != null -> "person"
                    singerId == "v1000" || singerId.startsWith("g") -> "group"
                    singerId == "v2000" || singerId.startsWith("o") -> "other"
                    else -> "person"
                }

            textAlign =
                when {
                    type == "group" -> LyricsAlignment.CENTER

                    !respectAgentPositioning -> base

                    else -> {
                        if (lastPersonId == null) {
                            currentSideIsLeft = type != "other"
                        } else if (singerId != lastPersonId) {
                            multipleSingers = true
                            currentSideIsLeft = !currentSideIsLeft
                        }
                        lastPersonId = singerId
                        if (currentSideIsLeft) LyricsAlignment.START else LyricsAlignment.END
                    }
                }
        } else {
            textAlign = base
        }

        if (singerId != null && textAlign != LyricsAlignment.CENTER) {
            totalCount++
            if (textAlign == LyricsAlignment.END) rightCount++
        }
        assignments[index] = textAlign
    }

    if (respectAgentPositioning &&
        totalCount > 0 &&
        (!multipleSingers || rightCount.toFloat() / totalCount >= 0.85f)
    ) {
        assignments.keys.forEach { idx ->
            if (lyrics[idx].agent == null) return@forEach
            assignments[idx] =
                when (assignments[idx]) {
                    LyricsAlignment.START ->
                        if (multipleSingers) LyricsAlignment.END else base
                    LyricsAlignment.END ->
                        if (multipleSingers) LyricsAlignment.START else base
                    else -> assignments[idx]!!
                }
        }
    }

    return assignments
}
