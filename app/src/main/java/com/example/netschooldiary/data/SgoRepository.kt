package com.example.netschooldiary.data

import com.example.netschooldiary.web.NetSchoolClient
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale

class SgoRepository(val client: NetSchoolClient) {

    private var cachedTotalsRaw: String = "[]"
    private val cachedTotalsByTerm = mutableMapOf<String, String>()
    private var cachedSubjectNames: Map<String, String> = emptyMap()
    private var cachedTerms: List<TermInfo> = emptyList()
    private var cachedTeachers: Map<String, String> = emptyMap()
    private var cachedTeachersById: Map<String, String> = emptyMap()
    private var cachedRecentEvents: JSONArray = JSONArray()
    private var cachedAttendance: List<AttendanceRecord> = emptyList()
    private var cachedCurrentTermId: String? = null
    private val enrichedLessonsCache = mutableMapOf<String, Pair<String?, String?>>()

    suspend fun loadInitial(
        preferredStudentId: String? = null,
        weekDate: Date = Date(),
    ): Pair<DiaryData, Set<String>> = coroutineScope {
        client.syncAppVersion()

        val usersRaw = client.getUsers()
        val students = SgoParser.parseUsers(usersRaw)
        val profile = students.firstOrNull { it.id == preferredStudentId }
            ?: students.firstOrNull()
            ?: SampleData.emptyProfile

        val eduRaw = client.getEducation(profile.id)
        val schoolYearId = SgoParser.parseSchoolYearId(eduRaw)

        // Загружаем сразу 3 недели (-1, 0, +1 = 21 день), чтобы свайп по дням и неделям работал мгновенно
        val initialDates = listOf(-1, 0, 1).map { shiftWeeks(weekDate, it) }

        val subjectsDeferred = async {
            if (schoolYearId.isNotBlank()) runCatching { client.getSubjects(profile.id, schoolYearId) }
                .onFailure { client.debugLog.append("subjects err: ${it.message}\n") }
                .getOrDefault("[]")
            else "[]"
        }
        val teachersDeferred = async {
            if (schoolYearId.isNotBlank()) runCatching { client.getTeachers(profile.id, schoolYearId) }
                .onFailure { client.debugLog.append("teachers err: ${it.message}\n") }
                .getOrDefault("[]")
            else "[]"
        }
        val termsDeferred = async {
            if (schoolYearId.isNotBlank()) runCatching { client.getTerms(profile.id, schoolYearId) }
                .onFailure { client.debugLog.append("terms err: ${it.message}\n") }
                .getOrDefault("[]")
            else "[]"
        }
        val totalsDeferred = async {
            if (schoolYearId.isNotBlank()) runCatching { client.getTotals(profile.id, schoolYearId) }
                .onFailure { client.debugLog.append("totals err: ${it.message}\n") }
                .getOrDefault("[]")
            else "[]"
        }
        val eventsDeferred = async {
            runCatching { client.getAllGradeEvents(profile.id, periodDays = 365) }
                .onFailure { client.debugLog.append("period-events err: ${it.message}\n") }
                .getOrDefault(JSONArray())
        }
        val recentEventsDeferred = async {
            runCatching { client.getRecentActivityEvents(profile.id, periodDays = 45) }
                .onFailure { client.debugLog.append("recent-events err: ${it.message}\n") }
                .getOrDefault(JSONArray())
        }
        val announcementsDeferred = async {
            runCatching { client.getAnnouncements(profile.id) }.getOrDefault("[]")
        }
        val attendanceDeferred = async {
            if (schoolYearId.isNotBlank()) runCatching { client.getAttendance(profile.id, schoolYearId) }.getOrDefault("[]")
            else "[]"
        }
        val absencesDeferred = async {
            if (schoolYearId.isNotBlank()) runCatching { client.getAbsences(profile.id, schoolYearId) }.getOrDefault("[]")
            else "[]"
        }

        val weeksClassmeetingsDeferred = initialDates.map { d ->
            val bounds = weekBounds(d)
            bounds.first to async {
                runCatching { client.getClassmeetings(profile.id, bounds.first, bounds.second) }.getOrNull()
            }
        }

        val subjectsRaw = subjectsDeferred.await()
        val teachersRaw = teachersDeferred.await()
        val subjectNames = SgoParser.parseSubjects(subjectsRaw)
        cachedSubjectNames = subjectNames
        val terms = SgoParser.parseTerms(termsDeferred.await())
        cachedTerms = terms
        cachedTotalsRaw = totalsDeferred.await()

        cachedTeachersById = SgoParser.parseTeachersById(teachersRaw)
        cachedTeachers = buildMap {
            putAll(SgoParser.parseSubjectTeachers(subjectsRaw, subjectNames))
            putAll(SgoParser.parseSubjectTeachers(teachersRaw, subjectNames))
            putAll(SgoParser.parseSubjectTeachers(cachedTotalsRaw, subjectNames))
        }

        // Предзагружаем итоги для всех триместров (1, 2, 3) параллельно
        cachedTotalsByTerm.clear()
        if (schoolYearId.isNotBlank() && terms.isNotEmpty()) {
            terms.map { term ->
                async {
                    var raw = runCatching { client.getTotals(profile.id, schoolYearId, term.id, "termId") }.getOrNull()
                    if (!SgoParser.hasTotalsItems(raw)) {
                        raw = runCatching { client.getTotals(profile.id, schoolYearId, term.id, "periodId") }.getOrNull()
                    }
                    term.id to raw
                }
            }.awaitAll().forEach { (termId, raw) ->
                if (SgoParser.hasTotalsItems(raw)) {
                    cachedTotalsByTerm[termId] = raw!!
                }
            }
            if (cachedTotalsByTerm.size >= 2) {
                val normalizedBase = cachedTotalsRaw.trim()
                val allSameUntagged = cachedTotalsByTerm.values.all { raw ->
                    raw.trim() == normalizedBase && !SgoParser.hasExplicitTermIds(raw)
                }
                if (allSameUntagged) {
                    cachedTotalsByTerm.clear()
                }
            }
        }

        val todayIso = SimpleDateFormat("yyyy-MM-dd", Locale.US).format(Date())
        val currentTermId = terms.firstOrNull { it.isCurrent }?.id
            ?: terms.lastOrNull { it.startDate.isNotBlank() && it.startDate <= todayIso }?.id
            ?: terms.firstOrNull()?.id
        cachedCurrentTermId = currentTermId

        val loadedWeekKeys = mutableSetOf<String>()
        val weekResults = weeksClassmeetingsDeferred.map { (mondayKey, deferredRaw) ->
            async {
                val raw = deferredRaw.await() ?: return@async mondayKey to emptyMap()
                val lessons = loadLessonsWithDetails(profile.id, raw, subjectNames)
                mondayKey to lessons
            }
        }.awaitAll()

        val lessonsByDate = linkedMapOf<String, List<Lesson>>()
        weekResults.forEach { (mondayKey, map) ->
            loadedWeekKeys.add(mondayKey)
            lessonsByDate.putAll(map)
        }
        cachedTeachers = cachedTeachers + collectTeachers(lessonsByDate)

        val recentEventsArr = recentEventsDeferred.await()
        cachedRecentEvents = recentEventsArr
        val eventsArr = eventsDeferred.await()
        val attendanceRaw = attendanceDeferred.await()
        val absencesRaw = absencesDeferred.await()

        val (activity, recentFeed, averages, attendanceRecords) = withContext(Dispatchers.Default) {
            val baseMarks = SgoParser.parsePeriodEvents(eventsArr, subjectNames)
            val recentMarks = SgoParser.parsePeriodEvents(recentEventsArr, subjectNames)
            val combined = (baseMarks + recentMarks)
                .distinctBy { "${it.rawDate}|${it.subject.trim().lowercase()}|${it.grade}|${it.sourceId ?: it.kind}" }

            val extraAttendance = (
                SgoParser.parseAttendanceEvents(eventsArr, subjectNames) +
                    SgoParser.parseAttendanceEvents(recentEventsArr, subjectNames) +
                    SgoParser.parseAttendanceEvents(attendanceRaw, subjectNames) +
                    SgoParser.parseAttendanceEvents(absencesRaw, subjectNames)
                ).distinctBy { "${it.rawDate}|${it.subject.trim().lowercase()}|${it.type.name}" }
            cachedAttendance = extraAttendance

            val feed = SgoParser.parseActivityFeed(
                recentEventsArr = recentEventsArr,
                gradeActivity = combined,
                lessonsByDate = lessonsByDate,
                subjectNames = subjectNames,
                terms = terms,
                currentTermId = currentTermId,
            )
            val avgs = SgoParser.parseAverages(
                totalsRaw = cachedTotalsRaw,
                termTotalsRaw = currentTermId?.let { cachedTotalsByTerm[it] },
                subjectNames = subjectNames,
                activity = combined,
                lessonsByDate = lessonsByDate,
                terms = terms,
                selectedTermId = currentTermId,
                teacherBySubject = cachedTeachers,
                extraAttendance = extraAttendance,
            )
            listOf(combined, feed, avgs, extraAttendance)
        }
        @Suppress("UNCHECKED_CAST")
        val typedActivity = activity as List<ActivityItem>
        @Suppress("UNCHECKED_CAST")
        val typedFeed = recentFeed as List<ActivityItem>
        @Suppress("UNCHECKED_CAST")
        val typedAverages = averages as List<SubjectAverage>
        @Suppress("UNCHECKED_CAST")
        val typedAttendance = attendanceRecords as List<AttendanceRecord>

        val announcements = SgoParser.parseAnnouncements(announcementsDeferred.await())

        val todayKey = SimpleDateFormat("yyyy-MM-dd", Locale.US).format(Date())
        val now = SgoParser.computeNowLesson(lessonsByDate[todayKey].orEmpty())

        DiaryData(
            profile = profile,
            students = students,
            schoolYearId = schoolYearId,
            now = now,
            activity = typedActivity,
            recentFeed = typedFeed,
            lessonsByDate = lessonsByDate,
            terms = terms,
            averages = typedAverages,
            announcements = announcements,
            attendanceRecords = typedAttendance,
            debugSummary = client.debugLog.toString(),
        ) to loadedWeekKeys
    }

    suspend fun rebuildActivityFeed(
        activity: List<ActivityItem>,
        lessonsByDate: Map<String, List<Lesson>>,
    ): List<ActivityItem> = withContext(Dispatchers.Default) {
        SgoParser.parseActivityFeed(
            recentEventsArr = cachedRecentEvents,
            gradeActivity = activity,
            lessonsByDate = lessonsByDate,
            subjectNames = cachedSubjectNames,
            terms = cachedTerms,
            currentTermId = cachedCurrentTermId,
        )
    }

    suspend fun loadWeek(studentId: String, weekDate: Date): Map<String, List<Lesson>> {
        val (startDate, endDate) = weekBounds(weekDate)
        val raw = client.getClassmeetings(studentId, startDate, endDate)
        val parsed = loadLessonsWithDetails(studentId, raw, cachedSubjectNames)
        cachedTeachers = cachedTeachers + collectTeachers(parsed)
        return parsed
    }

    suspend fun loadWeeksBatch(
        studentId: String,
        weekDates: List<Date>,
    ): Pair<Map<String, List<Lesson>>, Set<String>> = coroutineScope {
        val merged = linkedMapOf<String, List<Lesson>>()
        val keys = mutableSetOf<String>()
        for (chunk in weekDates.chunked(4)) {
            val results = chunk.map { date ->
                val mondayKey = weekBounds(date).first
                async {
                    runCatching { loadWeek(studentId, date) }.getOrNull()?.let { mondayKey to it }
                }
            }.awaitAll().filterNotNull()
            results.forEach { (key, lessons) ->
                keys.add(key)
                merged.putAll(lessons)
            }
        }
        merged to keys
    }

    fun missingTermWeekDates(termId: String?, loadedWeekKeys: Set<String>): List<Date> {
        val term = cachedTerms.firstOrNull { it.id == termId } ?: return emptyList()
        if (term.startDate.isBlank() || term.endDate.isBlank()) return emptyList()
        val fmt = SimpleDateFormat("yyyy-MM-dd", Locale.US)
        val start = runCatching { fmt.parse(term.startDate) }.getOrNull() ?: return emptyList()
        val end = runCatching { fmt.parse(term.endDate) }.getOrNull() ?: return emptyList()
        val capDate = minOf(end.time, Date().time + 14L * 86_400_000L)
        if (start.time > capDate) return emptyList()

        val cal = Calendar.getInstance().apply {
            time = start
            firstDayOfWeek = Calendar.MONDAY
            set(Calendar.DAY_OF_WEEK, Calendar.MONDAY)
        }
        val dates = mutableListOf<Date>()
        var guard = 0
        while (cal.timeInMillis <= capDate && guard < 24) {
            val key = weekBounds(cal.time).first
            if (key !in loadedWeekKeys) {
                dates.add(cal.time)
            }
            cal.add(Calendar.WEEK_OF_YEAR, 1)
            guard++
        }
        return dates
    }

    suspend fun averagesForTerm(
        studentId: String,
        schoolYearId: String,
        termId: String?,
        activity: List<ActivityItem>,
        lessonsByDate: Map<String, List<Lesson>>,
    ): List<SubjectAverage> {
        if (!termId.isNullOrBlank() && schoolYearId.isNotBlank() && !cachedTotalsByTerm.containsKey(termId)) {
            var raw = runCatching { client.getTotals(studentId, schoolYearId, termId, "termId") }.getOrNull()
            if (!SgoParser.hasTotalsItems(raw)) {
                raw = runCatching { client.getTotals(studentId, schoolYearId, termId, "periodId") }.getOrNull()
            }
            if (SgoParser.hasTotalsItems(raw) &&
                (raw!!.trim() != cachedTotalsRaw.trim() || SgoParser.hasExplicitTermIds(raw))
            ) {
                cachedTotalsByTerm[termId] = raw
            }
        }
        return withContext(Dispatchers.Default) {
            SgoParser.parseAverages(
                totalsRaw = cachedTotalsRaw,
                termTotalsRaw = termId?.let { cachedTotalsByTerm[it] },
                subjectNames = cachedSubjectNames,
                activity = activity,
                lessonsByDate = lessonsByDate,
                terms = cachedTerms,
                selectedTermId = termId,
                teacherBySubject = cachedTeachers,
                extraAttendance = cachedAttendance,
            )
        }
    }

    private fun collectTeachers(lessonsByDate: Map<String, List<Lesson>>): Map<String, String> {
        val map = mutableMapOf<String, String>()
        lessonsByDate.values.flatten().forEach { lesson ->
            val t = lesson.teacher
            if (!t.isNullOrBlank() && !map.containsKey(lesson.subject)) {
                map[lesson.subject] = t
            }
        }
        return map
    }

    private suspend fun loadLessonsWithDetails(
        studentId: String,
        classmeetingsRaw: String,
        subjectNames: Map<String, String>,
    ): Map<String, List<Lesson>> {
        val cmArr = runCatching {
            val t = classmeetingsRaw.trim()
            if (t.startsWith("[")) JSONArray(t) else JSONObject(t).optJSONArray("items") ?: JSONArray()
        }.getOrDefault(JSONArray())

        val cmIds = mutableListOf<String>()
        val initialAttachAssignIds = linkedSetOf<String>()

        for (i in 0 until cmArr.length()) {
            val o = cmArr.optJSONObject(i) ?: continue
            val cmId = o.optString("classmeetingId", "").ifBlank { o.optString("id", "") }
            if (cmId.isNotBlank()) cmIds.add(cmId)
            val hasAttFlag = o.optBoolean("attachmentExists", false) ||
                o.optBoolean("hasAttachment", false) ||
                o.optBoolean("hasAttachments", false) ||
                o.optInt("attachmentsCount", 0) > 0
            if (hasAttFlag) {
                val arr = o.optJSONArray("assignments") ?: continue
                for (j in 0 until arr.length()) {
                    val elem = arr.opt(j)
                    val aId = when (elem) {
                        is JSONObject -> elem.optString("id", "").ifBlank { elem.optString("assignmentId", "") }
                        else -> elem?.toString()?.takeIf { !it.startsWith("{") }
                    }
                    if (!aId.isNullOrBlank() && aId != "null") initialAttachAssignIds.add(aId)
                }
            }
        }

        var assignmentsArr = JSONArray()
        var attachmentsArr = JSONArray()
        coroutineScope {
            val assignDef = async {
                if (cmIds.isNotEmpty()) {
                    runCatching { client.getAssignments(studentId, cmIds) }.getOrDefault(JSONArray())
                } else JSONArray()
            }
            val attachDef = async {
                if (initialAttachAssignIds.isNotEmpty()) {
                    runCatching { client.getAttachments(initialAttachAssignIds.toList()) }.getOrDefault(JSONArray())
                } else JSONArray()
            }
            assignmentsArr = assignDef.await()
            attachmentsArr = attachDef.await()
        }

        // Догружаем вложения по всем ДЗ/заданиям с флагом вложений, если их не было на уровне classmeetings
        val extraAssignIds = linkedSetOf<String>()
        for (i in 0 until assignmentsArr.length()) {
            val a = assignmentsArr.optJSONObject(i) ?: continue
            val assignId = a.optString("id", "").ifBlank { a.optString("assignmentId", "") }
            if (assignId.isBlank() || assignId in initialAttachAssignIds) continue
            val inlineAtts = a.optJSONArray("attachments") ?: a.optJSONArray("files")
            if (inlineAtts != null && inlineAtts.length() > 0) continue

            val typeName = a.optString("typeName", "").ifBlank { a.optString("assignmentTypeName", "") }
            val typeId = a.optString("assignmentTypeId", "").ifBlank { a.optString("typeId", "") }
            val isHw = a.optBoolean("isHomework", false) ||
                typeName.contains("домаш", ignoreCase = true) ||
                typeId == "3"
            val hasAtt = a.optBoolean("attachmentExists", false) ||
                a.optBoolean("hasAttachment", false) ||
                a.optBoolean("hasAttachments", false) ||
                a.optInt("attachmentsCount", 0) > 0
            if (isHw || hasAtt) {
                extraAssignIds.add(assignId)
            }
        }
        if (extraAssignIds.isNotEmpty()) {
            val extraAttachments = runCatching { client.getAttachments(extraAssignIds.toList()) }
                .getOrDefault(JSONArray())
            for (i in 0 until extraAttachments.length()) {
                attachmentsArr.put(extraAttachments.get(i))
            }
        }

        return SgoParser.parseLessons(
            classmeetingsRaw = classmeetingsRaw,
            assignmentsArr = assignmentsArr,
            attachmentsArr = attachmentsArr,
            subjectNames = subjectNames,
            subjectTeachers = cachedTeachers,
            teachersById = cachedTeachersById,
        )
    }

    suspend fun enrichLessonDetails(studentId: String, lesson: Lesson): Lesson {
        val fallbackTeacher = lesson.teacher?.takeIf { it.isNotBlank() }
            ?: cachedTeachers[lesson.subject]
            ?: cachedTeachers[lesson.subject.trim().lowercase(Locale.forLanguageTag("ru")).replace(Regex("\\s+"), " ")]

        val needsAttachments = lesson.homework != null && lesson.homework.attachments.isEmpty()
        if (!fallbackTeacher.isNullOrBlank() && !lesson.topic.isNullOrBlank() && !needsAttachments) {
            return lesson.copy(teacher = fallbackTeacher)
        }

        val cachedPatch = enrichedLessonsCache[lesson.id]
        if (cachedPatch != null && !needsAttachments) {
            return lesson.copy(
                teacher = lesson.teacher?.takeIf { it.isNotBlank() } ?: cachedPatch.first ?: fallbackTeacher,
                topic = lesson.topic?.takeIf { it.isNotBlank() } ?: cachedPatch.second,
            )
        }

        val detailRaw = runCatching { client.getClassmeetingDetail(studentId, lesson.id) }.getOrNull()
        val patch = if (!detailRaw.isNullOrBlank()) {
            SgoParser.parseLessonDetailFull(detailRaw, cachedTeachersById)
        } else {
            SgoParser.LessonDetailPatch()
        }

        var resolvedHw = lesson.homework
        if (resolvedHw != null && resolvedHw.attachments.isEmpty()) {
            var enrichedFiles = patch.attachments
            if (enrichedFiles.isEmpty() && patch.homeworkAssignmentIds.isNotEmpty()) {
                val arr = runCatching { client.getAttachments(patch.homeworkAssignmentIds) }
                    .getOrDefault(JSONArray())
                enrichedFiles = SgoParser.parseAttachmentsList(arr)
            }
            if (enrichedFiles.isNotEmpty()) {
                resolvedHw = resolvedHw.copy(attachments = enrichedFiles)
            }
        }

        val resolvedTeacher = lesson.teacher?.takeIf { it.isNotBlank() } ?: patch.teacher ?: fallbackTeacher
        val resolvedTopic = lesson.topic?.takeIf { it.isNotBlank() } ?: patch.topic
        if (!resolvedTeacher.isNullOrBlank()) {
            cachedTeachers = cachedTeachers + (lesson.subject to resolvedTeacher)
        }
        enrichedLessonsCache[lesson.id] = resolvedTeacher to resolvedTopic
        return lesson.copy(teacher = resolvedTeacher, topic = resolvedTopic, homework = resolvedHw)
    }

    companion object {
        fun shiftWeeks(date: Date, deltaWeeks: Int): Date = Calendar.getInstance().apply {
            time = date
            add(Calendar.WEEK_OF_YEAR, deltaWeeks)
        }.time

        fun weekBounds(date: Date): Pair<String, String> {
            val fmt = SimpleDateFormat("yyyy-MM-dd", Locale.US)
            val cal = Calendar.getInstance().apply {
                time = date
                firstDayOfWeek = Calendar.MONDAY
                set(Calendar.DAY_OF_WEEK, Calendar.MONDAY)
            }
            val start = fmt.format(cal.time)
            cal.add(Calendar.DAY_OF_YEAR, 6)
            val end = fmt.format(cal.time)
            return start to end
        }
    }
}
