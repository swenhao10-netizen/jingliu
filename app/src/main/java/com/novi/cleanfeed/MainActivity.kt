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
            Column(Modifier.fillMaxSize().then(if (tab == 2) Modifier else Modifier.statusBarsPadding())) {
                Box(Modifier.weight(1f).fillMaxWidth().nestedScroll(BarsScroll)) {
                    when (tab) {
                        0 -> ZhihuHome()
                        1 -> BiliHome()
                        2 -> DouyinPage()
                        else -> SettingsScreen()
                    }
                }
                // 抖音页：贴底纯黑窄条，视频接在上面（像手机抖音）
                if (tab == 2) Row(
                    Modifier.fillMaxWidth().background(androidx.compose.ui.graphics.Color.Black).navigationBarsPadding().height(50.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    TABS.forEachIndexed { i, name ->
                        Column(
                            Modifier.weight(1f).fillMaxHeight().clickable { tab = i; Bars.visible = true; Rules.prefs.edit().putInt("lastTab", i).apply() },
                            horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center,
                        ) {
                            Text(TAB_ICONS[i], color = if (i == tab) androidx.compose.ui.graphics.Color.White else androidx.compose.ui.graphics.Color(0x99FFFFFF), fontSize = 15.sp, fontWeight = FontWeight.Bold)
                            Text(name, color = if (i == tab) androidx.compose.ui.graphics.Color.White else androidx.compose.ui.graphics.Color(0x99FFFFFF), fontSize = 10.sp)
                        }
                    }
                }
            }
            // 液态玻璃胶囊底栏（知行同款），浮在内容上
            val selState = rememberUpdatedState(tab)
            val sel = remember { { selState.value } }
            androidx.compose.animation.AnimatedVisibility(
                visible = tab != 2 && (Bars.shown || tab == 3),
                enter = androidx.compose.animation.slideInVertically { it } + androidx.compose.animation.fadeIn(),
                exit = androidx.compose.animation.slideOutVertically { it } + androidx.compose.animation.fadeOut(),
                modifier = Modifier.align(Alignment.BottomCenter),
            ) {
            Box(Modifier.fillMaxWidth().navigationBarsPadding().padding(start = 20.dp, end = 20.dp, bottom = 8.dp)) {
                LiquidBottomTabs(
                    selectedTabIndex = sel,
                    onTabSelected = { tab = it; Bars.visible = true; Rules.prefs.edit().putInt("lastTab", it).apply() },
                    backdrop = backdrop,
                    tabsCount = TABS.size,
                    accentColor = TAB_COLORS[tab],
                    isLightTheme = false,
                ) {
                    TABS.forEachIndexed { i, name ->
                        LiquidBottomTab(onClick = { tab = i; Rules.prefs.edit().putInt("lastTab", i).apply() }) {
                            Text(TAB_ICONS[i], color = if (i == tab) TAB_COLORS[i] else Txt, fontSize = 17.sp, fontWeight = FontWeight.Bold)
                            Text(name, color = if (i == tab) TAB_COLORS[i] else Txt, fontSize = 11.sp)
                        }
                    }
                }
            }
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
