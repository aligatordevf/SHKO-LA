package com.example.netschooldiary.ui.theme

import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color

enum class AppThemeMode(val id: String, val label: String) {
    Light("light", "Светлая"),
    Dark("dark", "Тёмная"),
    PureBlack("pure_black", "Pure Black"),
    ;

    companion object {
        fun fromId(id: String?): AppThemeMode =
            entries.firstOrNull { it.id == id } ?: Dark
    }
}

enum class AppAccentMode(
    val id: String,
    val label: String,
    val darkColor: Color?,
    val lightColor: Color?,
) {
    MaterialYou("material_you", "Динамический цвет", null, null),
    Blue("blue", "Синий", Color(0xFF4C8DFF), Color(0xFF2563EB)),
    Violet("violet", "Фиолет", Color(0xFFA78BFA), Color(0xFF7C3AED)),
    Emerald("emerald", "Изумруд", Color(0xFF34D399), Color(0xFF059669)),
    Orange("orange", "Янтарь", Color(0xFFFBBF24), Color(0xFFD97706)),
    Pink("pink", "Розовый", Color(0xFFF472B6), Color(0xFFDB2777)),
    Red("red", "Красный", Color(0xFFF87171), Color(0xFFDC2626)),
    Monochrome("monochrome", "Ч/Б", null, null),
    ;

    companion object {
        fun fromId(id: String?): AppAccentMode =
            entries.firstOrNull { it.id == id } ?: Blue
    }
}

@Immutable
data class DiaryColors(
    val isDark: Boolean,
    val background: Color,
    val card: Color,
    val item: Color,
    val pill: Color,
    val pillActive: Color,
    val divider: Color,
    val ink: Color,
    val onInk: Color,
    val accent: Color,
    val onAccent: Color,
    val accentSoft: Color,
    val textPrimary: Color,
    val textSecondary: Color,
    val textMuted: Color,
    val chipBg: Color,
    val chipFg: Color,
    val avatarBlue: Color,
    val ambientTop: Color,
    val bottomBarTint: Color,
    val bottomBarTopTint: Color,
    val bottomBarBottomTint: Color,
    val bottomBarBorder: Color,
    val grade5Bg: Color,
    val grade5Fg: Color,
    val grade4Bg: Color,
    val grade4Fg: Color,
    val grade3Bg: Color,
    val grade3Fg: Color,
    val grade2Bg: Color,
    val grade2Fg: Color,
    val gradeNeutralBg: Color,
    val gradeNeutralFg: Color,
)

val DarkPalette = DiaryColors(
    isDark = true,
    background = Color(0xFF101114),
    card = Color(0xFF1B1C22),
    item = Color(0xFF24252D),
    pill = Color(0xFF2D2E38),
    pillActive = Color(0xFF383A47),
    divider = Color(0xFF272832),
    ink = Color(0xFFFFFFFF),
    onInk = Color(0xFF101114),
    accent = Color(0xFF2F73F6),
    onAccent = Color(0xFFFFFFFF),
    accentSoft = Color(0x332F73F6),
    textPrimary = Color(0xFFF5F5F7),
    textSecondary = Color(0xFF8E909D),
    textMuted = Color(0xFF656774),
    chipBg = Color(0xFFF5F5F7),
    chipFg = Color(0xFF101114),
    avatarBlue = Color(0xFF2F73F6),
    ambientTop = Color(0xFF191B24),
    bottomBarTint = Color(0xFF1D1E23),
    bottomBarTopTint = Color(0xFF24252B),
    bottomBarBottomTint = Color(0xFF141519),
    bottomBarBorder = Color(0x26FFFFFF),
    grade5Bg = Color(0xFF0B360C),
    grade5Fg = Color(0xFF1BE027),
    grade4Bg = Color(0xFF0E3219),
    grade4Fg = Color(0xFF22C55E),
    grade3Bg = Color(0xFF332F06),
    grade3Fg = Color(0xFFD6C20A),
    grade2Bg = Color(0xFF3C0808),
    grade2Fg = Color(0xFFE11D1D),
    gradeNeutralBg = Color(0xFF2A2B32),
    gradeNeutralFg = Color(0xFF9CA3AF),
)

val PureBlackPalette = DarkPalette.copy(
    background = Color(0xFF000000),
    card = Color(0xFF111216),
    item = Color(0xFF18191E),
    pill = Color(0xFF202128),
    pillActive = Color(0xFF2A2C34),
    divider = Color(0xFF22232B),
    ambientTop = Color(0xFF0B0D13),
    bottomBarTint = Color(0xFF1C1D21),
    bottomBarTopTint = Color(0xFF222328),
    bottomBarBottomTint = Color(0xFF101114),
    bottomBarBorder = Color(0x2EFFFFFF),
)

val LightPalette = DiaryColors(
    isDark = false,
    background = Color(0xFFF3F4F6),
    card = Color(0xFFFFFFFF),
    item = Color(0xFFF2F3F7),
    pill = Color(0xFFE6E8EE),
    pillActive = Color(0xFF131315),
    divider = Color(0xFFE5E7EB),
    ink = Color(0xFF131315),
    onInk = Color(0xFFFFFFFF),
    accent = Color(0xFF2563EB),
    onAccent = Color(0xFFFFFFFF),
    accentSoft = Color(0x1F2563EB),
    textPrimary = Color(0xFF131315),
    textSecondary = Color(0xFF6B7280),
    textMuted = Color(0xFF9CA3AF),
    chipBg = Color(0xFF131315),
    chipFg = Color(0xFFFFFFFF),
    avatarBlue = Color(0xFF3B82F6),
    ambientTop = Color(0xFFE5EAF5),
    bottomBarTint = Color(0xFFF7F8FA),
    bottomBarTopTint = Color(0xFFFFFFFF),
    bottomBarBottomTint = Color(0xFFEEEEF3),
    bottomBarBorder = Color(0x1F000000),
    grade5Bg = Color(0xFFDCFCE7),
    grade5Fg = Color(0xFF15803D),
    grade4Bg = Color(0xFFD1FAE5),
    grade4Fg = Color(0xFF047857),
    grade3Bg = Color(0xFFFEF9C3),
    grade3Fg = Color(0xFFA16207),
    grade2Bg = Color(0xFFFEE2E2),
    grade2Fg = Color(0xFFB91C1C),
    gradeNeutralBg = Color(0xFFE5E7EB),
    gradeNeutralFg = Color(0xFF6B7280),
)

val LocalAppColors = staticCompositionLocalOf { DarkPalette }

object AppColors {
    val IsDark: Boolean @Composable @ReadOnlyComposable get() = LocalAppColors.current.isDark
    val Background: Color @Composable @ReadOnlyComposable get() = LocalAppColors.current.background
    val Card: Color @Composable @ReadOnlyComposable get() = LocalAppColors.current.card
    val Item: Color @Composable @ReadOnlyComposable get() = LocalAppColors.current.item
    val Pill: Color @Composable @ReadOnlyComposable get() = LocalAppColors.current.pill
    val PillActive: Color @Composable @ReadOnlyComposable get() = LocalAppColors.current.pillActive
    val Divider: Color @Composable @ReadOnlyComposable get() = LocalAppColors.current.divider

    val Ink: Color @Composable @ReadOnlyComposable get() = LocalAppColors.current.ink
    val OnInk: Color @Composable @ReadOnlyComposable get() = LocalAppColors.current.onInk
    val Accent: Color @Composable @ReadOnlyComposable get() = LocalAppColors.current.accent
    val OnAccent: Color @Composable @ReadOnlyComposable get() = LocalAppColors.current.onAccent
    val AccentSoft: Color @Composable @ReadOnlyComposable get() = LocalAppColors.current.accentSoft
    val TextPrimary: Color @Composable @ReadOnlyComposable get() = LocalAppColors.current.textPrimary
    val TextSecondary: Color @Composable @ReadOnlyComposable get() = LocalAppColors.current.textSecondary
    val TextMuted: Color @Composable @ReadOnlyComposable get() = LocalAppColors.current.textMuted
    val ChipBg: Color @Composable @ReadOnlyComposable get() = LocalAppColors.current.chipBg
    val ChipFg: Color @Composable @ReadOnlyComposable get() = LocalAppColors.current.chipFg
    val AvatarBlue: Color @Composable @ReadOnlyComposable get() = LocalAppColors.current.avatarBlue
    val AmbientTop: Color @Composable @ReadOnlyComposable get() = LocalAppColors.current.ambientTop

    val BottomBarTint: Color @Composable @ReadOnlyComposable get() = LocalAppColors.current.bottomBarTint
    val BottomBarTopTint: Color @Composable @ReadOnlyComposable get() = LocalAppColors.current.bottomBarTopTint
    val BottomBarBottomTint: Color @Composable @ReadOnlyComposable get() = LocalAppColors.current.bottomBarBottomTint
    val BottomBarBorder: Color @Composable @ReadOnlyComposable get() = LocalAppColors.current.bottomBarBorder

    val Grade5Bg: Color @Composable @ReadOnlyComposable get() = LocalAppColors.current.grade5Bg
    val Grade5Fg: Color @Composable @ReadOnlyComposable get() = LocalAppColors.current.grade5Fg
    val Grade4Bg: Color @Composable @ReadOnlyComposable get() = LocalAppColors.current.grade4Bg
    val Grade4Fg: Color @Composable @ReadOnlyComposable get() = LocalAppColors.current.grade4Fg
    val Grade3Bg: Color @Composable @ReadOnlyComposable get() = LocalAppColors.current.grade3Bg
    val Grade3Fg: Color @Composable @ReadOnlyComposable get() = LocalAppColors.current.grade3Fg
    val Grade2Bg: Color @Composable @ReadOnlyComposable get() = LocalAppColors.current.grade2Bg
    val Grade2Fg: Color @Composable @ReadOnlyComposable get() = LocalAppColors.current.grade2Fg
    val GradeNeutralBg: Color @Composable @ReadOnlyComposable get() = LocalAppColors.current.gradeNeutralBg
    val GradeNeutralFg: Color @Composable @ReadOnlyComposable get() = LocalAppColors.current.gradeNeutralFg

    val Chart5 = Color(0xFF1BE027)
    val Chart4 = Color(0xFF3B82F6)
    val Chart3 = Color(0xFFD6C20A)
    val Chart2 = Color(0xFFE11D1D)
}

data class SubjectCardPalette(
    val start: Color,
    val end: Color,
    val accentStroke: Color,
    val ambientGlow: Color,
)

object SubjectPalettes {
    val Idle = SubjectCardPalette(
        start = Color(0xFF232732),
        end = Color(0xFF4B5364),
        accentStroke = Color(0xFF2B303D),
        ambientGlow = Color(0xFF2D3342),
    )

    private val CyanTeal = SubjectCardPalette(
        start = Color(0xFF04394E),
        end = Color(0xFF00A3BA),
        accentStroke = Color(0xFF00768A),
        ambientGlow = Color(0xFF006F85),
    )

    private val AmberOrange = SubjectCardPalette(
        start = Color(0xFFD97716),
        end = Color(0xFFF3A64B),
        accentStroke = Color(0xFFC2640E),
        ambientGlow = Color(0xFF9E5210),
    )

    private val DeepBlueTeal = SubjectCardPalette(
        start = Color(0xFF0A1D56),
        end = Color(0xFF00738A),
        accentStroke = Color(0xFF074970),
        ambientGlow = Color(0xFF0A3D66),
    )

    private val RedOrange = SubjectCardPalette(
        start = Color(0xFF8E1010),
        end = Color(0xFFEE4E1C),
        accentStroke = Color(0xFFC93412),
        ambientGlow = Color(0xFF8A1B10),
    )

    private val SkyBlue = SubjectCardPalette(
        start = Color(0xFF0664AD),
        end = Color(0xFF38B2F6),
        accentStroke = Color(0xFF157EC8),
        ambientGlow = Color(0xFF0E5E9E),
    )

    private val LavenderPurple = SubjectCardPalette(
        start = Color(0xFF8E52BD),
        end = Color(0xFFC08CE8),
        accentStroke = Color(0xFF9157BE),
        ambientGlow = Color(0xFF6B3F91),
    )

    private val All = listOf(CyanTeal, AmberOrange, DeepBlueTeal, RedOrange, SkyBlue, LavenderPurple)

    fun forSubject(subject: String): SubjectCardPalette {
        val s = subject.lowercase()
        return when {
            s.contains("вероят") || s.contains("информ") || s.contains("статист") -> CyanTeal
            s.contains("географ") || s.contains("истор") || s.contains("обществ") -> AmberOrange
            s.contains("алгебр") || s.contains("матем") -> DeepBlueTeal
            s.contains("биолог") || s.contains("хим") || s.contains("обж") || s.contains("обзр") -> RedOrange
            s.contains("геомет") || s.contains("физик") -> SkyBlue
            s.contains("иностр") || s.contains("англ") || s.contains("русск") || s.contains("литерат") -> LavenderPurple
            else -> All[(subject.hashCode().let { if (it < 0) -it else it }) % All.size]
        }
    }
}
