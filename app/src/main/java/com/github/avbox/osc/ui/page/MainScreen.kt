@file:OptIn(androidx.compose.material3.ExperimentalMaterial3ExpressiveApi::class)

package com.github.avbox.osc.ui.page

import com.github.avbox.osc.api.AppBootstrap
import android.app.Activity
import android.content.Intent
import android.os.Build
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.annotation.DrawableRes
import androidx.annotation.StringRes
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Search
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.foundation.gestures.scrollBy
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.calculateStartPadding
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.systemBars
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.ShortNavigationBarItemDefaults
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.NavigationRailItemDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.ShortNavigationBar
import androidx.compose.material3.ShortNavigationBarItem
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.ContentDrawScope
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.compose.rememberLifecycleOwner
import androidx.lifecycle.viewmodel.compose.viewModel
import com.github.avbox.osc.R
import com.github.avbox.osc.server.ControlManager
import com.github.avbox.osc.ui.LivePlayActivity
import com.github.avbox.osc.ui.SearchActivity
import com.github.avbox.osc.ui.components.LocalTopBarGlassPauseRecording
import com.github.avbox.osc.ui.components.LocalSheetHost
import com.github.avbox.osc.ui.components.SheetHost
import com.github.avbox.osc.ui.components.SheetHostState
import com.github.avbox.osc.ui.currentWindowWidthClass
import com.github.avbox.osc.ui.navbar.FloatingNavBar
import com.github.avbox.osc.ui.navbar.GlassTabItem
import com.github.avbox.osc.ui.navbar.NavAxis
import com.github.avbox.osc.ui.navbar.NavMetrics
import com.github.avbox.osc.ui.settings.UiSettingsState
import com.github.avbox.osc.ui.theme.LiquidGlassConfig
import com.github.avbox.osc.ui.theme.LiquidGlassState
import com.github.avbox.osc.ui.theme.NavCustomState
import com.github.avbox.osc.ui.theme.NavEntry
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp
import com.github.avbox.osc.util.ActivityStack
import com.github.avbox.osc.boot.BootGuard
import com.github.avbox.osc.util.HomeSettings
import androidx.compose.foundation.isSystemInDarkTheme
import com.kyant.backdrop.Backdrop
import com.kyant.backdrop.backdrops.layerBackdrop
import com.kyant.backdrop.drawBackdrop
import com.kyant.backdrop.effects.blur
import com.kyant.backdrop.effects.colorControls
import com.kyant.backdrop.effects.lens
import com.kyant.backdrop.highlight.Highlight
import com.kyant.backdrop.shadow.Shadow
import com.kyant.backdrop.backdrops.rememberLayerBackdrop
import kotlinx.coroutines.launch

/** 上下滑显隐信号：与底部导航同一套，上滑隐藏、下滑/回顶部显示。首页顶部悬浮胶囊与…按钮跟随。 */
internal val LocalBarsVisible = compositionLocalOf { true }

private enum class AppTab(@StringRes val labelRes: Int, @DrawableRes val icon: Int) {
    HOME(R.string.tab_home, R.drawable.ic_tab_home),
    STUDIO(R.string.tab_studio, R.drawable.ic_tab_studio),
    RECORDS(R.string.tab_records, R.drawable.ic_tab_records),
    FOLLOWING(R.string.tab_following, R.drawable.ic_tab_following),
    SETTINGS(R.string.tab_mine, R.drawable.ic_tab_mine),
}

private fun NavEntry.toTab(): AppTab? = when (this) {
    NavEntry.HOME -> AppTab.HOME
    NavEntry.STUDIO -> AppTab.STUDIO
    NavEntry.RECORDS -> AppTab.RECORDS
    NavEntry.FOLLOWING -> AppTab.FOLLOWING
    NavEntry.SETTINGS -> AppTab.SETTINGS
    NavEntry.LIVE -> null
}

/** 底部导航右侧独立圆形搜索按钮（放大镜从首页顶部挪下来）。 */
@Composable
private fun SearchCircleButton(
    sizeDp: Int,
    modifier: Modifier = Modifier,
    backdrop: Backdrop? = null,
    config: LiquidGlassConfig? = null,
) {
    val context = LocalContext.current
    // 与导航栏严格同色：液态玻璃时同底色公式+同模糊/高光/阴影，
    // 实色时与 ShortNavigationBar 完全一致，避免放大镜一颗纯黑、导航栏半透明发棕。
    val barColorArgb = NavCustomState.config.barColorArgb
    val isGlass = backdrop != null && config != null && config.navbarEnabled
    val containerColor = if (isGlass) {
        if (barColorArgb != 0) {
            Color(barColorArgb).copy(
                alpha = (0.55f * config!!.containerAlphaScale).coerceIn(0.35f, 0.85f)
            )
        } else {
            MaterialTheme.colorScheme.surfaceContainer.copy(
                alpha = 0.4f * config!!.containerAlphaScale
            )
        }
    } else if (barColorArgb != 0) {
        Color(barColorArgb).copy(alpha = 0.92f)
    } else {
        MaterialTheme.colorScheme.surfaceContainerHigh
    }
    val contentColor = if (barColorArgb != 0) {
        if (NavCustomState.isLightBarColor(barColorArgb)) Color.Black else Color.White
    } else {
        MaterialTheme.colorScheme.onSurface
    }
    val isLightTheme = !isSystemInDarkTheme()
    Box(
        modifier = modifier
            .size(sizeDp.dp)
            .then(
                if (isGlass) {
                    Modifier.drawBackdrop(
                        backdrop = backdrop!!,
                        shape = { CircleShape },
                        effects = {
                            colorControls(
                                brightness = config!!.contentBrightness,
                                contrast = config.contentContrast,
                                saturation = config.contentSaturation,
                            )
                            blur(config.blurDp.dp.toPx())
                            lens(
                                config.distortionDp.dp.toPx(),
                                config.distortionDp.dp.toPx(),
                                chromaticAberration = config.dispersion,
                            )
                        },
                        highlight = { Highlight.Default },
                        shadow = {
                            Shadow.Default.copy(
                                color = Color.Black.copy(if (isLightTheme) 0.1f else 0.2f)
                            )
                        },
                        onDrawSurface = { drawRect(containerColor) },
                    )
                } else {
                    Modifier
                        .shadow(6.dp, CircleShape)
                        .clip(CircleShape)
                        .background(containerColor)
                }
            )
            .clickable {
                context.startActivity(Intent(context, SearchActivity::class.java))
            },
        contentAlignment = Alignment.Center,
    ) {
        Icon(
            imageVector = Icons.Filled.Search,
            contentDescription = stringResource(R.string.common_search),
            tint = contentColor,
            modifier = Modifier.size(24.dp),
        )
    }
}

@Composable
fun MainScreen() {
    LaunchedEffect(Unit) { AppBootstrap.start() }
    // 配置加载失败不再弹窗堵人：首页出失败态，点重试重拉配置
    // （见 HomeViewModel Boot.Error 分支与 retrySort）
    MainContent()
}

@Composable
private fun MainContent() {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val navCustom = NavCustomState.config
    // 导航栏跟随主题（0 = 跟随主题）；自选栏色时整色，图标文字按深浅适配。
    val navBarColor = if (navCustom.barColorArgb != 0) Color(navCustom.barColorArgb) else null
    val navOnBarColor = navBarColor?.let {
        if (NavCustomState.isLightBarColor(navCustom.barColorArgb)) Color.Black else Color.White
    }
    val navItemColors = if (navOnBarColor != null) {
        ShortNavigationBarItemDefaults.colors(
            selectedIconColor = navOnBarColor,
            selectedTextColorTopIconPosition = navOnBarColor,
            selectedTextColorStartIconPosition = navOnBarColor,
            selectedIndicatorColor = navOnBarColor.copy(alpha = 0.22f),
            unselectedIconColor = navOnBarColor.copy(alpha = 0.75f),
            unselectedTextColor = navOnBarColor.copy(alpha = 0.75f),
        )
    } else {
        ShortNavigationBarItemDefaults.colors()
    }
    val navRailItemColors = if (navOnBarColor != null) {
        NavigationRailItemDefaults.colors(
            selectedIconColor = navOnBarColor,
            selectedTextColor = navOnBarColor,
            indicatorColor = navOnBarColor.copy(alpha = 0.22f),
            unselectedIconColor = navOnBarColor.copy(alpha = 0.75f),
            unselectedTextColor = navOnBarColor.copy(alpha = 0.75f),
        )
    } else {
        NavigationRailItemDefaults.colors()
    }
    val pageTabs = navCustom.entries.mapNotNull { it.toTab() }
        .ifEmpty { listOf(AppTab.HOME, AppTab.SETTINGS) }
    val pagerState = rememberPagerState(
        initialPage = run {
            val wanted = when (HomeSettings.defaultStartPage) {
                HomeSettings.DefaultStartPage.Collect -> AppTab.RECORDS
                HomeSettings.DefaultStartPage.Mine -> AppTab.SETTINGS
                else -> AppTab.HOME
            }
            pageTabs.indexOf(wanted).coerceAtLeast(0)
        },
        pageCount = { pageTabs.size },
    )
    val homeViewModel: HomeViewModel = viewModel()

    LaunchedEffect(Unit) {
        if (homeViewModel.defaultLiveLaunched) return@LaunchedEffect
        AppBootstrap.state.collect { boot ->
            if (boot is AppBootstrap.Boot.Ready && !homeViewModel.defaultLiveLaunched) {
                homeViewModel.markDefaultLiveLaunched()
                val disabled = BootGuard.takeSafeDisabledNotice()
                if (disabled.isNotEmpty()) {
                    Toast.makeText(context, context.getString(R.string.toast_source_auto_disabled), Toast.LENGTH_LONG).show()
                }
                if (HomeSettings.defaultStartPage == HomeSettings.DefaultStartPage.Live) {
                    context.startActivity(Intent(context, LivePlayActivity::class.java))
                }
            }
        }
    }

    LaunchedEffect(pagerState) {
        withFrameNanos { }
        withFrameNanos { }
        pagerState.scrollBy(1f)
        pagerState.scrollBy(-1f)
    }

    BackHandler {
        if (homeViewModel.onBackPressedOnce()) {
            ActivityStack.getInstance().finishAllActivity()
            ControlManager.get().stopServer()
            (context as? Activity)?.finishAffinity()
        } else {
            Toast.makeText(context, context.getString(R.string.toast_press_again_to_exit), Toast.LENGTH_SHORT).show()
        }
    }

    val sheetHost = remember { SheetHostState() }
    val navConfig = UiSettingsState.config
    val navAnimationEnabled = !navConfig.navAnimationDisabled
    val navLiveHidden = navConfig.navLiveHidden

    val selectTab: (Int) -> Unit = { index ->
        scope.launch {
            if (navAnimationEnabled) {
                pagerState.animateScrollToPage(index)
            } else {
                pagerState.scrollToPage(index)
            }
        }
    }
    // 首页厂牌/榜单/平台分区：点厂牌切到厂牌页并直达作品列表；
    // 导航里没有厂牌页时全屏覆盖打开。榜单/平台列表同样全屏覆盖。
    var externalStudio by remember { mutableStateOf<Studio?>(null) }
    var studioOverlay by remember { mutableStateOf(false) }
    var tmdbListRequest by remember { mutableStateOf<TmdbHomeListRequest?>(null) }
    val openStudioPage: () -> Unit = {
        val index = pageTabs.indexOf(AppTab.STUDIO)
        if (index >= 0) selectTab(index) else studioOverlay = true
    }
    val openRecords: () -> Unit = {
        val index = pageTabs.indexOf(AppTab.RECORDS)
        if (index >= 0) selectTab(index)
    }
    val openStudio: (Studio) -> Unit = { studio ->
        externalStudio = studio
        val index = pageTabs.indexOf(AppTab.STUDIO)
        if (index >= 0) selectTab(index) else studioOverlay = true
    }
    val liquidGlassConfig = LiquidGlassState.config
    val liquidGlassEnabled = liquidGlassConfig.navbarEnabled &&
        Build.VERSION.SDK_INT >= Build.VERSION_CODES.S
    val liquidBackdropBgColor = MaterialTheme.colorScheme.surfaceContainer
    val liquidBackdropOnDraw: ContentDrawScope.() -> Unit =
        remember(liquidBackdropBgColor) {
            { drawRect(liquidBackdropBgColor); drawContent() }
        }
    val liquidBackdrop = rememberLayerBackdrop(onDraw = liquidBackdropOnDraw)
    val pauseGlassRecording: () -> Boolean = remember(pagerState, sheetHost) {
        { pagerState.isScrollInProgress || sheetHost.request != null }
    }
    val pauseTopBarRecording: () -> Boolean = remember(pagerState) {
        { pagerState.isScrollInProgress }
    }
    val density = LocalDensity.current
    val layoutDirection = LocalLayoutDirection.current

    val navAxis = NavMetrics.axisFor(currentWindowWidthClass())
    val railMode = navAxis == NavAxis.Vertical
    // 底部导航上滑隐藏、下滑出现（带阈值防抖；切页回显；侧栏模式不隐藏）
    var navVisible by remember { mutableStateOf(true) }
    var navScrollAccum by remember { mutableFloatStateOf(0f) }
    var navScrollLastAt by remember { mutableStateOf(0L) }
    val navHideThresholdPx = with(LocalDensity.current) { 36.dp.toPx() }
    val navScrollConnection = remember(navHideThresholdPx) {
        object : NestedScrollConnection {
            private fun accumulate(deltaY: Float) {
                if (deltaY == 0f) return
                // 方向反转时清零，避免来回小抖动误触发；
                // 隔超过 300ms 的同向小滑也清零，不跨时间累积误触发隐藏/显示
                val now = System.currentTimeMillis()
                if (now - navScrollLastAt > 300L) navScrollAccum = 0f
                navScrollLastAt = now
                if ((deltaY > 0f) != (navScrollAccum > 0f)) navScrollAccum = 0f
                navScrollAccum += deltaY
                when {
                    navScrollAccum < -navHideThresholdPx -> {
                        navVisible = false
                        navScrollAccum = 0f
                    }
                    navScrollAccum > navHideThresholdPx -> {
                        navVisible = true
                        navScrollAccum = 0f
                    }
                }
            }

            override fun onPostScroll(
                consumed: androidx.compose.ui.geometry.Offset,
                available: androidx.compose.ui.geometry.Offset,
                source: NestedScrollSource,
            ): androidx.compose.ui.geometry.Offset {
                // consumed.y<0 内容上滚隐藏，>0 下滚出现
                accumulate(consumed.y)
                // 已到顶还往下拉（available.y>0 未消费）保持显示
                if (available.y > 0f) navVisible = true
                return androidx.compose.ui.geometry.Offset.Zero
            }
        }
    }
    LaunchedEffect(pagerState.targetPage) {
        navVisible = true
        navScrollAccum = 0f
    }
    val navHideOffset by animateDpAsState(
        targetValue = if (navVisible || railMode) 0.dp else 110.dp,
        animationSpec = tween(280),
        label = "navHideOffset",
    )
    val navHideAlpha by animateFloatAsState(
        targetValue = if (navVisible || railMode) 1f else 0f,
        animationSpec = tween(220),
        label = "navHideAlpha",
    )

    val surfaceNavVisible = !liquidGlassEnabled
    val navBarsPadding = WindowInsets.navigationBars.asPaddingValues()
    val navBarCrossDp = (NavMetrics.BAR_CROSS_DP * navCustom.navHeightPct / 100)
        .coerceAtLeast(44)
    val navBandExtent = (navBarCrossDp + NavMetrics.MARGIN_DP + 64).dp
    val liquidBackdropBounds: (Size) -> Rect? = remember(density, navBandExtent, navAxis) {
        { size ->
            val extentPx = with(density) { navBandExtent.toPx() }
            if (navAxis == NavAxis.Horizontal) {
                Rect(0f, size.height - extentPx, size.width, size.height)
            } else {
                Rect(0f, 0f, extentPx, size.height)
            }
        }
    }
    val navReserve = if (liquidGlassEnabled) {
        (navBarCrossDp + NavMetrics.MARGIN_DP).dp
    } else {
        NavMetrics.reserveDp(false, navAxis).dp
    }
    val pageContentPadding: PaddingValues = when {
        railMode -> PaddingValues(
            start = navReserve + navBarsPadding.calculateStartPadding(layoutDirection),
            bottom = navBarsPadding.calculateBottomPadding(),
        )

        liquidGlassEnabled -> PaddingValues(
            bottom = navBarsPadding.calculateBottomPadding() + navReserve,
        )

        else -> PaddingValues(0.dp)
    }
    val tabLabels = pageTabs.map { stringResource(it.labelRes) }
    val glassTabs = remember(tabLabels, pageTabs) {
        pageTabs.mapIndexed { index, tab -> GlassTabItem(tab.icon, tabLabels[index]) }
    }
    val liveVisible = NavEntry.LIVE in navCustom.entries && !navLiveHidden
    val liveSlotIndex = navCustom.entries
        .takeWhile { it != NavEntry.LIVE }
        .count { it.isPage }
    val liveActionLabel = stringResource(R.string.common_live)
    val liveActionItem = remember(liveActionLabel) { GlassTabItem(R.drawable.ic_live_fab, liveActionLabel) }
    val openLive: () -> Unit = remember(context) {
        { context.startActivity(Intent(context, LivePlayActivity::class.java)) }
    }
    CompositionLocalProvider(
        LocalSheetHost provides sheetHost,
        LocalTopBarGlassPauseRecording provides pauseTopBarRecording,
        LocalBarsVisible provides (navVisible || railMode),
    ) {
        Box(modifier = Modifier.fillMaxSize()) {
            Scaffold(
                containerColor = MaterialTheme.colorScheme.surfaceContainer,
                contentWindowInsets = WindowInsets(0, 0, 0, 0),
                bottomBar = {
                    if (surfaceNavVisible && !railMode) {
                      Row(
                        modifier = Modifier
                            .offset(y = navHideOffset)
                            .graphicsLayer { alpha = navHideAlpha }
                            .fillMaxWidth()
                            .padding(
                                end = 12.dp,
                                bottom = navBarsPadding.calculateBottomPadding(),
                            ),
                        verticalAlignment = Alignment.CenterVertically,
                      ) {
                        ShortNavigationBar(
                            modifier = Modifier.weight(1f),
                            containerColor = navBarColor?.copy(alpha = 0.92f)
                                ?: MaterialTheme.colorScheme.surfaceContainerHigh,
                        ) {
                            navCustom.entries.forEach { entry ->
                                if (entry == NavEntry.LIVE) {
                                    if (liveVisible) {
                                        ShortNavigationBarItem(
                                            selected = false,
                                            onClick = openLive,
                                            icon = {
                                                Icon(
                                                    painterResource(liveActionItem.iconRes),
                                                    contentDescription = liveActionLabel,
                                                    modifier = Modifier.size(
                                                        (24f * navCustom.navIconPct / 100f).dp
                                                    ),
                                                )
                                            },
                                            label = null,
                                            colors = navItemColors,
                                        )
                                    }
                                } else {
                                    val tab = entry.toTab() ?: return@forEach
                                    val index = pageTabs.indexOf(tab)
                                    val selected = pagerState.targetPage == index
                                    ShortNavigationBarItem(
                                        selected = selected,
                                        onClick = { selectTab(index) },
                                        icon = {
                                            Icon(
                                                painterResource(tab.icon),
                                                contentDescription = stringResource(tab.labelRes),
                                                modifier = Modifier.size(
                                                    (24f * navCustom.navIconPct / 100f).dp
                                                ),
                                            )
                                        },
                                        label = if (selected) {
                                            {
                                                Text(
                                                    stringResource(tab.labelRes),
                                                    fontSize = navCustom.labelFontSp.sp,
                                                    fontWeight = if (navCustom.labelBold) {
                                                        FontWeight.Bold
                                                    } else {
                                                        FontWeight.Normal
                                                    },
                                                    color = if (navCustom.labelColorArgb != 0) {
                                                        Color(navCustom.labelColorArgb)
                                                    } else {
                                                        Color.Unspecified
                                                    },
                                                )
                                            }
                                        } else {
                                            null
                                        },
                                        colors = navItemColors,
                                    )
                                }
                            }
                        }
                        Spacer(modifier = Modifier.width(8.dp))
                        SearchCircleButton(sizeDp = 52)
                      }
                    }
                },
            ) { innerPadding ->
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .nestedScroll(navScrollConnection)
                        .then(
                            if (liquidGlassEnabled) {
                                Modifier.layerBackdrop(liquidBackdrop, liquidBackdropBounds, pauseGlassRecording)
                            } else {
                                Modifier
                            }
                        ),
                ) {
                    HorizontalPager(
                        state = pagerState,
                        userScrollEnabled = navAnimationEnabled,
                        // 只预组合相邻 1 页：原 3 页冷启动四页全组合，厂牌页没打开
                        // 就发 trending 请求，设置页崩溃也会变冷启动闪退。
                        // 切页状态/导航上滑隐藏不依赖预组合页数（targetPage 驱动）。
                        beyondViewportPageCount = 1,
                        modifier = Modifier
                            .fillMaxSize()
                            .then(if (liquidGlassEnabled) Modifier else Modifier.padding(innerPadding)),
                    ) { page ->
                        val pageLifecycleOwner = rememberLifecycleOwner(
                            maxLifecycle = if (page == pagerState.targetPage) {
                                Lifecycle.State.RESUMED
                            } else {
                                Lifecycle.State.STARTED
                            }
                        )
                        CompositionLocalProvider(LocalLifecycleOwner provides pageLifecycleOwner) {
                            when (pageTabs.getOrElse(page) { AppTab.HOME }) {
                                AppTab.HOME -> HomePage(
                                    homeViewModel,
                                    pageContentPadding,
                                    onOpenStudioPage = openStudioPage,
                                    onStudioClick = openStudio,
                                    onOpenTmdbList = { tmdbListRequest = it },
                                    onOpenRecords = openRecords,
                                )
                                AppTab.STUDIO -> StudioPage(
                                    contentPadding = pageContentPadding,
                                    externalStudio = externalStudio,
                                    onExternalConsumed = { externalStudio = null },
                                )
                                AppTab.RECORDS -> RecordsPage(contentPadding = pageContentPadding)
                                AppTab.FOLLOWING -> FollowingPage(contentPadding = pageContentPadding)
                                AppTab.SETTINGS -> SettingsPage(contentPadding = pageContentPadding)
                            }
                        }
                    }
                }
            }
            if (liquidGlassEnabled) {
                val homeHorizontal = HomeSettings.layoutFlow.collectAsStateWithLifecycle().value ==
                    HomeSettings.HomeLayout.Horizontal
                if (navAxis == NavAxis.Horizontal && !homeHorizontal) {
                    val scrimColor = MaterialTheme.colorScheme.surfaceContainer.copy(alpha = 0.9f)
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(navBandExtent)
                            .align(Alignment.BottomCenter)
                            .background(Brush.verticalGradient(0f to Color.Transparent, 1f to scrimColor)),
                    )
                }
                Box(
                    modifier = if (navAxis == NavAxis.Horizontal) {
                        Modifier
                            .align(Alignment.BottomCenter)
                            .offset(y = navHideOffset)
                            .graphicsLayer { alpha = navHideAlpha }
                            .fillMaxWidth()
                            .windowInsetsPadding(WindowInsets.navigationBars)
                            .padding(horizontal = 16.dp)
                            .padding(bottom = NavMetrics.MARGIN_DP.dp)
                    } else {
                        Modifier
                            .align(Alignment.CenterStart)
                            .windowInsetsPadding(WindowInsets.systemBars)
                            .padding(vertical = 16.dp)
                            .padding(start = NavMetrics.MARGIN_DP.dp)
                    },
                ) {
                    if (navAxis == NavAxis.Horizontal) {
                      Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                      ) {
                        FloatingNavBar(
                        modifier = Modifier.weight(1f),
                        backdrop = liquidBackdrop,
                        axis = navAxis,
                        selectedTabIndex = { pagerState.targetPage },
                        onTabSelected = selectTab,
                        tabs = glassTabs,
                        config = liquidGlassConfig,
                        interactive = { true },
                        actionItem = if (liveVisible) liveActionItem else null,
                        onActionClick = openLive,
                        actionSlotIndex = liveSlotIndex,
                        labelFontSp = navCustom.labelFontSp,
                        labelBold = navCustom.labelBold,
                        labelColorArgb = navCustom.labelColorArgb,
                        barColorArgb = navCustom.barColorArgb,
                        barCrossDp = navBarCrossDp,
                        iconSizeDp = 24f * navCustom.navIconPct / 100f,
                        iconSpacingDp = navCustom.iconSpacingDp,
                        )
                        SearchCircleButton(
                            sizeDp = navBarCrossDp.coerceIn(48, 64),
                            backdrop = liquidBackdrop,
                            config = liquidGlassConfig,
                        )
                      }
                    } else {
                        FloatingNavBar(
                            backdrop = liquidBackdrop,
                            axis = navAxis,
                            selectedTabIndex = { pagerState.targetPage },
                            onTabSelected = selectTab,
                            tabs = glassTabs,
                            config = liquidGlassConfig,
                            interactive = { true },
                            actionItem = if (liveVisible) liveActionItem else null,
                            onActionClick = openLive,
                            actionSlotIndex = liveSlotIndex,
                            labelFontSp = navCustom.labelFontSp,
                            labelBold = navCustom.labelBold,
                            labelColorArgb = navCustom.labelColorArgb,
                            barColorArgb = navCustom.barColorArgb,
                            barCrossDp = navBarCrossDp,
                            iconSizeDp = 24f * navCustom.navIconPct / 100f,
                            iconSpacingDp = navCustom.iconSpacingDp,
                        )
                    }
                }
            }
            if (surfaceNavVisible && railMode) {
                NavigationRail(
                    modifier = Modifier
                        .align(Alignment.CenterStart)
                        .fillMaxHeight()
                        .windowInsetsPadding(WindowInsets.systemBars),
                    containerColor = navBarColor?.copy(alpha = 0.92f)
                        ?: MaterialTheme.colorScheme.surfaceContainerHigh,
                ) {
                    navCustom.entries.forEach { entry ->
                        if (entry == NavEntry.LIVE) {
                            if (liveVisible) {
                                NavigationRailItem(
                                    selected = false,
                                    onClick = openLive,
                                    icon = {
                                        Icon(
                                            painterResource(liveActionItem.iconRes),
                                            contentDescription = null,
                                        )
                                    },
                                    label = { Text(liveActionItem.label) },
                                    colors = navRailItemColors,
                                )
                            }
                        } else {
                            val tab = entry.toTab() ?: return@forEach
                            val index = pageTabs.indexOf(tab)
                            NavigationRailItem(
                                selected = pagerState.currentPage == index,
                                onClick = { selectTab(index) },
                                icon = {
                                    Icon(
                                        painterResource(tab.icon),
                                        contentDescription = stringResource(tab.labelRes),
                                    )
                                },
                                label = {
                                    Text(
                                        stringResource(tab.labelRes),
                                        fontSize = navCustom.labelFontSp.sp,
                                        fontWeight = if (navCustom.labelBold) {
                                            FontWeight.Bold
                                        } else {
                                            FontWeight.Normal
                                        },
                                    )
                                },
                                colors = navRailItemColors,
                            )
                        }
                    }
                    NavigationRailItem(
                        selected = false,
                        onClick = {
                            context.startActivity(Intent(context, SearchActivity::class.java))
                        },
                        icon = {
                            Icon(
                                imageVector = Icons.Filled.Search,
                                contentDescription = stringResource(R.string.common_search),
                            )
                        },
                        label = { Text(stringResource(R.string.common_search)) },
                        colors = navRailItemColors,
                    )
                }
            }
            // 首页分区全屏覆盖：厂牌页（导航无厂牌时）/ 榜单与平台列表
            if (studioOverlay) {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(MaterialTheme.colorScheme.surfaceContainer),
                ) {
                    StudioPage(
                        contentPadding = pageContentPadding,
                        externalStudio = externalStudio,
                        onExternalConsumed = { externalStudio = null },
                        onClose = { studioOverlay = false },
                    )
                }
            }
            tmdbListRequest?.let { request ->
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(MaterialTheme.colorScheme.surfaceContainer),
                ) {
                    TmdbHomeListPage(
                        request = request,
                        contentPadding = pageContentPadding,
                        onClose = { tmdbListRequest = null },
                        onFilmClick = { hit -> context.jumpToSearch(hit.title) },
                    )
                }
            }
            SheetHost(sheetHost)
        }
    }
}
