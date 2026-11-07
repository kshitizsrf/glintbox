package com.glintbox.app

import android.content.Intent
import android.graphics.Color
import android.os.Bundle
import androidx.fragment.app.FragmentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.core.splashscreen.SplashScreen.Companion.installSplashScreen
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.glintbox.app.ui.MainViewModel
import com.glintbox.app.ui.navigation.GlintboxNavHost
import com.glintbox.app.ui.theme.GlintboxTheme
import com.glintbox.app.ui.theme.isAppInDarkTheme
import com.glintbox.app.util.InAppReview
import com.glintbox.app.util.InAppUpdates
import com.glintbox.app.util.EXTRA_TAB

/** A FragmentActivity because the fingerprint lock (BiometricPrompt) needs one. */
class MainActivity : FragmentActivity() {

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        handleTabIntent(intent)
    }

    private var stoppedAt = 0L

    override fun onStop() {
        super.onStop()
        stoppedAt = System.currentTimeMillis()
    }

    override fun onStart() {
        super.onStart()
        // Lock Saved again after a real break, not when a share sheet or picker briefly covers the app.
        if (stoppedAt != 0L && System.currentTimeMillis() - stoppedAt > RELOCK_AFTER_MS) vm.relockSaved()
    }

    /** Widget, Quick Settings tile and notification taps ask for a specific home tab. */
    private fun handleTabIntent(intent: Intent?) {
        val tab = intent?.getIntExtra(EXTRA_TAB, -1) ?: -1
        if (tab >= 0) {
            vm.requestTab(tab)
            intent?.removeExtra(EXTRA_TAB)
        }
    }

    private val vm: MainViewModel by viewModels()
    private lateinit var updates: InAppUpdates

    override fun onCreate(savedInstanceState: Bundle?) {
        val splash = installSplashScreen()
        super.onCreate(savedInstanceState)
        splash.setKeepOnScreenCondition { vm.settings.value == null }
        enableEdgeToEdge()
        updates = InAppUpdates(this)
        handleTabIntent(intent)

        setContent {
            val settings by vm.settings.collectAsStateWithLifecycle()
            val updateReady by updates.readyToInstall.collectAsStateWithLifecycle()

            LaunchedEffect(Unit) {
                vm.reviewRequests.collect { InAppReview.launch(this@MainActivity) }
            }
            val dark = isAppInDarkTheme(settings)

            DisposableEffect(dark) {
                enableEdgeToEdge(
                    statusBarStyle = if (dark) SystemBarStyle.dark(Color.TRANSPARENT)
                    else SystemBarStyle.light(Color.TRANSPARENT, Color.TRANSPARENT),
                    navigationBarStyle = if (dark) SystemBarStyle.dark(Color.TRANSPARENT)
                    else SystemBarStyle.light(Color.TRANSPARENT, Color.TRANSPARENT),
                )
                onDispose { }
            }

            GlintboxTheme(settings) {
                val current = settings ?: return@GlintboxTheme
                // Decide the start screen once; later settings changes must not rebuild the graph.
                val onboardingDone = remember { current.onboardingDone }
                GlintboxNavHost(
                    vm = vm,
                    onboardingDone = onboardingDone,
                    updateReady = updateReady,
                    onInstallUpdate = updates::completeUpdate,
                )
            }
        }
    }

    private companion object {
        const val RELOCK_AFTER_MS = 30_000L
    }
}
