package com.novi.cleanfeed

import androidx.compose.foundation.layout.height
import android.os.Bundle
import android.webkit.CookieManager
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.novi.cleanfeed.bili.BiliHome
import com.novi.cleanfeed.bili.BiliVideoScreen
import com.novi.cleanfeed.bili.BVideo
import com.novi.cleanfeed.douyin.DouyinPage
import com.novi.cleanfeed.douyin.LoginPage
import com.novi.cleanfeed.rules.Rules
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import com.kyant.backdrop.backdrops.layerBackdrop
import com.kyant.backdrop.backdrops.rememberLayerBackdrop
import com.novi.cleanfeed.ui.GlassBackdrop
import com.novi.cleanfeed.ui.LocalBackdrop
import com.novi.cleanfeed.ui.Txt
import com.novi.cleanfeed.ui.liquid.LiquidBottomTab
import com.novi.cleanfeed.ui.liquid.LiquidBottomTabs
import com.novi.cleanfeed.ui.Accent
import com.novi.cleanfeed.ui.AppTheme
import com.novi.cleanfeed.ui.Bar
import com.novi.cleanfeed.ui.Bg
import com.novi.cleanfeed.ui.SettingsScreen
import com.novi.cleanfeed.ui.SettingsPage
import com.novi.cleanfeed.ui.Theme
import com.novi.cleanfeed.ui.Bars
import com.novi.cleanfeed.ui.BarsScroll
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.Arrangement
import com.novi.cleanfeed.ui.Sub
import com.novi.cleanfeed.ui.ZhihuBlue
import com.novi.cleanfeed.ui.BiliPink
import com.novi.cleanfeed.ui.DouyinRed
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import com.novi.cleanfeed.zhihu.ZItem
import com.novi.cleanfeed.zhihu.ZhihuAnswerScreen
import com.novi.cleanfeed.zhihu.ZhihuHome
import com.novi.cleanfeed.zhihu.ZhihuQuestionScreen

sealed class Screen {
    data class BiliVideo(val v: BVideo) : Screen()
    data class ZQuestion(val item: ZItem) : Screen()
    data class ZAnswer(val item: ZItem) : Screen()
    data class Login(val site: Int) : Screen()
    data class Settings(val page: String) : Screen()
}

object Nav {
    val stack = mutableStateListOf<Screen>()
    fun go(s: Screen) { stack.add(s) }
    fun back(): Boolean = if (stack.isNotEmpty()) { stack.removeAt(stack.lastIndex); true } else false
}

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        Rules.init(this)
        // 闪退时把错误存下来，下次打开弹出来，方便发给我
        val crashFile = java.io.File(filesDir, "crash.txt")
        val old = Thread.getDefaultUncaughtExceptionHandler()
        Thread.setDefaultUncaughtExceptionHandler { t, e ->
            runCatching { crashFile.writeText(android.util.Log.getStackTraceString(e).take(6000)) }
            old?.uncaughtException(t, e)
        }
        if (crashFile.exists()) {
            val txt = crashFile.readText(); crashFile.delete()
            android.app.AlertDialog.Builder(this).setTitle("上次闪退了，截图发给 Hark")
                .setMessage(txt.take(1500))
                .setPositiveButton("复制") { _, _ ->
                    (getSystemService(CLIPBOARD_SERVICE) as android.content.ClipboardManager)
                        .setPrimaryClip(android.content.ClipData.newPlainText("crash", txt))
                }.setNegativeButton("关闭", null).show()
        }
        Theme.load()
        // 一打开就在后台预加载抖音，切过去不用等
        if (Rules.prefs.getBoolean("dyPreload", true)) com.novi.cleanfeed.douyin.DouyinHolder.preload(applicationContext)
        CookieManager.getInstance().setAcceptCookie(true)
        setContent {
            Theme.systemDark = androidx.compose.foundation.isSystemInDarkTheme()
            val dark = Theme.dark
            val imm = Theme.immersive
            androidx.compose.runtime.SideEffect {
                val c = androidx.core.view.WindowInsetsControllerCompat(window, window.decorView)
                c.isAppearanceLightStatusBars = !dark && !imm
                c.isAppearanceLightNavigationBars = !dark
            }
            AppTheme { Root() }
        }
    }

    override fun onPause() {
        super.onPause()
        CookieManager.getInstance().flush()
        com.novi.cleanfeed.douyin.DouyinHolder.web?.evaluateJavascript("document.querySelectorAll('video').forEach(function(v){v.pause();})", null)
    }
}

private val TABS = listOf("知乎", "B站", "抖音", "设置")
private val TAB_ICONS = listOf("知", "B", "抖", "⚙")
private val TAB_COLORS: List<androidx.compose.ui.graphics.Color> get() = listOf(ZhihuBlue, BiliPink, DouyinRed, Accent)

@Composable
fun Root() {
    var tab by rememberSaveable { mutableIntStateOf(Rules.prefs.getInt("lastTab", 1)) }
    BackHandler(enabled = Nav.stack.isNotEmpty()) { Nav.back() }
    val backdrop = rememberLayerBackdrop()
    CompositionLocalProvider(LocalBackdrop provides backdrop) {
        Box(Modifier.fillMaxSize()) {
            // 玻璃透过去看到的那层：渐变光斑背景
            GlassBackdrop(Modifier.layerBackdrop(backdrop))
            androidx.compose.runtime.SideEffect { Theme.immersive = tab == 2 }
            // 不在抖音页时把抖音停掉、静音，回来再放
            androidx.compose.runtime.LaunchedEffect(tab) { com.novi.cleanfeed.douyin.DouyinHolder.setActive(tab == 2) }
            Column(Modifier.fillMaxSize().then(if (tab == 2) Modifier else Modifier.statusBarsPadding())) {
                Box(Modifier.weight(1f).fillMaxWidth().then(if (tab == 2) Modifier.navigationBarsPadding().padding(bottom = com.novi.cleanfeed.ui.TAB_BAR_SPACE) else Modifier).nestedScroll(BarsScroll)) {
                    when (tab) {
                        0 -> ZhihuHome()
                        1 -> BiliHome()
                        2 -> DouyinPage()
                        else -> SettingsScreen()
                    }
                }
            }
            // 深色磨砂悬浮底栏：所有页面同一个样式
            androidx.compose.animation.AnimatedVisibility(
                visible = tab >= 2 || Bars.shown,
                enter = androidx.compose.animation.slideInVertically { it } + androidx.compose.animation.fadeIn(),
                exit = androidx.compose.animation.slideOutVertically { it } + androidx.compose.animation.fadeOut(),
                modifier = Modifier.align(Alignment.BottomCenter),
            ) {
                com.novi.cleanfeed.ui.FloatingTabBar(TABS, tab) { tab = it; Bars.visible = true; Rules.prefs.edit().putInt("lastTab", it).apply() }
            }
            // 二级页面盖在上面，返回键退出
            Nav.stack.lastOrNull()?.let { s ->
                Box(Modifier.fillMaxSize()) {
                    GlassBackdrop()
                    Box(Modifier.fillMaxSize().statusBarsPadding().navigationBarsPadding()) {
                        when (s) {
                            is Screen.BiliVideo -> BiliVideoScreen(s.v)
                            is Screen.ZQuestion -> ZhihuQuestionScreen(s.item)
                            is Screen.ZAnswer -> ZhihuAnswerScreen(s.item)
                            is Screen.Login -> LoginPage(s.site)
                    is Screen.Settings -> SettingsPage(s.page)
                        }
                    }
                }
            }
        }
    }
}
