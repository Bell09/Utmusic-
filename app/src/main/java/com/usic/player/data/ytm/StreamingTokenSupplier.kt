package com.usic.player.data.ytm

import com.metrolist.innertubex.InnerTube
import com.metrolist.innertubex.extraction.TokenProvider
import com.metrolist.innertubex.extraction.strategy.PlaybackClientCatalog
import com.metrolist.innertubex.extraction.strategy.PoTokenProviderKind
import com.metrolist.innertubex.sabr.SabrBootstrap
import com.metrolist.innertubex.sabr.SabrProtocolException
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

internal const val MAX_PO_TOKEN_BYTES = 16 * 1024

/**
 * Decodes an unpadded or padded base64url PO token, refusing inputs whose decoded form
 * would exceed [maxDecodedBytes]. Throws [SabrProtocolException] for malformed tokens.
 */
internal fun decodePoTokenBase64Url(
    value: String,
    maxDecodedBytes: Int = MAX_PO_TOKEN_BYTES,
): ByteArray {
    require(maxDecodedBytes >= 0) { "maxDecodedBytes must not be negative" }
    val maxEncodedLength = ((maxDecodedBytes.toLong() + 2L) / 3L) * 4L
    if (value.length.toLong() > maxEncodedLength) {
        throw SabrProtocolException("PO token exceeded the size limit")
    }
    if (value.isEmpty()) return ByteArray(0)

    val paddingIndex = value.indexOf('=')
    var dataChars = value.length
    if (paddingIndex >= 0) {
        for (index in paddingIndex until value.length) {
            if (value[index] != '=') throw SabrProtocolException("Invalid PO token encoding")
        }
        val padding = value.length - paddingIndex
        dataChars = paddingIndex
        if (padding > 2 || value.length % 4 != 0) {
            throw SabrProtocolException("Invalid PO token encoding")
        }
        when (padding) {
            1 -> if (dataChars % 4 != 3) throw SabrProtocolException("Invalid PO token encoding")
            2 -> if (dataChars % 4 != 2) throw SabrProtocolException("Invalid PO token encoding")
        }
    }
    if (dataChars % 4 == 1) throw SabrProtocolException("Invalid PO token encoding")

    val output = ByteArray((dataChars.toLong() * 6L / 8L).toInt())
    var outputIndex = 0
    var buffer = 0
    var bitCount = 0
    for (index in 0 until dataChars) {
        val char = value[index]
        val sextet = when (char) {
            in 'A'..'Z' -> char - 'A'
            in 'a'..'z' -> char - 'a' + 26
            in '0'..'9' -> char - '0' + 52
            '-' -> 62
            '_' -> 63
            else -> throw SabrProtocolException("Invalid PO token encoding")
        }
        buffer = (buffer shl 6) or sextet
        bitCount += 6
        if (bitCount >= 8) {
            bitCount -= 8
            if (outputIndex >= maxDecodedBytes) {
                throw SabrProtocolException("PO token exceeded the size limit")
            }
            output[outputIndex++] = ((buffer ushr bitCount) and 0xFF).toByte()
        }
    }
    if (bitCount > 0) {
        val mask = (1 shl bitCount) - 1
        if ((buffer and mask) != 0) throw SabrProtocolException("Invalid PO token encoding")
    }
    if (outputIndex != output.size) {
        throw SabrProtocolException("Invalid PO token encoding")
    }
    return output
}

internal fun providerSupportsKinds(
    provider: TokenProvider,
    kinds: Set<PoTokenProviderKind>,
): Boolean = provider.capabilities.providers.any { it in kinds }

/**
 * Returns the late `tokenSupplier` for SABR streams, or null when the bootstrap already carries
 * a streaming PO token, no provider can mint one for the selected client, or the profile is unknown.
 *
 * YouTube can serve a minute of media before requiring a token, so playback starts immediately
 * while the supplier mints in the background. Tokens are only returned while the InnerTube
 * session still belongs to the identity that requested the stream.
 */
@OptIn(com.metrolist.innertubex.sabr.ExperimentalSabrApi::class)
internal fun streamingTokenSupplier(
    bootstrap: SabrBootstrap,
    profileId: String,
    innerTube: InnerTube,
    provider: TokenProvider?,
): (suspend () -> ByteArray?)? {
    if (bootstrap.poToken != null || provider == null) return null
    val manifest = PlaybackClientCatalog.findManifest(profileId.substringBefore("__")) ?: return null
    val kinds = manifest.poTokens.gvs.providers.ifEmpty { setOf(PoTokenProviderKind.WEBPAGE_ATTESTATION) }
    if (!providerSupportsKinds(provider, kinds)) return null
    val session = innerTube.sessionSnapshot()
    val mintMutex = Mutex()

    fun isCurrent(): Boolean {
        val current = innerTube.sessionSnapshot()
        if (current.generation == session.generation) return true
        val visitor = current.visitorData ?: return false
        return session.visitorData.isNullOrBlank() && innerTube.sessionSnapshotWithVisitorData(session, visitor) != null
    }

    return supplier@{
        mintMutex.withLock {
            if (!isCurrent() || !providerSupportsKinds(provider, kinds)) return@supplier null
            val visitor =
                bootstrap.tokenVisitorData?.takeIf(String::isNotBlank)
                    ?: innerTube.sessionSnapshot().visitorData?.takeIf(String::isNotBlank)
                    ?: innerTube.fetchFreshVisitorData(session)
                    ?: return@supplier null
            if (!isCurrent()) return@supplier null
            val cookie = session.cookie.takeIf { manifest.request.cookies }
            val result = provider.getPoToken(bootstrap.videoId, visitor, cookie)
            if (!isCurrent() || result?.visitorData != visitor || result.streamingDataToken.isBlank()) {
                return@supplier null
            }
            try {
                decodePoTokenBase64Url(result.streamingDataToken).takeIf { it.isNotEmpty() }
            } catch (_: SabrProtocolException) {
                null
            }
        }
    }
}
