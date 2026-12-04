package com.example.netschooldiary.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.defaultMinSize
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
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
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

private const val DAY_PAGE_COUNT = 365
private const val DAY_TODAY_INDEX = 182

@Composable
fun DayScreen(
    initials: String,
    selectedDateIso: String,
    lessonsByDate: Map<String, List<Lesson>>,
    loadingWeekKeys: Set<String>,
    onBellClick: () -> Unit,
    onProfileClick: () -> Unit,
    onSelectDate: (String) -> Unit,
    onEnsureWeekLoaded: (Date) -> Unit,
    onLessonClick: (Lesson) -> Unit,
    showTopBar: Boolean = true,
    isRefreshing: Boolean = false,
    onRefresh: () -> Unit = {},
) {
    val todayMidnight = remember { startOfDay(Date()) }
    val initialPage = remember(selectedDateIso) {
        (DAY_TODAY_INDEX + daysBetween(todayMidnight, parseIsoDate(selectedDateIso) ?: todayMidnight))
            .coerceIn(0, DAY_PAGE_COUNT - 1)
    }
    val pagerState = rememberPagerState(initialPage = initialPage, pageCount = { DAY_PAGE_COUNT })
    val scope = rememberCoroutineScope()

    val currentDate = remember(pagerState.currentPage) {
        addDays(todayMidnight, pagerState.currentPage - DAY_TODAY_INDEX)
    }
    val (titleLabel, dateLabel) = remember(currentDate, todayMidnight) {
        formatDayHeader(currentDate, todayMidnight)
    }

    LaunchedEffect(pagerState.currentPage) {
        val date = addDays(todayMidnight, pagerState.currentPage - DAY_TODAY_INDEX)
        val iso = formatIso(date)
        if (iso != selectedDateIso) {
            onSelectDate(iso)
        }
        onEnsureWeekLoaded(date)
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
                        .testTag("prev_day_button"),
                ) {
                    Icon(
                        imageVector = FaIcons.ChevronLeft,
                        contentDescription = "Предыдущий день",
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
                        text = titleLabel,
                        fontSize = 15.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = AppColors.TextPrimary,
                    )
                    Text(
                        text = dateLabel,
                        fontSize = 13.sp,
                        color = AppColors.TextSecondary,
                    )
                }

                IconButton(
                    onClick = {
                        if (pagerState.currentPage < DAY_PAGE_COUNT - 1) {
                            scope.launch { pagerState.animateScrollToPage(pagerState.currentPage + 1) }
                        }
                    },
                    modifier = Modifier
                        .size(48.dp)
                        .testTag("next_day_button"),
                ) {
                    Icon(
                        imageVector = FaIcons.ChevronRight,
                        contentDescription = "Следующий день",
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
                title = "День",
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
                        .testTag("day_horizontal_pager"),
                ) { page ->
                    val pageDate = remember(page) { addDays(todayMidnight, page - DAY_TODAY_INDEX) }
                    val pageIso = remember(pageDate) { formatIso(pageDate) }
                    val pageMondayKey = remember(pageDate) { SgoRepository.weekBounds(pageDate).first }
                    val lessons = lessonsByDate[pageIso].orEmpty()
                    val isPageLoading = pageMondayKey in loadingWeekKeys
                    val contentTopPadding = topBarInset + 78.dp

                    DiaryPullToRefreshBox(
                        isRefreshing = isRefreshing,
                        onRefresh = onRefresh,
                        indicatorTopPadding = topBarInset + 74.dp,
                        modifier = Modifier.fillMaxSize(),
                    ) {
                        if (isPageLoading && lessons.isEmpty()) {
                            Box(
                                Modifier
                                    .fillMaxSize()
                                    .verticalScroll(rememberScrollState())
                                    .padding(top = contentTopPadding, bottom = 100.dp),
                                contentAlignment = Alignment.Center,
                            ) {
                                CircularProgressIndicator(color = AppColors.Accent)
                            }
                        } else if (lessons.isEmpty()) {
                            Box(
                                Modifier
                                    .fillMaxSize()
                                    .verticalScroll(rememberScrollState())
                                    .padding(start = 24.dp, end = 24.dp, top = contentTopPadding, bottom = 100.dp),
                                contentAlignment = Alignment.Center,
                            ) {
                                WhiteCard(padding = PaddingValues(22.dp)) {
                                    Text("Выходной или уроков нет", style = AppText.LessonTitle)
                                    Text(
                                        "Проведите влево или вправо, чтобы переключить день.",
                                        style = AppText.CurrentMeta,
                                    )
                                }
                            }
                        } else {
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
                                    items = lessons,
                                    key = { l -> "${l.date}_${l.id}_${l.number}" },
                                ) { lesson ->
                                    DayLessonCard(
                                        lesson = lesson,
                                        onClick = { onLessonClick(lesson) },
                                        modifier = Modifier.testTag("lesson_card_${lesson.date}_${lesson.number}"),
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
private fun DayLessonCard(
    lesson: Lesson,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val hwPreview = lesson.homework?.text?.takeIf { it.isNotBlank() }

    val chips = buildList {
        if (lesson.homework != null) add("Д/З")
        if (lesson.marks.isNotEmpty()) {
            lesson.marks.map { shortDayChipLabel(it.kind) }.distinct().forEach { shortKind ->
                if (shortKind.isNotBlank() && shortKind != "Д/З") add(shortKind)
            }
        } else {
            lesson.gradeKind
                ?.let(::shortDayChipLabel)
                ?.takeIf { it.isNotBlank() && it != "Д/З" }
                ?.let { add(it) }
        }
    }

    WhiteCard(
        modifier = modifier,
        padding = PaddingValues(horizontal = 18.dp, vertical = 16.dp),
        spacing = 12.dp,
        onClick = onClick,
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(
                    text = lesson.subject,
                    style = AppText.LessonTitle,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                if (hwPreview != null) {
                    Text(
                        text = hwPreview,
                        style = AppText.ItemSubtitle,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
            if (lesson.marks.isNotEmpty()) {
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    lesson.marks.take(3).forEach { m ->
                        GradeBadge(
                            grade = m.grade,
                            size = 40.dp,
                            corner = 13.dp,
                            textSize = 18.sp,
                        )
                    }
                }
            } else {
                lesson.grade?.let { g ->
                    GradeBadge(
                        grade = g,
                        size = 40.dp,
                        corner = 13.dp,
                        textSize = 18.sp,
                    )
                }
            }
        }

        HorizontalDivider(
            thickness = 0.8.dp,
            color = AppColors.Divider,
        )

        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            FlowRow(
                modifier = Modifier.weight(1f),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                chips.forEach { label ->
                    val isHwChip = label == "Д/З"
                    val chipShape = SquircleShape(50.dp)
                    Box(
                        modifier = Modifier
                            .defaultMinSize(minHeight = 24.dp)
                            .clip(chipShape)
                            .background(if (isHwChip) AppColors.Accent else AppColors.ChipBg, chipShape)
                            .padding(horizontal = 12.dp, vertical = 4.dp),
                        contentAlignment = Alignment.Center,
                    ) {
                        Text(
                            text = label,
                            style = AppText.Chip,
                            color = if (isHwChip) AppColors.OnAccent else AppColors.ChipFg,
                        )
                    }
                }
                if (chips.isEmpty()) {
                    Text(
                        text = "${lesson.number} урок",
                        style = AppText.Date,
                    )
                }
            }

            if (lesson.start.isNotBlank()) {
                val roomText = lesson.room?.takeIf { it.isNotBlank() }?.let { " • $it" }.orEmpty()
                Text(
                    text = "${lesson.start}–${lesson.end}$roomText",
                    style = AppText.Date,
                )
            }
        }
    }
}

private fun startOfDay(date: Date): Date = Calendar.getInstance().apply {
    time = date
    set(Calendar.HOUR_OF_DAY, 12)
    set(Calendar.MINUTE, 0)
    set(Calendar.SECOND, 0)
    set(Calendar.MILLISECOND, 0)
}.time

private fun addDays(base: Date, delta: Int): Date = Calendar.getInstance().apply {
    time = base
    add(Calendar.DAY_OF_YEAR, delta)
}.time

private fun parseIsoDate(iso: String): Date? = runCatching {
    SimpleDateFormat("yyyy-MM-dd", Locale.US).parse(iso)?.let(::startOfDay)
}.getOrNull()

private fun formatIso(date: Date): String = SimpleDateFormat("yyyy-MM-dd", Locale.US).format(date)

private fun daysBetween(from: Date, to: Date): Int {
    val diffMs = to.time - from.time
    return Math.round(diffMs / 86_400_000.0).toInt()
}

private fun formatDayHeader(date: Date, today: Date): Pair<String, String> {
    val diff = daysBetween(today, date)
    val ru = Locale.forLanguageTag("ru")
    val top = when (diff) {
        0 -> "Сегодня"
        1 -> "Завтра"
        -1 -> "Вчера"
        else -> SimpleDateFormat("EEEE", ru).format(date).replaceFirstChar { it.uppercaseChar() }
    }
    val bottom = SimpleDateFormat("d MMMM", ru).format(date)
    return top to bottom
}

private fun shortDayChipLabel(typeName: String): String {
    val clean = typeName.trim()
    val low = clean.lowercase()
    return when {
        low.isBlank() -> ""
        low == "д/з" || low.contains("домашн") -> "Д/З"
        low == "с/р" || low.contains("самостоятельн") -> "С/Р"
        low == "к/р" || low.contains("контрольн") -> "К/Р"
        low == "п/р" || low.contains("практическ") -> "П/Р"
        low == "л/р" || low.contains("лабораторн") -> "Л/Р"
        low.contains("провероч") -> "Пров."
        low.contains("тест") -> "Тест"
        low.contains("диктант") -> "Диктант"
        low.contains("сочинен") -> "Сочин."
        low.contains("изложен") -> "Излож."
        low.contains("устн") || low.contains("ответ на уроке") -> "Устно"
        low.contains("проект") -> "Проект"
        low.contains("реферат") -> "Реферат"
        low.contains("доклад") -> "Доклад"
        low.contains("зачет") || low.contains("зачёт") -> "Зачёт"
        low.contains("работа на уроке") -> "На уроке"
        clean.length <= 12 -> clean
        else -> clean.take(10).trimEnd() + "…"
    }
}
