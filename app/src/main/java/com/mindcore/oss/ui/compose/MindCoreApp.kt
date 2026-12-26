package com.mindcore.oss.ui.compose

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.ExperimentalSharedTransitionApi
import androidx.compose.animation.SharedTransitionLayout
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.mindcore.oss.settings.ThemePreferences
import com.mindcore.oss.ui.compose.components.MindCoreNavigationBar
import com.mindcore.oss.ui.compose.components.rememberHideOnScrollState
import com.mindcore.oss.ui.compose.navigation.MindCoreDestination
import com.mindcore.oss.ui.compose.navigation.UiThemeMode
import com.mindcore.oss.ui.compose.screens.collections.CollectionsScreen
import com.mindcore.oss.ui.compose.screens.detail.FullscreenImageViewer
import com.mindcore.oss.ui.compose.screens.detail.MemoryDetailScreen
import com.mindcore.oss.ui.compose.screens.home.HomeScreen
import com.mindcore.oss.ui.compose.screens.reminders.RemindersScreen
import com.mindcore.oss.ui.compose.screens.settings.SettingsScreen
import com.mindcore.oss.ui.compose.theme.MindCoreTheme
import com.mindcore.oss.ui.compose.theme.rememberReducedMotionEnabled

private sealed interface MindCoreRoute {
    data object TopLevel : MindCoreRoute
    data class MemoryDetail(
        val memoryId: String,
        val isNewlyAnalyzed: Boolean = false
    ) : MindCoreRoute

    data class FullscreenImage(
        val memoryId: String,
        val imagePath: String
    ) : MindCoreRoute
}

@OptIn(
    ExperimentalSharedTransitionApi::class,
    ExperimentalMaterial3ExpressiveApi::class
)
@Composable
fun MindCoreApp(
    initialDestination: MindCoreDestination = MindCoreDestination.Memories,
    initialMemoryId: String? = null,
    initialMemoryNewlyAnalyzed: Boolean = false,
    onOpenChat: () -> Unit,
    onOpenSearch: () -> Unit,
    onRecordVoiceMemo: () -> Unit,
    onUploadImage: () -> Unit,
    dataRefreshTrigger: Int = 0,
    newlyCapturedMemoryId: String? = null,
    onConsumedNewCapture: () -> Unit = {}
) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current

    var themeMode by remember {
        mutableStateOf(UiThemeMode.fromThemeMode(ThemePreferences.getThemeMode(context)))
    }
    var dynamicThemeEnabled by remember {
        mutableStateOf(ThemePreferences.isMaterialYouEnabled(context))
    }

    // Keep live theme state synced if a standalone Activity updated ThemePreferences.
    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                themeMode = UiThemeMode.fromThemeMode(ThemePreferences.getThemeMode(context))
                dynamicThemeEnabled = ThemePreferences.isMaterialYouEnabled(context)
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    MindCoreTheme(
        themeMode = themeMode,
        dynamicThemeEnabled = dynamicThemeEnabled
    ) {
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

        // Shared hide-on-scroll state for Home, Settings, and Memory Detail.
        val homeHideOnScrollState = rememberHideOnScrollState()
        val settingsHideOnScrollState = rememberHideOnScrollState()
        val detailHideOnScrollState = rememberHideOnScrollState()
        var isHomeSelectionMode by remember { mutableStateOf(false) }
        var settingsOverlayVisible by remember { mutableStateOf(false) }

        LaunchedEffect(newlyCapturedMemoryId) {
            if (!newlyCapturedMemoryId.isNullOrBlank()) {
                val target = MindCoreRoute.MemoryDetail(
                    memoryId = newlyCapturedMemoryId,
                    isNewlyAnalyzed = true
                )
                lastDetailRoute = target
                currentRoute = target
                onConsumedNewCapture()
            }
        }

        val navigateToMemory: (String, Boolean) -> Unit = remember(detailHideOnScrollState) {
            { memoryId, isNewlyAnalyzed ->
                detailHideOnScrollState.show()
                val target = MindCoreRoute.MemoryDetail(
                    memoryId = memoryId,
                    isNewlyAnalyzed = isNewlyAnalyzed
                )
                lastDetailRoute = target
                currentRoute = target
            }
        }

        BackHandler(enabled = currentRoute != MindCoreRoute.TopLevel) {
            currentRoute = when (currentRoute) {
                is MindCoreRoute.FullscreenImage -> {
                    lastDetailRoute?.copy(isNewlyAnalyzed = false) ?: MindCoreRoute.TopLevel
                }
                is MindCoreRoute.MemoryDetail -> MindCoreRoute.TopLevel
                MindCoreRoute.TopLevel -> MindCoreRoute.TopLevel
            }
        }

        Surface(
            modifier = Modifier.fillMaxSize(),
            color = MaterialTheme.colorScheme.surface
        ) {
            Box(modifier = Modifier.fillMaxSize()) {
                SharedTransitionLayout {
                AnimatedContent(
                    targetState = currentRoute,
                    transitionSpec = {
                        if (reducedMotion) {
                            fadeIn(animationSpec = tween(0)) togetherWith
                                fadeOut(animationSpec = tween(0))
                        } else {
                            (fadeIn(animationSpec = tween(220)) +
                                scaleIn(
                                    initialScale = 0.96f,
                                    animationSpec = tween(220)
                                )) togetherWith
                                (fadeOut(animationSpec = tween(180)) +
                                    scaleOut(
                                        targetScale = 0.98f,
                                        animationSpec = tween(180)
                                    ))
                        }
                    },
                    label = "mindcore_app_route",
                    modifier = Modifier.fillMaxSize()
                ) { route ->
                    when (route) {
                        MindCoreRoute.TopLevel -> {
                            Box(modifier = Modifier.fillMaxSize()) {
                                when (currentDestination) {
                                    MindCoreDestination.Memories -> {
                                        HomeScreen(
                                            onOpenChat = onOpenChat,
                                            onOpenSearch = onOpenSearch,
                                            onRecordVoiceMemo = onRecordVoiceMemo,
                                            onUploadImage = onUploadImage,
                                            onSeeAllReminders = {
                                                isHomeSelectionMode = false
                                                settingsHideOnScrollState.show()
                                                currentDestination = MindCoreDestination.Reminders
                                            },
                                            onOpenMemory = navigateToMemory,
                                            refreshTrigger = dataRefreshTrigger,
                                            onSelectionModeChanged = { active ->
                                                isHomeSelectionMode = active
                                            },
                                            hideOnScrollState = homeHideOnScrollState,
                                            sharedTransitionScope = this@SharedTransitionLayout,
                                            animatedVisibilityScope = this@AnimatedContent
                                        )
                                    }

                                    MindCoreDestination.Reminders -> {
                                        RemindersScreen(
                                            onOpenMemory = navigateToMemory,
                                            refreshTrigger = dataRefreshTrigger,
                                            sharedTransitionScope = this@SharedTransitionLayout,
                                            animatedVisibilityScope = this@AnimatedContent
                                        )
                                    }

                                    MindCoreDestination.Collections -> {
                                        CollectionsScreen(
                                            onOpenMemory = navigateToMemory,
                                            refreshTrigger = dataRefreshTrigger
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
                                            onOverlayVisibilityChanged = { visible ->
                                                settingsOverlayVisible = visible
                                            },
                                            hideOnScrollState = settingsHideOnScrollState,
                                            bottomBarInsetPadding = 80.dp
                                        )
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
                        }

                        is MindCoreRoute.MemoryDetail -> {
                            MemoryDetailScreen(
                                memoryId = route.memoryId,
                                isNewlyAnalyzed = route.isNewlyAnalyzed,
                                onBackClick = {
                                    currentRoute = MindCoreRoute.TopLevel
                                },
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

                        is MindCoreRoute.FullscreenImage -> {
                            FullscreenImageViewer(
                                imagePath = route.imagePath,
                                memoryId = route.memoryId,
                                onDismiss = {
                                    currentRoute = lastDetailRoute?.copy(isNewlyAnalyzed = false)
                                        ?: MindCoreRoute.TopLevel
                                },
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
