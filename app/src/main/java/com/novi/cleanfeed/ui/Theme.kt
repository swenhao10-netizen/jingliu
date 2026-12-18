package com.novi.cleanfeed.ui

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.Color
import com.novi.cleanfeed.rules.Rules

/** 外观设置：主题色、深浅模式、背景图、滑动隐藏栏。都是可观察状态，改了界面立刻跟着变。 */
object Theme {
    var accentArgb by mutableLongStateOf(0xFF5AC8FA)
    var mode by mutableIntStateOf(0) // 0 跟随系统 1 白天 2 黑夜
    var systemDark by mutableStateOf(true)
    var bgPath by mutableStateOf<String?>(null)
    var autoHide by mutableStateOf(true)
    /** 抖音页沉浸：背景纯黑、状态栏白字 */
    var immersive by mutableStateOf(false)

    val dark: Boolean get() = when (mode) { 1 -> false; 2 -> true; else -> systemDark }
    val accent: Color get() = Color(accentArgb.toInt())

    fun load() {
        val p = Rules.prefs
        accentArgb = p.getLong("accent", 0xFF5AC8FA)
        mode = p.getInt("themeMode", 0)
        bgPath = p.getString("bgPath", null)
        autoHide = p.getBoolean("autoHide", true)
    }

    fun save() {
        Rules.prefs.edit().putLong("accent", accentArgb).putInt("themeMode", mode)
            .putString("bgPath", bgPath).putBoolean("autoHide", autoHide).apply()
    }

    val presets = listOf(
        0xFF5AC8FA, 0xFF0A84FF, 0xFF5E5CE6, 0xFFBF5AF2, 0xFFFF375F, 0xFFFB7299,
        0xFFFF9F0A, 0xFFFFD60A, 0xFF30D158, 0xFF0B6B68, 0xFF64D2FF, 0xFFAC8E68,
    )
}
