package com.novi.cleanfeed.ui

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import com.novi.cleanfeed.rules.Rules

/** 外观设置：主题色、深浅模式、背景图、滑动隐藏栏。都是可观察状态，改了界面立刻跟着变。 */
object Theme {
    /** 当前配色：中国传统色 16 套之一（背景/文本/主色/强调/辅助） */
    var paletteIdx by mutableIntStateOf(0)
    var mode by mutableIntStateOf(0) // 0 跟随系统 1 白天 2 黑夜
    var systemDark by mutableStateOf(true)
    var bgPath by mutableStateOf<String?>(null)
    var autoHide by mutableStateOf(true)
    /** 抖音页沉浸：背景纯黑、状态栏白字 */
    var immersive by mutableStateOf(false)

    val dark: Boolean get() = when (mode) { 1 -> false; 2 -> true; else -> systemDark }
    val palette: Palette get() = palettes[paletteIdx.coerceIn(0, palettes.size - 1)]
    val accent: Color get() = palette.primary(dark)

    fun load() {
        val p = Rules.prefs
        paletteIdx = p.getInt("palette", 0)
        mode = p.getInt("themeMode", 0)
        bgPath = p.getString("bgPath", null)
        autoHide = p.getBoolean("autoHide", true)
    }

    fun save() {
        Rules.prefs.edit().putInt("palette", paletteIdx).putInt("themeMode", mode)
            .putString("bgPath", bgPath).putBoolean("autoHide", autoHide).apply()
    }

    val palettes = listOf(
        Palette("青出于蓝", listOf(0xFFF7F4ED, 0xFF2B333E, 0xFF1661AB, 0xFF1772B4, 0xFF2775B6)),
        Palette("落红有情", listOf(0xFFFBECDE, 0xFF80766E, 0xFFF0ADA0, 0xFFCE5777, 0xFFF34718)),
        Palette("水绿相宜", listOf(0xFFEEF7F2, 0xFF314A43, 0xFF579572, 0xFF1BA784, 0xFF22A2C3)),
        Palette("白立五色", listOf(0xFFF1F0ED, 0xFF2F2F35, 0xFF1661AB, 0xFFF43E06, 0xFFFCC307)),
        Palette("宫墙丹黄", listOf(0xFFF7F4ED, 0xFF483332, 0xFFED5126, 0xFFFCC307, 0xFF5BAE23)),
        Palette("江山青绿", listOf(0xFFF7F4ED, 0xFF617172, 0xFFB9DEC9, 0xFF2C9678, 0xFF1661AB)),
        Palette("烟霞桃绛", listOf(0xFFE2E1E4, 0xFF80766E, 0xFFF0ADA0, 0xFFEA517F, 0xFFEE2C79)),
        Palette("霁雪岚青", listOf(0xFFD8E3E7, 0xFF5E616D, 0xFF2775B6, 0xFF22A2C3, 0xFF158BB8)),
        Palette("春融", listOf(0xFFEEF7F2, 0xFFCAD3C3, 0xFF55BB8A, 0xFFFBA414, 0xFFEA517F)),
        Palette("秋实", listOf(0xFFF7F4ED, 0xFFDE7622, 0xFFBEC936, 0xFFF34718, 0xFF4D4030)),
        Palette("冬夜", listOf(0xFFF1F0ED, 0xFF5E616D, 0xFF2E317C, 0xFF1661AB, 0xFF1E131D)),
        Palette("霜叶丹砂", listOf(0xFFF1F0ED, 0xFF80766E, 0xFFBE7E4A, 0xFFED5126, 0xFFF43E06)),
        Palette("国潮金朱", listOf(0xFFF7F4ED, 0xFF2F2F35, 0xFFFFD111, 0xFFF43E06, 0xFF4D1018)),
        Palette("青瓷雾岚", listOf(0xFFD8E3E7, 0xFF617172, 0xFF92B3A5, 0xFF22A2C3, 0xFF5E616D)),
        Palette("山茶暖棕", listOf(0xFFFBECDE, 0xFF4F4032, 0xFFBE7E4A, 0xFFCF7543, 0xFF5C1E19)),
        Palette("海棠绛紫", listOf(0xFFE2E1E4, 0xFF4F383E, 0xFFF03752, 0xFFAD6598, 0xFF1E131D)),
    )
}

/** 五色：0 背景 1 文本 2 主色 3 强调 4 辅助。深色模式由文本色压暗做底。 */
class Palette(val name: String, val argb: List<Long>) {
    val c: List<Color> = argb.map { Color(it.toInt()) }
    private fun mix(a: Color, b: Color, t: Float) = androidx.compose.ui.graphics.lerp(a, b, t)
    private fun lift(x: Color, dark: Boolean) = if (dark && x.luminance() < 0.22f) mix(x, Color.White, 0.42f) else x
    fun primary(dark: Boolean) = lift(c[2], dark)
    fun accent(dark: Boolean) = lift(c[3], dark)
    fun base(dark: Boolean) = if (dark) mix(c[1], Color.Black, 0.74f) else c[0]
    fun ink(dark: Boolean) = if (dark) mix(c[0], Color.White, 0.2f) else c[1]
}
