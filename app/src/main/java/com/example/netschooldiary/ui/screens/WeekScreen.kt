package com.example.netschooldiary.ui.screens

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.netschooldiary.data.Lesson
import com.example.netschooldiary.data.SgoRepository
import com.example.netschooldiary.ui.components.CouiGlassBar
import com.example.netschooldiary.ui.components.DiaryPullToRefreshBox
import com.example.netschooldiary.ui.components.FaIcons
import com.example.netschooldiary.ui.components.GradeBadge
import com.example.netschooldiary.ui.components.LocalTopBarPaddingDp
import com.example.netschooldiary.ui.components.TopBar
import com.example.netschooldiary.ui.components.WhiteCard
import com.example.netschooldiary.ui.components.diaryLayerBackdrop
import com.example.netschooldiary.ui.components.rememberDiaryBackdropState
import com.example.netschooldiary.ui.theme.AppColors
import com.example.netschooldiary.ui.theme.AppText
import io.github.suqi8.coui.kmp.basic.HorizontalDivider
import io.github.suqi8.coui.kmp.squircle.SquircleShape
import kotlinx.coroutines.launch
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale

private const val WEEK_PAGE_COUNT = 53
private const val WEEK_CURRENT_INDEX = 26

private data class WeekDayEntry(
    val isoDate: String,
    val weekdayName: String,
    val shortDate: String,
)

@Composable
fun WeekScreen(
    initials: String,
    lessonsByDate: Map<String, List<Lesson>>,
    loadingWeekKeys: Set<String>,
    onBellClick: () -> Unit,
    onProfileClick: () -> Unit,
    onEnsureWeekLoaded: (Date) -> Unit,
    onLessonClick: (Lesson) -> Unit,
    showTopBar: Boolean = true,
    isRefreshing: Boolean = false,
    onRefresh: () -> Unit = {},
) {
    val currentMonday = remember { mondayOf(Date()) }
    val pagerState = rememberPagerState(initialPage = WEEK_CURRENT_INDEX, pageCount = { WEEK_PAGE_COUNT })
    val scope = rememberCoroutineScope()
    val expandedDays = remember { mutableStateMapOf<String, Boolean>() }

    val weekOffset = pagerState.currentPage - WEEK_CURRENT_INDEX
    val activeMonday = remember(weekOffset) { addWeeks(currentMonday, weekOffset) }
    val (weekTitle, weekSubtitle) = remember(weekOffset, activeMonday) {
        formatWeekHeader(weekOffset, activeMonday)
    }

    LaunchedEffect(pagerState.currentPage) {
        val targetMonday = addWeeks(currentMonday, pagerState.currentPage - WEEK_CURRENT_INDEX)
        onEnsureWeekLoaded(targetMonday)
    }

    val topBarInset = if (showTopBar) 0.dp else LocalTopBarPaddingDp.current
    val pagerBackdropState = rememberDiaryBackdropState()

    val switcherBlock: @Composable (Modifier) -> Unit = { switcherModifier ->
        CouiGlassBar(
            backdropState = pagerBackdropState,
            modifier = switcherModifier,
            cornerRadius = 28.dp,
            outSidePadding = PaddingValues(horizontal = 16.dp, vertical = 6.dp),
            contentPadding = PaddingValues(horizontal = 8.dp, vertical = 5.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                IconButton(
                    onClick = {
                        if (pagerState.currentPage > 0) {
                            scope.launch { pagerState.animateScrollToPage(pagerState.currentPage - 1) }
                        }
                    },
                    modifier = Modifier
                        .size(48.dp)
                        .testTag("prev_week_button"),
                ) {
                    Icon(
                        imageVector = FaIcons.ChevronLeft,
                        contentDescription = "Предыдущая неделя",
                        tint = AppColors.TextPrimary,
                        modifier = Modifier.size(16.dp),
                    )
                }

                Column(
                    modifier = Modifier.weight(1f),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(2.dp),
                ) {
                    Text(
                        text = weekTitle,
                        fontSize = 15.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = AppColors.TextPrimary,
                    )
                    Text(
                        text = weekSubtitle,
                        fontSize = 13.sp,
                        color = AppColors.TextSecondary,
                    )
                }

                IconButton(
                    onClick = {
                        if (pagerState.currentPage < WEEK_PAGE_COUNT - 1) {
                            scope.launch { pagerState.animateScrollToPage(pagerState.currentPage + 1) }
                        }
                    },
                    modifier = Modifier
                        .size(48.dp)
                        .testTag("next_week_button"),
                ) {
                    Icon(
                        imageVector = FaIcons.ChevronRight,
                        contentDescription = "Следующая неделя",
                        tint = AppColors.TextPrimary,
                        modifier = Modifier.size(16.dp),
                    )
                }
            }
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(AppColors.Background),
    ) {
        if (showTopBar) {
            TopBar(
                title = "Неделя",
                initials = initials,
                onBellClick = onBellClick,
                onProfileClick = onProfileClick,
            )
        }

        Box(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth(),
        ) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .diaryLayerBackdrop(pagerBackdropState)
                    .background(AppColors.Background),
            ) {
                HorizontalPager(
                    state = pagerState,
                    beyondViewportPageCount = 1,
                    modifier = Modifier
                        .fillMaxSize()
                        .testTag("week_horizontal_pager"),
                ) { page ->
                    val pageMonday = remember(page) { addWeeks(currentMonday, page - WEEK_CURRENT_INDEX) }
                    val pageMondayKey = remember(pageMonday) { SgoRepository.weekBounds(pageMonday).first }
                    val weekEntries = remember(pageMonday) { buildWeekDayEntries(pageMonday) }
                    val hasAnyLessons = weekEntries.any { !lessonsByDate[it.isoDate].isNullOrEmpty() }
                    val isPageLoading = pageMondayKey in loadingWeekKeys
                    val contentTopPadding = topBarInset + 78.dp

                    DiaryPullToRefreshBox(
                        isRefreshing = isRefreshing,
                        onRefresh = onRefresh,
                        indicatorTopPadding = topBarInset + 74.dp,
                        modifier = Modifier.fillMaxSize(),
                    ) {
                        if (isPageLoading && !hasAnyLessons) {
                            Box(
                                Modifier
                                    .fillMaxSize()
                                    .verticalScroll(rememberScrollState())
                                    .padding(top = contentTopPadding, bottom = 100.dp),
                                contentAlignment = Alignment.Center,
                            ) {
                                CircularProgressIndicator(color = AppColors.Accent)
                            }
                        } else {
                            val visibleDays = remember(weekEntries, lessonsByDate) {
                                weekEntries.filterIndexed { idx, entry ->
                                    idx < 6 || !lessonsByDate[entry.isoDate].isNullOrEmpty()
                                }
                            }
                            LazyColumn(
                                modifier = Modifier.fillMaxSize(),
                                contentPadding = PaddingValues(
                                    start = 16.dp,
                                    end = 16.dp,
                                    top = contentTopPadding,
                                    bottom = 116.dp,
                                ),
                                verticalArrangement = Arrangement.spacedBy(12.dp),
                            ) {
                                items(
                                    items = visibleDays,
                                    key = { it.isoDate },
                                    contentType = { "week_day_card" },
                                ) { day ->
                                    val dayLessons = lessonsByDate[day.isoDate].orEmpty()
                                    val expanded = expandedDays[day.isoDate] == true
                                    ExpandableWeekDayCard(
                                        day = day,
                                        lessons = dayLessons,
                                        expanded = expanded,
                                        onToggle = { expandedDays[day.isoDate] = !expanded },
                                        onLessonClick = onLessonClick,
                                    )
                                }
                            }
                        }
                    }
                }
            }

            switcherBlock(
                Modifier
                    .align(Alignment.TopCenter)
                    .padding(top = topBarInset),
            )
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun ExpandableWeekDayCard(
    day: WeekDayEntry,
    lessons: List<Lesson>,
    expanded: Boolean,
    onToggle: () -> Unit,
    onLessonClick: (Lesson) -> Unit,
) {
    val chevronRotation by animateFloatAsState(
        targetValue = if (expanded) 180f else 0f,
        animationSpec = tween(durationMillis = 160, easing = FastOutSlowInEasing),
        label = "week_chevron",
    )
    val dayGrades = remember(lessons) { lessons.mapNotNull { it.grade } }
    val timeRange = remember(lessons) {
        val firstStart = lessons.firstOrNull { it.start.isNotBlank() }?.start
        val lastEnd = lessons.lastOrNull { it.end.isNotBlank() }?.end
        if (firstStart != null && lastEnd != null) "$firstStart - $lastEnd" else ""
    }
    val lessonCountText = remember(lessons.size) { formatLessonCount(lessons.size) }

    WhiteCard(
        modifier = Modifier.testTag("week_day_card_${day.isoDate}"),
        padding = PaddingValues(horizontal = 18.dp, vertical = 16.dp),
        spacing = 12.dp,
        onClick = onToggle,
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = day.weekdayName,
                style = AppText.LessonTitle,
            )
            Text(
                text = day.shortDate,
                style = AppText.Date,
            )
        }

        HorizontalDivider(
            thickness = 0.8.dp,
            color = AppColors.Divider,
        )

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Text(
                    text = lessonCountText,
                    fontSize = 15.sp,
                    fontWeight = FontWeight.Medium,
                    color = AppColors.TextPrimary,
                )
                Icon(
                    imageVector = FaIcons.ChevronDown,
                    contentDescription = if (expanded) "Свернуть" else "Раскрыть",
                    tint = AppColors.TextPrimary,
                    modifier = Modifier
                        .size(13.dp)
                        .rotate(chevronRotation),
                )
            }

            if (timeRange.isNotBlank()) {
                Text(
                    text = timeRange,
                    fontSize = 14.sp,
                    fontWeight = FontWeight.Medium,
                    color = AppColors.TextPrimary,
                )
            }
        }

        if (dayGrades.isNotEmpty()) {
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                dayGrades.forEach { g ->
                    GradeBadge(
                        grade = g,
                        size = 40.dp,
                        corner = 13.dp,
                        textSize = 17.sp,
                    )
                }
            }
        }

        AnimatedVisibility(
            visible = expanded,
            enter = expandVertically(
                animationSpec = tween(durationMillis = 150, easing = FastOutSlowInEasing),
                expandFrom = Alignment.Top,
            ),
            exit = shrinkVertically(
                animationSpec = tween(durationMillis = 130, easing = FastOutSlowInEasing),
                shrinkTowards = Alignment.Top,
            ),
        ) {
            ExpandedLessonsBlock(
                lessons = lessons,
                onLessonClick = onLessonClick,
            )
        }
    }
}

@Composable
private fun ExpandedLessonsBlock(
    lessons: List<Lesson>,
    onLessonClick: (Lesson) -> Unit,
) {
    Column(
        modifier = Modifier.padding(top = 4.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        HorizontalDivider(
            thickness = 0.8.dp,
            color = AppColors.Divider,
        )
        if (lessons.isEmpty()) {
            Text(
                text = "В этот день уроков нет",
                style = AppText.CurrentMeta,
                modifier = Modifier.padding(vertical = 4.dp),
            )
        } else {
            lessons.forEach { lesson ->
                val sub = remember(lesson.id, lesson.start, lesson.end, lesson.room) {
                    buildString {
                        if (lesson.start.isNotBlank()) {
                            append("${lesson.start}–${lesson.end}")
                        }
                        lesson.room?.takeIf { it.isNotBlank() }?.let {
                            if (isNotEmpty()) append(" • ")
                            append("каб. $it")
                        }
                    }
                }
                WhiteCard(
                    modifier = Modifier.testTag("week_lesson_${lesson.date}_${lesson.number}"),
                    padding = PaddingValues(horizontal = 14.dp, vertical = 11.dp),
                    spacing = 0.dp,
                    cornerRadius = 16.dp,
                    containerColor = AppColors.Item,
                    onClick = { onLessonClick(lesson) },
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        Text(
                            text = "${lesson.number}",
                            style = AppText.LessonNumber,
                        )
                        Column(
                            modifier = Modifier.weight(1f),
                            verticalArrangement = Arrangement.spacedBy(2.dp),
                        ) {
                            Text(
                                text = lesson.subject,
                                style = AppText.ItemTitle,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                            if (sub.isNotBlank()) {
                                Text(
                                    text = sub,
                                    style = AppText.Date,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            }
                        }
                        if (lesson.homework != null) {
                            Box(
                                modifier = Modifier
                                    .height(24.dp)
                                    .background(AppColors.Accent, SquircleShape(50.dp))
                                    .padding(horizontal = 9.dp),
                                contentAlignment = Alignment.Center,
                            ) {
                                Text(
                                    text = "Д/З",
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = AppColors.OnAccent,
                                    maxLines = 1,
                                )
                            }
                        }
                        if (lesson.marks.isNotEmpty()) {
                            Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                                lesson.marks.take(2).forEach { m ->
                                    GradeBadge(
                                        grade = m.grade,
                                        size = 34.dp,
                                        corner = 10.dp,
                                        textSize = 15.sp,
                                    )
                                }
                            }
                        } else {
                            lesson.grade?.let { g ->
                                GradeBadge(
                                    grade = g,
                                    size = 34.dp,
                                    corner = 10.dp,
                                    textSize = 15.sp,
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

private fun mondayOf(date: Date): Date = Calendar.getInstance().apply {
    time = date
    firstDayOfWeek = Calendar.MONDAY
    set(Calendar.DAY_OF_WEEK, Calendar.MONDAY)
    set(Calendar.HOUR_OF_DAY, 12)
    set(Calendar.MINUTE, 0)
    set(Calendar.SECOND, 0)
    set(Calendar.MILLISECOND, 0)
}.time

private fun addWeeks(monday: Date, delta: Int): Date = Calendar.getInstance().apply {
    time = monday
    add(Calendar.WEEK_OF_YEAR, delta)
}.time

private fun buildWeekDayEntries(monday: Date): List<WeekDayEntry> {
    val isoFmt = SimpleDateFormat("yyyy-MM-dd", Locale.US)
    val shortFmt = SimpleDateFormat("d MMM", Locale.forLanguageTag("ru"))
    val names = listOf("Понедельник", "Вторник", "Среда", "Четверг", "Пятница", "Суббота", "Воскресенье")
    val cal = Calendar.getInstance().apply { time = monday }
    return names.map { name ->
        val entry = WeekDayEntry(
            isoDate = isoFmt.format(cal.time),
            weekdayName = name,
            shortDate = shortFmt.format(cal.time),
        )
        cal.add(Calendar.DAY_OF_YEAR, 1)
        entry
    }
}

private fun formatWeekHeader(offset: Int, monday: Date): Pair<String, String> {
    val title = when (offset) {
        0 -> "Текущая"
        1 -> "Следующая"
        -1 -> "Прошлая"
        else -> if (offset > 1) "Через $offset нед." else "${-offset} нед. назад"
    }
    val calStart = Calendar.getInstance().apply { time = monday }
    val calEnd = Calendar.getInstance().apply {
        time = monday
        add(Calendar.DAY_OF_YEAR, 6)
    }
    val monthNames = arrayOf(
        "Январь", "Февраль", "Март", "Апрель", "Май", "Июнь",
        "Июль", "Август", "Сентябрь", "Октябрь", "Ноябрь", "Декабрь",
    )
    val startDay = calStart.get(Calendar.DAY_OF_MONTH)
    val endDay = calEnd.get(Calendar.DAY_OF_MONTH)
    val m1 = calStart.get(Calendar.MONTH)
    val m2 = calEnd.get(Calendar.MONTH)
    val range = if (m1 == m2) {
        "$startDay-$endDay ${monthNames[m2]}"
    } else {
        "$startDay ${monthNames[m1]} - $endDay ${monthNames[m2]}"
    }
    return title to range
}

private fun formatLessonCount(count: Int): String {
    if (count == 0) return "Нет уроков"
    val mod100 = count % 100
    val mod10 = count % 10
    val word = when {
        mod100 in 11..14 -> "уроков"
        mod10 == 1 -> "урок"
        mod10 in 2..4 -> "урока"
        else -> "уроков"
    }
    return "$count $word"
}
