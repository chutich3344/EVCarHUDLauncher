package com.lane.dualtest

import android.Manifest
import android.annotation.SuppressLint
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.content.res.Configuration
import android.graphics.Color
import android.graphics.Typeface
import android.media.AudioManager
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.provider.Settings
import android.text.TextUtils
import android.view.Gravity
import android.view.KeyEvent
import android.view.MotionEvent
import android.view.View
import android.view.ViewOutlineProvider
import android.webkit.WebChromeClient
import android.webkit.WebResourceRequest
import android.webkit.WebSettings
import android.webkit.WebView
import android.webkit.WebViewClient
import android.widget.AdapterView
import android.widget.EditText
import android.widget.FrameLayout
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.SeekBar
import android.widget.Spinner
import android.widget.TextView
import android.widget.Toast
import androidx.appcompat.app.AlertDialog
import androidx.appcompat.app.AppCompatActivity
import androidx.constraintlayout.widget.ConstraintLayout
import androidx.constraintlayout.widget.Guideline
import androidx.core.app.ActivityCompat
import androidx.core.content.ContextCompat
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Locale
import kotlin.math.abs

class MainActivity : AppCompatActivity() {

    companion object {
        const val ACTION_SWITCH_LEFT_ONLY = "com.lane.dualtest.ACTION_SWITCH_LEFT_ONLY"
        const val ACTION_LAUNCH_DUAL_PAIR = "com.lane.dualtest.ACTION_LAUNCH_DUAL_PAIR"
        const val ACTION_HYBRID_RIGHT_PANE = "com.lane.dualtest.ACTION_HYBRID_RIGHT_PANE"
        const val EXTRA_LEFT_PKG = "extra_left_pkg"
        const val EXTRA_RIGHT_PKG = "extra_right_pkg"
        private const val REQ_LOCATION = 1007
        private const val REQ_ASK_WAZE = 1008
    }

    private val mainHandler = Handler(Looper.getMainLooper())
    private lateinit var trafficHub: TrafficDataHub

    private var currentView = "home"
    private var settingsCat = "theme"
    private var selectedWheelBtn = "next"
    private var wheelLockedNote = ""
    private var musicSource = "session"

    private var installedApps: List<AppEntry> = emptyList()
    private var latestTraffic: TrafficSnapshot? = null
    private var latestWeather: WeatherSnapshot? = null
    private var latestTelemetry: BoxTelemetry? = null

    private var calYear = Calendar.getInstance().get(Calendar.YEAR)
    private var calMonth = Calendar.getInstance().get(Calendar.MONTH) + 1
    private var calSelectedDay = Calendar.getInstance().get(Calendar.DAY_OF_MONTH)

    private var homeWebInitialized = false
    private var dualWebInitialized = false
    private val splitFlow = SplitFlow(this)
    private var waitingAccessUntil = 0L
    private var resumedNow = false
    private var attemptedStartupWake = false

    private val checkAccess = object : Runnable {
        override fun run() {
            if (waitingAccessUntil == 0L || !resumedNow || isFinishing || isDestroyed) return
            if (android.os.SystemClock.uptimeMillis() >= waitingAccessUntil) {
                waitingAccessUntil = 0L
                DiagLog.log("WAZE", "Chưa có xác nhận API sau màn cấp quyền")
                Toast.makeText(this@MainActivity, "Waze Mod chưa xác nhận quyền chia sẻ", Toast.LENGTH_SHORT).show()
            } else if (hasWindowFocus() && !splitFlow.busy && trafficHub.waze.state == WazeLink.LIVE) {
                waitingAccessUntil = 0L
                if (!trafficHub.wakeWazeMod(this@MainActivity)) {
                    Toast.makeText(this@MainActivity, "Không mở được Waze Mod", Toast.LENGTH_SHORT).show()
                }
            } else mainHandler.postDelayed(this, 150L)
        }
    }
    private fun cancelAutoWake() {
        attemptedStartupWake = true
        waitingAccessUntil = 0L
        mainHandler.removeCallbacks(checkAccess)
        mainHandler.removeCallbacks(autoWakeCheck1)
        mainHandler.removeCallbacks(autoWakeCheck2)
    }

    // In-place live widget updaters (NEVER destroy/recreate views every second!)
    private var activeTrafficUpdater: ((TrafficSnapshot) -> Unit)? = null
    private var activeThermalUpdater: ((BoxTelemetry) -> Unit)? = null

    private var autoSaveLeftSec = 0
    private var autoSaveRunnable: Runnable? = null
    private var tvAutoSaveStatus: TextView? = null
    private var tvSwcSnifferRef: TextView? = null
    private var tvDiagLogRef: TextView? = null
    private var dragBadgeHideRunnable: Runnable? = null

    private val trafficListener: (TrafficSnapshot) -> Unit = { snap ->
        latestTraffic = snap
        if (currentView == "home") {
            activeTrafficUpdater?.invoke(snap)
        }
    }

    private val telemetryTicker = object : Runnable {
        override fun run() {
            val tel = SystemTelemetryReader.read(this@MainActivity)
            latestTelemetry = tel
            updateTopStatusBar()
            if (currentView == "home") {
                activeThermalUpdater?.invoke(tel)
            }
            mainHandler.postDelayed(this, 3000L)
        }
    }

    private val logListener: () -> Unit = {
        runOnUiThread { tvDiagLogRef?.text = DiagLog.getAllText() }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_main)

        trafficHub = TrafficDataHub.get(this)
        installedApps = LauncherPrefs.queryInstalledApps(this)
        ensureDefaultDualPair()

        setupStaticClicks()
        DiagLog.addListener(logListener)
        OverlayDockService.swcSniffListener = { keyCode, gesture, actionLabel ->
            runOnUiThread {
                tvSwcSnifferRef?.text = "Vừa nhận [$gesture] (Key=$keyCode) → $actionLabel"
            }
        }

        applyAllUi()
        refreshWeather(force = false)
        DiagLog.log("ROM", "EV Glass 3.9 trên ${Build.MANUFACTURER} ${Build.MODEL} (Android ${Build.VERSION.RELEASE})")
        handleDockCommandIntent(intent)
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        handleDockCommandIntent(intent)
    }

    private val autoWakeCheck1 = Runnable {
        if (!attemptedStartupWake && !splitFlow.busy && !isInMultiWindowMode && currentView == "home" && !isFinishing && hasWindowFocus()) {
            trafficHub.autoWakeWazeIfNeeded(this)
        }
    }
    private val autoWakeCheck2 = Runnable {
        if (!attemptedStartupWake && !splitFlow.busy && !isInMultiWindowMode && currentView == "home" && !isFinishing && hasWindowFocus()) {
            trafficHub.autoWakeWazeIfNeeded(this)
        }
    }

    override fun onResume() {
        super.onResume()
        resumedNow = true
        installedApps = LauncherPrefs.queryInstalledApps(this)
        trafficHub.addListener(trafficListener)
        if (trafficHub.onLauncherResumed()) switchView("home")
        if (waitingAccessUntil != 0L) mainHandler.postDelayed(checkAccess, 120L)
        mainHandler.removeCallbacks(telemetryTicker)
        mainHandler.post(telemetryTicker)
        applyAllUi()
        mainHandler.removeCallbacks(autoWakeCheck1)
        mainHandler.removeCallbacks(autoWakeCheck2)
        // Tự đánh thức Waze Mod y hệt V40 (kiểm tra ở 1.8s và 4.5s phòng lúc box mới khởi động chậm)
        mainHandler.postDelayed(autoWakeCheck1, 1800L)
        mainHandler.postDelayed(autoWakeCheck2, 4500L)
    }

    override fun onPause() {
        resumedNow = false
        mainHandler.removeCallbacks(checkAccess)
        mainHandler.removeCallbacks(autoWakeCheck1)
        mainHandler.removeCallbacks(autoWakeCheck2)
        trafficHub.removeListener(trafficListener)
        mainHandler.removeCallbacks(telemetryTicker)
        super.onPause()
    }

    override fun onConfigurationChanged(newConfig: Configuration) {
        super.onConfigurationChanged(newConfig)
        applyAllUi()
    }

    override fun onMultiWindowModeChanged(isInMultiWindowMode: Boolean, newConfig: Configuration) {
        super.onMultiWindowModeChanged(isInMultiWindowMode, newConfig)
        DiagLog.log("WM", "MultiWindow=$isInMultiWindowMode widthDp=${newConfig.screenWidthDp}")
        applyAllUi()
    }

    @Deprecated("Deprecated in Java")
    override fun onActivityResult(requestCode: Int, resultCode: Int, data: Intent?) {
        super.onActivityResult(requestCode, resultCode, data)
        if (requestCode == REQ_ASK_WAZE) {
            cancelAutoWake()
            DiagLog.log("WAZE", "Đóng màn cấp quyền ($resultCode), kiểm tra API")
            // Some providers return RESULT_CANCELED even after approval. Only trust LIVE.
            waitingAccessUntil = android.os.SystemClock.uptimeMillis() + 6000L
            trafficHub.retryWaze()
            if (resumedNow) mainHandler.postDelayed(checkAccess, 120L)
        }
    }

    override fun onKeyDown(keyCode: Int, event: KeyEvent?): Boolean {
        if (keyCode == KeyEvent.KEYCODE_MEDIA_NEXT || keyCode == KeyEvent.KEYCODE_MEDIA_PREVIOUS) {
            if (OverlayDockService.isShowing && LauncherPrefs.isSwcEnabled(this)) {
                OverlayDockService.simulateSwcKey(this, keyCode)
                return true
            }
        }
        return super.onKeyDown(keyCode, event)
    }

    override fun onRequestPermissionsResult(requestCode: Int, permissions: Array<out String>, grantResults: IntArray) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults)
        if (requestCode == REQ_LOCATION && grantResults.any { it == PackageManager.PERMISSION_GRANTED }) {
            trafficHub.startGpsIfAllowed()
            refreshWeather(force = true)
            Toast.makeText(this, "Đã cấp quyền GPS", Toast.LENGTH_SHORT).show()
        }
    }

    override fun onDestroy() {
        splitFlow.cancel()
        cancelAutoWake()
        autoSaveRunnable?.let { mainHandler.removeCallbacks(it) }
        dragBadgeHideRunnable?.let { mainHandler.removeCallbacks(it) }
        DiagLog.removeListener(logListener)
        OverlayDockService.swcSniffListener = null
        super.onDestroy()
    }

    private fun dp(v: Int): Int = (v * resources.displayMetrics.density).toInt()

    private fun clipRounded(view: View) {
        view.outlineProvider = ViewOutlineProvider.BACKGROUND
        view.clipToOutline = true
    }

    // =========================================================================
    // WAZE MOD PERMISSION FLOW — IDENTICAL TO VERIFIED V40 CODE
    // Uses startActivityForResult (NO FLAG_ACTIVITY_NEW_TASK) so Waze Mod's
    // getCallingPackage() receives our package name and shows the approval UI!
    // =========================================================================
    private fun askWazePermission() {
        val hosts = WazeLink.hosts(this)
        DiagLog.log("WAZE", "Tìm thấy ${hosts.size} bản Waze Mod: ${hosts.joinToString(", ")}")
        if (hosts.isEmpty()) {
            Toast.makeText(this, "Chưa cài Waze Mod V14+ hỗ trợ chia sẻ dữ liệu trên box", Toast.LENGTH_LONG).show()
            return
        }
        if (hosts.size == 1) {
            LauncherPrefs.setWazeHost(this, hosts[0])
            openWazeAccessActivity()
            return
        }
        val names = hosts.map { p ->
            when (p) {
                "com.waze" -> "Waze Mod ($p)"
                "com.chisadin.wazemod" -> "Waze Mod Dual ($p)"
                else -> p
            }
        }.toTypedArray()
        AlertDialog.Builder(this)
            .setTitle("Chọn bản Waze Mod cần cấp phép")
            .setItems(names) { _, which ->
                LauncherPrefs.setWazeHost(this, hosts[which])
                openWazeAccessActivity()
            }
            .setNegativeButton("Hủy", null)
            .show()
    }

    @Suppress("DEPRECATION")
    private fun openWazeAccessActivity() {
        val intent = WazeLink.accessIntent(this)
        if (intent == null) {
            Toast.makeText(this, "Không tìm thấy cổng cấp phép Waze Mod", Toast.LENGTH_SHORT).show()
            return
        }
        try {
            // CRITICAL: Do NOT add FLAG_ACTIVITY_NEW_TASK; Waze Mod requires getCallingPackage()!
            cancelAutoWake()
            if (LauncherPrefs.getTrafficSource(this) !in listOf(LauncherPrefs.SRC_AUTO, LauncherPrefs.SRC_WAZE)) {
                LauncherPrefs.setTrafficSource(this, LauncherPrefs.SRC_WAZE)
                trafficHub.syncSources()
            }
            startActivityForResult(intent, REQ_ASK_WAZE)
            DiagLog.log("WAZE", "Mở màn cấp phép Waze Mod (${intent.`package`}) qua startActivityForResult")
        } catch (e: Exception) {
            DiagLog.log("WAZE", "Lỗi mở cấp phép Waze Mod: ${e.message}")
            Toast.makeText(this, "Không mở được màn cấp phép Waze Mod: ${e.message}", Toast.LENGTH_LONG).show()
        }
    }

    private fun ensureDefaultDualPair() {
        val (l, r) = LauncherPrefs.getActivePair(this)
        if (l.isNotBlank() && r.isNotBlank() && l != r) return
        val mapApp = installedApps.firstOrNull {
            it.packageName.contains("vietmap", true) || it.packageName.contains("waze", true) || it.packageName.contains("maps", true)
        }?.packageName
        val mediaApp = installedApps.firstOrNull {
            it.packageName != mapApp && (it.packageName.contains("youtube", true) || it.packageName.contains("spotify", true))
        }?.packageName
        val fallback1 = mapApp ?: installedApps.firstOrNull { it.incompatibleReason == null }?.packageName.orEmpty()
        val fallback2 = mediaApp ?: installedApps.firstOrNull { it.packageName != fallback1 && it.incompatibleReason == null }?.packageName.orEmpty()
        LauncherPrefs.saveActivePair(this, fallback1, fallback2)
    }

    // =========================================================================
    // STATIC CLICKS & VIEW SWITCHING
    // =========================================================================
    private fun setupStaticClicks() {
        findViewById<View>(R.id.railPopupBackdrop).setOnClickListener { closeRailPopup() }

        findViewById<TextView>(R.id.btnTopSwapDual).setOnClickListener {
            if (currentView == "dual-native") {
                val (l, r) = LauncherPrefs.getActivePair(this)
                if (l.isNotBlank() && r.isNotBlank() && l != r) {
                    LauncherPrefs.saveActivePair(this, r, l)
                    renderDualNativePreview()
                    Toast.makeText(this, "⇄ Đã đảo 2 bên", Toast.LENGTH_SHORT).show()
                }
            } else if (currentView == "dual-web") {
                val wL = findViewById<WebView>(R.id.webDualLeft)
                val wR = findViewById<WebView>(R.id.webDualRight)
                val uL = wL.url ?: "https://m.youtube.com"
                val uR = wR.url ?: LauncherPrefs.getCustomMapUrl(this)
                wL.loadUrl(uR); wR.loadUrl(uL)
            }
        }

        findViewById<TextView>(R.id.btnTopHybridSwapApp).setOnClickListener { showBoxAppPicker("hybrid-right") }
        findViewById<TextView>(R.id.btnTopExitSplit).setOnClickListener { exitSplitBackToHome() }
        findViewById<TextView>(R.id.btnHomePickApp).setOnClickListener { showBoxAppPicker("home") }
        findViewById<TextView>(R.id.btnHomeReloadWeb).setOnClickListener {
            val wv = findViewById<WebView>(R.id.webHomeMain)
            if (wv.visibility == View.VISIBLE) wv.reload()
        }
        findViewById<TextView>(R.id.btnHomeLaunchRight).setOnClickListener {
            val id = LauncherPrefs.getHomeMainApp(this)
            if (!id.startsWith("web://")) launchWithWidgets(id)
        }
        findViewById<TextView>(R.id.btnHomeLaunchFull).setOnClickListener {
            val id = LauncherPrefs.getHomeMainApp(this)
            if (!id.startsWith("web://")) {
                cancelAutoWake()
                splitFlow.full(id)
            }
        }

        findViewById<TextView>(R.id.btnDualPickLeft).setOnClickListener { showBoxAppPicker("dual-left") }
        findViewById<TextView>(R.id.btnDualPickRight).setOnClickListener { showBoxAppPicker("dual-right") }
        findViewById<TextView>(R.id.btnLaunchDualNow).setOnClickListener {
            val (l, r) = LauncherPrefs.getActivePair(this)
            if (l.isBlank() || r.isBlank() || l == r) {
                Toast.makeText(this, "Hãy chọn 2 ứng dụng khác nhau cho Trái và Phải", Toast.LENGTH_SHORT).show()
            } else launchDualPairModeB(l, r)
        }
        findViewById<TextView>(R.id.btnDualOpenRightOnly).setOnClickListener {
            val (_, r) = LauncherPrefs.getActivePair(this)
            if (r.isNotBlank()) launchWithWidgets(r)
        }

        findViewById<TextView>(R.id.btnWeatherRefresh).setOnClickListener {
            refreshWeather(force = true)
            Toast.makeText(this, "Đang cập nhật thời tiết 7 ngày...", Toast.LENGTH_SHORT).show()
        }
        findViewById<TextView>(R.id.tvWeatherBigTemp).setOnClickListener {
            LauncherPrefs.setFahrenheit(this, !LauncherPrefs.isFahrenheit(this))
            renderWeatherPage()
        }

        findViewById<TextView>(R.id.btnCalPrev).setOnClickListener {
            calMonth--; if (calMonth < 1) { calMonth = 12; calYear-- }; calSelectedDay = 1; renderLunarPage()
        }
        findViewById<TextView>(R.id.btnCalNext).setOnClickListener {
            calMonth++; if (calMonth > 12) { calMonth = 1; calYear++ }; calSelectedDay = 1; renderLunarPage()
        }
        findViewById<TextView>(R.id.btnCalToday).setOnClickListener {
            val now = Calendar.getInstance()
            calYear = now.get(Calendar.YEAR); calMonth = now.get(Calendar.MONTH) + 1; calSelectedDay = now.get(Calendar.DAY_OF_MONTH)
            renderLunarPage()
        }

        findViewById<TextView>(R.id.btnSrcUsb).setOnClickListener { musicSource = "usb"; renderMusicPage() }
        findViewById<TextView>(R.id.btnSrcBt).setOnClickListener { musicSource = "bt"; renderMusicPage() }
        findViewById<TextView>(R.id.btnSrcSession).setOnClickListener { musicSource = "session"; renderMusicPage() }
        findViewById<TextView>(R.id.btnMusicPrev).setOnClickListener { sendSystemMediaKey(KeyEvent.KEYCODE_MEDIA_PREVIOUS) }
        findViewById<TextView>(R.id.btnMusicPlayPause).setOnClickListener { sendSystemMediaKey(KeyEvent.KEYCODE_MEDIA_PLAY_PAUSE) }
        findViewById<TextView>(R.id.btnMusicNext).setOnClickListener { sendSystemMediaKey(KeyEvent.KEYCODE_MEDIA_NEXT) }
        findViewById<TextView>(R.id.btnMusicVolDown).setOnClickListener { adjustVolume(false) }
        findViewById<TextView>(R.id.btnMusicVolUp).setOnClickListener { adjustVolume(true) }
        findViewById<TextView>(R.id.btnMusicOpenSourceApp).setOnClickListener {
            val mediaApp = installedApps.firstOrNull {
                it.packageName.contains("spotify", true) || it.packageName.contains("youtube", true) || it.packageName.contains("zing", true)
            }
            if (mediaApp != null) {
                packageManager.getLaunchIntentForPackage(mediaApp.packageName)?.let {
                    it.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK); runCatching { startActivity(it) }
                }
            } else Toast.makeText(this, "Không tìm thấy app nhạc trên box", Toast.LENGTH_SHORT).show()
        }

        findViewById<TextView>(R.id.catTheme).setOnClickListener { settingsCat = "theme"; renderSettingsPage() }
        findViewById<TextView>(R.id.catTraffic).setOnClickListener { settingsCat = "traffic"; renderSettingsPage() }
        findViewById<TextView>(R.id.catWheel).setOnClickListener { settingsCat = "wheel"; renderSettingsPage() }
        findViewById<TextView>(R.id.catHomeDock).setOnClickListener { settingsCat = "home-dock"; renderSettingsPage() }
        findViewById<TextView>(R.id.catQuickBall).setOnClickListener { settingsCat = "quickball"; renderSettingsPage() }
    }

    private fun switchView(viewId: String) {
        currentView = viewId
        closeRailPopup()
        findViewById<View>(R.id.viewHome).visibility = if (viewId == "home") View.VISIBLE else View.GONE
        findViewById<View>(R.id.viewDualNative).visibility = if (viewId == "dual-native") View.VISIBLE else View.GONE
        findViewById<View>(R.id.viewDualWeb).visibility = if (viewId == "dual-web") View.VISIBLE else View.GONE
        findViewById<View>(R.id.viewWeather).visibility = if (viewId == "weather") View.VISIBLE else View.GONE
        findViewById<View>(R.id.viewLunar).visibility = if (viewId == "lunar") View.VISIBLE else View.GONE
        findViewById<View>(R.id.viewMusic).visibility = if (viewId == "music") View.VISIBLE else View.GONE
        findViewById<View>(R.id.viewSettings).visibility = if (viewId == "settings") View.VISIBLE else View.GONE

        if (viewId == "dual-web") {
            if (OverlayDockService.isShowing) OverlayDockService.stop(this)
            if (!dualWebInitialized) { dualWebInitialized = true; setupDualWeb() }
        }
        applyAllUi()
    }

    private fun applyAllUi() {
        val t = VinFastThemeEngine.current(this)
        window.statusBarColor = t.bg
        window.navigationBarColor = t.bg
        findViewById<View>(R.id.rootFrame).setBackgroundColor(t.bg)

        renderPillMenubar(t)
        updateTopStatusBar()

        when (currentView) {
            "home" -> { renderHomeMainStage(t); rebuildHomeWidgets() }
            "dual-native" -> renderDualNativePreview()
            "dual-web" -> styleDualWebChrome(t)
            "weather" -> renderWeatherPage()
            "lunar" -> renderLunarPage()
            "music" -> renderMusicPage()
            "settings" -> renderSettingsPage()
        }
    }

    private fun isCompactPane(): Boolean = isInMultiWindowMode || resources.configuration.screenWidthDp < 520

    private fun updateTopStatusBar() {
        val t = VinFastThemeEngine.current(this)
        val d = resources.displayMetrics.density
        val compact = isCompactPane()

        val modeTitle = when {
            isInMultiWindowMode && currentView == "home" -> "• Hybrid"
            currentView == "dual-native" -> "• Dual Native"
            currentView == "dual-web" -> "• Dual Web"
            currentView == "weather" -> "• Thời tiết"
            currentView == "lunar" -> "• Lịch Âm"
            currentView == "music" -> "• Nhạc"
            currentView == "settings" -> "• Cài đặt"
            else -> "• Home"
        }
        findViewById<TextView>(R.id.tvActiveModePill).apply {
            text = modeTitle
            background = VinFastThemeEngine.rounded(d, t.glassCard, 14, t.accent, 1)
            setTextColor(t.textPrimary)
        }
        findViewById<TextView>(R.id.btnTopSwapDual).apply {
            visibility = if (currentView == "dual-native" || currentView == "dual-web") View.VISIBLE else View.GONE
            background = VinFastThemeEngine.rounded(d, t.accent, 14)
            setTextColor(t.onAccent)
        }
        findViewById<TextView>(R.id.btnTopHybridSwapApp).apply {
            visibility = if (isInMultiWindowMode && currentView == "home") View.VISIBLE else View.GONE
            background = VinFastThemeEngine.rounded(d, t.accent, 14)
            setTextColor(t.onAccent)
        }
        findViewById<TextView>(R.id.btnTopExitSplit).apply {
            visibility = if (isInMultiWindowMode) View.VISIBLE else View.GONE
            background = VinFastThemeEngine.rounded(d, t.glassAlt, 14, t.border, 1)
            setTextColor(t.textPrimary)
        }

        val tel = latestTelemetry ?: SystemTelemetryReader.read(this)
        val tempStr = if (tel.primaryTempC > 0f) "%.1f°C".format(tel.primaryTempC) else "--°C"
        val ramStr = "${"%.1f".format(tel.freeRamMb / 1024f)}/${(tel.totalRamMb / 1024f).toInt()}G"
        findViewById<TextView>(R.id.tvTopTelemetryPill).apply {
            visibility = if (compact) View.GONE else View.VISIBLE
            text = "CPU $tempStr · RAM $ramStr"
            background = VinFastThemeEngine.rounded(d, t.glassCard, 14, t.border, 1)
            setTextColor(t.textSecondary)
        }
        val now = Calendar.getInstance()
        val dateStr = SimpleDateFormat("EEE, dd/MM", Locale("vi", "VN")).format(now.time).replaceFirstChar { it.uppercase() }
        val timeStr = SimpleDateFormat("HH:mm", Locale.US).format(now.time)
        findViewById<TextView>(R.id.tvTopDatePill).apply {
            visibility = if (compact) View.GONE else View.VISIBLE
            text = dateStr; background = VinFastThemeEngine.rounded(d, t.glassCard, 14, t.border, 1); setTextColor(t.textPrimary)
        }
        findViewById<TextView>(R.id.tvTopClockPill).apply {
            text = timeStr; background = VinFastThemeEngine.rounded(d, t.glassCard, 14, t.border, 1); setTextColor(t.accent)
        }
    }

    // =========================================================================
    // CRISP VECTOR LEFT VERTICAL PILL MENUBAR (NO EMOJIS!)
    // =========================================================================
    private fun renderPillMenubar(t: VinFastTheme) {
        val compact = isCompactPane()
        val railWrap = findViewById<View>(R.id.menuRailWrap)
        railWrap.layoutParams = (railWrap.layoutParams as LinearLayout.LayoutParams).apply {
            width = if (compact) dp(54) else dp(66)
        }
        val box = findViewById<LinearLayout>(R.id.pillMenuContainer)
        val d = resources.displayMetrics.density
        box.background = VinFastThemeEngine.rounded(d, t.topBar, if (compact) 22 else 26, t.border, 1)
        box.removeAllViews()

        fun addVectorBtn(iconRes: Int, active: Boolean, small: Boolean = false, onClick: () -> Unit) {
            val sz = when {
                compact && small -> dp(30)
                compact -> dp(36)
                small -> dp(36)
                else -> dp(44)
            }
            val pad = if (compact) dp(8) else if (small) dp(9) else dp(11)
            val btn = ImageView(this).apply {
                setImageResource(iconRes)
                setColorFilter(if (active) t.onAccent else t.textPrimary)
                setPadding(pad, pad, pad, pad)
                scaleType = ImageView.ScaleType.FIT_CENTER
                background = VinFastThemeEngine.circle(d, if (active) t.accent else t.glassAlt, if (active) t.accent else t.border, 1)
                layoutParams = LinearLayout.LayoutParams(sz, sz).apply { bottomMargin = dp(7) }
                setOnClickListener { onClick() }
            }
            box.addView(btn)
        }

        addVectorBtn(R.drawable.ic_nav_home, currentView == "home") { switchView("home") }
        addVectorBtn(R.drawable.ic_nav_dual, currentView == "dual-native" || currentView == "dual-web") { openModesPopup() }

        if (LauncherPrefs.isDockItemVisible(this, "weather", true)) {
            addVectorBtn(R.drawable.ic_nav_weather, currentView == "weather") { switchView("weather") }
        }
        if (LauncherPrefs.isDockItemVisible(this, "lunar", true)) {
            addVectorBtn(R.drawable.ic_nav_lunar, currentView == "lunar") { switchView("lunar") }
        }
        if (LauncherPrefs.isDockItemVisible(this, "music", true)) {
            addVectorBtn(R.drawable.ic_nav_music, currentView == "music") { switchView("music") }
        }
        if (LauncherPrefs.isDockItemVisible(this, "quickmap", false)) {
            addVectorBtn(R.drawable.ic_nav_map, false) {
                LauncherPrefs.setHomeMainApp(this, LauncherPrefs.WEB_MAP)
                switchView("home")
            }
        }

        addVectorBtn(R.drawable.ic_nav_settings, currentView == "settings") { switchView("settings") }
        addVectorBtn(R.drawable.ic_nav_plus, false, small = true) { openDockCustomizePopup() }
    }

    private fun openModesPopup() {
        val t = VinFastThemeEngine.current(this)
        val d = resources.displayMetrics.density
        val card = findViewById<LinearLayout>(R.id.railPopupCard)
        card.background = VinFastThemeEngine.rounded(d, t.topBar, 18, t.accent, 1)
        card.removeAllViews()

        card.addView(TextView(this).apply {
            text = "CHẾ ĐỘ ĐA NHIỆM"; textSize = 11f; setTypeface(null, Typeface.BOLD); setTextColor(t.accent)
            layoutParams = LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply { bottomMargin = dp(8) }
        })
        fun addModeRow(title: String, sub: String, viewId: String) {
            val active = currentView == viewId
            val row = LinearLayout(this).apply {
                orientation = LinearLayout.VERTICAL
                background = VinFastThemeEngine.rounded(d, if (active) t.accent else t.glassAlt, 12, t.border, 1)
                setPadding(dp(12), dp(9), dp(12), dp(9))
                layoutParams = LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply { bottomMargin = dp(7) }
                setOnClickListener { switchView(viewId) }
            }
            row.addView(TextView(this).apply { text = title; textSize = 12.5f; setTypeface(null, Typeface.BOLD); setTextColor(if (active) t.onAccent else t.textPrimary) })
            row.addView(TextView(this).apply { text = sub; textSize = 10.5f; setTextColor(if (active) t.onAccent else t.textSecondary) })
            card.addView(row)
        }
        addModeRow("Home (1 Màn + 2 Widget)", "Màn chính 60% + 2 Widget phải", "home")
        addModeRow("Dual Native (Chia đôi App)", "Mở 2 app song song + Phím nổi", "dual-native")
        addModeRow("Dual Web (Kéo 60fps)", "2 WebView kéo tùy biến 25%–75%", "dual-web")
        findViewById<View>(R.id.railPopupBackdrop).visibility = View.VISIBLE
    }

    private fun openDockCustomizePopup() {
        val t = VinFastThemeEngine.current(this)
        val d = resources.displayMetrics.density
        val card = findViewById<LinearLayout>(R.id.railPopupCard)
        card.background = VinFastThemeEngine.rounded(d, t.topBar, 18, t.accent, 1)
        card.removeAllViews()

        card.addView(TextView(this).apply {
            text = "TÙY CHỈNH THANH MENU"; textSize = 11f; setTypeface(null, Typeface.BOLD); setTextColor(t.accent)
            layoutParams = LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply { bottomMargin = dp(8) }
        })
        val items = listOf(
            Triple("weather", "Thời tiết 7 ngày", true),
            Triple("lunar", "Lịch Âm Vạn Niên", true),
            Triple("music", "Trình phát nhạc", true),
            Triple("quickmap", "Bản đồ nhanh", false)
        )
        for ((key, label, def) in items) {
            val on = LauncherPrefs.isDockItemVisible(this, key, def)
            val row = LinearLayout(this).apply {
                orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL
                background = VinFastThemeEngine.rounded(d, t.glassAlt, 10, if (on) t.accent else t.border, 1)
                setPadding(dp(10), dp(9), dp(10), dp(9))
                layoutParams = LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply { bottomMargin = dp(6) }
                setOnClickListener {
                    LauncherPrefs.setDockItemVisible(this@MainActivity, key, !on)
                    renderPillMenubar(VinFastThemeEngine.current(this@MainActivity))
                    openDockCustomizePopup()
                }
            }
            row.addView(TextView(this).apply { text = label; textSize = 12f; setTypeface(null, Typeface.BOLD); setTextColor(t.textPrimary); layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f) })
            row.addView(TextView(this).apply { text = if (on) "✓ Bật" else "Ẩn"; textSize = 11f; setTypeface(null, Typeface.BOLD); setTextColor(if (on) t.accent else t.textSecondary) })
            card.addView(row)
        }
        findViewById<View>(R.id.railPopupBackdrop).visibility = View.VISIBLE
    }

    private fun closeRailPopup() {
        findViewById<View>(R.id.railPopupBackdrop).visibility = View.GONE
    }

    // =========================================================================
    // HOME MAIN STAGE (CLIPPED ROUNDED + SLIM TOP BAR, ZERO OVERLAP!)
    // =========================================================================
    private fun renderHomeMainStage(t: VinFastTheme) {
        val d = resources.displayMetrics.density
        val stageCard = findViewById<View>(R.id.homeMainStageCard)
        val widgetsCol = findViewById<View>(R.id.homeRightWidgetsCol)

        // CRITICAL FIX: Khi đang ở Split-Screen (App Native mở kế bên), tự ẩn khung trái
        // để 2 ô Widget bung 100% khung của EVLauncher, không bao giờ bị bóp hay văng frame!
        if (isInMultiWindowMode) {
            stageCard.visibility = View.GONE
            widgetsCol.layoutParams = (widgetsCol.layoutParams as LinearLayout.LayoutParams).apply {
                weight = 100f
            }
            return
        }

        stageCard.visibility = View.VISIBLE
        stageCard.layoutParams = (stageCard.layoutParams as LinearLayout.LayoutParams).apply {
            weight = 60f
        }
        widgetsCol.layoutParams = (widgetsCol.layoutParams as LinearLayout.LayoutParams).apply {
            weight = 40f
        }
        stageCard.background = VinFastThemeEngine.rounded(d, t.glassCard, 18, t.border, 1)
        clipRounded(stageCard)

        findViewById<View>(R.id.homeStageHeaderBar).setBackgroundColor(t.topBar)
        val mainId = LauncherPrefs.getHomeMainApp(this)
        val webView = findViewById<WebView>(R.id.webHomeMain)
        val nativeBox = findViewById<View>(R.id.nativeHomePlaceholder)
        val btnReload = findViewById<TextView>(R.id.btnHomeReloadWeb)

        findViewById<TextView>(R.id.btnHomePickApp).apply {
            background = VinFastThemeEngine.rounded(d, t.accent, 10); setTextColor(t.onAccent)
        }
        btnReload.apply {
            background = VinFastThemeEngine.rounded(d, t.glassAlt, 8, t.border, 1); setTextColor(t.textPrimary)
        }

        if (mainId.startsWith("web://")) {
            webView.visibility = View.VISIBLE
            nativeBox.visibility = View.GONE
            btnReload.visibility = View.VISIBLE
            val targetUrl = when (mainId) {
                LauncherPrefs.WEB_YT -> "https://m.youtube.com"
                LauncherPrefs.WEB_GMAPS -> LauncherPrefs.DEFAULT_MAP_URL
                else -> LauncherPrefs.getCustomMapUrl(this)
            }
            val label = LauncherPrefs.builtInWebApps().firstOrNull { it.packageName == mainId }?.label ?: "Bản đồ Web"
            findViewById<TextView>(R.id.tvHomeStageTypeTag).apply {
                text = "WEB"; background = VinFastThemeEngine.rounded(d, 0x3338BDF8, 6, 0xFF38BDF8.toInt(), 1); setTextColor(0xFF38BDF8.toInt())
            }
            findViewById<TextView>(R.id.tvHomeStageBadge).apply { text = label; setTextColor(t.textPrimary) }

            if (!homeWebInitialized) {
                homeWebInitialized = true
                configureSafeWebView(webView, targetUrl, initialScalePct = if (mainId == LauncherPrefs.WEB_YT) 0 else 72)
            } else if (webView.tag != targetUrl) {
                webView.tag = targetUrl
                webView.loadUrl(targetUrl)
            }
        } else {
            webView.visibility = View.GONE
            nativeBox.visibility = View.VISIBLE
            btnReload.visibility = View.GONE
            val entry = installedApps.firstOrNull { it.packageName == mainId }
            val name = entry?.label ?: mainId
            findViewById<TextView>(R.id.tvHomeStageTypeTag).apply {
                text = "NATIVE"; background = VinFastThemeEngine.rounded(d, 0x3310B981, 6, 0xFF10B981.toInt(), 1); setTextColor(0xFF34D399.toInt())
            }
            findViewById<TextView>(R.id.tvHomeStageBadge).apply { text = name; setTextColor(t.textPrimary) }
            findViewById<TextView>(R.id.tvHomeMainAppName).apply { text = name; setTextColor(t.textPrimary) }
            findViewById<TextView>(R.id.tvHomeMainAppPkg).apply { text = mainId; setTextColor(t.textSecondary) }
            val iv = findViewById<ImageView>(R.id.ivHomeMainAppIcon)
            val icon = entry?.loadIcon(this)
            if (icon != null) iv.setImageDrawable(icon) else iv.setImageResource(R.drawable.ic_lane_logo)
            iv.contentDescription = "Mở $name cạnh widget"
            iv.setOnClickListener { launchWithWidgets(mainId) }
            findViewById<TextView>(R.id.tvHomeMainAppName).setOnClickListener { launchWithWidgets(mainId) }
            findViewById<TextView>(R.id.btnHomeLaunchRight).apply {
                background = VinFastThemeEngine.rounded(d, t.accent, 10); setTextColor(t.onAccent)
            }
            findViewById<TextView>(R.id.btnHomeLaunchFull).apply {
                background = VinFastThemeEngine.rounded(d, t.glassAlt, 10, t.border, 1); setTextColor(t.textPrimary)
            }
        }
    }

    // =========================================================================
    // HOME RIGHT 2 WIDGETS (IN-PLACE LIVE UPDATES — ZERO 1s FLICKER/DROPPED TAPS!)
    // =========================================================================
    private fun rebuildHomeWidgets() {
        activeTrafficUpdater = null
        activeThermalUpdater = null

        val topSlot = findViewById<FrameLayout>(R.id.homeWidgetTopSlot)
        val botSlot = findViewById<FrameLayout>(R.id.homeWidgetBottomSlot)
        topSlot.removeAllViews()
        botSlot.removeAllViews()

        topSlot.addView(buildWidgetView(LauncherPrefs.getHomeWidgetTop(this), isTop = true))
        botSlot.addView(buildWidgetView(LauncherPrefs.getHomeWidgetBottom(this), isTop = false))
    }

    private fun buildWidgetView(type: String, isTop: Boolean): View {
        return when (type) {
            LauncherPrefs.WIDGET_TRAFFIC -> buildTrafficAlertWidget(isTop)
            LauncherPrefs.WIDGET_LUNAR -> buildLunarBlockWidget(isTop)
            LauncherPrefs.WIDGET_WEATHER -> buildQuickWeatherWidget(isTop)
            LauncherPrefs.WIDGET_MUSIC -> buildQuickMusicWidget(isTop)
            else -> buildThermalWidget(isTop)
        }
    }

    private fun makeSwapBtn(t: VinFastTheme, isTop: Boolean, darkBg: Boolean = false): TextView {
        val d = resources.displayMetrics.density
        return TextView(this).apply {
            text = "⇄"; textSize = 12f; setTypeface(null, Typeface.BOLD); gravity = Gravity.CENTER
            setTextColor(if (darkBg) Color.WHITE else t.textPrimary)
            background = VinFastThemeEngine.rounded(d, if (darkBg) 0x44000000 else t.glassAlt, 8, if (darkBg) 0x66FFFFFF else t.border, 1)
            layoutParams = LinearLayout.LayoutParams(dp(26), dp(26))
            setOnClickListener {
                LauncherPrefs.cycleWidget(this@MainActivity, isTop)
                rebuildHomeWidgets()
            }
        }
    }

    /** Balanced, In-Place Traffic Alert Widget (Waze Mod / GOFA / GPS) */
    private fun buildTrafficAlertWidget(isTop: Boolean): View {
        val t = VinFastThemeEngine.current(this)
        val d = resources.displayMetrics.density
        val styleOpt = LauncherPrefs.getTrafficStyle(this)

        val card = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            background = VinFastThemeEngine.rounded(d, t.glassCard, 18, t.border, 1)
            setPadding(dp(12), dp(10), dp(12), dp(10))
            layoutParams = FrameLayout.LayoutParams(FrameLayout.LayoutParams.MATCH_PARENT, FrameLayout.LayoutParams.MATCH_PARENT)
        }
        clipRounded(card)

        // Header
        val hdr = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL }
        val tvSrcBadge = TextView(this).apply {
            textSize = 10.5f; setTypeface(null, Typeface.BOLD)
            setPadding(dp(9), dp(3), dp(9), dp(3))
        }
        hdr.addView(tvSrcBadge)
        hdr.addView(View(this).apply { layoutParams = LinearLayout.LayoutParams(0, 1, 1f) })
        hdr.addView(makeSwapBtn(t, isTop))
        card.addView(hdr)

        // Center balanced row
        val center = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL
            layoutParams = LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, 0, 1f)
        }

        // Left: SpeedDial OR Big HUD Speed
        val dialSz = if (isCompactPane()) dp(68) else dp(82)
        val dialView = SpeedDialView(this).apply {
            setColors(t.textPrimary, t.accent)
            layoutParams = LinearLayout.LayoutParams(dialSz, dialSz)
            visibility = if (styleOpt == LauncherPrefs.TRAFFIC_OPT3_HUD) View.GONE else View.VISIBLE
        }
        val tvHudSpeed = TextView(this).apply {
            textSize = 46f; setTypeface(null, Typeface.BOLD); setTextColor(t.textPrimary)
            visibility = if (styleOpt == LauncherPrefs.TRAFFIC_OPT3_HUD) View.VISIBLE else View.GONE
            layoutParams = LinearLayout.LayoutParams(LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT)
        }
        center.addView(dialView)
        center.addView(tvHudSpeed)

        // Right balanced info/sign container (fills empty space cleanly!)
        val rightCol = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.MATCH_PARENT, 1f).apply { marginStart = dp(10) }
        }

        val tvLimitCircle = TextView(this).apply {
            textSize = 23f; setTypeface(null, Typeface.BOLD); setTextColor(0xFF0F172A.toInt()); gravity = Gravity.CENTER
            background = VinFastThemeEngine.circle(d, Color.WHITE, 0xFFEF4444.toInt(), 5)
            layoutParams = LinearLayout.LayoutParams(dp(60), dp(60))
            visibility = View.GONE
        }
        val signIcon = SignIconView(this).apply {
            layoutParams = LinearLayout.LayoutParams(dp(52), dp(52)).apply { marginStart = dp(8) }
            visibility = View.GONE
        }
        val turnIcon = TurnIconView(this).apply {
            layoutParams = LinearLayout.LayoutParams(dp(46), dp(46)).apply { marginStart = dp(8) }
            visibility = View.GONE
        }

        // Prominent CTA button on the right when waiting for permission / wake / GPS fallback
        val btnRightCta = TextView(this).apply {
            textSize = 11.5f; setTypeface(null, Typeface.BOLD); gravity = Gravity.CENTER
            setPadding(dp(12), dp(9), dp(12), dp(9))
            layoutParams = LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT)
            visibility = View.GONE
        }
        rightCol.addView(tvLimitCircle)
        rightCol.addView(signIcon)
        rightCol.addView(turnIcon)
        rightCol.addView(btnRightCta)
        center.addView(rightCol)
        card.addView(center)

        // Optional Lane Guidance strip (Option 2)
        val laneStrip = TurnIconView(this).apply {
            layoutParams = LinearLayout.LayoutParams(LinearLayout.LayoutParams.WRAP_CONTENT, dp(30)).apply { bottomMargin = dp(4) }
            visibility = View.GONE
        }
        card.addView(laneStrip)

        // Bottom status / alert strip
        val tvBottomStrip = TextView(this).apply {
            textSize = 11f; setTypeface(null, Typeface.BOLD); maxLines = 1; ellipsize = TextUtils.TruncateAt.END
            setPadding(dp(10), dp(6), dp(10), dp(6))
        }
        card.addView(tvBottomStrip)

        // In-place update closure — safe to run every 1000ms without breaking click listeners!
        fun bind(snap: TrafficSnapshot) {
            val isRedAlert = snap.overspeed || (snap.topSign?.type == 3)
            card.background = VinFastThemeEngine.rounded(
                d, if (snap.overspeed) 0x44EF4444 else t.glassCard, 18,
                if (isRedAlert) t.danger else t.border, if (isRedAlert) 2 else 1
            )

            val badgeColor = when (snap.sourceLabel) {
                "Waze" -> 0xFF38BDF8.toInt()
                "GOFA" -> 0xFF34D399.toInt()
                else -> t.textSecondary
            }
            tvSrcBadge.text = "● ${snap.sourceLabel}"
            tvSrcBadge.setTextColor(badgeColor)
            tvSrcBadge.background = VinFastThemeEngine.rounded(d, t.glassAlt, 10, badgeColor, 1)

            dialView.show(snap.speedKmh, snap.speedLimit, snap.overspeed)
            tvHudSpeed.text = if (snap.speedKmh < 0) "--" else "${snap.speedKmh}"
            tvHudSpeed.setTextColor(if (snap.overspeed) t.danger else t.textPrimary)

            if (snap.speedLimit > 0) {
                tvLimitCircle.text = "${snap.speedLimit}"
                tvLimitCircle.visibility = View.VISIBLE
                btnRightCta.visibility = View.GONE
            } else {
                tvLimitCircle.visibility = View.GONE
            }

            if (snap.topSign != null) {
                signIcon.show(snap.topSign.type, snap.topSign.value)
                signIcon.visibility = View.VISIBLE
                turnIcon.visibility = View.GONE
                btnRightCta.visibility = View.GONE
            } else if (styleOpt == LauncherPrefs.TRAFFIC_OPT2_NAV && snap.route != null) {
                turnIcon.showTurn(snap.route.turn, snap.route.exit)
                turnIcon.visibility = View.VISIBLE
                signIcon.visibility = View.GONE
                btnRightCta.visibility = View.GONE
            } else {
                signIcon.visibility = View.GONE
                turnIcon.visibility = View.GONE
            }

            // Fill right side cleanly with actionable button if no limit/sign is showing yet
            if (tvLimitCircle.visibility == View.GONE && signIcon.visibility == View.GONE && turnIcon.visibility == View.GONE) {
                btnRightCta.visibility = View.VISIBLE
                when {
                    snap.needsWazeAccess -> {
                        btnRightCta.text = "Cấp phép Waze Mod"
                        btnRightCta.background = VinFastThemeEngine.rounded(d, t.accent, 12)
                        btnRightCta.setTextColor(t.onAccent)
                        btnRightCta.setOnClickListener { askWazePermission() }
                    }
                    snap.canWakeWaze -> {
                        btnRightCta.text = "Đánh thức Waze"
                        btnRightCta.background = VinFastThemeEngine.rounded(d, t.accent, 12)
                        btnRightCta.setTextColor(t.onAccent)
                        btnRightCta.setOnClickListener { trafficHub.wakeWazeMod(this@MainActivity) }
                    }
                    !snap.hasAnyTrafficApp -> {
                        btnRightCta.text = "GPS Thuần\nCài đặt nguồn ›"
                        btnRightCta.background = VinFastThemeEngine.rounded(d, t.glassAlt, 12, t.border, 1)
                        btnRightCta.setTextColor(t.textSecondary)
                        btnRightCta.setOnClickListener { settingsCat = "traffic"; switchView("settings") }
                    }
                    else -> {
                        btnRightCta.text = "Đường thông\nthoáng"
                        btnRightCta.background = VinFastThemeEngine.rounded(d, t.glassAlt, 12, t.border, 1)
                        btnRightCta.setTextColor(t.success)
                        btnRightCta.setOnClickListener { settingsCat = "traffic"; switchView("settings") }
                    }
                }
            }

            if (styleOpt == LauncherPrefs.TRAFFIC_OPT2_NAV && snap.route != null && snap.route.lanes.isNotEmpty()) {
                laneStrip.showLanes(snap.route.lanes)
                laneStrip.visibility = View.VISIBLE
            } else {
                laneStrip.visibility = View.GONE
            }

            val stripText = when {
                snap.overspeed && snap.speedLimit > 0 -> "⚠ VƯỢT TỐC ĐỘ +${snap.speedKmh - snap.speedLimit} km/h"
                else -> snap.statusHint
            }
            tvBottomStrip.text = stripText
            tvBottomStrip.setTextColor(if (isRedAlert) Color.WHITE else t.textSecondary)
            tvBottomStrip.background = VinFastThemeEngine.rounded(d, if (isRedAlert) t.danger else t.glassAlt, 10)
            tvBottomStrip.setOnClickListener {
                when {
                    snap.needsWazeAccess -> askWazePermission()
                    snap.canWakeWaze -> trafficHub.wakeWazeMod(this@MainActivity)
                    else -> { settingsCat = "traffic"; switchView("settings") }
                }
            }
        }

        bind(latestTraffic ?: trafficHub.snapshot())
        activeTrafficUpdater = { bind(it) }
        return card
    }

    /** Tờ Lịch Âm (Lịch Block) — Clipped Smooth Rounded Corners + Pin Holes */
    private fun buildLunarBlockWidget(isTop: Boolean): View {
        val t = VinFastThemeEngine.current(this)
        val d = resources.displayMetrics.density
        val now = Calendar.getInstance()
        val lunar = LunarCalendarUtil.convertSolarToLunar(now.get(Calendar.DAY_OF_MONTH), now.get(Calendar.MONTH) + 1, now.get(Calendar.YEAR))
        val weekday = SimpleDateFormat("EEEE", Locale("vi", "VN")).format(now.time).uppercase()
        val toMung1 = LunarCalendarUtil.daysUntilNextNewMoon(now)

        val card = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            background = VinFastThemeEngine.rounded(d, t.glassCard, 18, t.border, 1)
            layoutParams = FrameLayout.LayoutParams(FrameLayout.LayoutParams.MATCH_PARENT, FrameLayout.LayoutParams.MATCH_PARENT)
            setOnClickListener { switchView("lunar") }
        }
        clipRounded(card) // Fixes the sharp square red corners sticking out!

        // Red Tear-Off Header with 2 Pin Rings
        val topFrame = FrameLayout(this).apply { setBackgroundColor(0xFFC62828.toInt()) }
        val topRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL
            setPadding(dp(12), dp(6), dp(8), dp(6))
        }
        topRow.addView(TextView(this).apply {
            text = "THÁNG ${now.get(Calendar.MONTH) + 1} · ${now.get(Calendar.YEAR)}"
            textSize = 10f; setTypeface(null, Typeface.BOLD); setTextColor(Color.WHITE)
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
        })
        topRow.addView(TextView(this).apply {
            text = weekday; textSize = 10f; setTypeface(null, Typeface.BOLD); setTextColor(Color.WHITE)
            layoutParams = LinearLayout.LayoutParams(LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply { marginEnd = dp(6) }
        })
        topRow.addView(makeSwapBtn(t, isTop, darkBg = true))
        topFrame.addView(topRow)

        val pinRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER
            layoutParams = FrameLayout.LayoutParams(FrameLayout.LayoutParams.WRAP_CONTENT, FrameLayout.LayoutParams.WRAP_CONTENT, Gravity.CENTER)
        }
        repeat(2) { idx ->
            pinRow.addView(View(this).apply {
                background = VinFastThemeEngine.circle(d, 0x990F172A.toInt(), 0xCCFFFFFF.toInt(), 1)
                layoutParams = LinearLayout.LayoutParams(dp(7), dp(7)).apply { if (idx == 0) marginEnd = dp(18) }
            })
        }
        topFrame.addView(pinRow)
        card.addView(topFrame)

        // Body
        val body = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(13), dp(6), dp(13), dp(8))
            layoutParams = LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, 0, 1f)
        }
        val mainRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL
            layoutParams = LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, 0, 1f)
        }
        mainRow.addView(TextView(this).apply {
            text = "${now.get(Calendar.DAY_OF_MONTH)}"
            textSize = 44f; setTypeface(null, Typeface.BOLD); setTextColor(t.textPrimary)
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
        })
        val lunarBox = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL; gravity = Gravity.END
            background = VinFastThemeEngine.rounded(d, t.glassAlt, 12, t.accent, 1)
            setPadding(dp(11), dp(6), dp(11), dp(6))
        }
        lunarBox.addView(TextView(this).apply { text = lunar.fullLabel(); textSize = 14.5f; setTypeface(null, Typeface.BOLD); setTextColor(t.accent) })
        lunarBox.addView(TextView(this).apply { text = "Năm ${lunar.yearCanChi}"; textSize = 10.5f; setTypeface(null, Typeface.BOLD); setTextColor(t.textPrimary) })
        lunarBox.addView(TextView(this).apply { text = "Ngày ${lunar.dayCanChi}"; textSize = 10f; setTextColor(t.textSecondary) })
        mainRow.addView(lunarBox)
        body.addView(mainRow)

        val footer = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL }
        footer.addView(TextView(this).apply {
            text = "✦ Giờ tốt: ${lunar.hoangDaoHours}"
            textSize = 10f; setTextColor(t.textSecondary); maxLines = 1; ellipsize = TextUtils.TruncateAt.END
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f).apply { marginEnd = dp(6) }
        })
        footer.addView(TextView(this).apply {
            text = "Mùng 1: ${toMung1}n"; textSize = 10f; setTypeface(null, Typeface.BOLD); setTextColor(t.accent)
        })
        body.addView(footer)
        card.addView(body)
        return card
    }

    private fun buildQuickWeatherWidget(isTop: Boolean): View {
        val t = VinFastThemeEngine.current(this)
        val d = resources.displayMetrics.density
        val snap = latestWeather ?: WeatherRepository.cached
        val useF = LauncherPrefs.isFahrenheit(this)

        val card = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            background = VinFastThemeEngine.rounded(d, t.glassCard, 18, t.border, 1)
            setPadding(dp(12), dp(10), dp(12), dp(10))
            layoutParams = FrameLayout.LayoutParams(FrameLayout.LayoutParams.MATCH_PARENT, FrameLayout.LayoutParams.MATCH_PARENT)
            setOnClickListener { switchView("weather") }
        }
        val hdr = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL }
        hdr.addView(TextView(this).apply { text = "THỜI TIẾT NHANH"; textSize = 10.5f; setTypeface(null, Typeface.BOLD); setTextColor(t.accent); layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f) })
        hdr.addView(makeSwapBtn(t, isTop))
        card.addView(hdr)

        val mid = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL; layoutParams = LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, 0, 1f) }
        mid.addView(TextView(this).apply {
            text = if (snap != null) WeatherRepository.formatTemp(snap.currentTempC, useF) else "29°C"
            textSize = 36f; setTypeface(null, Typeface.BOLD); setTextColor(t.textPrimary)
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
        })
        mid.addView(TextView(this).apply { text = snap?.currentIcon ?: "⛅"; textSize = 32f })
        card.addView(mid)
        card.addView(TextView(this).apply {
            text = if (snap != null) "${snap.currentDesc} · Độ ẩm ${snap.humidity}% · 7 ngày ›" else "TP.HCM · Đang cập nhật..."
            textSize = 10.5f; setTextColor(t.textSecondary); maxLines = 1; ellipsize = TextUtils.TruncateAt.END
        })
        return card
    }

    private fun buildQuickMusicWidget(isTop: Boolean): View {
        val t = VinFastThemeEngine.current(this)
        val d = resources.displayMetrics.density
        val card = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            background = VinFastThemeEngine.rounded(d, t.glassCard, 18, t.border, 1)
            setPadding(dp(12), dp(10), dp(12), dp(10))
            layoutParams = FrameLayout.LayoutParams(FrameLayout.LayoutParams.MATCH_PARENT, FrameLayout.LayoutParams.MATCH_PARENT)
        }
        val hdr = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL }
        hdr.addView(TextView(this).apply {
            text = "♫ NHẠC (MEDIASESSION)"; textSize = 10.5f; setTypeface(null, Typeface.BOLD); setTextColor(t.accent)
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
            setOnClickListener { switchView("music") }
        })
        hdr.addView(makeSwapBtn(t, isTop))
        card.addView(hdr)

        val ctlRow = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER; layoutParams = LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, 0, 1f) }
        fun addCtl(icon: String, primary: Boolean, key: Int) {
            val sz = if (primary) dp(44) else dp(36)
            ctlRow.addView(TextView(this).apply {
                text = icon; textSize = if (primary) 18f else 15f; gravity = Gravity.CENTER
                setTextColor(if (primary) t.onAccent else t.textPrimary)
                background = VinFastThemeEngine.circle(d, if (primary) t.accent else t.glassAlt, t.border, 1)
                layoutParams = LinearLayout.LayoutParams(sz, sz).apply { marginStart = dp(7); marginEnd = dp(7) }
                setOnClickListener { sendSystemMediaKey(key) }
            })
        }
        addCtl("⏮", false, KeyEvent.KEYCODE_MEDIA_PREVIOUS)
        addCtl("⏯", true, KeyEvent.KEYCODE_MEDIA_PLAY_PAUSE)
        addCtl("⏭", false, KeyEvent.KEYCODE_MEDIA_NEXT)
        card.addView(ctlRow)
        return card
    }

    private fun buildThermalWidget(isTop: Boolean): View {
        val t = VinFastThemeEngine.current(this)
        val d = resources.displayMetrics.density
        val card = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            background = VinFastThemeEngine.rounded(d, t.glassCard, 18, t.border, 1)
            setPadding(dp(12), dp(10), dp(12), dp(10))
            layoutParams = FrameLayout.LayoutParams(FrameLayout.LayoutParams.MATCH_PARENT, FrameLayout.LayoutParams.MATCH_PARENT)
        }
        val hdr = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL }
        hdr.addView(TextView(this).apply { text = "NHIỆT ĐỘ BOX"; textSize = 10.5f; setTypeface(null, Typeface.BOLD); setTextColor(t.accent); layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f) })
        hdr.addView(makeSwapBtn(t, isTop))
        card.addView(hdr)

        val mid = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL; layoutParams = LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, 0, 1f) }
        val tvTemp = TextView(this).apply { textSize = 32f; setTypeface(null, Typeface.BOLD); layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f) }
        val tvRam = TextView(this).apply { textSize = 11.5f; setTypeface(null, Typeface.BOLD); setTextColor(t.textPrimary); gravity = Gravity.END }
        mid.addView(tvTemp); mid.addView(tvRam)
        card.addView(mid)
        val tvFoot = TextView(this).apply { textSize = 10f; setTextColor(t.textSecondary) }
        card.addView(tvFoot)

        fun bind(tel: BoxTelemetry) {
            val c = when {
                tel.primaryTempC >= 54f -> t.danger
                tel.primaryTempC >= 45f -> t.warning
                else -> t.success
            }
            tvTemp.text = if (tel.primaryTempC > 0f) "%.1f°C".format(tel.primaryTempC) else "--°C"
            tvTemp.setTextColor(c)
            tvRam.text = "RAM trống\n${tel.freeRamMb} MB"
            tvFoot.text = "Nguồn: ${tel.sourceLabel} · Tổng RAM ${tel.totalRamMb} MB"
        }
        bind(latestTelemetry ?: SystemTelemetryReader.read(this))
        activeThermalUpdater = { bind(it) }
        return card
    }

    // =========================================================================
    // FULL BOX APP PICKER DIALOG
    // =========================================================================
    private fun showBoxAppPicker(target: String) {
        val t = VinFastThemeEngine.current(this)
        val d = resources.displayMetrics.density
        var filter = if (target == "home" || target == "hybrid-right") "all" else "native"

        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL; setBackgroundColor(t.topBar); setPadding(dp(14), dp(12), dp(14), dp(12))
        }
        val warnBanner = TextView(this).apply {
            visibility = View.GONE; textSize = 11.5f; setTypeface(null, Typeface.BOLD); setTextColor(0xFFFECACA.toInt())
            background = VinFastThemeEngine.rounded(d, 0x44EF4444, 10, t.danger, 1)
            setPadding(dp(10), dp(8), dp(10), dp(8))
            layoutParams = LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply { bottomMargin = dp(8) }
        }
        val filterBar = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            layoutParams = LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply { bottomMargin = dp(8) }
        }
        val listScroll = android.widget.ScrollView(this).apply { layoutParams = LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, dp(290)) }
        val listBox = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        listScroll.addView(listBox)

        val dialog = AlertDialog.Builder(this)
            .setTitle(when (target) {
                "dual-left" -> "Đổi App Khung Trái"
                "dual-right" -> "Đổi App Khung Phải"
                "hybrid-right" -> "Đổi App Native kế bên Widget"
                else -> "Chọn Ứng Dụng (App Native sẽ tự mở cạnh Widget)"
            })
            .setView(root)
            .setNegativeButton("Đóng", null)
            .create()

        fun populateList() {
            listBox.removeAllViews()
            val all = if (target == "home" || target == "hybrid-right") LauncherPrefs.builtInWebApps() + installedApps else installedApps
            val filtered = all.filter { when (filter) { "web" -> it.isWeb; "native" -> !it.isWeb; else -> true } }
            var i = 0
            while (i < filtered.size) {
                val row = LinearLayout(this).apply {
                    orientation = LinearLayout.HORIZONTAL
                    layoutParams = LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply { bottomMargin = dp(6) }
                }
                for (col in 0..1) {
                    if (i + col >= filtered.size) {
                        row.addView(View(this).apply { layoutParams = LinearLayout.LayoutParams(0, 1, 1f) }); continue
                    }
                    val app = filtered[i + col]
                    val bad = app.incompatibleReason != null
                    val tile = LinearLayout(this).apply {
                        orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL
                        background = VinFastThemeEngine.rounded(d, t.glassAlt, 12, if (bad) t.danger else t.border, 1)
                        alpha = if (bad) 0.72f else 1f
                        setPadding(dp(10), dp(8), dp(10), dp(8))
                        layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f).apply { if (col == 0) marginEnd = dp(6) }
                        setOnClickListener {
                            if (bad) {
                                warnBanner.text = "⚠ ${app.label} không phù hợp: ${app.incompatibleReason}. Vui lòng chọn app khác!"
                                warnBanner.visibility = View.VISIBLE
                                return@setOnClickListener
                            }
                            applyPickedApp(target, app); dialog.dismiss()
                        }
                    }
                    val iv = ImageView(this).apply {
                        layoutParams = LinearLayout.LayoutParams(dp(32), dp(32)).apply { marginEnd = dp(8) }
                        val ic = app.loadIcon(this@MainActivity)
                        if (ic != null) setImageDrawable(ic) else setImageResource(R.drawable.ic_lane_logo)
                    }
                    val txtCol = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f) }
                    txtCol.addView(TextView(this).apply { text = app.label; textSize = 12f; setTypeface(null, Typeface.BOLD); setTextColor(t.textPrimary); maxLines = 1; ellipsize = TextUtils.TruncateAt.END })
                    txtCol.addView(TextView(this).apply {
                        text = if (bad) "⚠ Không phù hợp" else if (app.isWeb) "APP WEB" else "APP NATIVE"
                        textSize = 9.5f; setTypeface(null, Typeface.BOLD)
                        setTextColor(if (bad) t.danger else if (app.isWeb) 0xFF38BDF8.toInt() else t.success)
                    })
                    tile.addView(iv); tile.addView(txtCol); row.addView(tile)
                }
                listBox.addView(row); i += 2
            }
        }

        if (target == "home" || target == "hybrid-right") {
            val filters = listOf("all" to "Tất cả", "native" to "App Native", "web" to "App Web")
            fun renderFilterBtns() {
                filterBar.removeAllViews()
                filters.forEachIndexed { idx, (id, lbl) ->
                    val act = filter == id
                    filterBar.addView(TextView(this).apply {
                        text = lbl; textSize = 11f; setTypeface(null, Typeface.BOLD); gravity = Gravity.CENTER
                        setTextColor(if (act) t.onAccent else t.textPrimary)
                        background = VinFastThemeEngine.rounded(d, if (act) t.accent else t.glassAlt, 10)
                        layoutParams = LinearLayout.LayoutParams(0, dp(32), 1f).apply { if (idx < filters.lastIndex) marginEnd = dp(6) }
                        setOnClickListener { filter = id; renderFilterBtns(); populateList() }
                    })
                }
            }
            renderFilterBtns(); root.addView(filterBar)
        }
        root.addView(warnBanner); root.addView(listScroll); populateList(); dialog.show()
    }

    private fun exitSplitBackToHome() {
        switchView("home")
        if (isInMultiWindowMode) Toast.makeText(this,
            "Kéo vạch chia về phía ứng dụng kia để mở rộng EV.", Toast.LENGTH_LONG).show()
    }

    private fun launchWithWidgets(nativePkg: String) {
        cancelAutoWake()
        switchView("home")
        splitFlow.begin(nativePkg)
    }

    private fun applyPickedApp(target: String, app: AppEntry) {
        when (target) {
            "home", "hybrid-right" -> {
                LauncherPrefs.setHomeMainApp(this, app.packageName)
                if (app.isWeb) {
                    if (isInMultiWindowMode) {
                        exitSplitBackToHome()
                    } else {
                        applyAllUi()
                    }
                } else {
                    launchWithWidgets(app.packageName)
                }
            }
            "dual-left" -> {
                val (oldL, oldR) = LauncherPrefs.getActivePair(this)
                if (app.packageName == oldR) LauncherPrefs.saveActivePair(this, oldR, oldL)
                else LauncherPrefs.saveActivePair(this, app.packageName, oldR)
                OverlayDockService.refresh(this); renderDualNativePreview()
            }
            "dual-right" -> {
                val (oldL, oldR) = LauncherPrefs.getActivePair(this)
                if (app.packageName == oldL) LauncherPrefs.saveActivePair(this, oldR, oldL)
                else LauncherPrefs.saveActivePair(this, oldL, app.packageName)
                OverlayDockService.refresh(this); renderDualNativePreview()
            }
        }
    }

    // =========================================================================
    // DUAL NATIVE PREVIEW & MODE B EXECUTION
    // =========================================================================
    private fun renderDualNativePreview() {
        val t = VinFastThemeEngine.current(this)
        val d = resources.displayMetrics.density
        val (lPkg, rPkg) = LauncherPrefs.getActivePair(this)
        val leftApp = installedApps.firstOrNull { it.packageName == lPkg }
        val rightApp = installedApps.firstOrNull { it.packageName == rPkg }

        listOf(R.id.cardDualLeftPane, R.id.cardDualRightPane).forEach {
            val v = findViewById<View>(it)
            v.background = VinFastThemeEngine.rounded(d, t.glassCard, 18, t.border, 1)
            clipRounded(v)
        }
        findViewById<View>(R.id.hdrDualLeft).setBackgroundColor(t.topBar)
        findViewById<View>(R.id.hdrDualRight).setBackgroundColor(t.topBar)

        findViewById<TextView>(R.id.tvDualLeftName).apply { text = leftApp?.label ?: "Chọn App Trái"; setTextColor(t.textPrimary) }
        findViewById<TextView>(R.id.tvDualRightName).apply { text = rightApp?.label ?: "Chọn App Phải"; setTextColor(t.textPrimary) }
        findViewById<TextView>(R.id.tvDualLeftPkg).apply { text = lPkg; setTextColor(t.textSecondary) }
        findViewById<TextView>(R.id.tvDualRightPkg).apply { text = rPkg; setTextColor(t.textSecondary) }

        findViewById<ImageView>(R.id.ivDualLeftIcon).apply {
            val ic = leftApp?.loadIcon(this@MainActivity)
            if (ic != null) setImageDrawable(ic) else setImageResource(R.drawable.ic_lane_logo)
        }
        findViewById<ImageView>(R.id.ivDualRightIcon).apply {
            val ic = rightApp?.loadIcon(this@MainActivity)
            if (ic != null) setImageDrawable(ic) else setImageResource(R.drawable.ic_lane_logo)
        }

        listOf(R.id.btnDualPickLeft, R.id.btnDualPickRight).forEach {
            findViewById<TextView>(it).apply { background = VinFastThemeEngine.rounded(d, t.glassAlt, 10, t.border, 1); setTextColor(t.textPrimary) }
        }
        findViewById<TextView>(R.id.btnLaunchDualNow).apply { background = VinFastThemeEngine.rounded(d, t.accent, 12); setTextColor(t.onAccent) }
        findViewById<TextView>(R.id.btnDualOpenRightOnly).apply { background = VinFastThemeEngine.rounded(d, t.glassAlt, 12, t.border, 1); setTextColor(t.textPrimary) }
    }

    private fun handleDockCommandIntent(incoming: Intent?) {
        val action = incoming?.action ?: return
        if (action == ACTION_LAUNCH_DUAL_PAIR || action == ACTION_SWITCH_LEFT_ONLY) {
            incoming.action = null // configuration changes must not replay an old dock command
        }
        val leftPkg = incoming.getStringExtra(EXTRA_LEFT_PKG).orEmpty()
        val rightPkg = incoming.getStringExtra(EXTRA_RIGHT_PKG).orEmpty()
        when (action) {
            ACTION_HYBRID_RIGHT_PANE -> {
                switchView("home")
            }
            ACTION_SWITCH_LEFT_ONLY -> {
                if (leftPkg.isBlank()) return
                if (rightPkg.isNotBlank() && leftPkg != rightPkg) {
                    launchDualPairModeB(leftPkg, rightPkg)
                } else {
                    launchWithWidgets(leftPkg)
                }
            }
            ACTION_LAUNCH_DUAL_PAIR -> {
                if (leftPkg.isBlank() || rightPkg.isBlank()) return
                launchDualPairModeB(leftPkg, rightPkg)
            }
        }
    }

    private fun launchDualPairModeB(leftPkg: String, rightPkg: String) {
        if (leftPkg.isBlank() || rightPkg.isBlank() || leftPkg == rightPkg) return
        cancelAutoWake()
        LauncherPrefs.saveActivePair(this, leftPkg, rightPkg)
        // The launcher must be visible before asking Android to place a neighbor.
        switchView("home")
        window.decorView.post {
            if (!isFinishing && !isDestroyed) splitFlow.begin(leftPkg, rightPkg)
        }
    }

    // =========================================================================
    // DUAL WEB (4 DIVIDER FX)
    // =========================================================================
    @SuppressLint("SetJavaScriptEnabled", "ClickableViewAccessibility")
    private fun setupDualWeb() {
        val webL = findViewById<WebView>(R.id.webDualLeft)
        val webR = findViewById<WebView>(R.id.webDualRight)
        configureSafeWebView(webL, "https://m.youtube.com", 0)
        configureSafeWebView(webR, LauncherPrefs.getCustomMapUrl(this), 65)

        findViewById<TextView>(R.id.btnWebLeftYT).setOnClickListener { webL.loadUrl("https://m.youtube.com") }
        findViewById<TextView>(R.id.btnWebLeftMap).setOnClickListener { webL.loadUrl(LauncherPrefs.getCustomMapUrl(this)) }
        findViewById<TextView>(R.id.btnWebRightMap).setOnClickListener { webR.loadUrl(LauncherPrefs.getCustomMapUrl(this)) }
        findViewById<TextView>(R.id.btnWebRightYT).setOnClickListener { webR.loadUrl("https://m.youtube.com") }

        val root = findViewById<ConstraintLayout>(R.id.dualWebContainer)
        val guideline = findViewById<Guideline>(R.id.webSplitGuideline)
        val handle = findViewById<View>(R.id.webDragHandle)
        val pill = findViewById<View>(R.id.webDragPill)
        val badge = findViewById<TextView>(R.id.tvDragRatioBadge)

        handle.setOnTouchListener { _, event ->
            val fx = LauncherPrefs.getDividerEffect(this)
            val t = VinFastThemeEngine.current(this)
            when (event.action) {
                MotionEvent.ACTION_DOWN -> {
                    dragBadgeHideRunnable?.let { mainHandler.removeCallbacks(it) }
                    badge.visibility = View.VISIBLE
                    if (fx == LauncherPrefs.DIVIDER_GLOW) {
                        handle.setBackgroundColor(0x44FFFFFF and t.accent or 0x33000000)
                        pill.animate().scaleY(1.8f).setDuration(140).start()
                    } else if (fx == LauncherPrefs.DIVIDER_SPRING) {
                        pill.animate().scaleY(1.5f).scaleX(1.3f).setDuration(140).start()
                    }
                    true
                }
                MotionEvent.ACTION_MOVE -> {
                    if (root.width > 0) {
                        val loc = IntArray(2); root.getLocationOnScreen(loc)
                        var ratio = ((event.rawX - loc[0]) / root.width.toFloat()).coerceIn(0.25f, 0.75f)
                        if (fx == LauncherPrefs.DIVIDER_SNAP) {
                            for (m in floatArrayOf(0.35f, 0.50f, 0.65f)) if (abs(ratio - m) <= 0.03f) ratio = m
                        }
                        guideline.setGuidelinePercent(ratio)
                        val lPct = (ratio * 100).toInt()
                        badge.text = "$lPct% | ${100 - lPct}%"
                    }
                    true
                }
                MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> {
                    handle.setBackgroundColor(t.topBar)
                    if (fx != LauncherPrefs.DIVIDER_MINIMAL) pill.animate().scaleY(1f).scaleX(1f).setDuration(220).start()
                    dragBadgeHideRunnable = Runnable { badge.visibility = View.GONE }
                    mainHandler.postDelayed(dragBadgeHideRunnable!!, 900L)
                    true
                }
                else -> false
            }
        }
        styleDualWebChrome(VinFastThemeEngine.current(this))
    }

    private fun styleDualWebChrome(t: VinFastTheme) {
        val d = resources.displayMetrics.density
        findViewById<View>(R.id.hdrWebLeft).setBackgroundColor(t.topBar)
        findViewById<View>(R.id.hdrWebRight).setBackgroundColor(t.topBar)
        findViewById<View>(R.id.webDragHandle).setBackgroundColor(t.topBar)
        findViewById<View>(R.id.webDragPill).background = VinFastThemeEngine.rounded(d, t.accent, 3)
        findViewById<TextView>(R.id.tvDragRatioBadge).apply { background = VinFastThemeEngine.rounded(d, t.topBar, 14, t.accent, 1); setTextColor(t.textPrimary) }
        listOf(R.id.btnWebLeftYT, R.id.btnWebLeftMap, R.id.btnWebRightMap, R.id.btnWebRightYT).forEach {
            findViewById<TextView>(it).apply { background = VinFastThemeEngine.rounded(d, t.glassAlt, 8); setTextColor(t.textPrimary) }
        }
    }

    @SuppressLint("SetJavaScriptEnabled")
    private fun configureSafeWebView(wv: WebView, url: String, initialScalePct: Int) {
        if (initialScalePct > 0) wv.setInitialScale(initialScalePct)
        wv.settings.apply {
            javaScriptEnabled = true; domStorageEnabled = true; databaseEnabled = true
            mediaPlaybackRequiresUserGesture = false
            mixedContentMode = WebSettings.MIXED_CONTENT_COMPATIBILITY_MODE
            useWideViewPort = true; loadWithOverviewMode = true
            userAgentString = "Mozilla/5.0 (X11; Linux x86_64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/126.0.0.0 Safari/537.36"
        }
        wv.webViewClient = object : WebViewClient() {
            override fun shouldOverrideUrlLoading(view: WebView?, request: WebResourceRequest?): Boolean {
                val uri = request?.url ?: return false
                val scheme = uri.scheme?.lowercase() ?: return false
                if (scheme == "http" || scheme == "https") return false
                if (scheme == "intent") {
                    val fb = runCatching { Intent.parseUri(uri.toString(), Intent.URI_INTENT_SCHEME).getStringExtra("browser_fallback_url") }.getOrNull()
                    if (!fb.isNullOrBlank()) view?.loadUrl(fb)
                }
                return true
            }
        }
        wv.webChromeClient = WebChromeClient()
        wv.tag = url
        wv.loadUrl(url)
    }

    // =========================================================================
    // WEATHER, LUNAR & MUSIC PAGES
    // =========================================================================
    private fun refreshWeather(force: Boolean) {
        val label = if (trafficHub.hasGpsFix) "Vị trí hiện tại" else "An Khánh, TP.HCM"
        WeatherRepository.fetch7Days(trafficHub.lastLat, trafficHub.lastLon, label, force) { snap ->
            if (snap == null) return@fetch7Days
            latestWeather = snap
            runOnUiThread {
                if (currentView == "weather") renderWeatherPage()
                if (currentView == "home") {
                    val top = LauncherPrefs.getHomeWidgetTop(this)
                    val bot = LauncherPrefs.getHomeWidgetBottom(this)
                    if (top == LauncherPrefs.WIDGET_WEATHER || bot == LauncherPrefs.WIDGET_WEATHER) rebuildHomeWidgets()
                }
            }
        }
    }

    private fun renderWeatherPage() {
        val t = VinFastThemeEngine.current(this)
        val d = resources.displayMetrics.density
        val snap = latestWeather ?: WeatherRepository.cached
        val useF = LauncherPrefs.isFahrenheit(this)

        findViewById<View>(R.id.viewWeather).background = VinFastThemeEngine.rounded(d, t.glassCard, 20, t.border, 1)
        findViewById<View>(R.id.cardWeather7DayBox).background = VinFastThemeEngine.rounded(d, t.glassAlt, 16, t.border, 1)
        findViewById<TextView>(R.id.btnWeatherRefresh).apply { background = VinFastThemeEngine.rounded(d, t.accent, 10); setTextColor(t.onAccent) }

        val dateFull = SimpleDateFormat("EEEE, dd/MM/yyyy", Locale("vi", "VN")).format(Calendar.getInstance().time).replaceFirstChar { it.uppercase() }
        findViewById<TextView>(R.id.tvWeatherLoc).apply { text = snap?.locationLabel ?: "An Khánh, TP.HCM"; setTextColor(t.textPrimary) }
        findViewById<TextView>(R.id.tvWeatherDateFull).apply { text = dateFull; setTextColor(t.textSecondary) }
        findViewById<TextView>(R.id.tvWeatherBigTemp).apply { text = if (snap != null) WeatherRepository.formatTemp(snap.currentTempC, useF) else "29°C"; setTextColor(t.textPrimary) }
        findViewById<TextView>(R.id.tvWeatherBigDesc).apply { text = "${snap?.currentIcon ?: "⛅"} ${snap?.currentDesc ?: "Ít mây"}"; setTextColor(t.textPrimary) }
        findViewById<TextView>(R.id.tvWeatherUnitHint).setTextColor(t.textSecondary)

        val aqiStr = if ((snap?.aqi ?: -1) > 0) "AQI ${snap!!.aqi}" else "AQI --"
        findViewById<TextView>(R.id.tvWeatherMetricsStrip).apply {
            text = if (snap != null) "Cảm giác ${WeatherRepository.formatTemp(snap.feelsLikeC, useF)}  ·  Độ ẩm ${snap.humidity}%  ·  $aqiStr  ·  Gió ${snap.windKmh} km/h"
            else "Đang tải dữ liệu thời tiết..."
            background = VinFastThemeEngine.rounded(d, t.glassAlt, 12); setTextColor(t.textPrimary)
        }

        val list = findViewById<LinearLayout>(R.id.weather7DaysList)
        list.removeAllViews()
        list.addView(TextView(this).apply {
            text = "DỰ BÁO 7 NGÀY"; textSize = 11f; setTypeface(null, Typeface.BOLD); setTextColor(t.accent)
            layoutParams = LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply { bottomMargin = dp(8) }
        })
        for (day in snap?.days.orEmpty()) {
            val row = LinearLayout(this).apply {
                orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL
                background = VinFastThemeEngine.rounded(d, t.glassCard, 10); setPadding(dp(10), dp(8), dp(10), dp(8))
                layoutParams = LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply { bottomMargin = dp(5) }
            }
            row.addView(TextView(this).apply { text = day.dateLabel; textSize = 12f; setTypeface(null, Typeface.BOLD); setTextColor(t.textPrimary); layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1.1f) })
            row.addView(TextView(this).apply { text = "${day.icon} ${day.rainPct}%"; textSize = 11f; setTextColor(t.textSecondary); layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 0.85f) })
            row.addView(TextView(this).apply {
                text = "${WeatherRepository.formatTemp(day.minC, useF)} – ${WeatherRepository.formatTemp(day.maxC, useF)}"
                textSize = 11.5f; setTypeface(null, Typeface.BOLD); setTextColor(t.accent); gravity = Gravity.END
            })
            list.addView(row)
        }
    }

    private fun renderLunarPage() {
        val t = VinFastThemeEngine.current(this)
        val d = resources.displayMetrics.density
        val leaf = findViewById<View>(R.id.cardLunarLeaf)
        leaf.background = VinFastThemeEngine.rounded(d, t.glassCard, 18, t.border, 1)
        clipRounded(leaf)
        findViewById<View>(R.id.cardLunarMonthGrid).background = VinFastThemeEngine.rounded(d, t.glassCard, 18, t.border, 1)

        val selCal = Calendar.getInstance().apply { set(calYear, calMonth - 1, calSelectedDay) }
        val selLunar = LunarCalendarUtil.convertSolarToLunar(calSelectedDay, calMonth, calYear)
        val weekday = SimpleDateFormat("EEEE", Locale("vi", "VN")).format(selCal.time).uppercase()

        findViewById<TextView>(R.id.tvLunarLeafMonth).text = "THÁNG $calMonth · $calYear"
        findViewById<TextView>(R.id.tvLunarLeafWeekday).text = weekday
        findViewById<TextView>(R.id.tvLunarLeafSolarNum).apply { text = "$calSelectedDay"; setTextColor(t.textPrimary) }
        findViewById<TextView>(R.id.tvLunarLeafBadge).apply {
            text = "${selLunar.day} / ${selLunar.month}${if (selLunar.isLeap) " nhuận" else ""} Âm lịch"
            background = VinFastThemeEngine.rounded(d, t.glassAlt, 14, t.accent, 1); setTextColor(t.accent)
        }
        findViewById<TextView>(R.id.tvLunarLeafCanChi).apply { text = "Năm ${selLunar.yearCanChi} · Ngày ${selLunar.dayCanChi}"; setTextColor(t.textPrimary) }
        findViewById<TextView>(R.id.tvLunarLeafHoangDao).apply {
            text = "✦ Giờ Hoàng Đạo:\n${selLunar.hoangDaoHours}"
            background = VinFastThemeEngine.rounded(d, t.glassAlt, 10); setTextColor(t.textSecondary)
        }
        findViewById<TextView>(R.id.tvLunarLeafCountdown).apply { text = "Mùng 1 tới: ${LunarCalendarUtil.daysUntilNextNewMoon(selCal)} ngày"; setTextColor(t.accent) }

        findViewById<TextView>(R.id.tvCalMonthTitle).apply { text = "Lịch Vạn Niên · Tháng $calMonth / $calYear"; setTextColor(t.textPrimary) }
        findViewById<TextView>(R.id.btnCalPrev).apply { background = VinFastThemeEngine.rounded(d, t.glassAlt, 10); setTextColor(t.textPrimary) }
        findViewById<TextView>(R.id.btnCalToday).apply { background = VinFastThemeEngine.rounded(d, t.accent, 10); setTextColor(t.onAccent) }
        findViewById<TextView>(R.id.btnCalNext).apply { background = VinFastThemeEngine.rounded(d, t.glassAlt, 10); setTextColor(t.textPrimary) }

        val grid = findViewById<LinearLayout>(R.id.calGridContainer)
        grid.removeAllViews()
        val hdrRow = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
        listOf("T2", "T3", "T4", "T5", "T6", "T7", "CN").forEachIndexed { idx, w ->
            hdrRow.addView(TextView(this).apply {
                text = w; textSize = 11f; setTypeface(null, Typeface.BOLD); gravity = Gravity.CENTER
                setTextColor(if (idx == 6) t.danger else t.textSecondary); layoutParams = LinearLayout.LayoutParams(0, dp(22), 1f)
            })
        }
        grid.addView(hdrRow)

        val firstCal = Calendar.getInstance().apply { set(calYear, calMonth - 1, 1) }
        val daysInMonth = firstCal.getActualMaximum(Calendar.DAY_OF_MONTH)
        val startOffset = (firstCal.get(Calendar.DAY_OF_WEEK) + 5) % 7
        val today = Calendar.getInstance()
        var dayCursor = 1 - startOffset
        for (week in 0 until 6) {
            if (dayCursor > daysInMonth) break
            val row = LinearLayout(this).apply {
                orientation = LinearLayout.HORIZONTAL
                layoutParams = LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, 0, 1f).apply { topMargin = dp(4) }
            }
            for (dow in 0 until 7) {
                val curDay = dayCursor++
                if (curDay < 1 || curDay > daysInMonth) {
                    row.addView(View(this).apply { layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.MATCH_PARENT, 1f) }); continue
                }
                val lDate = LunarCalendarUtil.convertSolarToLunar(curDay, calMonth, calYear)
                val isSel = curDay == calSelectedDay
                val isToday = calYear == today.get(Calendar.YEAR) && calMonth == today.get(Calendar.MONTH) + 1 && curDay == today.get(Calendar.DAY_OF_MONTH)
                val isSpec = lDate.day == 1 || lDate.day == 15
                val cell = LinearLayout(this).apply {
                    orientation = LinearLayout.VERTICAL; gravity = Gravity.CENTER
                    background = VinFastThemeEngine.rounded(d, if (isSel) t.accent else t.glassAlt, 10, if (isToday && !isSel) t.danger else t.border, if (isToday) 2 else 1)
                    layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.MATCH_PARENT, 1f).apply { if (dow < 6) marginEnd = dp(4) }
                    setOnClickListener { calSelectedDay = curDay; renderLunarPage() }
                }
                cell.addView(TextView(this).apply { text = "$curDay"; textSize = 13f; setTypeface(null, Typeface.BOLD); setTextColor(if (isSel) t.onAccent else t.textPrimary) })
                cell.addView(TextView(this).apply { text = lDate.shortLabel(); textSize = 9.5f; setTextColor(if (isSel) t.onAccent else if (isSpec) t.warning else t.textSecondary) })
                row.addView(cell)
            }
            grid.addView(row)
        }
    }

    private fun renderMusicPage() {
        val t = VinFastThemeEngine.current(this)
        val d = resources.displayMetrics.density
        fun styleSrc(id: Int, key: String) {
            val act = musicSource == key
            findViewById<TextView>(id).apply {
                background = VinFastThemeEngine.rounded(d, if (act) t.accent else t.glassAlt, 12)
                setTextColor(if (act) t.onAccent else t.textPrimary)
            }
        }
        styleSrc(R.id.btnSrcUsb, "usb"); styleSrc(R.id.btnSrcBt, "bt"); styleSrc(R.id.btnSrcSession, "session")
        findViewById<View>(R.id.cardMusicCenter).background = VinFastThemeEngine.rounded(d, t.glassCard, 20, t.border, 1)
        val (badge, title, sub) = when (musicSource) {
            "usb" -> Triple("♫ USB / BỘ NHỚ BOX", "Nhạc ngoại tuyến USB / Thẻ nhớ", "Điều khiển phát / chuyển bài trên trình phát nhạc nội bộ")
            "bt" -> Triple("♫ PHONE BT (A2DP)", "Bluetooth Audio từ Điện thoại", "Đồng bộ điều khiển nhạc qua kết nối Bluetooth A2DP")
            else -> Triple("♫ MEDIASESSION HỆ THỐNG", "Đang phát trên Android Box", "Tự động điều khiển Spotify, YouTube ReVanced hoặc Zing MP3 chạy nền")
        }
        findViewById<TextView>(R.id.tvMusicSourceBadge).apply { text = badge; background = VinFastThemeEngine.rounded(d, t.glassAlt, 12, t.accent, 1); setTextColor(t.accent) }
        findViewById<TextView>(R.id.tvMusicTitle).apply { text = title; setTextColor(t.textPrimary) }
        findViewById<TextView>(R.id.tvMusicSubtitle).apply { text = sub; setTextColor(t.textSecondary) }
        listOf(R.id.btnMusicPrev, R.id.btnMusicNext).forEach { findViewById<TextView>(it).apply { background = VinFastThemeEngine.circle(d, t.glassAlt, t.border, 1); setTextColor(t.textPrimary) } }
        findViewById<TextView>(R.id.btnMusicPlayPause).apply { background = VinFastThemeEngine.circle(d, t.accent, t.accent, 2); setTextColor(t.onAccent) }
        listOf(R.id.btnMusicVolDown, R.id.btnMusicVolUp, R.id.btnMusicOpenSourceApp).forEach { findViewById<TextView>(it).apply { background = VinFastThemeEngine.rounded(d, t.glassAlt, 12, t.border, 1); setTextColor(t.textPrimary) } }
    }

    // =========================================================================
    // SETTINGS PAGE (STRICT UNIFORM 2-COL BUTTON GRIDS — ZERO SQUISHED TEXT!)
    // =========================================================================
    private fun renderSettingsPage() {
        val t = VinFastThemeEngine.current(this)
        val d = resources.displayMetrics.density
        findViewById<View>(R.id.cardSettingsNav).background = VinFastThemeEngine.rounded(d, t.glassCard, 18, t.border, 1)
        findViewById<View>(R.id.cardSettingsDetail).background = VinFastThemeEngine.rounded(d, t.glassCard, 18, t.border, 1)

        listOf(
            R.id.catTheme to "theme", R.id.catTraffic to "traffic",
            R.id.catWheel to "wheel", R.id.catHomeDock to "home-dock", R.id.catQuickBall to "quickball"
        ).forEach { (id, key) ->
            val act = settingsCat == key
            findViewById<TextView>(id).apply {
                background = VinFastThemeEngine.rounded(d, if (act) t.accent else Color.TRANSPARENT, 12)
                setTextColor(if (act) t.onAccent else t.textSecondary)
            }
        }

        val host = findViewById<LinearLayout>(R.id.settingsDetailHost)
        host.removeAllViews()
        tvAutoSaveStatus = null; tvSwcSnifferRef = null; tvDiagLogRef = null

        when (settingsCat) {
            "theme" -> buildSettingsThemeSection(host, t)
            "traffic" -> buildSettingsTrafficSection(host, t)
            "wheel" -> buildSettingsWheelSection(host, t)
            "home-dock" -> buildSettingsHomeDockSection(host, t)
            else -> buildSettingsQuickBallSection(host, t)
        }
    }

    private fun addSectionHeader(host: LinearLayout, t: VinFastTheme, text: String) {
        host.addView(TextView(this).apply {
            this.text = text; textSize = 13.5f; setTypeface(null, Typeface.BOLD); setTextColor(t.accent)
            layoutParams = LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply { bottomMargin = dp(8); topMargin = dp(2) }
        })
    }

    private fun makeSettingRow(t: VinFastTheme): LinearLayout {
        val d = resources.displayMetrics.density
        return LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL
            background = VinFastThemeEngine.rounded(d, t.glassAlt, 12, t.border, 1)
            setPadding(dp(12), dp(9), dp(12), dp(9))
            layoutParams = LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply { bottomMargin = dp(8) }
        }
    }

    /** Uniform multi-row button grid — guarantees crisp, straight, never-squished buttons at 800x480! */
    private fun addButtonGrid(
        host: LinearLayout,
        t: VinFastTheme,
        items: List<Triple<String, Boolean, () -> Unit>>,
        columns: Int = 2
    ) {
        val d = resources.displayMetrics.density
        val cardBox = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            background = VinFastThemeEngine.rounded(d, t.glassAlt, 14, t.border, 1)
            setPadding(dp(10), dp(10), dp(10), dp(4))
            layoutParams = LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply { bottomMargin = dp(10) }
        }
        var i = 0
        while (i < items.size) {
            val row = LinearLayout(this).apply {
                orientation = LinearLayout.HORIZONTAL
                layoutParams = LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply { bottomMargin = dp(6) }
            }
            for (c in 0 until columns) {
                if (i + c >= items.size) {
                    row.addView(View(this).apply { layoutParams = LinearLayout.LayoutParams(0, dp(38), 1f) })
                    continue
                }
                val (label, active, onClick) = items[i + c]
                row.addView(TextView(this).apply {
                    text = label; textSize = 11.5f; setTypeface(null, Typeface.BOLD); gravity = Gravity.CENTER
                    maxLines = 1; ellipsize = TextUtils.TruncateAt.END
                    setTextColor(if (active) t.onAccent else t.textPrimary)
                    background = VinFastThemeEngine.rounded(d, if (active) t.accent else t.glassCard, 10, if (active) t.accent else t.border, 1)
                    layoutParams = LinearLayout.LayoutParams(0, dp(38), 1f).apply { if (c < columns - 1) marginEnd = dp(8) }
                    setOnClickListener { onClick() }
                })
            }
            cardBox.addView(row)
            i += columns
        }
        host.addView(cardBox)
    }

    private fun buildSettingsThemeSection(host: LinearLayout, t: VinFastTheme) {
        val d = resources.displayMetrics.density
        addSectionHeader(host, t, "10 Tông màu xe VinFast (Chuyển tức thì)")
        val curIdx = LauncherPrefs.getThemeIndex(this)
        for (rowIdx in 0..1) {
            val row = LinearLayout(this).apply {
                orientation = LinearLayout.HORIZONTAL
                layoutParams = LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply { bottomMargin = dp(8) }
            }
            for (colIdx in 0..4) {
                val item = VinFastThemeEngine.THEMES[rowIdx * 5 + colIdx]
                val sel = item.index == curIdx
                val cell = LinearLayout(this).apply {
                    orientation = LinearLayout.VERTICAL; gravity = Gravity.CENTER_HORIZONTAL
                    background = VinFastThemeEngine.rounded(d, if (sel) t.glassAlt else t.bg, 12, if (sel) t.accent else t.border, if (sel) 2 else 1)
                    setPadding(dp(4), dp(8), dp(4), dp(8))
                    layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f).apply { if (colIdx < 4) marginEnd = dp(6) }
                    setOnClickListener { LauncherPrefs.setThemeIndex(this@MainActivity, item.index); applyAllUi(); OverlayDockService.refresh(this@MainActivity) }
                }
                cell.addView(View(this).apply { background = VinFastThemeEngine.circle(d, item.swatchColor, item.accent, 3); layoutParams = LinearLayout.LayoutParams(dp(28), dp(28)) })
                cell.addView(TextView(this).apply {
                    text = item.name; textSize = 9.5f; setTypeface(null, Typeface.BOLD); gravity = Gravity.CENTER; setTextColor(t.textPrimary); maxLines = 2
                    layoutParams = LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply { topMargin = dp(4) }
                })
                row.addView(cell)
            }
            host.addView(row)
        }

        addSectionHeader(host, t, "Hiệu ứng thanh kéo chia màn hình")
        val curFx = LauncherPrefs.getDividerEffect(this)
        addButtonGrid(host, t, listOf(
            Triple("Mượt lò xo (Spring)", curFx == LauncherPrefs.DIVIDER_SPRING) { LauncherPrefs.setDividerEffect(this, LauncherPrefs.DIVIDER_SPRING); renderSettingsPage() },
            Triple("Phát sáng viền (Glow)", curFx == LauncherPrefs.DIVIDER_GLOW) { LauncherPrefs.setDividerEffect(this, LauncherPrefs.DIVIDER_GLOW); renderSettingsPage() },
            Triple("Khấc từ tính 35/50/65", curFx == LauncherPrefs.DIVIDER_SNAP) { LauncherPrefs.setDividerEffect(this, LauncherPrefs.DIVIDER_SNAP); renderSettingsPage() },
            Triple("Tối giản (Tiết kiệm CPU)", curFx == LauncherPrefs.DIVIDER_MINIMAL) { LauncherPrefs.setDividerEffect(this, LauncherPrefs.DIVIDER_MINIMAL); renderSettingsPage() }
        ), columns = 2)
    }

    private fun buildSettingsTrafficSection(host: LinearLayout, t: VinFastTheme) {
        addSectionHeader(host, t, "Nguồn dữ liệu Cảnh báo giao thông")
        val curSrc = LauncherPrefs.getTrafficSource(this)
        addButtonGrid(host, t, listOf(
            Triple("Tự động (WZ → GF)", curSrc == LauncherPrefs.SRC_AUTO) { LauncherPrefs.setTrafficSource(this, LauncherPrefs.SRC_AUTO); trafficHub.syncSources(); renderSettingsPage() },
            Triple("Waze Mod (V14+)", curSrc == LauncherPrefs.SRC_WAZE) { LauncherPrefs.setTrafficSource(this, LauncherPrefs.SRC_WAZE); trafficHub.syncSources(); renderSettingsPage() },
            Triple("GOFA (EVLauncher GF)", curSrc == LauncherPrefs.SRC_GOFA) { LauncherPrefs.setTrafficSource(this, LauncherPrefs.SRC_GOFA); trafficHub.syncSources(); renderSettingsPage() },
            Triple("GPS Thuần", curSrc == LauncherPrefs.SRC_GPS) { LauncherPrefs.setTrafficSource(this, LauncherPrefs.SRC_GPS); trafficHub.syncSources(); renderSettingsPage() }
        ), columns = 2)

        addSectionHeader(host, t, "Kiểu hiển thị Widget Cảnh báo (3 Option)")
        val curStyle = LauncherPrefs.getTrafficStyle(this)
        addButtonGrid(host, t, listOf(
            Triple("Opt 1: Biển lớn", curStyle == LauncherPrefs.TRAFFIC_OPT1_BIG) { LauncherPrefs.setTrafficStyle(this, LauncherPrefs.TRAFFIC_OPT1_BIG); renderSettingsPage() },
            Triple("Opt 2: Dẫn đường & Làn", curStyle == LauncherPrefs.TRAFFIC_OPT2_NAV) { LauncherPrefs.setTrafficStyle(this, LauncherPrefs.TRAFFIC_OPT2_NAV); renderSettingsPage() },
            Triple("Opt 3: Tối giản HUD", curStyle == LauncherPrefs.TRAFFIC_OPT3_HUD) { LauncherPrefs.setTrafficStyle(this, LauncherPrefs.TRAFFIC_OPT3_HUD); renderSettingsPage() }
        ), columns = 3)

        addSectionHeader(host, t, "Kết nối Waze Mod, GOFA & Tự đánh thức")
        val autoWakeOn = LauncherPrefs.isAutoWakeWaze(this)
        addButtonGrid(host, t, listOf(
            Triple("Cấp phép Waze Mod", true) { askWazePermission() },
            Triple("Đánh thức Waze ngay", false) {
                if (!trafficHub.wakeWazeMod(this, force = true)) Toast.makeText(this, "Chưa tìm thấy Waze Mod trên box", Toast.LENGTH_SHORT).show()
            },
            Triple(if (autoWakeOn) "Tự đánh thức Waze: BẬT" else "Tự đánh thức Waze: TẮT", autoWakeOn) {
                LauncherPrefs.setAutoWakeWaze(this, !autoWakeOn)
                renderSettingsPage()
            },
            Triple("Quyền Hiển thị nổi", Settings.canDrawOverlays(this)) { openOverlaySettings() },
            Triple("Mở EVLauncher GF", false) {
                val i = packageManager.getLaunchIntentForPackage(GofaLink.HELPER)
                if (i != null) runCatching { startActivity(i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }
                else Toast.makeText(this, "Chưa cài app phụ EVLauncher GF", Toast.LENGTH_SHORT).show()
            },
            Triple("Cấp quyền GPS", false) {
                ActivityCompat.requestPermissions(this, arrayOf(Manifest.permission.ACCESS_FINE_LOCATION, Manifest.permission.ACCESS_COARSE_LOCATION), REQ_LOCATION)
            }
        ), columns = 2)
    }

    private fun buildSettingsWheelSection(host: LinearLayout, t: VinFastTheme) {
        val d = resources.displayMetrics.density
        addSectionHeader(host, t, "Cụm phím vô lăng bên trái (Tự lưu sau 3 giây)")

        val topRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            layoutParams = LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply { bottomMargin = dp(8) }
        }
        val podWrap = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL; gravity = Gravity.CENTER_HORIZONTAL
            background = VinFastThemeEngine.rounded(d, t.glassAlt, 14, t.border, 1)
            setPadding(dp(8), dp(8), dp(8), dp(8))
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f).apply { marginEnd = dp(10) }
        }
        podWrap.addView(LeftWheelPodView(this).apply {
            applyTheme(t); selectedButton = selectedWheelBtn
            layoutParams = LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, dp(166))
            onSelectEditable = { btn -> selectedWheelBtn = btn; wheelLockedNote = ""; renderSettingsPage() }
            onTapLocked = { name -> wheelLockedNote = "🔒 Phím $name khóa cứng theo xe"; renderSettingsPage() }
        })
        podWrap.addView(TextView(this).apply {
            text = wheelLockedNote.ifBlank { "Chạm < hoặc > để gán lệnh" }
            textSize = 10.5f; setTypeface(null, Typeface.BOLD); gravity = Gravity.CENTER
            setTextColor(if (wheelLockedNote.isNotBlank()) t.danger else t.textSecondary)
        })
        topRow.addView(podWrap)

        val rightCol = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1.15f) }
        val isPrev = selectedWheelBtn == "prev"
        val slot1 = if (isPrev) LauncherPrefs.SWC_SLOT_PREV1 else LauncherPrefs.SWC_SLOT_NEXT1
        val slot2 = if (isPrev) LauncherPrefs.SWC_SLOT_PREV2 else LauncherPrefs.SWC_SLOT_NEXT2
        val def1 = if (isPrev) SwcAction.MEDIA_PREV else SwcAction.MEDIA_NEXT
        val def2 = if (isPrev) SwcAction.MEDIA_PAUSE else SwcAction.MEDIA_PLAY

        rightCol.addView(TextView(this).apply {
            text = "Đang chọn: Phím ${if (isPrev) "< (Lùi)" else "> (Tới)"}"
            textSize = 12.5f; setTypeface(null, Typeface.BOLD); setTextColor(t.accent)
            layoutParams = LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply { bottomMargin = dp(6) }
        })
        fun addSwcPicker(title: String, slot: String, def: SwcAction) {
            rightCol.addView(TextView(this).apply { text = title; textSize = 11f; setTextColor(t.textSecondary) })
            val sp = Spinner(this).apply {
                background = VinFastThemeEngine.rounded(d, t.glassAlt, 10, t.border, 1)
                layoutParams = LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, dp(36)).apply { bottomMargin = dp(8) }
            }
            val actions = SwcAction.entries
            sp.adapter = ThemedSpinnerAdapter(this, actions.map { it.label }) { VinFastThemeEngine.current(this) }
            var initDone = false
            sp.setSelection(actions.indexOf(LauncherPrefs.getSwcAction(this, slot, def)).coerceAtLeast(0))
            sp.onItemSelectedListener = object : AdapterView.OnItemSelectedListener {
                override fun onItemSelected(parent: AdapterView<*>?, view: View?, pos: Int, id: Long) {
                    if (!initDone) { initDone = true; return }
                    LauncherPrefs.saveSwcAction(this@MainActivity, slot, actions[pos]); triggerWheelAutoSave3s()
                }
                override fun onNothingSelected(parent: AdapterView<*>?) = Unit
            }
            rightCol.addView(sp)
        }
        addSwcPicker("1 chạm (${if (isPrev) "<" else ">"}):", slot1, def1)
        addSwcPicker("2 chạm nhanh (${if (isPrev) "<<" else ">>"}):", slot2, def2)

        val curDelay = LauncherPrefs.getSwcDelayMs(this)
        val tvDelay = TextView(this).apply { text = "Ngưỡng bấm đúp: $curDelay ms"; textSize = 11f; setTextColor(t.textPrimary) }
        val seekDelay = SeekBar(this).apply {
            max = 350; progress = (curDelay - 250L).toInt().coerceIn(0, 350)
            setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener {
                override fun onProgressChanged(sb: SeekBar?, p: Int, fromUser: Boolean) {
                    val ms = 250L + p; tvDelay.text = "Ngưỡng bấm đúp: $ms ms"
                    if (fromUser) { LauncherPrefs.setSwcDelayMs(this@MainActivity, ms); triggerWheelAutoSave3s() }
                }
                override fun onStartTrackingTouch(sb: SeekBar?) = Unit
                override fun onStopTrackingTouch(sb: SeekBar?) = Unit
            })
        }
        rightCol.addView(tvDelay); rightCol.addView(seekDelay)

        val statusTv = TextView(this).apply {
            text = "● Tự động lưu sau 3 giây khi đổi cấu hình"
            textSize = 11f; setTypeface(null, Typeface.BOLD); setTextColor(t.textSecondary)
            background = VinFastThemeEngine.rounded(d, t.topBar, 10, t.border, 1); setPadding(dp(10), dp(7), dp(10), dp(7))
            layoutParams = LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply { topMargin = dp(4) }
        }
        tvAutoSaveStatus = statusTv; rightCol.addView(statusTv)
        topRow.addView(rightCol); host.addView(topRow)

        val tvSniff = TextView(this).apply {
            text = "Sẵn sàng nhận phím vô lăng (< / >)..."
            textSize = 11f; setTextColor(t.accent)
            layoutParams = LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply { bottomMargin = dp(6) }
        }
        tvSwcSnifferRef = tvSniff; host.addView(tvSniff)
        addButtonGrid(host, t, listOf(
            Triple("Giả lập phím <", false) { ensureBallForSwc(); OverlayDockService.simulateSwcKey(this, KeyEvent.KEYCODE_MEDIA_PREVIOUS) },
            Triple("Giả lập phím >", false) { ensureBallForSwc(); OverlayDockService.simulateSwcKey(this, KeyEvent.KEYCODE_MEDIA_NEXT) }
        ), columns = 2)
    }

    private fun triggerWheelAutoSave3s() {
        autoSaveRunnable?.let { mainHandler.removeCallbacks(it) }
        autoSaveLeftSec = 3
        val t = VinFastThemeEngine.current(this)
        val step = object : Runnable {
            override fun run() {
                if (autoSaveLeftSec > 0) {
                    tvAutoSaveStatus?.apply { text = "⏳ Đang tự lưu sau ${autoSaveLeftSec}s..."; setTextColor(t.accent) }
                    autoSaveLeftSec--; mainHandler.postDelayed(this, 1000L)
                } else {
                    OverlayDockService.reloadSwc(this@MainActivity)
                    tvAutoSaveStatus?.apply { text = "✓ Đã tự động lưu cấu hình vô lăng!"; setTextColor(t.success) }
                }
            }
        }
        autoSaveRunnable = step; mainHandler.post(step)
    }

    private fun ensureBallForSwc() {
        if (!OverlayDockService.isShowing && Settings.canDrawOverlays(this)) OverlayDockService.start(this, startCollapsed = true)
    }

    private fun buildSettingsHomeDockSection(host: LinearLayout, t: VinFastTheme) {
        val d = resources.displayMetrics.density
        addSectionHeader(host, t, "Màn hình Home & 2 Ô Widget")

        fun addWidgetSpinner(label: String, isTop: Boolean) {
            val row = makeSettingRow(t)
            row.addView(TextView(this).apply {
                text = label; textSize = 12f; setTypeface(null, Typeface.BOLD); setTextColor(t.textPrimary)
                layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
            })
            val sp = Spinner(this).apply {
                background = VinFastThemeEngine.rounded(d, t.glassCard, 10, t.border, 1)
                layoutParams = LinearLayout.LayoutParams(dp(210), dp(36))
            }
            val ids = LauncherPrefs.ALL_WIDGETS.map { it.first }
            sp.adapter = ThemedSpinnerAdapter(this, LauncherPrefs.ALL_WIDGETS.map { it.second }) { VinFastThemeEngine.current(this) }
            val cur = if (isTop) LauncherPrefs.getHomeWidgetTop(this) else LauncherPrefs.getHomeWidgetBottom(this)
            var initDone = false
            sp.setSelection(ids.indexOf(cur).coerceAtLeast(0))
            sp.onItemSelectedListener = object : AdapterView.OnItemSelectedListener {
                override fun onItemSelected(parent: AdapterView<*>?, view: View?, pos: Int, id: Long) {
                    if (!initDone) { initDone = true; return }
                    if (isTop) LauncherPrefs.setHomeWidgetTop(this@MainActivity, ids[pos])
                    else LauncherPrefs.setHomeWidgetBottom(this@MainActivity, ids[pos])
                    renderSettingsPage()
                }
                override fun onNothingSelected(parent: AdapterView<*>?) = Unit
            }
            row.addView(sp); host.addView(row)
        }
        addWidgetSpinner("Ô Widget Trên (Phải)", true)
        addWidgetSpinner("Ô Widget Dưới (Phải)", false)

        addButtonGrid(host, t, listOf(
            Triple("Đổi App Màn chính", true) { showBoxAppPicker("home") },
            Triple("Chọn 6 App Phím nổi", false) { showPinned6AppsDialog() },
            Triple("Đổi URL Bản đồ Web", false) { showEditMapUrlDialog() },
            Triple("Quét lại App Box", false) {
                installedApps = LauncherPrefs.queryInstalledApps(this)
                Toast.makeText(this, "Tìm thấy ${installedApps.size} app trên box", Toast.LENGTH_SHORT).show()
            }
        ), columns = 2)
    }

    private fun buildSettingsQuickBallSection(host: LinearLayout, t: VinFastTheme) {
        val d = resources.displayMetrics.density
        addSectionHeader(host, t, "Phím nổi & Trợ năng")

        val opPct = LauncherPrefs.getBallOpacityPct(this)
        val tvOp = TextView(this).apply { text = "Độ mờ Phím nổi: $opPct%"; textSize = 12f; setTypeface(null, Typeface.BOLD); setTextColor(t.textPrimary) }
        val seekOp = SeekBar(this).apply {
            max = 75; progress = (opPct - 25).coerceIn(0, 75)
            setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener {
                override fun onProgressChanged(sb: SeekBar?, p: Int, fromUser: Boolean) {
                    val pct = 25 + p; tvOp.text = "Độ mờ Phím nổi: $pct%"
                    LauncherPrefs.setBallOpacityPct(this@MainActivity, pct); OverlayDockService.refresh(this@MainActivity)
                }
                override fun onStartTrackingTouch(sb: SeekBar?) = Unit
                override fun onStopTrackingTouch(sb: SeekBar?) = Unit
            })
        }
        host.addView(tvOp); host.addView(seekOp)

        val isCircle = LauncherPrefs.isBallCircleStyle(this)
        val onRight = LauncherPrefs.isBallOnRight(this)
        addButtonGrid(host, t, listOf(
            Triple("Kiểu: Bóng tròn", isCircle) { LauncherPrefs.setBallCircleStyle(this, true); OverlayDockService.refresh(this); renderSettingsPage() },
            Triple("Kiểu: Gờ mép", !isCircle) { LauncherPrefs.setBallCircleStyle(this, false); OverlayDockService.refresh(this); renderSettingsPage() },
            Triple(if (onRight) "Cạnh bám: Phải" else "Cạnh bám: Trái", false) { LauncherPrefs.setBallOnRight(this, !onRight); OverlayDockService.refresh(this); renderSettingsPage() },
            Triple(if (OverlayDockService.isShowing) "Tắt Phím nổi" else "Bật Phím nổi", true) {
                if (OverlayDockService.isShowing) OverlayDockService.stop(this)
                else if (!Settings.canDrawOverlays(this)) openOverlaySettings()
                else OverlayDockService.start(this, startCollapsed = false)
                mainHandler.postDelayed({ renderSettingsPage() }, 200L)
            }
        ), columns = 2)

        addButtonGrid(host, t, listOf(
            Triple("Quyền Overlay", false) { openOverlaySettings() },
            Triple("Về Home hệ thống", false) {
                runCatching { startActivity(Intent(Intent.ACTION_MAIN).apply { addCategory(Intent.CATEGORY_HOME); flags = Intent.FLAG_ACTIVITY_NEW_TASK }) }
            },
            Triple("Copy Log", false) {
                val cm = getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                cm.setPrimaryClip(ClipData.newPlainText("EVLAUNCHER_LOG", DiagLog.getAllText()))
                Toast.makeText(this, "Đã copy log", Toast.LENGTH_SHORT).show()
            },
            Triple("Xóa Log", false) { DiagLog.clear() }
        ), columns = 2)

        val tvLog = TextView(this).apply {
            text = DiagLog.getAllText().ifBlank { "Chưa có log..." }
            textSize = 10f; typeface = Typeface.MONOSPACE; setTextColor(t.success)
            background = VinFastThemeEngine.rounded(d, t.bg, 10, t.border, 1); setPadding(dp(10), dp(8), dp(10), dp(8))
        }
        tvDiagLogRef = tvLog; host.addView(tvLog)
    }

    private fun showPinned6AppsDialog() {
        val compatApps = installedApps.filter { it.incompatibleReason == null }
        if (compatApps.isEmpty()) return
        val current = LauncherPrefs.getPinnedPackages(this, compatApps).toMutableSet()
        val labels = compatApps.map { it.label }.toTypedArray()
        val checked = BooleanArray(compatApps.size) { compatApps[it].packageName in current }
        AlertDialog.Builder(this)
            .setTitle("Chọn tối đa 6 App cho Phím nổi")
            .setMultiChoiceItems(labels, checked) { _, which, isChecked ->
                val pkg = compatApps[which].packageName
                if (isChecked) {
                    if (current.size >= 6) { Toast.makeText(this, "Tối đa 6 app", Toast.LENGTH_SHORT).show(); checked[which] = false }
                    else current.add(pkg)
                } else current.remove(pkg)
            }
            .setPositiveButton("Lưu") { _, _ ->
                val ordered = compatApps.filter { it.packageName in current }.map { it.packageName }.take(6)
                if (ordered.isNotEmpty()) { LauncherPrefs.savePinnedPackages(this, ordered); OverlayDockService.refresh(this) }
            }
            .setNegativeButton("Hủy", null)
            .show()
    }

    private fun showEditMapUrlDialog() {
        val input = EditText(this).apply { setText(LauncherPrefs.getCustomMapUrl(this@MainActivity)); hint = "https://..." }
        AlertDialog.Builder(this)
            .setTitle("URL Bản đồ Web (Bản đồ 3D / Google Maps)")
            .setView(input)
            .setPositiveButton("Lưu") { _, _ ->
                LauncherPrefs.setCustomMapUrl(this, input.text.toString()); homeWebInitialized = false
                Toast.makeText(this, "Đã lưu URL bản đồ", Toast.LENGTH_SHORT).show()
            }
            .setNeutralButton("Mặc định GMaps") { _, _ ->
                LauncherPrefs.setCustomMapUrl(this, LauncherPrefs.DEFAULT_MAP_URL); homeWebInitialized = false
            }
            .setNegativeButton("Hủy", null)
            .show()
    }

    private fun openOverlaySettings() = runCatching {
        startActivity(Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION, Uri.parse("package:$packageName")))
    }

    private fun sendSystemMediaKey(keyCode: Int) {
        val audio = getSystemService(Context.AUDIO_SERVICE) as AudioManager
        audio.dispatchMediaKeyEvent(KeyEvent(KeyEvent.ACTION_DOWN, keyCode))
        audio.dispatchMediaKeyEvent(KeyEvent(KeyEvent.ACTION_UP, keyCode))
    }

    private fun adjustVolume(raise: Boolean) {
        val audio = getSystemService(Context.AUDIO_SERVICE) as AudioManager
        audio.adjustStreamVolume(AudioManager.STREAM_MUSIC, if (raise) AudioManager.ADJUST_RAISE else AudioManager.ADJUST_LOWER, AudioManager.FLAG_SHOW_UI)
    }
}
