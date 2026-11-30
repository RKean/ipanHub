package com.cartube.ytauto

import android.app.PendingIntent
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import androidx.car.app.notification.CarPendingIntent

/**
 * Bring the POI [CarTubeCarAppService] session to the Android Auto display so video
 * can attach to the host Surface, without a geo/NAVIGATE intent (that can evict Waze).
 *
 * [launchCarVideoUi] still sends [CarPendingIntent] directly, but Gearhead often logs
 * `CarApp.NBR: Notification intent missing expected extra` because the host only
 * injects `START_CAR_APP_BINDER_KEY` when the user taps a notification that was
 * extended with [androidx.car.app.notification.CarAppExtender]. The playback
 * notification carries that extender so a tap on the car opens the video session.
 */
object CarUiLauncher {

    const val ACTION_OPEN_CAR_VIDEO = "com.cartube.ytauto.action.OPEN_CAR_VIDEO"
    const val EXTRA_REASON = "reason"
    const val MEDIA_ID_OPEN_CAR = "ipanhub_open_car_video"
    const val CUSTOM_ACTION_OPEN_VIDEO = "com.cartube.ytauto.action.OPEN_CAR_VIDEO_CUSTOM"

    private const val LAUNCH_COOLDOWN_MS = 2_500L
    private const val REQ_OPEN_VIDEO = 17

    @Volatile private var lastLaunchMs = 0L

    fun carAppPendingIntent(context: Context, reason: String): PendingIntent {
        val app = context.applicationContext
        val intent = Intent()
            .setComponent(ComponentName(app, CarTubeCarAppService::class.java))
            .setAction(ACTION_OPEN_CAR_VIDEO)
            .putExtra(EXTRA_REASON, reason)
        // CarPendingIntent forces FLAG_MUTABLE; do not also set IMMUTABLE.
        return CarPendingIntent.getCarApp(app, REQ_OPEN_VIDEO, intent, PendingIntent.FLAG_UPDATE_CURRENT)
    }

    fun launchCarVideoUi(context: Context, reason: String) {
        val now = System.currentTimeMillis()
        if (now - lastLaunchMs < LAUNCH_COOLDOWN_MS) {
            CarTubeLog.d("[car-launch] skip cooldown reason=$reason")
            return
        }
        if (!CarConnection.isAndroidAutoProjectionActive && !CarConnection.isCarSessionActive) {
            CarTubeLog.d("[car-launch] skip (no AA projection) reason=$reason")
            return
        }
        lastLaunchMs = now
        val app = context.applicationContext
        CarTubeLog.i(
            "[car-launch] reason=$reason session=${CarConnection.isCarSessionActive} " +
                "projection=${CarConnection.isAndroidAutoProjectionActive} " +
                "installer=${AaInstallTrust.installingPackageName(app)}"
        )

        try {
            carAppPendingIntent(app, reason).send()
            CarTubeLog.i("[car-launch] CarPendingIntent sent reason=$reason")
        } catch (e: Exception) {
            CarTubeLog.w("[car-launch] CarPendingIntent failed: ${e.message}")
        }
    }
}
