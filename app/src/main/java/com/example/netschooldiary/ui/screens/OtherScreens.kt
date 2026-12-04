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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.netschooldiary.data.SubjectAverage
import com.example.netschooldiary.data.TermInfo
import com.example.netschooldiary.ui.components.DiaryPullToRefreshBox
import com.example.netschooldiary.ui.components.LocalTopBarPaddingDp
import com.example.netschooldiary.ui.components.TopBar
import com.example.netschooldiary.ui.components.WhiteCard
import com.example.netschooldiary.ui.theme.AppColors
import com.example.netschooldiary.ui.theme.AppText
import com.example.netschooldiary.ui.theme.UnboundedBlackFontFamily
import io.github.suqi8.coui.kmp.squircle.SquircleShape
import java.util.Locale
import kotlin.math.roundToInt

@Composable
fun ResultsScreen(
    initials: String,
    terms: List<TermInfo>,
    selectedTermId: String?,
    averages: List<SubjectAverage>,
    onBellClick: () -> Unit,
    onProfileClick: () -> Unit,
    onSelectTerm: (String?) -> Unit,
    onSubjectClick: (SubjectAverage) -> Unit,
    showTopBar: Boolean = true,
    isRefreshing: Boolean = false,
    onRefresh: () -> Unit = {},
) {
    val topBarInset = if (showTopBar) 0.dp else LocalTopBarPaddingDp.current
    val termsBar: @Composable (Modifier) -> Unit = { barModifier ->
        if (terms.isNotEmpty()) {
            val rowModifier = barModifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 6.dp)

            if (terms.size <= 3) {
                Row(
                    modifier = rowModifier,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    terms.forEach { term ->
                        TermSegmentPill(
                            term = term,
                            active = term.id == selectedTermId,
                            modifier = Modifier.weight(1f),
                            onClick = { onSelectTerm(term.id) },
                        )
                    }
                }
            } else {
                Row(
                    modifier = rowModifier.horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    terms.forEach { term ->
                        TermSegmentPill(
                            term = term,
                            active = term.id == selectedTermId,
                            modifier = Modifier,
                            onClick = { onSelectTerm(term.id) },
                        )
                    }
                }
            }
        }
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(AppColors.Background),
    ) {
        Column(modifier = Modifier.fillMaxSize()) {
            if (showTopBar) {
                TopBar(
                    title = "Итоги",
                    initials = initials,
                    onBellClick = onBellClick,
                    onProfileClick = onProfileClick,
                )
                termsBar(Modifier)
            }

            val contentTopPadding = when {
                showTopBar -> 10.dp
                terms.isNotEmpty() -> topBarInset + 54.dp
                else -> topBarInset + 10.dp
            }

            val indicatorTopPadding = if (!showTopBar && terms.isNotEmpty()) {
                topBarInset + 52.dp
            } else {
                topBarInset + 6.dp
            }

            DiaryPullToRefreshBox(
                isRefreshing = isRefreshing,
                onRefresh = onRefresh,
                indicatorTopPadding = indicatorTopPadding,
                modifier = Modifier.weight(1f).fillMaxWidth(),
            ) {
                LazyColumn(
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(
                        start = 16.dp,
                        end = 16.dp,
                        top = contentTopPadding,
                        bottom = 116.dp,
                    ),
                ) {
                    item(key = "results_card") {
                        WhiteCard(
                            padding = PaddingValues(14.dp),
                            spacing = 10.dp,
                        ) {
                            if (averages.isEmpty()) {
                                Box(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .background(AppColors.Item, SquircleShape(18.dp))
                                        .padding(18.dp),
                                ) {
                                    Text("Данных по предметам пока нет", style = AppText.CurrentMeta)
                                }
                            } else {
                                averages.forEach { item ->
                                    SubjectAverageRow(
                                        item = item,
                                        onClick = { onSubjectClick(item) },
                                        modifier = Modifier.testTag("subject_avg_${item.subject}"),
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }

        if (!showTopBar && terms.isNotEmpty()) {
            termsBar(
                Modifier
                    .align(Alignment.TopCenter)
                    .padding(top = topBarInset),
            )
        }
    }
}

@Composable
private fun TermSegmentPill(
    term: TermInfo,
    active: Boolean,
    modifier: Modifier = Modifier,
    onClick: () -> Unit,
) {
    val activeBg = AppColors.Accent
    val activeFg = AppColors.OnAccent
    val shape = SquircleShape(50.dp)

    Box(
        modifier = modifier
            .height(36.dp)
            .clip(shape)
            .background(if (active) activeBg else AppColors.Card, shape)
            .clickable(onClick = onClick)
            .padding(horizontal = 13.dp)
            .testTag("term_pill_${term.id}"),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = term.name,
            fontSize = 12.sp,
            fontWeight = if (active) FontWeight.SemiBold else FontWeight.Medium,
            color = if (active) activeFg else AppColors.TextSecondary,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

@Composable
private fun SubjectAverageRow(
    item: SubjectAverage,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val avgValue = item.average?.takeIf { it > 0.0 }
    val hasScore = avgValue != null || (item.finalGrade != null && item.finalGrade > 0)
    val avgText = when {
        avgValue != null -> String.format(Locale.US, "%.2f", avgValue)
        item.finalGrade != null && item.finalGrade > 0 -> item.finalGrade.toString()
        else -> "н/оц."
    }

    val roundedGrade = item.finalGrade ?: avgValue?.roundToInt() ?: 0
    val (bg, fg) = when (roundedGrade) {
        5 -> AppColors.Grade5Bg to AppColors.Grade5Fg
        4 -> AppColors.Grade4Bg to AppColors.Grade4Fg
        3 -> AppColors.Grade3Bg to AppColors.Grade3Fg
        in 1..2 -> AppColors.Grade2Bg to AppColors.Grade2Fg
        else -> AppColors.GradeNeutralBg to AppColors.GradeNeutralFg
    }

    WhiteCard(
        modifier = modifier,
        padding = PaddingValues(horizontal = 16.dp, vertical = 12.dp),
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
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(
                    text = item.subject,
                    style = AppText.ItemTitle,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
                if (item.finalGrade != null && avgValue != null) {
                    Text(
                        text = "Итоговая: ${item.finalGrade}",
                        style = AppText.Date,
                    )
                }
            }

            Box(
                modifier = Modifier
                    .defaultMinSize(minWidth = 76.dp, minHeight = 38.dp)
                    .background(bg, SquircleShape(12.dp))
                    .padding(horizontal = 12.dp, vertical = 7.dp),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    text = avgText,
                    fontFamily = UnboundedBlackFontFamily,
                    fontWeight = FontWeight.Black,
                    fontSize = if (hasScore) 14.sp else 12.sp,
                    color = fg,
                    maxLines = 1,
                )
            }
        }
    }
}
