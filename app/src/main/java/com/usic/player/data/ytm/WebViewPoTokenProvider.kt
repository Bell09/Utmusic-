package com.usic.player.data.ytm

import android.annotation.SuppressLint
import android.content.Context
import android.util.Log
import android.view.View
import android.webkit.RenderProcessGoneDetail
import android.webkit.WebSettings
import android.webkit.WebView
import android.webkit.WebViewClient
import com.metrolist.innertubex.bodyAsTextLimited
import com.metrolist.innertubex.extraction.PoTokenResult
import com.metrolist.innertubex.extraction.TokenProvider
import com.metrolist.innertubex.extraction.TokenProviderCapabilities
import com.metrolist.innertubex.extraction.potoken.PoTokenException
import com.metrolist.innertubex.extraction.potoken.parseAttestationChallengeData
import com.metrolist.innertubex.extraction.potoken.parseAttestationInterpreterUrl
import com.metrolist.innertubex.extraction.potoken.parseIntegrityTokenData
import com.metrolist.innertubex.extraction.potoken.parseWebPageAttestationContext
import com.metrolist.innertubex.extraction.potoken.requireTrustedAttestationInterpreterUrl
import com.metrolist.innertubex.extraction.potoken.stringToU8
import com.metrolist.innertubex.extraction.potoken.u8ToBase64
import com.metrolist.innertubex.extraction.strategy.PoTokenProviderKind
import io.ktor.client.HttpClient
import io.ktor.client.engine.okhttp.OkHttp
import io.ktor.client.plugins.HttpTimeout
import io.ktor.client.plugins.expectSuccess
import io.ktor.client.request.header
import io.ktor.client.request.parameter
import io.ktor.client.request.prepareGet
import io.ktor.client.request.preparePost
import io.ktor.client.request.setBody
import io.ktor.client.statement.HttpStatement
import io.ktor.http.ContentType
import io.ktor.http.HttpHeaders
import io.ktor.http.contentType
import io.ktor.http.isSuccess
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CancellableContinuation
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.Deferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.async
import kotlinx.coroutines.cancel
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.delay
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeout
import kotlinx.coroutines.withTimeoutOrNull
import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonPrimitive
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException

/**
 * App-side [TokenProvider] backed by a single hidden, offline WebView running Google's BotGuard
 * page-bound JavaScript. Only the public APIs available in InnerTubeX v0.14.0 are used.
 *
 * Cookie and token values are sensitive and are never logged or included in [toString].
 */
class WebViewPoTokenProvider(context: Context) : TokenProvider {
    private val appContext = context.applicationContext
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    private val httpClient: HttpClient = HttpClient(OkHttp) {
        expectSuccess = false
        followRedirects = false
        install(HttpTimeout) {
            requestTimeoutMillis = 60_000
            connectTimeoutMillis = 10_000
            socketTimeoutMillis = 15_000
        }
    }

    private var runtime: WebViewPoTokenRuntime? = null
    private var minter: PageBoundPoTokenMinter? = null
    private var playerRequestToken: String? = null

    private val cache = PoTokenMintCache(
        scope = scope,
        mint = { request ->
            val activeRuntime = ensureRuntime()
            val activeMinter = activeMinter(activeRuntime, request)
            val visitorData = request.identity.visitorData
            val playerToken = playerRequestToken ?: activeMinter.generate(activeRuntime, visitorData).also {
                playerRequestToken = it
            }
            val streamingToken = activeMinter.generate(activeRuntime, request.videoId)
            MintedPoToken(
                result = PoTokenResult(
                    playerRequestToken = playerToken,
                    streamingDataToken = streamingToken,
                    visitorData = visitorData,
                ),
                expiresAtMs = activeMinter.expiresAtMs,
            )
        },
        reset = { resetState() },
    )

    override val capabilities: TokenProviderCapabilities =
        TokenProviderCapabilities(
            providers = setOf(PoTokenProviderKind.WEB_BOTGUARD, PoTokenProviderKind.WEBPAGE_ATTESTATION),
            usesWebView = true,
        )

    private suspend fun ensureRuntime(): WebViewPoTokenRuntime {
        runtime?.takeIf { it.available }?.let { return it }
        runtime?.let { old ->
            runtime = null
            withContext(Dispatchers.Main.immediate) {
                runCatching { old.close() }
            }
        }
        return WebViewPoTokenRuntime.create(appContext).also { runtime = it }
    }

    private suspend fun activeMinter(
        activeRuntime: WebViewPoTokenRuntime,
        request: PoTokenMintCache.Request,
    ): PageBoundPoTokenMinter {
        minter?.takeIf { !it.isExpired(activeRuntime) && activeRuntime.available }?.let { return it }
        minter = null
        playerRequestToken = null
        val created = withTimeout(ATTESTATION_TIMEOUT_MS) {
            PageBoundPoTokenMinter.create(
                httpClient = httpClient,
                runtime = activeRuntime,
                visitorData = request.identity.visitorData,
                cookie = request.identity.cookie,
                videoId = request.videoId,
                userAgent = activeRuntime.userAgent,
            )
        }
        minter = created
        return created
    }

    private suspend fun resetState() {
        minter = null
        playerRequestToken = null
        val activeRuntime = runtime
        if (activeRuntime != null && activeRuntime.available) {
            runCatching {
                withContext(Dispatchers.Main.immediate) { activeRuntime.reset() }
            }.onFailure { error ->
                Log.w(TAG, "PO token runtime reset failed (${error.javaClass.simpleName})")
            }
        }
    }

    override suspend fun prewarm(cookie: String?) {
        // The WebView is created lazily on the first mint to avoid loading a renderer when no token is needed.
    }

    override suspend fun getPoToken(
        videoId: String,
        visitorData: String,
        cookie: String?,
    ): PoTokenResult? {
        if (videoId.isBlank() || visitorData.isBlank()) return null
        val sanitizedCookie = cookie
            ?.let { YouTubeCookieUtils.sanitizeCookiesForRequest(YouTubeCookieUtils.parseCookieHeader(it)) }
            ?.takeIf { it.isNotBlank() }
        val request = PoTokenMintCache.Request(
            videoId = videoId,
            identity = PoTokenMintCache.Identity(visitorData = visitorData, cookie = sanitizedCookie),
        )
        return cache.get(request)
    }

    override suspend fun invalidateAttestation() {
        cache.invalidate()
    }

    override suspend fun close() {
        cache.invalidate()
        scope.cancel()
        runCatching { httpClient.close() }
        val activeRuntime = runtime
        runtime = null
        minter = null
        playerRequestToken = null
        if (activeRuntime != null) {
            withContext(Dispatchers.Main.immediate) {
                runCatching { activeRuntime.close() }
            }
        }
    }

    private companion object {
        const val TAG = "WebViewPoTokenProvider"
        const val ATTESTATION_TIMEOUT_MS = 30_000L
    }
}

internal data class MintedPoToken(
    val result: PoTokenResult,
    val expiresAtMs: Long,
)

/**
 * Shares one attestation between concurrent callers, serializes minting, and backs off briefly after failures.
 * Request identities are compared by value and never logged.
 */
internal class PoTokenMintCache(
    private val scope: CoroutineScope,
    private val mint: suspend (Request) -> MintedPoToken,
    private val reset: suspend () -> Unit,
    private val nowMs: () -> Long = { System.currentTimeMillis() },
) {
    data class Request(
        val videoId: String,
        val identity: Identity,
    ) {
        override fun toString(): String = "Request(redacted)"
    }

    data class Identity(
        val visitorData: String,
        val cookie: String?,
    ) {
        override fun toString(): String = "Identity(redacted)"
    }

    private val stateMutex = Mutex()
    private val mintMutex = Mutex()
    private val results = mutableMapOf<Request, MintedPoToken>()
    private val pending = mutableMapOf<Request, Deferred<PoTokenResult?>>()
    private var mintedIdentity: Identity? = null
    private var failedIdentity: Identity? = null
    private var retryAfterMs = 0L

    suspend fun get(request: Request): PoTokenResult? {
        while (true) {
            stateMutex.withLock {
                results[request]?.takeIf { nowMs() < it.expiresAtMs }?.let { return it.result }
            }
            val flight = stateMutex.withLock {
                pending.entries.removeAll { it.value.isCompleted || it.value.isCancelled }
                pending.getOrPut(request) {
                    scope.async(start = CoroutineStart.LAZY) { mintOnce(request) }
                }
            }
            try {
                return flight.await()
            } catch (error: CancellationException) {
                // Either this caller was cancelled, or invalidate() dropped the shared mint.
                currentCoroutineContext().ensureActive()
                stateMutex.withLock {
                    if (pending[request] === flight) pending.remove(request)
                }
            }
        }
    }

    private suspend fun mintOnce(request: Request): PoTokenResult? =
        mintMutex.withLock {
            stateMutex.withLock {
                results[request]?.takeIf { nowMs() < it.expiresAtMs }?.let { return@withLock it.result }
            }
            if (request.identity == failedIdentity && nowMs() < retryAfterMs) return@withLock null
            return@withLock try {
                if (mintedIdentity != null && mintedIdentity != request.identity) resetLocked()
                val minted = mint(request)
                mintedIdentity = request.identity
                failedIdentity = null
                val capped = minted.copy(
                    expiresAtMs = minOf(minted.expiresAtMs, nowMs() + TOKEN_LIFETIME_MS),
                )
                stateMutex.withLock { store(request, capped) }
                capped.result
            } catch (error: CancellationException) {
                if (error !is TimeoutCancellationException) {
                    withContext(NonCancellable) { resetLocked() }
                    currentCoroutineContext().ensureActive()
                }
                Log.w(TAG, "PO token mint failed (${error.javaClass.simpleName})")
                resetLocked()
                failedIdentity = request.identity
                retryAfterMs = nowMs() + FAILURE_COOLDOWN_MS
                null
            } catch (error: Exception) {
                Log.w(TAG, "PO token mint failed (${error.javaClass.simpleName}): ${(error as? PoTokenException)?.message}")
                resetLocked()
                failedIdentity = request.identity
                retryAfterMs = nowMs() + FAILURE_COOLDOWN_MS
                null
            }
        }

    private fun store(request: Request, minted: MintedPoToken) {
        val now = nowMs()
        results.entries.removeAll { now >= it.value.expiresAtMs }
        results[request] = minted
        while (results.size > MAX_RESULTS) {
            val oldestKey = results.keys.firstOrNull() ?: break
            results.remove(oldestKey)
        }
    }

    suspend fun invalidate() {
        withContext(NonCancellable) {
            stateMutex.withLock {
                pending.values.forEach { it.cancel() }
                pending.clear()
            }
            mintMutex.withLock {
                resetLocked()
                failedIdentity = null
                retryAfterMs = 0L
            }
        }
    }

    private suspend fun resetLocked() {
        stateMutex.withLock { results.clear() }
        mintedIdentity = null
        reset()
    }

    private companion object {
        const val TAG = "PoTokenMintCache"
        const val MAX_RESULTS = 32
        const val TOKEN_LIFETIME_MS = 10 * 60_000L
        const val FAILURE_COOLDOWN_MS = 30_000L
    }
}

/** An offline WebView on YouTube's origin. Network calls are made by [PageBoundPoTokenMinter] itself. */
@SuppressLint("SetJavaScriptEnabled")
internal class WebViewPoTokenRuntime private constructor(
    private val webView: WebView,
) {
    private val loaded = CompletableDeferred<Unit>()
    private val evaluations = mutableSetOf<CancellableContinuation<String>>()

    @Volatile
    var available: Boolean = true
        private set

    val userAgent: String = webView.settings.userAgentString

    init {
        webView.setWillNotDraw(true)
        webView.setLayerType(View.LAYER_TYPE_SOFTWARE, null)
        webView.settings.javaScriptEnabled = true
        webView.settings.apply {
            blockNetworkLoads = true
            allowFileAccess = false
            allowContentAccess = false
            mixedContentMode = WebSettings.MIXED_CONTENT_NEVER_ALLOW
            javaScriptCanOpenWindowsAutomatically = false
            setSupportMultipleWindows(false)
        }
        webView.webViewClient =
            object : WebViewClient() {
                override fun onPageFinished(
                    view: WebView,
                    url: String,
                ) {
                    loaded.complete(Unit)
                }

                override fun onRenderProcessGone(
                    view: WebView,
                    detail: RenderProcessGoneDetail,
                ): Boolean {
                    fail("BotGuard WebView renderer exited")
                    return true
                }
            }
    }

    suspend fun evaluate(script: String): String =
        withContext(Dispatchers.Main.immediate) {
            suspendCancellableCoroutine { continuation ->
                if (!available) throw PoTokenException("BotGuard WebView is closed")
                evaluations += continuation
                continuation.invokeOnCancellation { webView.post { evaluations -= continuation } }
                webView.evaluateJavascript(script) { json ->
                    if (evaluations.remove(continuation)) continuation.resume(decode(json))
                }
            }
        }

    private fun decode(json: String?): String =
        runCatching { Json.parseToJsonElement(json.orEmpty()) as? JsonPrimitive }
            .getOrNull()
            ?.takeUnless { it is JsonNull }
            ?.content
            .orEmpty()

    suspend fun reset() {
        evaluate(PAGE_BOUND_PO_TOKEN_RESET_SCRIPT)
    }

    private fun fail(message: String) {
        available = false
        val error = PoTokenException(message)
        loaded.completeExceptionally(error)
        val waiting = evaluations.toList()
        evaluations.clear()
        waiting.forEach { if (it.isActive) it.resumeWithException(error) }
    }

    /** Call on the main thread. */
    fun close() {
        if (available) fail("BotGuard WebView is closed")
        webView.destroy()
    }

    companion object {
        private const val LOAD_TIMEOUT_MS = 10_000L

        suspend fun create(context: Context): WebViewPoTokenRuntime =
            withContext(Dispatchers.Main.immediate) {
                val runtime = WebViewPoTokenRuntime(WebView(context.applicationContext))
                try {
                    runtime.webView.loadDataWithBaseURL(
                        "https://www.youtube.com/",
                        "<!DOCTYPE html><html><head><title></title><script>$PAGE_BOUND_PO_TOKEN_SCRIPT</script></head><body></body></html>",
                        "text/html",
                        "utf-8",
                        null,
                    )
                    withTimeout(LOAD_TIMEOUT_MS) { runtime.loaded.await() }
                } catch (error: Throwable) {
                    runtime.close()
                    throw error
                }
                runtime
            }
    }
}

/** A BotGuard attestation that mints PO tokens for one visitor/cookie identity until [expiresAtMs]. */
internal class PageBoundPoTokenMinter private constructor(
    private val expiresAtEpochMs: Long,
) {
    private val generateMutex = Mutex()

    fun isExpired(runtime: WebViewPoTokenRuntime): Boolean =
        !runtime.available || System.currentTimeMillis() >= expiresAtEpochMs

    val expiresAtMs: Long
        get() = expiresAtEpochMs

    suspend fun generate(
        runtime: WebViewPoTokenRuntime,
        identifier: String,
    ): String =
        generateMutex.withLock {
            u8ToBase64(
                runtime.runPromise(
                    resultName = "__innertubexToken",
                    promise = "obtainPoToken(${stringToU8(identifier)})",
                    onValue = """Array.from(value).join(",")""",
                ),
            )
        }

    companion object {
        private const val REQUEST_KEY = "O43z0dpjhgX20SCx4KAo"
        private const val GOOGLE_API_KEY = "AIzaSyDyT5W0Jh49F30Pqqtyfdf7pDLFKLJoAnw"
        private const val CONSENT_COOKIE = "SOCS=CAI"
        private const val EXPIRY_MARGIN_SECONDS = 600L
        private const val INTEGRITY_BODY_LIMIT_BYTES = 1 * 1024 * 1024
        private const val WATCH_PAGE_BODY_LIMIT_BYTES = 4 * 1024 * 1024
        private const val INTERPRETER_BODY_LIMIT_BYTES = 8 * 1024 * 1024

        suspend fun create(
            httpClient: HttpClient,
            runtime: WebViewPoTokenRuntime,
            visitorData: String,
            cookie: String?,
            videoId: String,
            userAgent: String,
        ): PageBoundPoTokenMinter {
            if (!runtime.available) throw PoTokenException("Page-bound JavaScript runtime is unavailable")
            val page =
                httpClient
                    .prepareGet("https://www.youtube.com/watch") {
                            parameter("v", videoId)
                            parameter("app", "desktop")
                            header(HttpHeaders.UserAgent, userAgent)
                            header(HttpHeaders.Accept, "text/html")
                            header("X-Goog-Visitor-Id", visitorData)
                            val cookieHeader = listOfNotNull(cookie?.takeIf { it.isNotBlank() }, CONSENT_COOKIE)
                                .joinToString("; ")
                            header(HttpHeaders.Cookie, cookieHeader)
                    }.limitedBody("watch page", WATCH_PAGE_BODY_LIMIT_BYTES)
            val attestation = parseWebPageAttestationContext(page)
            val interpreterUrl = requireTrustedAttestationInterpreterUrl(
                parseAttestationInterpreterUrl(attestation.challenge),
            )
            val interpreter =
                httpClient
                    .prepareGet(interpreterUrl) { header(HttpHeaders.UserAgent, userAgent) }
                    .limitedBody("interpreter", INTERPRETER_BODY_LIMIT_BYTES)
            val challengeData = parseAttestationChallengeData(attestation.challenge, interpreter)
            val botguardResponse =
                runtime.runPromise(
                    resultName = "__innertubexSnapshot",
                    setup =
                        "globalThis.yt = { config_: { EVENT_ID: ${Json.encodeToString(attestation.eventId)} } };" +
                            "globalThis.window.yt = globalThis.yt;",
                    promise = "runBotGuard($challengeData)",
                    onValue =
                        "(globalThis.__innertubexSignalOutput = value.webPoSignalOutput, value.botguardResponse)",
                )
            val integrityBody =
                httpClient
                    .preparePost("https://www.youtube.com/api/jnn/v1/GenerateIT") {
                            contentType(ContentType.parse("application/json+protobuf"))
                            header(HttpHeaders.Accept, "application/json")
                            header(HttpHeaders.UserAgent, userAgent)
                            header("x-goog-api-key", GOOGLE_API_KEY)
                            header("x-user-agent", "grpc-web-javascript/0.1")
                            setBody("[\"$REQUEST_KEY\",${Json.encodeToString(botguardResponse)}]")
                    }.limitedBody("integrity", INTEGRITY_BODY_LIMIT_BYTES)
            val integrity = parseIntegrityTokenData(integrityBody)
            runtime.runPromise(
                resultName = "__innertubexMinter",
                promise = "createPoTokenMinter(globalThis.__innertubexSignalOutput, ${integrity.tokenJavaScript})",
                onValue = "\"ready\"",
            )
            val lifetimeSeconds = (integrity.lifetimeSeconds - EXPIRY_MARGIN_SECONDS).coerceAtLeast(60L)
            return PageBoundPoTokenMinter(
                expiresAtEpochMs = System.currentTimeMillis() + lifetimeSeconds * 1_000L,
            )
        }
    }
}

private suspend fun HttpStatement.limitedBody(
    name: String,
    maxBytes: Int,
): String =
    execute { response ->
        if (!response.status.isSuccess()) {
            throw PoTokenException("BotGuard $name request failed with HTTP ${response.status.value}")
        }
        response.bodyAsTextLimited(maxBytes).ifBlank { throw PoTokenException("BotGuard $name response is empty") }
    }

@Serializable
private data class JavaScriptResult(
    val state: String,
    val value: String? = null,
)

/** Starts [promise] and polls for its result, since WebViews cannot await promises for us. */
private suspend fun WebViewPoTokenRuntime.runPromise(
    resultName: String,
    promise: String,
    onValue: String,
    setup: String = "",
): String {
    evaluate(promiseScript(resultName, promise, onValue, setup))
    return withTimeoutOrNull(JAVASCRIPT_TIMEOUT_MS) {
        while (true) {
            val result =
                try {
                    Json.decodeFromString<JavaScriptResult>(evaluate("JSON.stringify(globalThis.$resultName || null)"))
                } catch (error: CancellationException) {
                    throw error
                } catch (error: PoTokenException) {
                    throw error
                } catch (_: Exception) {
                    null
                }
            when (result?.state) {
                "ready" -> return@withTimeoutOrNull result.value.orEmpty()
                "error" -> throw PoTokenException(result.value ?: "BotGuard JavaScript failed")
            }
            delay(JAVASCRIPT_POLL_INTERVAL_MS)
        }
        @Suppress("UNREACHABLE_CODE")
        error("unreachable")
    } ?: throw PoTokenException("BotGuard JavaScript timed out")
}

private fun promiseScript(
    resultName: String,
    promise: String,
    onValue: String,
    setup: String,
): String =
    """
    (function() {
        const result = { state: "running" };
        globalThis.$resultName = result;
        function fail(error) {
            result.value = String(error);
            result.state = "error";
        }
        try {
            $setup
            $promise.then(function(value) {
                result.value = $onValue;
                result.state = "ready";
            }).catch(fail);
        } catch (error) {
            fail(error);
        }
        return "started";
    })();
    """.trimIndent()

private const val JAVASCRIPT_TIMEOUT_MS = 17_000L
private const val JAVASCRIPT_POLL_INTERVAL_MS = 25L

private const val PAGE_BOUND_PO_TOKEN_RESET_SCRIPT: String =
    """
    globalThis.bgVmFunctions = null;
    globalThis.poTokenMinter = null;
    delete globalThis.__innertubexSignalOutput;
    delete globalThis.__innertubexSnapshot;
    delete globalThis.__innertubexMinter;
    delete globalThis.__innertubexToken;
    "reset";
    """

private const val PAGE_BOUND_PO_TOKEN_SCRIPT: String =
    """
    var bgVmFunctions = null;
    var poTokenMinter = null;
    function loadBotGuard(challengeData) {
      var bgVm = window[challengeData.globalName];
      bgVmFunctions = null;
      if (!bgVm || !bgVm.a) throw new Error("BotGuard VM is unavailable");
      var vmLoad = bgVm.a(challengeData.program, function(asyncSnapshotFunction, shutdownFunction, passEventFunction, checkCameraFunction) {
        bgVmFunctions = { asyncSnapshotFunction: asyncSnapshotFunction, shutdownFunction: shutdownFunction,
          passEventFunction: passEventFunction, checkCameraFunction: checkCameraFunction };
      }, true, undefined, function() {}, [[], []], undefined, false,
        [function() {}, function() {}, function() {}, function() {}, function() {}]);
      return Promise.resolve(vmLoad).then(function() {
        return new Promise(function(resolve, reject) {
          var attempts = 0;
          var interval = setInterval(function() {
            if (bgVmFunctions && bgVmFunctions.asyncSnapshotFunction) { clearInterval(interval); resolve(bgVmFunctions); }
            else if (++attempts >= 10000) { clearInterval(interval); reject(new Error("Timed out waiting for BotGuard snapshot")); }
          }, 1);
        });
      });
    }
    function snapshot(vmFunctions, webPoSignalOutput) {
      return new Promise(function(resolve, reject) {
        try { vmFunctions.asyncSnapshotFunction(function(response) { resolve(response); },
          [undefined, undefined, webPoSignalOutput, undefined]); } catch (error) { reject(error); }
      });
    }
    function runBotGuard(challengeData) {
      var interpreter = challengeData.interpreterJavascript.privateDoNotAccessOrElseSafeScriptWrappedValue;
      if (!interpreter) throw new Error("BotGuard interpreter is unavailable");
      new Function(interpreter)();
      var webPoSignalOutput = [];
      return loadBotGuard({ globalName: challengeData.globalName, program: challengeData.program })
        .then(function(vmFunctions) { return snapshot(vmFunctions, webPoSignalOutput); })
        .then(function(response) { return { webPoSignalOutput: webPoSignalOutput, botguardResponse: response }; });
    }
    async function createPoTokenMinter(webPoSignalOutput, integrityToken) {
      var getMinter = webPoSignalOutput[0];
      if (typeof getMinter !== "function") throw new Error("BotGuard minter factory is unavailable");
      poTokenMinter = await getMinter(integrityToken);
      if (typeof poTokenMinter !== "function") throw new Error("BotGuard minter is unavailable");
    }
    async function obtainPoToken(identifier) {
      if (!poTokenMinter) throw new Error("BotGuard minter has not been initialized");
      var result = await poTokenMinter(identifier);
      if (!(result instanceof Uint8Array)) throw new Error("BotGuard returned an invalid token");
      return result;
    }
    """
