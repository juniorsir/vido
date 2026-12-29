package io.github.juniorsir.vido

import android.Manifest
import android.animation.AnimatorSet
import android.animation.ObjectAnimator
import android.content.ClipData
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import android.view.View
import android.view.animation.DecelerateInterpolator
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.core.animation.doOnEnd
import androidx.core.content.FileProvider
import androidx.core.splashscreen.SplashScreen.Companion.installSplashScreen
import java.io.File
import android.graphics.Color as AndroidColor
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.Crossfade
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.material3.Badge
import androidx.compose.material3.BadgedBox
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.NavigationRailItemDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.windowsizeclass.ExperimentalMaterial3WindowSizeClassApi
import androidx.compose.material3.windowsizeclass.WindowWidthSizeClass
import androidx.compose.material3.windowsizeclass.calculateWindowSizeClass
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalInspectionMode
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import coil.compose.AsyncImage
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.NavDestination.Companion.hasRoute
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import io.github.juniorsir.vido.core.model.RemoteUrlValidator
import io.github.juniorsir.vido.core.model.UpdateCheckResult
import io.github.juniorsir.vido.ui.components.MaintenanceModeDialog
import io.github.juniorsir.vido.ui.components.FloatingBottomBar
import io.github.juniorsir.vido.ui.components.OnDeviceTrustSheet
import io.github.juniorsir.vido.ui.components.UnifiedUpdateDialog
import io.github.juniorsir.vido.ui.components.VidoSnackbarHost
import io.github.juniorsir.vido.ui.components.VidoSplashOverlay
import io.github.juniorsir.vido.ui.navigation.AllFormatsRoute
import io.github.juniorsir.vido.ui.navigation.CookieSignInRoute
import io.github.juniorsir.vido.ui.navigation.FormatSelectionRoute
import io.github.juniorsir.vido.ui.navigation.HistoryRoute
import io.github.juniorsir.vido.ui.navigation.HomeRoute
import io.github.juniorsir.vido.ui.navigation.QueueRoute
import io.github.juniorsir.vido.ui.navigation.SettingsRoute
import io.github.juniorsir.vido.ui.navigation.StreamPlayerRoute
import io.github.juniorsir.vido.ui.navigation.TermsRoute
import io.github.juniorsir.vido.ui.navigation.ToolboxRoute
import io.github.juniorsir.vido.ui.navigation.primaryDestinations
import io.github.juniorsir.vido.ui.screens.AllFormatsScreen
import io.github.juniorsir.vido.ui.screens.CookieSignInScreen
import io.github.juniorsir.vido.ui.screens.FormatSelectionScreen
import io.github.juniorsir.vido.ui.screens.HistoryScreen
import io.github.juniorsir.vido.ui.screens.HomeScreen
import io.github.juniorsir.vido.ui.screens.QueueScreen
import io.github.juniorsir.vido.ui.screens.SettingsScreen
import io.github.juniorsir.vido.ui.screens.StreamPlayerScreen
import io.github.juniorsir.vido.ui.screens.TermsAndConditionsScreen
import io.github.juniorsir.vido.ui.screens.ToolboxScreen
import io.github.juniorsir.vido.engine.ApkCompatibilityResult
import io.github.juniorsir.vido.engine.ApkInstallValidator
import io.github.juniorsir.vido.service.DownloadResultNotificationHelper
import io.github.juniorsir.vido.service.UpdateNotificationHelper
import io.github.juniorsir.vido.ui.state.ExtractionUiState
import io.github.juniorsir.vido.ui.state.ToolboxViewModel
import io.github.juniorsir.vido.ui.state.UpdateNotificationAction
import io.github.juniorsir.vido.ui.state.VidoMainViewModel
import io.github.juniorsir.vido.ui.theme.VidoMotion
import io.github.juniorsir.vido.ui.theme.VidoTheme
import dagger.hilt.android.AndroidEntryPoint
import kotlinx.coroutines.flow.MutableStateFlow
import java.util.concurrent.atomic.AtomicLong

private data class SharedPayload(
    val id: Long,
    val candidates: List<String?>
)

private data class PendingUpdateAction(
    val id: Long,
    val action: UpdateNotificationAction
)

internal enum class DownloadNotificationActionKind {
    OPEN_HISTORY,
    OPEN_QUEUE,
    RETRY_TASK
}

private data class PendingDownloadNotificationAction(
    val id: Long,
    val kind: DownloadNotificationActionKind,
    val taskId: String?
)

@AndroidEntryPoint
class MainActivity : ComponentActivity() {

    private val sharedEventCounter = AtomicLong(0L)
    private val sharedPayloadFlow = MutableStateFlow<SharedPayload?>(null)
    private val updateActionCounter = AtomicLong(0L)
    private val updateActionFlow = MutableStateFlow<PendingUpdateAction?>(null)
    private val downloadActionCounter = AtomicLong(0L)
    private val downloadActionFlow = MutableStateFlow<PendingDownloadNotificationAction?>(null)

    @Volatile private var keepSplashOnScreen = true

    @OptIn(ExperimentalMaterial3WindowSizeClassApi::class)
    override fun onCreate(savedInstanceState: Bundle?) {
        val splashScreen = installSplashScreen()
        super.onCreate(savedInstanceState)
        splashScreen.setKeepOnScreenCondition { keepSplashOnScreen }
        splashScreen.setOnExitAnimationListener { splashProvider ->
            runCatching {
                val view = splashProvider.view
                ObjectAnimator.ofFloat(view, View.ALPHA, 1f, 0f).apply {
                    interpolator = DecelerateInterpolator()
                    duration = 120L
                    doOnEnd { splashProvider.remove() }
                    start()
                }
            }.onFailure {
                splashProvider.remove()
            }
        }

        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.light(AndroidColor.TRANSPARENT, AndroidColor.TRANSPARENT),
            navigationBarStyle = SystemBarStyle.light(AndroidColor.TRANSPARENT, AndroidColor.TRANSPARENT)
        )
        if (savedInstanceState == null) {
            captureShareIntent(intent)
            captureUpdateNotificationIntent(intent)
            captureInstallApkIntent(intent)
            captureDownloadNotificationIntent(intent)
        }

        setContent {
            val windowSizeClass = calculateWindowSizeClass(this)
            val useRail = windowSizeClass.widthSizeClass != WindowWidthSizeClass.Compact
            val mainViewModel: VidoMainViewModel = hiltViewModel()

            val termsAccepted by mainViewModel.termsAccepted.collectAsStateWithLifecycle()
            LaunchedEffect(termsAccepted) {
                if (termsAccepted != null) {
                    keepSplashOnScreen = false
                }
            }

            // Re-check for both app & yt-dlp updates on every cold start and foreground resume (cooldown-gated)
            val lifecycleOwner = LocalLifecycleOwner.current
            DisposableEffect(lifecycleOwner, termsAccepted) {
                val observer = LifecycleEventObserver { _, event ->
                    if (event == Lifecycle.Event.ON_START && termsAccepted == true) {
                        mainViewModel.onAppForegrounded()
                    }
                }
                lifecycleOwner.lifecycle.addObserver(observer)
                if (termsAccepted == true && lifecycleOwner.lifecycle.currentState.isAtLeast(Lifecycle.State.STARTED)) {
                    mainViewModel.onAppForegrounded()
                }
                onDispose {
                    lifecycleOwner.lifecycle.removeObserver(observer)
                }
            }

            var showAnimatedSplash by rememberSaveable {
                mutableStateOf(
                    savedInstanceState == null &&
                        intent?.action != Intent.ACTION_SEND &&
                        parseUpdateNotificationAction(intent) == null &&
                        parseDownloadNotificationAction(intent) == null
                )
            }

            val sharedPayload by sharedPayloadFlow.collectAsStateWithLifecycle()
            LaunchedEffect(sharedPayload?.id) {
                val payload = sharedPayload ?: return@LaunchedEffect
                showAnimatedSplash = false
                mainViewModel.handleSharedContent(payload.candidates)
                sharedPayloadFlow.value = null
            }

            val pendingUpdateAction by updateActionFlow.collectAsStateWithLifecycle()
            LaunchedEffect(pendingUpdateAction?.id, termsAccepted) {
                val payload = pendingUpdateAction ?: return@LaunchedEffect
                if (termsAccepted != true) return@LaunchedEffect
                showAnimatedSplash = false
                mainViewModel.handleUpdateNotificationAction(payload.action)
                updateActionFlow.value = null
            }

            // Runtime POST_NOTIFICATIONS permission on Android 13+
            val notificationLauncher = rememberLauncherForActivityResult(
                contract = ActivityResultContracts.RequestPermission()
            ) { /* Gracefully continue; downloads still run and show UI progress */ }

            LaunchedEffect(termsAccepted, showAnimatedSplash) {
                if (!showAnimatedSplash && termsAccepted == true && Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                    val granted = ContextCompat.checkSelfPermission(
                        this@MainActivity,
                        Manifest.permission.POST_NOTIFICATIONS
                    ) == PackageManager.PERMISSION_GRANTED
                    if (!granted) {
                        notificationLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                    }
                }
            }

            val pendingDownloadAction by downloadActionFlow.collectAsStateWithLifecycle()

            VidoTheme {
                VidoAppScaffold(
                    mainViewModel = mainViewModel,
                    useRail = useRail,
                    showSplashOverlay = showAnimatedSplash,
                    onSplashFinished = { showAnimatedSplash = false },
                    onRestartApp = ::restartApp,
                    onDeclineTerms = { finishAffinity() },
                    pendingDownloadAction = pendingDownloadAction,
                    onDownloadActionHandled = {
                        showAnimatedSplash = false
                        downloadActionFlow.value = null
                    }
                )
            }
        }
    }

    private fun restartApp() {
        val launchIntent = packageManager.getLaunchIntentForPackage(packageName)
        val restartIntent = launchIntent?.component?.let { component ->
            Intent.makeRestartActivityTask(component)
        } ?: launchIntent?.apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK)
        }
        if (restartIntent != null) {
            startActivity(restartIntent)
        }
        finishAffinity()
        Runtime.getRuntime().exit(0)
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        captureShareIntent(intent)
        captureUpdateNotificationIntent(intent)
        captureInstallApkIntent(intent)
        captureDownloadNotificationIntent(intent)
    }

    private fun captureUpdateNotificationIntent(intent: Intent?) {
        val action = parseUpdateNotificationAction(intent) ?: return
        updateActionFlow.value = PendingUpdateAction(
            id = updateActionCounter.incrementAndGet(),
            action = action
        )
    }

    private fun captureInstallApkIntent(intent: Intent?) {
        if (intent?.action != UpdateNotificationHelper.ACTION_INSTALL_VERIFIED_APK) return
        val apkPath = intent.getStringExtra(UpdateNotificationHelper.EXTRA_APK_PATH)?.takeIf { it.isNotBlank() } ?: return
        val apkFile = File(apkPath)
        if (!apkFile.exists()) return
        if (!packageManager.canRequestPackageInstalls()) {
            runCatching {
                startActivity(
                    Intent(
                        Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES,
                        Uri.parse("package:$packageName")
                    ).apply {
                        addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                    }
                )
            }
            return
        }
        if (ApkInstallValidator.checkCompatibility(this, apkFile) == ApkCompatibilityResult.Compatible) {
            runCatching { apkFile.setReadable(true, false) }
            runCatching {
                val apkUri = FileProvider.getUriForFile(this, "$packageName.fileprovider", apkFile)
                startActivity(
                    Intent(Intent.ACTION_VIEW).apply {
                        setDataAndType(apkUri, "application/vnd.android.package-archive")
                        clipData = ClipData.newRawUri(apkFile.name, apkUri)
                        addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_GRANT_READ_URI_PERMISSION)
                    }
                )
            }
        }
    }

    private fun captureDownloadNotificationIntent(intent: Intent?) {
        val kind = parseDownloadNotificationAction(intent) ?: return
        val taskId = intent?.getStringExtra(DownloadResultNotificationHelper.EXTRA_TASK_ID)
        downloadActionFlow.value = PendingDownloadNotificationAction(
            id = downloadActionCounter.incrementAndGet(),
            kind = kind,
            taskId = taskId
        )
    }

    companion object {
        internal fun parseUpdateNotificationAction(intent: Intent?): UpdateNotificationAction? {
            return when (intent?.action) {
                UpdateNotificationHelper.ACTION_START_APP_UPDATE -> UpdateNotificationAction.APP_UPDATE
                UpdateNotificationHelper.ACTION_START_YTDLP_UPDATE -> UpdateNotificationAction.YTDLP_UPDATE
                else -> null
            }
        }

        internal fun parseDownloadNotificationAction(intent: Intent?): DownloadNotificationActionKind? {
            return when (intent?.action) {
                DownloadResultNotificationHelper.ACTION_OPEN_HISTORY -> DownloadNotificationActionKind.OPEN_HISTORY
                DownloadResultNotificationHelper.ACTION_OPEN_QUEUE -> DownloadNotificationActionKind.OPEN_QUEUE
                DownloadResultNotificationHelper.ACTION_RETRY_TASK -> DownloadNotificationActionKind.RETRY_TASK
                else -> null
            }
        }
    }

    private fun captureShareIntent(intent: Intent?) {
        if (intent?.action != Intent.ACTION_SEND) return
        val type = intent.type
        val isTextLike = type == null ||
            type.startsWith("text/", ignoreCase = true) ||
            intent.hasExtra(Intent.EXTRA_TEXT) ||
            intent.hasExtra(Intent.EXTRA_HTML_TEXT) ||
            intent.clipData != null
        if (!isTextLike) return

        val candidates = buildList {
            add(intent.getCharSequenceExtra(Intent.EXTRA_TEXT)?.toString())
            add(intent.getStringExtra(Intent.EXTRA_HTML_TEXT))
            intent.clipData?.let { clip ->
                for (i in 0 until clip.itemCount) {
                    val item = clip.getItemAt(i)
                    add(item.text?.toString())
                    add(item.htmlText)
                    add(item.uri?.toString())
                }
            }
            add(intent.getCharSequenceExtra(Intent.EXTRA_SUBJECT)?.toString())
        }

        if (candidates.any { !it.isNullOrBlank() }) {
            sharedPayloadFlow.value = SharedPayload(
                id = sharedEventCounter.incrementAndGet(),
                candidates = candidates
            )
        }
    }
}

@Composable
private fun VidoAppScaffold(
    mainViewModel: VidoMainViewModel,
    useRail: Boolean,
    showSplashOverlay: Boolean,
    onSplashFinished: () -> Unit,
    onRestartApp: () -> Unit,
    onDeclineTerms: () -> Unit,
    pendingDownloadAction: PendingDownloadNotificationAction? = null,
    onDownloadActionHandled: () -> Unit = {}
) {
    val navController = rememberNavController()
    val snackbarHostState = remember { SnackbarHostState() }

    val engineState by mainViewModel.engineState.collectAsStateWithLifecycle()
    val preferences by mainViewModel.preferences.collectAsStateWithLifecycle()
    val urlInput by mainViewModel.urlInput.collectAsStateWithLifecycle()
    val extractionState by mainViewModel.extractionState.collectAsStateWithLifecycle()
    val activeQueue by mainViewModel.activeQueue.collectAsStateWithLifecycle()
    val history by mainViewModel.history.collectAsStateWithLifecycle()
    val duplicatePrompt by mainViewModel.duplicatePrompt.collectAsStateWithLifecycle()
    val tempCacheBytes by mainViewModel.tempCacheBytes.collectAsStateWithLifecycle()
    val engineCacheBytes by mainViewModel.engineCacheBytes.collectAsStateWithLifecycle()
    val pythonCacheBytes by mainViewModel.pythonCacheBytes.collectAsStateWithLifecycle()
    val ffmpegCacheBytes by mainViewModel.ffmpegCacheBytes.collectAsStateWithLifecycle()
    val activePlayback by mainViewModel.activePlayback.collectAsStateWithLifecycle()
    val updateState by mainViewModel.updateState.collectAsStateWithLifecycle()
    val pendingUpdate by mainViewModel.pendingUpdate.collectAsStateWithLifecycle()
    val appUpdatePrompt by mainViewModel.appUpdatePrompt.collectAsStateWithLifecycle()
    val appUpdateInstallState by mainViewModel.appUpdateInstallState.collectAsStateWithLifecycle()
    val remoteConfig by mainViewModel.remoteConfig.collectAsStateWithLifecycle()
    val isCheckingRemoteConfig by mainViewModel.isCheckingRemoteConfig.collectAsStateWithLifecycle()
    val cookieStatus by mainViewModel.cookieStatus.collectAsStateWithLifecycle()
    val cookieSaving by mainViewModel.cookieSaving.collectAsStateWithLifecycle()
    val cookieError by mainViewModel.cookieError.collectAsStateWithLifecycle()
    val termsAccepted by mainViewModel.termsAccepted.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val openExternalUrl: (String) -> Unit = { rawUrl ->
        RemoteUrlValidator.safeExternalUrl(rawUrl)?.let { safeUrl ->
            runCatching {
                val intent = Intent(Intent.ACTION_VIEW, Uri.parse(safeUrl)).apply {
                    addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                }
                context.startActivity(intent)
            }
        }
    }
    var showOnDeviceSheet by rememberSaveable { mutableStateOf(false) }

    LaunchedEffect(showOnDeviceSheet) {
        if (showOnDeviceSheet) {
            mainViewModel.refreshTempCacheSize()
        }
    }

    val backStackEntry by navController.currentBackStackEntryAsState()
    val currentDest = backStackEntry?.destination

    val isTopLevel = primaryDestinations.any { dest ->
        when (dest.route) {
            HomeRoute -> currentDest?.hasRoute<HomeRoute>() == true
            QueueRoute -> currentDest?.hasRoute<QueueRoute>() == true
            HistoryRoute -> currentDest?.hasRoute<HistoryRoute>() == true
            SettingsRoute -> currentDest?.hasRoute<SettingsRoute>() == true
            else -> false
        }
    }

    val activeDownloadCount = activeQueue.count { it.status.isActive }

    LaunchedEffect(Unit) {
        mainViewModel.snackbarEvents.collect { msg ->
            snackbarHostState.showSnackbar(msg)
        }
    }

    LaunchedEffect(Unit) {
        mainViewModel.openHomeEvent.collect {
            if (navController.currentDestination != null) {
                navController.navigate(HomeRoute) {
                    popUpTo(navController.graph.findStartDestination().id) {
                        inclusive = false
                    }
                    launchSingleTop = true
                }
            }
        }
    }

    LaunchedEffect(pendingDownloadAction?.id, termsAccepted) {
        val action = pendingDownloadAction ?: return@LaunchedEffect
        if (termsAccepted != true || navController.currentDestination == null) return@LaunchedEffect
        when (action.kind) {
            DownloadNotificationActionKind.OPEN_HISTORY -> {
                navController.navigate(HistoryRoute) {
                    popUpTo(navController.graph.findStartDestination().id) {
                        saveState = true
                    }
                    launchSingleTop = true
                    restoreState = true
                }
            }
            DownloadNotificationActionKind.OPEN_QUEUE -> {
                navController.navigate(QueueRoute) {
                    popUpTo(navController.graph.findStartDestination().id) {
                        saveState = true
                    }
                    launchSingleTop = true
                    restoreState = true
                }
            }
            DownloadNotificationActionKind.RETRY_TASK -> {
                action.taskId?.let { mainViewModel.resumeOrRetryTask(it) }
                navController.navigate(QueueRoute) {
                    popUpTo(navController.graph.findStartDestination().id) {
                        saveState = true
                    }
                    launchSingleTop = true
                    restoreState = true
                }
            }
        }
        onDownloadActionHandled()
    }

    LaunchedEffect(pendingDownloadAction?.id, termsAccepted) {
        val action = pendingDownloadAction ?: return@LaunchedEffect
        if (termsAccepted != true || navController.currentDestination == null) return@LaunchedEffect
        when (action.kind) {
            DownloadNotificationActionKind.OPEN_HISTORY -> {
                navController.navigate(HistoryRoute) {
                    popUpTo(navController.graph.findStartDestination().id) {
                        saveState = true
                    }
                    launchSingleTop = true
                    restoreState = true
                }
            }
            DownloadNotificationActionKind.OPEN_QUEUE -> {
                navController.navigate(QueueRoute) {
                    popUpTo(navController.graph.findStartDestination().id) {
                        saveState = true
                    }
                    launchSingleTop = true
                    restoreState = true
                }
            }
            DownloadNotificationActionKind.RETRY_TASK -> {
                action.taskId?.let { mainViewModel.resumeOrRetryTask(it) }
                navController.navigate(QueueRoute) {
                    popUpTo(navController.graph.findStartDestination().id) {
                        saveState = true
                    }
                    launchSingleTop = true
                    restoreState = true
                }
            }
        }
        onDownloadActionHandled()
    }

    LaunchedEffect(Unit) {
        mainViewModel.openFormatSelection.collect {
            if (navController.currentDestination != null) {
                navController.navigate(FormatSelectionRoute) {
                    launchSingleTop = true
                }
            }
        }
    }

    LaunchedEffect(Unit) {
        mainViewModel.restartAppEvent.collect {
            onRestartApp()
        }
    }

    LaunchedEffect(Unit) {
        mainViewModel.openReleasePageEvent.collect { url ->
            runCatching {
                val intent = Intent(Intent.ACTION_VIEW, Uri.parse(url)).apply {
                    addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                }
                context.startActivity(intent)
            }
        }
    }

    if (!showSplashOverlay && termsAccepted == true) {
        val maintenanceActive = remoteConfig?.flags?.maintenanceMode == true
        val releasePrompt = appUpdatePrompt
        if (maintenanceActive) {
            MaintenanceModeDialog(
                message = remoteConfig?.flags?.maintenanceMessage.orEmpty(),
                isChecking = isCheckingRemoteConfig,
                onRetry = { mainViewModel.refreshRemoteConfig(forceRefresh = true) }
            )
        } else if (releasePrompt != null || pendingUpdate != null) {
            var canInstallUnknownApps by remember {
                mutableStateOf(context.packageManager.canRequestPackageInstalls())
            }
            var apkInstallError by remember(releasePrompt?.release?.tagName, appUpdateInstallState) {
                mutableStateOf<String?>(null)
            }
            val dialogLifecycleOwner = LocalLifecycleOwner.current
            DisposableEffect(dialogLifecycleOwner) {
                val observer = LifecycleEventObserver { _, event ->
                    if (event == Lifecycle.Event.ON_RESUME) {
                        canInstallUnknownApps = context.packageManager.canRequestPackageInstalls()
                    }
                }
                dialogLifecycleOwner.lifecycle.addObserver(observer)
                onDispose {
                    dialogLifecycleOwner.lifecycle.removeObserver(observer)
                }
            }

            val openReleasePage = {
                releasePrompt?.release?.releasePageUrl
                    ?.let { RemoteUrlValidator.safeHttpsUrl(it) }
                    ?.let { safeUrl ->
                        runCatching {
                            val intent = Intent(Intent.ACTION_VIEW, Uri.parse(safeUrl)).apply {
                                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                            }
                            context.startActivity(intent)
                        }
                    }
            }

            UnifiedUpdateDialog(
                appUpdate = releasePrompt,
                appInstallState = appUpdateInstallState,
                engineCandidate = pendingUpdate,
                engineUpdateState = updateState,
                canInstallUnknownApps = canInstallUnknownApps,
                appInstallError = apkInstallError,
                onOpenReleasePage = releasePrompt?.let { { openReleasePage() } },
                onContinueAnyway = releasePrompt?.let {
                    {
                        apkInstallError = null
                        mainViewModel.bypassIncompatibleAppUpdate()
                    }
                },
                onUpdateApp = { release ->
                    apkInstallError = null
                    mainViewModel.installCombinedUpdate(release)
                },
                onInstallVerifiedApk = { apkPath ->
                    if (!context.packageManager.canRequestPackageInstalls()) {
                        runCatching {
                            val settingsIntent = Intent(
                                Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES,
                                Uri.parse("package:${context.packageName}")
                            ).apply {
                                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                            }
                            context.startActivity(settingsIntent)
                        }.onFailure {
                            openReleasePage()
                        }
                        return@UnifiedUpdateDialog
                    }

                    val apkFile = File(apkPath)
                    if (!apkFile.exists()) {
                        apkInstallError = "Downloaded APK is missing. Install it from GitHub Releases."
                        return@UnifiedUpdateDialog
                    }

                    when (val compat = ApkInstallValidator.checkCompatibility(context, apkFile)) {
                        ApkCompatibilityResult.SignatureMismatch -> {
                            apkInstallError = "Signed with a different key. Uninstall Vido once, then install the latest release."
                            return@UnifiedUpdateDialog
                        }
                        is ApkCompatibilityResult.PackageNameMismatch -> {
                            apkInstallError = "This APK uses a different package (${compat.actual}). Install it from GitHub Releases."
                            return@UnifiedUpdateDialog
                        }
                        is ApkCompatibilityResult.VersionDowngrade -> {
                            apkInstallError = "This APK (code ${compat.apkCode}) is older than your installed version (${compat.installedCode})."
                            return@UnifiedUpdateDialog
                        }
                        ApkCompatibilityResult.ApkUnreadable -> {
                            apkInstallError = "Couldn't read the downloaded APK. Download it from GitHub Releases."
                            return@UnifiedUpdateDialog
                        }
                        ApkCompatibilityResult.Compatible -> Unit
                    }

                    runCatching { apkFile.setReadable(true, false) }
                    runCatching {
                        val apkUri = FileProvider.getUriForFile(
                            context,
                            "${context.packageName}.fileprovider",
                            apkFile
                        )
                        val installIntent = Intent(Intent.ACTION_VIEW).apply {
                            setDataAndType(apkUri, "application/vnd.android.package-archive")
                            clipData = ClipData.newRawUri(apkFile.name, apkUri)
                            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_GRANT_READ_URI_PERMISSION)
                        }
                        context.startActivity(installIntent)
                    }.onFailure {
                        openReleasePage()
                    }
                },
                onUpdateEngine = mainViewModel::installRequiredUpdate,
                onRestartApp = onRestartApp
            )
        }
    }

    fun navigateTopLevel(route: Any) {
        navController.navigate(route) {
            popUpTo(navController.graph.findStartDestination().id) {
                saveState = true
            }
            launchSingleTop = true
            restoreState = true
        }
    }

    val backgroundTint = MaterialTheme.colorScheme.background
    val previewBackgroundPainter = if (LocalInspectionMode.current) {
        painterResource(R.drawable.img_vido_background)
    } else {
        null
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(backgroundTint)
    ) {
        AsyncImage(
            model = R.drawable.img_vido_background,
            contentDescription = null,
            placeholder = previewBackgroundPainter,
            error = previewBackgroundPainter,
            contentScale = ContentScale.Crop,
            modifier = Modifier.fillMaxSize()
        )
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(
                    Brush.verticalGradient(
                        0.0f to backgroundTint.copy(alpha = 0.04f),
                        0.45f to backgroundTint.copy(alpha = 0.28f),
                        1.0f to backgroundTint.copy(alpha = 0.08f)
                    )
                )
        )

        Crossfade(
            targetState = termsAccepted,
            animationSpec = VidoMotion.fluidTween(VidoMotion.DURATION_MEDIUM),
            label = "terms_gate_crossfade",
            modifier = Modifier.fillMaxSize()
        ) { accepted ->
            when (accepted) {
                null -> Box(modifier = Modifier.fillMaxSize())
                false -> TermsAndConditionsScreen(
                    isFirstLaunch = true,
                    onAccept = mainViewModel::acknowledgeAuthorizedUse,
                    onDecline = onDeclineTerms,
                    modifier = Modifier.windowInsetsPadding(
                        WindowInsets.safeDrawing.only(WindowInsetsSides.Top + WindowInsetsSides.Horizontal)
                    )
                )
                true -> Box(modifier = Modifier.fillMaxSize()) {
        val showFloatingBottomBar = !useRail && isTopLevel
        val scaffoldInsets = if (showFloatingBottomBar) {
            WindowInsets.safeDrawing.only(WindowInsetsSides.Top + WindowInsetsSides.Horizontal)
        } else {
            WindowInsets.safeDrawing
        }

        Scaffold(
            containerColor = Color.Transparent,
            contentWindowInsets = scaffoldInsets,
            snackbarHost = {
                VidoSnackbarHost(
                    hostState = snackbarHostState,
                    modifier = if (showFloatingBottomBar) {
                        Modifier
                            .windowInsetsPadding(WindowInsets.navigationBars)
                            .padding(bottom = 92.dp)
                    } else {
                        Modifier
                    }
                )
            }
        ) { innerPadding ->
        Row(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
        ) {
            if (useRail && isTopLevel) {
                NavigationRail(
                    containerColor = MaterialTheme.colorScheme.surfaceContainerLow.copy(alpha = 0.88f),
                    contentColor = MaterialTheme.colorScheme.onSurface
                ) {
                    val railColors = NavigationRailItemDefaults.colors(
                        selectedIconColor = MaterialTheme.colorScheme.primary,
                        selectedTextColor = MaterialTheme.colorScheme.primary,
                        indicatorColor = MaterialTheme.colorScheme.surfaceContainerHighest,
                        unselectedIconColor = MaterialTheme.colorScheme.onSurfaceVariant,
                        unselectedTextColor = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    primaryDestinations.forEach { dest ->
                        val selected = isDestinationSelected(currentDest, dest.route)
                        val label = stringResource(dest.labelRes)
                        NavigationRailItem(
                            selected = selected,
                            onClick = { navigateTopLevel(dest.route) },
                            colors = railColors,
                            icon = {
                                if (dest.route == QueueRoute && activeDownloadCount > 0) {
                                    BadgedBox(
                                        badge = {
                                            Badge(
                                                containerColor = MaterialTheme.colorScheme.primary,
                                                contentColor = MaterialTheme.colorScheme.onPrimary
                                            ) { Text("$activeDownloadCount") }
                                        }
                                    ) {
                                        Icon(
                                            if (selected) dest.selectedIcon else dest.unselectedIcon,
                                            contentDescription = label
                                        )
                                    }
                                } else {
                                    Icon(
                                        if (selected) dest.selectedIcon else dest.unselectedIcon,
                                        contentDescription = label
                                    )
                                }
                            },
                            label = { Text(label, maxLines = 1) },
                            modifier = Modifier.testTag(dest.testTag)
                        )
                    }
                }
            }

            Box(modifier = Modifier.weight(1f).fillMaxSize()) {
                NavHost(
                    navController = navController,
                    startDestination = HomeRoute,
                    enterTransition = {
                        val fromIdx = destinationOrder(initialState.destination)
                        val toIdx = destinationOrder(targetState.destination)
                        when {
                            targetState.destination.hasRoute<StreamPlayerRoute>() ->
                                slideInVertically(VidoMotion.fluidOffsetTween(VidoMotion.DURATION_MEDIUM)) { it / 3 } +
                                    fadeIn(VidoMotion.fluidTween(VidoMotion.DURATION_MEDIUM))
                            fromIdx != null && toIdx != null && fromIdx != toIdx -> {
                                val dir = if (toIdx > fromIdx) 1 else -1
                                slideInHorizontally(VidoMotion.fluidOffsetTween(VidoMotion.DURATION_TAB)) { (it * 0.08f).toInt() * dir } +
                                    fadeIn(VidoMotion.fluidTween(VidoMotion.DURATION_TAB))
                            }
                            else ->
                                slideInHorizontally(VidoMotion.fluidOffsetTween(280)) { (it * 0.16f).toInt() } +
                                    fadeIn(VidoMotion.fluidTween(240))
                        }
                    },
                    exitTransition = {
                        val fromIdx = destinationOrder(initialState.destination)
                        val toIdx = destinationOrder(targetState.destination)
                        when {
                            targetState.destination.hasRoute<StreamPlayerRoute>() ->
                                fadeOut(VidoMotion.fluidTween(VidoMotion.DURATION_SHORT))
                            fromIdx != null && toIdx != null && fromIdx != toIdx -> {
                                val dir = if (toIdx > fromIdx) -1 else 1
                                slideOutHorizontally(VidoMotion.fluidOffsetTween(VidoMotion.DURATION_TAB)) { (it * 0.08f).toInt() * dir } +
                                    fadeOut(VidoMotion.fluidTween(VidoMotion.DURATION_TAB))
                            }
                            else ->
                                slideOutHorizontally(VidoMotion.fluidOffsetTween(280)) { -(it * 0.10f).toInt() } +
                                    fadeOut(VidoMotion.fluidTween(220))
                        }
                    },
                    popEnterTransition = {
                        val fromIdx = destinationOrder(initialState.destination)
                        val toIdx = destinationOrder(targetState.destination)
                        when {
                            initialState.destination.hasRoute<StreamPlayerRoute>() ->
                                fadeIn(VidoMotion.fluidTween(VidoMotion.DURATION_MEDIUM))
                            fromIdx != null && toIdx != null && fromIdx != toIdx -> {
                                val dir = if (toIdx > fromIdx) 1 else -1
                                slideInHorizontally(VidoMotion.fluidOffsetTween(VidoMotion.DURATION_TAB)) { (it * 0.08f).toInt() * dir } +
                                    fadeIn(VidoMotion.fluidTween(VidoMotion.DURATION_TAB))
                            }
                            else ->
                                slideInHorizontally(VidoMotion.fluidOffsetTween(280)) { -(it * 0.10f).toInt() } +
                                    fadeIn(VidoMotion.fluidTween(240))
                        }
                    },
                    popExitTransition = {
                        val fromIdx = destinationOrder(initialState.destination)
                        val toIdx = destinationOrder(targetState.destination)
                        when {
                            initialState.destination.hasRoute<StreamPlayerRoute>() ->
                                slideOutVertically(VidoMotion.fluidOffsetTween(VidoMotion.DURATION_MEDIUM)) { it / 3 } +
                                    fadeOut(VidoMotion.fluidTween(VidoMotion.DURATION_SHORT))
                            fromIdx != null && toIdx != null && fromIdx != toIdx -> {
                                val dir = if (toIdx > fromIdx) -1 else 1
                                slideOutHorizontally(VidoMotion.fluidOffsetTween(VidoMotion.DURATION_TAB)) { (it * 0.08f).toInt() * dir } +
                                    fadeOut(VidoMotion.fluidTween(VidoMotion.DURATION_TAB))
                            }
                            else ->
                                slideOutHorizontally(VidoMotion.fluidOffsetTween(280)) { (it * 0.16f).toInt() } +
                                    fadeOut(VidoMotion.fluidTween(220))
                        }
                    }
                ) {
                    composable<HomeRoute> {
                        val recentItems = remember(history) { history.take(2) }
                        HomeScreen(
                            urlInput = urlInput,
                            extractionState = extractionState,
                            onUrlChange = mainViewModel::updateUrlInput,
                            onAnalyzeClick = mainViewModel::analyzeUrl,
                            onClearError = mainViewModel::clearExtractionError,
                            activeCount = activeDownloadCount,
                            recentItems = recentItems,
                            onOpenQueue = { navigateTopLevel(QueueRoute) },
                            onOpenHistory = { navigateTopLevel(HistoryRoute) },
                            onRetryUrl = mainViewModel::retryAnalyze,
                            onOpenAuthSettings = { navigateTopLevel(SettingsRoute) },
                            onBuildTechnicalReport = mainViewModel::buildTechnicalDetailsReport,
                            onSignInYouTube = { failedUrl ->
                                mainViewModel.rememberUrlForCookieRetry(failedUrl)
                                mainViewModel.clearCookieError()
                                navController.navigate(CookieSignInRoute) { launchSingleTop = true }
                            },
                            onImportCookiesForUrl = { uri, failedUrl ->
                                mainViewModel.importCookiesFromUri(uri, retryUrl = failedUrl)
                            },
                            onOpenOnDeviceProof = { showOnDeviceSheet = true },
                            announcement = remoteConfig?.announcement?.takeIf {
                                it.isDisplayable && (it.id.isBlank() || it.id != preferences.dismissedAnnouncementId)
                            },
                            sponsors = if (remoteConfig?.flags?.sponsorSectionEnabled != false) {
                                remoteConfig?.sponsors.orEmpty()
                            } else {
                                emptyList()
                            },
                            onOpenExternalUrl = openExternalUrl,
                            socials = if (remoteConfig?.flags?.socialsSectionEnabled != false) {
                                remoteConfig?.socials.orEmpty()
                            } else {
                                emptyList()
                            },
                            onCopyPromoCode = { code ->
                                mainViewModel.notifyMessage(context.getString(R.string.sponsor_copy_code_toast, code))
                            },
                            onDismissAnnouncement = mainViewModel::dismissAnnouncement
                        )
                    }

                    composable<FormatSelectionRoute> {
                        val metadata = (extractionState as? ExtractionUiState.Success)?.metadata
                        FormatSelectionScreen(
                            metadata = metadata,
                            preferences = preferences,
                            duplicatePrompt = duplicatePrompt,
                            onBack = { navController.popBackStack() },
                            onPlayPreview = { request ->
                                mainViewModel.startStreamPlayback(request)
                                navController.navigate(StreamPlayerRoute) {
                                    launchSingleTop = true
                                }
                            },
                            onPlayUnavailable = mainViewModel::notifyPlaybackUnavailable,
                            onOpenAllFormats = {
                                navController.navigate(AllFormatsRoute) {
                                    launchSingleTop = true
                                }
                            },
                            onEnqueueSingle = { meta, kind, vid, aud, ext, name, subs, subLang, embedMeta, embedThumb, copy, sbCats ->
                                mainViewModel.requestSingleDownload(
                                    metadata = meta,
                                    mediaKind = kind,
                                    videoFormat = vid,
                                    audioFormat = aud,
                                    outputContainer = ext,
                                    filenameBase = name,
                                    downloadSubtitles = subs,
                                    subtitleLang = subLang,
                                    embedMetadata = embedMeta,
                                    embedThumbnail = embedThumb,
                                    preferStreamCopy = copy,
                                    sponsorBlockCategories = sbCats
                                )
                            },
                            onEnqueuePlaylist = mainViewModel::enqueuePlaylistEntries,
                            onConfirmDuplicate = mainViewModel::confirmDuplicateDownload,
                            onDismissDuplicate = mainViewModel::dismissDuplicatePrompt,
                            onGoToQueue = { navigateTopLevel(QueueRoute) },
                            onSaveSitePreset = mainViewModel::saveSitePreset
                        )
                    }

                    composable<AllFormatsRoute> {
                        val metadata = (extractionState as? ExtractionUiState.Success)?.metadata
                        AllFormatsScreen(
                            metadata = metadata,
                            preferences = preferences,
                            capabilities = engineState.capabilities,
                            onBack = { navController.popBackStack() },
                            onEnqueueSingle = { meta, kind, vid, aud, ext, name, subs, subLang, embedMeta, embedThumb, copy, sbCats ->
                                mainViewModel.requestSingleDownload(
                                    metadata = meta,
                                    mediaKind = kind,
                                    videoFormat = vid,
                                    audioFormat = aud,
                                    outputContainer = ext,
                                    filenameBase = name,
                                    downloadSubtitles = subs,
                                    subtitleLang = subLang,
                                    embedMetadata = embedMeta,
                                    embedThumbnail = embedThumb,
                                    preferStreamCopy = copy,
                                    sponsorBlockCategories = sbCats
                                )
                            },
                            onGoToQueue = { navigateTopLevel(QueueRoute) }
                        )
                    }

                    composable<StreamPlayerRoute> {
                        StreamPlayerScreen(
                            request = activePlayback,
                            onBack = {
                                mainViewModel.clearStreamPlayback()
                                navController.popBackStack()
                            }
                        )
                    }

                    composable<QueueRoute> {
                        QueueScreen(
                            tasks = activeQueue,
                            onPause = mainViewModel::pauseTask,
                            onResumeOrRetry = mainViewModel::resumeOrRetryTask,
                            onCancel = mainViewModel::cancelTask,
                            onGoHome = { navigateTopLevel(HomeRoute) },
                            onOpenAuthSettings = { navigateTopLevel(SettingsRoute) },
                            onBuildTechnicalReport = mainViewModel::buildTechnicalDetailsReport
                        )
                    }

                    composable<HistoryRoute> {
                        HistoryScreen(
                            items = history,
                            onDelete = mainViewModel::deleteTask,
                            onClearCompleted = mainViewModel::clearCompleted,
                            onGoHome = { navigateTopLevel(HomeRoute) },
                            activeQueue = activeQueue,
                            runtimeCacheBytes = tempCacheBytes + engineCacheBytes
                        )
                    }

                    composable<ToolboxRoute> {
                        val toolboxVm: ToolboxViewModel = hiltViewModel()
                        val toolboxState by toolboxVm.uiState.collectAsStateWithLifecycle()
                        ToolboxScreen(
                            uiState = toolboxState,
                            engineState = engineState,
                            onBack = { navController.popBackStack() },
                            onImportUri = toolboxVm::importMediaUri,
                            onExtractAudio = toolboxVm::extractAudio,
                            onRemux = toolboxVm::remuxStreamCopy,
                            onStripMetadata = toolboxVm::stripMetadata
                        )
                    }

                    composable<SettingsRoute> {
                        LaunchedEffect(Unit) {
                            mainViewModel.refreshTempCacheSize()
                            mainViewModel.refreshCookieStatus()
                        }
                        SettingsScreen(
                            preferences = preferences,
                            tempCacheBytes = tempCacheBytes,
                            engineCacheBytes = engineCacheBytes,
                            onStorageModeChange = mainViewModel::setStorageMode,
                            onSafFolderPicked = mainViewModel::setSafFolder,
                            onClearTempCache = mainViewModel::clearTempCache,
                            onClearEngineCache = mainViewModel::clearEngineRuntimeCache,
                            onMaxConcurrentChange = mainViewModel::setMaxConcurrent,
                            onSpeedLimitChange = mainViewModel::setSpeedLimitKbps,
                            onMaxRetriesChange = mainViewModel::setMaxRetries,
                            onDuplicateCheckChange = mainViewModel::setDuplicateCheck,
                            onPreferStreamCopyChange = mainViewModel::setPreferStreamCopy,
                            onEmbedMetadataChange = mainViewModel::setEmbedMetadata,
                            onEmbedThumbnailChange = mainViewModel::setEmbedThumbnail,
                            onDefaultVideoContainerChange = mainViewModel::setDefaultVideoContainer,
                            onDefaultAudioFormatChange = mainViewModel::setDefaultAudioFormat,
                            onFilenameTemplateChange = mainViewModel::setFilenameTemplate,
                            onOpenToolbox = { navController.navigate(ToolboxRoute) { launchSingleTop = true } },
                            cookieStatus = cookieStatus,
                            onOpenYouTubeSignIn = {
                                mainViewModel.clearCookieError()
                                navController.navigate(CookieSignInRoute) { launchSingleTop = true }
                            },
                            onImportCookiesUri = { uri -> mainViewModel.importCookiesFromUri(uri) },
                            onClearCookies = mainViewModel::clearSavedCookies,
                            onCookiesEnabledChange = mainViewModel::setCookiesEnabled,
                            onOpenTerms = { navController.navigate(TermsRoute) { launchSingleTop = true } },
                            onOpenOnDeviceProof = { showOnDeviceSheet = true },
                            onAutoFreeFfmpegChange = mainViewModel::setAutoFreeFfmpeg,
                            onSponsorBlockEnabledChange = mainViewModel::setSponsorBlockEnabled,
                            onToggleSponsorBlockCategory = mainViewModel::toggleSponsorBlockCategory,
                            onSaveSitePreset = mainViewModel::saveSitePreset,
                            onDeleteSitePreset = mainViewModel::deleteSitePreset,
                            socials = if (remoteConfig?.flags?.socialsSectionEnabled != false) {
                                remoteConfig?.socials.orEmpty()
                            } else {
                                emptyList()
                            },
                            onOpenExternalUrl = openExternalUrl
                        )
                    }

                    composable<TermsRoute> {
                        TermsAndConditionsScreen(
                            isFirstLaunch = false,
                            onBack = { navController.popBackStack() }
                        )
                    }

                    composable<CookieSignInRoute> {
                        CookieSignInScreen(
                            isSaving = cookieSaving,
                            errorMessage = cookieError,
                            onBack = {
                                mainViewModel.clearCookieError()
                                navController.popBackStack()
                            },
                            onSaveCookies = {
                                mainViewModel.saveCookiesFromWebView(
                                    onSaved = { navController.popBackStack() }
                                )
                            },
                            onClearError = mainViewModel::clearCookieError
                        )
                    }
                }
            }
        }
    }

        AnimatedVisibility(
            visible = showFloatingBottomBar,
            enter = slideInVertically(VidoMotion.fluidOffsetTween(VidoMotion.DURATION_TAB)) { it } +
                fadeIn(VidoMotion.fluidTween(VidoMotion.DURATION_TAB)),
            exit = slideOutVertically(VidoMotion.fluidOffsetTween(VidoMotion.DURATION_TAB)) { it } +
                fadeOut(VidoMotion.fluidTween(VidoMotion.DURATION_SHORT)),
            modifier = Modifier.align(Alignment.BottomCenter)
        ) {
            FloatingBottomBar(
                destinations = primaryDestinations,
                currentDestination = currentDest,
                activeDownloadCount = activeDownloadCount,
                onNavigate = ::navigateTopLevel
            )
        }
                }
            }
        }

        VidoSplashOverlay(
            visible = showSplashOverlay,
            onFinished = onSplashFinished
        )

        if (showOnDeviceSheet) {
            OnDeviceTrustSheet(
                engineState = engineState,
                pythonCacheBytes = pythonCacheBytes,
                ffmpegCacheBytes = ffmpegCacheBytes,
                activeDownloadCount = activeDownloadCount,
                onFreeFfmpeg = mainViewModel::clearFfmpegRuntimeCache,
                onFreeAllRuntime = mainViewModel::clearEngineRuntimeCache,
                onDismiss = { showOnDeviceSheet = false },
                autoFreeFfmpeg = preferences.autoFreeFfmpeg,
                onAutoFreeFfmpegChange = mainViewModel::setAutoFreeFfmpeg
            )
        }
    }
}

private fun destinationOrder(destination: androidx.navigation.NavDestination?): Int? = when {
    destination?.hasRoute<HomeRoute>() == true -> 0
    destination?.hasRoute<QueueRoute>() == true -> 1
    destination?.hasRoute<HistoryRoute>() == true -> 2
    destination?.hasRoute<SettingsRoute>() == true -> 3
    else -> null
}

private fun isDestinationSelected(
    destination: androidx.navigation.NavDestination?,
    route: Any
): Boolean {
    return when (route) {
        HomeRoute -> destination?.hasRoute<HomeRoute>() == true
        QueueRoute -> destination?.hasRoute<QueueRoute>() == true
        HistoryRoute -> destination?.hasRoute<HistoryRoute>() == true
        SettingsRoute -> destination?.hasRoute<SettingsRoute>() == true
        else -> false
    }
}
