package com.mindcore.oss.ui.compose

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedContentTransitionScope
import androidx.compose.animation.ContentTransform
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.ExperimentalSharedTransitionApi
import androidx.compose.animation.SharedTransitionLayout
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.mindcore.oss.settings.ThemePreferences
import com.mindcore.oss.ui.compose.components.ClearFocusOnImeHidden
import com.mindcore.oss.ui.compose.components.MindCoreNavigationBar
import com.mindcore.oss.ui.compose.components.rememberHideOnScrollState
import com.mindcore.oss.ui.compose.navigation.MindCoreDestination
import com.mindcore.oss.ui.compose.navigation.UiThemeMode
import com.mindcore.oss.ui.compose.screens.collections.CollectionsScreen
import com.mindcore.oss.ui.compose.screens.collections.CollectionsViewModel
import com.mindcore.oss.ui.compose.screens.conversation.ConversationScreen
import com.mindcore.oss.ui.compose.screens.conversation.ConversationViewModel
import com.mindcore.oss.ui.compose.screens.detail.FullscreenImageViewer
import com.mindcore.oss.ui.compose.screens.detail.MemoryDetailScreen
import com.mindcore.oss.ui.compose.screens.home.HomeScreen
import com.mindcore.oss.ui.compose.screens.home.HomeViewModel
import com.mindcore.oss.ui.compose.screens.reminders.RemindersScreen
import com.mindcore.oss.ui.compose.screens.reminders.RemindersViewModel
import com.mindcore.oss.ui.compose.screens.reminders.ReminderTab
import com.mindcore.oss.ui.compose.screens.search.SearchScreen
import com.mindcore.oss.ui.compose.screens.settings.SettingsScreen
import com.mindcore.oss.ui.compose.screens.tasks.TasksScreen
import com.mindcore.oss.ui.compose.theme.MindCoreTheme
import com.mindcore.oss.ui.compose.theme.mindCoreBouncySlideTransition
import com.mindcore.oss.ui.compose.theme.rememberReducedMotionEnabled

private sealed interface MindCoreRoute {
    data object TopLevel : MindCoreRoute
    data object Search : MindCoreRoute
    data object Conversation : MindCoreRoute
    data object Tasks : MindCoreRoute
    data class MemoryDetail(
        val memoryId: String,
        val isNewlyAnalyzed: Boolean = false
    ) : MindCoreRoute

    data class FullscreenImage(
        val memoryId: String,
        val imagePath: String
    ) : MindCoreRoute
}

private val EmphasizedDecelerateEasing = CubicBezierEasing(0.05f, 0.7f, 0.1f, 1f)
private val EmphasizedAccelerateEasing = CubicBezierEasing(0.3f, 0f, 0.8f, 0.15f)

@OptIn(
    ExperimentalSharedTransitionApi::class,
    ExperimentalMaterial3ExpressiveApi::class
)
@Composable
fun MindCoreApp(
    initialDestination: MindCoreDestination = MindCoreDestination.Memories,
    initialMemoryId: String? = null,
    initialMemoryNewlyAnalyzed: Boolean = false,
    onRecordVoiceMemo: () -> Unit,
    onUploadImage: () -> Unit,
    dataRefreshTrigger: Int = 0,
    newlyCapturedMemoryId: String? = null,
    onConsumedNewCapture: () -> Unit = {},
    externalStatusMessage: String? = null,
    onConsumeExternalStatus: () -> Unit = {}
) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current

    var themeMode by remember {
        mutableStateOf(UiThemeMode.fromThemeMode(ThemePreferences.getThemeMode(context)))
    }
    var dynamicThemeEnabled by remember {
        mutableStateOf(ThemePreferences.isMaterialYouEnabled(context))
    }
    var oledBlackEnabled by remember {
        mutableStateOf(ThemePreferences.isOledBlackEnabled(context))
    }

    // Keep live theme state synced if a standalone Activity updated ThemePreferences.
    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                themeMode = UiThemeMode.fromThemeMode(ThemePreferences.getThemeMode(context))
                dynamicThemeEnabled = ThemePreferences.isMaterialYouEnabled(context)
                oledBlackEnabled = ThemePreferences.isOledBlackEnabled(context)
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    MindCoreTheme(
        themeMode = themeMode,
        dynamicThemeEnabled = dynamicThemeEnabled,
        oledBlackEnabled = oledBlackEnabled
    ) {
        ClearFocusOnImeHidden()
        val reducedMotion = rememberReducedMotionEnabled()

        var currentDestination by rememberSaveable {
            mutableStateOf(initialDestination)
        }
        var currentRoute by remember {
            mutableStateOf<MindCoreRoute>(
                if (!initialMemoryId.isNullOrBlank()) {
                    MindCoreRoute.MemoryDetail(initialMemoryId, initialMemoryNewlyAnalyzed)
                } else {
                    MindCoreRoute.TopLevel
                }
            )
        }
        var lastDetailRoute by remember {
            mutableStateOf<MindCoreRoute.MemoryDetail?>(
                currentRoute as? MindCoreRoute.MemoryDetail
            )
        }
        val detailBackStack = remember { mutableStateListOf<MindCoreRoute>() }

        // Shared hide-on-scroll state for Home, Settings, and Memory Detail.
        val homeHideOnScrollState = rememberHideOnScrollState()
        val settingsHideOnScrollState = rememberHideOnScrollState()
        val detailHideOnScrollState = rememberHideOnScrollState()
        var isHomeSelectionMode by remember { mutableStateOf(false) }
        var settingsOverlayVisible by remember { mutableStateOf(false) }

        // The tab host stays mounted underneath every overlay route, so its ViewModels,
        // list scroll position, and tab state survive opening and closing a memory card.
        val homeViewModel: HomeViewModel = viewModel()
        val remindersViewModel: RemindersViewModel = viewModel()
        val collectionsViewModel: CollectionsViewModel = viewModel()
        val homeListState: LazyListState = rememberLazyListState()
        // Owned here so switching tabs never replays the home summary tile spin once finished.
        var homeSummaryRotationCompleted by rememberSaveable { mutableStateOf(false) }

        var previousRoute by remember { mutableStateOf<MindCoreRoute?>(null) }
        LaunchedEffect(currentRoute) {
            val previous = previousRoute
            previousRoute = currentRoute
            // Returning to the tab host: refresh tab data that may have been edited or
            // deleted from the detail screen while the tab host was covered.
            if (previous != null && currentRoute == MindCoreRoute.TopLevel) {
                detailBackStack.clear()
                homeViewModel.refresh()
                remindersViewModel.refresh()
                collectionsViewModel.refresh()
            }
        }

        LaunchedEffect(newlyCapturedMemoryId) {
            if (!newlyCapturedMemoryId.isNullOrBlank()) {
                val target = MindCoreRoute.MemoryDetail(
                    memoryId = newlyCapturedMemoryId,
                    isNewlyAnalyzed = true
                )
                detailBackStack.clear()
                lastDetailRoute = target
                currentRoute = target
                onConsumedNewCapture()
            }
        }

        val navigateToMemory: (String, Boolean) -> Unit = remember(detailHideOnScrollState) {
            { memoryId, isNewlyAnalyzed ->
                val cur = currentRoute
                if (cur is MindCoreRoute.MemoryDetail && cur.memoryId == memoryId) {
                    // Avoid pushing duplicate consecutive MemoryDetail entries for the same memory.
                } else {
                    detailHideOnScrollState.show()
                    when (cur) {
                        is MindCoreRoute.MemoryDetail -> {
                            detailBackStack.add(cur.copy(isNewlyAnalyzed = false))
                        }
                        is MindCoreRoute.Search,
                        is MindCoreRoute.Conversation,
                        MindCoreRoute.Tasks -> {
                            detailBackStack.add(cur)
                        }
                        is MindCoreRoute.FullscreenImage -> {
                            lastDetailRoute?.copy(isNewlyAnalyzed = false)?.let {
                                detailBackStack.add(it)
                            }
                        }
                        MindCoreRoute.TopLevel -> {
                            detailBackStack.clear()
                            detailBackStack.add(MindCoreRoute.TopLevel)
                        }
                    }
                    val target = MindCoreRoute.MemoryDetail(
                        memoryId = memoryId,
                        isNewlyAnalyzed = isNewlyAnalyzed
                    )
                    lastDetailRoute = target
                    currentRoute = target
                }
            }
        }

        val navigateBackFromCurrent: () -> Unit = {
            currentRoute = when (currentRoute) {
                is MindCoreRoute.FullscreenImage -> {
                    lastDetailRoute?.copy(isNewlyAnalyzed = false)
                        ?: if (detailBackStack.isNotEmpty()) {
                            val popped = detailBackStack.removeAt(detailBackStack.lastIndex)
                            if (popped is MindCoreRoute.MemoryDetail) {
                                val restored = popped.copy(isNewlyAnalyzed = false)
                                lastDetailRoute = restored
                                detailHideOnScrollState.show()
                                restored
                            } else {
                                lastDetailRoute = null
                                popped
                            }
                        } else {
                            lastDetailRoute = null
                            MindCoreRoute.TopLevel
                        }
                }
                is MindCoreRoute.MemoryDetail -> {
                    if (detailBackStack.isNotEmpty()) {
                        val popped = detailBackStack.removeAt(detailBackStack.lastIndex)
                        if (popped is MindCoreRoute.MemoryDetail) {
                            val restored = popped.copy(isNewlyAnalyzed = false)
                            lastDetailRoute = restored
                            detailHideOnScrollState.show()
                            restored
                        } else {
                            lastDetailRoute = null
                            popped
                        }
                    } else {
                        lastDetailRoute = null
                        MindCoreRoute.TopLevel
                    }
                }
                is MindCoreRoute.Search,
                is MindCoreRoute.Conversation,
                MindCoreRoute.Tasks -> {
                    detailBackStack.clear()
                    MindCoreRoute.TopLevel
                }
                MindCoreRoute.TopLevel -> {
                    detailBackStack.clear()
                    MindCoreRoute.TopLevel
                }
            }
        }

        BackHandler(enabled = currentRoute != MindCoreRoute.TopLevel) {
            navigateBackFromCurrent()
        }

        Surface(
            modifier = Modifier.fillMaxSize(),
            color = MaterialTheme.colorScheme.surface
        ) {
            SharedTransitionLayout {
                Box(modifier = Modifier.fillMaxSize()) {
                    // ── Persistent tab host (underlay) ───────────────────────────
                    // Never fades, scales, or slides during route changes, and is never
                    // drawn over a detail page, so the bottom navigation bar can't overlap
                    // an opening/closing card and the list keeps its exact scroll offset.
                    Box(modifier = Modifier.fillMaxSize()) {
                        AnimatedContent(
                            targetState = currentDestination,
                            transitionSpec = {
                                mindCoreBouncySlideTransition(
                                    reducedMotion = reducedMotion,
                                    direction = if (targetState.ordinal >= initialState.ordinal) 1 else -1
                                )
                            },
                            label = "mindcore_main_tabs",
                            modifier = Modifier.fillMaxSize()
                        ) { destination ->
                            when (destination) {
                                MindCoreDestination.Memories -> {
                                    HomeScreen(
                                        onOpenChat = {
                                            detailBackStack.clear()
                                            currentRoute = MindCoreRoute.Conversation
                                        },
                                        onOpenSearch = {
                                            detailBackStack.clear()
                                            currentRoute = MindCoreRoute.Search
                                        },
                                        onRecordVoiceMemo = onRecordVoiceMemo,
                                        onUploadImage = onUploadImage,
                                        onSeeAllReminders = {
                                            isHomeSelectionMode = false
                                            settingsHideOnScrollState.show()
                                            remindersViewModel.selectTab(ReminderTab.UPCOMING)
                                            currentDestination = MindCoreDestination.Reminders
                                        },
                                        onOpenTasks = {
                                            isHomeSelectionMode = false
                                            detailBackStack.clear()
                                            currentRoute = MindCoreRoute.Tasks
                                        },
                                        onOpenMemory = navigateToMemory,
                                        summaryRotationCompleted = homeSummaryRotationCompleted,
                                        onSummaryRotationCompleted = {
                                            homeSummaryRotationCompleted = true
                                        },
                                        refreshTrigger = dataRefreshTrigger,
                                        externalStatusMessage = externalStatusMessage,
                                        onConsumeExternalStatus = onConsumeExternalStatus,
                                        onSelectionModeChanged = { active ->
                                            isHomeSelectionMode = active
                                        },
                                        hideOnScrollState = homeHideOnScrollState,
                                        listState = homeListState,
                                        viewModel = homeViewModel
                                    )
                                }

                                MindCoreDestination.Reminders -> {
                                    RemindersScreen(
                                        onOpenMemory = navigateToMemory,
                                        refreshTrigger = dataRefreshTrigger,
                                        viewModel = remindersViewModel
                                    )
                                }

                                MindCoreDestination.Collections -> {
                                    CollectionsScreen(
                                        onOpenMemory = navigateToMemory,
                                        refreshTrigger = dataRefreshTrigger,
                                        viewModel = collectionsViewModel
                                    )
                                }

                                MindCoreDestination.Settings -> {
                                    SettingsScreen(
                                        onThemeModeChanged = { newMode ->
                                            themeMode = newMode
                                        },
                                        onDynamicThemeChanged = { enabled ->
                                            dynamicThemeEnabled = enabled
                                        },
                                        onOledBlackChanged = { enabled ->
                                            oledBlackEnabled = enabled
                                        },
                                        onOverlayVisibilityChanged = { visible ->
                                            settingsOverlayVisible = visible
                                        },
                                        hideOnScrollState = settingsHideOnScrollState,
                                        bottomBarInsetPadding = 80.dp
                                    )
                                }
                            }
                        }

                        val navBarVisible = when (currentDestination) {
                            MindCoreDestination.Memories -> !isHomeSelectionMode && homeHideOnScrollState.visible
                            MindCoreDestination.Settings -> !settingsOverlayVisible && settingsHideOnScrollState.visible
                            else -> true
                        }

                        MindCoreNavigationBar(
                            currentDestination = currentDestination,
                            onDestinationSelected = { destination ->
                                if (destination != MindCoreDestination.Memories) {
                                    isHomeSelectionMode = false
                                }
                                if (destination != MindCoreDestination.Settings) {
                                    settingsOverlayVisible = false
                                }
                                homeHideOnScrollState.show()
                                settingsHideOnScrollState.show()
                                currentDestination = destination
                            },
                            visible = navBarVisible,
                            modifier = Modifier.align(Alignment.BottomCenter)
                        )
                    }

                    // ── Overlay routes (drawn above the tab host) ────────────────
                    // TopLevel renders an empty transparent layer here, leaving the tab
                    // host visible and interactive. Every other route is an opaque
                    // full-screen page that slides in/out above the tab host.
                    AnimatedContent(
                        targetState = currentRoute,
                        transitionSpec = { mindCoreRouteTransition(reducedMotion) },
                        label = "mindcore_app_route",
                        modifier = Modifier.fillMaxSize()
                    ) { route ->
                        when (route) {
                            MindCoreRoute.TopLevel -> {
                                Box(modifier = Modifier.fillMaxSize())
                            }

                            MindCoreRoute.Search -> {
                                RouteOverlay {
                                    SearchScreen(
                                        onBackClick = navigateBackFromCurrent,
                                        onOpenMemory = { memoryId -> navigateToMemory(memoryId, false) }
                                    )
                                }
                            }

                            MindCoreRoute.Conversation -> {
                                val chatViewModel: ConversationViewModel = viewModel()
                                val chatState by chatViewModel.uiState.collectAsStateWithLifecycle()
                                LaunchedEffect(Unit) {
                                    chatViewModel.refreshCloudConfigStatus()
                                }
                                RouteOverlay {
                                    ConversationScreen(
                                        uiState = chatState,
                                        onBackClick = navigateBackFromCurrent,
                                        onSendMessage = chatViewModel::sendMessage,
                                        onRefreshSuggestions = chatViewModel::rotateSuggestions,
                                        onToggleThinking = chatViewModel::toggleThinking,
                                        onClearChat = chatViewModel::clearChat,
                                        onOpenMemory = { memoryId -> navigateToMemory(memoryId, false) },
                                        onOpenSettings = {
                                            settingsHideOnScrollState.show()
                                            detailBackStack.clear()
                                            currentDestination = MindCoreDestination.Settings
                                            currentRoute = MindCoreRoute.TopLevel
                                        }
                                    )
                                }
                            }

                            MindCoreRoute.Tasks -> {
                                RouteOverlay {
                                    TasksScreen(
                                        onBackClick = navigateBackFromCurrent,
                                        onOpenMemory = navigateToMemory
                                    )
                                }
                            }

                            is MindCoreRoute.MemoryDetail -> {
                                RouteOverlay {
                                    MemoryDetailScreen(
                                        memoryId = route.memoryId,
                                        isNewlyAnalyzed = route.isNewlyAnalyzed,
                                        onBackClick = navigateBackFromCurrent,
                                        onOpenMemory = { relatedId -> navigateToMemory(relatedId, false) },
                                        onOpenFullscreenImage = { imagePath ->
                                            lastDetailRoute = route.copy(isNewlyAnalyzed = false)
                                            currentRoute = MindCoreRoute.FullscreenImage(
                                                memoryId = route.memoryId,
                                                imagePath = imagePath
                                            )
                                        },
                                        hideOnScrollState = detailHideOnScrollState,
                                        sharedTransitionScope = this@SharedTransitionLayout,
                                        animatedVisibilityScope = this@AnimatedContent
                                    )
                                }
                            }

                            is MindCoreRoute.FullscreenImage -> {
                                RouteOverlay {
                                    FullscreenImageViewer(
                                        imagePath = route.imagePath,
                                        memoryId = route.memoryId,
                                        onDismiss = navigateBackFromCurrent,
                                        sharedTransitionScope = this@SharedTransitionLayout,
                                        animatedVisibilityScope = this@AnimatedContent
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

/**
 * Full-screen wrapper for overlay routes. It absorbs pointer hits across the whole
 * screen so a covered tab host can never receive touches through gaps in the page.
 */
@Composable
private fun RouteOverlay(
    content: @Composable () -> Unit
) {
    Box(
        modifier = Modifier
            .fillMaxSize()
            .pointerInput(Unit) {
                awaitPointerEventScope {
                    while (true) {
                        awaitPointerEvent()
                    }
                }
            }
    ) {
        content()
    }
}

/**
 * Route motion for the overlay layer above the persistent tab host:
 * - Detail / Search / Chat pages slide up from the bottom as opaque sheets and slide
 *   back down when closed, revealing whatever page was underneath (tab host or
 *   search/chat). There is no cross-fade or scale overlap with the tab host's bottom
 *   navigation bar.
 * - Fullscreen image viewer keeps the soft fade/zoom used with its shared hero image.
 * - Reduced-motion switches routes instantly.
 */
private fun AnimatedContentTransitionScope<MindCoreRoute>.mindCoreRouteTransition(
    reducedMotion: Boolean
): ContentTransform {
    if (reducedMotion) {
        return EnterTransition.None togetherWith ExitTransition.None
    }

    val initial = initialState
    val target = targetState

    if (initial is MindCoreRoute.FullscreenImage || target is MindCoreRoute.FullscreenImage) {
        return (fadeIn(animationSpec = tween(220)) +
            scaleIn(initialScale = 0.96f, animationSpec = tween(220))) togetherWith
            (fadeOut(animationSpec = tween(180)) +
                scaleOut(targetScale = 0.98f, animationSpec = tween(180)))
    }

    val slideIn = slideInVertically(
        animationSpec = tween(durationMillis = 320, easing = EmphasizedDecelerateEasing),
        initialOffsetY = { fullHeight -> fullHeight }
    )
    val slideOut = slideOutVertically(
        animationSpec = tween(durationMillis = 280, easing = EmphasizedAccelerateEasing),
        targetOffsetY = { fullHeight -> fullHeight }
    )

    val targetIsDetail = target is MindCoreRoute.MemoryDetail
    val initialIsDetail = initial is MindCoreRoute.MemoryDetail
    val targetIsAuxiliaryPage =
        target is MindCoreRoute.Search ||
            target is MindCoreRoute.Conversation ||
            target is MindCoreRoute.Tasks
    val initialIsAuxiliaryPage =
        initial is MindCoreRoute.Search ||
            initial is MindCoreRoute.Conversation ||
            initial is MindCoreRoute.Tasks

    return when {
        // Detail opens over tabs / search / chat: slide up from the bottom.
        targetIsDetail && !initialIsDetail -> {
            slideIn togetherWith ExitTransition.None
        }

        // Detail closes: slide down on top, revealing the page underneath.
        initialIsDetail && !targetIsDetail -> {
            (EnterTransition.None togetherWith slideOut).also { it.targetContentZIndex = -1f }
        }

        // Search or chat opens from the tab host: slide up from the bottom.
        targetIsAuxiliaryPage && !initialIsAuxiliaryPage && !initialIsDetail -> {
            slideIn togetherWith ExitTransition.None
        }

        // Back from search or chat to the tab host: slide down on top, revealing the tabs.
        target == MindCoreRoute.TopLevel && !initialIsDetail -> {
            (EnterTransition.None togetherWith slideOut).also { it.targetContentZIndex = -1f }
        }

        // Same-level route swap (e.g. another detail page): soft fade.
        else -> {
            fadeIn(animationSpec = tween(220)) togetherWith fadeOut(animationSpec = tween(180))
        }
    }
}
