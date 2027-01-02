package com.usic.player.ui.modals

import android.annotation.SuppressLint
import android.graphics.Bitmap
import android.os.Handler
import android.os.Looper
import android.webkit.CookieManager
import android.webkit.RenderProcessGoneDetail
import android.webkit.WebChromeClient
import android.webkit.WebResourceError
import android.webkit.WebResourceRequest
import android.webkit.WebSettings
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import com.usic.player.data.ytm.YouTubeCookieUtils
import com.usic.player.ui.components.ContainedExpressiveLoadingIndicator
import com.usic.player.ui.components.WavyLinearProgressIndicator
import com.usic.player.ui.theme.LocalUsicTokens
import kotlinx.coroutines.delay
import org.json.JSONObject
import java.util.concurrent.atomic.AtomicBoolean

private const val YTM_SIGN_IN_URL =
    "https://accounts.google.com/ServiceLogin?service=youtube&continue=https%3A%2F%2Fmusic.youtube.com%2F"

private fun readYtmSessionCookies(): String {
    val cm = CookieManager.getInstance()
    runCatching { cm.flush() }
    val musicCookies = runCatching { cm.getCookie("https://music.youtube.com").orEmpty() }.getOrDefault("")
    val parsedMusic = YouTubeCookieUtils.parseCookieHeader(musicCookies)
    if (YouTubeCookieUtils.hasRequiredSessionCookies(parsedMusic)) {
        return musicCookies
    }
    val wwwCookies = runCatching { cm.getCookie("https://www.youtube.com").orEmpty() }.getOrDefault("")
    val rootCookies = runCatching { cm.getCookie("https://youtube.com").orEmpty() }.getOrDefault("")
    if (wwwCookies.isBlank() && rootCookies.isBlank()) return musicCookies
    val merged = LinkedHashMap<String, String>()
    merged.putAll(YouTubeCookieUtils.parseCookieHeader(rootCookies))
    merged.putAll(YouTubeCookieUtils.parseCookieHeader(wwwCookies))
    merged.putAll(parsedMusic)
    return YouTubeCookieUtils.sanitizeCookiesForRequest(merged).ifBlank { musicCookies }
}

private fun sessionCookieSignature(rawCookies: String): String {
    val parsed = YouTubeCookieUtils.parseCookieHeader(rawCookies)
    if (!YouTubeCookieUtils.hasRequiredSessionCookies(parsed)) return ""
    val sapisid = parsed["SAPISID"] ?: parsed["__Secure-3PAPISID"] ?: parsed["__Secure-1PAPISID"].orEmpty()
    val sid = parsed["SID"] ?: parsed["__Secure-3PSID"] ?: parsed["__Secure-1PSID"] ?: parsed["SSID"].orEmpty()
    return "$sapisid|$sid"
}

/**
 * In-app Google / YouTube Music authentication screen.
 *
 * Security boundaries:
 * - Never delegates to the installed YouTube Music app or external intents.
 * - Restricts navigation strictly to HTTPS allowlisted Google/YouTube hosts.
 * - Disables file access, content URI access, and mixed content.
 * - Verifies actual session cookies exist before completing sign-in.
 */
@SuppressLint("SetJavaScriptEnabled")
@Composable
fun YtmSignInDialog(
    accent: Color,
    isVerifying: Boolean,
    errorMessage: String?,
    onCaptureSession: (cookies: String, visitorData: String?, dataSyncId: String?) -> Unit,
    onDismiss: () -> Unit,
) {
    val tokens = LocalUsicTokens.current
    val context = LocalContext.current
    val latestIsVerifying by rememberUpdatedState(isVerifying)
    val latestOnCaptureSession by rememberUpdatedState(onCaptureSession)
    val mainHandler = remember { Handler(Looper.getMainLooper()) }

    val initialCookieSig = remember { sessionCookieSignature(readYtmSessionCookies()) }
    var currentUrl by remember { mutableStateOf(YTM_SIGN_IN_URL) }
    var isLoadingPage by remember { mutableStateOf(true) }
    var onYtmHome by remember { mutableStateOf(false) }
    var sawPostAuthRedirect by remember { mutableStateOf(false) }
    var hasFreshSessionCookies by remember { mutableStateOf(false) }
    var captureAttempted by remember { mutableStateOf(false) }
    var webViewRef by remember { mutableStateOf<WebView?>(null) }
    var rendererError by remember { mutableStateOf<String?>(null) }

    fun attemptCapture(webView: WebView?, manualTrigger: Boolean) {
        if (latestIsVerifying) return
        val rawCookies = readYtmSessionCookies()
        val parsed = YouTubeCookieUtils.parseCookieHeader(rawCookies)
        if (!YouTubeCookieUtils.hasRequiredSessionCookies(parsed)) {
            if (manualTrigger) {
                latestOnCaptureSession(rawCookies, null, null)
            }
            return
        }
        if (!manualTrigger && captureAttempted) return
        captureAttempted = true

        val delivered = AtomicBoolean(false)
        fun deliverOnce(visitor: String?, dataSync: String?) {
            if (delivered.compareAndSet(false, true)) {
                latestOnCaptureSession(rawCookies, visitor, dataSync)
            }
        }

        if (webView != null) {
            val fallback = Runnable { deliverOnce(null, null) }
            mainHandler.postDelayed(fallback, 750L)
            runCatching {
                webView.evaluateJavascript(
                    "(function(){try{var v=window.ytcfg&&ytcfg.get?ytcfg.get('VISITOR_DATA'):'';var d=window.ytcfg&&ytcfg.get?ytcfg.get('DATASYNC_ID'):'';return JSON.stringify({v:v||'',d:d||''});}catch(e){return '{}';}})()",
                ) { result ->
                    mainHandler.removeCallbacks(fallback)
                    var visitor: String? = null
                    var dataSync: String? = null
                    runCatching {
                        val unwrapped = result
                            ?.trim()
                            ?.removeSurrounding("\"")
                            ?.replace("\\\"", "\"")
                            ?.replace("\\\\", "\\")
                        if (!unwrapped.isNullOrBlank()) {
                            val obj = JSONObject(unwrapped)
                            visitor = obj.optString("v").takeIf { it.isNotBlank() }
                            dataSync = obj.optString("d").takeIf { it.isNotBlank() }
                        }
                    }
                    deliverOnce(visitor, dataSync)
                }
            }.onFailure {
                mainHandler.removeCallbacks(fallback)
                deliverOnce(null, null)
            }
        } else {
            deliverOnce(null, null)
        }
    }

    // If verification failed with an error, allow subsequent automatic or manual retries.
    LaunchedEffect(isVerifying, errorMessage) {
        if (!isVerifying && !errorMessage.isNullOrBlank()) {
            captureAttempted = false
        }
    }

    // Continuously watch CookieManager so even if Google's 2-Step Verification screen stalls
    // after approving on the device (or redirects through CheckCookie/SetSID without finishing
    // SPA load on music.youtube.com), sign-in completes immediately once cookies land.
    LaunchedEffect(isVerifying, captureAttempted, onYtmHome, sawPostAuthRedirect) {
        if (isVerifying || captureAttempted) return@LaunchedEffect
        while (!latestIsVerifying && !captureAttempted) {
            val cookies = readYtmSessionCookies()
            val sig = sessionCookieSignature(cookies)
            val hasValid = sig.isNotEmpty()
            val isFresh = hasValid && sig != initialCookieSig
            if (isFresh) {
                hasFreshSessionCookies = true
            }
            val shouldCapture = hasValid && (onYtmHome || sawPostAuthRedirect || isFresh)
            if (shouldCapture) {
                attemptCapture(webViewRef, manualTrigger = false)
                if (captureAttempted || latestIsVerifying) return@LaunchedEffect
            }
            delay(if (onYtmHome || sawPostAuthRedirect) 350L else 650L)
        }
    }

    // Never let a hung 2FA background XHR spin the loading bar indefinitely.
    LaunchedEffect(isLoadingPage, currentUrl) {
        if (!isLoadingPage) return@LaunchedEffect
        delay(12_000L)
        isLoadingPage = false
        val sig = sessionCookieSignature(readYtmSessionCookies())
        if (sig.isNotEmpty() && (onYtmHome || sawPostAuthRedirect || sig != initialCookieSig)) {
            hasFreshSessionCookies = true
            attemptCapture(webViewRef, manualTrigger = false)
        }
    }

    BackHandler {
        val wv = webViewRef
        if (wv != null && wv.canGoBack()) {
            wv.goBack()
        } else {
            onDismiss()
        }
    }

    DisposableEffect(Unit) {
        onDispose {
            mainHandler.removeCallbacksAndMessages(null)
            runCatching {
                webViewRef?.apply {
                    stopLoading()
                    destroy()
                }
            }
            webViewRef = null
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(Color(0xFF0E0E14))
            .statusBarsPadding()
            .navigationBarsPadding()
            .testTag("ytm_signin_dialog"),
    ) {
        // Header bar
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 8.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            IconButton(
                onClick = onDismiss,
                modifier = Modifier.testTag("ytm_signin_close"),
            ) {
                Icon(Icons.Rounded.Close, "Close sign-in", tint = Color.White)
            }
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = "Sign in to YouTube Music",
                    color = Color.White,
                    fontSize = 15.sp,
                    fontWeight = FontWeight.Bold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Lock,
                        contentDescription = null,
                        tint = Color(0xFF34D399),
                        modifier = Modifier.size(12.dp),
                    )
                    Text(
                        text = currentUrl.substringAfter("https://").substringBefore('/'),
                        color = Color.White.copy(alpha = 0.65f),
                        fontSize = 11.5.sp,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
            if ((onYtmHome || hasFreshSessionCookies || sawPostAuthRedirect) && !isVerifying) {
                Button(
                    onClick = { attemptCapture(webViewRef, manualTrigger = true) },
                    colors = ButtonDefaults.buttonColors(containerColor = accent, contentColor = tokens.textOnAccent),
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier
                        .height(48.dp)
                        .testTag("ytm_signin_finish"),
                ) {
                    Text("Done", fontSize = 13.sp, fontWeight = FontWeight.Bold)
                }
            }
        }

        if (isLoadingPage || isVerifying) {
            WavyLinearProgressIndicator(
                modifier = Modifier.fillMaxWidth(),
                color = accent,
                trackColor = Color.White.copy(alpha = 0.12f),
            )
        }

        val displayError = rendererError ?: errorMessage
        if (!displayError.isNullOrBlank()) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 12.dp, vertical = 6.dp)
                    .clip(RoundedCornerShape(10.dp))
                    .background(Color(0xFF7F1D1D).copy(alpha = 0.85f))
                    .border(1.dp, Color(0xFFFCA5A5).copy(alpha = 0.35f), RoundedCornerShape(10.dp))
                    .padding(horizontal = 12.dp, vertical = 8.dp),
            ) {
                Text(
                    text = displayError,
                    color = Color.White,
                    fontSize = 12.sp,
                    lineHeight = 16.sp,
                )
            }
        }

        Box(modifier = Modifier.weight(1f).fillMaxWidth()) {
            AndroidView(
                factory = {
                    WebView(context).apply {
                        webViewRef = this
                        val cm = CookieManager.getInstance()
                        cm.setAcceptCookie(true)
                        cm.setAcceptThirdPartyCookies(this, true)

                        settings.apply {
                            javaScriptEnabled = true
                            domStorageEnabled = true
                            allowFileAccess = false
                            allowContentAccess = false
                            mixedContentMode = WebSettings.MIXED_CONTENT_NEVER_ALLOW
                            databaseEnabled = true
                            setSupportMultipleWindows(false)
                            javaScriptCanOpenWindowsAutomatically = false
                            val defaultUa = runCatching { WebSettings.getDefaultUserAgent(context) }.getOrNull().orEmpty()
                            userAgentString = defaultUa
                                .replace("; wv)", ")")
                                .takeIf { it.isNotBlank() }
                                ?: "Mozilla/5.0 (Linux; Android 14; Pixel 8) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/131.0.0.0 Mobile Safari/537.36"
                        }

                        fun handleObservedUrl(view: WebView?, url: String?) {
                            if (url.isNullOrBlank()) return
                            currentUrl = url
                            if (YouTubeCookieUtils.isYouTubeMusicHomeUrl(url)) {
                                onYtmHome = true
                                attemptCapture(view, manualTrigger = false)
                            } else if (YouTubeCookieUtils.isPostAuthRedirectUrl(url)) {
                                sawPostAuthRedirect = true
                                attemptCapture(view, manualTrigger = false)
                            }
                        }

                        webChromeClient = object : WebChromeClient() {
                            override fun onProgressChanged(view: WebView?, newProgress: Int) {
                                isLoadingPage = newProgress < 88
                                handleObservedUrl(view, view?.url)
                            }
                        }

                        webViewClient = object : WebViewClient() {
                            override fun shouldOverrideUrlLoading(view: WebView, request: WebResourceRequest): Boolean {
                                val target = request.url?.toString().orEmpty()
                                // Block non-HTTPS, external app intents, and non-Google domains.
                                if (!YouTubeCookieUtils.isAllowedSignInUrl(target)) {
                                    if (target.startsWith("https://", ignoreCase = true)) {
                                        isLoadingPage = false
                                    }
                                    return true
                                }
                                if (YouTubeCookieUtils.isYouTubeMusicHomeUrl(target)) {
                                    onYtmHome = true
                                } else if (YouTubeCookieUtils.isPostAuthRedirectUrl(target)) {
                                    sawPostAuthRedirect = true
                                }
                                return false
                            }

                            override fun onPageStarted(view: WebView?, url: String?, favicon: Bitmap?) {
                                isLoadingPage = true
                                rendererError = null
                                handleObservedUrl(view, url)
                            }

                            override fun onPageCommitVisible(view: WebView?, url: String?) {
                                handleObservedUrl(view, url)
                            }

                            override fun doUpdateVisitedHistory(view: WebView?, url: String?, isReload: Boolean) {
                                handleObservedUrl(view, url)
                            }

                            override fun onPageFinished(view: WebView?, url: String?) {
                                isLoadingPage = false
                                handleObservedUrl(view, url)
                            }

                            override fun onReceivedError(
                                view: WebView?,
                                request: WebResourceRequest?,
                                error: WebResourceError?,
                            ) {
                                if (request?.isForMainFrame == true) {
                                    val desc = error?.description?.toString().orEmpty()
                                    if (!desc.contains("ERR_ABORTED", ignoreCase = true)) {
                                        isLoadingPage = false
                                        rendererError = "Unable to load sign-in page ($desc). Check your connection and try again."
                                    }
                                }
                            }

                            override fun onRenderProcessGone(
                                view: WebView,
                                detail: RenderProcessGoneDetail,
                            ): Boolean {
                                isLoadingPage = false
                                if (webViewRef === view) {
                                    webViewRef = null
                                }
                                rendererError = "Sign-in renderer restarted. Please reopen this dialog to continue."
                                return true
                            }
                        }

                        loadUrl(YTM_SIGN_IN_URL)
                    }
                },
                modifier = Modifier.fillMaxSize(),
            )

            if (isVerifying) {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(Color.Black.copy(alpha = 0.72f)),
                    contentAlignment = Alignment.Center,
                ) {
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        ContainedExpressiveLoadingIndicator(
                            modifier = Modifier.size(48.dp),
                            color = accent,
                            containerColor = Color.White.copy(alpha = 0.14f),
                            contentDescription = "Verifying YouTube Music session",
                        )
                        Text(
                            text = "Verifying YouTube Music session…",
                            color = Color.White,
                            fontSize = 14.sp,
                            fontWeight = FontWeight.SemiBold,
                        )
                    }
                }
            }
        }

        // Security note footer
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .background(Color(0xFF14141D))
                .padding(horizontal = 14.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(Icons.Rounded.Lock, null, tint = Color.White.copy(alpha = 0.6f), modifier = Modifier.size(14.dp))
            Spacer(Modifier.width(8.dp))
            Text(
                text = "Your session is encrypted on this device with Android Keystore and never shared or exported.",
                color = Color.White.copy(alpha = 0.68f),
                fontSize = 11.5.sp,
                lineHeight = 15.sp,
            )
        }
    }
}
