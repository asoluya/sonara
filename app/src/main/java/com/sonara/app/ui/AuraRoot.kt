package com.sonara.app.ui

import android.Manifest
import android.content.Intent
import android.net.Uri
import android.provider.Settings
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.animation.*
import androidx.compose.animation.core.*
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.saveable.rememberSaveableStateHolder
import androidx.compose.ui.*
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.BlurEffect
import androidx.compose.ui.graphics.TileMode
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.blur
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.focus.focusProperties
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.changedToDown
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.boundsInWindow
import androidx.compose.ui.layout.onGloballyPositioned
import android.content.res.Configuration
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.unit.*
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import com.sonara.app.AuraApplication
import com.sonara.app.AuraViewModel
import com.sonara.app.BuildConfig
import com.sonara.app.data.PREDICTIVE_BACK_MAX_PROGRESS
import com.sonara.app.data.SongSort
import com.sonara.app.update.AppUpdateManager
import com.sonara.app.update.UpdateInfo
import com.sonara.app.ui.navigation.*
import com.sonara.app.ui.player.LocalSongActions
import com.sonara.app.ui.player.LocalSongGridMenu
import com.sonara.app.ui.player.SongGridMenuRequest
import com.sonara.app.ui.player.SongGridMenuSheet
import com.sonara.app.ui.player.LocalOpenTagEditor
import com.sonara.app.ui.player.PlayerNavigationGeometry
import com.sonara.app.ui.player.SongActionRequest
import com.sonara.app.ui.player.SongActionsSheet
import com.sonara.app.ui.player.LyricShareRoute
import com.sonara.app.ui.player.LyricShareTransitionState
import com.sonara.app.ui.player.LocalLyricShareTransition
import com.sonara.app.ui.player.playerMiniBlurRadius
import com.sonara.app.ui.player.playerTransitionBlurRadius
import com.itos.coui.search.CouiSearchBarDefaults
import com.itos.coui.search.SearchBar
import com.itos.coui.search.rememberCouiSearchBarState
import com.itos.coui.theme.CouiColorScheme
import com.itos.coui.theme.CouiTheme
import com.kyant.backdrop.backdrops.layerBackdrop
import com.kyant.backdrop.backdrops.rememberLayerBackdrop
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlin.math.abs
import kotlin.math.roundToInt
import top.yukonga.miuix.kmp.basic.*
import top.yukonga.miuix.kmp.icon.MiuixIcons
import top.yukonga.miuix.kmp.icon.extended.*
import top.yukonga.miuix.kmp.theme.*

@Composable
fun AuraRoot(model: AuraViewModel) {
    ProvideAuraAppTheme {
        AuraAdaptiveLayout {
            val context = LocalContext.current
            val oobePreferences = remember(context) { context.getSharedPreferences("oobe", android.content.Context.MODE_PRIVATE) }
            var showOobe by rememberSaveable {
                mutableStateOf(!oobePreferences.getBoolean("completed", false))
            }
            val surface = MiuixTheme.colorScheme.surface
            val advancedMaterial = LocalAdvancedMaterialEnabled.current
            AnimatedContent(
                targetState = showOobe,
                transitionSpec = {
                    if (targetState) {
                        (slideInHorizontally(SonaraMotion.pageSpring()) { -it / 3 } + fadeIn(SonaraMotion.fadeTween(260)) + scaleIn(SonaraMotion.pageSpring(), initialScale = .975f)) togetherWith
                            (slideOutHorizontally(SonaraMotion.pageSpring()) { it / 7 } + fadeOut(SonaraMotion.fadeTween(220)) + scaleOut(SonaraMotion.pageSpring(), targetScale = .985f))
                    } else {
                        (slideInHorizontally(SonaraMotion.pageSpring()) { it / 7 } + fadeIn(SonaraMotion.fadeTween(260)) + scaleIn(SonaraMotion.pageSpring(), initialScale = .985f)) togetherWith
                            (slideOutHorizontally(SonaraMotion.pageSpring()) { -it / 3 } + fadeOut(SonaraMotion.fadeTween(220)) + scaleOut(SonaraMotion.pageSpring(), targetScale = .975f))
                    }
                },
                label = "oobeRootTransition",
                modifier = Modifier.fillMaxSize().background(surface),
            ) { oobeVisible ->
                val rootBlurRadius by transition.animateFloat(
                    transitionSpec = { SonaraMotion.pageSpring() },
                    label = "oobeRootBlur",
                ) { state ->
                    if (!advancedMaterial) 0f
                    else if (showOobe) {
                        if (state == EnterExitState.PostExit) 14f else 0f
                    } else {
                        if (state == EnterExitState.PreEnter) 14f else 0f
                    }
                }
                Box(Modifier.fillMaxSize().then(if (rootBlurRadius > 0.1f) Modifier.blur(rootBlurRadius.dp) else Modifier)) {
                    if (oobeVisible) {
                        OobeFlow(
                            model = model,
                            onFinished = {
                                oobePreferences.edit().putBoolean("completed", true).apply()
                                showOobe = false
                            },
                        )
                    } else {
                        AuraShell(model, onEnterOobe = { showOobe = true })
                    }
                }
            }
        }
    }
}

@Composable
internal fun ProvideAuraCouiTheme(content: @Composable () -> Unit) {
    val scheme = MiuixTheme.colorScheme
    val dark = scheme.surface.luminance() < .5f
    val couiColors = remember(scheme, dark) {
        CouiColorScheme(
            accent = scheme.primary,
            onAccent = scheme.onPrimary,
            surface = scheme.surface,
            container = scheme.surfaceContainer,
            onSurface = scheme.onSurface,
            onSurfaceVariant = scheme.onSurfaceVariantSummary,
            outlineVariant = scheme.outline,
            background = scheme.background,
            card = scheme.surfaceContainer,
        )
    }
    CouiTheme(
        darkTheme = dark,
        colorScheme = couiColors,
        materialTint = Color.Transparent,
        content = content,
    )
}

/** HyperChanger Shell ownership: retained page stack, delayed pop, per-page gesture owner. */
@Composable
private fun AuraShell(model: AuraViewModel, onEnterOobe: () -> Unit = {}) {
    val context = LocalContext.current
    val settings = model.settings.value
    val miniBlurRadius = playerMiniBlurRadius(rememberModuleNavigationMaterial(settings.navigation).blur)
    var permissionDenied by rememberSaveable { mutableStateOf(false) }
    val permission = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        permissionDenied = !granted
        model.refreshLibrary()
    }
    val requestPermission: () -> Unit = {
        if (permissionDenied) context.startActivity(Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.parse("package:${context.packageName}")))
        else permission.launch(Manifest.permission.READ_MEDIA_AUDIO)
    }
    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) { model.refreshLibrary() }
    val selected = rememberSaveable { mutableIntStateOf(0) }
    // Pure local mode has no 我的 tab; never stay on it.
    if (!model.cloudEnabled && selected.intValue == 1) selected.intValue = 0
    // Home sub-tab (推荐/排行/电台), lifted out of HomePage in r11: the strip
    // renders in the root AppPage's header slot, so the shell holds its
    // state. r12: 排行 joined as the middle tab — its content is the Kugou
    // charts, whose only home this is now (the 我的 page's own charts
    // section was deleted in the same round).
    // r24 removed the strip (and the persisted state with it); r25
    // restores both at the user's reversal — the title row stays gone.
    var homeTab by rememberSaveable { mutableIntStateOf(0) }
    val homeTabs = listOf(
        tr("home_tab_recommend", "推荐"),
        tr("home_tab_ranking", "排行"),
        tr("home_tab_radio", "电台"),
    )
    // Persisted indices from older builds: 1 meant 电台 in r11 builds and
    // 排行榜 in r9-era builds — it lands on 排行 now, harmless either way;
    // 2 has meant 电台 since r9 and still does. Out-of-range values (3 was
    // the long-gone 本地 sub-tab) clamp to 推荐 and write back once, so the
    // stored state converges instead of re-clamping on every recomposition.
    val homeTabActive = if (homeTab in homeTabs.indices) homeTab else 0
    LaunchedEffect(homeTabActive) {
        if (homeTab != homeTabActive) homeTab = homeTabActive
    }
    // r22: the three home tabs also swipe. The pager and the persisted
    // tab state are kept in two-way sync: a settled swipe writes the
    // tab state, a tab-strip click (or any other homeTab write)
    // animates the pager. The settled page is the source the strip
    // highlights, so click and swipe land identically. The pager's
    // scroll state also feeds the unified glass-motion signal below —
    // while a swipe runs, two tab pages are visible at once and the
    // header glass freezes its lens exactly as it does for every
    // other motion in the shell (r11 caliber, unchanged semantics).
    val homePagerState = rememberPagerState(initialPage = homeTabActive) { homeTabs.size }
    var homePagerMotion by remember { mutableStateOf(false) }
    LaunchedEffect(homePagerState) {
        snapshotFlow { homePagerState.settledPage }.collect { homeTab = it }
    }
    LaunchedEffect(homePagerState) {
        snapshotFlow { homePagerState.isScrollInProgress }.collect { homePagerMotion = it }
    }
    LaunchedEffect(homeTabActive) {
        if (homePagerState.currentPage != homeTabActive && !homePagerState.isScrollInProgress) {
            homePagerState.animateScrollToPage(homeTabActive)
        }
    }
    val pages = remember { mutableStateListOf<String>() }
    val tagEditorExitGuard = remember { TagEditorExitGuard() }
    val seamless = remember { SeamlessNavigationState() }
    val lyricShareTransition = remember { LyricShareTransitionState() }
    val scope = rememberCoroutineScope()
    var closing by remember { mutableStateOf(false) }
    var closingIndex by remember { mutableIntStateOf(-1) }
    // Motion bookkeeping for the r11 draw gates and glass freeze. The top stack
    // page publishes stackTopMotion (seamless pages from their AnimatedVisibility
    // composition, plain pages from a snapshotFlow effect since r16); the
    // AnimatedContent lambda writes tabTransitionActive from its composition.
    // Both are read at draw phase by the gates below and via derivedStateOf by
    // the glass freeze — never in a composition that would loop on them.
    // r17: the draw gates consult stackTopMotion only while the top page is a
    // seamless entry or the lyric-share sheet (see topIsPlainFade); for plain
    // fades it now feeds only the glass freeze, where its publish lag is
    // harmless.
    var stackTopMotion by remember { mutableStateOf(false) }
    var tabTransitionActive by remember { mutableStateOf(false) }
    var playerOpen by rememberSaveable { mutableStateOf(false) }
    var playerReturnIndex by rememberSaveable { mutableIntStateOf(-1) }
    var restoreLyricsRequest by remember { mutableIntStateOf(0) }
    var playerExpansion by remember { mutableFloatStateOf(0f) }
    val mainActivity = context as com.sonara.app.MainActivity
    val mediaPlayerRequest = mainActivity.mediaPlayerRequest
    var handledMediaPlayerRequest by rememberSaveable { mutableIntStateOf(0) }
    LaunchedEffect(mediaPlayerRequest, model.current) {
        if (mediaPlayerRequest > handledMediaPlayerRequest && model.current != null) {
            handledMediaPlayerRequest = mediaPlayerRequest
            if (model.app.nowPlaying.state.value.openFromNotification) playerOpen = true
        }
    }
    var songActions by remember { mutableStateOf<SongActionRequest?>(null) }
    var songActionsOpen by remember { mutableStateOf(false) }
    var songGridMenu by remember { mutableStateOf<SongGridMenuRequest?>(null) }
    var songGridMenuOpen by remember { mutableStateOf(false) }
    var pendingUpdate by remember { mutableStateOf<UpdateInfo?>(AppUpdateManager.startupUpdatePending) }
    LaunchedEffect(Unit) {
        if (AppUpdateManager.startupUpdateChecked) {
            pendingUpdate = AppUpdateManager.startupUpdatePending
            return@LaunchedEffect
        }
        var resolved: UpdateInfo? = null
        for (attempt in 0 until 3) {
            if (attempt > 0) delay(3_000L)
            val result = withContext(Dispatchers.IO) {
                runCatching { AppUpdateManager.fetchUpdateInfo() }
            }
            if (result.isSuccess) {
                resolved = result.getOrNull()
                break
            }
        }
        val info = resolved ?: return@LaunchedEffect
        AppUpdateManager.startupUpdateChecked = true
        if (AppUpdateManager.isUpdateAvailable(info)) {
            AppUpdateManager.startupUpdatePending = info
            pendingUpdate = info
        }
    }
    LaunchedEffect(model.current) { if (model.current == null) playerOpen = false }
    // r21: one-shot outcome messages from ViewModel actions (playlist
    // collect/uncollect) surface as a Toast here — the single root
    // consumer, so a message can never double-fire from stacked pages.
    LaunchedEffect(model.actionMessage) {
        val message = model.actionMessage ?: return@LaunchedEffect
        Toast.makeText(context, message, Toast.LENGTH_SHORT).show()
        model.clearActionMessage()
    }
    // r18: warm the search landing's data once the shell has settled —
    // the hot-search boards were only fetched on the search page's own
    // first composition, so a cold start paid that request (plus the
    // landing's full recomposition and first artwork decodes) inside the
    // page transition and dropped frames exactly once per process.
    LaunchedEffect(Unit) {
        delay(600)
        model.prefetchSearchLanding()
        // r22: the same delayed, off-first-frame point also warms the
        // home feeds and the 我的 page's cloud-drive count (see
        // prefetchHomeAndMine) — "open the app and the resources are
        // already loading", with nothing added to the cold-start path
        // itself.
        model.prefetchHomeAndMine()
    }
    // r37: pre-composition warm-up of every main destination. The data
    // and artwork prefetches above left one cost unpaid: a destination's
    // FIRST composition itself — the 我的 tab (CloudHubPage) only ever
    // composed on its first tap, so that tap paid the whole subtree's
    // composition + measure + first layout (plus one-time class loading
    // and Coil first-decodes for its rows) inside the tab transition
    // and hitched once per process; the home pager's 排行/电台 pages
    // and the search landing had the same once-per-process hitch on
    // their first swipe/open. Once the shell has settled (well after
    // the first interactive frame — nothing here touches the cold-start
    // path), each not-yet-visited destination is mounted once in the
    // invisible host at the bottom of the shell (see below) for a few
    // frames and then unmounted: the one-time costs land in startup
    // idle time, and a later real entry re-composes against warm
    // classes, caches and image pipelines. Destinations the user
    // already reached on their own are skipped.
    var warmupTarget by remember { mutableStateOf<String?>(null) }
    LaunchedEffect(Unit) {
        delay(1_500)
        val steps: List<Pair<String, () -> Boolean>> = listOf(
            "mine" to { !model.cloudEnabled || selected.intValue == 1 },
            "ranking" to { homePagerState.settledPage == 1 },
            "radio" to { homePagerState.settledPage == 2 },
            "search" to { pages.contains("search") },
        )
        for ((target, visited) in steps) {
            if (visited()) continue
            warmupTarget = target
            delay(700)
            warmupTarget = null
            delay(150)
        }
    }
    val playerDark = MiuixTheme.colorScheme.surface.luminance() < .5f
    val nowPlayingConfig by (context.applicationContext as com.sonara.app.AuraApplication).nowPlaying.state.collectAsState()
    val playerHasLightSurface = !nowPlayingConfig.resolveDarkTheme(appDark = playerDark)
    val topRoute = pages.lastOrNull()
    val visibleCollection = topRoute?.takeIf {
        it.substringBefore(':') in setOf("collection", "albumInfo", "artistInfo")
    }?.substringAfter(':')?.toLongOrNull()?.let(model::collectionDestination)?.collection
    val catalogDark = topRoute?.substringBefore(':') in setOf("albumInfo", "artistInfo") ||
        visibleCollection?.key?.let { it.startsWith("artist:") || it.startsWith("cloud:artist:") } == true
    val playerCoveringBars = playerOpen && (!lyricShareTransition.active || lyricShareTransition.progress < .45f)
    val configuration = LocalConfiguration.current
    val isLandscapeMode = LocalAuraLayout.current.landscape || configuration.orientation == Configuration.ORIENTATION_LANDSCAPE
    val hideStatusBar = shouldHideStatusBar(
        mode = nowPlayingConfig.statusBarHideMode,
        playerCoveringBars = playerCoveringBars,
        isLandscape = isLandscapeMode,
    )
    val applySystemBars: () -> Unit = {
        val activity = context as com.sonara.app.MainActivity
        val controller = WindowCompat.getInsetsController(activity.window, activity.window.decorView)
        controller.isAppearanceLightStatusBars = if (playerCoveringBars) playerHasLightSurface else !playerDark && !catalogDark
        controller.isAppearanceLightNavigationBars = if (playerCoveringBars) playerHasLightSurface else !playerDark
        controller.systemBarsBehavior = WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
        if (hideStatusBar) {
            controller.hide(WindowInsetsCompat.Type.statusBars())
        } else {
            controller.show(WindowInsetsCompat.Type.statusBars())
        }
    }
    SideEffect {
        val activity = context as com.sonara.app.MainActivity
        WindowCompat.getInsetsController(activity.window, activity.window.decorView).apply {
            isAppearanceLightStatusBars = if (playerCoveringBars) playerHasLightSurface else !playerDark && !catalogDark
            isAppearanceLightNavigationBars = if (playerCoveringBars) playerHasLightSurface else !playerDark
            systemBarsBehavior = WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
        }
        activity.window.statusBarColor = android.graphics.Color.TRANSPARENT
        activity.window.navigationBarColor = android.graphics.Color.TRANSPARENT
        activity.window.isStatusBarContrastEnforced = false
    }
    LaunchedEffect(playerCoveringBars, playerDark, playerHasLightSurface, catalogDark, hideStatusBar) {
        applySystemBars()
    }
    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) {
        if (hideStatusBar) applySystemBars()
    }
    // r12: the local page's selection state moved into DetailPage with the
    // page itself (stack route "local"); the shell no longer hosts it.
    val page = pages.lastOrNull()
    val open: (String) -> Unit = { target ->
        if (!closing && pages.lastOrNull() != target) {
            seamless.open(pages.size, enabled = false)
            pages += target
        }
    }
    val openFromPlayer: (String) -> Unit = { target ->
        open(target)
        if (pages.lastOrNull() == target) {
            playerReturnIndex = pages.lastIndex
        }
    }
    LaunchedEffect(model.activeCollectionId) {
        val route = "collection:${model.activeCollectionId}"
        if (model.collection != null && route !in pages) open(route)
    }
    val collectionIds = model.collectionDestinationIds
    LaunchedEffect(collectionIds) {
        for (index in pages.lastIndex downTo 0) {
            val route = pages[index]
            if (route.substringBefore(':') in setOf("collection", "albumInfo", "artistInfo", "artistSongs", "artistAlbums", "artistSingles") && route.substringAfter(':').toLongOrNull() !in collectionIds) {
                pages.removeAt(index); seamless.entries.remove(index)
                if (index == playerReturnIndex) playerReturnIndex = -1
                else if (index < playerReturnIndex) playerReturnIndex--
            }
        }
    }
    LaunchedEffect(model.directory) {
        if (model.directory != null && "directory" !in pages) open("directory")
    }
    val dismissPage: () -> Unit = {
        if (!closing && pages.isNotEmpty() && !tagEditorExitGuard.intercept(pages.lastOrNull())) {
            val index = pages.lastIndex
            val leaving = pages.last()
            val entry = seamless.entries[index]
            val returnToPlayer = index == playerReturnIndex
            closing = true
            if (entry == null) closingIndex = index
            scope.launch {
                try {
                    if (entry != null) entry.close(if (entry.gesturing) entry.releaseVelocity else 0f,
                        if (entry.gesturing) entry.progress.value else null)
                    // The exit is a plain 280ms fade-out tween (r15 spec;
                    // driven by the page item's own Animatable since r16);
                    // 300ms lets it finish before the page is removed from
                    // the stack.
                    else delay(300)
                    seamless.entries.remove(index)
                    if (pages.lastIndex == index) pages.removeAt(index)
                    if (returnToPlayer) {
                        playerReturnIndex = -1
                        if (leaving == "lyricShare") restoreLyricsRequest++
                        if (model.current != null) playerOpen = true
                    }
                    if (leaving.startsWith("collection:")) leaving.substringAfter(':').toLongOrNull()?.let(model::closeCollection)
                    if (leaving == "directory") model.closeDirectory()
                } finally { closingIndex = -1; closing = false }
            }
        }
    }
    val backState = rememberMomentumPredictiveBack(
        enabled = page != null && seamless.entries[pages.lastIndex] == null && !closing && !playerOpen,
        maxProgress = PREDICTIVE_BACK_MAX_PROGRESS, onBack = dismissPage)
    val momentumOwner = remember(backState.isSwiping) { pages.lastIndex to page }
    LaunchedEffect(pages.size) { if (pages.isNotEmpty()) backState.reset() }
    BackHandler(enabled = page != null && closing && !playerOpen, onBack = dismissPage)
    SeamlessPredictiveBack(seamless.entries[pages.lastIndex], page != null && !closing && !playerOpen,
        PREDICTIVE_BACK_MAX_PROGRESS, dismissPage)
    val surface = MiuixTheme.colorScheme.surface
    val backdrop = rememberLayerBackdrop { drawRect(surface); drawContent() }
    val topEntry = seamless.entries[pages.lastIndex]
    // r17: the top stack page runs the plain r16 fade (own Animatable alpha,
    // no seamless entry, not the lyric-share sheet). The draw gates below key
    // their stackTopMotion term on this: for a plain top page that signal is
    // published asynchronously (snapshotFlow, only after the entry's alpha
    // starts moving), and keying a draw gate on it left a gap where neither
    // the base nor the entering page drew — a black content area for
    // ~33–100ms on device, after which the base popped back in under the
    // crossfade (the r16 flicker). A plain page now fades in over the shell's
    // opaque surface instead: the gates ignore stackTopMotion while the top
    // page is a plain fade, so the page beneath stays undrawn for the whole
    // enter — no black gap, no two-page blend. Seamless entries and the
    // lyric-share sheet keep the r11 term verbatim.
    val topIsPlainFade = topRoute != null && topEntry == null && topRoute != "lyricShare"
    val gestureBlur = if (topEntry != null) 12f * topEntry.progress.value
        else 12f - 8f * (backState.gestureProgress / PREDICTIVE_BACK_MAX_PROGRESS).coerceIn(0f, 1f)
    val revealingBase = page == null || closingIndex == 0
    // A completed nested back gesture can outlive the page that owned it until the
    // stack-size effect resets backState. Never apply that gesture to the revealed page.
    val rootBackGesture = pages.size == 1 && backState.isSwiping && !closing &&
        momentumOwner == (pages.lastIndex to page)
    val secondaryProgress by animateFloatAsState(
        targetValue = when {
            revealingBase -> 0f
            rootBackGesture ->
                1f - (backState.gestureProgress / PREDICTIVE_BACK_MAX_PROGRESS).coerceIn(0f, 1f)
            else -> 1f
        },
        animationSpec = if (rootBackGesture) snap()
            else SonaraMotion.standardSpring(), label = "secondaryPlayerDock")
    val chromeHidden = shouldHideBottomChrome(pages, closingIndex)
    val materialChromeExit by animateFloatAsState(
        if (chromeHidden) 1f else 0f,
        if (lyricShareTransition.active && chromeHidden) snap() else SonaraMotion.standardSpring(),
        label = "materialPreviewChromeExit",
    )
    // The stack-driven target is 0 — under the fading page the tab content
    // stays sharp. The layer and its gesture branch are unchanged: a root
    // back gesture or a seamless entry still softens the reveal via
    // gestureBlur.
    val baseBlurState = animateFloatAsState(when {
        revealingBase -> 0f
        rootBackGesture || (topEntry != null && pages.size == 1) -> gestureBlur
        else -> 0f
    }, animationSpec = if (!revealingBase && (rootBackGesture || (topEntry != null && pages.size == 1))) snap() else SonaraMotion.standardSpring())
    // r11 glass freeze: while any shell motion runs, surfaces sampling the
    // shell backdrop skip their lens refraction (see LocalGlassMotionActive).
    val glassMotionActive by remember {
        derivedStateOf {
            (playerExpansion > .001f && playerExpansion < .999f) ||
                backState.isSwiping || closingIndex != -1 || stackTopMotion || tabTransitionActive ||
                homePagerMotion
        }
    }
    val rootLabels = listOf(tr("home", "首页"), tr("mine", "我的"))
    val saveableTabs = rememberSaveableStateHolder()
    CompositionLocalProvider(LocalSeamlessNavigation provides seamless, LocalDialogBackdrop provides backdrop,
        LocalGlassMotionActive provides glassMotionActive,
        LocalLyricShareTransition provides lyricShareTransition,
        LocalTagEditorExitGuard provides tagEditorExitGuard,
        LocalOpenTagEditor provides { song -> playerOpen = false; open(tagEditorRoute(song)) },
        LocalSongActions provides { request -> songActions = request; songActionsOpen = true },
        LocalSongGridMenu provides { request -> songGridMenu = request; songGridMenuOpen = true }) {
        // MIUIX PopupLayout(renderInRootScaffold=true) must be hosted outside recorded pages.
        Scaffold(containerColor = Color.Transparent) {
            val playerMorphVisible by remember { derivedStateOf { playerExpansion > .001f } }
            val bypassShellBackdropLayer = chromeHidden && !playerMorphVisible
            Box(Modifier.fillMaxSize().background(surface)) {
                Box(Modifier.fillMaxSize()) {
                // r37 warm-up host (see the driver next to the prefetch
                // effect): the current warm-up destination mounted once,
                // full-size but invisible — alpha 0, out of the semantics
                // tree, unfocusable, and shielded by a pointer-consuming
                // sibling so its rows can never take a tap through a gap
                // in the real content above it. It sits at the very
                // bottom of the shell stack; the search landing mounts
                // WITHOUT its SearchPage wrapper on purpose (no focus
                // machinery, no dispose-time clearFocus — the landing
                // itself never requests focus; the input lives in
                // DetailPage's title row, which is not warmed).
                val warmup = warmupTarget
                if (warmup != null) {
                    Box(Modifier.fillMaxSize().alpha(0f).clearAndSetSemantics { }.focusProperties { canFocus = false }) {
                        val warmPadding = PaddingValues(top = 24.dp, bottom = 200.dp)
                        when (warmup) {
                            "mine" -> if (model.cloudEnabled) CloudHubPage(model, warmPadding, open)
                            "ranking" -> HomeRankingTab(model, warmPadding)
                            "radio" -> HomeRadioTab(model, warmPadding)
                            "search" -> SearchDiscoveryPage(model, warmPadding, open)
                        }
                        Box(Modifier.fillMaxSize().pointerInput(Unit) {
                            awaitPointerEventScope {
                                while (true) {
                                    val event = awaitPointerEvent()
                                    event.changes.forEach { it.consume() }
                                }
                            }
                        })
                    }
                }
                // Record page content only; floating controls sample the currently visible page
                // without recording themselves back into their own glass backgrounds.
                // Pages that hide bottom chrome without active search/player blur bypass the extra
                // RenderNodeLayer so HWUI platform blur/blend views (e.g. About) sample behind directly.
                // Keep the transition BlurEffect on an outer graphicsLayer so per-frame blur updates
                // do not invalidate the inner layerBackdrop for floating glass controls.
                val pageBlurModifier = if (bypassShellBackdropLayer) {
                    Modifier.fillMaxSize()
                } else {
                    Modifier.fillMaxSize().graphicsLayer {
                        // Keep page state, but stop rendering its blur/captures while
                        // the fully opaque player covers the shell. Restore on drag.
                        val covered = playerExpansion >= 1f
                        alpha = if (covered) 0f else 1f
                        // Read progress in the draw layer, without recomposing the whole page stack
                        // for each spring/gesture frame. Clamp keeps the screen edges filled.
                        val radius = playerTransitionBlurRadius(miniBlurRadius, playerExpansion).toPx()
                        renderEffect = if (!covered && radius > .01f) BlurEffect(radius, radius, TileMode.Clamp) else null
                    }
                }
                val pageBackdropModifier = if (bypassShellBackdropLayer) {
                    Modifier.fillMaxSize()
                } else {
                    Modifier.fillMaxSize().layerBackdrop(backdrop)
                }
                Box(pageBlurModifier) {
                Box(pageBackdropModifier) {
                Box(Modifier.fillMaxSize().graphicsLayer {
                    val radius = baseBlurState.value.dp.toPx()
                    renderEffect = if (radius > .01f) BlurEffect(radius, radius, TileMode.Clamp) else null
                }.drawWithContent {
                    // r11: while an opaque stack page sits settled on top, the tab
                    // content beneath it is invisible — skip its draw entirely (and
                    // with it the per-AppPage backdrop recordings inside). Every
                    // reveal driver (page enter/exit motion, a close in flight, a
                    // back gesture) re-enables drawing in the same frame it starts;
                    // all four states are read here, at draw phase.
                    // r17: the stackTopMotion term no longer applies while the top
                    // page is a plain fade (topIsPlainFade) — it is published too
                    // late to open this gate for the enter (black gap, see the
                    // topIsPlainFade declaration), and a plain page fades in over
                    // the opaque shell surface, so the base stays undrawn until a
                    // close or a back gesture reveals it.
                    if (pages.isEmpty() || closingIndex != -1 || backState.isSwiping ||
                        (stackTopMotion && !topIsPlainFade)) {
                        drawContent()
                    }
                }) {
                    AnimatedContent(targetState = selected.intValue, transitionSpec = {
                        val direction = if (targetState >= initialState) 1 else -1
                        (slideInHorizontally(SonaraMotion.pageSpring()) { direction * it / 7 } + fadeIn(SonaraMotion.fadeTween(180)) + scaleIn(SonaraMotion.pageSpring(), initialScale = .985f)) togetherWith
                            (slideOutHorizontally(SonaraMotion.pageSpring()) { -direction * it / 3 } + fadeOut(SonaraMotion.fadeTween(150)) + scaleOut(SonaraMotion.pageSpring(), targetScale = .975f))
                    }, modifier = Modifier.fillMaxSize(), label = "mainTabNavigation") { tab ->
                        // Publish the transition's running state for the glass
                        // freeze (r11); both the entering and exiting lambdas
                        // write the same value, so this converges.
                        if (tabTransitionActive != transition.isRunning) {
                            tabTransitionActive = transition.isRunning
                        }
                        val tabBlurState = transition.animateFloat(transitionSpec = { SonaraMotion.standardSpring() }) { state ->
                            if (state == EnterExitState.Visible) 0f else 12f
                        }
                        saveableTabs.SaveableStateProvider(tab) {
                            val activeHomeTarget = if (tab == 0) com.sonara.app.data.HomeBannerTarget.LOCAL else null
                            val activeBannerConfig = activeHomeTarget?.let { settings.bannerConfig(it) }
                            val activeStyleConfig = activeBannerConfig?.let { it.styleConfig(it.style) }
                            val activeBannerStyle = activeBannerConfig?.style
                            val immersiveHomeBanner = activeBannerStyle == com.sonara.app.data.LocalBannerStyle.IMMERSIVE ||
                                activeBannerStyle == com.sonara.app.data.LocalBannerStyle.IMMERSIVE_GLASS
                            val coloredHomeBg = immersiveHomeBanner && activeStyleConfig != null &&
                                activeStyleConfig.backgroundStyle != com.sonara.app.data.HomeBackgroundStyle.DEFAULT
                            val homeBannerTheme = if (coloredHomeBg && activeBannerConfig != null) {
                                rememberHomeBannerTheme(activeBannerConfig.imagePath)
                            } else {
                                null
                            }
                            Box(Modifier.fillMaxSize().graphicsLayer {
                                val radius = tabBlurState.value.dp.toPx()
                                renderEffect = if (radius > .01f) BlurEffect(radius, radius, TileMode.Clamp) else null
                            }) {
                                AppPage(
                                    // r24: the home tab renders no chrome row
                                    // at all — no "Sonara" title, no settings
                                    // gear; its pager content starts directly
                                    // under the status bar. The settings gear
                                    // lives on the 我的 tab instead, level
                                    // with its large title (largeTitleActions
                                    // below).
                                    // r25: the tab strip is back in the
                                    // header slot (the chrome-free top bar
                                    // renders it under the status-bar
                                    // spacer); the title row stays gone.
                                    hideTopBar = tab == 0,
                                    header = {
                                        if (tab == 0) HomeTopTabs(homeTabs, homeTabActive, settings.navigation, homePagerState) { homeTab = it }
                                    },
                                    title = if (tab == 0) "Sonara" else rootLabels[tab],
                                    showLargeTitle = !immersiveHomeBanner,
                                    topBarTint = homeBannerTheme?.topBarTint,
                                    useLegacyTopBarBackdrop = false,
                                    pageBackground = if (coloredHomeBg && homeBannerTheme != null && activeBannerConfig != null && activeStyleConfig != null) {
                                        {
                                            HomeBannerPageBackground(
                                                bannerUri = activeBannerConfig.imagePath,
                                                styleConfig = activeStyleConfig,
                                                theme = homeBannerTheme,
                                                modifier = Modifier.matchParentSize(),
                                            )
                                        }
                                    } else {
                                        null
                                    },
                                    largeTitleActions = if (tab == 1) {
                                        { GlassToolbarIconButton(MiuixIcons.Regular.Settings, tr("settings", "设置")) { open("settings") } }
                                    } else {
                                        null
                                    },
                                ) { padding, _ ->
                                    val chromeSpace = if (model.current != null) 184 else 112
                                    val contentPadding = auraContentPadding(padding, chromeSpace + settings.navigationOffsetDp.coerceAtLeast(0))
                                    val homeContentPadding = if (immersiveHomeBanner) {
                                        PaddingValues(bottom = contentPadding.calculateBottomPadding())
                                    } else {
                                        contentPadding
                                    }
                                    when (tab) {
                                        0 -> HomePage(
                                            model = model,
                                            padding = homeContentPadding,
                                            pagerState = homePagerState,
                                            // Tab swipes exist only at the
                                            // stack base: with any page
                                            // pushed, the pager locks and
                                            // the stack's own gestures
                                            // (incl. predictive back) own
                                            // every touch.
                                            userScrollEnabled = pages.isEmpty(),
                                        )
                                        1 -> Box(
                                            // r47: a clear rightward swipe on the
                                            // 我的 tab goes straight home — the
                                            // same `selected` write the bottom
                                            // bar performs, so the switch runs
                                            // the existing AnimatedContent
                                            // transition and the bar's pill
                                            // re-syncs itself. Stack-base only,
                                            // mirroring the home pager's lock:
                                            // with any page pushed, the stack's
                                            // own gestures own every touch. The
                                            // callback is remember-fixed (both
                                            // captured states are stable) so the
                                            // detector's pointerInput never
                                            // restarts mid-gesture.
                                            Modifier.fillMaxSize().mineSwipeToHome(
                                                remember { { if (pages.isEmpty()) selected.intValue = 0 } },
                                            ),
                                        ) { CloudHubPage(model, contentPadding, open) }
                                    }
                                }
                            }
                        }
                    }
                }
                pages.forEachIndexed { index, stackPage ->
                    key(index, stackPage) {
                        val entry = remember { seamless.entries[index] }
                        val isTop = index == pages.lastIndex
                        val revealing = isTop || closingIndex == index + 1
                        // The covered page does not blur under the fading
                        // top page (else-branch 0f); only the gesture/
                        // seamless reveal keeps its gestureBlur softening.
                        val coveredBlurState = animateFloatAsState(when {
                            revealing -> 0f
                            index == pages.lastIndex - 1 && (backState.isSwiping || topEntry != null) -> gestureBlur
                            else -> 0f
                        }, animationSpec = if (!revealing && index == pages.lastIndex - 1 && (backState.isSwiping || topEntry != null)) snap() else SonaraMotion.standardSpring())
                        val seamlessLyricEntry = stackPage == "lyricShare" && lyricShareTransition.active
                        // r16: plain stack pages (no seamless entry, not the
                        // lyric-share sheet) no longer borrow AnimatedVisibility's
                        // MutableTransitionState machine for the r15 fade. On
                        // device (r15) that path re-ran the full 280ms fade
                        // in/out in a loop — settings and search alternated with
                        // the page beneath for several cycles before settling.
                        // The item now owns its alpha in an Animatable: exactly
                        // one 0→1 run per stack entry, one 1→0 run when
                        // dismissPage marks the page closing (its 300ms removal
                        // delay still covers the 280ms fade-out). The visual
                        // spec is unchanged — a plain crossfade and nothing
                        // else: no slide, no scale, no card corners/shadow, no
                        // under-page parallax or dim; opacity stays on the
                        // fadeTween caliber (r12: transparency is never
                        // sprung), 280ms both ways.
                        val plainFade = entry == null && stackPage != "lyricShare"
                        val fadeAlpha = remember { Animatable(0f) }
                        if (plainFade) {
                            LaunchedEffect(Unit) {
                                fadeAlpha.animateTo(1f, SonaraMotion.fadeTween(280))
                            }
                            LaunchedEffect(closingIndex == index) {
                                if (closingIndex == index) fadeAlpha.animateTo(0f, SonaraMotion.fadeTween(280))
                            }
                            if (isTop) {
                                // Publish motion for the r11 draw gates and the
                                // glass freeze from an effect, not from inside
                                // the page's composition: the old in-composition
                                // write fed shell recompositions back into the
                                // item while its transition was live.
                                LaunchedEffect(fadeAlpha) {
                                    snapshotFlow {
                                        (fadeAlpha.value > .001f && fadeAlpha.value < .999f) ||
                                            closingIndex == index || backState.isSwiping
                                    }.collect { motion ->
                                        if (stackTopMotion != motion) stackTopMotion = motion
                                    }
                                }
                            }
                        }
                        val pageContent: @Composable () -> Unit = {
                            Box(Modifier.fillMaxSize().graphicsLayer {
                                if (plainFade) alpha = fadeAlpha.value
                                // Draw-phase blur: per-frame radius changes must not recompose
                                // the page (recomposition re-records its glass backdrop).
                                val radius = coveredBlurState.value.dp.toPx()
                                renderEffect = if (radius > .01f) BlurEffect(radius, radius, TileMode.Clamp) else null
                            }.then(
                                if (isTop && entry == null && momentumOwner == (index to stackPage)) Modifier.momentumBackFade(backState) else Modifier)
                                // Pages under the top one are fully covered by opaque
                                // page surfaces; skip their draw (and backdrop
                                // recording). The page directly under the top is the
                                // reveal target, so it draws exactly while a reveal
                                // driver is live (a close in flight, a back gesture;
                                // for seamless/lyric-share tops also their published
                                // transition motion); deeper pages never draw
                                // (r9). All states are read at draw phase.
                                // r17: while the top page is a plain fade it fades in
                                // over the opaque shell surface, so the page under it
                                // does not draw during its enter either (no blend,
                                // no black gap — see topIsPlainFade).
                                .drawWithContent {
                                    val last = pages.lastIndex
                                    if (index >= last ||
                                        (index == last - 1 && (closingIndex == last || backState.isSwiping ||
                                            (stackTopMotion && !topIsPlainFade)))
                                    ) {
                                        drawContent()
                                    }
                                }) {
                                SeamlessPageFrame(entry) {
                                    DetailPage(stackPage, model, if (isTop) dismissPage else ({}), open, isActive = isTop && closingIndex != index, onEnterOobe = onEnterOobe, requestPermission = requestPermission)
                                }
                            }
                        }
                        if (plainFade) {
                            pageContent()
                        } else {
                            val visible = remember { MutableTransitionState(false).apply { targetState = true } }
                            if (closingIndex == index) visible.targetState = false
                            AnimatedVisibility(visibleState = visible,
                                // Seamless entries and the lyric-share sheet run
                                // their own transition engines; this shell only
                                // holds the composition for the stack lifetime.
                                enter = if (entry != null || seamlessLyricEntry) EnterTransition.None else fadeIn(SonaraMotion.fadeTween(280)),
                                exit = if (entry != null) ExitTransition.None else fadeOut(SonaraMotion.fadeTween(280)),
                                modifier = Modifier.fillMaxSize()) {
                                if (isTop) {
                                    // Publish this page's transition state for the r11
                                    // draw gates and the glass freeze; this item is the
                                    // only composition that can see the transition.
                                    val motion = transition.isRunning || closingIndex == index || backState.isSwiping
                                    if (stackTopMotion != motion) stackTopMotion = motion
                                }
                                pageContent()
                            }
                        }
                    }
                }
                }
                }
                AuraBottomBar(selected, model, backdrop, Modifier.align(Alignment.BottomCenter).graphicsLayer {
                    val playerHide = ((playerExpansion - 0.08f) / 0.42f).coerceIn(0f, 1f)
                    val covered = playerHide >= 1f
                    alpha = if (covered) 0f else (1f - playerHide)
                }.drawWithContent {
                    if (playerExpansion < 0.50f) drawContent()
                },
                    secondaryProgress,
                    { open("search") })
                Box(
                    Modifier.fillMaxSize(),
                ) {
                    com.sonara.app.ui.player.PlayerHost(model, backdrop, miniVisible = true,
                        secondaryProgress = secondaryProgress,
                        chromeExitProgress = materialChromeExit,
                        restoreLyricsRequest = restoreLyricsRequest,
                        onExpansionProgress = { playerExpansion = it },
                        open = playerOpen, onOpenChange = { playerOpen = it }, openPage = openFromPlayer)
                }
                UpdateAvailableDialog(
                    show = pendingUpdate != null,
                    currentVersion = BuildConfig.VERSION_NAME,
                    latestVersion = pendingUpdate?.versionName.orEmpty(),
                    onDismiss = {
                        pendingUpdate = null
                        AppUpdateManager.startupUpdatePending = null
                    },
                    onViewUpdate = {
                        pendingUpdate = null
                        AppUpdateManager.startupUpdatePending = null
                        open("software_update")
                    },
                )
                WindowDialog(model.error != null, title = tr("notice", "提示"), summary = model.error, onDismissRequest = model::dismissError) {
                    GlassDialogButton(model::dismissError, Modifier.fillMaxWidth()) { Text(tr("ok", "确定")) }
                }
                songActions?.let { request -> key(request.song.key) {
                    CompositionLocalProvider(LocalDialogBackdrop provides (request.backdrop ?: backdrop)) {
                        SongActionsSheet(model, request, songActionsOpen, dismiss = { songActionsOpen = false },
                            onDismissFinished = { if (!songActionsOpen) songActions = null },
                            openPage = open)
                    }
                } }
                songGridMenu?.let { request -> key(request.song.key) {
                    CompositionLocalProvider(LocalDialogBackdrop provides (request.backdrop ?: backdrop)) {
                        SongGridMenuSheet(model, request, songGridMenuOpen, dismiss = { songGridMenuOpen = false },
                            onDismissFinished = { if (!songGridMenuOpen) songGridMenu = null })
                    }
                } }
                }
            }
        }
    }
}

@Composable
private fun auraContentPadding(padding: PaddingValues, bottom: Int) = PaddingValues(LocalAuraLayout.current.pageMargin,
    padding.calculateTopPadding() + 4.dp, LocalAuraLayout.current.pageMargin, padding.calculateBottomPadding() + bottom.dp)

@Composable
private fun DetailPage(route: String, model: AuraViewModel, back: () -> Unit, open: (String) -> Unit, isActive: Boolean, onEnterOobe: () -> Unit = {}, requestPermission: () -> Unit = {}) {
    val tagEditorExitGuard = LocalTagEditorExitGuard.current
    val destination = route.takeIf { it.startsWith("collection:") }?.substringAfter(':')?.toLongOrNull()?.let(model::collectionDestination)
    val albumInfoDestination = route.takeIf { it.substringBefore(':') in setOf("albumInfo", "artistInfo", "artistSongs", "artistAlbums", "artistSingles") }?.substringAfter(':')?.toLongOrNull()?.let(model::collectionDestination)
    val page = when {
        route.startsWith("tagEditor:") -> "tagEditor"
        route.startsWith("collection:") -> "collection"
        route.substringBefore(':') in setOf("albumInfo", "artistInfo", "artistSongs", "artistAlbums", "artistSingles") -> route.substringBefore(':')
        else -> route
    }
    val collection = destination?.collection ?: albumInfoDestination?.collection
    val catalog = collection?.isCatalog() == true
    val app = LocalContext.current.applicationContext as AuraApplication
    val nowPlayingConfig by app.nowPlaying.state.collectAsState()
    val activeCatalogDestination = destination ?: albumInfoDestination
    val activeCatalogTracks = activeCatalogDestination?.cloud?.songs ?: collection?.songs.orEmpty()
    val catalogMotionPath = rememberCatalogMotionCoverPath(
        collection = if (page in setOf("collection", "albumInfo") && catalog && !collection.isArtist()) collection else null,
        tracks = activeCatalogTracks,
        enabled = nowPlayingConfig.albumAnimatedCover,
    )
    val catalogAlbumRecordLabel = rememberCatalogAlbumRecordLabel(
        collection = if (page in setOf("collection", "albumInfo") && catalog && !collection.isArtist()) collection else null,
        tracks = activeCatalogTracks,
        catalogArtist = activeCatalogDestination?.cloud?.catalog?.artist,
        cloudLoading = activeCatalogDestination?.cloud?.loading == true,
        enabled = nowPlayingConfig.appleMusicAlbumRecordLabel,
    )
    val artistCatalogMedia = rememberCatalogArtistMedia(
        collection = if (page in setOf("collection", "artistInfo") && catalog && collection.isArtist()) collection else null,
        needLogo = page == "collection" && nowPlayingConfig.artistWordmarkLogo,
        needArtwork = nowPlayingConfig.appleMusicArtistArtwork,
        needMotionVideo = page in setOf("collection", "artistInfo") && nowPlayingConfig.artistAnimatedCover,
    )
    val effectiveCollection = if (collection != null && page in setOf("collection", "artistInfo") && collection.isArtist() &&
        nowPlayingConfig.appleMusicArtistArtwork && !artistCatalogMedia.artworkUrl.isNullOrBlank()
    ) {
        collection.copy(artwork = artistCatalogMedia.artworkUrl)
    } else {
        collection
    }
    val immersiveAlbumCatalog = shouldShowImmersiveAlbumHero(
        isArtist = effectiveCollection?.isArtist() == true,
        albumAnimatedCoverEnabled = nowPlayingConfig.albumAnimatedCover,
        motionVideoPath = catalogMotionPath,
    )
    val catalogTopBarTint = if (effectiveCollection != null && (page in setOf("albumInfo", "artistInfo") || (page == "collection" && (effectiveCollection.isArtist() || immersiveAlbumCatalog)))) {
        com.sonara.app.ui.player.rememberCatalogPlayerThemeTokens(
            artwork = effectiveCollection.artwork,
            config = nowPlayingConfig,
            fallbackDarkSurface = MiuixTheme.colorScheme.surface.luminance() < .5f,
            forceHeroSurface = effectiveCollection.isArtist() || immersiveAlbumCatalog,
        ).surface
    } else null
    val title = when (page) {
        "tagEditor" -> tr("tag_editor", "标签编辑器")
        "settings" -> tr("settings", "设置")
        "local_settings" -> tr("local", "本地")
        "navigation_material" -> tr("nav_material_title", "底部导航栏材质参数调整")
        "blocked_songs" -> tr("blocked_songs", "已屏蔽的歌曲")
        "about" -> tr("about", "关于")
        "software_update" -> tr("software_update", "更新")
        "update_log" -> tr("update_log", "更新日志")
        "donate" -> tr("donate", "捐赠")
        "localPlaylists" -> tr("playback_lists", "播放列表")
        "local" -> tr("mine_music", "我的音乐")
        "cloud_drive" -> tr("mine_cloud_drive", "我的云盘")
        "albums" -> tr("albums", "专辑")
        "artists" -> tr("artists", "艺术家")
        "collection" -> collection?.title.orEmpty()
        "albumInfo", "artistInfo" -> collection?.title.orEmpty()
        "artistSongs" -> tr("top_songs", "热门歌曲")
        "artistAlbums" -> tr("albums", "专辑")
        "artistSingles" -> tr("singles_and_eps", "单曲与EP")
        "directory" -> model.directory?.title.orEmpty()
        "search" -> tr("category_search_title", "搜索")
        "hot_playlists" -> tr("search_explore_playlists", "热门歌单")
        "rank_list" -> tr("search_explore_ranks", "排行榜")
        else -> legalTitle(page)
    }
    if (page == "tagEditor") {
        val uri = Uri.decode(route.substringAfter(':'))
        TagEditorPage(model, model.localSong(uri), { if (!tagEditorExitGuard.intercept(route)) back() }, isActive)
        return
    }
    if (page == "lyricShare") {
        LyricShareRoute(model, back, isActive)
        return
    }
    val detailContext = LocalContext.current
    val playlistPage = page == "collection" && !catalog && effectiveCollection != null
    val playlistSearchSupported = playlistPage
    val playlistRevision = model.history.revision
    val playlistSortRevision = model.playlistSort.revision
    val playlistCloud = destination?.cloud
    val playlistSortOrder = if (playlistPage && effectiveCollection != null) {
        remember(effectiveCollection.key, playlistSortRevision) {
            model.playlistSortOrder(effectiveCollection.key)
        }
    } else SongSort.DEFAULT
    val localPlaylist = if (playlistPage && effectiveCollection != null) {
        remember(effectiveCollection.key, playlistRevision) {
            model.history.playlists().find { "playlist:${it.id}" == effectiveCollection.key }
        }
    } else null
    val isLocalUserPlaylist = localPlaylist != null
    val isOwnedCloudPlaylist = false
    val isDailyCollection = false
    val playlistVisibleByKey = remember(model.songs) { model.songs.associateBy { it.key } }
    val playlistRawTracks = remember(
        playlistPage,
        localPlaylist,
        model.songs,
        playlistCloud?.songs,
        effectiveCollection?.songs,
        playlistVisibleByKey,
    ) {
        if (!playlistPage || effectiveCollection == null) emptyList()
        else if (localPlaylist != null) localPlaylist.songKeys.mapNotNull(playlistVisibleByKey::get).distinctBy { it.key }
        else (playlistCloud?.songs ?: effectiveCollection.songs.filter { it.cloud || it.key in playlistVisibleByKey }).distinctBy { it.key }
    }
    val playlistSortedTracks = remember(playlistRawTracks, playlistSortOrder) {
        playlistSortOrder.applyToPlaylist(playlistRawTracks)
    }
    val playlistCoverUri = if (playlistPage && effectiveCollection != null) {
        remember(effectiveCollection.key, effectiveCollection.artwork, destination?.cloud?.songs, model.songs, playlistRevision) {
            resolvePlaylistCoverUri(model, effectiveCollection, destination?.cloud)
        }
    } else ""
    val playlistHeroTheme = if (playlistPage) rememberHomeBannerTheme(playlistCoverUri) else null
    var playlistAddSongs by remember(effectiveCollection?.key) { mutableStateOf(false) }
    var playlistSearchQuery by rememberSaveable { mutableStateOf("") }
    var playlistSearchExpanded by rememberSaveable { mutableStateOf(false) }
    var searchPageExpanded by rememberSaveable { mutableStateOf(false) }
    val playlistDisplayedTracks = remember(playlistSortedTracks, playlistSearchQuery) {
        filterPlaylistSongs(playlistSortedTracks, playlistSearchQuery)
    }
    var playlistSelectionMode by remember(effectiveCollection?.key) { mutableStateOf(false) }
    var playlistSelectedKeys by remember(effectiveCollection?.key) { mutableStateOf<Set<String>>(emptySet()) }
    var playlistConfirmDelete by remember(effectiveCollection?.key) { mutableStateOf(false) }
    var playlistDeleting by remember(effectiveCollection?.key) { mutableStateOf(false) }
    var playlistAddSheetOpen by remember(effectiveCollection?.key) { mutableStateOf(false) }
    var playlistAddSheetMounted by remember(effectiveCollection?.key) { mutableStateOf(false) }
    val selectedPlaylistSongs = remember(playlistDisplayedTracks, playlistSelectedKeys) {
        playlistDisplayedTracks.filter { it.key in playlistSelectedKeys }
    }
    val closePlaylistSelection = {
        playlistSelectionMode = false
        playlistSelectedKeys = emptySet()
        Unit
    }
    val keyboard = LocalSoftwareKeyboardController.current
    val closePlaylistSearch = {
        playlistSearchExpanded = false
        playlistSearchQuery = ""
        keyboard?.hide()
        Unit
    }
    BackHandler(
        enabled = playlistPage && playlistSelectionMode,
        onBack = closePlaylistSelection,
    )
    BackHandler(
        enabled = playlistSearchSupported && !playlistSelectionMode && (playlistSearchExpanded || playlistSearchQuery.isNotEmpty()),
        onBack = closePlaylistSearch,
    )
    BackHandler(
        enabled = page == "search" && searchPageExpanded,
        onBack = { searchPageExpanded = false; keyboard?.hide() },
    )
    // r12: the local library page (stack route "local", opened from the
    // 我的 page's shortcut grid) keeps its selection state here, next to the
    // playlist page's — it used to live in the shell, when 本地 was a root
    // tab. The page body, toolbar menu, floating toolbar and batch dialogs
    // below are the root tab's kit, moved unchanged.
    var localSelectionMode by remember { mutableStateOf(false) }
    var localSelectedKeys by remember { mutableStateOf<Set<String>>(emptySet()) }
    var localConfirmDelete by remember { mutableStateOf(false) }
    var localPlaylistSheetOpen by remember { mutableStateOf(false) }
    var localPlaylistSheetMounted by remember { mutableStateOf(false) }
    val localSongs = model.sortedSongs
    val selectedLocalSongs = remember(localSongs, localSelectedKeys) {
        localSongs.filter { it.key in localSelectedKeys }
    }
    val closeLocalSelection = {
        localSelectionMode = false
        localSelectedKeys = emptySet()
        Unit
    }
    BackHandler(
        enabled = page == "local" && isActive && localSelectionMode,
        onBack = closeLocalSelection,
    )
    val localToolbarBottomPadding = model.settings.value.navigationOffsetDp.coerceAtLeast(0).dp +
        PlayerNavigationGeometry.barHeight +
        PlayerNavigationGeometry.bottomSpacing +
        12.dp +
        if (model.current != null) {
            PlayerNavigationGeometry.miniHeight + PlayerNavigationGeometry.miniGap
        } else {
            0.dp
        }
    val playlistToolbarBottomPadding = model.settings.value.navigationOffsetDp.coerceAtLeast(0).dp +
        if (model.current != null) {
            PlayerNavigationGeometry.miniHeight + PlayerNavigationGeometry.bottomSpacing + 14.dp
        } else {
            0.dp
        }
    AppPage(title, back, showLargeTitle = page != "about" && page != "collection" && page != "search" && (!catalog || page in setOf("artistSongs", "artistAlbums", "artistSingles")),
        // r13: the search page uses the home-style compact row, with the
        // search capsule ON that row next to the back button (md3's search
        // layout) instead of a title plus a capsule in the header slot.
        compactTopBar = page == "search",
        titleContent = if (page == "search") {
            {
                Box(Modifier.weight(1f)) {
                    PlaylistHeaderSearchBar(
                        query = model.searchQuery,
                        expanded = searchPageExpanded,
                        onQueryChange = model::search,
                        onExpandedChange = { searchPageExpanded = it },
                        onSearch = {
                            keyboard?.hide()
                            model.recordSearchHistory(model.searchQuery)
                        },
                        placeholder = tr("category_search_placeholder", "搜索歌曲、艺术家或专辑"),
                    )
                }
            }
        } else null,
        actions = {
            if (page == "local") {
                SongsToolbarMenu(model) {
                    localSelectionMode = true
                    localSelectedKeys = emptySet()
                }
            }
            if (playlistPage && effectiveCollection != null) {
                PlaylistToolbarMenu(
                    model = model,
                    isLocalUserPlaylist = isLocalUserPlaylist,
                    cloud = playlistCloud,
                    isDailyCollection = isDailyCollection,
                    tracks = playlistDisplayedTracks,
                    sortOrder = playlistSortOrder,
                    onAddSongs = { playlistAddSongs = true },
                    onEnterMultiSelect = {
                        playlistSelectionMode = true
                        playlistSelectedKeys = emptySet()
                    },
                    onSelectSort = { sort ->
                        model.setPlaylistSortOrder(effectiveCollection.key, sort)
                    },
                )
            }
        },
        floatingToolbarPosition = ToolbarPosition.BottomCenter,
        floatingToolbar = {
            if (page == "local") {
                SongMultiSelectFloatingToolbar(
                    visible = localSelectionMode,
                    hasTracks = localSongs.isNotEmpty(),
                    selectedCount = selectedLocalSongs.size,
                    showDownload = false,
                    downloadEnabled = false,
                    showDelete = true,
                    deleteAsHide = true,
                    busy = false,
                    bottomPadding = localToolbarBottomPadding,
                    onSelectAll = {
                        val allKeys = localSongs.mapTo(linkedSetOf()) { it.key }
                        val allSelected = allKeys.isNotEmpty() && allKeys.all { it in localSelectedKeys }
                        localSelectedKeys = if (allSelected) emptySet() else allKeys
                    },
                    onDownload = {},
                    onDelete = { localConfirmDelete = true },
                    onAddToQueue = {
                        if (model.enqueueAll(selectedLocalSongs)) {
                            Toast.makeText(
                                detailContext,
                                tr("added_to_queue_count", "已添加 %d 首歌曲到播放队列").format(selectedLocalSongs.size),
                                Toast.LENGTH_SHORT,
                            ).show()
                            closeLocalSelection()
                        }
                    },
                    onAddToPlaylist = {
                        localPlaylistSheetMounted = true
                        localPlaylistSheetOpen = true
                    },
                    onClose = closeLocalSelection,
                )
            }
            if (playlistPage && effectiveCollection != null) {
                val showDownload = false
                val downloadEnabled = false
                val showDelete = isLocalUserPlaylist || isOwnedCloudPlaylist
                SongMultiSelectFloatingToolbar(
                    visible = playlistSelectionMode,
                    hasTracks = playlistDisplayedTracks.isNotEmpty(),
                    selectedCount = selectedPlaylistSongs.size,
                    showDownload = showDownload,
                    downloadEnabled = downloadEnabled,
                    showDelete = showDelete,
                    busy = playlistDeleting,
                    bottomPadding = playlistToolbarBottomPadding,
                    onSelectAll = {
                        val allKeys = playlistDisplayedTracks.mapTo(linkedSetOf()) { it.key }
                        val allSelected = allKeys.isNotEmpty() && allKeys.all { it in playlistSelectedKeys }
                        playlistSelectedKeys = if (allSelected) emptySet() else allKeys
                    },
                    onDownload = {},
                    onDelete = { playlistConfirmDelete = true },
                    onAddToQueue = {
                        if (model.enqueueAll(selectedPlaylistSongs)) {
                            Toast.makeText(
                                detailContext,
                                tr("added_to_queue_count", "已添加 %d 首歌曲到播放队列").format(selectedPlaylistSongs.size),
                                Toast.LENGTH_SHORT,
                            ).show()
                            closePlaylistSelection()
                        }
                    },
                    onAddToPlaylist = {
                        playlistAddSheetMounted = true
                        playlistAddSheetOpen = true
                    },
                    onClose = closePlaylistSelection,
                )
            }
        },
        header = {
            when (page) {
                // "search" has no header slot since r13: its capsule lives on
                // the title row (see titleContent above).
                "collection" -> if (playlistSearchSupported) {
                    Column(Modifier.fillMaxWidth()) {
                        PlaylistHeaderSearchBar(
                            query = playlistSearchQuery,
                            expanded = playlistSearchExpanded,
                            onQueryChange = { playlistSearchQuery = it },
                            onExpandedChange = { expanded ->
                                playlistSearchExpanded = expanded
                                if (!expanded) playlistSearchQuery = ""
                            },
                            onSearch = { keyboard?.hide() },
                        )
                    }
                }
            }
        },
        useLegacyTopBarBackdrop = page == "about",
        topBarTint = catalogTopBarTint ?: playlistHeroTheme?.topBarTint,
        overlay = {
            if (page == "local") {
                val backdrop = LocalDialogBackdrop.current
                BatchDeleteConfirmDialog(
                    show = localConfirmDelete && selectedLocalSongs.isNotEmpty(),
                    title = tr("batch_block_songs_title", "屏蔽选中的 %d 首歌曲？").format(selectedLocalSongs.size),
                    summary = tr(
                        "batch_block_songs_summary",
                        "屏蔽后这些歌曲将不会在本地音乐库中显示，你可以在“设置 - 音频 - 扫描 - 已屏蔽的歌曲”中随时取消屏蔽。",
                    ),
                    confirmLabel = tr("block_song_confirm_action", "屏蔽"),
                    onDismiss = { localConfirmDelete = false },
                    onConfirm = {
                        model.blockSongs(selectedLocalSongs)
                        localConfirmDelete = false
                        closeLocalSelection()
                    },
                )
                if (localPlaylistSheetMounted) {
                    BatchPlaylistPickerSheet(
                        model = model,
                        songs = selectedLocalSongs,
                        show = localPlaylistSheetOpen,
                        backdrop = backdrop,
                        dismiss = { localPlaylistSheetOpen = false },
                        onDismissFinished = { if (!localPlaylistSheetOpen) localPlaylistSheetMounted = false },
                        onCompleted = closeLocalSelection,
                    )
                }
            }
            if (playlistPage && effectiveCollection != null) {
                val backdrop = LocalDialogBackdrop.current
                BatchDeleteConfirmDialog(
                    show = playlistConfirmDelete && selectedPlaylistSongs.isNotEmpty(),
                    title = tr("batch_remove_from_playlist_title", "从歌单移除选中的 %d 首歌曲？").format(selectedPlaylistSongs.size),
                    summary = if (isLocalUserPlaylist) {
                        tr("batch_remove_local_playlist_summary", "只会从当前歌单移除，不会删除本地音频文件。")
                    } else {
                        tr("batch_remove_cloud_playlist_summary", "确认将选中的歌曲从该云端歌单中移除吗？")
                    },
                    confirmLabel = tr("delete", "删除"),
                    busy = playlistDeleting,
                    onDismiss = { playlistConfirmDelete = false },
                    onConfirm = {
                        if (localPlaylist != null) {
                            model.removeSongsFromLocalPlaylist(localPlaylist.id, selectedPlaylistSongs.mapTo(hashSetOf()) { it.key })
                            playlistConfirmDelete = false
                            closePlaylistSelection()
                        }
                    },
                )
                if (playlistAddSheetMounted) {
                    BatchPlaylistPickerSheet(
                        model = model,
                        songs = selectedPlaylistSongs,
                        show = playlistAddSheetOpen,
                        backdrop = backdrop,
                        dismiss = { playlistAddSheetOpen = false },
                        onDismissFinished = { if (!playlistAddSheetOpen) playlistAddSheetMounted = false },
                        onCompleted = closePlaylistSelection,
                    )
                }
            }
        },
        pageBackground = when {
            page in setOf("albumInfo", "artistInfo") && effectiveCollection != null -> ({ AlbumInfoBackground(effectiveCollection, Modifier.matchParentSize()) })
            catalog && page !in setOf("artistSongs", "artistAlbums", "artistSingles") -> ({
                CatalogBackground(
                    collection = effectiveCollection,
                    modifier = Modifier.matchParentSize(),
                    nowPlayingConfig = nowPlayingConfig,
                    immersiveAlbum = immersiveAlbumCatalog,
                )
            })
            playlistHeroTheme != null -> ({
                Box(Modifier.matchParentSize().background(playlistHeroTheme.surfaceColor))
            })
            page == "about" -> ({ AboutMaterialBackground(Modifier.matchParentSize()) })
            else -> null
        }) { padding, _ ->
        // Stack pages reserve the generic chrome space: 104 (+ nav offset)
        // while a track is loaded, 28 otherwise. (r13 briefly gave search
        // the root pages' 184/112 while it kept the shell chrome; r14
        // reverted that along with the chrome exception itself.)
        val chromeSpace = when {
            model.current != null && page !in CHROME_HIDDEN_ROUTES ->
                104 + model.settings.value.navigationOffsetDp.coerceAtLeast(0)
            else -> 28
        }
        val contentPadding = auraContentPadding(padding, chromeSpace)
        when (page) {
            "search" -> SearchPage(model, contentPadding, open)
            "hot_playlists" -> SearchPlaylistsPage(model, contentPadding)
            "rank_list" -> SearchRanksPage(model, contentPadding)
            "settings" -> SettingsPage(model, contentPadding, open)
            "local_settings" -> LocalSettingsPage(model, contentPadding)
            "navigation_material" -> NavigationMaterialPage(model, contentPadding, NavigationStyle.HYPER_OS_FLOATING)
            "blocked_songs" -> BlockedSongsPage(model, contentPadding)
            "about" -> AboutPage(model, contentPadding, open, onEnterOobe)
            "software_update" -> SoftwareUpdatePage(contentPadding, open)
            "update_log" -> UpdateLogPage(contentPadding)
            "donate" -> DonatePage(contentPadding)
            "localPlaylists" -> LocalPlaylistsPage(model, contentPadding)
            "local" -> SongsPage(
                model = model,
                padding = contentPadding,
                requestPermission = requestPermission,
                selectionMode = localSelectionMode,
                selectedKeys = localSelectedKeys,
                onEnterSelection = { song ->
                    localSelectionMode = true
                    localSelectedKeys = localSelectedKeys + song.key
                },
                onToggleSelect = { song ->
                    localSelectedKeys = if (song.key in localSelectedKeys) {
                        localSelectedKeys - song.key
                    } else {
                        localSelectedKeys + song.key
                    }
                },
            ) { secondary ->
                open(when (secondary) { 0 -> "albums"; 1 -> "artists"; else -> "localPlaylists" })
            }
            "cloud_drive" -> CloudDrivePage(model, contentPadding)
            "albums" -> AlbumsArtistsPage(model, contentPadding, 0)
            "artists" -> AlbumsArtistsPage(model, contentPadding, 1)
            "collection" -> if (effectiveCollection != null && destination != null) {
                if (catalog) CatalogDetailPage(
                    model = model,
                    padding = contentPadding,
                    collection = effectiveCollection,
                    cloud = destination.cloud,
                    destinationId = destination.id,
                    open = open,
                    nowPlayingConfig = nowPlayingConfig,
                    motionVideoPath = catalogMotionPath,
                    artistLogoUrl = artistCatalogMedia.logoUrl,
                    artistMotionVideoPath = artistCatalogMedia.motionVideoPath,
                    appleMusicRecordLabel = catalogAlbumRecordLabel,
                )
                else CollectionPage(
                    model = model,
                    padding = PaddingValues(bottom = contentPadding.calculateBottomPadding()),
                    collection = effectiveCollection,
                    cloud = destination.cloud,
                    searchQuery = playlistSearchQuery,
                    searchExpanded = playlistSearchExpanded,
                    immersiveTopPadding = padding.calculateTopPadding(),
                    bannerTheme = playlistHeroTheme,
                    addToPlaylist = playlistAddSongs,
                    onDismissAddToPlaylist = { playlistAddSongs = false },
                    sortOrder = playlistSortOrder,
                    selectionMode = playlistSelectionMode,
                    selectedKeys = playlistSelectedKeys,
                    onEnterSelection = { song ->
                        playlistSelectionMode = true
                        playlistSelectedKeys = playlistSelectedKeys + song.key
                    },
                    onToggleSelect = { song ->
                        playlistSelectedKeys = if (song.key in playlistSelectedKeys) {
                            playlistSelectedKeys - song.key
                        } else {
                            playlistSelectedKeys + song.key
                        }
                    },
                    onResetSortToDefault = {
                        model.setPlaylistSortOrder(effectiveCollection.key, SongSort.DEFAULT)
                    },
                )
            }
            "artistSongs", "artistAlbums", "artistSingles" -> if (collection != null && albumInfoDestination != null) {
                ArtistContentsPage(
                    model = model,
                    padding = contentPadding,
                    collection = collection,
                    cloud = albumInfoDestination.cloud,
                    mode = when (page) {
                        "artistAlbums" -> ArtistContentMode.ALBUMS
                        "artistSingles" -> ArtistContentMode.SINGLES_EPS
                        else -> ArtistContentMode.SONGS
                    },
                )
            }
            "albumInfo" -> if (collection != null && albumInfoDestination != null) AlbumInfoPage(model, contentPadding, collection, albumInfoDestination.cloud, catalogAlbumRecordLabel, catalogMotionPath)
            "artistInfo" -> if (effectiveCollection != null && albumInfoDestination != null) ArtistInfoPage(contentPadding, effectiveCollection, albumInfoDestination.cloud, artistCatalogMedia.motionVideoPath)
            "directory" -> DirectoryPage(model, contentPadding)
            else -> LegalPage(page, contentPadding)
        }
    }
}

internal fun shouldHideStatusBar(
    mode: com.sonara.app.playback.StatusBarHideMode,
    playerCoveringBars: Boolean,
    isLandscape: Boolean,
): Boolean = when (mode) {
    com.sonara.app.playback.StatusBarHideMode.NEVER -> false
    com.sonara.app.playback.StatusBarHideMode.ALWAYS -> true
    com.sonara.app.playback.StatusBarHideMode.NOW_PLAYING_ONLY -> playerCoveringBars
    com.sonara.app.playback.StatusBarHideMode.LANDSCAPE_ONLY -> isLandscape
}

private val CHROME_HIDDEN_ROUTES = setOf("navigation_material", "lyricShare", "about")

internal fun shouldHideBottomChrome(pages: List<String>, closingIndex: Int): Boolean {
    val topIndex = pages.lastIndex
    if (topIndex < 0) return false
    val routeKey = { r: String -> r.substringBefore(':') }
    val topHidesChrome = routeKey(pages[topIndex]) in CHROME_HIDDEN_ROUTES && closingIndex != topIndex
    val revealingHiddenUnderlay = topIndex >= 1 && closingIndex == topIndex && routeKey(pages[topIndex - 1]) in CHROME_HIDDEN_ROUTES
    return topHidesChrome || revealingHiddenUnderlay
}

/** Original HyperChanger BottomBar geometry; exits with the pushed-page progress. */
@Composable
/**
 * r47: rightward-swipe-to-home detector for the 我的 tab (home sits to the
 * left of 我的 in the bottom bar, and the existing 1→0 tab transition moves
 * the mine page out to the right — a rightward drag is the gesture that
 * matches both). The detector only OBSERVES, in the Initial pass, ahead of
 * the page's own scrollables: it never consumes a change, so the vertical
 * list and pull-to-refresh keep every event they would have had. A gesture
 * is judged once, on the first pointer:
 * - vertical intent wins — as soon as the vertical travel passes touch slop
 *   and is at least the horizontal travel, judging stops for this gesture;
 * - a deliberate swipe fires once: horizontal travel ≥ 72dp with the
 *   horizontal component at least twice the vertical;
 * - a quick flick fires once: horizontal travel ≥ 40dp, smoothed horizontal
 *   velocity ≥ 900dp/s, horizontal at least 1.5× the vertical.
 * A second finger going down abandons the gesture. Firing performs the
 * caller's tab write immediately (no follow-finger drag, no rebound — the
 * user asked for a direct switch, and the destination change runs the
 * shell's existing AnimatedContent transition). The Mine page has no
 * horizontally scrollable content (its rows are taps / long-presses inside
 * a vertical LazyColumn), so there is no in-page horizontal surface to
 * exclude; screen-edge strips stay the system's back-gesture territory,
 * as on every other tab.
 */
private fun Modifier.mineSwipeToHome(onSwipeHome: () -> Unit): Modifier = pointerInput(onSwipeHome) {
    val triggerDistancePx = 72.dp.toPx()
    val flickDistancePx = 40.dp.toPx()
    val flickVelocityPxPerSec = 900.dp.toPx()
    awaitPointerEventScope {
        while (true) {
            val down = awaitPointerEvent(PointerEventPass.Initial).changes
                .firstOrNull { it.changedToDown() } ?: continue
            val pointerId = down.id
            val startX = down.position.x
            val startY = down.position.y
            var lastX = startX
            var lastTime = down.uptimeMillis
            var velocityX = 0f
            var decided = false
            var tracking = true
            while (tracking) {
                val event = awaitPointerEvent(PointerEventPass.Initial)
                // A second finger turns this into something else (pinch,
                // two-finger scroll): stop judging, keep draining to the up.
                if (event.changes.count { it.pressed } > 1) decided = true
                val change = event.changes.firstOrNull { it.id == pointerId } ?: continue
                if (!change.pressed) {
                    tracking = false
                } else {
                    val dx = change.position.x - startX
                    val dy = change.position.y - startY
                    val dtMs = (change.uptimeMillis - lastTime).coerceAtLeast(1)
                    val instantVelocityX = (change.position.x - lastX) / dtMs * 1000f
                    velocityX = velocityX * .6f + instantVelocityX * .4f
                    lastX = change.position.x
                    lastTime = change.uptimeMillis
                    if (!decided) {
                        when {
                            abs(dy) > viewConfiguration.touchSlop && abs(dy) >= abs(dx) -> decided = true
                            dx > triggerDistancePx && dx >= 2f * abs(dy) -> {
                                decided = true
                                onSwipeHome()
                            }
                            dx > flickDistancePx && velocityX > flickVelocityPxPerSec && dx >= 1.5f * abs(dy) -> {
                                decided = true
                                onSwipeHome()
                            }
                        }
                    }
                }
            }
        }
    }
}

/** Original HyperChanger BottomBar geometry; exits with the pushed-page progress. */
@Composable
internal fun AuraBottomBar(selected: MutableIntState, model: AuraViewModel, backdrop: com.kyant.backdrop.Backdrop,
    modifier: Modifier, secondaryProgress: Float,
    onSearch: () -> Unit,
    navigationStyle: String = model.settings.value.navigation) {
    val settings = model.settings.value
    val view = LocalView.current
    val navInset = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()
    val barHeight = com.sonara.app.ui.player.PlayerNavigationGeometry.barHeight
    val navExit = secondaryProgress
    // Tab ids stay 0 = home, 1 = mine （我的 — the former cloud hub), 3 = the
    // search action tab: tapping it opens search instead of switching
    // destination. Pure local mode omits the 我的 tab, leaving 首页 / 搜索.
    // Id 2 was the local tab, removed in r12: the local page moved under
    // 我的 (stack route "local"), so the bar is 首页 / 我的 / 搜索.
    val tabIds = if (model.cloudEnabled) listOf(0, 1, 3) else listOf(0, 3)
    val allLabels = mapOf(0 to tr("home", "首页"), 1 to tr("mine", "我的"), 3 to tr("search", "搜索"))
    val labels = tabIds.map { allLabels.getValue(it) }
    val navSelected = remember { mutableIntStateOf(0) }
    // r16: tapping 搜索 moves the host bar's selection pill imperatively (its
    // drag animation) without ever changing `selected`, so after returning
    // from the search page the pill stayed parked on 搜索 — navSelected's
    // value never changed, and the bar only re-syncs its pill when that value
    // changes. Track the search pick explicitly: navSelected follows it while
    // the search page is up, and flips back to the real tab once the bar has
    // settled at the base layer, which re-syncs the pill to the actual tab.
    var searchPicked by remember { mutableStateOf(false) }
    val atBase = secondaryProgress < .01f
    LaunchedEffect(atBase) { if (atBase) searchPicked = false }
    navSelected.intValue = if (searchPicked) tabIds.indexOf(3).coerceAtLeast(0)
        else tabIds.indexOf(selected.intValue).coerceAtLeast(0)
    BoxWithConstraints(Modifier.offset(y = -settings.navigationOffsetDp.dp).then(modifier).fillMaxWidth().height(100.dp + navInset)) {
        val barWidth = com.sonara.app.ui.player.PlayerNavigationGeometry.bodyWidth(maxWidth)
        val widthFactor = barWidth.value / (maxWidth.value * .53f * .82f)
        // r10 item 2: capsule height equals the mini player's 60.dp. The scale
        // pipeline multiplies 72.dp * .82f, so derive the factor from the shared
        // PlayerNavigationGeometry.barHeight constant.
        val heightFactor = barHeight.value / (72f * .82f)
        val dimensions = NavigationScaleSettings.Settings(widthEnabled = true, widthHundredths = ((widthFactor - 1f) * 10000f).roundToInt(),
            heightEnabled = true, heightHundredths = ((heightFactor - 1f) * 10000f).roundToInt())
        val accent by animateColorAsState(MiuixTheme.colorScheme.primary, SonaraMotion.colorTween(420))
        Box(Modifier.fillMaxSize().graphicsLayer {
            translationY = navExit * (barHeight + navInset + 24.dp).toPx()
            alpha = 1f - navExit
        }.blur(if (navExit < .999f) (navExit * 10f).dp else 0.dp).drawWithContent {
            if (navExit < .999f) drawContent()
        }) {
            CustomNavigation(view, tabs = labels.mapIndexed { index, label -> HostTab(label, "aura.${tabIds[index]}") {
                if (secondaryProgress < .01f) {
                    if (tabIds[index] == 3) { searchPicked = true; onSearch() }
                    else { searchPicked = false; selected.intValue = tabIds[index] }
                }
            } }, selectedIndex = navSelected, blurRadius = 18,
                navigationStyle = navigationStyle, advancedMaterial = LocalAdvancedMaterialEnabled.current, colorMode = "system",
                accentColorOverride = accent, material = rememberModuleNavigationMaterial(navigationStyle), suppressFloatingShadow = true,
                dimensionScale = dimensions, onHostPreDraw = {}, backdropOverride = backdrop,
                tabIconContent = { index, color -> AuraTabIcon(tabIds.getOrElse(index) { index }, color) })
        }
    }
}
