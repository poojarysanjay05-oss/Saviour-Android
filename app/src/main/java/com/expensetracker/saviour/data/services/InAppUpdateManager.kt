package com.expensetracker.saviour.data.services

import android.app.Activity
import android.util.Log
import androidx.activity.ComponentActivity
import androidx.activity.result.ActivityResultLauncher
import androidx.activity.result.IntentSenderRequest
import androidx.activity.result.contract.ActivityResultContracts
import com.google.android.play.core.appupdate.AppUpdateInfo
import com.google.android.play.core.appupdate.AppUpdateManagerFactory
import com.google.android.play.core.appupdate.AppUpdateOptions
import com.google.android.play.core.install.InstallStateUpdatedListener
import com.google.android.play.core.install.model.AppUpdateType
import com.google.android.play.core.install.model.InstallStatus
import com.google.android.play.core.install.model.UpdateAvailability

/**
 * Manages Google Play In-App Updates for Saviour.
 *
 * Two update modes are used based on the update priority set in Play Console
 * (Dashboard → Release → Production → Release details → Update priority):
 *
 *   Priority 0–3 → **Flexible** (background download, user prompted to restart)
 *   Priority 4–5 → **Immediate** (full-screen blocking overlay, auto-restart)
 *
 * Typical usage in [MainActivity]:
 * ```
 * // onCreate
 * inAppUpdateManager = InAppUpdateManager(this) { downloadComplete = true }
 *
 * // onResume
 * inAppUpdateManager.onResume()
 *
 * // onPause
 * inAppUpdateManager.onPause()
 *
 * // When user taps "Restart" snackbar
 * inAppUpdateManager.completeFlexibleUpdate()
 * ```
 *
 * @param activity           The host activity — must be called from [onCreate].
 * @param onDownloadComplete Called on the main thread when a flexible update
 *                           has finished downloading and is ready to install.
 */
class InAppUpdateManager(
    private val activity: ComponentActivity,
    private val onDownloadComplete: () -> Unit,
) {

    companion object {
        private const val TAG = "InAppUpdateManager"

        /** Updates at or above this priority trigger the immediate (blocking) flow. */
        private const val IMMEDIATE_PRIORITY_THRESHOLD = 4
    }

    private val appUpdateManager = AppUpdateManagerFactory.create(activity)

    /**
     * Listens for flexible download state changes. Registered in [onResume],
     * unregistered in [onPause] to avoid leaks.
     */
    private val installStateListener = InstallStateUpdatedListener { state ->
        if (state.installStatus() == InstallStatus.DOWNLOADED) {
            Log.d(TAG, "Flexible update downloaded — ready to install")
            onDownloadComplete()
        }
    }

    /**
     * Launcher registered during [activity] onCreate. Handles the result of
     * both flexible and immediate update intent senders.
     */
    private val updateLauncher: ActivityResultLauncher<IntentSenderRequest> =
        activity.registerForActivityResult(
            ActivityResultContracts.StartIntentSenderForResult()
        ) { result ->
            when (result.resultCode) {
                Activity.RESULT_OK       -> Log.d(TAG, "Update flow accepted by user")
                Activity.RESULT_CANCELED -> Log.d(TAG, "Update flow cancelled by user")
                else -> Log.w(TAG, "Update flow ended with code: ${result.resultCode}")
            }
        }

    // ─────────────────────────────────────────────────────────────────────────
    // Lifecycle hooks
    // ─────────────────────────────────────────────────────────────────────────

    /**
     * Call from [ComponentActivity.onResume].
     *
     * - Registers the install-state listener for flexible updates.
     * - Checks for a newly available update.
     * - Re-launches an immediate update if one was in progress but interrupted
     *   (e.g. the user backgrounded the app during the update overlay).
     */
    fun onResume() {
        appUpdateManager.registerListener(installStateListener)
        checkForUpdate()
    }

    /**
     * Call from [ComponentActivity.onPause]. Unregisters the listener to
     * prevent memory leaks when the activity is not visible.
     */
    fun onPause() {
        appUpdateManager.unregisterListener(installStateListener)
    }

    // ─────────────────────────────────────────────────────────────────────────
    // Public actions
    // ─────────────────────────────────────────────────────────────────────────

    /**
     * Prompts the user to install a downloaded flexible update and restart.
     * Call this when the user taps the "Restart" action in the update snackbar.
     */
    fun completeFlexibleUpdate() {
        appUpdateManager.completeUpdate()
    }

    // ─────────────────────────────────────────────────────────────────────────
    // Internal
    // ─────────────────────────────────────────────────────────────────────────

    private fun checkForUpdate() {
        appUpdateManager.appUpdateInfo
            .addOnSuccessListener { info -> handleUpdateInfo(info) }
            .addOnFailureListener { e -> Log.w(TAG, "Update check failed: ${e.message}") }
    }

    private fun handleUpdateInfo(info: AppUpdateInfo) {
        when (info.updateAvailability()) {
            UpdateAvailability.UPDATE_AVAILABLE -> {
                val priority   = info.updatePriority()
                val canImmediate = info.isUpdateTypeAllowed(AppUpdateType.IMMEDIATE)
                val canFlexible  = info.isUpdateTypeAllowed(AppUpdateType.FLEXIBLE)

                Log.d(TAG, "Update available — priority=$priority immediate=$canImmediate flexible=$canFlexible")

                when {
                    priority >= IMMEDIATE_PRIORITY_THRESHOLD && canImmediate ->
                        startUpdate(info, AppUpdateType.IMMEDIATE)
                    canFlexible ->
                        startUpdate(info, AppUpdateType.FLEXIBLE)
                }
            }

            // Immediate update was interrupted (app killed during the overlay).
            // Re-launch so the user can finish installing before using the app.
            UpdateAvailability.DEVELOPER_TRIGGERED_UPDATE_IN_PROGRESS -> {
                if (info.isUpdateTypeAllowed(AppUpdateType.IMMEDIATE)) {
                    Log.d(TAG, "Resuming interrupted immediate update")
                    startUpdate(info, AppUpdateType.IMMEDIATE)
                }
            }

            else -> {
                // No update available or already at latest version
                // Check if a flexible update was downloaded but not yet installed
                if (info.installStatus() == InstallStatus.DOWNLOADED) {
                    Log.d(TAG, "Previously downloaded update ready to install")
                    onDownloadComplete()
                }
            }
        }
    }

    private fun startUpdate(info: AppUpdateInfo, @AppUpdateType type: Int) {
        runCatching {
            appUpdateManager.startUpdateFlowForResult(
                info,
                updateLauncher,
                AppUpdateOptions.newBuilder(type).build(),
            )
        }.onFailure { e ->
            Log.e(TAG, "Failed to start update flow: ${e.message}")
        }
    }
}
