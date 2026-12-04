package com.example.netschooldiary.web

import android.util.Log
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLDecoder
import java.net.URLEncoder

data class DownloadedAttachment(
    val bytes: ByteArray,
    val suggestedFileName: String? = null,
    val contentType: String? = null,
)

class SessionExpiredException : IOException("Сессия истекла, нужно войти заново")

/**
 * Клиент мобильного API «Сетевого города» (`/api/mobile/...`), перенесённый из mobnslib-1.2.1.
 */
class NetSchoolClient(
    initialSession: SessionData,
    private val onSessionUpdated: (SessionData) -> Unit,
) {
    private val baseUrl = initialSession.baseUrl.trimEnd('/')
    private val apiBase = "$baseUrl/api/mobile/"
    private val refreshMutex = Mutex()

    @Volatile
    var session: SessionData = initialSession
        private set

    @Volatile
    var appVersion: String = Config.DEFAULT_APP_VER
        private set

    val debugLog = StringBuilder()

    suspend fun syncAppVersion() = withContext(Dispatchers.IO) {
        runCatching {
            val conn = (URL(
                "${Config.MOBILE_META_URL}/api/v1/mobile/parent/app-versions/published" +
                    "?appVersion=${Config.DEFAULT_APP_VER}&lng=${Config.LNG}"
            ).openConnection() as HttpURLConnection).apply {
                requestMethod = "GET"
                connectTimeout = 8_000
                readTimeout = 8_000
            }
            try {
                if (conn.responseCode in 200..299) {
                    val ver = conn.inputStream.bufferedReader().use { it.readText() }.trim().trim('"')
                    if (ver.isNotBlank() && ver.length < 20) appVersion = ver
                }
            } finally {
                conn.disconnect()
            }
        }
    }

    suspend fun getUsers(): String = apiGet("users", listOf("v" to "2"))

    suspend fun getEducation(studentId: String): String =
        apiGet("education", listOf("studentId" to studentId))

    suspend fun getSubjects(studentId: String, schoolYearId: String): String =
        apiGet("subjects", listOf("studentId" to studentId, "schoolYearId" to schoolYearId))

    suspend fun getTeachers(studentId: String, schoolYearId: String): String =
        apiGet("teachers", listOf("studentId" to studentId, "schoolYearId" to schoolYearId))

    suspend fun getTerms(studentId: String, schoolYearId: String): String =
        apiGet("terms", listOf("studentId" to studentId, "schoolYearId" to schoolYearId))

    suspend fun getTotals(
        studentId: String,
        schoolYearId: String,
        termId: String? = null,
        paramName: String = "termId",
    ): String {
        val params = mutableListOf(
            "studentId" to studentId,
            "schoolYearId" to schoolYearId,
        )
        if (!termId.isNullOrBlank()) {
            params.add(paramName to termId)
        }
        return apiGet("totals", params)
    }

    suspend fun getAnnouncements(studentId: String): String =
        apiGet("announcements", listOf("studentId" to studentId))

    suspend fun getClassmeetings(studentId: String, startDate: String, endDate: String): String =
        apiGet(
            "classmeetings",
            listOf(
                "studentIds" to studentId,
                "startDate" to startDate,
                "endDate" to endDate,
                "extraActivity" to "null",
            ),
        )

    suspend fun getClassmeetingDetail(studentId: String, classmeetingId: String): String =
        apiGet("classmeetings/$classmeetingId", listOf("studentId" to studentId))

    /** Загрузка ДЗ порциями по 20 параллельно (группами по 3 запроса) для быстрого переключения недель. */
    suspend fun getAssignments(studentId: String, classmeetingIds: List<String>): JSONArray = coroutineScope {
        val chunks = classmeetingIds.distinct().chunked(20)
        val arrays = mutableListOf<JSONArray>()
        for (batch in chunks.chunked(3)) {
            val results = batch.map { chunk ->
                async {
                    val params = mutableListOf("studentId" to studentId)
                    chunk.forEach { params.add("classmeetingId" to it) }
                    val raw = runCatching { apiGet("assignments", params) }.getOrNull() ?: return@async null
                    runCatching { JSONArray(raw) }.getOrNull()
                }
            }.awaitAll()
            results.filterNotNull().forEach { arrays.add(it) }
        }
        val all = JSONArray()
        arrays.forEach { arr ->
            for (i in 0 until arr.length()) all.put(arr.get(i))
        }
        all
    }

    /** Метаданные вложений к ДЗ порциями по 20 параллельно. */
    suspend fun getAttachments(assignmentIds: List<String>): JSONArray = coroutineScope {
        val chunks = assignmentIds.distinct().filter { it.isNotBlank() }.chunked(20)
        val arrays = mutableListOf<JSONArray>()
        for (batch in chunks.chunked(3)) {
            val results = batch.map { chunk ->
                async {
                    val params = chunk.map { "assignmentId" to it }
                    val raw = runCatching { apiGet("attachments", params) }.getOrNull() ?: return@async null
                    parseAttachmentsArray(raw)
                }
            }.awaitAll()
            results.filterNotNull().forEach { arrays.add(it) }
        }
        val all = JSONArray()
        arrays.forEach { arr ->
            for (i in 0 until arr.length()) all.put(arr.get(i))
        }
        all
    }

    private fun parseAttachmentsArray(raw: String): JSONArray = runCatching {
        val t = raw.trim()
        when {
            t.startsWith("[") -> JSONArray(t)
            t.startsWith("{") -> {
                val obj = JSONObject(t)
                obj.optJSONArray("items")
                    ?: obj.optJSONArray("attachments")
                    ?: obj.optJSONArray("files")
                    ?: obj.optJSONArray("data")
                    ?: obj.optJSONArray("result")
                    ?: JSONArray()
            }
            else -> JSONArray()
        }
    }.getOrDefault(JSONArray())

    suspend fun getPeriodEvents(
        studentId: String,
        types: List<String> = listOf("HomeworkInfo", "ResultInfo", "TermTotalInfo", "YearTotalInfo"),
        periodDays: Int = 365,
        limit: Int = 100,
        offset: Int = 0,
    ): String {
        val params = mutableListOf(
            "studentId" to studentId,
            "limit" to limit.toString(),
            "offset" to offset.toString(),
            "periodDays" to periodDays.toString(),
        )
        types.forEach { params.add("Types" to it) }
        return apiGet("period-events", params)
    }

    suspend fun getAttendance(studentId: String, schoolYearId: String): String =
        apiGet("attendance", listOf("studentId" to studentId, "schoolYearId" to schoolYearId))

    suspend fun getAbsences(studentId: String, schoolYearId: String): String =
        apiGet("absences", listOf("studentId" to studentId, "schoolYearId" to schoolYearId))

    /** Загружает все оценки и события посещаемости за учебный год по всем типам period-events. */
    suspend fun getAllGradeEvents(
        studentId: String,
        periodDays: Int = 365,
    ): JSONArray = coroutineScope {
        val buckets = listOf(
            async { paginatePeriodEvents(studentId, listOf("ResultInfo"), periodDays) },
            async { paginatePeriodEvents(studentId, listOf("HomeworkInfo"), periodDays) },
            async { paginatePeriodEvents(studentId, listOf("AttendanceInfo"), periodDays) },
            async { paginatePeriodEvents(studentId, emptyList(), periodDays) },
        ).awaitAll()

        val merged = JSONArray()
        val seenRaw = HashSet<String>()
        buckets.forEach { arr ->
            for (i in 0 until arr.length()) {
                val item = arr.get(i)
                val key = item.toString()
                if (seenRaw.add(key)) {
                    merged.put(item)
                }
            }
        }
        merged
    }

    private suspend fun paginatePeriodEvents(
        studentId: String,
        types: List<String>,
        periodDays: Int,
        pageSize: Int = 100,
    ): JSONArray {
        val all = JSONArray()
        val seenFingerprints = HashSet<String>()
        var offset = 0
        for (page in 0 until 25) {
            val raw = runCatching {
                getPeriodEvents(
                    studentId = studentId,
                    types = types,
                    periodDays = periodDays,
                    limit = pageSize,
                    offset = offset,
                )
            }.getOrNull() ?: break

            val arr = parseEventsArray(raw)
            if (arr.length() == 0) break

            val fp = "${arr.length()}|${arr.opt(0)}|${arr.opt(arr.length() - 1)}"
            if (!seenFingerprints.add(fp)) break

            for (i in 0 until arr.length()) all.put(arr.get(i))
            offset += arr.length()
        }
        return all
    }

    /** Загружает недавние события для ленты активности (оценки, домашние работы, посещаемость). */
    suspend fun getRecentActivityEvents(
        studentId: String,
        periodDays: Int = 45,
    ): JSONArray = coroutineScope {
        val gradesDeferred = async {
            runCatching {
                getPeriodEvents(
                    studentId = studentId,
                    types = listOf("ResultInfo"),
                    periodDays = periodDays,
                    limit = 100,
                    offset = 0,
                )
            }.getOrNull()?.let(::parseEventsArray) ?: JSONArray()
        }
        val hwDeferred = async {
            runCatching {
                getPeriodEvents(
                    studentId = studentId,
                    types = listOf("HomeworkInfo"),
                    periodDays = 21,
                    limit = 100,
                    offset = 0,
                )
            }.getOrNull()?.let(::parseEventsArray) ?: JSONArray()
        }
        val allTypesDeferred = async {
            runCatching {
                getPeriodEvents(
                    studentId = studentId,
                    types = emptyList(),
                    periodDays = periodDays,
                    limit = 100,
                    offset = 0,
                )
            }.getOrNull()?.let(::parseEventsArray) ?: JSONArray()
        }
        val merged = JSONArray()
        val seenRaw = HashSet<String>()
        listOf(gradesDeferred.await(), hwDeferred.await(), allTypesDeferred.await()).forEach { arr ->
            for (i in 0 until arr.length()) {
                val item = arr.get(i)
                if (seenRaw.add(item.toString())) {
                    merged.put(item)
                }
            }
        }
        merged
    }

    private fun parseEventsArray(raw: String): JSONArray = runCatching {
        val t = raw.trim()
        when {
            t.startsWith("[") -> JSONArray(t)
            t.startsWith("{") -> {
                val obj = org.json.JSONObject(t)
                obj.optJSONArray("items")
                    ?: obj.optJSONArray("events")
                    ?: obj.optJSONArray("data")
                    ?: obj.optJSONArray("result")
                    ?: JSONArray()
            }
            else -> JSONArray()
        }
    }.getOrDefault(JSONArray())

    fun attachmentDownloadUrl(attachmentId: String): String =
        "${apiBase}attachments/$attachmentId"

    suspend fun downloadAttachment(attachmentId: String): DownloadedAttachment {
        ensureFreshToken()
        val encodedId = enc(attachmentId)
        val candidates = listOf(
            "${apiBase}attachments/$encodedId?appVersion=${enc(appVersion)}&lng=${Config.LNG}",
            "${apiBase}attachments/$encodedId",
            "${apiBase}attachments/$encodedId/download?appVersion=${enc(appVersion)}&lng=${Config.LNG}",
            "${apiBase}attachments/download/$encodedId",
        )
        return try {
            downloadFromCandidates(candidates)
        } catch (e: SessionExpiredException) {
            forceRefresh()
            downloadFromCandidates(candidates)
        }
    }

    private suspend fun downloadFromCandidates(candidates: List<String>): DownloadedAttachment =
        withContext(Dispatchers.IO) {
            var lastError: Throwable? = null
            for (url in candidates) {
                try {
                    return@withContext executeDownload(url)
                } catch (e: SessionExpiredException) {
                    throw e
                } catch (e: HttpNotFoundDownloadException) {
                    lastError = e
                } catch (e: Throwable) {
                    lastError = e
                    break
                }
            }
            throw (lastError ?: IOException("Не удалось скачать файл"))
        }

    private class HttpNotFoundDownloadException(msg: String) : IOException(msg)

    private fun executeDownload(initialUrl: String): DownloadedAttachment {
        val baseHost = runCatching { URL(baseUrl).host }.getOrNull()
        var currentUrl = initialUrl
        for (hop in 0 until 6) {
            val parsedUrl = URL(currentUrl)
            val conn = (parsedUrl.openConnection() as HttpURLConnection).apply {
                requestMethod = "GET"
                instanceFollowRedirects = false
                connectTimeout = 25_000
                readTimeout = 30_000
                setRequestProperty("Accept", "*/*")
                setRequestProperty("User-Agent", "Mozilla/5.0 (Windows NT 10.0; Win64; x64)")
                if (baseHost == null || parsedUrl.host.equals(baseHost, ignoreCase = true)) {
                    setRequestProperty("Authorization", "Bearer ${session.accessToken}")
                }
            }
            try {
                val code = conn.responseCode
                if (code in listOf(301, 302, 303, 307, 308)) {
                    val location = conn.getHeaderField("Location")?.takeIf { it.isNotBlank() }
                        ?: throw IOException("Пустой редирект при скачивании")
                    currentUrl = URL(parsedUrl, location).toString()
                    continue
                }
                if (code == 401 || code == 403) throw SessionExpiredException()
                if (code == 404) throw HttpNotFoundDownloadException("Файл не найден (HTTP 404)")
                if (code !in 200..299) throw IOException("HTTP $code")

                val contentType = conn.contentType?.substringBefore(';')?.trim()?.takeIf { it.isNotBlank() }
                val contentDisp = conn.getHeaderField("Content-Disposition")
                val suggestedName = parseFileNameFromDisposition(contentDisp)
                val bytes = conn.inputStream.use { it.readBytes() }
                if (bytes.isEmpty()) throw IOException("Получен пустой файл")
                return DownloadedAttachment(
                    bytes = bytes,
                    suggestedFileName = suggestedName,
                    contentType = contentType,
                )
            } finally {
                conn.disconnect()
            }
        }
        throw IOException("Слишком много перенаправлений при скачивании")
    }

    private fun parseFileNameFromDisposition(header: String?): String? {
        if (header.isNullOrBlank()) return null
        val utf8Match = Regex("""filename\*\s*=\s*(?:UTF-8|utf-8)?''([^;]+)""", RegexOption.IGNORE_CASE)
            .find(header)?.groupValues?.getOrNull(1)?.trim()?.trim('"')
        if (!utf8Match.isNullOrBlank()) {
            return runCatching { URLDecoder.decode(utf8Match, "UTF-8") }.getOrDefault(utf8Match)
        }
        val plainMatch = Regex("""filename\s*=\s*"?([^";]+)"?""", RegexOption.IGNORE_CASE)
            .find(header)?.groupValues?.getOrNull(1)?.trim()
        return plainMatch?.takeIf { it.isNotBlank() }
    }

    private suspend fun apiGet(endpoint: String, params: List<Pair<String, String>>): String {
        ensureFreshToken()
        val fullParams = params + listOf("appVersion" to appVersion, "lng" to Config.LNG)
        val query = fullParams.joinToString("&") { (k, v) -> "${enc(k)}=${enc(v)}" }
        val url = "$apiBase$endpoint?$query"

        return try {
            executeGet(url, session.accessToken, endpoint)
        } catch (e: SessionExpiredException) {
            forceRefresh()
            executeGet(url, session.accessToken, endpoint)
        }
    }

    private suspend fun ensureFreshToken() {
        if (!session.isExpired()) return
        forceRefresh()
    }

    private suspend fun forceRefresh() {
        refreshMutex.withLock {
            if (!session.isExpired()) return
            if (session.refreshToken.isBlank()) throw SessionExpiredException()
            val refreshed = SgoAuth.refresh(baseUrl, session.refreshToken)
                .copy(studentId = session.studentId)
            session = refreshed
            onSessionUpdated(refreshed)
        }
    }

    private suspend fun executeGet(fullUrl: String, token: String, label: String): String =
        withContext(Dispatchers.IO) {
            val conn = (URL(fullUrl).openConnection() as HttpURLConnection).apply {
                requestMethod = "GET"
                connectTimeout = 15_000
                readTimeout = 15_000
                setRequestProperty("Accept", "application/json")
                setRequestProperty("Authorization", "Bearer $token")
                setRequestProperty("User-Agent", "Mozilla/5.0 (Windows NT 10.0; Win64; x64)")
            }
            try {
                val code = conn.responseCode
                val stream = if (code in 200..299) conn.inputStream else (conn.errorStream ?: conn.inputStream)
                val body = stream.bufferedReader(Charsets.UTF_8).use { it.readText() }
                if (code == 401 || code == 403) throw SessionExpiredException()
                if (code !in 200..299) throw IOException("HTTP $code ($label): ${body.take(200)}")
                if (body.trimStart().startsWith("<")) throw SessionExpiredException()

                Log.d("NetSchool", "[$label] ${body.take(1500)}")
                synchronized(debugLog) {
                    if (debugLog.length < 24_000) {
                        debugLog.append("=== ").append(label).append(" ===\n")
                            .append(body.take(2500)).append("\n\n")
                    }
                }
                body
            } finally {
                conn.disconnect()
            }
        }

    private fun enc(v: String): String = URLEncoder.encode(v, "UTF-8")
}
