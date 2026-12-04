package com.example.netschooldiary.data

import kotlin.math.roundToInt

data class UserProfile(
    val id: String,
    val firstName: String,
    val lastName: String,
    val initials: String,
)

data class NowLesson(
    val subject: String,
    val time: String,
    val room: String,
    val number: Int? = null,
)

data class AttachmentItem(
    val id: String,
    val name: String,
)

data class Homework(
    val text: String,
    val published: String,
    val weight: Int?,
    val attachments: List<AttachmentItem> = emptyList(),
)

enum class AttendanceType(val label: String, val shortCode: String) {
    Sick("По болезни", "Б"),
    Excused("Уважительная причина", "УП"),
    Unexcused("Без уважительной причины", "НП"),
    Late("Опоздание", "О"),
    Absent("Пропуск", "Н"),
}

data class AttendanceRecord(
    val date: String,
    val rawDate: String, // yyyy-MM-dd
    val subject: String,
    val subjectId: String? = null,
    val type: AttendanceType,
    val reason: String? = null,
)

data class SubjectAttendance(
    val totalLessons: Int = 0,
    val sick: Int = 0,
    val excused: Int = 0,
    val unexcused: Int = 0,
    val otherAbsent: Int = 0,
    val late: Int = 0,
    val records: List<AttendanceRecord> = emptyList(),
) {
    val totalMissed: Int get() = sick + excused + unexcused + otherAbsent
    val presentLessons: Int get() = (totalLessons - totalMissed).coerceAtLeast(0)
    val attendancePercent: Int?
        get() = if (totalLessons > 0) {
            ((presentLessons * 100.0) / totalLessons).roundToInt().coerceIn(0, 100)
        } else null
}

data class Lesson(
    val id: String,
    val date: String, // yyyy-MM-dd
    val number: Int,
    val subject: String,
    val start: String,
    val end: String,
    val room: String?,
    val teacher: String?,
    val topic: String?,
    val homework: Homework?,
    val grade: Int?,
    val gradeKind: String? = null,
    val marks: List<ActivityItem> = emptyList(),
    val attendance: AttendanceRecord? = null,
    val hasDebt: Boolean = false,
)

enum class ActivityKind {
    Grade,
    Homework,
    Debt,
}

data class ActivityItem(
    val date: String,
    val rawDate: String = "", // yyyy-MM-dd for term filtering
    val subject: String,
    val kind: String,
    val grade: Int = 0,
    val weight: Int? = null,
    val comment: String? = null,
    val subjectId: String? = null,
    val activityType: ActivityKind = ActivityKind.Grade,
    val sortTimestamp: String = "",
    val attachments: List<AttachmentItem> = emptyList(),
    val sourceId: String? = null,
    val averageBefore: Double? = null,
    val averageAfter: Double? = null,
)

data class TermInfo(
    val id: String,
    val name: String,
    val startDate: String,
    val endDate: String,
    val isCurrent: Boolean,
)

data class SubjectAverage(
    val subjectId: String,
    val subject: String,
    val average: Double?,
    val finalGrade: Int? = null,
    val marks: List<ActivityItem> = emptyList(),
    val teacher: String? = null,
    val attendance: SubjectAttendance = SubjectAttendance(),
)

data class Announcement(
    val title: String,
    val text: String,
    val date: String,
    val author: String?,
)

data class DiaryData(
    val profile: UserProfile,
    val students: List<UserProfile>,
    val schoolYearId: String,
    val now: NowLesson?,
    val activity: List<ActivityItem>,
    val recentFeed: List<ActivityItem> = emptyList(),
    val lessonsByDate: Map<String, List<Lesson>>,
    val terms: List<TermInfo>,
    val averages: List<SubjectAverage>,
    val announcements: List<Announcement>,
    val attendanceRecords: List<AttendanceRecord> = emptyList(),
    val debugSummary: String = "",
)

object SampleData {
    val emptyProfile = UserProfile("0", "Ученик", "", "У")
}
