package com.usic.player.data

import java.io.IOException

/**
 * Process-wide offline switch. When enabled, every OkHttp request made through
 * [AppHttpClient] fails fast with a normal [IOException], letting existing error paths
 * fall back to downloads/cache without changing individual call sites.
 */
object OfflineMode {
    @Volatile
    var enabled: Boolean = false
        private set

    fun setEnabled(value: Boolean) {
        enabled = value
    }

    fun requireOnline() {
        if (enabled) throw IOException("Offline mode is enabled")
    }
}
