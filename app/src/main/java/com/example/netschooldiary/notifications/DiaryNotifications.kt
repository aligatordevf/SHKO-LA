package com.example.netschooldiary.notifications

import android.Manifest
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.job.JobInfo
import android.app.job.JobParameters
import android.app.job.JobScheduler
import android.app.job.JobService
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import com.example.R
import com.example.netschooldiary.MainActivity
import com.example.netschooldiary.data.ActivityItem
import com.example.netschooldiary.data.ActivityKind
import com.example.netschooldiary.data.Lesson
import com.example.netschooldiary.data.SgoParser
import com.example.netschooldiary.data.SgoRepository
import com.example.netschooldiary.web.NetSchoolClient
import com.example.netschooldiary.web.SessionStore
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch
import org.json.JSONArray
import java.util.Date
import java.util.Locale

object DiaryNotifier {
    private const val CHANNEL_GRADES = "diary_grades"
    private const val CHANNEL_HOMEWORK = "diary_homework"
    private const val JOB_ID = 4701

    fun hasPermission(context: Context): Boolean {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) return true
        return ContextCompat.checkSelfPermission(
            context,
            Manifest.permission.POST_NOTIFICATIONS,
        ) == PackageManager.PERMISSION_GRANTED
    }

    fun ensureChannels(context: Context) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) return
        val nm = context.getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager ?: return
        val gradesChannel = NotificationChannel(
            CHANNEL_GRADES,
            "Новые оценки",
            NotificationManager.IMPORTANCE_HIGH,
        ).apply {
            description = "Уведомления о выставленных оценках в Сетевом городе"
        }
        val hwChannel = NotificationChannel(
            CHANNEL_HOMEWORK,
            "Новые домашние задания",
            NotificationManager.IMPORTANCE_DEFAULT,
        ).apply {
            description = "Уведомления о новых домашних заданиях"
        }
        nm.createNotificationChannel(gradesChannel)
        nm.createNotificationChannel(hwChannel)
    }

    fun scheduleBackgroundSync(context: Context) {
        runCatching {
            val store = SessionStore(context)
            if (!store.isNotificationsEnabled() || store.load() == null) {
                cancelBackgroundSync(context)
                return
            }
            val scheduler = context.getSystemService(Context.JOB_SCHEDULER_SERVICE) as? JobScheduler ?: return
            val component = ComponentName(context, DiarySyncJobService::class.java)
            val info = JobInfo.Builder(JOB_ID, component)
                .setRequiredNetworkType(JobInfo.NETWORK_TYPE_ANY)
                .setPeriodic(30 * 60_000L)
                .build()
            scheduler.schedule(info)
        }
    }

    fun cancelBackgroundSync(context: Context) {
        runCatching {
            val scheduler = context.getSystemService(Context.JOB_SCHEDULER_SERVICE) as? JobScheduler ?: return
            scheduler.cancel(JOB_ID)
        }
    }

    fun checkAndNotify(
        context: Context,
        studentId: String,
        activity: List<ActivityItem>,
        recentFeed: List<ActivityItem>,
        lessonsByDate: Map<String, List<Lesson>>,
    ) {
        if (studentId.isBlank()) return
        runCatching {
            val store = SessionStore(context)
            if (!store.isNotificationsEnabled()) return

        val allItems = (recentFeed + activity)
        val currentGrades = linkedMapOf<String, ActivityItem>()
        allItems.filter { it.activityType == ActivityKind.Grade && it.grade in 1..5 }.forEach { item ->
            val key = "${item.rawDate}|${norm(item.subject)}|${item.grade}|${item.sourceId ?: norm(item.kind)}"
            currentGrades.putIfAbsent(key, item)
        }
        lessonsByDate.values.flatten().forEach { lesson ->
            val marks = if (lesson.marks.isNotEmpty()) lesson.marks else emptyList()
            marks.forEach { m ->
                val key = "${m.rawDate}|${norm(m.subject)}|${m.grade}|${m.sourceId ?: norm(m.kind)}"
                currentGrades.putIfAbsent(key, m)
            }
            if (marks.isEmpty() && lesson.grade != null && lesson.grade in 1..5) {
                val kind = SgoParser.expandAssignmentTypeName(lesson.gradeKind) ?: "Работа на уроке"
                val key = "${lesson.date}|${norm(lesson.subject)}|${lesson.grade}|${lesson.id}"
                currentGrades.putIfAbsent(
                    key,
                    ActivityItem(
                        date = lesson.date,
                        rawDate = lesson.date,
                        subject = lesson.subject,
                        kind = kind,
                        grade = lesson.grade,
                        activityType = ActivityKind.Grade,
                        sourceId = lesson.id,
                    )
                )
            }
        }

        val currentHw = linkedMapOf<String, Pair<String, String>>() // key -> (subject, hwText)
        allItems.filter { it.activityType == ActivityKind.Homework && it.kind.isNotBlank() }.forEach { item ->
            val key = "${item.rawDate}|${norm(item.subject)}|${norm(item.kind).take(48)}"
            currentHw.putIfAbsent(key, item.subject to item.kind)
        }
        lessonsByDate.values.flatten().forEach { lesson ->
            val hw = lesson.homework
            if (hw != null && hw.text.isNotBlank()) {
                val key = "${lesson.date}|${norm(lesson.subject)}|${norm(hw.text).take(48)}"
                currentHw.putIfAbsent(key, lesson.subject to hw.text)
            }
        }

        val prefs = context.getSharedPreferences("diary_notify_state_$studentId", Context.MODE_PRIVATE)
        val initialized = prefs.getBoolean("initialized", false)
        val prevGrades = prefs.getStringSet("seen_grades", emptySet()).orEmpty()
        val prevHw = prefs.getStringSet("seen_hw", emptySet()).orEmpty()

        val mergedGrades = (prevGrades + currentGrades.keys).takeLastCap(800)
        val mergedHw = (prevHw + currentHw.keys).takeLastCap(800)

        if (!initialized) {
            prefs.edit()
                .putBoolean("initialized", true)
                .putStringSet("seen_grades", mergedGrades)
                .putStringSet("seen_hw", mergedHw)
                .apply()
            return
        }

        val newGrades = currentGrades.filterKeys { it !in prevGrades }.values.toList()
        val newHomeworks = currentHw.filterKeys { it !in prevHw }.values.toList()

        prefs.edit()
            .putStringSet("seen_grades", mergedGrades)
            .putStringSet("seen_hw", mergedHw)
            .apply()

        if (!hasPermission(context)) return
        ensureChannels(context)

        if (newGrades.isNotEmpty()) {
            postGradesNotification(context, newGrades)
        }
        if (newHomeworks.isNotEmpty()) {
            postHomeworkNotification(context, newHomeworks)
        }
        }
    }

    private fun postGradesNotification(context: Context, items: List<ActivityItem>) {
        val (title, body) = if (items.size == 1) {
            val g = items.first()
            "Новая оценка: ${g.subject} — ${g.grade}" to "${g.kind}${if (g.date.isNotBlank()) " (${g.date})" else ""}"
        } else {
            val preview = items.take(4).joinToString(", ") { "${it.subject}: ${it.grade}" }
            val extra = if (items.size > 4) " и ещё ${items.size - 4}" else ""
            "Новые оценки (${items.size})" to "$preview$extra"
        }
        showNotification(
            context = context,
            channelId = CHANNEL_GRADES,
            notificationId = 1001 + (System.currentTimeMillis() % 1000).toInt(),
            title = title,
            body = body,
        )
    }

    private fun postHomeworkNotification(context: Context, items: List<Pair<String, String>>) {
        val (title, body) = if (items.size == 1) {
            val (subject, text) = items.first()
            "Новое Д/З: $subject" to text
        } else {
            val preview = items.take(3).joinToString("; ") { "${it.first}: ${it.second.take(36)}" }
            "Новые домашние задания (${items.size})" to preview
        }
        showNotification(
            context = context,
            channelId = CHANNEL_HOMEWORK,
            notificationId = 2001 + (System.currentTimeMillis() % 1000).toInt(),
            title = title,
            body = body,
        )
    }

    private fun showNotification(
        context: Context,
        channelId: String,
        notificationId: Int,
        title: String,
        body: String,
    ) {
        if (!hasPermission(context)) return
        val launchIntent = Intent(context, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
        }
        val pendingIntent = PendingIntent.getActivity(
            context,
            notificationId,
            launchIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
        val notification = NotificationCompat.Builder(context, channelId)
            .setSmallIcon(R.drawable.ic_notification)
            .setContentTitle(title)
            .setContentText(body)
            .setStyle(NotificationCompat.BigTextStyle().bigText(body))
            .setPriority(NotificationCompat.PRIORITY_DEFAULT)
            .setAutoCancel(true)
            .setContentIntent(pendingIntent)
            .build()

        runCatching {
            NotificationManagerCompat.from(context).notify(notificationId, notification)
        }
    }

    private fun norm(s: String): String =
        s.trim().lowercase(Locale.forLanguageTag("ru")).replace(Regex("\\s+"), " ")

    private fun Set<String>.takeLastCap(limit: Int): Set<String> =
        if (size <= limit) this else toList().takeLast(limit).toSet()
}

class DiarySyncJobService : JobService() {
    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private var activeJob: Job? = null

    override fun onStartJob(params: JobParameters?): Boolean {
        val store = SessionStore(applicationContext)
        val session = store.load()
        if (session == null || !store.isNotificationsEnabled() || !DiaryNotifier.hasPermission(applicationContext)) {
            return false
        }

        activeJob = serviceScope.launch {
            try {
                val client = NetSchoolClient(session) { updated -> store.save(updated) }
                client.syncAppVersion()
                val usersRaw = client.getUsers()
                val students = SgoParser.parseUsers(usersRaw)
                val profile = students.firstOrNull { it.id == session.studentId } ?: students.firstOrNull()
                if (profile != null) {
                    val eduRaw = client.getEducation(profile.id)
                    val schoolYearId = SgoParser.parseSchoolYearId(eduRaw)
                    val subjectNames = if (schoolYearId.isNotBlank()) {
                        runCatching { SgoParser.parseSubjects(client.getSubjects(profile.id, schoolYearId)) }
                            .getOrDefault(emptyMap())
                    } else emptyMap()

                    val recentEvents = runCatching {
                        client.getRecentActivityEvents(profile.id, periodDays = 14)
                    }.getOrDefault(JSONArray())

                    val repo = SgoRepository(client)
                    val thisWeek = runCatching { repo.loadWeek(profile.id, Date()) }.getOrDefault(emptyMap())
                    val nextWeek = runCatching {
                        repo.loadWeek(profile.id, SgoRepository.shiftWeeks(Date(), 1))
                    }.getOrDefault(emptyMap())

                    val parsedMarks = SgoParser.parsePeriodEvents(recentEvents, subjectNames)
                    val feed = SgoParser.parseActivityFeed(
                        recentEventsArr = recentEvents,
                        gradeActivity = parsedMarks,
                        lessonsByDate = thisWeek + nextWeek,
                        subjectNames = subjectNames,
                    )
                    DiaryNotifier.checkAndNotify(
                        context = applicationContext,
                        studentId = profile.id,
                        activity = parsedMarks,
                        recentFeed = feed,
                        lessonsByDate = thisWeek + nextWeek,
                    )
                }
            } catch (_: Exception) {
                // Игнорируем временные сетевые ошибки в фоне
            } finally {
                jobFinished(params, false)
            }
        }
        return true
    }

    override fun onStopJob(params: JobParameters?): Boolean {
        activeJob?.cancel()
        return true
    }

    override fun onDestroy() {
        super.onDestroy()
        serviceScope.cancel()
    }
}
