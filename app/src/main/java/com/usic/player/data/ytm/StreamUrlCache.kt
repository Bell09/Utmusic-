package com.usic.player.data.ytm

/**
 * Thread-safe bounded LRU cache for resolved YouTube Music stream URLs.
 * Entries are scoped to the current [PlaybackSessionFingerprint], so pre-resolved streams from a
 * previous sign-in session or audio-quality scope can never be reused after the scope changes.
 * Automatically ignores entries nearing their `expire` timestamp.
 */
class StreamUrlCache(
    private val maxEntries: Int = 60,
    private val safetyMarginMs: Long = 5 * 60_000L,
) {
    private data class EntryKey(
        val sessionKey: String,
        val videoId: String,
    )

    private val map = LinkedHashMap<EntryKey, ResolvedStream>(32, 0.75f, true)

    fun get(videoId: String, nowMs: Long = System.currentTimeMillis()): ResolvedStream? = synchronized(map) {
        val key = EntryKey(PlaybackSessionFingerprint.currentKey(), videoId)
        val entry = map[key] ?: return@synchronized null
        if (entry.isExpired(nowMs = nowMs, safetyMarginMs = safetyMarginMs)) {
            map.remove(key)
            return@synchronized null
        }
        entry
    }

    fun put(stream: ResolvedStream) = synchronized(map) {
        val key = EntryKey(PlaybackSessionFingerprint.currentKey(), stream.videoId)
        if (!map.containsKey(key)) {
            while (map.size >= maxEntries) {
                val eldest = map.keys.firstOrNull() ?: break
                map.remove(eldest)
            }
        }
        map[key] = stream
    }

    fun invalidate(videoId: String) = synchronized(map) {
        val iterator = map.keys.iterator()
        while (iterator.hasNext()) {
            if (iterator.next().videoId == videoId) iterator.remove()
        }
    }

    fun clear(): Int = synchronized(map) {
        // Bumping the generation invalidates every cache and preloaded stream from the old identity.
        PlaybackSessionFingerprint.bump()
        val count = map.size
        map.clear()
        count
    }

    fun size(): Int = synchronized(map) { map.size }
}
