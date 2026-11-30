package com.cartube.ytauto

import android.app.PendingIntent
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import androidx.car.app.notification.CarPendingIntent

/**
 * Best-effort: bring the POI [CarTubeCarAppService] / [androidx.car.app.navigation.model.MapWithContentTemplate]
 * session to the Android Auto display so video can attach to the host Surface.
 *
 * Uses [CarPendingIntent.getCarApp] (not a geo/NAVIGATE intent) so we do not evict Waze
 * from the Coolwalk navigation slot.
 */
object CarUiLauncher {

    const val ACTION_OPEN_CAR_VIDEO = "com.cartube.ytauto.action.OPEN_CAR_VIDEO"
    const val EXTRA_REASON = "reason"
    const val MEDIA_ID_OPEN_CAR = "ipanhub_open_car_video"

    private const val LAUNCH_COOLDOWN_MS = 2_500L
    private const val REQ_OPEN_VIDEO = 17

    @Volatile private var lastLaunchMs = 0L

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
        CarTubeLog.i("[car-launch] reason=$reason")

        try {
            val intent = Intent()
                .setComponent(ComponentName(app, CarTubeCarAppService::class.java))
                .setAction(ACTION_OPEN_CAR_VIDEO)
                .putExtra(EXTRA_REASON, reason)
            val flags = PendingIntent.FLAG_UPDATE_CURRENT
            val pending = CarPendingIntent.getCarApp(app, REQ_OPEN_VIDEO, intent, flags)
            pending.send()
            CarTubeLog.i("[car-launch] CarPendingIntent sent reason=$reason")
        } catch (e: Exception) {
            CarTubeLog.w("[car-launch] CarPendingIntent failed: ${e.message}")
        }
    }
}
