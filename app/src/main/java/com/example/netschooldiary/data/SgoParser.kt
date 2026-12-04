package com.example.netschooldiary.data

import org.json.JSONArray
import org.json.JSONObject
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Locale
import kotlin.math.abs
import kotlin.math.roundToInt

/**
 * Разбирает ответы мобильного API СГО (`/api/mobile/...`).
 * Учитывает несколько вариантов имён полей и форматов, которые встречаются в разных версиях Сетевого города.
 */
object SgoParser {

    val ALLOWED_GRADE_WEIGHTS = listOf(10, 15, 20, 30)

    fun normalizeGradeWeight(raw: Double?): Int {
        if (raw == null || raw <= 0.0) return 10
        val scaled = if (raw <= 3.5) (raw * 10.0).roundToInt() else raw.roundToInt()
        return ALLOWED_GRADE_WEIGHTS.minByOrNull { abs(it - scaled) } ?: 10
    }

    fun normalizeGradeWeight(raw: Int?): Int = normalizeGradeWeight(raw?.toDouble())

    fun expandAssignmentTypeName(raw: String?): String? {
        if (raw.isNullOrBlank()) return null
        val trimmed = raw.trim()
        return when (trimmed.lowercase(Locale.forLanguageTag("ru"))) {
            "к/р", "кр" -> "Контрольная работа"
            "с/р", "ср" -> "Самостоятельная работа"
            "д/з", "дз" -> "Домашнее задание"
            "п/р", "пр" -> "Практическая работа"
            "л/р", "лр" -> "Лабораторная работа"
            "пров/р" -> "Проверочная работа"
            else -> trimmed
        }
    }

    fun parseUsers(raw: String): List<UserProfile> {
        val arr = extractArray(raw)
        return (0 until arr.length()).mapNotNull { i ->
            val o = arr.optJSONObject(i) ?: return@mapNotNull null
            val id = o.optStr("id", "studentId", "userId") ?: return@mapNotNull null
            val first = o.optStr("firstName", "name") ?: "Ученик"
            val last = o.optStr("lastName", "surname") ?: ""
            val initials = buildString {
                if (last.isNotBlank()) append(last.first().uppercaseChar())
                if (first.isNotBlank()) append(first.first().uppercaseChar())
            }.ifBlank { "ШК" }
            UserProfile(id, first, last, initials)
        }
    }

    fun parseSchoolYearId(raw: String): String {
        val arr = extractArray(raw)
        val first = arr.optJSONObject(0) ?: return ""
        return first.optJSONObject("schoolyear")?.optStr("id")
            ?: first.optJSONObject("schoolYear")?.optStr("id")
            ?: first.optStr("schoolYearId", "id")
            ?: ""
    }

    fun parseSubjects(raw: String): Map<String, String> {
        val arr = extractArray(raw)
        val map = linkedMapOf<String, String>()
        for (i in 0 until arr.length()) {
            val o = arr.optJSONObject(i) ?: continue
            val id = o.optStr("id", "subjectId") ?: continue
            val name = o.optStr("name", "subjectName", "shortName") ?: continue
            map[id] = name
        }
        return map
    }

    /** Извлекает словарь `subjectId / norm(subjectName) -> имя учителя` из любых списков СГО (subjects, totals, teachers). */
    fun parseSubjectTeachers(
        raw: String,
        subjectNames: Map<String, String> = emptyMap(),
    ): Map<String, String> {
        val arr = extractArray(raw)
        val map = linkedMapOf<String, String>()
        for (i in 0 until arr.length()) {
            val o = arr.optJSONObject(i) ?: continue
            val teacher = extractTeacherFromJson(o)
            val subjId = o.optStr("subjectId", "disciplineId", "id")
                ?: o.optJSONObject("subject")?.optStr("id")
            val subjName = o.optStr("subjectName", "disciplineName", "name")
                ?: o.optJSONObject("subject")?.optStr("name")
                ?: subjId?.let { subjectNames[it] }

            if (!teacher.isNullOrBlank()) {
                if (!subjId.isNullOrBlank() && !map.containsKey(subjId)) map[subjId] = teacher
                if (!subjName.isNullOrBlank()) {
                    map.putIfAbsent(subjName, teacher)
                    map.putIfAbsent(normSubject(subjName), teacher)
                }
            }

            // В ответе /api/mobile/teachers может приходить учитель с массивом `subjects`
            val nestedPersonName = formatPersonObject(o)
            val subjs = o.optJSONArray("subjects") ?: o.optJSONArray("disciplines")
            if (!nestedPersonName.isNullOrBlank() && subjs != null) {
                for (j in 0 until subjs.length()) {
                    val sObj = subjs.optJSONObject(j)
                    if (sObj != null) {
                        val sId = sObj.optStr("id", "subjectId")
                        val sName = sObj.optStr("name", "subjectName")
                        if (!sId.isNullOrBlank()) map.putIfAbsent(sId, nestedPersonName)
                        if (!sName.isNullOrBlank()) {
                            map.putIfAbsent(sName, nestedPersonName)
                            map.putIfAbsent(normSubject(sName), nestedPersonName)
                        }
                    } else {
                        val sStr = subjs.optString(j, "").trim()
                        if (sStr.isNotBlank()) {
                            map.putIfAbsent(sStr, nestedPersonName)
                            map.putIfAbsent(normSubject(sStr), nestedPersonName)
                        }
                    }
                }
            }
        }
        return map
    }

    /** Извлекает словарь `teacherId -> ФИО` из /api/mobile/teachers. */
    fun parseTeachersById(raw: String): Map<String, String> {
        val arr = extractArray(raw)
        val map = linkedMapOf<String, String>()
        for (i in 0 until arr.length()) {
            val o = arr.optJSONObject(i) ?: continue
            val id = o.optStr("id", "teacherId", "employeeId", "userId") ?: continue
            val name = formatPersonObject(o) ?: continue
            map[id] = name
        }
        return map
    }

    fun parseTerms(raw: String): List<TermInfo> {
        val arr = extractArray(raw)
        val today = SimpleDateFormat("yyyy-MM-dd", Locale.US).format(Calendar.getInstance().time)
        return (0 until arr.length()).mapNotNull { i ->
            val o = arr.optJSONObject(i) ?: return@mapNotNull null
            val id = o.optStr("id", "termId", "periodId") ?: return@mapNotNull null
            val name = o.optStr("name", "termName", "title") ?: "Период ${i + 1}"
            val start = normalizeIsoDate(o.optStr("startDate", "beginDate", "dateFrom", "start", "begin"))
            val end = normalizeIsoDate(o.optStr("endDate", "finishDate", "dateTo", "end", "finish"))
            val current = o.optBoolean("isCurrent", false) ||
                o.optBoolean("current", false) ||
                (start.isNotBlank() && end.isNotBlank() && today >= start && today <= end)
            TermInfo(id, name, start, end, current)
        }.sortedBy { it.startDate.ifBlank { it.name } }
    }

    fun parseLessons(
        classmeetingsRaw: String,
        assignmentsArr: JSONArray,
        attachmentsArr: JSONArray,
        subjectNames: Map<String, String>,
        subjectTeachers: Map<String, String> = emptyMap(),
        teachersById: Map<String, String> = emptyMap(),
    ): Map<String, List<Lesson>> {
        val attachmentsByAssignment = mutableMapOf<String, MutableList<AttachmentItem>>()
        for (i in 0 until attachmentsArr.length()) {
            val a = attachmentsArr.optJSONObject(i) ?: continue
            val item = parseAttachmentItem(a) ?: continue
            val assignId = a.optStr("assignmentId", "assignmentID")
                ?: a.optJSONObject("assignment")?.optStr("id", "assignmentId")
                ?: continue
            val bucket = attachmentsByAssignment.getOrPut(assignId) { mutableListOf() }
            if (bucket.none { it.id == item.id }) bucket.add(item)
        }

        val assignmentsByMeeting = mutableMapOf<String, MutableList<JSONObject>>()
        for (i in 0 until assignmentsArr.length()) {
            val a = assignmentsArr.optJSONObject(i) ?: continue
            val cmId = a.optStr("classmeetingId", "classMeetingId") ?: continue
            assignmentsByMeeting.getOrPut(cmId) { mutableListOf() }.add(a)
        }

        val cmArr = extractArray(classmeetingsRaw)
        val result = mutableMapOf<String, MutableList<Lesson>>()

        for (i in 0 until cmArr.length()) {
            val cm = cmArr.optJSONObject(i) ?: continue
            val cmId = cm.optStr("classmeetingId", "id") ?: i.toString()
            val dayStr = normalizeIsoDate(cm.optStr("day", "date", "lessonDate", "startTime"))
            if (dayStr.isBlank()) continue
            val rawNum = extractLessonNumberFromJson(cm)
            val number = if (rawNum in 1..15) rawNum else 0

            val subjId = cm.optStr("subjectId") ?: cm.optJSONObject("subject")?.optStr("id")
            val subject = cm.optStr("subjectName", "disciplineName", "subject")
                ?: cm.optJSONObject("subject")?.optStr("name")
                ?: subjId?.let { subjectNames[it] }
                ?: "Предмет"

            val start = extractTime(cm.optStr("startTime", "beginTime", "start")) ?: ""
            val end = extractTime(cm.optStr("endTime", "finishTime", "end")) ?: ""
            val room = cm.optStr("room", "roomName", "cabinet", "classroom")
                ?: cm.optJSONObject("room")?.optStr("name", "number")

            var teacher = extractTeacherFromJson(cm, teachersById)
                ?: cm.optJSONObject("lesson")?.let { extractTeacherFromJson(it, teachersById) }
                ?: cm.optJSONObject("scheduleItem")?.let { extractTeacherFromJson(it, teachersById) }

            val assigns = assignmentsByMeeting[cmId].orEmpty()
            var hw: Homework? = null
            val lessonMarks = mutableListOf<ActivityItem>()
            val seenLessonMarkKeys = HashSet<String>()
            var topic: String? = extractTopicFromJson(cm)
                ?: cm.optJSONObject("lesson")?.let { extractTopicFromJson(it) }
                ?: cm.optJSONObject("lessonInfo")?.let { extractTopicFromJson(it) }
            var lessonAttendance: AttendanceRecord? = extractAttendanceFromJson(
                o = cm,
                dateIso = dayStr,
                subject = subject,
                subjectId = subjId,
            )
            var hasDebt = isDebtObject(cm) ||
                isDebtToken(cm.optStr("mark", "grade", "result", "markValue", "duty"))

            fun addLessonMark(
                markVal: Int?,
                kindRaw: String?,
                weightVal: Int?,
                commentVal: String?,
                sourceId: String?,
            ) {
                if (markVal == null || markVal !in 1..5) return
                val fullKind = expandAssignmentTypeName(kindRaw) ?: "Работа на уроке"
                val key = sourceId?.takeIf { it.isNotBlank() } ?: "$markVal|${fullKind.lowercase()}"
                if (!seenLessonMarkKeys.add(key)) return
                lessonMarks.add(
                    ActivityItem(
                        date = formatActivityDate(dayStr),
                        rawDate = dayStr,
                        subject = subject,
                        kind = fullKind,
                        grade = markVal,
                        weight = weightVal,
                        comment = commentVal ?: topic,
                        subjectId = subjId,
                        activityType = ActivityKind.Grade,
                        sortTimestamp = dayStr,
                        sourceId = sourceId,
                    )
                )
            }

            // Оценки непосредственно на объекте classmeeting
            val cmWeight = extractWeightFromJson(cm)
            val cmMarkArr = cm.optJSONArray("marks") ?: cm.optJSONArray("results")
            if (cmMarkArr != null) {
                for (mIdx in 0 until cmMarkArr.length()) {
                    val mObj = cmMarkArr.optJSONObject(mIdx)
                    if (mObj != null) {
                        val mVal = mObj.optMarkVal("mark", "grade", "value", "result", "markValue")
                        val mKind = mObj.optStr("typeName", "assignmentTypeName", "type", "name")
                        val mWeight = extractWeightFromJson(mObj) ?: cmWeight
                        val mComment = mObj.optStr("comment", "teacherComment")
                        val mId = mObj.optStr("id", "markId", "assignmentId")
                        addLessonMark(mVal, mKind, mWeight, mComment, mId)
                        if (lessonAttendance == null) {
                            lessonAttendance = extractAttendanceFromJson(mObj, dayStr, subject, subjId)
                        }
                    } else {
                        val mVal = (cmMarkArr.opt(mIdx) as? Number)?.toInt()
                            ?: cmMarkArr.optString(mIdx, "").trim().toIntOrNull()
                        addLessonMark(mVal, null, cmWeight, null, "${cmId}_cm_$mIdx")
                    }
                }
            }
            val scalarCmMark = cm.optMarkVal("mark", "grade", "result", "markValue")
            if (scalarCmMark != null) {
                addLessonMark(
                    markVal = scalarCmMark,
                    kindRaw = cm.optStr("markTypeName", "assignmentTypeName", "typeName"),
                    weightVal = cmWeight,
                    commentVal = cm.optStr("comment", "teacherComment"),
                    sourceId = "${cmId}_scalar",
                )
            }

            for (a in assigns) {
                val assignId = a.optStr("id", "assignmentId")
                val typeName = a.optStr("typeName", "assignmentTypeName", "type") ?: ""
                val typeId = a.optStr("assignmentTypeId", "typeId")
                val isTopicType = typeName.contains("тем", ignoreCase = true) ||
                    typeName.contains("урок", ignoreCase = true) ||
                    typeId == "1"
                val isHw = a.optBoolean("isHomework", false) ||
                    typeName.contains("домаш", ignoreCase = true) ||
                    typeId == "3"

                if (teacher.isNullOrBlank()) {
                    teacher = extractTeacherFromJson(a, teachersById)
                }

                if (lessonAttendance == null) {
                    lessonAttendance = extractAttendanceFromJson(a, dayStr, subject, subjId)
                }

                if (isDebtObject(a) ||
                    isDebtToken(a.optStr("mark", "result", "value", "grade", "markValue")) ||
                    isDebtToken(a.optJSONObject("mark")?.optStr("mark", "value", "grade", "name")) ||
                    isDebtToken(a.optJSONObject("result")?.optStr("mark", "value", "grade", "name")) ||
                    isDebtToken(a.optJSONObject("studentAssignment")?.optStr("mark", "value", "grade", "name"))
                ) {
                    hasDebt = true
                }

                val assignWeight = extractWeightFromJson(a)
                val assignComment = a.optStr("comment", "teacherComment", "assignmentName", "description")
                val aMarksArr = a.optJSONArray("marks") ?: a.optJSONArray("results")
                var foundAnyInAssign = false
                if (aMarksArr != null) {
                    for (mIdx in 0 until aMarksArr.length()) {
                        val mObj = aMarksArr.optJSONObject(mIdx)
                        if (mObj != null) {
                            val mVal = mObj.optMarkVal("mark", "value", "grade", "result", "score", "ball")
                            val mKind = mObj.optStr("typeName", "assignmentTypeName") ?: typeName
                            val mWeight = extractWeightFromJson(mObj) ?: assignWeight
                            val mId = mObj.optStr("id", "markId") ?: assignId?.let { "${it}_$mIdx" }
                            if (mVal != null) {
                                addLessonMark(mVal, mKind, mWeight, assignComment, mId)
                                foundAnyInAssign = true
                            }
                        }
                    }
                }

                if (!foundAnyInAssign) {
                    val foundMark = a.optJSONObject("mark")?.optMarkVal("mark", "value", "grade", "score", "ball")
                        ?: a.optJSONObject("result")?.optMarkVal("mark", "value", "grade", "score", "ball")
                        ?: a.optJSONObject("studentAssignment")?.optMarkVal("mark", "value", "grade", "score", "ball")
                        ?: a.optMarkVal("mark", "result", "value", "grade", "markValue", "score", "ball")
                    if (foundMark != null) {
                        addLessonMark(foundMark, typeName, assignWeight, assignComment, assignId)
                    }
                }

                if (topic.isNullOrBlank()) {
                    topic = extractTopicFromJson(a)
                }

                val text = a.optStr("assignmentName", "description", "text", "name")
                if (topic.isNullOrBlank() && isTopicType && !isHw && !text.isNullOrBlank()) {
                    topic = text
                }
                val inlineFiles = extractInlineAttachments(a)
                val fetchedFiles = assignId?.let { attachmentsByAssignment[it] }.orEmpty()
                val files = (fetchedFiles + inlineFiles).distinctBy { it.id }
                if (hw == null && !isTopicType && (!text.isNullOrBlank() || files.isNotEmpty()) && (isHw || assigns.size == 1 || files.isNotEmpty())) {
                    val published = formatShortDate(a.optStr("date", "dueDate", "createDate"))
                    val weight = assignWeight
                    hw = Homework(
                        text = text?.takeIf { it.isNotBlank() } ?: "Прикреплённый файл",
                        published = published,
                        weight = weight,
                        attachments = files,
                    )
                }
            }

            if (teacher.isNullOrBlank()) {
                teacher = subjId?.let { subjectTeachers[it] }
                    ?: subjectTeachers[subject]
                    ?: subjectTeachers[normSubject(subject)]
            }

            if (hw == null) {
                val inlineHw = cm.optStr("homework", "homeTask")
                val cmFiles = extractInlineAttachments(cm)
                if (!inlineHw.isNullOrBlank() || cmFiles.isNotEmpty()) {
                    hw = Homework(
                        text = inlineHw?.takeIf { it.isNotBlank() } ?: "Прикреплённый файл",
                        published = formatShortDate(dayStr),
                        weight = null,
                        attachments = cmFiles,
                    )
                }
            } else if (hw.attachments.isEmpty()) {
                val cmFiles = extractInlineAttachments(cm)
                if (cmFiles.isNotEmpty()) {
                    hw = hw.copy(attachments = cmFiles)
                }
            }

            val primaryMark = lessonMarks.firstOrNull()
            result.getOrPut(dayStr) { mutableListOf() }.add(
                Lesson(
                    id = cmId,
                    date = dayStr,
                    number = number,
                    subject = subject,
                    start = start,
                    end = end,
                    room = room,
                    teacher = teacher,
                    topic = topic,
                    homework = hw,
                    grade = primaryMark?.grade,
                    gradeKind = primaryMark?.kind,
                    marks = lessonMarks.toList(),
                    attendance = lessonAttendance,
                    hasDebt = hasDebt && lessonMarks.isEmpty(),
                )
            )
        }

        return result.mapValues { (_, list) ->
            val sorted = list.sortedWith(
                compareBy<Lesson>(
                    { if (it.number in 1..15) it.number else Int.MAX_VALUE },
                    { it.start.ifBlank { "99:99" } },
                )
            )
            val hasInvalid = sorted.any { it.number !in 1..12 }
            val looksCumulativeAcrossWeek = sorted.isNotEmpty() && sorted.first().number > 6 && sorted.size >= 2
            if (hasInvalid || looksCumulativeAcrossWeek) {
                sorted.mapIndexed { idx, lesson -> lesson.copy(number = idx + 1) }
            } else {
                sorted
            }
        }
    }

    private fun extractLessonNumberFromJson(cm: JSONObject): Int {
        val keys = arrayOf(
            "lessonNumber", "number", "num", "lessonNum",
            "order", "lessonOrder", "slot", "lessonNo", "index",
        )
        cm.optIntVal(*keys)?.let { if (it in 1..15) return it }
        cm.optJSONObject("lesson")?.optIntVal(*keys)?.let { if (it in 1..15) return it }
        cm.optJSONObject("scheduleItem")?.optIntVal(*keys)?.let { if (it in 1..15) return it }
        return 0
    }

    data class LessonDetailPatch(
        val teacher: String? = null,
        val topic: String? = null,
        val attachments: List<AttachmentItem> = emptyList(),
        val homeworkAssignmentIds: List<String> = emptyList(),
    )

    /** Извлекает уточнённые `teacher` и `topic` из одиночного объекта `/api/mobile/classmeetings/{id}`. */
    fun parseLessonDetailPatch(
        raw: String,
        teachersById: Map<String, String> = emptyMap(),
    ): Pair<String?, String?> {
        val full = parseLessonDetailFull(raw, teachersById)
        return full.teacher to full.topic
    }

    fun parseLessonDetailFull(
        raw: String,
        teachersById: Map<String, String> = emptyMap(),
    ): LessonDetailPatch {
        val trimmed = raw.trim()
        val obj = runCatching {
            when {
                trimmed.startsWith("{") -> JSONObject(trimmed)
                trimmed.startsWith("[") -> JSONArray(trimmed).optJSONObject(0)
                else -> null
            }
        }.getOrNull() ?: return LessonDetailPatch()

        val inner = obj.optJSONObject("item") ?: obj.optJSONObject("data") ?: obj
        var teacher = extractTeacherFromJson(inner, teachersById)
            ?: inner.optJSONObject("lesson")?.let { extractTeacherFromJson(it, teachersById) }
        var topic = extractTopicFromJson(inner)
            ?: inner.optJSONObject("lesson")?.let { extractTopicFromJson(it) }
            ?: inner.optJSONObject("lessonInfo")?.let { extractTopicFromJson(it) }
        val attachments = mutableListOf<AttachmentItem>()
        attachments.addAll(extractInlineAttachments(inner))
        val hwAssignIds = mutableListOf<String>()

        val assigns = inner.optJSONArray("assignments")
        if (assigns != null) {
            for (i in 0 until assigns.length()) {
                val a = assigns.optJSONObject(i) ?: continue
                if (teacher.isNullOrBlank()) {
                    teacher = extractTeacherFromJson(a, teachersById)
                }
                val typeName = a.optStr("typeName", "assignmentTypeName", "type") ?: ""
                val typeId = a.optStr("assignmentTypeId", "typeId")
                val isHw = a.optBoolean("isHomework", false) ||
                    typeName.contains("домаш", ignoreCase = true) ||
                    typeId == "3"
                val isTopicType = typeName.contains("тем", ignoreCase = true) ||
                    typeName.contains("урок", ignoreCase = true) ||
                    typeId == "1"
                if (isHw || !isTopicType) {
                    a.optStr("id", "assignmentId")?.let { hwAssignIds.add(it) }
                }
                attachments.addAll(extractInlineAttachments(a))
                if (topic.isNullOrBlank()) {
                    topic = extractTopicFromJson(a)
                    if (topic.isNullOrBlank()) {
                        if (typeName.contains("тем", ignoreCase = true) || typeId == "1") {
                            topic = a.optStr("assignmentName", "description", "text", "name")
                        }
                    }
                }
            }
        }
        return LessonDetailPatch(
            teacher = teacher,
            topic = topic,
            attachments = attachments.distinctBy { it.id },
            homeworkAssignmentIds = hwAssignIds.distinct(),
        )
    }

    fun parseAttachmentsList(arr: JSONArray): List<AttachmentItem> {
        val out = mutableListOf<AttachmentItem>()
        for (i in 0 until arr.length()) {
            val obj = arr.optJSONObject(i) ?: continue
            parseAttachmentItem(obj)?.let { out.add(it) }
        }
        return out.distinctBy { it.id }
    }

    private fun extractInlineAttachments(o: JSONObject): List<AttachmentItem> {
        val list = mutableListOf<AttachmentItem>()
        for (key in arrayOf("attachments", "files", "attachmentList")) {
            val arr = o.optJSONArray(key) ?: continue
            for (i in 0 until arr.length()) {
                val obj = arr.optJSONObject(i) ?: continue
                parseAttachmentItem(obj)?.let { list.add(it) }
            }
        }
        o.optJSONObject("attachment")?.let { parseAttachmentItem(it)?.let { item -> list.add(item) } }
        return list.distinctBy { it.id }
    }

    private fun parseAttachmentItem(obj: JSONObject): AttachmentItem? {
        val nested = obj.optJSONObject("file") ?: obj.optJSONObject("attachment")
        val aId = obj.optStr("id", "attachmentId", "fileId", "attachmentID")
            ?: nested?.optStr("id", "attachmentId", "fileId")
            ?: return null
        val name = obj.optStr("name", "fileName", "originalFileName", "title")
            ?: nested?.optStr("name", "fileName", "originalFileName", "title")
            ?: "Файл"
        return AttachmentItem(aId, name)
    }

    private fun extractTeacherFromJson(
        o: JSONObject,
        teachersById: Map<String, String> = emptyMap(),
    ): String? {
        o.optStr(
            "teacherName", "teacherFio", "teacherFullName", "teacherShortName", "teacherFIO",
            "employeeName", "educatorName", "tutorName", "authorName",
        )?.let { return it }

        val teacherObj = o.optJSONObject("teacher")
            ?: o.optJSONObject("employee")
            ?: o.optJSONObject("educator")
            ?: o.optJSONObject("staff")
            ?: o.optJSONObject("author")
        teacherObj?.let { t ->
            formatPersonObject(t)?.let { return it }
            t.optStr("id", "teacherId", "employeeId")?.let { id ->
                teachersById[id]?.let { return it }
            }
        }

        // Если "teacher" передан плоской строкой
        val rawTeacherStr = o.opt("teacher") as? String
        if (!rawTeacherStr.isNullOrBlank() && rawTeacherStr != "null") return rawTeacherStr.trim()

        val teachersArr = o.optJSONArray("teachers") ?: o.optJSONArray("employees")
        if (teachersArr != null && teachersArr.length() > 0) {
            val names = mutableListOf<String>()
            for (j in 0 until teachersArr.length()) {
                val item = teachersArr.opt(j)
                when (item) {
                    is JSONObject -> {
                        val n = formatPersonObject(item)
                            ?: item.optStr("id", "teacherId")?.let { teachersById[it] }
                        if (!n.isNullOrBlank()) names.add(n)
                    }
                    is String -> if (item.isNotBlank() && item != "null") names.add(item.trim())
                }
            }
            if (names.isNotEmpty()) return names.distinct().joinToString(", ")
        }

        val tId = o.optStr("teacherId", "employeeId", "educatorId")
        if (!tId.isNullOrBlank()) {
            teachersById[tId]?.let { return it }
        }
        return null
    }

    private fun formatPersonObject(o: JSONObject): String? {
        o.optStr("fullName", "fio", "shortName")?.let { return it }
        val parts = listOf(
            o.optStr("lastName", "surname") ?: "",
            o.optStr("firstName") ?: "",
            o.optStr("middleName", "patronymic") ?: "",
        ).filter { it.isNotBlank() }
        if (parts.isNotEmpty()) return parts.joinToString(" ")
        return o.optStr("name", "title")
    }

    private fun extractTopicFromJson(o: JSONObject): String? {
        o.optStr(
            "topic", "lessonTopic", "theme", "lessonTheme", "subjectTheme",
            "themeName", "topicName", "subjectTopic", "classmeetingTopic",
            "lessonTitle", "planTopic", "lessonContent",
        )?.let { return it }

        val nestedTopic = o.optJSONObject("topic")
            ?: o.optJSONObject("theme")
            ?: o.optJSONObject("lessonTopic")
            ?: o.optJSONObject("lessonTheme")
        nestedTopic?.optStr("name", "title", "topic", "theme", "text", "description")?.let { return it }

        val topicsArr = o.optJSONArray("topics") ?: o.optJSONArray("themes")
        if (topicsArr != null && topicsArr.length() > 0) {
            val first = topicsArr.opt(0)
            when (first) {
                is JSONObject -> first.optStr("name", "title", "topic", "theme", "text")?.let { return it }
                is String -> if (first.isNotBlank() && first != "null") return first.trim()
            }
        }
        return null
    }

    fun parsePeriodEvents(
        raw: String,
        subjectNames: Map<String, String>,
    ): List<ActivityItem> = parsePeriodEvents(extractArray(raw), subjectNames)

    fun parsePeriodEvents(
        arr: JSONArray,
        subjectNames: Map<String, String>,
    ): List<ActivityItem> {
        val items = mutableListOf<ActivityItem>()
        for (i in 0 until arr.length()) {
            val o = arr.optJSONObject(i) ?: continue
            val eventType = o.optStr("eventType", "type") ?: ""
            if (eventType.equals("TermTotalInfo", ignoreCase = true) ||
                eventType.equals("YearTotalInfo", ignoreCase = true)
            ) {
                continue
            }

            val subjId = o.optStr("subjectId") ?: o.optJSONObject("subject")?.optStr("id")
            val subject = o.optStr("subjectName", "disciplineName", "subject")
                ?: o.optJSONObject("subject")?.optStr("name")
                ?: subjId?.let { subjectNames[it] }
                ?: "Предмет"
            val rawKind = o.optStr("assignmentTypeName", "typeName", "eventTypeName", "title", "type")
            val kind = expandAssignmentTypeName(rawKind) ?: "Оценка"
            val dateRaw = o.optStr("date", "lessonDate", "eventDate", "markDate", "assignmentDate", "day", "createDate") ?: ""
            val isoDate = normalizeIsoDate(dateRaw)
            val baseWeight = extractWeightFromJson(o)
            val comment = o.optStr("comment", "teacherComment", "assignmentName", "description")
            val sourceId = o.optStr("assignmentId", "resultId", "eventId", "id")

            val nestedMarks = o.optJSONArray("marks") ?: o.optJSONArray("results")
            if (nestedMarks != null && nestedMarks.length() > 0) {
                var addedAny = false
                for (mIdx in 0 until nestedMarks.length()) {
                    val mObj = nestedMarks.optJSONObject(mIdx) ?: continue
                    val mv = mObj.optMarkVal("mark", "grade", "value", "result", "markValue", "point", "score", "ball")
                        ?: continue
                    val mKind = expandAssignmentTypeName(mObj.optStr("assignmentTypeName", "typeName")) ?: kind
                    val mWeight = extractWeightFromJson(mObj) ?: baseWeight
                    val mId = mObj.optStr("id", "markId", "assignmentId") ?: sourceId?.let { "${it}_$mIdx" }
                    items.add(
                        ActivityItem(
                            date = formatActivityDate(isoDate.ifBlank { dateRaw }),
                            rawDate = isoDate,
                            subject = subject,
                            kind = mKind,
                            grade = mv,
                            weight = mWeight,
                            comment = mObj.optStr("comment", "teacherComment") ?: comment,
                            subjectId = subjId,
                            activityType = ActivityKind.Grade,
                            sortTimestamp = isoDate,
                            sourceId = mId,
                        )
                    )
                    addedAny = true
                }
                if (addedAny) continue
            }

            val markVal = o.optMarkVal("mark", "grade", "value", "result", "markValue", "point", "score", "ball", "gradeValue", "resultValue")
                ?: o.optJSONObject("mark")?.optMarkVal("mark", "value", "grade", "score", "ball")
                ?: o.optJSONObject("result")?.optMarkVal("mark", "value", "grade", "score", "ball")
                ?: o.optJSONObject("assignment")?.optMarkVal("mark", "value", "grade", "score", "ball")
                ?: o.optJSONObject("studentAssignment")?.optMarkVal("mark", "value", "grade", "score", "ball")
                ?: continue
            items.add(
                ActivityItem(
                    date = formatActivityDate(isoDate.ifBlank { dateRaw }),
                    rawDate = isoDate,
                    subject = subject,
                    kind = kind,
                    grade = markVal,
                    weight = baseWeight,
                    comment = comment,
                    subjectId = subjId,
                    activityType = ActivityKind.Grade,
                    sortTimestamp = isoDate,
                    sourceId = sourceId,
                )
            )
        }
        return items
    }

    fun parseAttendanceEvents(
        raw: String,
        subjectNames: Map<String, String>,
    ): List<AttendanceRecord> = parseAttendanceEvents(extractArray(raw), subjectNames)

    fun parseAttendanceEvents(
        arr: JSONArray,
        subjectNames: Map<String, String>,
    ): List<AttendanceRecord> {
        val list = mutableListOf<AttendanceRecord>()
        for (i in 0 until arr.length()) {
            val o = arr.optJSONObject(i) ?: continue
            val subjId = o.optStr("subjectId") ?: o.optJSONObject("subject")?.optStr("id")
            val subject = o.optStr("subjectName", "disciplineName", "subject")
                ?: o.optJSONObject("subject")?.optStr("name")
                ?: subjId?.let { subjectNames[it] }
                ?: "Предмет"
            val dateRaw = o.optStr("date", "lessonDate", "eventDate", "day", "absenceDate", "createDate") ?: ""
            val isoDate = normalizeIsoDate(dateRaw)
            if (isoDate.isBlank()) continue
            val record = extractAttendanceFromJson(o, isoDate, subject, subjId)
            if (record != null) list.add(record)
        }
        return list
    }

    fun parseActivityFeed(
        recentEventsArr: JSONArray,
        gradeActivity: List<ActivityItem>,
        lessonsByDate: Map<String, List<Lesson>>,
        subjectNames: Map<String, String>,
        terms: List<TermInfo> = emptyList(),
        currentTermId: String? = null,
    ): List<ActivityItem> {
        val todayIso = SimpleDateFormat("yyyy-MM-dd", Locale.US).format(Calendar.getInstance().time)
        val tomorrowIso = SimpleDateFormat("yyyy-MM-dd", Locale.US).format(
            Calendar.getInstance().apply { add(Calendar.DAY_OF_YEAR, 1) }.time
        )
        val minHwDate = SimpleDateFormat("yyyy-MM-dd", Locale.US).format(
            Calendar.getInstance().apply { add(Calendar.DAY_OF_YEAR, -10) }.time
        )
        val maxHwDate = SimpleDateFormat("yyyy-MM-dd", Locale.US).format(
            Calendar.getInstance().apply { add(Calendar.DAY_OF_YEAR, 14) }.time
        )

        val feed = mutableListOf<ActivityItem>()
        val keyToIndex = HashMap<String, Int>()
        val seenGradeKeys = HashSet<String>()

        fun addUnique(item: ActivityItem, dedupeDetail: String) {
            if (item.activityType == ActivityKind.Grade && item.grade in 1..5) {
                val idPart = item.sourceId?.takeIf { it.isNotBlank() } ?: item.kind.trim().lowercase()
                val gradeKey = "${item.rawDate}|${normSubject(item.subject)}|${item.grade}|$idPart"
                if (!seenGradeKeys.add(gradeKey)) return
            }
            val key = "${item.activityType.name}|${item.rawDate}|${normSubject(item.subject)}|${item.grade}|${dedupeDetail.take(48).lowercase()}"
            val existingIdx = keyToIndex[key]
            if (existingIdx == null) {
                keyToIndex[key] = feed.size
                feed.add(item)
            } else if (item.attachments.isNotEmpty() && feed[existingIdx].attachments.isEmpty()) {
                feed[existingIdx] = feed[existingIdx].copy(attachments = item.attachments)
            }
        }

        // 1. Все события из /api/mobile/period-events (Д/З, оценки, долги)
        for (i in 0 until recentEventsArr.length()) {
            val o = recentEventsArr.optJSONObject(i) ?: continue
            val eventType = o.optStr("eventType", "type") ?: ""
            if (eventType.equals("TermTotalInfo", ignoreCase = true) ||
                eventType.equals("YearTotalInfo", ignoreCase = true)
            ) {
                continue
            }

            val subjId = o.optStr("subjectId") ?: o.optJSONObject("subject")?.optStr("id")
            val subject = o.optStr("subjectName", "disciplineName", "subject")
                ?: o.optJSONObject("subject")?.optStr("name")
                ?: subjId?.let { subjectNames[it] }
                ?: "Предмет"

            val dateRaw = o.optStr("date", "lessonDate", "eventDate", "markDate", "dueDate", "assignmentDate", "day", "createDate") ?: ""
            val isoDate = normalizeIsoDate(dateRaw)
            val createdRaw = o.optStr("createDate", "postDate", "date") ?: dateRaw
            val createdIso = normalizeIsoDate(createdRaw).ifBlank { isoDate }
            val weight = extractWeightFromJson(o)
            val rawTypeName = o.optStr("assignmentTypeName", "typeName", "eventTypeName", "title") ?: ""
            val typeName = expandAssignmentTypeName(rawTypeName) ?: ""
            val taskText = o.optStr("assignmentName", "description", "text", "homework", "name")
            val comment = o.optStr("comment", "teacherComment") ?: taskText
            val sourceId = o.optStr("assignmentId", "resultId", "eventId", "id")

            val markVal = o.optMarkVal("mark", "grade", "value", "result", "markValue", "point", "score", "ball", "gradeValue", "resultValue")
                ?: o.optJSONObject("mark")?.optMarkVal("mark", "value", "grade", "score", "ball")
                ?: o.optJSONObject("result")?.optMarkVal("mark", "value", "grade", "score", "ball")
                ?: o.optJSONObject("assignment")?.optMarkVal("mark", "value", "grade", "score", "ball")
                ?: o.optJSONObject("studentAssignment")?.optMarkVal("mark", "value", "grade", "score", "ball")

            val rawMarkText = o.optStr("mark", "grade", "value", "result", "markValue", "duty")
                ?: o.optJSONObject("mark")?.optStr("mark", "value", "grade", "name")
                ?: o.optJSONObject("result")?.optStr("mark", "value", "grade", "name")

            val explicitDebt = isDebtObject(o) || isDebtToken(rawMarkText)
            val isMandatoryWork = o.optBoolean("isRequired", false) ||
                o.optBoolean("mandatory", false) ||
                (weight != null && weight >= 15) ||
                isMandatoryAssignmentType(typeName)
            val isOverdueMandatory = markVal == null &&
                isoDate.isNotBlank() &&
                isoDate < todayIso &&
                isMandatoryWork

            when {
                markVal != null && markVal in 1..5 -> {
                    val kind = typeName.ifBlank { "Оценка" }
                    addUnique(
                        ActivityItem(
                            date = formatActivityDate(isoDate.ifBlank { dateRaw }),
                            rawDate = isoDate,
                            subject = subject,
                            kind = kind,
                            grade = markVal,
                            weight = weight,
                            comment = comment,
                            subjectId = subjId,
                            activityType = ActivityKind.Grade,
                            sortTimestamp = isoDate,
                            sourceId = sourceId,
                        ),
                        dedupeDetail = sourceId ?: kind,
                    )
                }

                explicitDebt || isOverdueMandatory -> {
                    val title = taskText?.takeIf { it.isNotBlank() }
                        ?: typeName.takeIf { it.isNotBlank() }
                        ?: "Незакрытое задание"
                    val label = if (typeName.isNotBlank() && !title.equals(typeName, ignoreCase = true)) {
                        "$typeName • $title"
                    } else {
                        title
                    }
                    val eventAttachments = extractInlineAttachments(o)
                    addUnique(
                        ActivityItem(
                            date = formatActivityDate(isoDate.ifBlank { dateRaw }),
                            rawDate = isoDate,
                            subject = subject,
                            kind = label,
                            grade = 0,
                            weight = weight,
                            comment = comment ?: title,
                            subjectId = subjId,
                            activityType = ActivityKind.Debt,
                            sortTimestamp = isoDate,
                            attachments = eventAttachments,
                            sourceId = sourceId,
                        ),
                        dedupeDetail = title,
                    )
                }

                eventType.equals("HomeworkInfo", ignoreCase = true) ||
                    o.optBoolean("isHomework", false) ||
                    typeName.contains("домаш", ignoreCase = true) ||
                    !taskText.isNullOrBlank() -> {
                    if (extractAttendanceFromJson(o, isoDate, subject, subjId) != null) {
                        continue
                    }
                    val hwText = taskText?.takeIf { it.isNotBlank() } ?: continue
                    val eventAttachments = extractInlineAttachments(o)
                    val dateLabel = if (isoDate.isNotBlank()) "На ${formatActivityDate(isoDate)}" else formatActivityDate(createdIso)
                    addUnique(
                        ActivityItem(
                            date = dateLabel,
                            rawDate = isoDate.ifBlank { createdIso },
                            subject = subject,
                            kind = hwText,
                            grade = 0,
                            weight = weight,
                            comment = comment,
                            subjectId = subjId,
                            activityType = ActivityKind.Homework,
                            sortTimestamp = if (createdIso <= todayIso) createdIso else isoDate,
                            attachments = eventAttachments,
                            sourceId = sourceId,
                        ),
                        dedupeDetail = hwText,
                    )
                }
            }
        }

        // 2. Оценки из годового списка
        gradeActivity.forEach { item ->
            addUnique(item, dedupeDetail = item.sourceId ?: item.kind)
        }

        // 3. Оценки, долги и домашние задания из расписания (lessonsByDate)
        lessonsByDate.values.flatten().forEach { lesson ->
            val marksOnLesson = if (lesson.marks.isNotEmpty()) {
                lesson.marks
            } else if (lesson.grade != null && lesson.grade in 1..5) {
                listOf(
                    ActivityItem(
                        date = formatActivityDate(lesson.date),
                        rawDate = lesson.date,
                        subject = lesson.subject,
                        kind = expandAssignmentTypeName(lesson.gradeKind) ?: "Работа на уроке",
                        grade = lesson.grade,
                        weight = lesson.homework?.weight,
                        comment = lesson.topic,
                        activityType = ActivityKind.Grade,
                        sortTimestamp = lesson.date,
                        sourceId = lesson.id,
                    )
                )
            } else {
                emptyList()
            }

            marksOnLesson.forEach { m ->
                addUnique(m, dedupeDetail = m.sourceId ?: m.kind)
            }

            if (lesson.hasDebt && marksOnLesson.isEmpty()) {
                val label = lesson.topic?.takeIf { it.isNotBlank() }
                    ?: lesson.homework?.text?.takeIf { it.isNotBlank() }
                    ?: "Точка / не сданная работа"
                addUnique(
                    ActivityItem(
                        date = formatActivityDate(lesson.date),
                        rawDate = lesson.date,
                        subject = lesson.subject,
                        kind = label,
                        grade = 0,
                        weight = lesson.homework?.weight,
                        comment = lesson.homework?.text ?: lesson.topic,
                        activityType = ActivityKind.Debt,
                        sortTimestamp = lesson.date,
                        attachments = lesson.homework?.attachments.orEmpty(),
                    ),
                    dedupeDetail = label,
                )
            }

            val hw = lesson.homework
            if (hw != null && hw.text.isNotBlank() && lesson.date in minHwDate..maxHwDate) {
                addUnique(
                    ActivityItem(
                        date = "На ${formatActivityDate(lesson.date)}",
                        rawDate = lesson.date,
                        subject = lesson.subject,
                        kind = hw.text,
                        grade = 0,
                        weight = hw.weight,
                        comment = lesson.topic,
                        activityType = ActivityKind.Homework,
                        sortTimestamp = lesson.date,
                        attachments = hw.attachments,
                    ),
                    dedupeDetail = hw.text,
                )
            }
        }

        // Вычисляем изменение средневзвешенного балла для каждой оценки (до -> после)
        val enrichedFeed = attachAverageDeltas(feed, terms, currentTermId)

        // Не даём будущим домашним заданиям (+2..+14 дней) вытеснять недавние оценки и долги
        return enrichedFeed.sortedWith(
            compareBy<ActivityItem> { item ->
                val ts = item.sortTimestamp.ifBlank { item.rawDate }
                if (item.activityType == ActivityKind.Homework && ts > tomorrowIso) 1 else 0
            }.thenByDescending { item ->
                item.sortTimestamp.ifBlank { item.rawDate }
            }.thenBy { item ->
                when (item.activityType) {
                    ActivityKind.Debt -> 0
                    ActivityKind.Grade -> 1
                    ActivityKind.Homework -> 2
                }
            }.thenBy { it.subject }
        )
    }

    private fun attachAverageDeltas(
        feed: List<ActivityItem>,
        terms: List<TermInfo>,
        currentTermId: String?,
    ): List<ActivityItem> {
        val gradeItems = feed.filter { it.activityType == ActivityKind.Grade && it.grade in 1..5 }
        if (gradeItems.isEmpty()) return feed

        fun termBucketForDate(rawDate: String): String {
            if (rawDate.isNotBlank() && terms.isNotEmpty()) {
                terms.firstOrNull {
                    it.startDate.isNotBlank() && it.endDate.isNotBlank() &&
                        rawDate >= it.startDate && rawDate <= it.endDate
                }?.let { return it.id }
            }
            return currentTermId ?: "default"
        }

        fun identityKey(item: ActivityItem): String =
            "${item.rawDate}|${normSubject(item.subject)}|${item.grade}|${item.sourceId ?: item.kind.trim().lowercase()}"

        val deltasByKey = HashMap<String, Pair<Double?, Double>>(gradeItems.size)
        gradeItems
            .groupBy { item -> "${termBucketForDate(item.rawDate)}|${normSubject(item.subject)}" }
            .values
            .forEach { group ->
                val chronological = group.sortedWith(
                    compareBy<ActivityItem> { it.rawDate }
                        .thenBy { it.sortTimestamp }
                        .thenBy { it.sourceId.orEmpty() }
                        .thenBy { it.kind }
                        .thenBy { it.grade }
                )
                var cumSum = 0.0
                var cumWeight = 0
                for (item in chronological) {
                    val w = normalizeGradeWeight(item.weight)
                    val before = if (cumWeight > 0) cumSum / cumWeight else null
                    cumSum += item.grade.toDouble() * w
                    cumWeight += w
                    val after = cumSum / cumWeight
                    deltasByKey[identityKey(item)] = before to after
                }
            }

        return feed.map { item ->
            if (item.activityType == ActivityKind.Grade && item.grade in 1..5) {
                val delta = deltasByKey[identityKey(item)]
                if (delta != null) {
                    item.copy(averageBefore = delta.first, averageAfter = delta.second)
                } else item
            } else {
                item
            }
        }
    }

    private fun isDebtObject(o: JSONObject): Boolean =
        o.optBoolean("isDuty", false) ||
            o.optBoolean("duty", false) ||
            o.optBoolean("isOverdue", false) ||
            o.optBoolean("overdue", false) ||
            o.optBoolean("isDebt", false) ||
            o.optBoolean("debt", false) ||
            o.optBoolean("isDebtor", false)

    private fun isDebtToken(raw: String?): Boolean {
        if (raw.isNullOrBlank()) return false
        val t = raw.trim().lowercase(Locale.forLanguageTag("ru"))
        return t == "•" || t == "·" || t == "." || t == "т" ||
            t == "н/с" || t == "н/а" || t == "долг" || t.contains("не сдан")
    }

    private fun isMandatoryAssignmentType(typeName: String): Boolean {
        val t = typeName.lowercase(Locale.forLanguageTag("ru"))
        return t.contains("контроль") ||
            t.contains("самост") ||
            t.contains("тест") ||
            t.contains("диктант") ||
            t.contains("лаборат") ||
            t.contains("провер") ||
            t.contains("зачет") ||
            t.contains("зачёт") ||
            t.contains("сочин") ||
            t.contains("излож") ||
            t.contains("практич")
    }

    fun hasTotalsItems(raw: String?): Boolean {
        if (raw.isNullOrBlank()) return false
        return runCatching { extractArray(raw).length() > 0 }.getOrDefault(false)
    }

    fun hasExplicitTermIds(raw: String?): Boolean {
        if (raw.isNullOrBlank()) return false
        return runCatching {
            val arr = extractArray(raw)
            for (i in 0 until arr.length()) {
                val o = arr.optJSONObject(i) ?: continue
                if (o.optStr("termId", "periodId") != null ||
                    o.optJSONObject("term")?.optStr("id") != null ||
                    o.optJSONObject("period")?.optStr("id") != null ||
                    o.optJSONArray("termTotals") != null ||
                    o.optJSONArray("terms") != null ||
                    o.optJSONArray("periods") != null
                ) {
                    return@runCatching true
                }
            }
            false
        }.getOrDefault(false)
    }

    fun parseAverages(
        totalsRaw: String,
        termTotalsRaw: String? = null,
        subjectNames: Map<String, String>,
        activity: List<ActivityItem>,
        lessonsByDate: Map<String, List<Lesson>> = emptyMap(),
        terms: List<TermInfo> = emptyList(),
        selectedTermId: String? = null,
        teacherBySubject: Map<String, String> = emptyMap(),
        extraAttendance: List<AttendanceRecord> = emptyList(),
    ): List<SubjectAverage> {
        val selectedTerm = terms.firstOrNull { it.id == selectedTermId }
        val hasTermDates = selectedTerm != null &&
            selectedTerm.startDate.isNotBlank() &&
            selectedTerm.endDate.isNotBlank()
        val todayIso = SimpleDateFormat("yyyy-MM-dd", Locale.US).format(Calendar.getInstance().time)

        // Собираем все оценки из расписания (включая все оценки на каждом уроке и их веса)
        val lessonMarks = lessonsByDate.values.flatten().flatMap { lesson ->
            if (lesson.marks.isNotEmpty()) {
                lesson.marks
            } else if (lesson.grade != null && lesson.grade in 1..5) {
                listOf(
                    ActivityItem(
                        date = formatActivityDate(lesson.date),
                        rawDate = lesson.date,
                        subject = lesson.subject,
                        kind = expandAssignmentTypeName(lesson.gradeKind) ?: "Работа на уроке",
                        grade = lesson.grade,
                        weight = lesson.homework?.weight,
                        comment = lesson.topic,
                        subjectId = null,
                        sourceId = lesson.id,
                    )
                )
            } else {
                emptyList()
            }
        }

        // Также извлекаем индивидуальные оценки, если сервер прислал их внутри totalsRaw / termTotalsRaw
        val totalsEmbeddedMarks = buildList {
            listOfNotNull(termTotalsRaw, totalsRaw).forEach { rawJson ->
                val arr = extractArray(rawJson)
                for (i in 0 until arr.length()) {
                    val o = arr.optJSONObject(i) ?: continue
                    val subjId = o.optStr("subjectId", "disciplineId", "id")
                        ?: o.optJSONObject("subject")?.optStr("id")
                    val subjName = o.optStr("subjectName", "disciplineName", "name")
                        ?: o.optJSONObject("subject")?.optStr("name")
                        ?: subjId?.let { subjectNames[it] }
                        ?: continue
                    val itemTermId = o.optStr("termId", "periodId")
                        ?: o.optJSONObject("term")?.optStr("id")
                        ?: o.optJSONObject("period")?.optStr("id")
                    if (selectedTermId != null && itemTermId != null && itemTermId != selectedTermId) continue

                    val marksArr = o.optJSONArray("marks") ?: o.optJSONArray("results") ?: o.optJSONArray("grades")
                    if (marksArr != null) {
                        for (mIdx in 0 until marksArr.length()) {
                            val mObj = marksArr.optJSONObject(mIdx) ?: continue
                            val mv = mObj.optMarkVal("mark", "grade", "value", "result", "markValue") ?: continue
                            val dateRaw = mObj.optStr("date", "lessonDate", "markDate", "createDate") ?: ""
                            val iso = normalizeIsoDate(dateRaw)
                            val kind = expandAssignmentTypeName(
                                mObj.optStr("assignmentTypeName", "typeName", "type")
                            ) ?: "Оценка"
                            add(
                                ActivityItem(
                                    date = formatActivityDate(iso.ifBlank { dateRaw }),
                                    rawDate = iso,
                                    subject = subjName,
                                    kind = kind,
                                    grade = mv,
                                    weight = extractWeightFromJson(mObj),
                                    comment = mObj.optStr("comment", "teacherComment", "assignmentName"),
                                    subjectId = subjId,
                                    sourceId = mObj.optStr("id", "markId", "assignmentId"),
                                )
                            )
                        }
                    }
                }
            }
        }

        val gradeOnlyActivity = activity.filter { it.activityType == ActivityKind.Grade && it.grade in 1..5 }
        val combinedAllMarks = buildList {
            val seen = HashSet<String>()
            fun addMark(m: ActivityItem) {
                val idPart = m.sourceId?.takeIf { it.isNotBlank() } ?: m.kind.trim().lowercase()
                val key = "${m.rawDate}|${normSubject(m.subject)}|${m.grade}|$idPart"
                if (seen.add(key)) add(m)
            }
            gradeOnlyActivity.forEach(::addMark)
            lessonMarks.forEach(::addMark)
            totalsEmbeddedMarks.forEach(::addMark)
        }

        // Строгая фильтрация по датам выбранного триместра
        val filteredMarks = if (hasTermDates) {
            combinedAllMarks.filter { item ->
                item.rawDate.isNotBlank() &&
                    item.rawDate >= selectedTerm!!.startDate &&
                    item.rawDate <= selectedTerm.endDate
            }
        } else {
            combinedAllMarks
        }

        // Посещаемость по предметам за выбранный триместр
        val allLessonsList = lessonsByDate.values.flatten().filter { l ->
            val withinTerm = !hasTermDates || (l.date >= selectedTerm!!.startDate && l.date <= selectedTerm.endDate)
            withinTerm && l.date <= todayIso
        }
        val lessonCountByNormSubj = allLessonsList.groupingBy { normSubject(it.subject) }.eachCount()

        val allAttendanceRecords = buildList {
            val seenAtt = HashSet<String>()
            fun addRec(rec: AttendanceRecord) {
                if (hasTermDates && rec.rawDate.isNotBlank() &&
                    (rec.rawDate < selectedTerm!!.startDate || rec.rawDate > selectedTerm.endDate)
                ) return
                val key = "${rec.rawDate}|${normSubject(rec.subject)}|${rec.type.name}"
                if (seenAtt.add(key)) add(rec)
            }
            lessonsByDate.values.flatten().mapNotNull { it.attendance }.forEach(::addRec)
            extraAttendance.forEach(::addRec)
        }.sortedByDescending { it.rawDate }

        val attendanceRecordsByNormSubj = allAttendanceRecords.groupBy { normSubject(it.subject) }
        val attendanceByNormSubj = HashMap<String, SubjectAttendance>()

        fun buildSubjectAttendance(
            normName: String,
            serverAttendance: SubjectAttendance? = null,
        ): SubjectAttendance {
            val existing = attendanceByNormSubj[normName]
            if (existing != null && serverAttendance == null) return existing
            val recs = attendanceRecordsByNormSubj[normName].orEmpty()
            val lessonsCount = maxOf(
                lessonCountByNormSubj[normName] ?: 0,
                serverAttendance?.totalLessons ?: 0,
            )
            val sick = if (recs.isNotEmpty()) recs.count { it.type == AttendanceType.Sick } else (serverAttendance?.sick ?: 0)
            val excused = if (recs.isNotEmpty()) recs.count { it.type == AttendanceType.Excused } else (serverAttendance?.excused ?: 0)
            val unexcused = if (recs.isNotEmpty()) recs.count { it.type == AttendanceType.Unexcused } else (serverAttendance?.unexcused ?: 0)
            val otherAbsent = if (recs.isNotEmpty()) recs.count { it.type == AttendanceType.Absent } else (serverAttendance?.otherAbsent ?: 0)
            val late = if (recs.isNotEmpty()) recs.count { it.type == AttendanceType.Late } else (serverAttendance?.late ?: 0)
            return SubjectAttendance(
                totalLessons = lessonsCount,
                sick = sick,
                excused = excused,
                unexcused = unexcused,
                otherAbsent = otherAbsent,
                late = late,
                records = recs,
            ).also { attendanceByNormSubj[normName] = it }
        }

        val marksBySubjId = filteredMarks.filter { !it.subjectId.isNullOrBlank() }.groupBy { it.subjectId!! }
        val marksByNormName = filteredMarks.groupBy { normSubject(it.subject) }
        val canonicalNameById = subjectNames
        val subjectIdByNormName = subjectNames.entries.associate { (id, name) -> normSubject(name) to id }

        val map = linkedMapOf<String, SubjectAverage>()

        fun processTotalsJson(rawJson: String, requireExplicitTermMatch: Boolean) {
            val arr = extractArray(rawJson)
            for (i in 0 until arr.length()) {
                val o = arr.optJSONObject(i) ?: continue
                val subjId = o.optStr("subjectId", "disciplineId", "id")
                    ?: o.optJSONObject("subject")?.optStr("id")
                val rawName = o.optStr("subjectName", "disciplineName", "name")
                    ?: o.optJSONObject("subject")?.optStr("name")
                    ?: subjId?.let { canonicalNameById[it] }

                val nestedTerms = o.optJSONArray("termTotals")
                    ?: o.optJSONArray("terms")
                    ?: o.optJSONArray("periods")
                if (nestedTerms != null && rawName != null) {
                    var matchedNested: JSONObject? = null
                    for (j in 0 until nestedTerms.length()) {
                        val tObj = nestedTerms.optJSONObject(j) ?: continue
                        val tId = tObj.optStr("termId", "periodId", "id")
                            ?: tObj.optJSONObject("term")?.optStr("id")
                            ?: tObj.optJSONObject("period")?.optStr("id")
                        if (selectedTermId == null || tId == selectedTermId) {
                            matchedNested = tObj
                            break
                        }
                    }
                    val target = matchedNested ?: continue
                    val avg = target.optDoubleVal(
                        "averageMark", "weightedAverageMark", "weightedAverage",
                        "average", "avgMark", "avg", "mean",
                    )?.takeIf { it > 0.0 }
                    val finalGrade = target.optMarkVal("mark", "totalMark", "finalMark", "grade", "result")
                    val resolvedName = subjId?.let { canonicalNameById[it] } ?: rawName
                    val serverAtt = extractAttendanceSummaryFromTotals(target)
                        ?: extractAttendanceSummaryFromTotals(o)
                    registerTotal(
                        map = map,
                        subjId = subjId ?: subjectIdByNormName[normSubject(rawName)] ?: rawName,
                        name = resolvedName,
                        serverAvg = avg,
                        finalGrade = finalGrade,
                        marksBySubjId = marksBySubjId,
                        marksByNormName = marksByNormName,
                        teacherBySubject = teacherBySubject,
                        attendance = buildSubjectAttendance(normSubject(resolvedName), serverAtt),
                    )
                    continue
                }

                val itemTermId = o.optStr("termId", "periodId")
                    ?: o.optJSONObject("term")?.optStr("id")
                    ?: o.optJSONObject("period")?.optStr("id")
                if (selectedTermId != null) {
                    if (itemTermId != null && itemTermId != selectedTermId) continue
                    if (itemTermId == null && requireExplicitTermMatch) continue
                }

                val resolvedName = subjId?.let { canonicalNameById[it] } ?: rawName ?: continue
                val resolvedId = subjId ?: subjectIdByNormName[normSubject(resolvedName)] ?: resolvedName
                val avg = o.optDoubleVal(
                    "averageMark", "weightedAverageMark", "weightedAverage",
                    "average", "avgMark", "avg", "mean",
                )?.takeIf { it > 0.0 }
                val finalGrade = o.optMarkVal("mark", "totalMark", "finalMark", "grade", "result")
                val serverAtt = extractAttendanceSummaryFromTotals(o)

                registerTotal(
                    map = map,
                    subjId = resolvedId,
                    name = resolvedName,
                    serverAvg = avg,
                    finalGrade = finalGrade,
                    marksBySubjId = marksBySubjId,
                    marksByNormName = marksByNormName,
                    teacherBySubject = teacherBySubject,
                    attendance = buildSubjectAttendance(normSubject(resolvedName), serverAtt),
                )
            }
        }

        val fallbackActiveTermId = terms.firstOrNull { it.isCurrent }?.id
            ?: terms.lastOrNull { it.startDate.isNotBlank() && it.startDate <= todayIso }?.id
            ?: terms.firstOrNull()?.id
        val allowUntagged = selectedTerm == null || selectedTerm.isCurrent || selectedTerm.id == fallbackActiveTermId

        if (hasTotalsItems(termTotalsRaw)) {
            processTotalsJson(termTotalsRaw!!, requireExplicitTermMatch = false)
            processTotalsJson(totalsRaw, requireExplicitTermMatch = true)
        } else {
            processTotalsJson(totalsRaw, requireExplicitTermMatch = !allowUntagged)
        }

        // Предметы из учебного плана Сетевого города
        subjectNames.forEach { (id, name) ->
            val key = normSubject(name)
            val subjMarks = findMarksForSubject(id, key, marksBySubjId, marksByNormName)
                .sortedByDescending { it.rawDate }
            val existing = map[key]
            val att = buildSubjectAttendance(key)
            if (existing == null) {
                map[key] = SubjectAverage(
                    subjectId = id,
                    subject = name,
                    average = computeWeightedAverage(subjMarks),
                    finalGrade = null,
                    marks = subjMarks,
                    teacher = findTeacher(name, teacherBySubject),
                    attendance = att,
                )
            } else {
                map[key] = existing.copy(
                    average = existing.average ?: computeWeightedAverage(subjMarks),
                    marks = if (subjMarks.isNotEmpty()) subjMarks else existing.marks,
                    attendance = att,
                )
            }
        }

        // Оценки по предметам, отсутствующим в /api/mobile/subjects
        filteredMarks.groupBy { normSubject(it.subject) }.forEach { (normKey, list) ->
            if (!map.containsKey(normKey) && list.isNotEmpty()) {
                val displayName = list.first().subject
                val sorted = list.sortedByDescending { it.rawDate }
                map[normKey] = SubjectAverage(
                    subjectId = list.first().subjectId ?: displayName,
                    subject = displayName,
                    average = computeWeightedAverage(sorted),
                    finalGrade = null,
                    marks = sorted,
                    teacher = findTeacher(displayName, teacherBySubject),
                    attendance = buildSubjectAttendance(normKey),
                )
            }
        }

        return map.values.sortedWith(
            compareByDescending<SubjectAverage> {
                (it.average != null && it.average > 0.0) || it.finalGrade != null || it.marks.isNotEmpty()
            }.thenBy { it.subject }
        )
    }

    private fun registerTotal(
        map: MutableMap<String, SubjectAverage>,
        subjId: String,
        name: String,
        serverAvg: Double?,
        finalGrade: Int?,
        marksBySubjId: Map<String, List<ActivityItem>>,
        marksByNormName: Map<String, List<ActivityItem>>,
        teacherBySubject: Map<String, String>,
        attendance: SubjectAttendance = SubjectAttendance(),
    ) {
        val key = normSubject(name)
        val subjMarks = findMarksForSubject(subjId, key, marksBySubjId, marksByNormName)
            .sortedByDescending { it.rawDate }
        val computedAvg = serverAvg ?: computeWeightedAverage(subjMarks)
        val existing = map[key]
        if (existing == null || ((existing.average == null || existing.average <= 0.0) && computedAvg != null) ||
            (existing.finalGrade == null && finalGrade != null)
        ) {
            map[key] = SubjectAverage(
                subjectId = subjId,
                subject = name,
                average = computedAvg ?: existing?.average,
                finalGrade = finalGrade ?: existing?.finalGrade,
                marks = if (subjMarks.isNotEmpty()) subjMarks else existing?.marks.orEmpty(),
                teacher = findTeacher(name, teacherBySubject),
                attendance = attendance,
            )
        }
    }

    private fun findMarksForSubject(
        subjId: String?,
        normName: String,
        marksBySubjId: Map<String, List<ActivityItem>>,
        marksByNormName: Map<String, List<ActivityItem>>,
    ): List<ActivityItem> {
        val byName = marksByNormName[normName].orEmpty()
        val byId = if (!subjId.isNullOrBlank()) marksBySubjId[subjId].orEmpty() else emptyList()
        if (byName.isEmpty()) return byId
        if (byId.isEmpty()) return byName
        val merged = LinkedHashSet<ActivityItem>(byName.size + byId.size)
        merged.addAll(byName)
        merged.addAll(byId)
        return merged.toList()
    }

    private fun computeWeightedAverage(marks: List<ActivityItem>): Double? {
        val valid = marks.filter { it.grade in 1..5 }
        if (valid.isEmpty()) return null
        val totalWeight = valid.sumOf { normalizeGradeWeight(it.weight) }
        if (totalWeight <= 0) return valid.map { it.grade }.average()
        val weightedSum = valid.sumOf { it.grade.toDouble() * normalizeGradeWeight(it.weight) }
        return weightedSum / totalWeight
    }

    private fun extractWeightFromJson(o: JSONObject): Int? {
        val rawDouble = o.optDoubleVal("weight", "gradeWeight", "markWeight", "assignmentWeight", "coefficient")
            ?: o.optJSONObject("mark")?.optDoubleVal("weight", "gradeWeight", "markWeight", "coefficient")
            ?: o.optJSONObject("result")?.optDoubleVal("weight", "gradeWeight", "markWeight", "coefficient")
            ?: o.optJSONObject("assignment")?.optDoubleVal("weight", "gradeWeight", "markWeight", "coefficient")
            ?: o.optJSONObject("studentAssignment")?.optDoubleVal("weight", "gradeWeight", "markWeight", "coefficient")
        return rawDouble?.takeIf { it > 0.0 }?.let(::normalizeGradeWeight)
    }

    private fun parseAttendanceTypeFromToken(raw: String?): AttendanceType? {
        if (raw.isNullOrBlank()) return null
        val t = raw.trim().lowercase(Locale.forLanguageTag("ru"))
        return when {
            t == "б" || t == "б." || t.contains("болез") -> AttendanceType.Sick
            t == "уп" || t == "у/п" || t == "у" || t == "от" || t.contains("уваж") -> AttendanceType.Excused
            t == "нп" || t == "н/п" || t.contains("неуваж") -> AttendanceType.Unexcused
            t == "о" || t == "оп" || t.contains("опозд") -> AttendanceType.Late
            t == "н" || t == "н." || t.contains("пропуск") || t.contains("отсут") -> AttendanceType.Absent
            else -> null
        }
    }

    private fun extractAttendanceFromJson(
        o: JSONObject,
        dateIso: String,
        subject: String,
        subjectId: String?,
    ): AttendanceRecord? {
        if (dateIso.isBlank()) return null
        val attObj = o.optJSONObject("attendance")
            ?: o.optJSONObject("absence")
            ?: o.optJSONObject("pass")
        val reason = attObj?.optStr("reason", "name", "title", "description", "typeName")
            ?: o.optStr("absenceReason", "attendanceReason", "passReason", "excuseReason", "reason")

        var attType: AttendanceType? = null
        if (attObj != null) {
            attType = parseAttendanceTypeFromToken(
                attObj.optStr("code", "shortName", "mark", "type", "typeName", "status", "name", "reason")
            )
            if (attType == null && (attObj.optBoolean("isLate", false) || attObj.optBoolean("late", false))) {
                attType = AttendanceType.Late
            }
            if (attType == null && (attObj.optBoolean("isSick", false) || attObj.optBoolean("sick", false))) {
                attType = AttendanceType.Sick
            }
            if (attType == null && (attObj.optBoolean("isExcused", false) || attObj.optBoolean("excused", false))) {
                attType = AttendanceType.Excused
            }
            if (attType == null && (attObj.optBoolean("isAbsent", false) || attObj.optBoolean("absent", false))) {
                attType = AttendanceType.Absent
            }
        }

        if (attType == null) {
            val token = o.optStr(
                "attendanceMark", "attendanceCode", "attendanceType", "attendanceStatus",
                "absenceType", "presence", "duty",
            ) ?: (o.opt("attendance") as? String)
                ?: (o.opt("absence") as? String)
            attType = parseAttendanceTypeFromToken(token)
        }

        if (attType == null) {
            val rawMark = o.optStr("mark", "grade", "result", "markValue")
                ?: o.optJSONObject("mark")?.optStr("mark", "value", "name")
                ?: o.optJSONObject("result")?.optStr("mark", "value", "name")
            attType = parseAttendanceTypeFromToken(rawMark)
        }

        if (attType == null) {
            attType = when {
                o.optBoolean("isLate", false) || o.optBoolean("late", false) -> AttendanceType.Late
                o.optBoolean("isSick", false) || o.optBoolean("sick", false) -> AttendanceType.Sick
                o.optBoolean("isExcused", false) || o.optBoolean("excused", false) -> AttendanceType.Excused
                o.optBoolean("isAbsent", false) || o.optBoolean("absent", false) -> AttendanceType.Absent
                else -> null
            }
        }

        val resolvedType = attType ?: return null
        return AttendanceRecord(
            date = formatActivityDate(dateIso),
            rawDate = dateIso,
            subject = subject,
            subjectId = subjectId,
            type = resolvedType,
            reason = reason,
        )
    }

    private fun extractAttendanceSummaryFromTotals(o: JSONObject): SubjectAttendance? {
        val attObj = o.optJSONObject("attendance") ?: o.optJSONObject("absences") ?: o
        val total = attObj.optIntVal("totalLessons", "lessonsCount", "classesCount") ?: 0
        val sick = attObj.optIntVal("sick", "ill", "illCount", "sickCount", "missedByIllness") ?: 0
        val excused = attObj.optIntVal("excused", "excusedCount", "goodReasonCount", "validCount") ?: 0
        val unexcused = attObj.optIntVal("unexcused", "unexcusedCount", "badReasonCount", "invalidCount") ?: 0
        val late = attObj.optIntVal("late", "lateCount", "tardyCount") ?: 0
        val missedTotal = attObj.optIntVal("absent", "absentCount", "missed", "missedCount", "missedLessons") ?: 0
        val knownMissed = sick + excused + unexcused
        val otherAbsent = (missedTotal - knownMissed).coerceAtLeast(0)
        if (total == 0 && sick == 0 && excused == 0 && unexcused == 0 && otherAbsent == 0 && late == 0) {
            return null
        }
        return SubjectAttendance(
            totalLessons = total,
            sick = sick,
            excused = excused,
            unexcused = unexcused,
            otherAbsent = otherAbsent,
            late = late,
        )
    }

    private fun findTeacher(name: String, teacherBySubject: Map<String, String>): String? {
        teacherBySubject[name]?.let { return it }
        val key = normSubject(name)
        return teacherBySubject.entries.firstOrNull { normSubject(it.key) == key }?.value
    }

    private fun normSubject(s: String): String =
        s.trim().lowercase(Locale.forLanguageTag("ru")).replace(Regex("\\s+"), " ")

    fun parseAnnouncements(raw: String): List<Announcement> {
        val arr = extractArray(raw)
        return (0 until arr.length()).mapNotNull { i ->
            val o = arr.optJSONObject(i) ?: return@mapNotNull null
            val title = o.optStr("name", "title", "subject") ?: "Объявление"
            val text = stripHtml(o.optStr("description", "text", "body", "message") ?: "")
            if (text.isBlank()) return@mapNotNull null
            val date = formatShortDate(o.optStr("postDate", "date", "createDate"))
            val author = o.optStr("authorName", "author")
                ?: o.optJSONObject("author")?.optStr("name", "fio")
            Announcement(title, text, date, author)
        }
    }

    fun computeNowLesson(todayLessons: List<Lesson>): NowLesson? {
        if (todayLessons.isEmpty()) return null
        val cal = Calendar.getInstance()
        val nowMinutes = cal.get(Calendar.HOUR_OF_DAY) * 60 + cal.get(Calendar.MINUTE)
        val active = todayLessons.firstOrNull { l ->
            val s = toMinutes(l.start) ?: return@firstOrNull false
            val e = toMinutes(l.end) ?: return@firstOrNull false
            nowMinutes in s..e
        } ?: todayLessons.firstOrNull { l ->
            val s = toMinutes(l.start) ?: return@firstOrNull false
            s > nowMinutes
        } ?: return null

        val time = if (active.start.isNotBlank() && active.end.isNotBlank()) {
            "${active.start}-${active.end}"
        } else {
            "${active.number} урок"
        }
        val room = active.room?.takeIf { it.isNotBlank() }?.let { "$it кабинет" } ?: "Кабинет не указан"
        return NowLesson(active.subject, time, room, active.number)
    }


    private fun extractArray(raw: String): JSONArray {
        val t = raw.trim()
        if (t.startsWith("[")) return JSONArray(t)
        if (t.startsWith("{")) {
            val obj = JSONObject(t)
            return obj.optJSONArray("items")
                ?: obj.optJSONArray("totals")
                ?: obj.optJSONArray("subjectTotals")
                ?: obj.optJSONArray("subjects")
                ?: obj.optJSONArray("data")
                ?: obj.optJSONArray("result")
                ?: obj.optJSONArray("events")
                ?: JSONArray()
        }
        return JSONArray()
    }

    private fun JSONObject.optStr(vararg keys: String): String? {
        for (k in keys) {
            if (!has(k) || isNull(k)) continue
            val v = optString(k, "").trim()
            if (v.isNotEmpty() && v != "null") return v
        }
        return null
    }

    private fun JSONObject.optIntVal(vararg keys: String): Int? {
        for (k in keys) {
            if (!has(k) || isNull(k)) continue
            val raw = opt(k)
            when (raw) {
                is Number -> return raw.toInt()
                is String -> raw.trim().toIntOrNull()?.let { return it }
            }
        }
        return null
    }

    private fun JSONObject.optMarkVal(vararg keys: String): Int? {
        for (k in keys) {
            if (!has(k) || isNull(k)) continue
            val raw = opt(k)
            when (raw) {
                is Number -> return raw.toInt()
                is String -> {
                    val s = raw.trim()
                    s.toIntOrNull()?.let { return it }
                    val firstDigit = s.firstOrNull()?.digitToIntOrNull()
                    if (firstDigit != null && firstDigit in 1..5) return firstDigit
                }
            }
        }
        return null
    }

    private fun JSONObject.optDoubleVal(vararg keys: String): Double? {
        for (k in keys) {
            if (!has(k) || isNull(k)) continue
            val raw = opt(k)
            when (raw) {
                is Number -> return raw.toDouble()
                is String -> raw.trim().replace(',', '.').toDoubleOrNull()?.let { return it }
            }
        }
        return null
    }

    private fun normalizeIsoDate(raw: String?): String {
        if (raw.isNullOrBlank()) return ""
        val s = raw.trim()
        val isoMatch = Regex("""(\d{4}-\d{2}-\d{2})""").find(s)
        if (isoMatch != null) return isoMatch.groupValues[1]
        val ruMatch = Regex("""(\d{2})\.(\d{2})\.(\d{4})""").find(s)
        if (ruMatch != null) {
            val (d, m, y) = ruMatch.destructured
            return "$y-$m-$d"
        }
        return ""
    }

    private fun extractTime(raw: String?): String? {
        if (raw.isNullOrBlank()) return null
        val match = Regex("""(\d{2}:\d{2})""").find(raw)
        return match?.groupValues?.get(1)
    }

    private fun toMinutes(hhmm: String): Int? {
        val p = hhmm.split(":")
        if (p.size != 2) return null
        val h = p[0].toIntOrNull() ?: return null
        val m = p[1].toIntOrNull() ?: return null
        return h * 60 + m
    }

    private fun formatShortDate(raw: String?): String {
        if (raw.isNullOrBlank()) return ""
        val datePart = normalizeIsoDate(raw).ifBlank { raw.take(10) }
        val timePart = extractTime(raw)
        val parts = datePart.split("-")
        return if (parts.size == 3) {
            if (timePart != null) "${parts[2]}.${parts[1]} в $timePart" else "${parts[2]}.${parts[1]}.${parts[0].takeLast(2)}"
        } else {
            raw.take(16)
        }
    }

    private fun formatActivityDate(raw: String): String {
        val dateStr = normalizeIsoDate(raw).ifBlank { raw.take(10) }
        if (dateStr.length < 10) return raw
        val fmt = SimpleDateFormat("yyyy-MM-dd", Locale.US)
        val today = fmt.format(Calendar.getInstance().time)
        val yesterdayCal = Calendar.getInstance().apply { add(Calendar.DAY_OF_YEAR, -1) }
        val yesterday = fmt.format(yesterdayCal.time)

        val parts = dateStr.split("-")
        val pretty = if (parts.size == 3) "${parts[2]}.${parts[1]}.${parts[0].takeLast(2)}" else dateStr
        return when (dateStr) {
            today -> "Сегодня, $pretty"
            yesterday -> "Вчера, $pretty"
            else -> pretty
        }
    }

    private fun stripHtml(s: String): String =
        s.replace(Regex("<br\\s*/?>", RegexOption.IGNORE_CASE), "\n")
            .replace(Regex("<[^>]+>"), "")
            .trim()
}
