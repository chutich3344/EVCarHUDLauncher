package com.lane.dualtest

import android.Manifest
import android.annotation.SuppressLint
import android.app.Activity
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.location.Location
import android.location.LocationListener
import android.location.LocationManager
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.provider.Settings
import android.widget.Toast
import androidx.core.content.ContextCompat
import java.util.concurrent.CopyOnWriteArrayList

data class TrafficSnapshot(
    val sourceLabel: String,
    val isLiveSource: Boolean,
    val speedKmh: Int,
    val speedLimit: Int,
    val overspeed: Boolean,
    val topSign: WazeLink.Sign?,
    val route: WazeLink.Route?,
    val avgZone: WazeLink.Zone?,
    val statusHint: String,
    val needsWazeAccess: Boolean,
    val canWakeWaze: Boolean,
    val hasAnyTrafficApp: Boolean
)

class TrafficDataHub private constructor(private val context: Context) :
    LocationListener, WazeLink.Host, GofaLink.Host {

    companion object {
        @Volatile
        private var instance: TrafficDataHub? = null

        private const val RETURN_MS = 3000L
        private const val WAKE_COOLDOWN_MS = 30 * 60_000L

        fun get(context: Context): TrafficDataHub =
            instance ?: synchronized(this) {
                instance ?: TrafficDataHub(context.applicationContext).also { instance = it }
            }
    }

    private val handler = Handler(Looper.getMainLooper())
    private val listeners = CopyOnWriteArrayList<(TrafficSnapshot) -> Unit>()
    private val locationManager = context.getSystemService(Context.LOCATION_SERVICE) as? LocationManager

    val waze = WazeLink(context, this)
    val gofa = GofaLink(context, this)

    var lastLat: Double = 10.7950
        private set
    var lastLon: Double = 106.7350
        private set
    var hasGpsFix: Boolean = false
        private set

    private var gpsSpeedKmh: Int = -1
    private var gpsSpeedAt: Long = 0L
    private var gpsListening: Boolean = false
    private var running: Boolean = false

    // WazeWake state (aligned with V40 WazeWake.java)
    private var wakingWaze: Boolean = false
    private var lastWakeAt: Long = 0L
    private var wakeBeganAt: Long = 0L
    private var requestedReturn = false
    private val wakeKeepAliveWatcher: (TrafficSnapshot) -> Unit = { }
    private var wakeCheckRunnable: Runnable? = null

    private val ticker = object : Runnable {
        override fun run() {
            if (!running) return
            val src = LauncherPrefs.getTrafficSource(context)
            if (src == LauncherPrefs.SRC_AUTO || src == LauncherPrefs.SRC_WAZE) waze.check()
            if (src == LauncherPrefs.SRC_AUTO || src == LauncherPrefs.SRC_GOFA) gofa.check()
            notifyAllListeners()
            handler.postDelayed(this, 1000L)
        }
    }

    fun addListener(l: (TrafficSnapshot) -> Unit) {
        if (l !in listeners) listeners.add(l)
        if (!running) start()
        l.invoke(snapshot())
    }

    fun removeListener(l: (TrafficSnapshot) -> Unit) {
        listeners.remove(l)
        if (listeners.isEmpty()) stop()
    }

    fun start() {
        running = true
        syncSources()
        startGpsIfAllowed()
        handler.removeCallbacks(ticker)
        handler.post(ticker)
    }

    fun stop() {
        running = false
        handler.removeCallbacks(ticker)
        waze.stop()
        gofa.stop()
        if (gpsListening) {
            locationManager?.let { lm -> runCatching { lm.removeUpdates(this) } }
            gpsListening = false
        }
    }

    fun syncSources() {
        when (LauncherPrefs.getTrafficSource(context)) {
            LauncherPrefs.SRC_WAZE -> { waze.start(); gofa.stop() }
            LauncherPrefs.SRC_GOFA -> { waze.stop(); gofa.start() }
            LauncherPrefs.SRC_GPS -> { waze.stop(); gofa.stop() }
            else -> { waze.start(); gofa.start() }
        }
        notifyAllListeners()
    }

    fun retryWaze() {
        lastWakeAt = 0L
        val src = LauncherPrefs.getTrafficSource(context)
        if (src == LauncherPrefs.SRC_AUTO || src == LauncherPrefs.SRC_WAZE) {
            waze.stop()
            waze.start()
            notifyAllListeners()
            DiagLog.log("WAZE", "Kết nối lại Waze Mod (state=${waze.state})")
        }
    }

    @SuppressLint("MissingPermission")
    fun startGpsIfAllowed() {
        val lm = locationManager ?: return
        if (gpsListening) return
        val ok = ContextCompat.checkSelfPermission(context, Manifest.permission.ACCESS_FINE_LOCATION) ==
            PackageManager.PERMISSION_GRANTED
        if (!ok) return
        runCatching {
            val providers = lm.allProviders
            for (prov in listOf(LocationManager.GPS_PROVIDER, LocationManager.NETWORK_PROVIDER)) {
                if (prov !in providers) continue
                lm.getLastKnownLocation(prov)?.let {
                    lastLat = it.latitude; lastLon = it.longitude; hasGpsFix = true
                }
                val interval = if (prov == LocationManager.GPS_PROVIDER) 1000L else 30_000L
                lm.requestLocationUpdates(prov, interval, 0f, this, Looper.getMainLooper())
                gpsListening = true
            }
        }
    }

    fun hasWazeLiveData(): Boolean = waze.limit > 0 || waze.speed > 0 || waze.route != null

    fun autoWakeWazeIfNeeded(activity: Activity) {
        if (wakingWaze || !LauncherPrefs.isAutoWakeWaze(activity)) return
        val src = LauncherPrefs.getTrafficSource(activity)
        if (src != LauncherPrefs.SRC_AUTO && src != LauncherPrefs.SRC_WAZE) return
        if (waze.state != WazeLink.LIVE || hasWazeLiveData()) return
        if (lastWakeAt > 0L && SystemClock.elapsedRealtime() - lastWakeAt < WAKE_COOLDOWN_MS) return
        wakeWazeMod(activity, force = false)
    }

    fun wakeWazeMod(activity: Activity, force: Boolean = true): Boolean {
        if (wakingWaze) return true
        if (activity.isDestroyed || activity.isFinishing) return false
        val pkg = WazeLink.provider(activity) ?: return false
        val open = activity.packageManager.getLaunchIntentForPackage(pkg) ?: return false
        // Keep the caller task unless Android or the navigation app requires a separate task.
        open.flags = Intent.FLAG_ACTIVITY_NO_ANIMATION
        wakingWaze = true
        requestedReturn = false
        addListener(wakeKeepAliveWatcher)
        val start = SystemClock.uptimeMillis()
        wakeBeganAt = SystemClock.elapsedRealtime()
        try { activity.startActivity(open) }
        catch (e: RuntimeException) {
            DiagLog.log("WAZE", "Không mở được Waze Mod · " + e.javaClass.simpleName)
            stopWake()
            return false
        }
        lastWakeAt = wakeBeganAt
        DiagLog.log("WAZE", "Mở Waze Mod · " + (if (force) "theo yêu cầu" else "tự động"))
        val task = Runnable {
            val elapsed = SystemClock.elapsedRealtime() - wakeBeganAt
            if (!wakingWaze || elapsed > 6000L || activity.isDestroyed || activity.isFinishing) {
                stopWake()
                return@Runnable
            }
            requestedReturn = true
            try {
                DiagLog.log("WAZE", "Yêu cầu về EV sau ${elapsed}ms")
                activity.startActivity(Intent(activity, MainActivity::class.java).apply {
                    addFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP or
                        Intent.FLAG_ACTIVITY_NO_ANIMATION)
                })
            } catch (e: RuntimeException) {
                DiagLog.log("WAZE", "Lỗi quay về · " + e.javaClass.simpleName)
                stopWake()
                return@Runnable
            }
            val timeout = Runnable {
                if (wakingWaze) {
                    DiagLog.log("WAZE", "EV chưa nhận onResume. Kiểm tra quyền hiện nổi hoặc bấm Quay lại.")
                    stopWake()
                }
            }
            wakeCheckRunnable = timeout
            handler.postDelayed(timeout, 3000L)
        }
        wakeCheckRunnable = task
        handler.postAtTime(task, start + RETURN_MS)
        return true
    }

    fun onLauncherResumed(): Boolean {
        if (!wakingWaze) return false
        val completed = requestedReturn
        DiagLog.log("WAZE", if (completed) "EV đã nhận onResume" else "Đã về EV sớm, hủy hẹn giờ")
        stopWake()
        return completed
    }

    fun stopWake() {
        wakingWaze = false
        requestedReturn = false
        wakeCheckRunnable?.let { handler.removeCallbacks(it) }
        wakeCheckRunnable = null
        removeListener(wakeKeepAliveWatcher)
    }

    fun snapshot(): TrafficSnapshot {
        val prefSrc = LauncherPrefs.getTrafficSource(context)
        val hasWazeMod = WazeLink.provider(context) != null
        val hasGofa = GofaLink.isInstalled(context, GofaLink.GOFA)
        val freshGps = if (gpsSpeedKmh >= 0 && SystemClock.elapsedRealtime() - gpsSpeedAt < 5000L) gpsSpeedKmh else -1

        val useWaze = (prefSrc == LauncherPrefs.SRC_WAZE) || (prefSrc == LauncherPrefs.SRC_AUTO && hasWazeMod)
        val useGofa = (prefSrc == LauncherPrefs.SRC_GOFA) || (prefSrc == LauncherPrefs.SRC_AUTO && !hasWazeMod && hasGofa)

        if (useWaze && hasWazeMod) {
            val wSpeed = waze.freshSpeed()
            val speed = when {
                wSpeed >= 0 -> wSpeed
                freshGps >= 0 -> freshGps
                waze.state == WazeLink.LIVE && waze.speed >= 0 -> waze.speed
                else -> -1
            }
            val limit = waze.limit
            val over = waze.over || (limit > 0 && speed > limit)
            val topSign = waze.signs.firstOrNull()
            val needsAccess = waze.state == WazeLink.NEED_ACCESS
            val canWake = (waze.state == WazeLink.LIVE || waze.state == WazeLink.WAITING) && !hasWazeLiveData()

            val hint = when {
                waze.state == WazeLink.NEED_ACCESS -> "Cần cấp quyền chia sẻ trong Waze Mod"
                waze.state == WazeLink.WAITING -> "Đang kết nối Waze Mod..."
                topSign != null -> {
                    val dist = if (topSign.meters > 0) " · Còn ${topSign.meters}m" else ""
                    "${SignIconView.signName(context, topSign.type)}$dist"
                }
                waze.zone != null -> "Đo tốc độ TB · Khuyên ≤ ${waze.zone.advise} km/h"
                waze.route != null && waze.route.street.isNotBlank() -> waze.route.street
                canWake -> "Chưa có dữ liệu · Bấm Đánh thức Waze"
                else -> "Đường thông thoáng"
            }

            return TrafficSnapshot("Waze", waze.state == WazeLink.LIVE, speed, limit, over, topSign, waze.route, waze.zone, hint, needsAccess, canWake, true)
        }

        if (useGofa && hasGofa) {
            val limit = gofa.limit
            return TrafficSnapshot("GOFA", gofa.state == GofaLink.LIVE, freshGps, limit, limit > 0 && freshGps > limit, null, null, null, GofaLink.stateLabel(gofa.state), false, false, true)
        }

        val hint = if (prefSrc == LauncherPrefs.SRC_GPS) {
            if (hasGpsFix) "Tốc độ GPS trực tiếp" else "Đang chờ tín hiệu GPS..."
        } else {
            "Chưa cài Waze Mod / GOFA · Đang dùng GPS"
        }
        return TrafficSnapshot("GPS", hasGpsFix, freshGps, 0, false, null, null, null, hint, false, false, hasWazeMod || hasGofa)
    }

    override fun onLocationChanged(location: Location) {
        lastLat = location.latitude; lastLon = location.longitude; hasGpsFix = true
        if (location.provider == LocationManager.GPS_PROVIDER && location.hasSpeed()) {
            val v = location.speed * 3.6f
            gpsSpeedKmh = if (v < 2f) 0 else v.toInt()
            gpsSpeedAt = SystemClock.elapsedRealtime()
        }
        notifyAllListeners()
    }

    override fun onWaze() = notifyAllListeners()
    override fun onGofa() = notifyAllListeners()

    private fun notifyAllListeners() {
        val snap = snapshot()
        handler.post { listeners.forEach { it.invoke(snap) } }
    }
}
