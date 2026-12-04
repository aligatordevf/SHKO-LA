package com.example

import androidx.activity.ComponentActivity
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import org.junit.Assert.assertEquals
import com.example.netschooldiary.MainActivity
import com.example.netschooldiary.data.ActivityItem
import com.example.netschooldiary.data.ActivityKind
import com.example.netschooldiary.data.AttachmentItem
import com.example.netschooldiary.data.Homework
import com.example.netschooldiary.data.Lesson
import com.example.netschooldiary.data.NowLesson
import com.example.netschooldiary.data.SubjectAttendance
import com.example.netschooldiary.data.SubjectAverage
import com.example.netschooldiary.data.TermInfo
import com.example.netschooldiary.data.UserProfile
import com.example.netschooldiary.ui.components.BottomBar
import com.example.netschooldiary.ui.components.LocalGlassEffectPreferred
import com.example.netschooldiary.ui.components.NavTab
import com.example.netschooldiary.ui.components.ProvideCouiBlurLocals
import com.example.netschooldiary.ui.components.TopBar
import com.example.netschooldiary.ui.components.diaryLayerBackdrop
import com.example.netschooldiary.ui.components.rememberDiaryBackdropState
import com.example.netschooldiary.ui.screens.AnnouncementsSheet
import com.example.netschooldiary.ui.screens.DayScreen
import com.example.netschooldiary.ui.screens.DebugLogSheet
import com.example.netschooldiary.ui.screens.HomeScreen
import com.example.netschooldiary.ui.screens.LessonSheet
import com.example.netschooldiary.ui.screens.LoginScreen
import com.example.netschooldiary.ui.screens.MarkSheet
import com.example.netschooldiary.ui.screens.ProfileSheet
import com.example.netschooldiary.ui.screens.ResultsScreen
import com.example.netschooldiary.ui.screens.SubjectMarksSheet
import com.example.netschooldiary.ui.screens.WeekScreen
import com.example.netschooldiary.ui.theme.AppAccentMode
import com.example.netschooldiary.ui.theme.AppThemeMode
import com.example.netschooldiary.ui.theme.NetSchoolTheme
import io.github.suqi8.coui.kmp.basic.Scaffold
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class CouiSmokeTest {

    @get:Rule
    val composeRule = createAndroidComposeRule<ComponentActivity>()

    @Test
    fun mainActivity_launches_without_crash() {
        val controller = Robolectric.buildActivity(MainActivity::class.java).setup()
        controller.resume()
        composeRule.waitForIdle()
    }

    @Test
    fun loginScreen_and_serverSheet_render_without_crash() {
        composeRule.setContent {
            NetSchoolTheme(themeMode = AppThemeMode.Dark, accentMode = AppAccentMode.Blue) {
                LoginScreen(
                    selectedUrl = "https://sgo.example.ru",
                    errorMessage = "Ошибка",
                    onUrlChange = {},
                    onGosuslugiLogin = {},
                )
            }
        }
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("server_picker_button").performClick()
        composeRule.waitForIdle()
    }

    @Test
    fun allScreens_and_sheets_render_in_all_themes_without_crash() {
        val sampleMark = ActivityItem(
            date = "26 ноя",
            rawDate = "2026-11-26",
            subject = "Математика",
            kind = "Контрольная работа",
            grade = 5,
            weight = 30,
            comment = "Отлично",
            subjectId = "s1",
            activityType = ActivityKind.Grade,
            attachments = listOf(AttachmentItem(id = "a1", name = "task.pdf")),
            averageBefore = 4.2,
            averageAfter = 4.4,
        )
        val sampleLesson = Lesson(
            id = "1",
            date = "2026-11-26",
            number = 1,
            subject = "Математика",
            start = "08:30",
            end = "09:10",
            room = "301",
            teacher = "Иванова А.П.",
            topic = "Квадратные уравнения",
            homework = Homework(
                text = "Стр. 42 №1-5",
                published = "25.11",
                weight = 10,
                attachments = listOf(AttachmentItem(id = "a1", name = "task.pdf")),
            ),
            grade = 5,
            gradeKind = "К/Р",
            marks = listOf(sampleMark),
        )
        val sampleAvg = SubjectAverage(
            subjectId = "s1",
            subject = "Математика",
            average = 4.4,
            finalGrade = 4,
            marks = listOf(sampleMark),
            teacher = "Иванова А.П.",
            attendance = SubjectAttendance(totalLessons = 10, sick = 1),
        )
        val sampleProfile = UserProfile(
            id = "1",
            firstName = "Иван",
            lastName = "Иванов",
            initials = "ИИ",
        )

        var themeModeState by androidx.compose.runtime.mutableStateOf(AppThemeMode.Light)
        var accentModeState by androidx.compose.runtime.mutableStateOf(AppAccentMode.Blue)
        var tabState by androidx.compose.runtime.mutableStateOf(NavTab.Home)
        var glassEnabledState by androidx.compose.runtime.mutableStateOf(true)
        var refreshingState by androidx.compose.runtime.mutableStateOf(false)

        composeRule.setContent {
            NetSchoolTheme(themeMode = themeModeState, accentMode = accentModeState) {
                androidx.compose.runtime.CompositionLocalProvider(
                    LocalGlassEffectPreferred provides glassEnabledState
                ) {
                    val backdropState = rememberDiaryBackdropState(enabled = glassEnabledState)
                    ProvideCouiBlurLocals(
                        state = backdropState,
                        isDark = themeModeState != AppThemeMode.Light,
                    ) {
                        Scaffold(
                            modifier = Modifier.fillMaxSize(),
                            contentWindowInsets = WindowInsets(0),
                            bottomBar = { BottomBar(selected = tabState, onSelect = { tabState = it }) },
                        ) { _ ->
                            Box(modifier = Modifier.fillMaxSize()) {
                                Box(
                                    modifier = Modifier
                                        .fillMaxSize()
                                        .diaryLayerBackdrop(backdropState),
                                ) {
                                    when (tabState) {
                                        NavTab.Home -> HomeScreen(
                                            userName = "Иван",
                                            initials = "ИИ",
                                            now = NowLesson("Математика", "08:30–09:10", "301", 1),
                                            activity = listOf(sampleMark),
                                            onBellClick = {},
                                            onProfileClick = {},
                                            onMarkClick = {},
                                            showTopBar = false,
                                            isRefreshing = refreshingState,
                                            onRefresh = {},
                                        )
                                        NavTab.Day -> DayScreen(
                                            initials = "ИИ",
                                            selectedDateIso = "2026-11-26",
                                            lessonsByDate = mapOf("2026-11-26" to listOf(sampleLesson)),
                                            loadingWeekKeys = emptySet(),
                                            onBellClick = {},
                                            onProfileClick = {},
                                            onSelectDate = {},
                                            onEnsureWeekLoaded = {},
                                            onLessonClick = {},
                                            showTopBar = false,
                                            isRefreshing = refreshingState,
                                            onRefresh = {},
                                        )
                                        NavTab.Week -> WeekScreen(
                                            initials = "ИИ",
                                            lessonsByDate = mapOf("2026-11-26" to listOf(sampleLesson)),
                                            loadingWeekKeys = emptySet(),
                                            onBellClick = {},
                                            onProfileClick = {},
                                            onEnsureWeekLoaded = {},
                                            onLessonClick = {},
                                            showTopBar = false,
                                            isRefreshing = refreshingState,
                                            onRefresh = {},
                                        )
                                        NavTab.Results -> ResultsScreen(
                                            initials = "ИИ",
                                            terms = listOf(TermInfo("1", "1 триместр", "2026-09-01", "2026-11-30", true)),
                                            selectedTermId = "1",
                                            averages = listOf(sampleAvg),
                                            onBellClick = {},
                                            onProfileClick = {},
                                            onSelectTerm = {},
                                            onSubjectClick = {},
                                            showTopBar = false,
                                            isRefreshing = refreshingState,
                                            onRefresh = {},
                                        )
                                    }
                                }
                                TopBar(
                                    title = if (tabState == NavTab.Home) "Привет, Иван!" else tabState.label,
                                    subtitle = if (tabState == NavTab.Home) "четверг, 26 ноября" else null,
                                    initials = "ИИ",
                                    onBellClick = {},
                                    onProfileClick = {},
                                    showProgressiveBlur = true,
                                    hasUnreadAnnouncements = true,
                                    modifier = Modifier.align(Alignment.TopCenter),
                                )
                            }
                            LessonSheet(
                                show = true,
                                lesson = sampleLesson,
                                subjectAverage = sampleAvg,
                                client = null,
                                onDismiss = {},
                            )
                            MarkSheet(show = true, item = sampleMark, client = null, onDismiss = {})
                            SubjectMarksSheet(show = true, subject = sampleAvg, termName = "1 триместр", onDismiss = {})
                            ProfileSheet(
                                show = true,
                                profile = sampleProfile,
                                students = listOf(sampleProfile),
                                themeMode = themeModeState,
                                accentMode = accentModeState,
                                glassEffectEnabled = glassEnabledState,
                                notificationsEnabled = true,
                                hasNotificationPermission = true,
                                onSelectTheme = {},
                                onSelectAccent = {},
                                onToggleGlassEffect = {},
                                onToggleNotifications = {},
                                onSwitchStudent = {},
                                onRefresh = {},
                                onShowDebug = {},
                                onLogout = {},
                                onDismiss = {},
                            )
                            AnnouncementsSheet(show = true, items = emptyList(), onDismiss = {})
                            DebugLogSheet(show = true, text = "debug", onDismiss = {})
                        }
                    }
                }
            }
        }
        composeRule.waitForIdle()

        AppThemeMode.entries.forEach { mode ->
            composeRule.runOnIdle { themeModeState = mode }
            composeRule.waitForIdle()
        }
        composeRule.runOnIdle {
            accentModeState = AppAccentMode.MaterialYou
            glassEnabledState = false
            refreshingState = true
        }
        composeRule.waitForIdle()
        val buttonYs = mutableListOf<Float>()
        NavTab.entries.forEach { tab ->
            composeRule.runOnIdle { tabState = tab }
            composeRule.waitForIdle()
            val profileY = composeRule.onNodeWithTag("profile_button").fetchSemanticsNode().positionInRoot.y
            val bellY = composeRule.onNodeWithTag("notifications_button").fetchSemanticsNode().positionInRoot.y
            assertEquals("Profile and bell buttons should align horizontally on $tab", profileY, bellY, 0.5f)
            buttonYs.add(profileY)
        }
        buttonYs.forEach { y ->
            assertEquals("TopBar buttons shifted vertically across tabs", buttonYs.first(), y, 0.5f)
        }
    }
}
