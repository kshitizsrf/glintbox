package com.glintbox.app.util

import android.app.Activity
import android.content.Context
import androidx.activity.ComponentActivity
import androidx.activity.result.contract.ActivityResultContracts
import androidx.core.content.edit
import androidx.lifecycle.DefaultLifecycleObserver
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleOwner
import com.google.android.play.core.appupdate.AppUpdateInfo
import com.google.android.play.core.appupdate.AppUpdateManagerFactory
import com.google.android.play.core.appupdate.AppUpdateOptions
import com.google.android.play.core.install.InstallStateUpdatedListener
import com.google.android.play.core.install.model.AppUpdateType
import com.google.android.play.core.install.model.InstallStatus
import com.google.android.play.core.install.model.UpdateAvailability
import com.google.android.play.core.review.ReviewManagerFactory
import com.google.android.play.core.ktx.launchReview
import com.google.android.play.core.ktx.requestReview
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.util.concurrent.TimeUnit

/**
 * Google Play's in-app review sheet. Play decides whether the sheet actually appears (it has its own
 * quota), so we only ask at a good moment: right after a save, once the app has been installed for
 * two days and has proven useful (a couple of saves). No pre-prompt or "do you like us?" question:
 * Play's policy forbids gating or nudging, and the sheet itself is short and easy to dismiss.
 */
object InAppReview {
    private val MIN_INSTALL_AGE = TimeUnit.DAYS.toMillis(2)
    private val MIN_GAP_BETWEEN_ASKS = TimeUnit.DAYS.toMillis(30)
    private const val MIN_SAVES = 2

    fun shouldAsk(context: Context, totalSaved: Int, lastAskedAt: Long, now: Long = System.currentTimeMillis()): Boolean {
        val installedAt = runCatching {
            context.packageManager.getPackageInfo(context.packageName, 0).firstInstallTime
        }.getOrDefault(now)
        return totalSaved >= MIN_SAVES &&
            now - installedAt >= MIN_INSTALL_AGE &&
            now - lastAskedAt >= MIN_GAP_BETWEEN_ASKS
    }

    suspend fun launch(activity: Activity) {
        runCatching {
            val manager = ReviewManagerFactory.create(activity)
            manager.launchReview(activity, manager.requestReview())
        }
    }
}

/**
 * Google Play in-app updates. Normal releases download in the background (flexible) and the user
 * restarts when it suits them; releases published with priority 4+ in Play Console are installed
 * straight away (immediate). A flexible update the user declines isn't offered again for that version.
 */
class InAppUpdates(private val activity: ComponentActivity) : DefaultLifecycleObserver {

    private val manager = AppUpdateManagerFactory.create(activity)
    private val prefs = activity.getSharedPreferences("in_app_updates", Context.MODE_PRIVATE)
    private var offeredVersion = 0
    private var forceNextOffer = false

    private val launcher = activity.registerForActivityResult(ActivityResultContracts.StartIntentSenderForResult()) { result ->
        if (result.resultCode == Activity.RESULT_CANCELED && offeredVersion != 0) {
            prefs.edit { putInt(KEY_DECLINED_VERSION, offeredVersion) }
        }
    }

    private val _readyToInstall = MutableStateFlow(false)

    /** True once a flexible update has finished downloading and only needs a restart. */
    val readyToInstall: StateFlow<Boolean> = _readyToInstall.asStateFlow()

    private val listener = InstallStateUpdatedListener { state ->
        if (state.installStatus() == InstallStatus.DOWNLOADED) _readyToInstall.value = true
    }

    init {
        activity.lifecycle.addObserver(this)
    }

    override fun onCreate(owner: LifecycleOwner) {
        manager.registerListener(listener)
        manager.appUpdateInfo.addOnSuccessListener { offerIfAvailable(it, force = forceNextOffer) }
    }

    override fun onResume(owner: LifecycleOwner) {
        manager.appUpdateInfo.addOnSuccessListener { info ->
            if (info.installStatus() == InstallStatus.DOWNLOADED) _readyToInstall.value = true
            // An immediate update that was interrupted (app backgrounded) must be resumed.
            if (info.updateAvailability() == UpdateAvailability.DEVELOPER_TRIGGERED_UPDATE_IN_PROGRESS) {
                start(info, AppUpdateType.IMMEDIATE)
            }
        }
    }

    override fun onDestroy(owner: LifecycleOwner) {
        manager.unregisterListener(listener)
    }

    /** From the update notification: offer the update even if the user skipped this version before. */
    fun offerNow() {
        // Called from Activity.onCreate the regular start-up check hasn't run yet; let it do the forcing
        // so the update sheet isn't launched twice.
        if (activity.lifecycle.currentState == Lifecycle.State.INITIALIZED) {
            forceNextOffer = true
        } else {
            manager.appUpdateInfo.addOnSuccessListener { info -> offerIfAvailable(info, force = true) }
        }
    }

    fun completeUpdate() {
        manager.completeUpdate()
    }

    private fun offerIfAvailable(info: AppUpdateInfo, force: Boolean = false) {
        if (info.updateAvailability() != UpdateAvailability.UPDATE_AVAILABLE) return
        val urgent = info.updatePriority() >= URGENT_PRIORITY
        when {
            urgent && info.isUpdateTypeAllowed(AppUpdateType.IMMEDIATE) -> start(info, AppUpdateType.IMMEDIATE)
            !urgent && !force && prefs.getInt(KEY_DECLINED_VERSION, 0) == info.availableVersionCode() -> Unit
            info.isUpdateTypeAllowed(AppUpdateType.FLEXIBLE) -> start(info, AppUpdateType.FLEXIBLE)
        }
    }

    private fun start(info: AppUpdateInfo, type: Int) {
        offeredVersion = info.availableVersionCode()
        runCatching {
            manager.startUpdateFlowForResult(info, launcher, AppUpdateOptions.newBuilder(type).build())
        }
    }

    private companion object {
        const val KEY_DECLINED_VERSION = "declined_version"
        const val URGENT_PRIORITY = 4
    }
}
