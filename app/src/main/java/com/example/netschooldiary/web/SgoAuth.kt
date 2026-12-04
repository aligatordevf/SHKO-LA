package com.example.netschooldiary.web

import android.util.Log
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder

data class EsiaStart(
    val loginState: String,
    val authUrl: String,
    val setCookies: List<String> = emptyList(),
)

data class EsiaUser(val id: String, val name: String)

data class ServerEndpoint(val name: String, val url: String)

sealed interface EsiaCompleteResult {
    data class Success(val session: SessionData) : EsiaCompleteResult
    data class PickUser(
        val loginState: String,
        val cookieHeader: String,
        val users: List<EsiaUser>,
    ) : EsiaCompleteResult
}

private class SimpleCookieJar(initialHeader: String = "") {
    private val map = linkedMapOf<String, String>()

    init {
        if (initialHeader.isNotBlank()) {
            initialHeader.split(";").forEach { part ->
                val idx = part.indexOf('=')
                if (idx > 0) {
                    val name = part.substring(0, idx).trim()
                    val value = part.substring(idx + 1).trim()
                    if (name.isNotEmpty()) map[name] = value
                }
            }
        }
    }

    fun absorb(setCookies: List<String>) {
        setCookies.forEach { raw ->
            val pair = raw.substringBefore(';').trim()
            val idx = pair.indexOf('=')
            if (idx > 0) {
                val name = pair.substring(0, idx).trim()
                val value = pair.substring(idx + 1).trim()
                if (name.isNotEmpty()) {
                    if (value.isEmpty() || value == "\"\"") map.remove(name) else map[name] = value
                }
            }
        }
    }

    fun asHeader(): String = map.entries.joinToString("; ") { "${it.key}=${it.value}" }
}

object SgoAuth {
    private const val TAG = "NetSchoolAuth"
    private const val DEFAULT_UA = "Mozilla/5.0 (Linux; Android 14) AppleWebKit/537.36 Chrome/126.0 Mobile Safari/537.36"

    suspend fun startEsiaLogin(
        baseUrl: String,
        userAgent: String? = null,
    ): EsiaStart = withContext(Dispatchers.IO) {
        val base = baseUrl.trimEnd('/')
        val ua = userAgent?.takeIf { it.isNotBlank() } ?: DEFAULT_UA
        val resp = postFormWithHeaders(
            fullUrl = "$base/webapi/auth/login-state",
            form = mapOf("mobile" to "1"),
            userAgent = ua,
            origin = base,
        )
        val loginState = resp.body.trim().trim('"')
        if (loginState.isBlank()) throw IOException("Не удалось получить loginState от сервера")

        val authUrl = "$base/webapi/sso/esia/crosslogin" +
            "?loginState=${enc(loginState)}&esia_permissions=1&esia_role=1"
        Log.d(TAG, "startEsiaLogin: loginState len=${loginState.length}, cookies=${resp.setCookies.size}")
        EsiaStart(loginState, authUrl, resp.setCookies)
    }

    suspend fun completeEsiaLogin(
        baseUrl: String,
        loginState: String,
        cookieHeader: String,
        chosenUserId: String? = null,
        userAgent: String? = null,
    ): EsiaCompleteResult = withContext(Dispatchers.IO) {
        val base = baseUrl.trimEnd('/')
        val ua = userAgent?.takeIf { it.isNotBlank() } ?: DEFAULT_UA
        val jar = SimpleCookieJar(cookieHeader)

        val userId = if (chosenUserId != null) {
            chosenUserId
        } else {
            val accResp = getWithHeaders(
                "$base/webapi/sso/esia/account-info?loginState=${enc(loginState)}",
                cookieHeader = jar.asHeader(),
                userAgent = ua,
                extraHeaders = mapOf("Referer" to "$base/"),
            )
            jar.absorb(accResp.setCookies)
            Log.d(TAG, "account-info: ${accResp.body}")
            val usersArr = JSONObject(accResp.body).optJSONArray("users") ?: JSONArray()
            val users = (0 until usersArr.length()).mapNotNull { i ->
                val obj = usersArr.optJSONObject(i) ?: return@mapNotNull null
                val id = obj.optString("id").ifBlank { return@mapNotNull null }
                val name = obj.optString("name").ifBlank {
                    listOf(obj.optString("lastName"), obj.optString("firstName"))
                        .filter { it.isNotBlank() }
                        .joinToString(" ")
                        .ifBlank { "Профиль $id" }
                }
                EsiaUser(id, name)
            }
            if (users.isEmpty()) throw IOException("В ответе ЕСИА нет доступных профилей")
            if (users.size > 1) {
                return@withContext EsiaCompleteResult.PickUser(loginState, jar.asHeader(), users)
            }
            users.first().id
        }

        val loginResp = postFormWithHeaders(
            "$base/webapi/auth/login",
            mapOf(
                "idp" to "esia",
                "loginState" to loginState,
                "LoginType" to "8",
                "lscope" to userId,
            ),
            cookieHeader = jar.asHeader(),
            userAgent = ua,
            origin = base,
        )
        jar.absorb(loginResp.setCookies)
        val at = JSONObject(loginResp.body).optString("at")
        if (at.isBlank()) throw IOException("Сервер не вернул токен at")

        val session = exchangeAtToken(base, at, jar.asHeader(), ua)
        EsiaCompleteResult.Success(session)
    }

    suspend fun exchangeAtToken(
        baseUrl: String,
        atToken: String,
        cookieHeader: String,
        userAgent: String? = null,
    ): SessionData = withContext(Dispatchers.IO) {
        val base = baseUrl.trimEnd('/')
        val ua = userAgent?.takeIf { it.isNotBlank() } ?: DEFAULT_UA
        val jar = SimpleCookieJar(cookieHeader)
        val pinResp = getWithHeaders(
            "$base/webapi/mysettings/mobile/pincode",
            cookieHeader = jar.asHeader(),
            userAgent = ua,
            extraHeaders = mapOf("at" to atToken, "Referer" to "$base/"),
        )
        jar.absorb(pinResp.setCookies)
        val userCode = JSONObject(pinResp.body).optString("userCode")
        if (userCode.isBlank()) throw IOException("Не удалось получить pincode (userCode)")

        val tokenResp = postFormWithHeaders(
            "${Config.IDENTITY_URL}/connect/token",
            mapOf(
                "grant_type" to "urn:ietf:params:oauth:grant-type:device_code",
                "device_code" to userCode,
                "client_id" to Config.CLIENT_ID,
                "client_secret" to Config.CLIENT_SECRET,
            ),
            userAgent = ua,
        )
        val json = JSONObject(tokenResp.body)
        val accessToken = json.optString("access_token")
        val refreshToken = json.optString("refresh_token")
        val expiresIn = json.optLong("expires_in", 3600L)
        if (accessToken.isBlank()) throw IOException("Не удалось получить access_token")

        runCatching {
            getWithHeaders(
                "$base/logout",
                cookieHeader = jar.asHeader(),
                userAgent = ua,
                extraHeaders = mapOf("at" to atToken),
            )
        }

        SessionData(
            baseUrl = base,
            accessToken = accessToken,
            refreshToken = refreshToken,
            expiresAtMs = System.currentTimeMillis() + expiresIn * 1000L,
        )
    }

    suspend fun refresh(baseUrl: String, refreshToken: String): SessionData = withContext(Dispatchers.IO) {
        val tokenResp = postFormWithHeaders(
            "${Config.IDENTITY_URL}/connect/token",
            mapOf(
                "grant_type" to "refresh_token",
                "refresh_token" to refreshToken,
                "client_id" to Config.CLIENT_ID,
                "client_secret" to Config.CLIENT_SECRET,
            ),
            throwSessionExpiredOnAuthError = true,
        )
        val json = JSONObject(tokenResp.body)
        val access = json.optString("access_token")
        val newRefresh = json.optString("refresh_token").ifBlank { refreshToken }
        val expiresIn = json.optLong("expires_in", 3600L)
        if (access.isBlank()) throw SessionExpiredException()

        SessionData(
            baseUrl = baseUrl.trimEnd('/'),
            accessToken = access,
            refreshToken = newRefresh,
            expiresAtMs = System.currentTimeMillis() + expiresIn * 1000L,
        )
    }

    suspend fun fetchServers(): List<ServerEndpoint> = withContext(Dispatchers.IO) {
        val raw = getWithHeaders(
            "${Config.MOBILE_META_URL}/api/v1/mobile/parent/end-points" +
                "?appVersion=${Config.DEFAULT_APP_VER}&lng=${Config.LNG}"
        ).body
        val result = mutableListOf<ServerEndpoint>()
        val trimmed = raw.trim()
        if (trimmed.startsWith("[")) {
            val arr = JSONArray(trimmed)
            for (i in 0 until arr.length()) {
                val o = arr.optJSONObject(i) ?: continue
                val url = o.optString("url").ifBlank { o.optString("endpoint") }
                val name = o.optString("name").ifBlank { o.optString("regionName").ifBlank { url } }
                if (url.startsWith("http")) result.add(ServerEndpoint(name, url.trimEnd('/')))
            }
        } else if (trimmed.startsWith("{")) {
            val obj = JSONObject(trimmed)
            val arr = obj.optJSONArray("items") ?: obj.optJSONArray("data") ?: obj.optJSONArray("endPoints")
            if (arr != null) {
                for (i in 0 until arr.length()) {
                    val o = arr.optJSONObject(i) ?: continue
                    val url = o.optString("url").ifBlank { o.optString("endpoint") }
                    val name = o.optString("name").ifBlank { o.optString("regionName").ifBlank { url } }
                    if (url.startsWith("http")) result.add(ServerEndpoint(name, url.trimEnd('/')))
                }
            }
        }
        result
    }

    private data class HttpResponse(val body: String, val setCookies: List<String>)

    private fun getWithHeaders(
        fullUrl: String,
        cookieHeader: String = "",
        userAgent: String = DEFAULT_UA,
        extraHeaders: Map<String, String> = emptyMap(),
        throwSessionExpiredOnAuthError: Boolean = false,
    ): HttpResponse {
        val conn = (URL(fullUrl).openConnection() as HttpURLConnection).apply {
            requestMethod = "GET"
            connectTimeout = 15_000
            readTimeout = 15_000
            setRequestProperty("User-Agent", userAgent)
            setRequestProperty("Accept", "application/json, text/plain, */*")
            if (cookieHeader.isNotBlank()) setRequestProperty("Cookie", cookieHeader)
            extraHeaders.forEach { (k, v) -> setRequestProperty(k, v) }
        }
        return readBody(conn, fullUrl, throwSessionExpiredOnAuthError)
    }

    private fun postFormWithHeaders(
        fullUrl: String,
        form: Map<String, String>,
        cookieHeader: String = "",
        userAgent: String = DEFAULT_UA,
        origin: String? = null,
        throwSessionExpiredOnAuthError: Boolean = false,
    ): HttpResponse {
        val bodyBytes = form.entries
            .joinToString("&") { (k, v) -> "${enc(k)}=${enc(v)}" }
            .toByteArray(Charsets.UTF_8)
        val conn = (URL(fullUrl).openConnection() as HttpURLConnection).apply {
            requestMethod = "POST"
            doOutput = true
            connectTimeout = 15_000
            readTimeout = 15_000
            setRequestProperty("User-Agent", userAgent)
            setRequestProperty("Accept", "application/json, text/plain, */*")
            setRequestProperty("Content-Type", "application/x-www-form-urlencoded; charset=UTF-8")
            if (!origin.isNullOrBlank()) {
                setRequestProperty("Origin", origin)
                setRequestProperty("Referer", "$origin/")
            }
            if (cookieHeader.isNotBlank()) setRequestProperty("Cookie", cookieHeader)
            outputStream.use { it.write(bodyBytes) }
        }
        return readBody(conn, fullUrl, throwSessionExpiredOnAuthError)
    }

    private fun readBody(
        conn: HttpURLConnection,
        fullUrl: String,
        throwSessionExpiredOnAuthError: Boolean,
    ): HttpResponse {
        try {
            val code = conn.responseCode
            val stream = if (code in 200..299) conn.inputStream else (conn.errorStream ?: conn.inputStream)
            val text = stream.bufferedReader(Charsets.UTF_8).use { it.readText() }
            if (throwSessionExpiredOnAuthError && (code == 401 || code == 403)) {
                throw SessionExpiredException()
            }
            if (code !in 200..299) {
                val path = runCatching { URL(fullUrl).path }.getOrDefault(fullUrl)
                throw IOException("HTTP $code ($path): ${text.take(200)}")
            }
            val cookies = conn.headerFields.entries
                .filter { it.key.equals("Set-Cookie", ignoreCase = true) }
                .flatMap { it.value.orEmpty() }
            return HttpResponse(text, cookies)
        } finally {
            conn.disconnect()
        }
    }

    private fun enc(v: String): String = URLEncoder.encode(v, "UTF-8")
}
