package com.example.netschooldiary.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.netschooldiary.data.ActivityItem
import com.example.netschooldiary.data.ActivityKind
import com.example.netschooldiary.data.NowLesson
import com.example.netschooldiary.ui.components.DiaryPullToRefreshBox
import com.example.netschooldiary.ui.components.FaIcons
import com.example.netschooldiary.ui.components.GradeBadge
import com.example.netschooldiary.ui.components.LocalTopBarPaddingDp
import com.example.netschooldiary.ui.components.OutlinedSubjectText
import com.example.netschooldiary.ui.components.TopBar
import com.example.netschooldiary.ui.components.WhiteCard
import com.example.netschooldiary.ui.theme.AppColors
import com.example.netschooldiary.ui.theme.AppText
import com.example.netschooldiary.ui.theme.SubjectCardPalette
import com.example.netschooldiary.ui.theme.SubjectPalettes
import com.example.netschooldiary.ui.theme.UnboundedBlackFontFamily
import io.github.suqi8.coui.kmp.squircle.SquircleShape
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

private enum class ActivityFilter(val label: String) {
    All("Все"),
    Grade("Оценки"),
    Homework("Домашняя работа"),
    Debt("Долги"),
}

@Composable
fun HomeScreen(
    userName: String,
    initials: String,
    now: NowLesson?,
    activity: List<ActivityItem>,
    onBellClick: () -> Unit,
    onProfileClick: () -> Unit,
    onMarkClick: (ActivityItem) -> Unit,
    showTopBar: Boolean = true,
    isRefreshing: Boolean = false,
    onRefresh: () -> Unit = {},
) {
    val palette = remember(now?.subject) {
        if (now != null) SubjectPalettes.forSubject(now.subject) else SubjectPalettes.Idle
    }
    val todaySubtitle = remember {
        SimpleDateFormat("EEEE, d MMMM", Locale.forLanguageTag("ru"))
            .format(Date())
            .lowercase()
    }
    val glowAlphaTop = if (AppColors.IsDark) 0.24f else 0.14f
    val glowAlphaMid = if (AppColors.IsDark) 0.08f else 0.04f

    var selectedFilter by rememberSaveable { mutableStateOf(ActivityFilter.All) }
    val debtCount = remember(activity) { activity.count { it.activityType == ActivityKind.Debt } }
    val filteredActivity = remember(activity, selectedFilter) {
        when (selectedFilter) {
            ActivityFilter.All -> activity
            ActivityFilter.Grade -> activity.filter { it.activityType == ActivityKind.Grade }
            ActivityFilter.Homework -> activity.filter { it.activityType == ActivityKind.Homework }
            ActivityFilter.Debt -> activity.filter { it.activityType == ActivityKind.Debt }
        }
    }

    val topBarInset = if (showTopBar) 0.dp else LocalTopBarPaddingDp.current

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(AppColors.Background)
            .background(
                Brush.verticalGradient(
                    colorStops = arrayOf(
                        0.0f to palette.ambientGlow.copy(alpha = glowAlphaTop),
                        0.36f to palette.ambientGlow.copy(alpha = glowAlphaMid),
                        0.68f to AppColors.Background,
                    )
                )
            ),
    ) {
        if (showTopBar) {
            TopBar(
                title = "Привет, $userName!",
                subtitle = todaySubtitle,
                initials = initials,
                onBellClick = onBellClick,
                onProfileClick = onProfileClick,
            )
        }

        DiaryPullToRefreshBox(
            isRefreshing = isRefreshing,
            onRefresh = onRefresh,
            indicatorTopPadding = topBarInset + 6.dp,
            modifier = Modifier.weight(1f).fillMaxWidth(),
        ) {
            LazyColumn(
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(
                    start = 16.dp,
                    end = 16.dp,
                    top = topBarInset + 10.dp,
                    bottom = 116.dp,
                ),
                verticalArrangement = Arrangement.spacedBy(18.dp),
            ) {
            item(key = "now_hero") {
                NowHeroCard(
                    now = now,
                    palette = palette,
                )
            }

            item(key = "recent_activity_card") {
                WhiteCard(
                    padding = PaddingValues(16.dp),
                    spacing = 12.dp,
                ) {
                    Text(
                        text = "Активность",
                        style = AppText.CardLabel,
                        modifier = Modifier.padding(horizontal = 2.dp),
                    )

                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        ActivityFilter.entries.forEach { filter ->
                            val active = filter == selectedFilter
                            val pillLabel = if (filter == ActivityFilter.Debt && debtCount > 0) {
                                "${filter.label} · $debtCount"
                            } else {
                                filter.label
                            }
                            val bg = when {
                                active && filter == ActivityFilter.Debt -> AppColors.Grade2Bg
                                active -> AppColors.Accent
                                else -> AppColors.Item
                            }
                            val fg = when {
                                active && filter == ActivityFilter.Debt -> AppColors.Grade2Fg
                                active -> AppColors.OnAccent
                                else -> AppColors.TextSecondary
                            }
                            val pillShape = SquircleShape(50.dp)
                            Row(
                                modifier = Modifier
                                    .height(36.dp)
                                    .clip(pillShape)
                                    .background(bg, pillShape)
                                    .clickable { selectedFilter = filter }
                                    .padding(horizontal = 13.dp)
                                    .testTag("activity_filter_${filter.name.lowercase()}"),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                            ) {
                                if (!active && filter == ActivityFilter.Debt && debtCount > 0) {
                                    Box(
                                        Modifier
                                            .size(6.dp)
                                            .background(AppColors.Grade2Fg, CircleShape)
                                    )
                                }
                                Text(
                                    text = pillLabel,
                                    fontSize = 12.sp,
                                    fontWeight = if (active) FontWeight.SemiBold else FontWeight.Medium,
                                    color = fg,
                                    maxLines = 1,
                                )
                            }
                        }
                    }

                    if (filteredActivity.isEmpty()) {
                        val emptyText = when (selectedFilter) {
                            ActivityFilter.All -> "Пока нет недавней активности"
                            ActivityFilter.Grade -> "Пока нет новых оценок"
                            ActivityFilter.Homework -> "Нет недавних домашних заданий"
                            ActivityFilter.Debt -> "Долгов нет — так держать!"
                        }
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .background(AppColors.Item, SquircleShape(18.dp))
                                .padding(18.dp),
                        ) {
                            Text(emptyText, style = AppText.CurrentMeta)
                        }
                    } else {
                        val maxItems = if (selectedFilter == ActivityFilter.All) 65 else 100
                        Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                            filteredActivity.take(maxItems).forEach { item ->
                                ActivityRow(
                                    item = item,
                                    onClick = { onMarkClick(item) },
                                )
                            }
                        }
                    }
                }
            }
        }
        }
    }
}

@Composable
private fun NowHeroCard(
    now: NowLesson?,
    palette: SubjectCardPalette,
    modifier: Modifier = Modifier,
) {
    Box(
        modifier = modifier
            .fillMaxWidth()
            .background(
                brush = Brush.linearGradient(
                    colors = listOf(palette.start, palette.end),
                    start = Offset(0f, 320f),
                    end = Offset(900f, 0f),
                ),
                shape = SquircleShape(26.dp),
            )
            .padding(horizontal = 20.dp, vertical = 18.dp)
            .testTag("now_hero_card"),
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(18.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = "Сейчас идет:",
                    fontSize = 14.sp,
                    fontWeight = FontWeight.Medium,
                    color = Color.White.copy(alpha = 0.92f),
                )
                now?.number?.let { num ->
                    Box(
                        modifier = Modifier
                            .background(Color.White.copy(alpha = 0.16f), SquircleShape(10.dp))
                            .padding(horizontal = 10.dp, vertical = 4.dp),
                    ) {
                        Text(
                            text = "$num урок",
                            fontSize = 12.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = Color.White.copy(alpha = 0.95f),
                        )
                    }
                }
            }

            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                OutlinedSubjectText(
                    text = now?.subject ?: "Ничего",
                    style = AppText.CurrentSubject,
                    strokeColor = palette.accentStroke,
                    strokeWidthDp = 4.dp,
                )
                Text(
                    text = if (now != null) "${now.time} • ${now.room}" else "время отдохнуть",
                    fontSize = 14.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = Color.White.copy(alpha = 0.92f),
                )
            }
        }
    }
}

@Composable
private fun ActivityRow(
    item: ActivityItem,
    modifier: Modifier = Modifier,
    onClick: () -> Unit,
) {
    Column(modifier, verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Text(
            text = item.date,
            style = AppText.Date,
            modifier = Modifier.padding(horizontal = 4.dp),
        )
        WhiteCard(
            modifier = Modifier.testTag("activity_item_${item.subject}"),
            padding = PaddingValues(horizontal = 16.dp, vertical = 13.dp),
            spacing = 0.dp,
            cornerRadius = 18.dp,
            containerColor = AppColors.Item,
            onClick = onClick,
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text(
                        text = item.subject,
                        style = AppText.ItemTitle,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Text(
                        text = item.kind,
                        style = AppText.ItemSubtitle,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                    )
                    if (item.activityType == ActivityKind.Grade && item.averageAfter != null) {
                        val before = item.averageBefore
                        val after = item.averageAfter
                        val deltaBg = when {
                            before == null -> AppColors.AccentSoft
                            after > before + 0.004 -> AppColors.Grade5Bg
                            after < before - 0.004 -> AppColors.Grade2Bg
                            else -> AppColors.Card
                        }
                        val deltaFg = when {
                            before == null -> AppColors.Accent
                            after > before + 0.004 -> AppColors.Grade5Fg
                            after < before - 0.004 -> AppColors.Grade2Fg
                            else -> AppColors.TextSecondary
                        }
                        Row(
                            modifier = Modifier
                                .padding(top = 2.dp)
                                .background(deltaBg, SquircleShape(10.dp))
                                .padding(horizontal = 9.dp, vertical = 4.dp)
                                .testTag("activity_avg_delta"),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(5.dp),
                        ) {
                            Text(
                                text = before?.let { String.format(Locale.US, "%.2f", it) } ?: "—",
                                fontSize = 12.sp,
                                fontWeight = FontWeight.SemiBold,
                                color = deltaFg.copy(alpha = 0.85f),
                                maxLines = 1,
                            )
                            Icon(
                                imageVector = FaIcons.ArrowRight,
                                contentDescription = "Стало",
                                tint = deltaFg,
                                modifier = Modifier.size(10.dp),
                            )
                            Text(
                                text = String.format(Locale.US, "%.2f", after),
                                fontSize = 12.sp,
                                fontWeight = FontWeight.Bold,
                                color = deltaFg,
                                maxLines = 1,
                            )
                        }
                    }
                }

                when (item.activityType) {
                    ActivityKind.Grade -> {
                        GradeBadge(grade = item.grade)
                    }
                    ActivityKind.Homework -> {
                        Box(
                            modifier = Modifier
                                .defaultMinSize(minWidth = 48.dp, minHeight = 36.dp)
                                .background(AppColors.Accent, SquircleShape(12.dp))
                                .padding(horizontal = 10.dp),
                            contentAlignment = Alignment.Center,
                        ) {
                            Text(
                                text = "Д/З",
                                fontFamily = UnboundedBlackFontFamily,
                                fontWeight = FontWeight.Black,
                                fontSize = 11.sp,
                                color = AppColors.OnAccent,
                                maxLines = 1,
                            )
                        }
                    }
                    ActivityKind.Debt -> {
                        Box(
                            modifier = Modifier
                                .defaultMinSize(minWidth = 56.dp, minHeight = 36.dp)
                                .background(AppColors.Grade2Bg, SquircleShape(12.dp))
                                .padding(horizontal = 10.dp),
                            contentAlignment = Alignment.Center,
                        ) {
                            Text(
                                text = "ДОЛГ",
                                fontFamily = UnboundedBlackFontFamily,
                                fontWeight = FontWeight.Black,
                                fontSize = 11.sp,
                                color = AppColors.Grade2Fg,
                                maxLines = 1,
                            )
                        }
                    }
                }
            }
        }
    }
}
