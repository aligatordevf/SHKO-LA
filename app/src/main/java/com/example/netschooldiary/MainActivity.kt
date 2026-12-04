package com.example.netschooldiary

import android.Manifest
import android.os.Build
import android.os.Bundle
import android.util.Log
import android.webkit.CookieManager
import android.webkit.WebStorage
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.ExperimentalAnimationApi
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.netschooldiary.data.ActivityItem
import com.example.netschooldiary.data.DiaryData
import com.example.netschooldiary.data.Lesson
import com.example.netschooldiary.data.SgoRepository
import com.example.netschooldiary.data.SubjectAverage
import com.example.netschooldiary.notifications.DiaryNotifier
import com.example.netschooldiary.ui.components.BottomBar
import com.example.netschooldiary.ui.components.LocalGlassEffectPreferred
import com.example.netschooldiary.ui.components.LocalTopBarPaddingDp
import com.example.netschooldiary.ui.components.NavTab
import com.example.netschooldiary.ui.components.ProvideCouiBlurLocals
import com.example.netschooldiary.ui.components.TopBar
import com.example.netschooldiary.ui.components.WhiteCard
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
import com.example.netschooldiary.ui.screens.SplashLoadingScreen
import com.example.netschooldiary.ui.screens.SubjectMarksSheet
import com.example.netschooldiary.ui.screens.WebLoginScreen
import com.example.netschooldiary.ui.screens.WeekScreen
import com.example.netschooldiary.ui.theme.AppAccentMode
import com.example.netschooldiary.ui.theme.AppColors
import com.example.netschooldiary.ui.theme.AppText
import com.example.netschooldiary.ui.theme.AppThemeMode
import com.example.netschooldiary.ui.theme.NetSchoolTheme
import com.example.netschooldiary.web.Config
import com.example.netschooldiary.web.NetSchoolClient
import com.example.netschooldiary.web.SessionExpiredException
import com.example.netschooldiary.web.SessionStore
import io.github.suqi8.coui.kmp.basic.Button
import io.github.suqi8.coui.kmp.basic.ButtonDefaults
import io.github.suqi8.coui.kmp.basic.Scaffold
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.dark(android.graphics.Color.TRANSPARENT),
            navigationBarStyle = SystemBarStyle.dark(android.graphics.Color.TRANSPARENT),
        )
        setContent {
            val context = applicationContext
            val store = remember { SessionStore(context) }
            var themeMode by remember { mutableStateOf(store.loadTheme()) }
            var accentMode by remember { mutableStateOf(store.loadAccent()) }

            DisposableEffect(themeMode) {
                val style = if (themeMode == AppThemeMode.Light) {
                    SystemBarStyle.light(
                        android.graphics.Color.TRANSPARENT,
                        android.graphics.Color.TRANSPARENT,
                    )
                } else {
                    SystemBarStyle.dark(android.graphics.Color.TRANSPARENT)
                }
                enableEdgeToEdge(statusBarStyle = style, navigationBarStyle = style)
                onDispose {}
            }

            NetSchoolTheme(themeMode = themeMode, accentMode = accentMode) {
                App(
                    store = store,
                    themeMode = themeMode,
                    accentMode = accentMode,
                    onSelectTheme = { mode ->
                        themeMode = mode
                        store.saveTheme(mode)
                    },
                    onSelectAccent = { mode ->
                        accentMode = mode
                        store.saveAccent(mode)
                    },
                )
            }
        }
    }
}

private object ProcessAppState {
    var splashShown: Boolean = false
    var coldLoadSettled: Boolean = false
    var cachedData: DiaryData? = null
    var loadedWeeks: Set<String> = emptySet()
    var selectedTermId: String? = null
}

@OptIn(ExperimentalAnimationApi::class)
@Composable
private fun App(
    store: SessionStore,
    themeMode: AppThemeMode,
    accentMode: AppAccentMode,
    onSelectTheme: (AppThemeMode) -> Unit,
    onSelectAccent: (AppAccentMode) -> Unit,
) {
    val scope = rememberCoroutineScope()

    var launchSplashFinished by remember { mutableStateOf(ProcessAppState.splashShown) }
    LaunchedEffect(Unit) {
        if (!ProcessAppState.splashShown) {
            delay(950)
            ProcessAppState.splashShown = true
            launchSplashFinished = true
        }
    }

    var session by remember { mutableStateOf(store.load()) }
    var serverUrl by rememberSaveable { mutableStateOf(session?.baseUrl ?: Config.SGO_URL) }
    var webLogin by rememberSaveable { mutableStateOf(false) }
    var loginError by remember { mutableStateOf<String?>(null) }

    var tab by rememberSaveable { mutableStateOf(NavTab.Home) }
    var data by remember { mutableStateOf(ProcessAppState.cachedData) }
    var loading by remember { mutableStateOf(false) }
    var isRefreshing by remember { mutableStateOf(false) }
    var loadError by remember { mutableStateOf<String?>(null) }
    var reloadKey by remember { mutableIntStateOf(0) }

    var selectedDateIso by remember {
        mutableStateOf(SimpleDateFormat("yyyy-MM-dd", Locale.US).format(Date()))
    }
    var loadedWeekKeys by remember { mutableStateOf(ProcessAppState.loadedWeeks) }
    var loadingWeekKeys by remember { mutableStateOf<Set<String>>(emptySet()) }
    var selectedTermId by remember { mutableStateOf(ProcessAppState.selectedTermId) }

    var openLesson by remember { mutableStateOf<Lesson?>(null) }
    var activeLessonSheet by remember { mutableStateOf<Lesson?>(null) }
    var openMark by remember { mutableStateOf<ActivityItem?>(null) }
    var activeMarkSheet by remember { mutableStateOf<ActivityItem?>(null) }
    var openSubject by remember { mutableStateOf<SubjectAverage?>(null) }
    var activeSubjectSheet by remember { mutableStateOf<SubjectAverage?>(null) }
    var showAnnouncements by remember { mutableStateOf(false) }
    var announcementsSeen by rememberSaveable { mutableStateOf(false) }
    var showProfileSheet by remember { mutableStateOf(false) }
    var showDebugLog by remember { mutableStateOf(false) }

    LaunchedEffect(openLesson) {
        if (openLesson != null) activeLessonSheet = openLesson
    }
    LaunchedEffect(openMark) {
        if (openMark != null) activeMarkSheet = openMark
    }
    LaunchedEffect(openSubject) {
        if (openSubject != null) activeSubjectSheet = openSubject
    }

    val context = LocalContext.current
    var notificationsEnabled by remember { mutableStateOf(store.isNotificationsEnabled()) }
    var hasNotificationPermission by remember { mutableStateOf(DiaryNotifier.hasPermission(context)) }
    var permissionAskedThisLaunch by remember { mutableStateOf(false) }

    val notificationPermissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { granted ->
        hasNotificationPermission = granted
        if (granted && notificationsEnabled && session != null) {
            DiaryNotifier.ensureChannels(context)
            DiaryNotifier.scheduleBackgroundSync(context)
        }
    }

    LaunchedEffect(session != null, notificationsEnabled) {
        if (session != null && notificationsEnabled) {
            hasNotificationPermission = DiaryNotifier.hasPermission(context)
            if (hasNotificationPermission) {
                DiaryNotifier.ensureChannels(context)
                DiaryNotifier.scheduleBackgroundSync(context)
            } else if (!permissionAskedThisLaunch && Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                permissionAskedThisLaunch = true
                notificationPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
            }
        } else {
            DiaryNotifier.cancelBackgroundSync(context)
        }
    }

    var glassEffectEnabled by remember { mutableStateOf(store.isGlassEffectEnabled()) }
    val backdropState = rememberDiaryBackdropState(enabled = glassEffectEnabled)

    val repo = remember(session?.baseUrl, session?.accessToken) {
        session?.let { s ->
            val client = NetSchoolClient(s) { updated ->
                store.save(updated)
                session = updated
            }
            SgoRepository(client)
        }
    }

    fun logout(message: String? = null) {
        DiaryNotifier.cancelBackgroundSync(context)
        store.clear()
        CookieManager.getInstance().removeAllCookies(null)
        WebStorage.getInstance().deleteAllData()
        openLesson = null
        activeLessonSheet = null
        openMark = null
        activeMarkSheet = null
        openSubject = null
        activeSubjectSheet = null
        showAnnouncements = false
        showProfileSheet = false
        showDebugLog = false
        session = null
        data = null
        ProcessAppState.cachedData = null
        ProcessAppState.loadedWeeks = emptySet()
        ProcessAppState.selectedTermId = null
        loadedWeekKeys = emptySet()
        loadingWeekKeys = emptySet()
        loginError = message
    }

    LaunchedEffect(repo, reloadKey) {
        val r = repo ?: return@LaunchedEffect
        if (ProcessAppState.cachedData != null && reloadKey == 0) {
            return@LaunchedEffect
        }
        loading = true
        loadError = null
        val anchorDate = Date()
        try {
            val (loaded, initialWeeks) = r.loadInitial(
                preferredStudentId = session?.studentId,
                weekDate = anchorDate,
            )
            data = loaded
            ProcessAppState.cachedData = loaded
            loadedWeekKeys = initialWeeks
            ProcessAppState.loadedWeeks = initialWeeks
            val todayIso = SimpleDateFormat("yyyy-MM-dd", Locale.US).format(anchorDate)
            val termId = loaded.terms.firstOrNull { it.isCurrent }?.id
                ?: loaded.terms.lastOrNull { it.startDate.isNotBlank() && it.startDate <= todayIso }?.id
                ?: loaded.terms.firstOrNull()?.id
            selectedTermId = termId
            ProcessAppState.selectedTermId = termId
            DiaryNotifier.checkAndNotify(
                context = context,
                studentId = loaded.profile.id,
                activity = loaded.activity,
                recentFeed = loaded.recentFeed,
                lessonsByDate = loaded.lessonsByDate,
            )

            // Тихая фоновая подгрузка соседних недель (-3, -2, +2, +3), а затем остальных недель активного триместра
            scope.launch {
                val extraDates = listOf(-3, -2, 2, 3)
                    .map { SgoRepository.shiftWeeks(anchorDate, it) }
                    .filter { SgoRepository.weekBounds(it).first !in loadedWeekKeys }
                if (extraDates.isNotEmpty()) {
                    runCatching {
                        val (extraLessons, extraKeys) = r.loadWeeksBatch(loaded.profile.id, extraDates)
                        if (extraLessons.isNotEmpty() || extraKeys.isNotEmpty()) {
                            val latest = data ?: loaded
                            val mergedLessons = latest.lessonsByDate + extraLessons
                            val refreshedAverages = r.averagesForTerm(
                                studentId = latest.profile.id,
                                schoolYearId = latest.schoolYearId,
                                termId = selectedTermId,
                                activity = latest.activity,
                                lessonsByDate = mergedLessons,
                            )
                            val refreshedFeed = r.rebuildActivityFeed(
                                activity = latest.activity,
                                lessonsByDate = mergedLessons,
                            )
                            val updated = latest.copy(
                                lessonsByDate = mergedLessons,
                                recentFeed = refreshedFeed,
                                averages = refreshedAverages,
                            )
                            data = updated
                            ProcessAppState.cachedData = updated
                            loadedWeekKeys = loadedWeekKeys + extraKeys
                            ProcessAppState.loadedWeeks = loadedWeekKeys
                        }
                    }
                }

                val termWeeks = r.missingTermWeekDates(termId, loadedWeekKeys)
                if (termWeeks.isNotEmpty()) {
                    runCatching {
                        val (termLessons, termKeys) = r.loadWeeksBatch(loaded.profile.id, termWeeks)
                        if (termLessons.isNotEmpty() || termKeys.isNotEmpty()) {
                            val latest = data ?: loaded
                            val mergedLessons = latest.lessonsByDate + termLessons
                            val refreshedAverages = r.averagesForTerm(
                                studentId = latest.profile.id,
                                schoolYearId = latest.schoolYearId,
                                termId = selectedTermId,
                                activity = latest.activity,
                                lessonsByDate = mergedLessons,
                            )
                            val refreshedFeed = r.rebuildActivityFeed(
                                activity = latest.activity,
                                lessonsByDate = mergedLessons,
                            )
                            val updated = latest.copy(
                                lessonsByDate = mergedLessons,
                                recentFeed = refreshedFeed,
                                averages = refreshedAverages,
                            )
                            data = updated
                            ProcessAppState.cachedData = updated
                            loadedWeekKeys = loadedWeekKeys + termKeys
                            ProcessAppState.loadedWeeks = loadedWeekKeys
                            openSubject?.let { subj ->
                                updated.averages.firstOrNull {
                                    it.subject.equals(subj.subject, ignoreCase = true)
                                }?.let { openSubject = it }
                            }
                        }
                    }
                }
            }
        } catch (e: SessionExpiredException) {
            logout("Сессия истекла, войдите заново")
        } catch (e: Exception) {
            Log.e("NetSchool", "Ошибка загрузки", e)
            loadError = e.message ?: "Не удалось загрузить данные"
        } finally {
            loading = false
            ProcessAppState.coldLoadSettled = true
        }
    }

    val waitColdLoad = !ProcessAppState.coldLoadSettled && session != null && data == null && loadError == null
    if (!launchSplashFinished || waitColdLoad) {
        SplashLoadingScreen()
        return
    }

    if (session == null) {
        if (webLogin) {
            WebLoginScreen(
                baseUrl = serverUrl,
                onSession = { newSession ->
                    store.save(newSession)
                    session = newSession
                    webLogin = false
                    loginError = null
                    reloadKey++
                },
                onError = { err ->
                    webLogin = false
                    loginError = err
                },
                onCancel = { webLogin = false },
            )
        } else {
            LoginScreen(
                selectedUrl = serverUrl,
                errorMessage = loginError,
                onUrlChange = { serverUrl = it },
                onGosuslugiLogin = {
                    loginError = null
                    webLogin = true
                },
            )
        }
        return
    }

    fun requestSingleWeek(targetDate: Date, isPrefetch: Boolean) {
        val r = repo ?: return
        val currentData = data ?: return
        val mondayKey = SgoRepository.weekBounds(targetDate).first
        if (mondayKey in loadedWeekKeys || mondayKey in loadingWeekKeys) return

        if (!isPrefetch) {
            loadingWeekKeys = loadingWeekKeys + mondayKey
        }
        scope.launch {
            try {
                val weekLessons = r.loadWeek(currentData.profile.id, targetDate)
                val latest = data ?: currentData
                val mergedLessons = latest.lessonsByDate + weekLessons
                val refreshedAverages = r.averagesForTerm(
                    studentId = latest.profile.id,
                    schoolYearId = latest.schoolYearId,
                    termId = selectedTermId,
                    activity = latest.activity,
                    lessonsByDate = mergedLessons,
                )
                val refreshedFeed = r.rebuildActivityFeed(
                    activity = latest.activity,
                    lessonsByDate = mergedLessons,
                )
                val updated = latest.copy(
                    lessonsByDate = mergedLessons,
                    recentFeed = refreshedFeed,
                    averages = refreshedAverages,
                    debugSummary = r.client.debugLog.toString(),
                )
                data = updated
                ProcessAppState.cachedData = updated
                loadedWeekKeys = loadedWeekKeys + mondayKey
                ProcessAppState.loadedWeeks = loadedWeekKeys
            } catch (e: SessionExpiredException) {
                logout("Сессия истекла, войдите заново")
            } catch (e: Exception) {
                Log.e("NetSchool", "Ошибка загрузки недели $mondayKey", e)
            } finally {
                loadingWeekKeys = loadingWeekKeys - mondayKey
            }
        }
    }

    fun ensureWeekLoaded(targetDate: Date) {
        requestSingleWeek(targetDate, isPrefetch = false)
        // Заранее подгружаем соседние недели в фоне без спиннеров
        requestSingleWeek(SgoRepository.shiftWeeks(targetDate, -1), isPrefetch = true)
        requestSingleWeek(SgoRepository.shiftWeeks(targetDate, 1), isPrefetch = true)
    }

    fun refreshFromPull(focusDateIso: String? = null) {
        val r = repo ?: return
        if (isRefreshing) return
        scope.launch {
            isRefreshing = true
            try {
                val anchorDate = Date()
                val (loaded, initialWeeks) = r.loadInitial(
                    preferredStudentId = session?.studentId,
                    weekDate = anchorDate,
                )
                var mergedLessons = loaded.lessonsByDate
                var mergedWeeks = initialWeeks

                val focusDate = focusDateIso?.let { iso ->
                    runCatching { SimpleDateFormat("yyyy-MM-dd", Locale.US).parse(iso) }.getOrNull()
                }
                if (focusDate != null) {
                    val focusMonday = SgoRepository.weekBounds(focusDate).first
                    if (focusMonday !in mergedWeeks) {
                        runCatching {
                            val extra = r.loadWeek(loaded.profile.id, focusDate)
                            mergedLessons = mergedLessons + extra
                            mergedWeeks = mergedWeeks + focusMonday
                        }
                    }
                }

                val todayIso = SimpleDateFormat("yyyy-MM-dd", Locale.US).format(anchorDate)
                val activeTermId = selectedTermId
                    ?: loaded.terms.firstOrNull { it.isCurrent }?.id
                    ?: loaded.terms.lastOrNull { it.startDate.isNotBlank() && it.startDate <= todayIso }?.id
                    ?: loaded.terms.firstOrNull()?.id
                selectedTermId = activeTermId
                ProcessAppState.selectedTermId = activeTermId

                val updatedAverages = if (activeTermId != null) {
                    r.averagesForTerm(
                        studentId = loaded.profile.id,
                        schoolYearId = loaded.schoolYearId,
                        termId = activeTermId,
                        activity = loaded.activity,
                        lessonsByDate = mergedLessons,
                    )
                } else loaded.averages

                val updatedFeed = r.rebuildActivityFeed(
                    activity = loaded.activity,
                    lessonsByDate = mergedLessons,
                )
                val updated = loaded.copy(
                    lessonsByDate = mergedLessons,
                    recentFeed = updatedFeed,
                    averages = updatedAverages,
                )
                data = updated
                ProcessAppState.cachedData = updated
                loadedWeekKeys = mergedWeeks
                ProcessAppState.loadedWeeks = mergedWeeks
                DiaryNotifier.checkAndNotify(
                    context = context,
                    studentId = updated.profile.id,
                    activity = updated.activity,
                    recentFeed = updated.recentFeed,
                    lessonsByDate = updated.lessonsByDate,
                )
            } catch (e: SessionExpiredException) {
                logout("Сессия истекла, войдите заново")
            } catch (e: Exception) {
                Log.e("NetSchool", "Ошибка обновления", e)
                Toast.makeText(context, e.message ?: "Не удалось обновить данные", Toast.LENGTH_SHORT).show()
            } finally {
                isRefreshing = false
            }
        }
    }

    val d = data
    when {
        loading && d == null -> {
            Box(
                Modifier
                    .fillMaxSize()
                    .background(AppColors.Background),
                contentAlignment = Alignment.Center,
            ) {
                CircularProgressIndicator(color = AppColors.Ink)
            }
        }
        loadError != null && d == null -> {
            Box(
                Modifier
                    .fillMaxSize()
                    .background(AppColors.Background)
                    .padding(24.dp),
                contentAlignment = Alignment.Center,
            ) {
                WhiteCard(spacing = 14.dp) {
                    Text("Не удалось загрузить данные", style = AppText.LessonTitle)
                    Text(loadError.orEmpty(), style = AppText.CurrentMeta)
                    Column(
                        modifier = Modifier.fillMaxWidth(),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Button(
                            onClick = { reloadKey++ },
                            modifier = Modifier.fillMaxWidth(),
                            cornerRadius = 16.dp,
                            colors = ButtonDefaults.buttonColorsPrimary(
                                color = AppColors.Accent,
                                contentColor = AppColors.OnAccent,
                            ),
                        ) {
                            Text("Повторить", fontWeight = FontWeight.SemiBold, color = AppColors.OnAccent)
                        }
                        Button(
                            onClick = { logout() },
                            modifier = Modifier.fillMaxWidth(),
                            cornerRadius = 16.dp,
                            colors = ButtonDefaults.buttonColors(
                                color = AppColors.Item,
                                contentColor = AppColors.TextPrimary,
                            ),
                        ) {
                            Text("Сменить аккаунт", fontWeight = FontWeight.Medium, color = AppColors.TextPrimary)
                        }
                    }
                }
            }
        }
        d != null -> {
            val isAnySheetOpen = openLesson != null || activeLessonSheet != null ||
                openMark != null || activeMarkSheet != null ||
                openSubject != null || activeSubjectSheet != null ||
                showAnnouncements || showProfileSheet || showDebugLog

            val density = LocalDensity.current
            var topBarHeightDp by remember { mutableStateOf(88.dp) }
            val homeSubtitle = remember {
                SimpleDateFormat("EEEE, d MMMM", Locale.forLanguageTag("ru"))
                    .format(Date())
                    .lowercase()
            }

            CompositionLocalProvider(LocalGlassEffectPreferred provides glassEffectEnabled) {
                ProvideCouiBlurLocals(
                    state = backdropState,
                    isDark = AppColors.IsDark,
                ) {
                    Scaffold(
                    modifier = Modifier.fillMaxSize(),
                    containerColor = AppColors.Background,
                    contentWindowInsets = WindowInsets(0),
                    bottomBar = {
                        BottomBar(
                            selected = tab,
                            onSelect = { tab = it },
                            visible = !isAnySheetOpen,
                        )
                    },
                ) { _ ->
                    Box(modifier = Modifier.fillMaxSize()) {
                        CompositionLocalProvider(LocalTopBarPaddingDp provides topBarHeightDp) {
                            Box(
                                modifier = Modifier
                                    .fillMaxSize()
                                    .diaryLayerBackdrop(backdropState),
                            ) {
                                AnimatedContent(
                                    targetState = tab,
                                    transitionSpec = {
                                        val dir = if (targetState.ordinal > initialState.ordinal) 1 else -1
                                        (slideInHorizontally(tween(240)) { it / 7 * dir } + fadeIn(tween(220))) togetherWith
                                            (slideOutHorizontally(tween(180)) { -it / 7 * dir } + fadeOut(tween(150)))
                                    },
                                    label = "tabs",
                                ) { current ->
                                    when (current) {
                                        NavTab.Home -> HomeScreen(
                                            userName = d.profile.firstName,
                                            initials = d.profile.initials,
                                            now = d.now,
                                            activity = d.recentFeed.ifEmpty { d.activity },
                                            onBellClick = { showAnnouncements = true },
                                            onProfileClick = { showProfileSheet = true },
                                            onMarkClick = { openMark = it },
                                            showTopBar = false,
                                            isRefreshing = isRefreshing,
                                            onRefresh = { refreshFromPull() },
                                        )
                                        NavTab.Day -> DayScreen(
                                            initials = d.profile.initials,
                                            selectedDateIso = selectedDateIso,
                                            lessonsByDate = d.lessonsByDate,
                                            loadingWeekKeys = loadingWeekKeys,
                                            onBellClick = { showAnnouncements = true },
                                            onProfileClick = { showProfileSheet = true },
                                            onSelectDate = { selectedDateIso = it },
                                            onEnsureWeekLoaded = ::ensureWeekLoaded,
                                            onLessonClick = { openLesson = it },
                                            showTopBar = false,
                                            isRefreshing = isRefreshing,
                                            onRefresh = { refreshFromPull(selectedDateIso) },
                                        )
                                        NavTab.Week -> WeekScreen(
                                            initials = d.profile.initials,
                                            lessonsByDate = d.lessonsByDate,
                                            loadingWeekKeys = loadingWeekKeys,
                                            onBellClick = { showAnnouncements = true },
                                            onProfileClick = { showProfileSheet = true },
                                            onEnsureWeekLoaded = ::ensureWeekLoaded,
                                            onLessonClick = { openLesson = it },
                                            showTopBar = false,
                                            isRefreshing = isRefreshing,
                                            onRefresh = { refreshFromPull() },
                                        )
                                        NavTab.Results -> ResultsScreen(
                                            initials = d.profile.initials,
                                            terms = d.terms,
                                            selectedTermId = selectedTermId,
                                            averages = d.averages,
                                            onBellClick = { showAnnouncements = true },
                                            onProfileClick = { showProfileSheet = true },
                                            onSelectTerm = { termId ->
                                                selectedTermId = termId
                                                ProcessAppState.selectedTermId = termId
                                                val r = repo ?: return@ResultsScreen
                                                scope.launch {
                                                    val latest = data ?: d
                                                    val updatedAvg = r.averagesForTerm(
                                                        studentId = latest.profile.id,
                                                        schoolYearId = latest.schoolYearId,
                                                        termId = termId,
                                                        activity = latest.activity,
                                                        lessonsByDate = latest.lessonsByDate,
                                                    )
                                                    val updated = latest.copy(averages = updatedAvg)
                                                    data = updated
                                                    ProcessAppState.cachedData = updated

                                                    val missingWeeks = r.missingTermWeekDates(termId, loadedWeekKeys)
                                                    if (missingWeeks.isNotEmpty()) {
                                                        runCatching {
                                                            val (termLessons, termKeys) = r.loadWeeksBatch(latest.profile.id, missingWeeks)
                                                            if (termLessons.isNotEmpty() || termKeys.isNotEmpty()) {
                                                                val curr = data ?: updated
                                                                val mergedLessons = curr.lessonsByDate + termLessons
                                                                val refreshedFeed = r.rebuildActivityFeed(
                                                                    activity = curr.activity,
                                                                    lessonsByDate = mergedLessons,
                                                                )
                                                                val termAvgs = if (selectedTermId == termId) {
                                                                    r.averagesForTerm(
                                                                        studentId = curr.profile.id,
                                                                        schoolYearId = curr.schoolYearId,
                                                                        termId = termId,
                                                                        activity = curr.activity,
                                                                        lessonsByDate = mergedLessons,
                                                                    )
                                                                } else curr.averages
                                                                val finalData = curr.copy(
                                                                    lessonsByDate = mergedLessons,
                                                                    recentFeed = refreshedFeed,
                                                                    averages = termAvgs,
                                                                )
                                                                data = finalData
                                                                ProcessAppState.cachedData = finalData
                                                                loadedWeekKeys = loadedWeekKeys + termKeys
                                                                ProcessAppState.loadedWeeks = loadedWeekKeys
                                                            }
                                                        }
                                                    }
                                                }
                                            },
                                            onSubjectClick = { openSubject = it },
                                            showTopBar = false,
                                            isRefreshing = isRefreshing,
                                            onRefresh = { refreshFromPull() },
                                        )
                                    }
                                }
                            }
                        }

                        TopBar(
                            title = when (tab) {
                                NavTab.Home -> "Привет, ${d.profile.firstName}!"
                                NavTab.Day -> "День"
                                NavTab.Week -> "Неделя"
                                NavTab.Results -> "Итоги"
                            },
                            subtitle = if (tab == NavTab.Home) homeSubtitle else null,
                            initials = d.profile.initials,
                            onBellClick = {
                                announcementsSeen = true
                                showAnnouncements = true
                            },
                            onProfileClick = { showProfileSheet = true },
                            showProgressiveBlur = true,
                            hasUnreadAnnouncements = d.announcements.isNotEmpty() && !announcementsSeen,
                            modifier = Modifier
                                .align(Alignment.TopCenter)
                                .onSizeChanged { size ->
                                    val h = with(density) { size.height.toDp() }
                                    if (h > 0.dp) topBarHeightDp = h
                                },
                        )
                    }

                    activeLessonSheet?.let { sheetLesson ->
                        val norm = sheetLesson.subject.trim().lowercase()
                        val matchedAvg = data?.averages?.firstOrNull {
                            it.subject.trim().lowercase() == norm
                        }
                        LessonSheet(
                            show = openLesson != null,
                            lesson = openLesson ?: sheetLesson,
                            subjectAverage = matchedAvg,
                            client = repo?.client,
                            onEnrichLesson = { target ->
                                val r = repo ?: return@LessonSheet target
                                val profileId = data?.profile?.id ?: return@LessonSheet target
                                val enriched = r.enrichLessonDetails(profileId, target)
                                if (enriched.teacher != target.teacher || enriched.topic != target.topic || enriched.homework != target.homework) {
                                    val current = data
                                    if (current != null) {
                                        val dayList = current.lessonsByDate[target.date].orEmpty()
                                        val updatedDay = dayList.map { item ->
                                            if (item.id == target.id) enriched else item
                                        }
                                        val updatedMap = current.lessonsByDate + (target.date to updatedDay)
                                        val updatedData = current.copy(lessonsByDate = updatedMap)
                                        data = updatedData
                                        ProcessAppState.cachedData = updatedData
                                    }
                                    if (openLesson?.id == target.id) {
                                        openLesson = enriched
                                        activeLessonSheet = enriched
                                    }
                                }
                                enriched
                            },
                            onDismiss = { openLesson = null },
                            onDismissFinished = {
                                if (openLesson == null) activeLessonSheet = null
                            },
                        )
                    }

                    activeMarkSheet?.let { sheetMark ->
                        MarkSheet(
                            show = openMark != null,
                            item = openMark ?: sheetMark,
                            client = repo?.client,
                            onDismiss = { openMark = null },
                            onDismissFinished = {
                                if (openMark == null) activeMarkSheet = null
                            },
                        )
                    }

                    activeSubjectSheet?.let { sheetSubject ->
                        val termName = data?.terms?.firstOrNull { it.id == selectedTermId }?.name
                        SubjectMarksSheet(
                            show = openSubject != null,
                            subject = openSubject ?: sheetSubject,
                            termName = termName,
                            onDismiss = { openSubject = null },
                            onDismissFinished = {
                                if (openSubject == null) activeSubjectSheet = null
                            },
                        )
                    }

                    AnnouncementsSheet(
                        show = showAnnouncements,
                        items = d.announcements,
                        onDismiss = { showAnnouncements = false },
                    )

                    ProfileSheet(
                        show = showProfileSheet,
                        profile = d.profile,
                        students = d.students,
                        themeMode = themeMode,
                        accentMode = accentMode,
                        glassEffectEnabled = glassEffectEnabled,
                        notificationsEnabled = notificationsEnabled,
                        hasNotificationPermission = hasNotificationPermission,
                        onSelectTheme = onSelectTheme,
                        onSelectAccent = onSelectAccent,
                        onToggleGlassEffect = { enabled ->
                            glassEffectEnabled = enabled
                            store.setGlassEffectEnabled(enabled)
                        },
                        onToggleNotifications = { enable ->
                            notificationsEnabled = enable
                            store.setNotificationsEnabled(enable)
                            if (enable) {
                                val granted = DiaryNotifier.hasPermission(context)
                                hasNotificationPermission = granted
                                if (!granted && Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                                    notificationPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                                } else if (granted) {
                                    DiaryNotifier.ensureChannels(context)
                                    DiaryNotifier.scheduleBackgroundSync(context)
                                }
                            } else {
                                DiaryNotifier.cancelBackgroundSync(context)
                            }
                        },
                        onSwitchStudent = { newId ->
                            val updated = session?.copy(studentId = newId) ?: return@ProfileSheet
                            store.save(updated)
                            session = updated
                            data = null
                            ProcessAppState.cachedData = null
                            ProcessAppState.loadedWeeks = emptySet()
                            ProcessAppState.selectedTermId = null
                            loadedWeekKeys = emptySet()
                            loadingWeekKeys = emptySet()
                            reloadKey++
                        },
                        onRefresh = {
                            ProcessAppState.cachedData = null
                            ProcessAppState.loadedWeeks = emptySet()
                            loadedWeekKeys = emptySet()
                            loadingWeekKeys = emptySet()
                            reloadKey++
                        },
                        onShowDebug = { showDebugLog = true },
                        onLogout = { logout() },
                        onDismiss = { showProfileSheet = false },
                    )

                    DebugLogSheet(
                        show = showDebugLog,
                        text = d.debugSummary,
                        onDismiss = { showDebugLog = false },
                    )
                }
            }
            }
        }
    }
}
