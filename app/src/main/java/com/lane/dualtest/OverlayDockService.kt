package com.lane.dualtest

import android.annotation.SuppressLint
import android.app.Service
import android.content.Context
import android.content.Intent
import android.graphics.Color
import android.graphics.PixelFormat
import android.graphics.Typeface
import android.media.AudioManager
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import android.provider.Settings
import android.text.TextUtils
import android.view.Gravity
import android.view.KeyEvent
import android.view.MotionEvent
import android.view.View
import android.view.WindowManager
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import kotlin.math.abs

class OverlayDockService : Service() {

    companion object {
        const val ACTION_REFRESH = "com.lane.dualtest.ACTION_REFRESH_BALL"
        const val ACTION_COLLAPSE = "com.lane.dualtest.ACTION_COLLAPSE_BALL"
        const val ACTION_EXPAND = "com.lane.dualtest.ACTION_EXPAND_BALL"
        const val ACTION_RELOAD_SWC = "com.lane.dualtest.ACTION_RELOAD_SWC"
        const val ACTION_SIMULATE_KEY = "com.lane.dualtest.ACTION_SIMULATE_KEY"
        const val EXTRA_KEY_CODE = "extra_key_code"
        private const val AUTO_COLLAPSE_MS = 4500L

        @Volatile var isShowing: Boolean = false
        @Volatile var swcSniffListener: ((Int, String, String) -> Unit)? = null

        fun start(context: Context, startCollapsed: Boolean = true) {
            if (!Settings.canDrawOverlays(context)) return
            runCatching {
                context.startService(Intent(context, OverlayDockService::class.java).apply {
                    action = if (startCollapsed) ACTION_COLLAPSE else ACTION_EXPAND
                })
            }
        }

        fun refresh(context: Context) {
            if (!isShowing) return
            runCatching { context.startService(Intent(context, OverlayDockService::class.java).apply { action = ACTION_REFRESH }) }
        }

        fun reloadSwc(context: Context) {
            if (!isShowing) return
            runCatching { context.startService(Intent(context, OverlayDockService::class.java).apply { action = ACTION_RELOAD_SWC }) }
        }

        fun simulateSwcKey(context: Context, keyCode: Int) {
            if (!isShowing) return
            runCatching {
                context.startService(Intent(context, OverlayDockService::class.java).apply {
                    action = ACTION_SIMULATE_KEY
                    putExtra(EXTRA_KEY_CODE, keyCode)
                })
            }
        }

        fun stop(context: Context) {
            runCatching { context.stopService(Intent(context, OverlayDockService::class.java)) }
        }
    }

    private val mainHandler = Handler(Looper.getMainLooper())
    private var windowManager: WindowManager? = null
    private var rootFrame: FrameLayout? = null
    private var dockParams: WindowManager.LayoutParams? = null
    private var isExpanded: Boolean = false
    private var swcController: SteeringWheelController? = null

    private val autoCollapseRunnable = Runnable { if (isExpanded) setExpanded(false) }

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onCreate() {
        super.onCreate()
        if (!Settings.canDrawOverlays(this)) { stopSelf(); return }
        windowManager = getSystemService(WINDOW_SERVICE) as WindowManager
        swcController = SteeringWheelController(
            context = this,
            onExecuteLauncherAction = { action ->
                when (action) {
                    SwcAction.TOGGLE_BALL -> setExpanded(!isExpanded)
                    SwcAction.SWAP_DUAL -> swapBothPanes()
                    SwcAction.EXIT_SPLIT_FULL -> exitSplitToFullscreen(null)
                    SwcAction.OPEN_HOME -> openLauncherHome()
                    else -> Unit
                }
            },
            onRawKeySniffed = { k, g, l -> swcSniffListener?.invoke(k, g, l) }
        ).also { it.start() }
        initRootWindow()
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (!Settings.canDrawOverlays(this)) { stopSelf(); return START_NOT_STICKY }
        if (rootFrame == null) initRootWindow()
        when (intent?.action) {
            ACTION_COLLAPSE -> setExpanded(false)
            ACTION_EXPAND -> setExpanded(true)
            ACTION_RELOAD_SWC -> {
                if (LauncherPrefs.isSwcEnabled(this)) { swcController?.start(); swcController?.reclaimFocus() }
                else swcController?.stop()
            }
            ACTION_SIMULATE_KEY -> {
                val c = intent.getIntExtra(EXTRA_KEY_CODE, -1)
                if (c > 0) swcController?.handleSteeringKey(c)
            }
            else -> renderDockContent()
        }
        return START_STICKY
    }

    override fun onDestroy() {
        mainHandler.removeCallbacks(autoCollapseRunnable)
        swcController?.stop(); swcController = null
        rootFrame?.let { runCatching { windowManager?.removeView(it) } }
        rootFrame = null; isShowing = false
        super.onDestroy()
    }

    private fun dp(v: Int): Int = (v * resources.displayMetrics.density).toInt()

    private fun initRootWindow() {
        val frame = FrameLayout(this)
        val onRight = LauncherPrefs.isBallOnRight(this)
        val params = WindowManager.LayoutParams(
            WindowManager.LayoutParams.WRAP_CONTENT,
            WindowManager.LayoutParams.WRAP_CONTENT,
            WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN,
            PixelFormat.TRANSLUCENT
        ).apply {
            gravity = (if (onRight) Gravity.END else Gravity.START) or Gravity.CENTER_VERTICAL
            x = dp(6)
            y = LauncherPrefs.getBallY(this@OverlayDockService)
        }
        try {
            windowManager?.addView(frame, params)
            rootFrame = frame; dockParams = params; isShowing = true; isExpanded = false
            renderDockContent()
        } catch (e: Exception) { stopSelf() }
    }

    private fun setExpanded(expanded: Boolean) {
        isExpanded = expanded
        renderDockContent()
        mainHandler.removeCallbacks(autoCollapseRunnable)
        if (expanded) mainHandler.postDelayed(autoCollapseRunnable, AUTO_COLLAPSE_MS)
    }

    private fun resetAutoCollapse() {
        mainHandler.removeCallbacks(autoCollapseRunnable)
        mainHandler.postDelayed(autoCollapseRunnable, AUTO_COLLAPSE_MS)
    }

    private fun renderDockContent() {
        val frame = rootFrame ?: return
        val params = dockParams ?: return
        val onRight = LauncherPrefs.isBallOnRight(this)
        params.gravity = (if (onRight) Gravity.END else Gravity.START) or Gravity.CENTER_VERTICAL
        params.x = if (isExpanded) dp(8) else if (LauncherPrefs.isBallCircleStyle(this)) dp(6) else 0
        frame.removeAllViews()
        frame.addView(if (isExpanded) buildExpandedPanel() else buildCollapsedHandle())
        runCatching { windowManager?.updateViewLayout(frame, params) }
    }

    @SuppressLint("ClickableViewAccessibility")
    private fun buildCollapsedHandle(): View {
        val t = VinFastThemeEngine.current(this)
        val d = resources.displayMetrics.density
        val opacity = LauncherPrefs.getBallOpacityPct(this) / 100f
        val isCircle = LauncherPrefs.isBallCircleStyle(this)
        val onRight = LauncherPrefs.isBallOnRight(this)

        val handle: View = if (isCircle) {
            FrameLayout(this).apply {
                layoutParams = FrameLayout.LayoutParams(dp(46), dp(46))
                background = VinFastThemeEngine.circle(d, t.topBar, t.accent, 2)
                alpha = opacity
                addView(TextView(this@OverlayDockService).apply {
                    text = "⧉"; textSize = 18f; setTypeface(null, Typeface.BOLD)
                    setTextColor(t.accent); gravity = Gravity.CENTER
                    layoutParams = FrameLayout.LayoutParams(FrameLayout.LayoutParams.MATCH_PARENT, FrameLayout.LayoutParams.MATCH_PARENT)
                })
            }
        } else {
            LinearLayout(this).apply {
                orientation = LinearLayout.VERTICAL; gravity = Gravity.CENTER
                layoutParams = FrameLayout.LayoutParams(dp(20), dp(82))
                background = VinFastThemeEngine.rounded(d, t.topBar, 10, t.accent, 1)
                alpha = opacity.coerceAtLeast(0.45f)
                addView(View(this@OverlayDockService).apply {
                    background = VinFastThemeEngine.rounded(d, t.accent, 2)
                    layoutParams = LinearLayout.LayoutParams(dp(3), dp(26))
                })
                addView(TextView(this@OverlayDockService).apply {
                    text = if (onRight) "‹" else "›"; textSize = 13f
                    setTextColor(t.textPrimary); gravity = Gravity.CENTER; includeFontPadding = false
                })
            }
        }

        var downY = 0f; var startY = 0; var dragged = false
        handle.setOnTouchListener { _, ev ->
            val params = dockParams ?: return@setOnTouchListener false
            when (ev.action) {
                MotionEvent.ACTION_DOWN -> { downY = ev.rawY; startY = params.y; dragged = false; true }
                MotionEvent.ACTION_MOVE -> {
                    val dy = (ev.rawY - downY).toInt()
                    if (abs(dy) > dp(6)) { dragged = true; params.y = startY + dy; runCatching { windowManager?.updateViewLayout(rootFrame, params) } }
                    true
                }
                MotionEvent.ACTION_UP -> {
                    if (dragged) LauncherPrefs.saveBallY(this, params.y)
                    else { swcController?.reclaimFocus(); setExpanded(true) }
                    true
                }
                else -> false
            }
        }
        return handle
    }

    @SuppressLint("ClickableViewAccessibility")
    private fun buildExpandedPanel(): View {
        val t = VinFastThemeEngine.current(this)
        val d = resources.displayMetrics.density
        val installed = LauncherPrefs.queryInstalledApps(this)
        val map = installed.associateBy { it.packageName }
        val pinned = LauncherPrefs.getPinnedPackages(this, installed)
        val (activeLeft, activeRight) = LauncherPrefs.getActivePair(this)

        val panel = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            background = VinFastThemeEngine.rounded(d, t.topBar, 16, t.accent, 1)
            setPadding(dp(10), dp(10), dp(10), dp(10))
            layoutParams = FrameLayout.LayoutParams(dp(282), FrameLayout.LayoutParams.WRAP_CONTENT)
        }

        // Header
        val header = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL
            layoutParams = LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply { bottomMargin = dp(8) }
        }
        val title = TextView(this).apply {
            text = "● PHÍM NỔI"; textSize = 11.5f; setTypeface(null, Typeface.BOLD); setTextColor(t.accent)
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
        }
        var downY = 0f; var startY = 0
        title.setOnTouchListener { _, ev ->
            val params = dockParams ?: return@setOnTouchListener false
            when (ev.action) {
                MotionEvent.ACTION_DOWN -> { downY = ev.rawY; startY = params.y; resetAutoCollapse(); true }
                MotionEvent.ACTION_MOVE -> { params.y = startY + (ev.rawY - downY).toInt(); runCatching { windowManager?.updateViewLayout(rootFrame, params) }; resetAutoCollapse(); true }
                MotionEvent.ACTION_UP -> { LauncherPrefs.saveBallY(this, params.y); true }
                else -> false
            }
        }
        header.addView(title)
        header.addView(makeChip("Thu gọn", t.glassAlt, t.textPrimary, 0) { setExpanded(false) })
        header.addView(makeChip("✕", t.danger, Color.WHITE, 6) { stopSelf() })
        panel.addView(header)

        // Straight 3x2 uniform command grid
        fun makeGridRow(items: List<Triple<String, Int, () -> Unit>>, gapBottom: Int): LinearLayout {
            return LinearLayout(this).apply {
                orientation = LinearLayout.HORIZONTAL
                layoutParams = LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply { bottomMargin = dp(gapBottom) }
                items.forEachIndexed { idx, (label, fgColor, act) ->
                    addView(TextView(this@OverlayDockService).apply {
                        text = label; textSize = 11f; setTypeface(null, Typeface.BOLD); setTextColor(fgColor)
                        gravity = Gravity.CENTER; maxLines = 1
                        background = VinFastThemeEngine.rounded(d, t.glassAlt, 9, t.border, 1)
                        layoutParams = LinearLayout.LayoutParams(0, dp(36), 1f).apply { if (idx < items.lastIndex) marginEnd = dp(6) }
                        setOnClickListener { act() }
                    })
                }
            }
        }

        panel.addView(makeGridRow(listOf(
            Triple("Home", t.textPrimary) { setExpanded(false); openLauncherHome() },
            Triple("Full Trái", t.success) { setExpanded(false); exitSplitToFullscreen(activeLeft.ifBlank { null }) },
            Triple("Full Phải", t.accent) { setExpanded(false); exitSplitToFullscreen(activeRight.ifBlank { null }) }
        ), 6))

        panel.addView(makeGridRow(listOf(
            Triple("Đảo 2 bên", t.warning) { setExpanded(false); swapBothPanes() },
            Triple("Vol −", t.textPrimary) { adjustVolume(false); resetAutoCollapse() },
            Triple("Vol +", t.textPrimary) { adjustVolume(true); resetAutoCollapse() }
        ), 8))

        // Strictly aligned app rows: 1fr name | 44dp L | 44dp R
        val scroll = ScrollView(this).apply {
            layoutParams = LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, dp(196))
            isVerticalScrollBarEnabled = false
        }
        val listBox = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }

        for (pkg in pinned) {
            val app = map[pkg] ?: continue
            val isL = pkg == activeLeft; val isR = pkg == activeRight
            val row = LinearLayout(this).apply {
                orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL
                background = VinFastThemeEngine.rounded(d, t.glassCard, 9)
                setPadding(dp(8), dp(4), dp(4), dp(4))
                layoutParams = LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, dp(38)).apply { bottomMargin = dp(5) }
            }
            row.addView(TextView(this).apply {
                text = app.shortLabel(15); textSize = 11.5f; setTypeface(null, Typeface.BOLD)
                maxLines = 1; ellipsize = TextUtils.TruncateAt.END; setTextColor(t.textPrimary)
                layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f).apply { marginEnd = dp(6) }
            })
            row.addView(makeSlotBtn(if (isL) "● L" else "L", if (isL) t.success else t.glassAlt, if (isL) Color.WHITE else t.textPrimary) {
                setExpanded(false); switchLeftPane(pkg)
            }.apply { layoutParams = LinearLayout.LayoutParams(dp(44), dp(28)) })
            row.addView(makeSlotBtn(if (isR) "● R" else "R", if (isR) t.accent else t.glassAlt, if (isR) t.onAccent else t.textPrimary) {
                setExpanded(false); switchRightPane(pkg)
            }.apply { layoutParams = LinearLayout.LayoutParams(dp(44), dp(28)).apply { marginStart = dp(5) } })
            listBox.addView(row)
        }
        scroll.addView(listBox)
        panel.addView(scroll)
        return panel
    }

    private fun makeChip(label: String, bg: Int, fg: Int, startMargin: Int, onClick: () -> Unit): TextView {
        val d = resources.displayMetrics.density
        return TextView(this).apply {
            text = label; textSize = 10f; setTypeface(null, Typeface.BOLD); setTextColor(fg); gravity = Gravity.CENTER
            background = VinFastThemeEngine.rounded(d, bg, 7)
            setPadding(dp(8), dp(4), dp(8), dp(4))
            layoutParams = LinearLayout.LayoutParams(LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply { marginStart = dp(startMargin) }
            setOnClickListener { onClick() }
        }
    }

    private fun makeSlotBtn(label: String, bg: Int, fg: Int, onClick: () -> Unit): TextView {
        val d = resources.displayMetrics.density
        return TextView(this).apply {
            text = label; textSize = 11f; setTypeface(null, Typeface.BOLD); setTextColor(fg); gravity = Gravity.CENTER
            background = VinFastThemeEngine.rounded(d, bg, 7)
            setOnClickListener { onClick() }
        }
    }

    private fun goSystemHome() = runCatching {
        startActivity(Intent(Intent.ACTION_MAIN).apply { addCategory(Intent.CATEGORY_HOME); flags = Intent.FLAG_ACTIVITY_NEW_TASK })
    }

    private fun openLauncherHome() = runCatching {
        startActivity(Intent(this, MainActivity::class.java).apply {
            action = MainActivity.ACTION_HYBRID_RIGHT_PANE
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_REORDER_TO_FRONT or Intent.FLAG_ACTIVITY_NO_ANIMATION)
        })
    }

    private fun exitSplitToFullscreen(targetPkg: String?) {
        goSystemHome()
        mainHandler.postDelayed({
            val intent = if (targetPkg.isNullOrBlank()) {
                Intent(this, MainActivity::class.java).apply {
                    flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_REORDER_TO_FRONT or Intent.FLAG_ACTIVITY_NO_ANIMATION
                }
            } else {
                packageManager.getLaunchIntentForPackage(targetPkg)?.apply {
                    flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_NO_ANIMATION
                }
            }
            intent?.let { runCatching { startActivity(it) } }
        }, 220L)
    }

    private fun adjustVolume(raise: Boolean) {
        val audio = getSystemService(Context.AUDIO_SERVICE) as AudioManager
        audio.adjustStreamVolume(AudioManager.STREAM_MUSIC, if (raise) AudioManager.ADJUST_RAISE else AudioManager.ADJUST_LOWER, AudioManager.FLAG_SHOW_UI)
    }

    private fun switchRightPane(rightPkg: String) {
        val (leftPkg, _) = LauncherPrefs.getActivePair(this)
        if (rightPkg == leftPkg && leftPkg.isNotBlank()) { swapBothPanes(); return }
        LauncherPrefs.saveActivePair(this, leftPkg, rightPkg)
        runCatching {
            startActivity(Intent(this, MainActivity::class.java).apply {
                action = MainActivity.ACTION_LAUNCH_DUAL_PAIR
                putExtra(MainActivity.EXTRA_LEFT_PKG, leftPkg)
                putExtra(MainActivity.EXTRA_RIGHT_PKG, rightPkg)
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_NO_ANIMATION)
            })
        }.onFailure { DiagLog.log("DUAL", "Không mở được cặp từ menu") }
    }

    private fun switchLeftPane(leftPkg: String) {
        val (_, rightPkg) = LauncherPrefs.getActivePair(this)
        if (leftPkg == rightPkg && rightPkg.isNotBlank()) { swapBothPanes(); return }
        LauncherPrefs.saveActivePair(this, leftPkg, rightPkg)
        runCatching {
            startActivity(Intent(this, MainActivity::class.java).apply {
                action = MainActivity.ACTION_SWITCH_LEFT_ONLY
                putExtra(MainActivity.EXTRA_LEFT_PKG, leftPkg)
                putExtra(MainActivity.EXTRA_RIGHT_PKG, rightPkg)
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_REORDER_TO_FRONT or Intent.FLAG_ACTIVITY_NO_ANIMATION)
            })
        }
    }

    private fun swapBothPanes() {
        val (leftPkg, rightPkg) = LauncherPrefs.getActivePair(this)
        if (leftPkg.isBlank() || rightPkg.isBlank() || leftPkg == rightPkg) return
        LauncherPrefs.saveActivePair(this, rightPkg, leftPkg)
        runCatching {
            startActivity(Intent(this, MainActivity::class.java).apply {
                action = MainActivity.ACTION_LAUNCH_DUAL_PAIR
                putExtra(MainActivity.EXTRA_LEFT_PKG, rightPkg)
                putExtra(MainActivity.EXTRA_RIGHT_PKG, leftPkg)
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_REORDER_TO_FRONT or Intent.FLAG_ACTIVITY_NO_ANIMATION)
            })
        }
    }
}
