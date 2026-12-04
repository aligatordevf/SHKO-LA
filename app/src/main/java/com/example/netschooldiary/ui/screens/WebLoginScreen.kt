package com.example.netschooldiary.ui.screens

import android.annotation.SuppressLint
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.util.Log
import android.view.View
import android.view.ViewGroup
import android.webkit.CookieManager
import android.webkit.RenderProcessGoneDetail
import android.webkit.WebResourceError
import android.webkit.WebResourceRequest
import android.webkit.WebSettings
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import com.example.netschooldiary.ui.components.WhiteCard
import com.example.netschooldiary.ui.theme.AppColors
import com.example.netschooldiary.ui.theme.AppText
import com.example.netschooldiary.web.EsiaCompleteResult
import com.example.netschooldiary.web.EsiaStart
import com.example.netschooldiary.web.SessionData
import com.example.netschooldiary.web.SgoAuth
import io.github.suqi8.coui.kmp.basic.Button
import io.github.suqi8.coui.kmp.basic.ButtonDefaults
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.suspendCancellableCoroutine
import org.json.JSONTokener
import kotlin.coroutines.resume

private fun decodeJsResult(raw: String?): String? {
    if (raw.isNullOrBlank() || raw == "null") return null
    return runCatching { JSONTokener(raw).nextValue() as? String }.getOrNull()?.takeIf { it.isNotEmpty() }
}

private fun destroyWebViewSafely(view: WebView) {
    runCatching {
        view.stopLoading()
        view.webChromeClient = null
        (view.parent as? ViewGroup)?.removeView(view)
        view.destroy()
    }
}

private suspend fun readAtFromWebView(view: WebView): String? =
    suspendCancellableCoroutine { cont ->
        view.evaluateJavascript(
            "(function(){try{return sessionStorage.getItem('at')||localStorage.getItem('at');}catch(e){return null;}})()"
        ) { raw ->
            if (cont.isActive) cont.resume(decodeJsResult(raw))
        }
    }

@SuppressLint("SetJavaScriptEnabled")
@Composable
fun WebLoginScreen(
    baseUrl: String,
    onSession: (SessionData) -> Unit,
    onError: (String) -> Unit,
    onCancel: () -> Unit,
) {
    BackHandler(onBack = onCancel)
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val defaultWebUa = remember { runCatching { WebSettings.getDefaultUserAgent(context) }.getOrNull() }

    var esiaStart by remember { mutableStateOf<EsiaStart?>(null) }
    var exchanging by remember { mutableStateOf(false) }
    var pickState by remember { mutableStateOf<EsiaCompleteResult.PickUser?>(null) }
    var webError by remember { mutableStateOf<String?>(null) }
    var webAttempt by remember { mutableIntStateOf(0) }
    val startedExchange = remember(webAttempt) { booleanArrayOf(false) }
    val visitedExternalIdp = remember(webAttempt) { booleanArrayOf(false) }

    LaunchedEffect(baseUrl, webAttempt) {
        esiaStart = null
        try {
            val start = SgoAuth.startEsiaLogin(baseUrl, userAgent = defaultWebUa)
            val cleanBase = baseUrl.trimEnd('/')
            val cm = CookieManager.getInstance()
            cm.setAcceptCookie(true)
            start.setCookies.forEach { cookie ->
                cm.setCookie(cleanBase, cookie)
            }
            cm.flush()
            esiaStart = start
        } catch (e: Exception) {
            onError("Не удалось начать вход через Госуслуги: ${e.message}")
        }
    }

    fun launchExchange(
        cleanBase: String,
        effectiveLoginState: String,
        webView: WebView?,
    ) {
        if (startedExchange[0]) return
        startedExchange[0] = true
        exchanging = true

        val cm = CookieManager.getInstance()
        cm.flush()
        val cookies = cm.getCookie(cleanBase).orEmpty()

        scope.launch {
            try {
                when (val res = SgoAuth.completeEsiaLogin(
                    baseUrl = cleanBase,
                    loginState = effectiveLoginState,
                    cookieHeader = cookies,
                    userAgent = defaultWebUa,
                )) {
                    is EsiaCompleteResult.Success -> onSession(res.session)
                    is EsiaCompleteResult.PickUser -> {
                        exchanging = false
                        pickState = res
                    }
                }
            } catch (e: Exception) {
                // Если страница СГО уже успела сама вызвать /webapi/auth/login и записать at в storage
                var fallbackAt: String? = null
                if (webView != null) {
                    repeat(6) {
                        fallbackAt = runCatching { readAtFromWebView(webView) }.getOrNull()
                        if (!fallbackAt.isNullOrBlank()) return@repeat
                        delay(350)
                    }
                }
                if (!fallbackAt.isNullOrBlank()) {
                    val freshCookies = CookieManager.getInstance().getCookie(cleanBase).orEmpty()
                    runCatching {
                        SgoAuth.exchangeAtToken(cleanBase, fallbackAt!!, freshCookies, defaultWebUa)
                    }.onSuccess { onSession(it) }
                        .onFailure {
                            exchanging = false
                            startedExchange[0] = false
                            onError("Ошибка получения токена: ${it.message}")
                        }
                } else {
                    exchanging = false
                    startedExchange[0] = false
                    onError("Не удалось завершить вход: ${e.message}")
                }
            }
        }
    }

    Box(Modifier.fillMaxSize().background(Color.White).systemBarsPadding()) {
        val start = esiaStart
        if (start != null && pickState == null && webError == null) {
            key(webAttempt, start.loginState) {
                val useSoftwareLayer = webAttempt > 0
                AndroidView(
                    modifier = Modifier.fillMaxSize(),
                    factory = { ctx ->
                        WebView(ctx).apply {
                            layoutParams = ViewGroup.LayoutParams(
                                ViewGroup.LayoutParams.MATCH_PARENT,
                                ViewGroup.LayoutParams.MATCH_PARENT,
                            )
                            if (useSoftwareLayer) {
                                setLayerType(View.LAYER_TYPE_SOFTWARE, null)
                            }
                            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                                setRendererPriorityPolicy(WebView.RENDERER_PRIORITY_IMPORTANT, false)
                            }
                            settings.javaScriptEnabled = true
                            settings.domStorageEnabled = true
                            settings.useWideViewPort = true
                            settings.loadWithOverviewMode = true
                            defaultWebUa?.let { settings.userAgentString = it }
                            val cm = CookieManager.getInstance()
                            cm.setAcceptCookie(true)
                            cm.setAcceptThirdPartyCookies(this, true)

                            webViewClient = object : WebViewClient() {
                                override fun shouldOverrideUrlLoading(
                                    view: WebView,
                                    request: WebResourceRequest,
                                ): Boolean {
                                    val u = request.url.toString()
                                    if (!u.startsWith("http://") && !u.startsWith("https://")) {
                                        // Поддержка внешних диплинков (например, Госключ / MAX) без падения WebView
                                        runCatching {
                                            context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(u)))
                                        }
                                        return true
                                    }

                                    val cleanBase = baseUrl.trimEnd('/')
                                    if (!u.startsWith(cleanBase)) {
                                        visitedExternalIdp[0] = true
                                        return false
                                    }

                                    val isEsiaEndpoint = u.contains("/webapi/", ignoreCase = true) ||
                                        u.contains("crosslogin", ignoreCase = true)
                                    if (visitedExternalIdp[0] && !isEsiaEndpoint) {
                                        // Перехватываем возврат с ЕСИА до загрузки SPA, чтобы SPA не успел протухнуть loginState
                                        val urlState = runCatching {
                                            Uri.parse(u).getQueryParameter("loginState")
                                        }.getOrNull()?.takeIf { it.isNotBlank() }
                                        launchExchange(cleanBase, urlState ?: start.loginState, view)
                                        return true
                                    }
                                    return false
                                }

                                override fun onRenderProcessGone(
                                    view: WebView,
                                    detail: RenderProcessGoneDetail,
                                ): Boolean {
                                    val crashed = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                                        detail.didCrash()
                                    } else {
                                        true
                                    }
                                    Log.w("WebLoginScreen", "WebView renderer gone (didCrash=$crashed, attempt=$webAttempt)")
                                    destroyWebViewSafely(view)
                                    exchanging = false
                                    if (webAttempt == 0) {
                                        webAttempt++
                                    } else {
                                        webError = "Браузерный модуль входа был перезапущен системой. Нажмите «Повторить»."
                                    }
                                    return true
                                }

                                override fun onReceivedError(
                                    view: WebView,
                                    request: WebResourceRequest,
                                    error: WebResourceError,
                                ) {
                                    if (!request.isForMainFrame) return
                                    val code = error.errorCode
                                    val isNetworkFailure = code == ERROR_HOST_LOOKUP ||
                                        code == ERROR_CONNECT ||
                                        code == ERROR_TIMEOUT ||
                                        code == ERROR_IO
                                    if (isNetworkFailure) {
                                        exchanging = false
                                        webError = "Не удалось загрузить страницу входа (${error.description})"
                                    }
                                }

                                override fun onPageFinished(view: WebView, url: String) {
                                    val cleanBase = baseUrl.trimEnd('/')
                                    if (!url.startsWith(cleanBase)) {
                                        visitedExternalIdp[0] = true
                                        return
                                    }
                                    if (startedExchange[0]) return
                                    val isEsiaEndpoint = url.contains("/webapi/", ignoreCase = true) ||
                                        url.contains("crosslogin", ignoreCase = true)
                                    if (!isEsiaEndpoint && visitedExternalIdp[0]) {
                                        val urlState = runCatching {
                                            Uri.parse(url).getQueryParameter("loginState")
                                        }.getOrNull()?.takeIf { it.isNotBlank() }
                                        launchExchange(cleanBase, urlState ?: start.loginState, view)
                                    }
                                }
                            }
                            loadUrl(start.authUrl)
                        }
                    },
                    onRelease = { destroyWebViewSafely(it) },
                )
            }
        }

        webError?.let { err ->
            Column(
                Modifier
                    .fillMaxSize()
                    .background(AppColors.Background)
                    .padding(24.dp),
                verticalArrangement = Arrangement.Center,
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                WhiteCard {
                    Text("Ошибка страницы входа", style = AppText.LessonTitle)
                    Text(err, style = AppText.CurrentMeta)
                    Button(
                        onClick = {
                            webError = null
                            webAttempt++
                        },
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("retry_web_login_button"),
                        cornerRadius = 16.dp,
                        colors = ButtonDefaults.buttonColorsPrimary(
                            color = AppColors.Accent,
                            contentColor = AppColors.OnAccent,
                        ),
                    ) {
                        Text("Повторить", color = AppColors.OnAccent)
                    }
                }
            }
        }

        pickState?.let { pick ->
            Column(
                Modifier
                    .fillMaxSize()
                    .background(AppColors.Background)
                    .padding(16.dp),
                verticalArrangement = Arrangement.Center,
            ) {
                Text("Выберите ученика", style = AppText.LargeTitle)
                Column(Modifier.padding(top = 16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    pick.users.forEach { user ->
                        WhiteCard(
                            modifier = Modifier.fillMaxWidth(),
                            onClick = {
                                exchanging = true
                                scope.launch {
                                    try {
                                        val res = SgoAuth.completeEsiaLogin(
                                            baseUrl = baseUrl,
                                            loginState = pick.loginState,
                                            cookieHeader = pick.cookieHeader,
                                            chosenUserId = user.id,
                                            userAgent = defaultWebUa,
                                        )
                                        if (res is EsiaCompleteResult.Success) onSession(res.session)
                                    } catch (e: Exception) {
                                        exchanging = false
                                        onError("Ошибка входа: ${e.message}")
                                    }
                                }
                            },
                        ) {
                            Text(user.name, style = AppText.ItemTitle)
                        }
                    }
                }
            }
        }

        if (esiaStart == null || exchanging) {
            Box(
                Modifier
                    .fillMaxSize()
                    .background(AppColors.Background.copy(alpha = 0.92f)),
                contentAlignment = Alignment.Center,
            ) {
                Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    CircularProgressIndicator(color = AppColors.Ink)
                    Text(
                        if (exchanging) "Получаем доступ к дневнику..." else "Открываем Госуслуги...",
                        style = AppText.CurrentMeta,
                    )
                }
            }
        }

        TextButton(
            onClick = onCancel,
            modifier = Modifier
                .align(Alignment.TopEnd)
                .padding(8.dp)
                .testTag("cancel_web_login_button"),
        ) {
            Text(
                text = "Отмена",
                color = if (esiaStart == null || exchanging || pickState != null || webError != null) AppColors.TextPrimary else Color(0xFF131315),
            )
        }
    }
}
