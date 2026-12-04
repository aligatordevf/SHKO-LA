package com.example.netschooldiary.ui.screens

import android.content.ClipData
import android.content.ClipboardManager
import android.widget.Toast
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.ExperimentalAnimationApi
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.netschooldiary.data.ActivityItem
import com.example.netschooldiary.data.ActivityKind
import com.example.netschooldiary.data.Announcement
import com.example.netschooldiary.data.AttendanceType
import com.example.netschooldiary.data.Lesson
import com.example.netschooldiary.data.SgoParser
import com.example.netschooldiary.data.SubjectAverage
import com.example.netschooldiary.data.UserProfile
import com.example.netschooldiary.ui.components.AttachmentsCard
import com.example.netschooldiary.ui.components.FaIcons
import com.example.netschooldiary.ui.components.GradeBadge
import com.example.netschooldiary.ui.components.WhiteCard
import com.example.netschooldiary.ui.theme.AppAccentMode
import com.example.netschooldiary.ui.theme.AppColors
import com.example.netschooldiary.ui.theme.AppText
import com.example.netschooldiary.ui.theme.AppThemeMode
import com.example.netschooldiary.ui.theme.UnboundedBlackFontFamily
import com.example.netschooldiary.ui.theme.resolveAccentColor
import com.example.netschooldiary.web.NetSchoolClient
import io.github.suqi8.coui.kmp.basic.Button
import io.github.suqi8.coui.kmp.basic.ButtonDefaults
import io.github.suqi8.coui.kmp.basic.CardListPosition
import io.github.suqi8.coui.kmp.overlay.OverlayBottomSheet
import io.github.suqi8.coui.kmp.preference.PreferenceCategory
import io.github.suqi8.coui.kmp.preference.SwitchPreference
import io.github.suqi8.coui.kmp.squircle.SquircleShape
import java.util.Locale
import kotlin.math.roundToInt

private val SheetTitle
    @Composable get() = AppText.LargeTitle.copy(fontSize = 24.sp, lineHeight = 30.sp)

private val SheetValue
    @Composable get() = AppText.ItemTitle.copy(fontSize = 15.sp)

@Composable
private fun AppSheet(
    show: Boolean,
    onDismiss: () -> Unit,
    onDismissFinished: (() -> Unit)? = null,
    content: @Composable ColumnScope.() -> Unit,
) {
    val isDark = AppColors.IsDark
    val sheetBg = if (isDark) {
        if (AppColors.Background == Color.Black) Color(0xFF0C0D11) else Color(0xFF181920)
    } else {
        Color(0xFFFFFFFF)
    }
    OverlayBottomSheet(
        show = show,
        onDismissRequest = onDismiss,
        onDismissFinished = onDismissFinished,
        backgroundColor = sheetBg,
        enableWindowDim = true,
        cornerRadius = 28.dp,
        showDragHandle = true,
        materialStroke = false,
        defaultWindowInsetsPadding = false,
        insideMargin = DpSize(0.dp, 0.dp),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = 16.dp, end = 16.dp, top = 4.dp)
                .navigationBarsPadding()
                .padding(bottom = 16.dp),
            content = content,
        )
    }
}

@Composable
private fun InfoCard(label: String, value: String, modifier: Modifier = Modifier) {
    WhiteCard(modifier, padding = PaddingValues(16.dp), spacing = 4.dp) {
        Text(label, style = AppText.Date)
        Text(value, style = SheetValue)
    }
}

@OptIn(ExperimentalAnimationApi::class)
@Composable
fun LessonSheet(
    show: Boolean,
    lesson: Lesson,
    subjectAverage: SubjectAverage?,
    client: NetSchoolClient?,
    onEnrichLesson: (suspend (Lesson) -> Lesson)? = null,
    onDismiss: () -> Unit,
    onDismissFinished: (() -> Unit)? = null,
) {
    var showHomework by remember(lesson.id) { mutableStateOf(false) }
    var resolvedLesson by remember(lesson.id, lesson.teacher, lesson.topic, lesson.homework) { mutableStateOf(lesson) }

    LaunchedEffect(show, lesson.id) {
        if (!show) return@LaunchedEffect
        val needsAttachments = resolvedLesson.homework != null && resolvedLesson.homework?.attachments.isNullOrEmpty()
        if (onEnrichLesson != null && (resolvedLesson.teacher.isNullOrBlank() || resolvedLesson.topic.isNullOrBlank() || needsAttachments)) {
            val enriched = runCatching { onEnrichLesson(resolvedLesson) }.getOrNull()
            if (enriched != null) {
                resolvedLesson = enriched
            }
        }
    }

    AppSheet(
        show = show,
        onDismiss = onDismiss,
        onDismissFinished = onDismissFinished,
    ) {
        AnimatedContent(
            targetState = showHomework,
            transitionSpec = {
                if (targetState) {
                    (slideInHorizontally { it / 3 } + fadeIn()) togetherWith (slideOutHorizontally { -it / 3 } + fadeOut())
                } else {
                    (slideInHorizontally { -it / 3 } + fadeIn()) togetherWith (slideOutHorizontally { it / 3 } + fadeOut())
                }
            },
            label = "lessonSheet",
        ) { homework ->
            if (homework && resolvedLesson.homework != null) {
                HomeworkContent(resolvedLesson, client) { showHomework = false }
            } else {
                LessonContent(resolvedLesson, subjectAverage, client) { showHomework = true }
            }
        }
    }
}

@Composable
private fun LessonContent(
    lesson: Lesson,
    subjectAverage: SubjectAverage?,
    client: NetSchoolClient?,
    onOpenHomework: () -> Unit,
) {
    val avgValue = subjectAverage?.average?.takeIf { it > 0.0 }
    val avgText = avgValue?.let { String.format(Locale.US, "%.2f", it) }
        ?: subjectAverage?.finalGrade?.takeIf { it > 0 }?.toString()
        ?: "н/оц."
    val roundedGrade = subjectAverage?.finalGrade ?: avgValue?.roundToInt() ?: 0
    val (avgBg, avgFg) = when (roundedGrade) {
        5 -> AppColors.Grade5Bg to AppColors.Grade5Fg
        4 -> AppColors.Grade4Bg to AppColors.Grade4Fg
        3 -> AppColors.Grade3Bg to AppColors.Grade3Fg
        in 1..2 -> AppColors.Grade2Bg to AppColors.Grade2Fg
        else -> AppColors.GradeNeutralBg to AppColors.GradeNeutralFg
    }
    val teacherName = lesson.teacher?.takeIf { it.isNotBlank() }
        ?: subjectAverage?.teacher?.takeIf { it.isNotBlank() }

    Column(
        modifier = Modifier
            .heightIn(max = 580.dp)
            .verticalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        WhiteCard(padding = PaddingValues(18.dp), spacing = 8.dp) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text("${lesson.number} урок", style = AppText.LessonTime)
                    Text(lesson.subject, style = SheetTitle)
                    if (lesson.start.isNotBlank()) {
                        Text("${lesson.start} – ${lesson.end}", style = AppText.CurrentMeta)
                    }
                }
                (lesson.grade ?: lesson.marks.firstOrNull()?.grade)?.let {
                    GradeBadge(it, size = 50.dp, corner = 16.dp, textSize = 22.sp)
                }
            }
        }

        lesson.attendance?.let { att ->
            InfoCard(
                label = "Посещаемость на уроке",
                value = att.reason?.takeIf { it.isNotBlank() }
                    ?.let { "${att.type.label} ($it)" }
                    ?: att.type.label,
                modifier = Modifier.fillMaxWidth(),
            )
        }

        WhiteCard(padding = PaddingValues(16.dp), spacing = 8.dp) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Text("Средний балл по предмету", style = AppText.Date)
                    subjectAverage?.finalGrade?.takeIf { it > 0 }?.let { fg ->
                        Text("Итоговая: $fg", style = AppText.CurrentMeta)
                    }
                }
                Box(
                    modifier = Modifier
                        .defaultMinSize(minWidth = 76.dp, minHeight = 38.dp)
                        .background(avgBg, SquircleShape(12.dp))
                        .padding(horizontal = 12.dp, vertical = 7.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        text = avgText,
                        fontFamily = UnboundedBlackFontFamily,
                        fontWeight = FontWeight.Black,
                        fontSize = if (avgValue != null || roundedGrade > 0) 15.sp else 12.sp,
                        color = avgFg,
                        maxLines = 1,
                    )
                }
            }
        }

        if (!lesson.room.isNullOrBlank() || !teacherName.isNullOrBlank()) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(IntrinsicSize.Max),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                lesson.room?.takeIf { it.isNotBlank() }?.let { room ->
                    WhiteCard(
                        modifier = Modifier
                            .widthIn(min = 104.dp, max = 148.dp)
                            .fillMaxHeight(),
                        padding = PaddingValues(16.dp),
                        spacing = 4.dp,
                    ) {
                        Text("Кабинет", style = AppText.Date, maxLines = 1, softWrap = false)
                        Text(room, style = SheetValue, maxLines = 2, overflow = TextOverflow.Ellipsis)
                    }
                }
                InfoCard(
                    label = "Учитель",
                    value = teacherName ?: "Не указан",
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxHeight(),
                )
            }
        } else {
            InfoCard("Учитель", "Не указан", Modifier.fillMaxWidth())
        }

        InfoCard(
            label = "Тема урока",
            value = lesson.topic?.takeIf { it.isNotBlank() } ?: "Не указана",
            modifier = Modifier.fillMaxWidth(),
        )

        lesson.homework?.let { hw ->
            WhiteCard(
                modifier = Modifier.testTag("lesson_sheet_homework_card"),
                padding = PaddingValues(18.dp),
                spacing = 10.dp,
                onClick = onOpenHomework,
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Box(
                        Modifier
                            .height(22.dp)
                            .background(AppColors.Accent, SquircleShape(50.dp))
                            .padding(horizontal = 10.dp),
                        contentAlignment = Alignment.Center,
                    ) { Text("Д/З", style = AppText.Chip.copy(color = AppColors.OnAccent)) }
                    Text(
                        "Домашнее задание",
                        style = SheetValue,
                        modifier = Modifier.weight(1f).padding(start = 10.dp),
                    )
                    Icon(
                        imageVector = FaIcons.ChevronRight,
                        contentDescription = "Открыть домашнее задание",
                        tint = AppColors.TextSecondary,
                        modifier = Modifier.size(14.dp),
                    )
                }
                Text(hw.text, style = AppText.CurrentMeta, maxLines = 4)
            }
            if (hw.attachments.isNotEmpty() && client != null) {
                AttachmentsCard(attachments = hw.attachments, client = client)
            }
        }
    }
}

@Composable
private fun HomeworkContent(lesson: Lesson, client: NetSchoolClient?, onBack: () -> Unit) {
    val hw = lesson.homework ?: return

    Column(
        modifier = Modifier
            .heightIn(max = 560.dp)
            .verticalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            IconButton(
                onClick = onBack,
                modifier = Modifier.size(48.dp).testTag("homework_back_button"),
            ) {
                Icon(
                    imageVector = FaIcons.ArrowLeft,
                    contentDescription = "Назад",
                    tint = AppColors.TextPrimary,
                    modifier = Modifier.size(18.dp),
                )
            }
            Text(lesson.subject, style = SheetTitle, modifier = Modifier.padding(start = 4.dp))
        }
        lesson.topic?.takeIf { it.isNotBlank() }?.let { InfoCard("Тема урока", it, Modifier.fillMaxWidth()) }
        if (hw.weight != null || hw.published.isNotBlank()) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(IntrinsicSize.Max),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                hw.weight?.let {
                    WhiteCard(
                        modifier = Modifier
                            .widthIn(min = 104.dp, max = 148.dp)
                            .fillMaxHeight(),
                        padding = PaddingValues(16.dp),
                        spacing = 4.dp,
                    ) {
                        Text("Вес задания", style = AppText.Date, maxLines = 1, softWrap = false)
                        Text(it.toString(), style = SheetValue, maxLines = 1)
                    }
                }
                if (hw.published.isNotBlank()) {
                    InfoCard("Опубликовано", hw.published, Modifier.weight(1f).fillMaxHeight())
                }
            }
        }
        WhiteCard(padding = PaddingValues(18.dp), spacing = 8.dp) {
            Text("Задание", style = AppText.Date)
            Text(hw.text, style = AppText.LessonTitle.copy(fontSize = 17.sp, lineHeight = 23.sp))
        }
        if (hw.attachments.isNotEmpty() && client != null) {
            AttachmentsCard(attachments = hw.attachments, client = client)
        }
    }
}

@Composable
fun MarkSheet(
    show: Boolean,
    item: ActivityItem,
    client: NetSchoolClient? = null,
    onDismiss: () -> Unit,
    onDismissFinished: (() -> Unit)? = null,
) {
    AppSheet(
        show = show,
        onDismiss = onDismiss,
        onDismissFinished = onDismissFinished,
    ) {
        Column(
            modifier = Modifier
                .heightIn(max = 580.dp)
                .verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            WhiteCard(padding = PaddingValues(20.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Text(item.date, style = AppText.Date)
                        Text(item.subject, style = SheetTitle)
                        val subtitle = when (item.activityType) {
                            ActivityKind.Grade -> item.kind
                            ActivityKind.Homework -> "Домашнее задание"
                            ActivityKind.Debt -> "Долг / не закрыто"
                        }
                        Text(subtitle, style = AppText.CurrentMeta)
                    }
                    when (item.activityType) {
                        ActivityKind.Grade -> GradeBadge(item.grade, size = 54.dp, corner = 18.dp, textSize = 24.sp)
                        ActivityKind.Homework -> Box(
                            modifier = Modifier
                                .defaultMinSize(minWidth = 58.dp, minHeight = 46.dp)
                                .background(AppColors.Accent, SquircleShape(15.dp))
                                .padding(horizontal = 12.dp),
                            contentAlignment = Alignment.Center,
                        ) {
                            Text(
                                text = "Д/З",
                                fontFamily = UnboundedBlackFontFamily,
                                fontWeight = FontWeight.Black,
                                fontSize = 14.sp,
                                color = AppColors.OnAccent,
                            )
                        }
                        ActivityKind.Debt -> Box(
                            modifier = Modifier
                                .defaultMinSize(minWidth = 68.dp, minHeight = 46.dp)
                                .background(AppColors.Grade2Bg, SquircleShape(15.dp))
                                .padding(horizontal = 12.dp),
                            contentAlignment = Alignment.Center,
                        ) {
                            Text(
                                text = "ДОЛГ",
                                fontFamily = UnboundedBlackFontFamily,
                                fontWeight = FontWeight.Black,
                                fontSize = 13.sp,
                                color = AppColors.Grade2Fg,
                            )
                        }
                    }
                }
            }
            if (item.activityType != ActivityKind.Grade) {
                InfoCard(
                    label = if (item.activityType == ActivityKind.Homework) "Задание" else "Подробности",
                    value = item.kind,
                    modifier = Modifier.fillMaxWidth(),
                )
            }
            item.weight?.let { InfoCard("Вес", it.toString(), Modifier.fillMaxWidth()) }
            item.comment?.takeIf { it.isNotBlank() && it != item.kind }?.let {
                InfoCard(
                    label = if (item.activityType == ActivityKind.Grade) "Комментарий учителя" else "Тема / описание",
                    value = it,
                    modifier = Modifier.fillMaxWidth(),
                )
            }
            if (item.attachments.isNotEmpty() && client != null) {
                AttachmentsCard(attachments = item.attachments, client = client)
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun SubjectMarksSheet(
    show: Boolean,
    subject: SubjectAverage,
    termName: String?,
    onDismiss: () -> Unit,
    onDismissFinished: (() -> Unit)? = null,
) {
    val gradeCounts = remember(subject.marks) {
        mapOf(
            2 to subject.marks.count { it.grade in 1..2 },
            3 to subject.marks.count { it.grade == 3 },
            4 to subject.marks.count { it.grade == 4 },
            5 to subject.marks.count { it.grade == 5 },
        )
    }
    val totalGrades = gradeCounts.values.sum()
    val avgValue = subject.average?.takeIf { it > 0.0 }
    val hasScore = avgValue != null || (subject.finalGrade != null && subject.finalGrade > 0)
    val avgText = avgValue?.let { String.format(Locale.US, "%.2f", it) }
        ?: subject.finalGrade?.takeIf { it > 0 }?.toString()
        ?: "н/оц."
    val roundedGrade = subject.finalGrade ?: avgValue?.roundToInt() ?: 0
    val markerColor = AppColors.TextPrimary

    // Калькулятор средневзвешенного балла (допустимые веса: 10, 15, 20, 30)
    val validExisting = remember(subject.marks) { subject.marks.filter { it.grade in 1..5 } }
    val baseWeight = remember(validExisting) {
        validExisting.sumOf { SgoParser.normalizeGradeWeight(it.weight) }
    }
    val baseWeightedSum = remember(validExisting) {
        validExisting.sumOf { it.grade.toDouble() * SgoParser.normalizeGradeWeight(it.weight) }
    }
    val baselineAvg = if (baseWeight > 0) baseWeightedSum / baseWeight else avgValue

    val simulatedMarks = remember(subject.subjectId) { mutableStateListOf<Pair<Int, Int>>() }
    var selectedWeight by remember(subject.subjectId) { mutableIntStateOf(10) }
    val addedWeight = simulatedMarks.sumOf { it.second }
    val addedSum = simulatedMarks.sumOf { it.first.toDouble() * it.second }
    val simulatedAvg: Double? = when {
        simulatedMarks.isEmpty() -> baselineAvg
        baseWeight > 0 -> (baseWeightedSum + addedSum) / (baseWeight + addedWeight)
        addedWeight > 0 -> addedSum / addedWeight
        else -> null
    }
    val delta = if (simulatedMarks.isNotEmpty() && baselineAvg != null && simulatedAvg != null) {
        simulatedAvg - baselineAvg
    } else null

    AppSheet(
        show = show,
        onDismiss = onDismiss,
        onDismissFinished = onDismissFinished,
    ) {
        Column(
            Modifier
                .heightIn(max = 600.dp)
                .verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            WhiteCard(padding = PaddingValues(18.dp), spacing = 6.dp) {
                if (!termName.isNullOrBlank()) {
                    Text(termName, style = AppText.Date)
                }
                Text(subject.subject, style = SheetTitle)
                subject.teacher?.takeIf { it.isNotBlank() }?.let {
                    Text("Учитель: $it", style = AppText.CurrentMeta)
                }
            }

            WhiteCard(padding = PaddingValues(18.dp), spacing = 12.dp) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text("Средний балл ученика", style = AppText.ItemTitle)
                    Text(
                        text = avgText,
                        fontFamily = UnboundedBlackFontFamily,
                        fontWeight = FontWeight.Black,
                        fontSize = if (hasScore) 22.sp else 16.sp,
                        color = when (roundedGrade) {
                            5 -> AppColors.Grade5Fg
                            4 -> AppColors.Grade4Fg
                            3 -> AppColors.Grade3Fg
                            in 1..2 -> AppColors.Grade2Fg
                            else -> AppColors.GradeNeutralFg
                        },
                    )
                }

                if (totalGrades > 0) {
                    val segments = listOf(
                        Triple(2, gradeCounts[2] ?: 0, AppColors.Chart2),
                        Triple(3, gradeCounts[3] ?: 0, AppColors.Chart3),
                        Triple(4, gradeCounts[4] ?: 0, AppColors.Chart4),
                        Triple(5, gradeCounts[5] ?: 0, AppColors.Chart5),
                    ).filter { it.second > 0 }

                    BoxWithConstraints(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(48.dp),
                    ) {
                        val barWidth = maxWidth
                        val avgRatio = ((avgValue ?: 0.0) - 2.0).div(3.0).coerceIn(0.0, 1.0).toFloat()

                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(42.dp)
                                .align(Alignment.Center)
                                .clip(SquircleShape(14.dp)),
                            horizontalArrangement = Arrangement.spacedBy(2.dp),
                        ) {
                            segments.forEach { (gradeVal, count, color) ->
                                Box(
                                    modifier = Modifier
                                        .weight(count.toFloat())
                                        .fillMaxHeight()
                                        .background(color),
                                    contentAlignment = Alignment.Center,
                                ) {
                                    Text(
                                        text = if (count > 1 && segments.size > 1 && count.toFloat() / totalGrades >= 0.22f) {
                                            "$gradeVal ($count)"
                                        } else {
                                            "$gradeVal"
                                        },
                                        fontFamily = UnboundedBlackFontFamily,
                                        fontWeight = FontWeight.Black,
                                        fontSize = 13.sp,
                                        color = if (gradeVal == 3 || gradeVal == 5) Color(0xFF131315) else Color.White,
                                        maxLines = 1,
                                    )
                                }
                            }
                        }

                        if (avgValue != null) {
                            val maxX = (barWidth - 4.dp).coerceAtLeast(2.dp)
                            val xOffset = (barWidth * avgRatio - 1.dp).coerceIn(2.dp, maxX)
                            Canvas(
                                modifier = Modifier
                                    .width(2.dp)
                                    .height(48.dp)
                                    .offset(x = xOffset),
                            ) {
                                drawLine(
                                    color = markerColor,
                                    start = Offset(size.width / 2f, 0f),
                                    end = Offset(size.width / 2f, size.height),
                                    strokeWidth = 2.5.dp.toPx(),
                                    pathEffect = PathEffect.dashPathEffect(floatArrayOf(8f, 6f), 0f),
                                )
                            }
                        }
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        listOf(5 to AppColors.Chart5, 4 to AppColors.Chart4, 3 to AppColors.Chart3, 2 to AppColors.Chart2)
                            .forEach { (g, c) ->
                                val cnt = gradeCounts[g] ?: 0
                                if (cnt > 0) {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(5.dp),
                                    ) {
                                        Box(
                                            Modifier
                                                .size(9.dp)
                                                .background(c, SquircleShape(3.dp))
                                        )
                                        Text("$g: $cnt", style = AppText.Date, color = AppColors.TextPrimary)
                                    }
                                }
                            }
                    }

                    Text(
                        text = "*доли оценок, образующих средний балл (всего: $totalGrades)",
                        style = AppText.Date,
                    )
                } else {
                    Text("Оценок за этот период пока нет", style = AppText.CurrentMeta)
                }
            }

            // Интерактивный калькулятор средневзвешенного балла
            WhiteCard(padding = PaddingValues(16.dp), spacing = 12.dp) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        text = "Калькулятор средневзвешенного",
                        style = AppText.ItemTitle,
                        modifier = Modifier.weight(1f),
                        maxLines = 2,
                    )
                    if (simulatedMarks.isNotEmpty()) {
                        val resetShape = SquircleShape(10.dp)
                        Box(
                            modifier = Modifier
                                .clip(resetShape)
                                .background(AppColors.Item, resetShape)
                                .clickable { simulatedMarks.clear() }
                                .padding(horizontal = 12.dp, vertical = 7.dp)
                                .testTag("calc_reset_button"),
                        ) {
                            Text(
                                text = "Сбросить",
                                fontSize = 12.sp,
                                fontWeight = FontWeight.SemiBold,
                                color = AppColors.TextSecondary,
                                maxLines = 1,
                                softWrap = false,
                            )
                        }
                    }
                }

                val simRounded = simulatedAvg?.roundToInt() ?: 0
                val simColor = when (simRounded) {
                    5 -> AppColors.Grade5Fg
                    4 -> AppColors.Grade4Fg
                    3 -> AppColors.Grade3Fg
                    in 1..2 -> AppColors.Grade2Fg
                    else -> AppColors.GradeNeutralFg
                }
                val simBg = when (simRounded) {
                    5 -> AppColors.Grade5Bg
                    4 -> AppColors.Grade4Bg
                    3 -> AppColors.Grade3Bg
                    in 1..2 -> AppColors.Grade2Bg
                    else -> AppColors.GradeNeutralBg
                }

                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(AppColors.Item, SquircleShape(16.dp))
                        .padding(horizontal = 14.dp, vertical = 12.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        Text(
                            text = if (simulatedMarks.isEmpty()) "Добавьте оценки ниже" else "Новый средний балл",
                            style = AppText.Date,
                        )
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            if (baselineAvg != null && simulatedMarks.isNotEmpty()) {
                                Text(
                                    text = "${String.format(Locale.US, "%.2f", baselineAvg)} →",
                                    style = AppText.CurrentMeta,
                                )
                            }
                            Text(
                                text = simulatedAvg?.let { String.format(Locale.US, "%.2f", it) } ?: "н/оц.",
                                fontFamily = UnboundedBlackFontFamily,
                                fontWeight = FontWeight.Black,
                                fontSize = 20.sp,
                                color = simColor,
                            )
                        }
                    }

                    delta?.let { d ->
                        val sign = if (d >= 0) "+" else ""
                        val dBg = if (d >= 0) AppColors.Grade5Bg else AppColors.Grade2Bg
                        val dFg = if (d >= 0) AppColors.Grade5Fg else AppColors.Grade2Fg
                        Box(
                            modifier = Modifier
                                .background(dBg, SquircleShape(10.dp))
                                .padding(horizontal = 10.dp, vertical = 6.dp),
                        ) {
                            Text(
                                text = "$sign${String.format(Locale.US, "%.2f", d)}",
                                fontFamily = UnboundedBlackFontFamily,
                                fontWeight = FontWeight.Black,
                                fontSize = 12.sp,
                                color = dFg,
                            )
                        }
                    } ?: Box(
                        modifier = Modifier
                            .background(simBg, SquircleShape(10.dp))
                            .padding(horizontal = 10.dp, vertical = 6.dp),
                    ) {
                        Text(
                            text = "Вес: ${baseWeight + addedWeight}",
                            fontSize = 12.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = simColor,
                        )
                    }
                }

                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text("Вес оценки", style = AppText.Date)
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        SgoParser.ALLOWED_GRADE_WEIGHTS.forEach { w ->
                            val active = w == selectedWeight
                            val wShape = SquircleShape(10.dp)
                            Box(
                                modifier = Modifier
                                    .weight(1f)
                                    .height(36.dp)
                                    .clip(wShape)
                                    .background(if (active) AppColors.Accent else AppColors.Item, wShape)
                                    .clickable { selectedWeight = w }
                                    .testTag("calc_weight_$w"),
                                contentAlignment = Alignment.Center,
                            ) {
                                Text(
                                    text = "×$w",
                                    fontSize = 13.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    color = if (active) AppColors.OnAccent else AppColors.TextSecondary,
                                )
                            }
                        }
                    }
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    listOf(2, 3, 4, 5).forEach { grade ->
                        val (bg, fg) = when (grade) {
                            5 -> AppColors.Grade5Bg to AppColors.Grade5Fg
                            4 -> AppColors.Grade4Bg to AppColors.Grade4Fg
                            3 -> AppColors.Grade3Bg to AppColors.Grade3Fg
                            else -> AppColors.Grade2Bg to AppColors.Grade2Fg
                        }
                        val gShape = SquircleShape(14.dp)
                        Box(
                            modifier = Modifier
                                .weight(1f)
                                .height(48.dp)
                                .clip(gShape)
                                .background(bg, gShape)
                                .clickable { simulatedMarks.add(grade to selectedWeight) }
                                .testTag("calc_add_grade_$grade"),
                            contentAlignment = Alignment.Center,
                        ) {
                            Text(
                                text = "+$grade",
                                fontFamily = UnboundedBlackFontFamily,
                                fontWeight = FontWeight.Black,
                                fontSize = 16.sp,
                                color = fg,
                            )
                        }
                    }
                }

                if (simulatedMarks.isNotEmpty()) {
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        simulatedMarks.forEachIndexed { idx, (grade, weight) ->
                            val (bg, fg) = when (grade) {
                                5 -> AppColors.Grade5Bg to AppColors.Grade5Fg
                                4 -> AppColors.Grade4Bg to AppColors.Grade4Fg
                                3 -> AppColors.Grade3Bg to AppColors.Grade3Fg
                                else -> AppColors.Grade2Bg to AppColors.Grade2Fg
                            }
                            val chipShape = SquircleShape(10.dp)
                            Row(
                                modifier = Modifier
                                    .height(34.dp)
                                    .clip(chipShape)
                                    .background(bg, chipShape)
                                    .clickable { simulatedMarks.removeAt(idx) }
                                    .padding(horizontal = 10.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                            ) {
                                Text(
                                    text = "$grade",
                                    fontFamily = UnboundedBlackFontFamily,
                                    fontWeight = FontWeight.Black,
                                    fontSize = 13.sp,
                                    color = fg,
                                )
                                Text(
                                    text = "×$weight  ✕",
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    color = fg,
                                )
                            }
                        }
                    }
                }
            }

            // Блок посещаемости из Сетевого города
            val att = subject.attendance
            WhiteCard(
                modifier = Modifier.testTag("subject_attendance_card"),
                padding = PaddingValues(16.dp),
                spacing = 10.dp,
            ) {
                val pct = att.attendancePercent
                val (attBg, attFg) = when {
                    att.unexcused > 0 || (pct != null && pct < 75) -> AppColors.Grade2Bg to AppColors.Grade2Fg
                    (pct != null && pct < 90) || att.totalMissed > 0 -> AppColors.Grade3Bg to AppColors.Grade3Fg
                    else -> AppColors.Grade5Bg to AppColors.Grade5Fg
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text("Посещаемость", style = AppText.ItemTitle)
                    Box(
                        modifier = Modifier
                            .background(attBg, SquircleShape(10.dp))
                            .padding(horizontal = 10.dp, vertical = 5.dp),
                    ) {
                        Text(
                            text = when {
                                pct != null -> "$pct%"
                                att.totalMissed == 0 && att.late == 0 -> "Без пропусков"
                                else -> "Пропусков: ${att.totalMissed}"
                            },
                            fontFamily = UnboundedBlackFontFamily,
                            fontWeight = FontWeight.Black,
                            fontSize = 12.sp,
                            color = attFg,
                        )
                    }
                }

                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    if (att.totalLessons > 0) {
                        AttendanceStatPill("Уроков: ${att.totalLessons}", AppColors.Item, AppColors.TextPrimary)
                    }
                    if (att.sick > 0) {
                        AttendanceStatPill("По болезни: ${att.sick}", AppColors.Grade4Bg, AppColors.Grade4Fg)
                    }
                    if (att.excused > 0) {
                        AttendanceStatPill("Уважительная причина: ${att.excused}", AppColors.Grade3Bg, AppColors.Grade3Fg)
                    }
                    if (att.unexcused > 0) {
                        AttendanceStatPill("Без уважительной причины: ${att.unexcused}", AppColors.Grade2Bg, AppColors.Grade2Fg)
                    }
                    if (att.otherAbsent > 0) {
                        AttendanceStatPill("Пропуски: ${att.otherAbsent}", AppColors.Grade2Bg, AppColors.Grade2Fg)
                    }
                    if (att.late > 0) {
                        AttendanceStatPill("Опоздания: ${att.late}", AppColors.Grade3Bg, AppColors.Grade3Fg)
                    }
                }

                if (att.records.isNotEmpty()) {
                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        att.records.forEach { rec ->
                            val (rBg, rFg) = when (rec.type) {
                                AttendanceType.Sick -> AppColors.Grade4Bg to AppColors.Grade4Fg
                                AttendanceType.Excused, AttendanceType.Late -> AppColors.Grade3Bg to AppColors.Grade3Fg
                                AttendanceType.Unexcused, AttendanceType.Absent -> AppColors.Grade2Bg to AppColors.Grade2Fg
                            }
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .background(AppColors.Item, SquircleShape(14.dp))
                                    .padding(horizontal = 12.dp, vertical = 9.dp),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                    Text(rec.date, style = AppText.Date)
                                    Text(rec.type.label, style = AppText.ItemTitle)
                                    rec.reason?.takeIf { it.isNotBlank() && !it.equals(rec.type.label, ignoreCase = true) }?.let {
                                        Text(it, style = AppText.Date)
                                    }
                                }
                                Box(
                                    modifier = Modifier
                                        .background(rBg, SquircleShape(8.dp))
                                        .padding(horizontal = 8.dp, vertical = 4.dp),
                                ) {
                                    Text(
                                        text = rec.type.shortCode,
                                        fontFamily = UnboundedBlackFontFamily,
                                        fontWeight = FontWeight.Black,
                                        fontSize = 11.sp,
                                        color = rFg,
                                    )
                                }
                            }
                        }
                    }
                } else if (att.totalMissed == 0 && att.late == 0) {
                    Text(
                        text = if (att.totalLessons > 0) {
                            "Проведено уроков: ${att.totalLessons}. Пропусков и опозданий не зафиксировано."
                        } else {
                            "Пропусков и опозданий за этот период не зафиксировано."
                        },
                        style = AppText.CurrentMeta,
                    )
                }
            }

            if (subject.marks.isNotEmpty()) {
                WhiteCard(padding = PaddingValues(16.dp), spacing = 10.dp) {
                    Text("Оценки за период (${subject.marks.size})", style = AppText.ItemTitle)
                    subject.marks.forEach { m ->
                        val fullKind = SgoParser.expandAssignmentTypeName(m.kind) ?: m.kind
                        val normWeight = SgoParser.normalizeGradeWeight(m.weight)
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .background(AppColors.Item, SquircleShape(16.dp))
                                .padding(horizontal = 14.dp, vertical = 11.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.dp),
                        ) {
                            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                                Text(m.date, style = AppText.Date)
                                Text(fullKind, style = AppText.ItemTitle)
                                Text("Вес: $normWeight", style = AppText.Date)
                                m.comment?.takeIf { it.isNotBlank() && !it.equals(fullKind, ignoreCase = true) }?.let {
                                    Text(it, style = AppText.Date)
                                }
                            }
                            GradeBadge(m.grade)
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun AttendanceStatPill(text: String, bg: Color, fg: Color) {
    Box(
        modifier = Modifier
            .background(bg, SquircleShape(10.dp))
            .padding(horizontal = 10.dp, vertical = 6.dp),
    ) {
        Text(
            text = text,
            fontSize = 12.sp,
            fontWeight = FontWeight.SemiBold,
            color = fg,
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun ProfileSheet(
    show: Boolean,
    profile: UserProfile,
    students: List<UserProfile>,
    themeMode: AppThemeMode,
    accentMode: AppAccentMode,
    glassEffectEnabled: Boolean = true,
    notificationsEnabled: Boolean = true,
    hasNotificationPermission: Boolean = true,
    onSelectTheme: (AppThemeMode) -> Unit,
    onSelectAccent: (AppAccentMode) -> Unit,
    onToggleGlassEffect: (Boolean) -> Unit = {},
    onToggleNotifications: (Boolean) -> Unit = {},
    onSwitchStudent: (String) -> Unit,
    onRefresh: () -> Unit,
    onShowDebug: () -> Unit,
    onLogout: () -> Unit,
    onDismiss: () -> Unit,
    onDismissFinished: (() -> Unit)? = null,
) {
    val (materialYouPreview, _) = resolveAccentColor(themeMode, AppAccentMode.MaterialYou)

    AppSheet(
        show = show,
        onDismiss = onDismiss,
        onDismissFinished = onDismissFinished,
    ) {
        Column(
            Modifier
                .heightIn(max = 600.dp)
                .verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            WhiteCard(padding = PaddingValues(18.dp), spacing = 4.dp) {
                Text("Профиль", style = AppText.Date)
                Text("${profile.lastName} ${profile.firstName}".trim(), style = SheetTitle)
            }

            PreferenceCategory(
                title = "Оформление",
                insideMargin = PaddingValues(horizontal = 4.dp, vertical = 2.dp),
            )

            WhiteCard(padding = PaddingValues(16.dp), spacing = 10.dp) {
                Text("Тема", style = AppText.ItemTitle)
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(AppColors.Item, SquircleShape(16.dp))
                        .padding(4.dp),
                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    AppThemeMode.entries.forEach { mode ->
                        val active = mode == themeMode
                        val segShape = SquircleShape(16.dp)
                        Box(
                            modifier = Modifier
                                .weight(1f)
                                .height(44.dp)
                                .clip(segShape)
                                .background(if (active) AppColors.Accent else Color.Transparent, segShape)
                                .clickable { onSelectTheme(mode) }
                                .padding(horizontal = 6.dp)
                                .testTag("theme_option_${mode.id}"),
                            contentAlignment = Alignment.Center,
                        ) {
                            Text(
                                text = mode.label,
                                fontSize = 13.sp,
                                fontWeight = if (active) FontWeight.SemiBold else FontWeight.Medium,
                                color = if (active) AppColors.OnAccent else AppColors.TextSecondary,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                    }
                }
            }

            WhiteCard(padding = PaddingValues(16.dp), spacing = 10.dp) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text("Акцентный цвет", style = AppText.ItemTitle)
                    Text(accentMode.label, style = AppText.Date)
                }

                val myActive = accentMode == AppAccentMode.MaterialYou
                val myShape = SquircleShape(16.dp)
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(48.dp)
                        .clip(myShape)
                        .background(if (myActive) AppColors.AccentSoft else AppColors.Item, myShape)
                        .then(
                            if (myActive) Modifier.border(1.5.dp, AppColors.Accent, myShape)
                            else Modifier
                        )
                        .clickable { onSelectAccent(AppAccentMode.MaterialYou) }
                        .padding(horizontal = 14.dp)
                        .testTag("accent_option_material_you"),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    Box(
                        modifier = Modifier
                            .size(20.dp)
                            .background(materialYouPreview, CircleShape)
                            .border(1.5.dp, AppColors.TextPrimary.copy(alpha = 0.25f), CircleShape),
                    )
                    Text(
                        text = "Динамический цвет (цвет системы)",
                        fontSize = 14.sp,
                        fontWeight = if (myActive) FontWeight.SemiBold else FontWeight.Medium,
                        color = AppColors.TextPrimary,
                        modifier = Modifier.weight(1f),
                    )
                    if (myActive) {
                        Box(
                            modifier = Modifier
                                .size(8.dp)
                                .background(AppColors.Accent, CircleShape),
                        )
                    }
                }

                FlowRow(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    AppAccentMode.entries.filter { it != AppAccentMode.MaterialYou }.forEach { mode ->
                        val active = mode == accentMode
                        val (swatch, _) = resolveAccentColor(themeMode, mode)
                        val swatchOuter = SquircleShape(16.dp)
                        val swatchInner = SquircleShape(12.dp)
                        Box(
                            modifier = Modifier
                                .size(48.dp)
                                .clip(swatchOuter)
                                .background(if (active) swatch.copy(alpha = 0.22f) else Color.Transparent, swatchOuter)
                                .clickable { onSelectAccent(mode) }
                                .testTag("accent_option_${mode.id}"),
                            contentAlignment = Alignment.Center,
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(34.dp)
                                    .background(swatch, swatchInner)
                                    .then(
                                        if (active) Modifier.border(2.5.dp, AppColors.TextPrimary, swatchInner)
                                        else Modifier.border(1.dp, AppColors.Divider, swatchInner)
                                    ),
                            )
                        }
                    }
                }
            }

            SwitchPreference(
                checked = glassEffectEnabled,
                onCheckedChange = onToggleGlassEffect,
                title = "Стеклянный эффект",
                summary = if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.TIRAMISU) {
                    "Размытие верхних и нижних панелей ColorOS"
                } else {
                    "Требуется Android 13 или выше"
                },
                cardListPosition = CardListPosition.Full,
                modifier = Modifier.testTag("glass_effect_switch"),
            )

            PreferenceCategory(
                title = "Уведомления",
                insideMargin = PaddingValues(horizontal = 4.dp, vertical = 2.dp),
            )

            SwitchPreference(
                checked = notificationsEnabled && hasNotificationPermission,
                onCheckedChange = { checked -> onToggleNotifications(checked) },
                title = "Уведомления о Д/З и оценках",
                summary = when {
                    !notificationsEnabled -> "Выключены"
                    !hasNotificationPermission -> "Нажмите, чтобы разрешить уведомления"
                    else -> "Фоновая проверка каждые 30 мин"
                },
                cardListPosition = CardListPosition.Full,
                modifier = Modifier.testTag("notifications_switch"),
            )

            if (students.size > 1) {
                PreferenceCategory(
                    title = "Ученики",
                    insideMargin = PaddingValues(horizontal = 4.dp, vertical = 2.dp),
                )
                WhiteCard(padding = PaddingValues(16.dp), spacing = 8.dp) {
                    students.forEach { st ->
                        val active = st.id == profile.id
                        WhiteCard(
                            padding = PaddingValues(horizontal = 16.dp, vertical = 12.dp),
                            spacing = 0.dp,
                            cornerRadius = 14.dp,
                            containerColor = if (active) AppColors.Accent else AppColors.Item,
                            onClick = {
                                onSwitchStudent(st.id)
                                onDismiss()
                            },
                        ) {
                            Text(
                                text = "${st.lastName} ${st.firstName}".trim(),
                                style = AppText.ItemTitle,
                                color = if (active) AppColors.OnAccent else AppColors.TextPrimary,
                            )
                        }
                    }
                }
            }

            WhiteCard(padding = PaddingValues(16.dp), spacing = 10.dp) {
                Button(
                    onClick = {
                        onRefresh()
                        onDismiss()
                    },
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("refresh_data_button"),
                    cornerRadius = 16.dp,
                    colors = ButtonDefaults.buttonColorsPrimary(
                        color = AppColors.Accent,
                        contentColor = AppColors.OnAccent,
                    ),
                ) {
                    Icon(
                        imageVector = FaIcons.Sync,
                        contentDescription = null,
                        tint = AppColors.OnAccent,
                        modifier = Modifier.size(16.dp),
                    )
                    Spacer(Modifier.size(8.dp))
                    Text(
                        text = "Обновить данные из СГО",
                        fontWeight = FontWeight.SemiBold,
                        color = AppColors.OnAccent,
                    )
                }

                Button(
                    onClick = {
                        onDismiss()
                        onShowDebug()
                    },
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("show_debug_button"),
                    cornerRadius = 16.dp,
                    colors = ButtonDefaults.buttonColors(
                        color = AppColors.Item,
                        contentColor = AppColors.TextSecondary,
                    ),
                ) {
                    Text(
                        text = "Ответы сервера (отладка)",
                        fontWeight = FontWeight.Medium,
                        color = AppColors.TextSecondary,
                    )
                }

                Button(
                    onClick = {
                        onDismiss()
                        onLogout()
                    },
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("logout_button"),
                    cornerRadius = 16.dp,
                    colors = ButtonDefaults.buttonColors(
                        color = AppColors.Grade2Bg,
                        contentColor = AppColors.Grade2Fg,
                    ),
                ) {
                    Text(
                        text = "Выйти из аккаунта",
                        color = AppColors.Grade2Fg,
                        fontWeight = FontWeight.SemiBold,
                    )
                }
            }
        }
    }
}

@Composable
fun AnnouncementsSheet(
    show: Boolean,
    items: List<Announcement>,
    onDismiss: () -> Unit,
) {
    AppSheet(show = show, onDismiss = onDismiss) {
        Column(
            Modifier
                .heightIn(max = 540.dp)
                .verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Text("Объявления", style = SheetTitle)
            if (items.isEmpty()) {
                InfoCard("Пусто", "Школьных объявлений пока нет", Modifier.fillMaxWidth())
            } else {
                items.forEach { a ->
                    WhiteCard(padding = PaddingValues(16.dp), spacing = 6.dp) {
                        if (a.date.isNotBlank()) Text(a.date, style = AppText.Date)
                        Text(a.title, style = SheetValue)
                        Text(a.text, style = AppText.CurrentMeta)
                        a.author?.takeIf { it.isNotBlank() }?.let { Text(it, style = AppText.Date) }
                    }
                }
            }
        }
    }
}

@Composable
fun DebugLogSheet(
    show: Boolean,
    text: String,
    onDismiss: () -> Unit,
) {
    val context = LocalContext.current
    AppSheet(show = show, onDismiss = onDismiss) {
        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Text("Ответы сервера", style = SheetTitle, modifier = Modifier.weight(1f))
                Button(
                    onClick = {
                        val cm = context.getSystemService(ClipboardManager::class.java)
                        cm?.setPrimaryClip(ClipData.newPlainText("server_log", text))
                        Toast.makeText(context, "Скопировано", Toast.LENGTH_SHORT).show()
                    },
                    cornerRadius = 12.dp,
                    colors = ButtonDefaults.buttonColors(
                        color = AppColors.Item,
                        contentColor = AppColors.TextPrimary,
                    ),
                    insideMargin = PaddingValues(horizontal = 14.dp, vertical = 8.dp),
                ) {
                    Text("Копировать", fontSize = 13.sp, fontWeight = FontWeight.Medium, color = AppColors.TextPrimary)
                }
            }
            WhiteCard(
                Modifier
                    .heightIn(max = 420.dp)
                    .verticalScroll(rememberScrollState()),
                padding = PaddingValues(14.dp),
            ) {
                Text(text.ifBlank { "Лог пока пуст" }, fontSize = 11.sp, color = AppColors.TextSecondary)
            }
        }
    }
}
