package com.usic.player.data.ytm

import android.content.Context
import com.metrolist.innertubex.cipher.PlayerConfigRepository

/**
 * Lets InnerTubeX download the hints it needs to decode YouTube's current player, the same
 * registry Metrolist uses (adapted from MetrolistPlayerConfigRepository, GPL-3.0).
 */
internal class UtmusicPlayerConfigRepository(context: Context) : PlayerConfigRepository {
    private val prefs = context.getSharedPreferences("player_config", Context.MODE_PRIVATE)

    override val enabled: Boolean = true
    override val sourceUrl: String = URL
    override val defaultSourceUrl: String = URL

    override var cachedJson: String
        get() = prefs.getString("json", "").orEmpty()
        set(value) = prefs.edit().putString("json", value).apply()

    override var cachedAtMs: Long
        get() = prefs.getLong("at", 0L)
        set(value) = prefs.edit().putLong("at", value).apply()

    override var cachedSourceUrl: String
        get() = prefs.getString("source", "").orEmpty()
        set(value) = prefs.edit().putString("source", value).apply()

    override var cachedEtag: String
        get() = prefs.getString("etag", "").orEmpty()
        set(value) = prefs.edit().putString("etag", value).apply()

    private companion object {
        const val URL =
            "https://raw.githubusercontent.com/MetrolistGroup/faraday/master/registry/player_configs.json"
    }
}
