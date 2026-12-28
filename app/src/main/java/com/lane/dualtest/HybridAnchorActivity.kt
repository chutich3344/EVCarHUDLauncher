package com.lane.dualtest

import android.app.Activity
import android.content.Intent
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.provider.Settings
import android.view.Gravity
import android.widget.TextView
import android.widget.Toast

/** Only a temporary right-hand window. No app identifiers accepted from intents. */
class HybridAnchorActivity : Activity() {
    private var ticket = 0L
    override fun onCreate(state: Bundle?) {
        super.onCreate(state)
        ticket = intent.getLongExtra("ticket", 0L)
        if (ticket == 0L || SplitFlow.pending?.ticket != ticket) { finish(); return }
        setContentView(TextView(this).apply {
            setBackgroundColor(0xff10141a.toInt())
            setTextColor(0xff43d4a3.toInt())
            text = "Đang mở ứng dụng…"
            gravity = Gravity.CENTER
            textSize = 17f
        })
    }
    override fun onResume() {
        super.onResume()
        val flow = SplitFlow.pending
        if (flow == null || flow.ticket != ticket) { finish(); return }
        flow.side = this
    }
    override fun onDestroy() {
        SplitFlow.pending?.let { if (it.side === this) it.side = null }
        super.onDestroy()
    }
}

/** Keep the launcher on its current side. Let Android control the divider. */
internal class SplitFlow(private val host: MainActivity) {
    companion object { var pending: SplitFlow? = null }
    var ticket = 0L
    var side: HybridAnchorActivity? = null
    private val timer = Handler(Looper.getMainLooper())
    var busy = false
        private set
    private fun log(msg: String) = DiagLog.log("SPLIT", msg)
    private fun visible() = !host.isDestroyed && !host.isFinishing &&
        host.lifecycle.currentState.isAtLeast(androidx.lifecycle.Lifecycle.State.STARTED)
    private fun resolve(pkg: String): Intent? {
        if (pkg.isBlank() || pkg == host.packageName) return null
        val pm = host.packageManager
        val query = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER).setPackage(pkg)
        val a = pm.queryIntentActivities(query, 0).firstOrNull {
            it.activityInfo.exported && it.activityInfo.enabled && it.activityInfo.packageName == pkg
        }?.activityInfo ?: return null
        return Intent.makeMainActivity(android.content.ComponentName(pkg, a.name))
    }
    fun cancel() {
        timer.removeCallbacksAndMessages(null)
        if (pending === this) pending = null
        side?.finish()
        side = null
        busy = false
    }
    private fun fail(msg: String) {
        cancel()
        log(msg)
        if (!host.isDestroyed) Toast.makeText(host, msg, Toast.LENGTH_LONG).show()
    }
    fun full(pkg: String) {
        cancel()
        val app = resolve(pkg) ?: return fail("Không tìm thấy ứng dụng. Chọn lại trong Đổi App.")
        try { host.startActivity(app.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }
        catch (e: RuntimeException) { fail("Không mở được ứng dụng · " + e.javaClass.simpleName) }
    }
    fun begin(first: String, second: String? = null) {
        if (busy) return
        val a = resolve(first) ?: return fail("Chọn lại ứng dụng đã cài trên box")
        if (first == second) return fail("Chọn hai ứng dụng khác nhau")
        val dual = second != null
        val b = if (second == null) a else resolve(second) ?: return fail("Chọn lại ứng dụng thứ hai")
        val existing = host.isInMultiWindowMode
        if (!existing && android.os.Build.VERSION.SDK_INT < 32) {
            return fail("Hãy mở EV trong chia đôi của box trước rồi thử lại")
        }
        busy = true
        ticket = SystemClock.elapsedRealtimeNanos()
        val useAnchor = dual && !existing
        val adjacent = if (useAnchor) {
            pending = this
            Intent(host, HybridAnchorActivity::class.java).putExtra("ticket", ticket)
                .addFlags(Intent.FLAG_ACTIVITY_MULTIPLE_TASK)
        } else Intent(b)
        adjacent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_LAUNCH_ADJACENT)
        log("Yêu cầu " + (if (dual) "Dual" else "Widget") + " · đã chia=$existing")
        val started = SystemClock.uptimeMillis()
        try { host.startActivity(adjacent) }
        catch (e: RuntimeException) { return fail("Không mở được cửa sổ cạnh EV · " + e.javaClass.simpleName) }
        timer.postDelayed(object : Runnable {
            override fun run() {
                if (!busy) return
                val pane = side
                val rightReady = !useAnchor || (pane != null && !pane.isFinishing &&
                    pane.isInMultiWindowMode && pane.window.decorView.width > 0)
                if (!visible() || !host.isInMultiWindowMode || !rightReady) {
                    if (SystemClock.uptimeMillis() - started >= 5500L)
                        return fail("Box chưa xác nhận chia đôi. Thử chia từ màn hình đa nhiệm của box.")
                    timer.postDelayed(this, 100L)
                    return
                }
                log("Android xác nhận nhiều cửa sổ · " + host.window.decorView.width + " px")
                if (!dual) { cancel(); return }
                if (pane != null) {
                    try { pane.startActivity(Intent(b).setFlags(0)) }
                    catch (e: RuntimeException) { return fail("Không mở được ứng dụng thứ hai") }
                    pane.finish()
                    side = null
                    pending = null
                }
                timer.postDelayed({ replaceLauncher(a) }, 420L)
            }
        }, if (existing) 600L else 120L)
    }
    private fun replaceLauncher(app: Intent) {
        if (!busy || !visible() || !host.isInMultiWindowMode)
            return fail("Màn hình chia đôi đã đóng. Kiểm tra ứng dụng trên box.")
        try {
            if (Settings.canDrawOverlays(host)) OverlayDockService.start(host, startCollapsed = true)
            host.startActivity(Intent(app).setFlags(0))
            log("Đã gửi yêu cầu thay cửa sổ EV bằng " + app.component?.packageName)
            timer.postDelayed({
                if (visible()) fail("EV vẫn ở phía trước. Thử Mở cặp lại hoặc chọn app khác.")
                else cancel()
            }, 1900L)
        } catch (e: RuntimeException) { fail("Không mở được ứng dụng thứ nhất") }
    }
}
