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
import androidx.compose.foundation.shape.RoundedCornerShape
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
import androidx.compose.ui.draw.blur
import androidx.compose.ui.draw.drawWithContent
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
import com.sonara.app.data.SongSort
import com.sonara.app.update.AppUpdateManager
import com.sonara.app.update.UpdateInfo
import com.sonara.app.ui.navigation.*
import com.sonara.app.ui.player.LocalSongActions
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
import kotlin.math.roundToInt
import top.yukonga.miuix.kmp.basic.*
import top.yukonga.miuix.kmp.icon.MiuixIcons
import top.yukonga.miuix.kmp.icon.extended.*
import top.yukonga.miuix.kmp.theme.*

internal val colorPresets = listOf(
    Triple("blue", "澄空蓝", 0xFF6E92D8), Triple("cyan", "清泉青", 0xFF4B9BAA),
    Triple("teal", "薄荷绿", 0xFF4D9B86), Triple("moss", "苔庭绿", 0xFF71854C),
    Triple("amber", "暖琥珀", 0xFFB0833D), Triple("apricot", "杏霞", 0xFFC17C5B),
    Triple("rose", "玫瑰砂", 0xFFAD6E85), Triple("wisteria", "藤烟紫", 0xFF8973B0),
    Triple("indigo", "暮靛", 0xFF6376B5), Triple("slate", "岩雾", 0xFF73858A),
    Triple("mono", "黑白极简", 0xFF777777),
)
internal val paletteStyles = listOf(ThemePaletteStyle.TonalSpot, ThemePaletteStyle.Neutral, ThemePaletteStyle.Vibrant,
    ThemePaletteStyle.Expressive, ThemePaletteStyle.Rainbow, ThemePaletteStyle.FruitSalad, ThemePaletteStyle.Monochrome,
    ThemePaletteStyle.Fidelity, ThemePaletteStyle.Content)

@Composable
fun AuraRoot(model: AuraViewModel) {
    val settings = model.settings.value
    ProvideAuraAppTheme(
        settings = settings,
        previewColor = model.settings.previewColor,
        coverArtwork = model.current?.artwork.orEmpty(),
    ) {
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
internal fun ProvideAuraCouiTheme(monet: Boolean, content: @Composable () -> Unit) {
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
        materialTint = if (monet) scheme.surface else Color.Transparent,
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
    // now renders in the root AppPage's header slot, so the shell holds its
    // state. r12: 排行 joined as the middle tab — its content is the Kugou
    // charts, whose only home this is now (the 我的 page's own charts
    // section was deleted in the same round).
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
    val pages = remember { mutableStateListOf<String>() }
    val tagEditorExitGuard = remember { TagEditorExitGuard() }
    val seamless = remember { SeamlessNavigationState() }
    val lyricShareTransition = remember { LyricShareTransitionState() }
    val scope = rememberCoroutineScope()
    var closing by remember { mutableStateOf(false) }
    var closingIndex by remember { mutableIntStateOf(-1) }
    // Motion bookkeeping for the r11 draw gates and glass freeze. The top stack
    // page writes stackTopMotion from its own composition (its AnimatedVisibility
    // transition is only visible there); the AnimatedContent lambda writes
    // tabTransitionActive the same way. Both are read at draw phase by the gates
    // below and via derivedStateOf by the glass freeze — never in a composition
    // that would loop on them.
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
                    // r14: the exit is now a full-width card slide on
                    // pageSpring (~370ms to settle); the old 207ms matched
                    // the former third-width fade. 330ms lets the spring
                    // cover ≈98% of the width before the page is removed.
                    else delay(330)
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
        enabled = page != null && settings.predictive && seamless.entries[pages.lastIndex] == null && !closing && !playerOpen,
        maxProgress = settings.maxBackProgress, onBack = dismissPage)
    // r14: the exit slide's direction, snapshotted as the close begins. A
    // committed predictive gesture keeps its own edge (left-edge commits
    // exit right, right-edge commits continue left — MomentumBackState's
    // exitDirection); every other back (button, key, in-page) exits the way
    // the page entered, i.e. the card leaves to the right, Coolapk-style.
    val exitDirection = remember(closingIndex) {
        if (backState.isSwiping) backState.exitDirection else 1
    }
    val momentumOwner = remember(backState.isSwiping) { pages.lastIndex to page }
    LaunchedEffect(pages.size) { if (pages.isNotEmpty()) backState.reset() }
    BackHandler(enabled = page != null && (closing || !settings.predictive) && !playerOpen, onBack = dismissPage)
    SeamlessPredictiveBack(seamless.entries[pages.lastIndex], page != null && settings.predictive && !closing && !playerOpen,
        settings.maxBackProgress, dismissPage)
    val surface = MiuixTheme.colorScheme.surface
    val backdrop = rememberLayerBackdrop { drawRect(surface); drawContent() }
    val topEntry = seamless.entries[pages.lastIndex]
    val gestureBlur = if (topEntry != null) 12f * topEntry.progress.value
        else 12f - 8f * (backState.gestureProgress / settings.maxBackProgress).coerceIn(0f, 1f)
    val revealingBase = page == null || closingIndex == 0
    // A completed nested back gesture can outlive the page that owned it until the
    // stack-size effect resets backState. Never apply that gesture to the revealed page.
    val rootBackGesture = pages.size == 1 && backState.isSwiping && !closing &&
        momentumOwner == (pages.lastIndex to page)
    val secondaryProgress by animateFloatAsState(
        targetValue = when {
            revealingBase -> 0f
            rootBackGesture ->
                1f - (backState.gestureProgress / settings.maxBackProgress).coerceIn(0f, 1f)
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
    // r14: the stack-driven target is 0 now — under the sliding card the tab
    // content stays sharp (the old 12dp base blur was half of the crossfade
    // look). The layer and its gesture branch are unchanged: a root back
    // gesture or a seamless entry still softens the reveal via gestureBlur.
    val baseBlurState = animateFloatAsState(when {
        revealingBase -> 0f
        rootBackGesture || (topEntry != null && pages.size == 1) -> gestureBlur
        else -> 0f
    }, animationSpec = if (!revealingBase && (rootBackGesture || (topEntry != null && pages.size == 1))) snap() else SonaraMotion.standardSpring())
    // r14: the Coolapk under-page treatment for the tab content — a slight
    // left parallax (≤8% of the width) and a dim (≤α .28), driven by this
    // shade factor: 1 while a stack page covers the base, unwinding with the
    // same reveal drivers as the blur (reveal, root back gesture, seamless).
    val baseShadeState = animateFloatAsState(when {
        revealingBase -> 0f
        rootBackGesture -> 1f - (backState.gestureProgress / settings.maxBackProgress).coerceIn(0f, 1f)
        topEntry != null && pages.size == 1 -> topEntry.progress.value
        else -> 1f
    }, animationSpec = if (!revealingBase && (rootBackGesture || (topEntry != null && pages.size == 1))) snap() else SonaraMotion.standardSpring())
    // r11 glass freeze: while any shell motion runs, surfaces sampling the
    // shell backdrop skip their lens refraction (see LocalGlassMotionActive).
    val glassMotionActive by remember {
        derivedStateOf {
            (playerExpansion > .001f && playerExpansion < .999f) ||
                backState.isSwiping || closingIndex != -1 || stackTopMotion || tabTransitionActive
        }
    }
    val rootLabels = listOf(tr("home", "首页"), tr("mine", "我的"))
    val saveableTabs = rememberSaveableStateHolder()
    CompositionLocalProvider(LocalSeamlessNavigation provides seamless, LocalDialogBackdrop provides backdrop,
        LocalGlassMotionActive provides glassMotionActive,
        LocalLyricShareTransition provides lyricShareTransition,
        LocalTagEditorExitGuard provides tagEditorExitGuard,
        LocalOpenTagEditor provides { song -> playerOpen = false; open(tagEditorRoute(song)) },
        LocalSongActions provides { request -> songActions = request; songActionsOpen = true }) {
        // MIUIX PopupLayout(renderInRootScaffold=true) must be hosted outside recorded pages.
        Scaffold(containerColor = Color.Transparent) {
            val playerMorphVisible by remember { derivedStateOf { playerExpansion > .001f } }
            val bypassShellBackdropLayer = chromeHidden && !playerMorphVisible
            Box(Modifier.fillMaxSize().background(surface)) {
                Box(Modifier.fillMaxSize()) {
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
                    // r14 under-page treatment (see baseShadeState), read at
                    // draw phase like the blur radius above.
                    val shade = baseShadeState.value
                    if (shade > .001f) translationX = -size.width * .08f * shade
                }.drawWithContent {
                    // r11: while an opaque stack page sits settled on top, the tab
                    // content beneath it is invisible — skip its draw entirely (and
                    // with it the per-AppPage backdrop recordings inside). Every
                    // reveal driver (page enter/exit motion, a close in flight, a
                    // back gesture) re-enables drawing in the same frame it starts;
                    // all four states are read here, at draw phase.
                    if (pages.isEmpty() || stackTopMotion || closingIndex != -1 || backState.isSwiping) {
                        drawContent()
                        // r14: the under-page dim, painted over the content
                        // but under the sliding card (see baseShadeState).
                        val shade = baseShadeState.value
                        if (shade > .001f) drawRect(Color.Black, alpha = .28f * shade)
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
                                    compactTopBar = tab == 0,
                                    header = {
                                        // r11: the home tab strip lives in the header
                                        // slot (top bar, outside the recorded content),
                                        // where its glass may legally sample the
                                        // AppPage backdrop.
                                        if (tab == 0) HomeTopTabs(homeTabs, homeTabActive, settings.navigation) { homeTab = it }
                                    },
                                    title = if (immersiveHomeBanner) "" else if (tab == 0) "Sonara" else rootLabels[tab],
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
                                    actions = {
                                        if (tab == 0) GlassToolbarIconButton(MiuixIcons.Regular.Settings, tr("settings", "设置")) { open("settings") }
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
                                            activeTab = homeTabActive,
                                        )
                                        1 -> CloudHubPage(model, contentPadding, open)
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
                        // r14: the covered page no longer blurs under the card
                        // (else-branch 12f → 0f); only the gesture/seamless
                        // reveal keeps its gestureBlur softening.
                        val coveredBlurState = animateFloatAsState(when {
                            revealing -> 0f
                            index == pages.lastIndex - 1 && (backState.isSwiping || topEntry != null) -> gestureBlur
                            else -> 0f
                        }, animationSpec = if (!revealing && index == pages.lastIndex - 1 && (backState.isSwiping || topEntry != null)) snap() else SonaraMotion.standardSpring())
                        // r14: the under-page treatment for the page directly
                        // beneath the top one — same parallax + dim as the tab
                        // content (see baseShadeState): 1 while covered,
                        // unwinding on reveal, gesture-tracked during a back
                        // swipe or a seamless close.
                        val coveredShadeState = animateFloatAsState(when {
                            revealing -> 0f
                            index == pages.lastIndex - 1 && backState.isSwiping ->
                                1f - (backState.gestureProgress / settings.maxBackProgress).coerceIn(0f, 1f)
                            index == pages.lastIndex - 1 && topEntry != null -> topEntry.progress.value
                            else -> 1f
                        }, animationSpec = if (!revealing && index == pages.lastIndex - 1 && (backState.isSwiping || topEntry != null)) snap() else SonaraMotion.standardSpring())
                        val visible = remember { MutableTransitionState(false).apply { targetState = true } }
                        if (closingIndex == index) visible.targetState = false
                        val seamlessLyricEntry = stackPage == "lyricShare" && lyricShareTransition.active
                        AnimatedVisibility(visibleState = visible,
                            // r14: Coolapk card slide — the new page travels the
                            // full width in from the right on pageSpring; no
                            // fade, no scale, no blur (the card treatment lives
                            // in the graphicsLayer below). The exit is the same
                            // slide reversed, along exitDirection.
                            enter = if (entry != null || seamlessLyricEntry) EnterTransition.None else slideInHorizontally(SonaraMotion.pageSpring()) { it },
                            exit = if (entry != null) ExitTransition.None else slideOutHorizontally(SonaraMotion.pageSpring()) { exitDirection * it },
                            modifier = Modifier.fillMaxSize()) {
                            if (isTop) {
                                // Publish this page's transition state for the r11
                                // draw gates and the glass freeze; this item is the
                                // only composition that can see the transition.
                                val motion = transition.isRunning || closingIndex == index || backState.isSwiping
                                if (stackTopMotion != motion) stackTopMotion = motion
                            }
                            // r14: the moving page's cardness — 1 while it is
                            // travelling (entering or exiting), 0 once settled.
                            // Replaces the old transition blur: the page stays
                            // sharp and reads as a physical card instead. The
                            // graphicsLayer below turns cardness into 28dp
                            // corners + an edge shadow. Seamless entries morph
                            // inside SeamlessPageFrame and stay square (0).
                            val cardState = transition.animateFloat(transitionSpec = { SonaraMotion.pageSpring() }) { state ->
                                if (entry != null || seamlessLyricEntry || state == EnterExitState.Visible) 0f else 1f
                            }
                            Box(Modifier.fillMaxSize().graphicsLayer {
                                // Draw-phase blur: per-frame radius changes must not recompose
                                // the page (recomposition re-records its glass backdrop).
                                val radius = coveredBlurState.value.dp.toPx()
                                renderEffect = if (radius > .01f) BlurEffect(radius, radius, TileMode.Clamp) else null
                                // r14 card treatment for the travelling page,
                                // and the under-page parallax for the covered
                                // one — all read at draw phase.
                                val card = cardState.value
                                if (card > .001f) {
                                    shape = RoundedCornerShape(28.dp * card)
                                    clip = true
                                    shadowElevation = 24.dp.toPx() * card
                                }
                                val shade = coveredShadeState.value
                                if (shade > .001f) translationX = -size.width * .08f * shade
                            }.then(
                                if (isTop && entry == null && momentumOwner == (index to stackPage)) Modifier.momentumBackTransform(backState) else Modifier)
                                // Pages under the top one are fully covered by opaque
                                // page surfaces; skip their draw (and backdrop
                                // recording). The page directly under the top is the
                                // reveal target, so it draws exactly while a reveal
                                // driver is live (top page transitioning, a close in
                                // flight, a back gesture); deeper pages never draw
                                // (r9). All states are read at draw phase.
                                .drawWithContent {
                                    val last = pages.lastIndex
                                    if (index >= last ||
                                        (index == last - 1 && (stackTopMotion || closingIndex == last || backState.isSwiping))
                                    ) {
                                        drawContent()
                                        // r14: the under-page dim (see
                                        // coveredShadeState); the top page
                                        // itself always has shade 0.
                                        val shade = coveredShadeState.value
                                        if (shade > .001f) drawRect(Color.Black, alpha = .28f * shade)
                                    }
                                }) {
                                SeamlessPageFrame(entry) {
                                    DetailPage(stackPage, model, if (isTop) dismissPage else ({}), open, isActive = isTop && closingIndex != index, onEnterOobe = onEnterOobe, requestPermission = requestPermission)
                                }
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
        "theme" -> tr("theme_color", "主题与颜色")
        "navigation_material" -> tr("nav_material_title", "底部导航栏材质参数调整")
        "downloads" -> tr("downloaded_music", "已下载的音乐")
        "blocked_songs" -> tr("blocked_songs", "已屏蔽的歌曲")
        "about" -> tr("about", "关于")
        "software_update" -> tr("software_update", "更新")
        "update_log" -> tr("update_log", "更新日志")
        "donate" -> tr("donate", "捐赠")
        "localPlaylists" -> tr("playback_lists", "播放列表")
        "local" -> tr("local", "本地")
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
            page == "about" -> ({ AboutMaterialBackground(Modifier.matchParentSize(), model.settings.value.dynamicColorEnabled) })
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
            "theme" -> ThemePage(model, contentPadding)
            "navigation_material" -> NavigationMaterialPage(model, contentPadding, NavigationStyle.HYPER_OS_FLOATING)
            "downloads" -> DownloadedMusicPage(model, contentPadding)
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
    navSelected.intValue = tabIds.indexOf(selected.intValue).coerceAtLeast(0)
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
                    if (tabIds[index] == 3) onSearch() else selected.intValue = tabIds[index]
                }
            } }, selectedIndex = navSelected, blurRadius = 18, labelMode = settings.labels,
                navigationStyle = navigationStyle, advancedMaterial = LocalAdvancedMaterialEnabled.current, colorMode = settings.theme,
                accentColorOverride = accent, material = rememberModuleNavigationMaterial(navigationStyle), suppressFloatingShadow = true,
                dimensionScale = dimensions, onHostPreDraw = {}, backdropOverride = backdrop,
                tabIconContent = { index, color -> AuraTabIcon(tabIds.getOrElse(index) { index }, color) })
        }
    }
}
