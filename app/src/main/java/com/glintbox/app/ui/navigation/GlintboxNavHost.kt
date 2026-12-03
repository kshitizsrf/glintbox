package com.glintbox.app.ui.navigation

import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Snackbar
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarResult
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import com.glintbox.app.R
import kotlinx.coroutines.delay
import androidx.compose.ui.unit.dp
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import androidx.navigation.toRoute
import androidx.compose.runtime.getValue
import androidx.navigation.NavDestination.Companion.hasRoute
import com.glintbox.app.ui.MainViewModel
import com.glintbox.app.ui.about.AboutScreen
import com.glintbox.app.ui.about.PrivacyScreen
import com.glintbox.app.ui.home.HomeScreen
import com.glintbox.app.ui.onboarding.OnboardingScreen
import com.glintbox.app.ui.trash.TrashScreen
import com.glintbox.app.ui.trim.TrimScreen
import com.glintbox.app.ui.tools.CollageScreen
import com.glintbox.app.ui.tools.QuickTool
import com.glintbox.app.ui.tools.QuickToolScreen
import com.glintbox.app.ui.tools.SplitScreen
import com.glintbox.app.ui.tools.StickerScreen
import com.glintbox.app.ui.tools.StorageScreen
import com.glintbox.app.ui.tools.SupportScreen
import com.glintbox.app.ui.tools.TextStatusScreen
import com.glintbox.app.ui.tools.ToolLaunch
import com.glintbox.app.ui.tools.PhotoEditorScreen
import com.glintbox.app.ui.tools.StatusMixerScreen
import com.glintbox.app.ui.tools.VideoEditorScreen
import androidx.core.net.toUri
import com.glintbox.app.ui.viewer.ViewerScreen

@Composable
fun GlintboxNavHost(
    vm: MainViewModel,
    onboardingDone: Boolean,
    updateReady: Boolean,
    onInstallUpdate: () -> Unit,
) {
    val navController = rememberNavController()
    val snackbar = remember { SnackbarHostState() }
    val context = LocalContext.current
    val backStack by navController.currentBackStackEntryAsState()
    val onHome = backStack?.destination?.hasRoute(HomeRoute::class) == true

    val updateMessage = stringResource(R.string.update_ready)
    val restartLabel = stringResource(R.string.action_restart)
    LaunchedEffect(updateReady) {
        if (!updateReady) return@LaunchedEffect
        // Other messages dismiss the current snackbar, so keep bringing the update prompt back.
        while (true) {
            val result = snackbar.showSnackbar(updateMessage, restartLabel, duration = SnackbarDuration.Indefinite)
            if (result == SnackbarResult.ActionPerformed) {
                onInstallUpdate()
                break
            }
            delay(4_000)
        }
    }

    LaunchedEffect(vm) {
        vm.messages.collect { msg ->
            snackbar.currentSnackbarData?.dismiss()
            snackbar.showSnackbar(context.getString(msg.res, *msg.args.toTypedArray()))
        }
    }

    Box(Modifier.fillMaxSize()) {
        NavHost(
            navController = navController,
            startDestination = if (onboardingDone) HomeRoute else OnboardingRoute,
            enterTransition = { slideInHorizontally(tween(320)) { it / 5 } + fadeIn(tween(320)) },
            exitTransition = { fadeOut(tween(200)) },
            popEnterTransition = { fadeIn(tween(250)) },
            popExitTransition = { slideOutHorizontally(tween(280)) { it / 5 } + fadeOut(tween(280)) },
        ) {
            composable<OnboardingRoute> {
                OnboardingScreen(
                    vm = vm,
                    onFinish = {
                        vm.completeOnboarding()
                        navController.navigate(HomeRoute) {
                            popUpTo(OnboardingRoute) { inclusive = true }
                        }
                    },
                    onOpenPrivacy = { navController.navigate(PrivacyRoute) },
                )
            }
            composable<HomeRoute> {
                HomeScreen(
                    vm = vm,
                    onOpenViewer = { index, saved -> navController.navigate(ViewerRoute(index, saved)) },
                    onOpenAbout = { navController.navigate(AboutRoute) },
                    onOpenPrivacy = { navController.navigate(PrivacyRoute) },
                    onOpenTrash = { navController.navigate(TrashRoute) },
                    onLaunchTool = { launch -> navController.navigate(launch.toRoute()) },
                    onOpenSupport = { navController.navigate(SupportRoute) },
                    onOpenStorage = { navController.navigate(StorageRoute) },
                )
            }
            composable<TextStatusRoute> { TextStatusScreen(vm, onBack = { navController.popBackStack() }) }
            composable<CollageRoute> { entry ->
                CollageScreen(vm, entry.toRoute<CollageRoute>().uris, onBack = { navController.popBackStack() })
            }
            composable<SplitRoute> { entry ->
                SplitScreen(vm, entry.toRoute<SplitRoute>().uri, onBack = { navController.popBackStack() })
            }
            composable<QuickToolRoute> { entry ->
                val route = entry.toRoute<QuickToolRoute>()
                QuickToolScreen(vm, QuickTool.valueOf(route.tool), route.uri, onBack = { navController.popBackStack() })
            }
            composable<StickerRoute> { entry ->
                StickerScreen(vm, entry.toRoute<StickerRoute>().uri, onBack = { navController.popBackStack() })
            }
            composable<MixerRoute> { entry ->
                StatusMixerScreen(vm, entry.toRoute<MixerRoute>().uris, onBack = { navController.popBackStack() })
            }
            composable<PhotoEditRoute> { entry ->
                PhotoEditorScreen(vm, entry.toRoute<PhotoEditRoute>().uri, onBack = { navController.popBackStack() })
            }
            composable<VideoEditRoute> { entry ->
                VideoEditorScreen(vm, entry.toRoute<VideoEditRoute>().uri, onBack = { navController.popBackStack() })
            }
            composable<SupportRoute> { SupportScreen(vm, onBack = { navController.popBackStack() }) }
            composable<StorageRoute> { StorageScreen(vm, onBack = { navController.popBackStack() }) }
            composable<TrashRoute> { TrashScreen(vm = vm, onBack = { navController.popBackStack() }) }
            composable<ViewerRoute>(
                enterTransition = { scaleIn(tween(260), initialScale = 0.92f) + fadeIn(tween(260)) },
                popExitTransition = { scaleOut(tween(220), targetScale = 0.92f) + fadeOut(tween(220)) },
            ) { entry ->
                val route = entry.toRoute<ViewerRoute>()
                ViewerScreen(
                    vm = vm,
                    startIndex = route.startIndex,
                    savedMode = route.savedMode,
                    onBack = { navController.popBackStack() },
                    onTrim = { item -> navController.navigate(TrimRoute(item.uri.toString(), item.name)) },
                    onTool = { launch -> navController.navigate(launch.toRoute()) },
                )
            }
            composable<TrimRoute> { entry ->
                val route = entry.toRoute<TrimRoute>()
                TrimScreen(vm = vm, uri = route.uri.toUri(), onBack = { navController.popBackStack() })
            }
            composable<AboutRoute> { AboutScreen(onBack = { navController.popBackStack() }) }
            composable<PrivacyRoute> { PrivacyScreen(onBack = { navController.popBackStack() }) }
        }

        SnackbarHost(
            hostState = snackbar,
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .navigationBarsPadding()
                .padding(bottom = if (onHome) 96.dp else 88.dp, start = 12.dp, end = 12.dp),
        ) { data ->
            Snackbar(
                snackbarData = data,
                containerColor = MaterialTheme.colorScheme.inverseSurface,
                contentColor = MaterialTheme.colorScheme.inverseOnSurface,
                actionColor = MaterialTheme.colorScheme.inversePrimary,
                shape = MaterialTheme.shapes.medium,
            )
        }
    }
}

private fun ToolLaunch.toRoute(): Any = when (this) {
    ToolLaunch.TextStatus -> TextStatusRoute
    is ToolLaunch.Collage -> CollageRoute(uris)
    is ToolLaunch.Split -> SplitRoute(uri)
    is ToolLaunch.Trim -> TrimRoute(uri, "")
    ToolLaunch.Stickers -> StickerRoute()
    is ToolLaunch.Sticker -> StickerRoute(uri)
    is ToolLaunch.Audio -> QuickToolRoute(QuickTool.AUDIO.name, uri)
    is ToolLaunch.Fit -> QuickToolRoute(QuickTool.FIT.name, uri)
    is ToolLaunch.Mixer -> MixerRoute(uris)
    is ToolLaunch.PhotoEdit -> PhotoEditRoute(uri)
    is ToolLaunch.VideoEdit -> VideoEditRoute(uri)
}
