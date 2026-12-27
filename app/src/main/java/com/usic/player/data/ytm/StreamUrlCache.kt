package com.usic.player.data.ytm

/**
 * Thread-safe bounded LRU cache for resolved YouTube Music stream URLs.
 * Automatically ignores entries nearing their `expire` timestamp.
 */
class StreamUrlCache(
    private val maxEntries: Int = 60,
    private val safetyMarginMs: Long = 5 * 60_000L,
) {
    private val map = LinkedHashMap<String, ResolvedStream>(32, 0.75f, true)

    fun get(videoId: String, nowMs: Long = System.currentTimeMillis()): ResolvedStream? = synchronized(map) {
        val entry = map[videoId] ?: return@synchronized null
        if (entry.isExpired(nowMs = nowMs, safetyMarginMs = safetyMarginMs)) {
            map.remove(videoId)
            return@synchronized null
        }
        entry
    }

    fun put(stream: ResolvedStream) = synchronized(map) {
        if (map.size >= maxEntries && !map.containsKey(stream.videoId)) {
            val eldest = map.keys.firstOrNull()
            if (eldest != null) map.remove(eldest)
        }
        map[stream.videoId] = stream
    }

    fun invalidate(videoId: String) = synchronized(map) {
        map.remove(videoId)
    }

    fun clear(): Int = synchronized(map) {
        val count = map.size
        map.clear()
        count
    }

    fun size(): Int = synchronized(map) { map.size }
}
