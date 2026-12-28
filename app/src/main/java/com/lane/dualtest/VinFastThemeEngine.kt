package com.lane.dualtest

import android.content.Context
import android.graphics.Color
import android.graphics.drawable.GradientDrawable
import android.view.View
import android.view.ViewGroup
import android.widget.ArrayAdapter
import android.widget.TextView

data class VinFastTheme(
    val index: Int,
    val name: String,
    val swatchColor: Int,
    val isLight: Boolean,
    val bg: Int,
    val topBar: Int,
    val glassCard: Int,
    val glassAlt: Int,
    val border: Int,
    val textPrimary: Int,
    val textSecondary: Int,
    val accent: Int,
    val onAccent: Int,
    val success: Int,
    val warning: Int,
    val danger: Int
)

class ThemedSpinnerAdapter<T>(
    context: Context,
    items: List<T>,
    private val themeProvider: () -> VinFastTheme
) : ArrayAdapter<T>(context, android.R.layout.simple_spinner_item, items) {

    init {
        setDropDownViewResource(android.R.layout.simple_spinner_dropdown_item)
    }

    override fun getView(position: Int, convertView: View?, parent: ViewGroup): View {
        val v = super.getView(position, convertView, parent)
        val t = themeProvider()
        (v as? TextView)?.apply { setTextColor(t.textPrimary); textSize = 12f }
        return v
    }

    override fun getDropDownView(position: Int, convertView: View?, parent: ViewGroup): View {
        val v = super.getDropDownView(position, convertView, parent)
        val t = themeProvider()
        v.setBackgroundColor(t.topBar)
        (v as? TextView)?.apply { setTextColor(t.textPrimary); textSize = 12f }
        return v
    }
}

object VinFastThemeEngine {
    val THEMES: List<VinFastTheme> = listOf(
        VinFastTheme(
            0, "Trắng Ngọc Trai", 0xFFF1F3F2.toInt(), true,
            bg = 0xFFEAF0F5.toInt(), topBar = 0xF5FFFFFF.toInt(),
            glassCard = 0xE6FFFFFF.toInt(), glassAlt = 0xFFDDE5EE.toInt(), border = 0xFFCBD5E1.toInt(),
            textPrimary = 0xFF15191B.toInt(), textSecondary = 0xFF59636A.toInt(),
            accent = 0xFF1A6AA8.toInt(), onAccent = Color.WHITE,
            success = 0xFF059669.toInt(), warning = 0xFFD97706.toInt(), danger = 0xFFDC2626.toInt()
        ),
        VinFastTheme(
            1, "Đen Huyền Bí", 0xFF1A1E24.toInt(), false,
            bg = 0xFF101214.toInt(), topBar = 0xEB181C22.toInt(),
            glassCard = 0xDE20252D.toInt(), glassAlt = 0xFF2A313C.toInt(), border = 0x38FFFFFF,
            textPrimary = 0xFFF4F6F6.toInt(), textSecondary = 0xFFA8B0B4.toInt(),
            accent = 0xFF3DBE8B.toInt(), onAccent = 0xFF08130E.toInt(),
            success = 0xFF3DBE8B.toInt(), warning = 0xFFF59E0B.toInt(), danger = 0xFFEF4444.toInt()
        ),
        VinFastTheme(
            2, "Vàng Mùa Hè", 0xFFF2DF93.toInt(), true,
            bg = 0xFFF5E9B8.toInt(), topBar = 0xF5FFFDF2.toInt(),
            glassCard = 0xEBFFFBEB.toInt(), glassAlt = 0xFFECE0AE.toInt(), border = 0xFFD9C77E.toInt(),
            textPrimary = 0xFF241D07.toInt(), textSecondary = 0xFF66592A.toInt(),
            accent = 0xFF8A5A00.toInt(), onAccent = Color.WHITE,
            success = 0xFF059669.toInt(), warning = 0xFFB45309.toInt(), danger = 0xFFDC2626.toInt()
        ),
        VinFastTheme(
            3, "Đỏ Mận", 0xFF6A1629.toInt(), false,
            bg = 0xFF2D0A13.toInt(), topBar = 0xEB3B0D18.toInt(),
            glassCard = 0xDE4C1220.toInt(), glassAlt = 0xFF62192A.toInt(), border = 0x44F5C76B,
            textPrimary = 0xFFFFF4F2.toInt(), textSecondary = 0xFFE2B5BB.toInt(),
            accent = 0xFFF5C76B.toInt(), onAccent = 0xFF2A0A05.toInt(),
            success = 0xFF4ADE80.toInt(), warning = 0xFFFBBF24.toInt(), danger = 0xFFFF5A5F.toInt()
        ),
        VinFastTheme(
            4, "Xanh Dương Nhạt", 0xFFA9D2E8.toInt(), true,
            bg = 0xFFC5E1F0.toInt(), topBar = 0xF5F4FAFE.toInt(),
            glassCard = 0xEBF4FAFE.toInt(), glassAlt = 0xFFD4E8F5.toInt(), border = 0xFF9AC5DD.toInt(),
            textPrimary = 0xFF0B2331.toInt(), textSecondary = 0xFF38535F.toInt(),
            accent = 0xFF0B5480.toInt(), onAccent = Color.WHITE,
            success = 0xFF059669.toInt(), warning = 0xFFD97706.toInt(), danger = 0xFFDC2626.toInt()
        ),
        VinFastTheme(
            5, "Xanh Rừng Sâu", 0xFF1E4B39.toInt(), false,
            bg = 0xFF0E261E.toInt(), topBar = 0xEB13322A.toInt(),
            glassCard = 0xDE193F34.toInt(), glassAlt = 0xFF235244.toInt(), border = 0x44F0C860,
            textPrimary = 0xFFEFF6F1.toInt(), textSecondary = 0xFFABC7BA.toInt(),
            accent = 0xFFF0C860.toInt(), onAccent = 0xFF1B1605.toInt(),
            success = 0xFF4ADE80.toInt(), warning = 0xFFFBBF24.toInt(), danger = 0xFFFF5A5F.toInt()
        ),
        VinFastTheme(
            6, "Xám Xi Măng", 0xFF5A6572.toInt(), false,
            bg = 0xFF1D232A.toInt(), topBar = 0xEB252C35.toInt(),
            glassCard = 0xDE2D3640.toInt(), glassAlt = 0xFF3A4552.toInt(), border = 0x4438BDF8,
            textPrimary = 0xFFF8FAFC.toInt(), textSecondary = 0xFFB6C2CF.toInt(),
            accent = 0xFF38BDF8.toInt(), onAccent = 0xFF071B29.toInt(),
            success = 0xFF34D399.toInt(), warning = 0xFFF59E0B.toInt(), danger = 0xFFF87171.toInt()
        ),
        VinFastTheme(
            7, "Xanh VinFast", 0xFF1464F4.toInt(), false,
            bg = 0xFF09152B.toInt(), topBar = 0xEB0E1F3D.toInt(),
            glassCard = 0xDE132A52.toInt(), glassAlt = 0xFF1B3A6E.toInt(), border = 0x4460A5FA,
            textPrimary = 0xFFF8FAFC.toInt(), textSecondary = 0xFF93B4E0.toInt(),
            accent = 0xFF60A5FA.toInt(), onAccent = 0xFF061529.toInt(),
            success = 0xFF34D399.toInt(), warning = 0xFFFBBF24.toInt(), danger = 0xFFF87171.toInt()
        ),
        VinFastTheme(
            8, "Cam Hoàng Hôn", 0xFFE86A24.toInt(), false,
            bg = 0xFF21130C.toInt(), topBar = 0xEB2E1A11.toInt(),
            glassCard = 0xDE3B2216.toInt(), glassAlt = 0xFF4F2E1E.toInt(), border = 0x44FB923C,
            textPrimary = 0xFFFFF7ED.toInt(), textSecondary = 0xFFE2B89B.toInt(),
            accent = 0xFFFB923C.toInt(), onAccent = 0xFF1C0C04.toInt(),
            success = 0xFF4ADE80.toInt(), warning = 0xFFFACC15.toInt(), danger = 0xFFEF4444.toInt()
        ),
        VinFastTheme(
            9, "Xanh Bạc Hà", 0xFF8CD6C3.toInt(), true,
            bg = 0xFFD9F2EA.toInt(), topBar = 0xF5F2FBF8.toInt(),
            glassCard = 0xEBF2FBF8.toInt(), glassAlt = 0xFFC3E8DC.toInt(), border = 0xFF8CCAB7.toInt(),
            textPrimary = 0xFF0A2922.toInt(), textSecondary = 0xFF356358.toInt(),
            accent = 0xFF0D7A62.toInt(), onAccent = Color.WHITE,
            success = 0xFF059669.toInt(), warning = 0xFFD97706.toInt(), danger = 0xFFDC2626.toInt()
        )
    )

    fun current(context: Context): VinFastTheme {
        val idx = LauncherPrefs.getThemeIndex(context)
        return THEMES.getOrElse(idx) { THEMES[1] }
    }

    fun rounded(density: Float, fillColor: Int, radiusDp: Int, strokeColor: Int? = null, strokeDp: Int = 1): GradientDrawable {
        return GradientDrawable().apply {
            shape = GradientDrawable.RECTANGLE
            setColor(fillColor)
            cornerRadius = radiusDp * density
            if (strokeColor != null) setStroke((strokeDp * density).toInt().coerceAtLeast(1), strokeColor)
        }
    }

    fun circle(density: Float, fillColor: Int, strokeColor: Int? = null, strokeDp: Int = 2): GradientDrawable {
        return GradientDrawable().apply {
            shape = GradientDrawable.OVAL
            setColor(fillColor)
            if (strokeColor != null) setStroke((strokeDp * density).toInt().coerceAtLeast(1), strokeColor)
        }
    }
}
