package com.example.netschooldiary.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.netschooldiary.ui.theme.AppColors
import com.example.netschooldiary.ui.theme.AppText
import com.example.netschooldiary.ui.theme.UnboundedBlackFontFamily
import io.github.suqi8.coui.kmp.basic.Card
import io.github.suqi8.coui.kmp.basic.CardDefaults
import io.github.suqi8.coui.kmp.basic.FloatingNavigationBar
import io.github.suqi8.coui.kmp.basic.FloatingNavigationBarDefaults
import io.github.suqi8.coui.kmp.basic.FloatingNavigationBarItem
import io.github.suqi8.coui.kmp.basic.FloatingToolbar
import io.github.suqi8.coui.kmp.basic.IconButton
import io.github.suqi8.coui.kmp.basic.PullToRefresh
import io.github.suqi8.coui.kmp.basic.rememberPullToRefreshState
import io.github.suqi8.coui.kmp.squircle.SquircleShape
import io.github.suqi8.coui.kmp.theme.COUITheme
import io.github.suqi8.coui.kmp.utils.PressFeedbackType

val LocalTopBarPaddingDp = compositionLocalOf { 0.dp }

enum class NavTab(
    val label: String,
    val icon: ImageVector,
) {
    Home("Главная", FaIcons.Grid),
    Day("День", FaIcons.Clock),
    Week("Неделя", FaIcons.Calendar),
    Results("Итоги", FaIcons.Trophy),
}

@Composable
fun WhiteCard(
    modifier: Modifier = Modifier,
    padding: PaddingValues = PaddingValues(18.dp),
    spacing: Dp = 12.dp,
    cornerRadius: Dp = 24.dp,
    containerColor: Color = AppColors.Card,
    onClick: (() -> Unit)? = null,
    content: @Composable ColumnScope.() -> Unit,
) {
    val cardColors = CardDefaults.defaultColors(
        color = containerColor,
        contentColor = AppColors.TextPrimary,
        pressedColor = if (AppColors.IsDark) {
            containerColor.copy(alpha = 0.85f)
        } else {
            COUITheme.colorScheme.cardPressed
        },
    )
    if (onClick != null) {
        Card(
            modifier = modifier.fillMaxWidth(),
            cornerRadius = cornerRadius,
            insideMargin = padding,
            colors = cardColors,
            pressFeedbackType = PressFeedbackType.Sink,
            onClick = onClick,
        ) {
            Column(
                modifier = Modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(spacing),
                content = content,
            )
        }
    } else {
        Card(
            modifier = modifier.fillMaxWidth(),
            cornerRadius = cornerRadius,
            insideMargin = padding,
            colors = cardColors,
        ) {
            Column(
                modifier = Modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(spacing),
                content = content,
            )
        }
    }
}

@Composable
fun GradeBadge(
    grade: Int,
    size: Dp = 42.dp,
    corner: Dp = 14.dp,
    textSize: TextUnit = 18.sp,
    label: String = if (grade > 0) grade.toString() else "•",
) {
    val (bg, fg) = when {
        grade == 5 -> AppColors.Grade5Bg to AppColors.Grade5Fg
        grade == 4 -> AppColors.Grade4Bg to AppColors.Grade4Fg
        grade == 3 -> AppColors.Grade3Bg to AppColors.Grade3Fg
        grade in 1..2 -> AppColors.Grade2Bg to AppColors.Grade2Fg
        label == "•" -> AppColors.Grade2Bg to AppColors.Grade2Fg
        else -> AppColors.GradeNeutralBg to AppColors.GradeNeutralFg
    }
    Box(
        modifier = Modifier
            .defaultMinSize(minWidth = size, minHeight = size)
            .background(bg, SquircleShape(corner))
            .padding(horizontal = if (label.length > 1) 12.dp else 0.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = label,
            fontFamily = UnboundedBlackFontFamily,
            fontWeight = FontWeight.Black,
            fontSize = textSize,
            color = fg,
            maxLines = 1,
        )
    }
}

@Composable
fun OutlinedSubjectText(
    text: String,
    style: TextStyle,
    strokeColor: Color,
    modifier: Modifier = Modifier,
    strokeWidthDp: Dp = 3.5.dp,
) {
    val strokePx = with(LocalDensity.current) { strokeWidthDp.toPx() }
    Box(modifier = modifier) {
        Text(
            text = text,
            style = style.copy(
                color = strokeColor,
                drawStyle = Stroke(
                    width = strokePx,
                    join = StrokeJoin.Round,
                ),
            ),
        )
        Text(
            text = text,
            style = style.copy(color = Color.White),
        )
    }
}

@Composable
fun TopBar(
    title: String,
    initials: String,
    onBellClick: () -> Unit,
    modifier: Modifier = Modifier,
    subtitle: String? = null,
    onProfileClick: () -> Unit = {},
    showProgressiveBlur: Boolean = false,
    hasUnreadAnnouncements: Boolean = false,
) {
    val isDark = AppColors.IsDark
    val backdropState = LocalDiaryBackdropState.current
    val blurEnabled = backdropState.isBlurSupported
    val bgColor = AppColors.Background
    val glassTint = if (blurEnabled) {
        AppColors.BottomBarTint.copy(alpha = if (isDark) 0.54f else 0.74f)
    } else {
        AppColors.Card.copy(alpha = 0.96f)
    }
    val fallbackBorderModifier = if (!blurEnabled) {
        Modifier.border(
            width = 0.8.dp,
            color = if (isDark) Color.White.copy(alpha = 0.14f) else Color.Black.copy(alpha = 0.08f),
            shape = CircleShape,
        )
    } else {
        Modifier
    }

    Box(
        modifier = modifier
            .fillMaxWidth()
            .then(
                if (showProgressiveBlur) {
                    Modifier
                        .couiTopProgressiveBlur(backdropState, 38f)
                        .background(
                            Brush.verticalGradient(
                                colorStops = arrayOf(
                                    0.0f to bgColor.copy(alpha = if (isDark) 0.94f else 0.96f),
                                    0.62f to bgColor.copy(alpha = if (isDark) 0.72f else 0.78f),
                                    1.0f to Color.Transparent,
                                )
                            )
                        )
                } else Modifier
            )
            .statusBarsPadding()
            .padding(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 12.dp),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.Top,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(2.dp),
            ) {
                Box(
                    modifier = Modifier.defaultMinSize(minHeight = 44.dp),
                    contentAlignment = Alignment.CenterStart,
                ) {
                    Text(
                        text = title,
                        style = AppText.LargeTitle,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                if (!subtitle.isNullOrBlank()) {
                    Text(
                        text = subtitle,
                        style = AppText.CurrentMeta,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }

            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                IconButton(
                    onClick = onProfileClick,
                    material = blurEnabled,
                    backgroundColor = glassTint,
                    cornerRadius = 22.dp,
                    minWidth = 44.dp,
                    minHeight = 44.dp,
                    modifier = fallbackBorderModifier.testTag("profile_button"),
                ) {
                    Text(
                        text = initials,
                        fontWeight = FontWeight.SemiBold,
                        fontSize = 14.sp,
                        color = AppColors.TextPrimary,
                        maxLines = 1,
                    )
                }

                IconButton(
                    onClick = onBellClick,
                    material = blurEnabled,
                    backgroundColor = glassTint,
                    cornerRadius = 22.dp,
                    minWidth = 44.dp,
                    minHeight = 44.dp,
                    redDot = if (hasUnreadAnnouncements) 0 else null,
                    modifier = fallbackBorderModifier.testTag("notifications_button"),
                ) {
                    Icon(
                        imageVector = FaIcons.Bell,
                        contentDescription = "Объявления",
                        tint = AppColors.TextPrimary,
                        modifier = Modifier.size(19.dp),
                    )
                }
            }
        }
    }
}

@Composable
fun CouiGlassBar(
    backdropState: CouiBackdropState,
    modifier: Modifier = Modifier,
    cornerRadius: Dp = 28.dp,
    outSidePadding: PaddingValues = PaddingValues(horizontal = 16.dp, vertical = 6.dp),
    contentPadding: PaddingValues = PaddingValues(horizontal = 8.dp, vertical = 5.dp),
    content: @Composable () -> Unit,
) {
    val isDark = AppColors.IsDark
    val blurEnabled = backdropState.isBlurSupported
    val glassTint = if (blurEnabled) {
        AppColors.BottomBarTint.copy(alpha = if (isDark) 0.54f else 0.74f)
    } else {
        AppColors.Card.copy(alpha = 0.96f)
    }

    ProvideCouiBlurLocals(
        state = backdropState,
        isDark = isDark,
    ) {
        FloatingToolbar(
            modifier = modifier.fillMaxWidth(),
            materialEffect = blurEnabled,
            color = glassTint,
            cornerRadius = cornerRadius,
            outSidePadding = outSidePadding,
            shadowElevation = if (isDark) 10.dp else 14.dp,
            showDivider = !blurEnabled,
        ) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(contentPadding),
            ) {
                content()
            }
        }
    }
}

@Composable
fun BottomBar(
    selected: NavTab,
    onSelect: (NavTab) -> Unit,
    modifier: Modifier = Modifier,
    visible: Boolean = true,
) {
    val backdropState = LocalDiaryBackdropState.current
    val isDark = AppColors.IsDark
    val blurEnabled = backdropState.isBlurSupported

    val capsuleBg = if (blurEnabled) {
        AppColors.BottomBarTint.copy(alpha = if (isDark) 0.54f else 0.74f)
    } else {
        AppColors.Card.copy(alpha = 0.97f)
    }
    val itemColors = FloatingNavigationBarDefaults.itemColors(
        selectedColor = AppColors.Accent,
        unselectedColor = AppColors.TextSecondary,
        disabledColor = AppColors.TextMuted,
    )

    Box(
        modifier = modifier
            .fillMaxWidth()
            .navigationBarsPadding(),
        contentAlignment = Alignment.BottomCenter,
    ) {
        FloatingNavigationBar(
            modifier = Modifier.fillMaxWidth(),
            visible = visible,
            materialEffect = blurEnabled,
            showDivider = !blurEnabled,
            defaultWindowInsetsPadding = false,
            color = capsuleBg,
            horizontalAlignment = Alignment.CenterHorizontally,
            horizontalOutSidePadding = 16.dp,
            shadowElevation = if (isDark) 10.dp else 14.dp,
        ) {
            NavTab.entries.forEach { tab ->
                FloatingNavigationBarItem(
                    selected = tab == selected,
                    onClick = { onSelect(tab) },
                    icon = tab.icon,
                    label = tab.label,
                    colors = itemColors,
                    modifier = Modifier.testTag("nav_${tab.name.lowercase()}"),
                )
            }
        }
    }
}

@Composable
fun DiaryPullToRefreshBox(
    isRefreshing: Boolean,
    onRefresh: () -> Unit,
    modifier: Modifier = Modifier,
    indicatorTopPadding: Dp = 0.dp,
    content: @Composable () -> Unit,
) {
    val pullState = rememberPullToRefreshState()
    PullToRefresh(
        isRefreshing = isRefreshing,
        onRefresh = onRefresh,
        pullToRefreshState = pullState,
        modifier = modifier,
        contentPadding = PaddingValues(top = indicatorTopPadding),
        color = AppColors.Accent,
        refreshTexts = listOf("", "", "", ""),
        refreshTextStyle = TextStyle(color = Color.Transparent, fontSize = 0.sp),
        content = content,
    )
}

fun Modifier.pressable(onClick: () -> Unit): Modifier =
    this.clickable(onClick = onClick)

fun Modifier.appear(index: Int): Modifier = this
