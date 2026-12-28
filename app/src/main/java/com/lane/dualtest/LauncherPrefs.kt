package com.lane.dualtest

import android.content.Context
import android.content.Intent
import android.graphics.drawable.Drawable

data class AppEntry(
    val label: String,
    val packageName: String,
    val isWeb: Boolean = false,
    val incompatibleReason: String? = null
) {
    override fun toString(): String = if (isWeb) "$label (Web)" else "$label ($packageName)"

    fun shortLabel(maxLen: Int = 12): String =
        if (label.length <= maxLen) label else label.take(maxLen - 1) + "…"

    fun loadIcon(context: Context): Drawable? {
        if (isWeb) return null
        return runCatching { context.packageManager.getApplicationIcon(packageName) }.getOrNull()
    }
}

object LauncherPrefs {
    private const val PREF_NAME = "evlauncher_v34_prefs"

    const val WEB_MAP = "web://map"
    const val WEB_YT = "web://youtube"
    const val WEB_GMAPS = "web://gmaps"

    const val WIDGET_TRAFFIC = "traffic"
    const val WIDGET_LUNAR = "lunar"
    const val WIDGET_WEATHER = "weather"
    const val WIDGET_MUSIC = "music"
    const val WIDGET_THERMAL = "thermal"

    val ALL_WIDGETS = listOf(
        WIDGET_TRAFFIC to "Cảnh báo giao thông (Waze / GOFA)",
        WIDGET_LUNAR to "Tờ Lịch Âm (Lịch Block)",
        WIDGET_WEATHER to "Thời tiết nhanh",
        WIDGET_MUSIC to "Nhạc (MediaSession)",
        WIDGET_THERMAL to "Nhiệt độ Box"
    )

    const val SRC_AUTO = "auto"
    const val SRC_WAZE = "waze"
    const val SRC_GOFA = "gofa"
    const val SRC_GPS = "gps"

    const val TRAFFIC_OPT1_BIG = 0
    const val TRAFFIC_OPT2_NAV = 1
    const val TRAFFIC_OPT3_HUD = 2

    const val DIVIDER_SPRING = "spring"
    const val DIVIDER_GLOW = "glow"
    const val DIVIDER_SNAP = "snap"
    const val DIVIDER_MINIMAL = "minimal"

    const val SWC_SLOT_NEXT1 = "swc_next_1"
    const val SWC_SLOT_PREV1 = "swc_prev_1"
    const val SWC_SLOT_NEXT2 = "swc_next_2"
    const val SWC_SLOT_PREV2 = "swc_prev_2"

    const val DEFAULT_MAP_URL = "https://www.google.com/maps/@10.7950,106.7350,15z"

    private val priorityHints = listOf(
        "vietmap", "waze", "gofa", "maps", "revanced", "youtube", "spotify", "zing", "chrome"
    )

    private val incompatibleKeywords = listOf(
        "com.android.settings" to "Cài đặt hệ thống khóa chia khung trên ROM Carlinkit",
        "camera" to "Ứng dụng Camera yêu cầu phần cứng toàn màn hình",
        "dashcam" to "Ứng dụng Dashcam không phù hợp chạy nhúng trên Home",
        "vneid" to "Ứng dụng định danh chặn chế độ đa cửa sổ (FLAG_SECURE)",
        "bank" to "Ứng dụng ngân hàng chặn đa nhiệm vì bảo mật",
        "tiktok" to "Ứng dụng video dọc gây vỡ bố cục ngang trên màn xe",
        "documentsui" to "Trình quản lý tệp không phù hợp thao tác khi lái xe"
    )

    private fun prefs(context: Context) = context.getSharedPreferences(PREF_NAME, Context.MODE_PRIVATE)

    fun queryInstalledApps(context: Context): List<AppEntry> {
        val pm = context.packageManager
        val mainIntent = Intent(Intent.ACTION_MAIN, null).apply { addCategory(Intent.CATEGORY_LAUNCHER) }
        return pm.queryIntentActivities(mainIntent, 0)
            .map { info ->
                val pkg = info.activityInfo.packageName
                val lbl = info.loadLabel(pm).toString()
                val low = pkg.lowercase()
                val reason = incompatibleKeywords.firstOrNull { (k, _) -> low.contains(k) }?.second
                AppEntry(label = lbl, packageName = pkg, isWeb = false, incompatibleReason = reason)
            }
            .filter { it.packageName != context.packageName }
            .distinctBy { it.packageName }
            .sortedBy { it.label.lowercase() }
    }

    fun builtInWebApps(): List<AppEntry> = listOf(
        AppEntry("Bản đồ Web (3D / Tùy chỉnh)", WEB_MAP, isWeb = true),
        AppEntry("YouTube Web", WEB_YT, isWeb = true),
        AppEntry("Google Maps Web", WEB_GMAPS, isWeb = true)
    )

    fun getThemeIndex(context: Context): Int = prefs(context).getInt("vf_theme_idx", 1).coerceIn(0, 9)
    fun setThemeIndex(context: Context, idx: Int) = prefs(context).edit().putInt("vf_theme_idx", idx.coerceIn(0, 9)).apply()

    fun getDividerEffect(context: Context): String = prefs(context).getString("divider_fx", DIVIDER_SPRING) ?: DIVIDER_SPRING
    fun setDividerEffect(context: Context, fx: String) = prefs(context).edit().putString("divider_fx", fx).apply()

    // Phím nổi (Quick Ball)
    fun getBallOpacityPct(context: Context): Int = prefs(context).getInt("ball_opacity", 55).coerceIn(25, 100)
    fun setBallOpacityPct(context: Context, pct: Int) = prefs(context).edit().putInt("ball_opacity", pct.coerceIn(25, 100)).apply()
    fun isBallCircleStyle(context: Context): Boolean = prefs(context).getString("ball_style", "edge") != "edge"
    fun setBallCircleStyle(context: Context, circle: Boolean) = prefs(context).edit().putString("ball_style", if (circle) "circle" else "edge").apply()
    fun isBallOnRight(context: Context): Boolean = prefs(context).getString("ball_side", "left") == "right"
    fun setBallOnRight(context: Context, right: Boolean) = prefs(context).edit().putString("ball_side", if (right) "right" else "left").apply()
    fun getBallY(context: Context): Int = prefs(context).getInt("ball_y", 0)
    fun saveBallY(context: Context, y: Int) = prefs(context).edit().putInt("ball_y", y).apply()

    // Menubar Dock Shortcuts
    fun isDockItemVisible(context: Context, key: String, defaultVal: Boolean): Boolean =
        prefs(context).getBoolean("dock_item_$key", defaultVal)
    fun setDockItemVisible(context: Context, key: String, visible: Boolean) =
        prefs(context).edit().putBoolean("dock_item_$key", visible).apply()

    // Home Configuration (Anti-Duplicate Widgets)
    fun getHomeMainApp(context: Context): String = prefs(context).getString("home_main_app", WEB_MAP) ?: WEB_MAP
    fun setHomeMainApp(context: Context, id: String) = prefs(context).edit().putString("home_main_app", id).apply()

    fun getHomeWidgetTop(context: Context): String = prefs(context).getString("home_w_top", WIDGET_TRAFFIC) ?: WIDGET_TRAFFIC
    fun getHomeWidgetBottom(context: Context): String = prefs(context).getString("home_w_bot", WIDGET_LUNAR) ?: WIDGET_LUNAR

    fun setHomeWidgetTop(context: Context, w: String) {
        val oldTop = getHomeWidgetTop(context)
        val oldBot = getHomeWidgetBottom(context)
        val ed = prefs(context).edit().putString("home_w_top", w)
        if (w == oldBot) ed.putString("home_w_bot", oldTop)
        ed.apply()
    }

    fun setHomeWidgetBottom(context: Context, w: String) {
        val oldTop = getHomeWidgetTop(context)
        val oldBot = getHomeWidgetBottom(context)
        val ed = prefs(context).edit().putString("home_w_bot", w)
        if (w == oldTop) ed.putString("home_w_top", oldBot)
        ed.apply()
    }

    fun cycleWidget(context: Context, isTop: Boolean) {
        val cur = if (isTop) getHomeWidgetTop(context) else getHomeWidgetBottom(context)
        val other = if (isTop) getHomeWidgetBottom(context) else getHomeWidgetTop(context)
        val ids = ALL_WIDGETS.map { it.first }
        var idx = ids.indexOf(cur).coerceAtLeast(0)
        var next = ids[(idx + 1) % ids.size]
        if (next == other) next = ids[(idx + 2) % ids.size]
        if (isTop) prefs(context).edit().putString("home_w_top", next).apply()
        else prefs(context).edit().putString("home_w_bot", next).apply()
    }

    // Traffic Alert Source & Style
    fun getTrafficSource(context: Context): String = prefs(context).getString("traffic_src", SRC_AUTO) ?: SRC_AUTO
    fun setTrafficSource(context: Context, src: String) = prefs(context).edit().putString("traffic_src", src).apply()

    fun getTrafficStyle(context: Context): Int = prefs(context).getInt("traffic_style", TRAFFIC_OPT1_BIG).coerceIn(0, 2)
    fun setTrafficStyle(context: Context, style: Int) = prefs(context).edit().putInt("traffic_style", style.coerceIn(0, 2)).apply()

    fun getWazeHost(context: Context): String = prefs(context).getString("waze_host", "") ?: ""
    fun setWazeHost(context: Context, host: String) = prefs(context).edit().putString("waze_host", host).apply()

    fun isAutoWakeWaze(context: Context): Boolean = prefs(context).getBoolean("auto_wake_waze", true)
    fun setAutoWakeWaze(context: Context, on: Boolean) = prefs(context).edit().putBoolean("auto_wake_waze", on).apply()

    // Dual Native Pair & Pinned 6 Apps
    fun getPinnedPackages(context: Context, installed: List<AppEntry>): List<String> {
        val raw = prefs(context).getString("pinned_pkgs", null)
        val valid = installed.map { it.packageName }.toSet()
        if (!raw.isNullOrBlank()) {
            val saved = raw.split("|").filter { it.isNotBlank() && it in valid }
            if (saved.isNotEmpty()) return saved.take(6)
        }
        val auto = mutableListOf<String>()
        for (h in priorityHints) {
            val m = installed.firstOrNull { app ->
                app.packageName !in auto && app.incompatibleReason == null && (
                    app.packageName.contains(h, true) || app.label.contains(h, true)
                )
            }
            if (m != null) auto.add(m.packageName)
            if (auto.size >= 6) break
        }
        for (app in installed) {
            if (auto.size >= 6) break
            if (app.packageName !in auto && app.incompatibleReason == null) auto.add(app.packageName)
        }
        return auto
    }

    fun savePinnedPackages(context: Context, pkgs: List<String>) =
        prefs(context).edit().putString("pinned_pkgs", pkgs.take(6).joinToString("|")).apply()

    fun getActivePair(context: Context): Pair<String, String> {
        val p = prefs(context)
        return (p.getString("dual_left", "") ?: "") to (p.getString("dual_right", "") ?: "")
    }

    fun saveActivePair(context: Context, leftPkg: String, rightPkg: String) {
        prefs(context).edit().putString("dual_left", leftPkg).putString("dual_right", rightPkg).apply()
    }

    fun isFahrenheit(context: Context): Boolean = prefs(context).getBoolean("use_fahrenheit", false)
    fun setFahrenheit(context: Context, f: Boolean) = prefs(context).edit().putBoolean("use_fahrenheit", f).apply()

    fun getCustomMapUrl(context: Context): String =
        prefs(context).getString("custom_map_url", DEFAULT_MAP_URL)?.ifBlank { DEFAULT_MAP_URL } ?: DEFAULT_MAP_URL
    fun setCustomMapUrl(context: Context, url: String) =
        prefs(context).edit().putString("custom_map_url", url.trim().ifBlank { DEFAULT_MAP_URL }).apply()

    // Steering Wheel Control
    fun isSwcEnabled(context: Context): Boolean = prefs(context).getBoolean("swc_enabled", true)
    fun setSwcEnabled(context: Context, on: Boolean) = prefs(context).edit().putBoolean("swc_enabled", on).apply()
    fun getSwcDelayMs(context: Context): Long = prefs(context).getLong("swc_delay", 380L).coerceIn(250L, 600L)
    fun setSwcDelayMs(context: Context, ms: Long) = prefs(context).edit().putLong("swc_delay", ms.coerceIn(250L, 600L)).apply()
    fun getSwcAction(context: Context, slot: String, def: SwcAction): SwcAction {
        val raw = prefs(context).getString(slot, def.name)
        return SwcAction.entries.firstOrNull { it.name == raw } ?: def
    }
    fun saveSwcAction(context: Context, slot: String, action: SwcAction) =
        prefs(context).edit().putString(slot, action.name).apply()
}
