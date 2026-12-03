package com.cartube.ytauto

import android.util.Log
import java.util.ArrayDeque

/** Ring buffer of recent CarTube logs for on-device copy/share. */
object CarTubeLog {

    const val TAG = "CarTube"
    private const val CAPACITY = 300
    private val lock = Any()
    private val ring = ArrayDeque<String>(CAPACITY + 1)

    fun playerTag(): String = PlaybackEngine.playerHashLabel()

    fun i(message: String, tr: Throwable? = null) = write('I', message, tr)

    fun w(message: String, tr: Throwable? = null) = write('W', message, tr)

    fun e(message: String, tr: Throwable? = null) = write('E', message, tr)

    fun d(message: String) = write('D', message, null)

    fun surfaceIdentity(surface: Any?): String =
        if (surface == null) "null" else Integer.toHexString(System.identityHashCode(surface))

    /** Persisted car-side events survive process death (the car session may run in a fresh process). */
    private fun persistFile(): java.io.File? = try {
        java.io.File(CarTubeApp.instance.filesDir, "car-events.log")
    } catch (e: Throwable) { null }

    private fun persistCarLine(line: String) {
        try {
            val f = persistFile() ?: return
            if (f.exists() && f.length() > 60_000) {
                val keep = f.readLines().takeLast(150)
                f.writeText(keep.joinToString("\n") + "\n")
            }
            f.appendText(line + "\n")
        } catch (_: Throwable) {}
    }

    /** Diagnostic header: device, AA version, install source, last car connection facts. */
    fun diagnosticsHeader(context: android.content.Context): String {
        val sb = StringBuilder()
        fun add(k: String, v: Any?) { sb.append(k).append(": ").append(v).append('\n') }
        try {
            val pm = context.packageManager
            val pi = pm.getPackageInfo(context.packageName, 0)
            add("app", "${pi.versionName} (${if (android.os.Build.VERSION.SDK_INT >= 28) pi.longVersionCode else 0})")
            add("device", "${android.os.Build.MANUFACTURER} ${android.os.Build.MODEL} sdk=${android.os.Build.VERSION.SDK_INT}")
            add("installer", AaInstallTrust.installingPackageName(context))
            for (pkg in listOf("com.google.android.projection.gearhead", "com.android.vending")) {
                val v = try { pm.getPackageInfo(pkg, 0).let { "${it.versionName}" } } catch (e: Exception) { "not found" }
                add(pkg, v)
            }
            add("aaProjectionActive", CarConnection.isAndroidAutoProjectionActive)
            add("carSessionActive", CarConnection.isCarSessionActive)
            add("aaConnectionState", CarConnection.lastConnectionState)
            add("carAppApiLevel", CarConnection.lastApiLevel)
            add("hostPackage", CarConnection.lastHostPackage)
            add("hostApiLevelMax", try { androidx.car.app.versioning.CarAppApiLevels.getLatest() } catch (e: Throwable) { "?" })
            add("lastTemplate", CarConnection.lastTemplate)
            add("lastTemplateError", CarConnection.lastTemplateError)
            add("lastSurface", CarConnection.lastSurface)
            add("sessionsCreated", CarConnection.sessionsCreated)
            add("carServiceBinds", CarConnection.serviceBinds)
            add("mediaBrowserConnects", CarConnection.mediaBrowserConnects)
        } catch (e: Throwable) {
            sb.append("header error: $e\n")
        }
        val persisted = try { persistFile()?.takeIf { it.exists() }?.readText().orEmpty() } catch (e: Throwable) { "" }
        sb.append("--- persisted car events (survive restarts) ---\n").append(persisted)
        sb.append("--- ring buffer ---\n").append(dump())
        return sb.toString()
    }

    fun dump(): String = synchronized(lock) { ring.joinToString("\n") }

    private fun write(level: Char, message: String, tr: Throwable?) {
        val line = "${System.currentTimeMillis()} $level ${playerTag()} $message"
        synchronized(lock) {
            if (ring.size >= CAPACITY) ring.removeFirst()
            ring.addLast(line)
        }
        if (message.startsWith("[car") || level == 'E') persistCarLine(line)
        when (level) {
            'E' -> if (tr != null) Log.e(TAG, message, tr) else Log.e(TAG, message)
            'W' -> if (tr != null) Log.w(TAG, message, tr) else Log.w(TAG, message)
            'D' -> Log.d(TAG, message)
            else -> Log.i(TAG, message)
        }
    }
}