package com.novi.cleanfeed.douyin

import android.annotation.SuppressLint
import android.content.Context
import android.graphics.Bitmap
import android.view.ViewGroup
import android.webkit.CookieManager
import android.webkit.JavascriptInterface
import android.webkit.WebChromeClient
import android.webkit.WebResourceRequest
import android.webkit.WebView
import android.webkit.WebViewClient
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Text
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import com.novi.cleanfeed.Nav
import com.novi.cleanfeed.bili.BiliState
import com.novi.cleanfeed.net.DESKTOP_UA
import com.novi.cleanfeed.rules.Rules
import com.novi.cleanfeed.ui.Accent
import com.novi.cleanfeed.ui.Sub
import com.novi.cleanfeed.zhihu.ZhihuState
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch

/** 电脑版网页 + cf.js（压成手机布局、屏蔽词、抖音自动跳过）。 */
@SuppressLint("SetJavaScriptEnabled")
fun makeWeb(ctx: Context, site: String): WebView = WebView(ctx).apply {
    layoutParams = ViewGroup.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT)
    setBackgroundColor(android.graphics.Color.BLACK)
    val s = settings
    s.javaScriptEnabled = true
    s.domStorageEnabled = true
    s.databaseEnabled = true
    s.mediaPlaybackRequiresUserGesture = false
    s.userAgentString = DESKTOP_UA
    s.useWideViewPort = true
    s.loadWithOverviewMode = false
    s.builtInZoomControls = true
    s.displayZoomControls = false
    CookieManager.getInstance().setAcceptThirdPartyCookies(this, true)
    val js = ctx.assets.open("cf.js").bufferedReader().readText()
    addJavascriptInterface(object {
        @JavascriptInterface fun onBlocked(siteName: String, why: String, snippet: String) { Rules.record(site, why, snippet) }
        @JavascriptInterface fun toast(msg: String) { post { Toast.makeText(ctx, msg, Toast.LENGTH_SHORT).show() } }
    }, "CleanFeed")
    fun inject(v: WebView) {
        // 同一页面只注入一次完整脚本；之后只在设置变化时调用 __cfReload
        v.evaluateJavascript("window.__cf=${Rules.webConfigJson()};if(!window.__cfLoaded){window.__cfLoaded=1;$js}", null)
        if (site == "抖音" && Rules.prefs.getBoolean("dyUnmute", true) && DouyinHolder.active) v.evaluateJavascript(UNMUTE_JS, null)
        if (site == "抖音" && !DouyinHolder.active) v.evaluateJavascript("document.querySelectorAll('video').forEach(function(x){x.muted=true;x.pause();})", null)
    }
    webViewClient = object : WebViewClient() {
        override fun shouldOverrideUrlLoading(view: WebView, req: WebResourceRequest): Boolean {
            val u = req.url.toString()
            return !(u.startsWith("http://") || u.startsWith("https://")) // 拦掉跳转 App 的 scheme
        }
        // 拦掉统计、监控、日志上报，少跑很多请求
        override fun shouldInterceptRequest(view: WebView, req: WebResourceRequest): android.webkit.WebResourceResponse? {
            val h = req.url.host ?: return null
            if (BLOCK_HOSTS.any { h == it || h.endsWith(".$it") } || BLOCK_PARTS.any { h.contains(it) }) {
                return android.webkit.WebResourceResponse("text/plain", "utf-8", 204, "No Content", emptyMap(), java.io.ByteArrayInputStream(ByteArray(0)))
            }
            return null
        }
        override fun onPageCommitVisible(view: WebView, url: String?) { inject(view) }
        override fun onPageFinished(view: WebView, url: String?) {
            inject(view); CookieManager.getInstance().flush()
            // 抖音首页会跳到“精选”，自动拉回“推荐”（刷视频那页），只拉两次防死循环
            if (site == "抖音" && url != null && url.contains("/jingxuan") && DouyinHolder.bounced < 2) {
                DouyinHolder.bounced++
                view.loadUrl(DOUYIN_HOME)
            }
        }
    }
    webChromeClient = WebChromeClient()
    s.cacheMode = android.webkit.WebSettings.LOAD_DEFAULT
}

const val DOUYIN_HOME = "https://www.douyin.com/?recommend=1"

object DouyinHolder {
    var web: WebView? = null
    var bounced = 0

    @Volatile var active = false
        private set
    fun activate(on: Boolean) {
        active = on
        val w = web ?: return
        if (on) {
            w.onResume()
            val unmute = if (Rules.prefs.getBoolean("dyUnmute", true)) "v.muted=false;" else ""
            w.evaluateJavascript("window.__cfBg=0;var v=document.querySelector('[data-e2e=\"feed-active-video\"] video');if(v){" + unmute + "v.play&&v.play();}", null)
        } else {
            w.evaluateJavascript("window.__cfBg=1;document.querySelectorAll('video').forEach(function(v){v.muted=true;v.pause();});", null)
            w.onPause()
        }
    }

    fun preload(ctx: Context) {
        if (web == null) web = makeWeb(ctx, "抖音").also { it.loadUrl(DOUYIN_HOME); if (!active) it.onPause() }
    }
}

private val BLOCK_HOSTS = listOf(
    "mon.zijieapi.com", "mcs.zijieapi.com", "mon.snssdk.com", "mcs.snssdk.com", "log.snssdk.com",
    "googletagmanager.com", "google-analytics.com",
)
private val BLOCK_PARTS = listOf("slardar", "apmplus", "-tracking.", "frontier-")

/** 抖音默认静音：前 20 秒内发现静音就打开声音 */
private const val UNMUTE_JS = "(function(){if(window.__cfUnmute)return;window.__cfUnmute=1;var n=0;var t=setInterval(function(){n++;" +
    "if(window.__cfBg)return;document.querySelectorAll('video').forEach(function(v){if(v.muted){v.muted=false;if(v.volume===0)v.volume=1;}});" +
    "var b=document.querySelector('.xgplayer-volume[data-state=\"mute\"],.xgplayer-volume.xgplayer-volume-muted');if(b){b.click();}" +
    "if(n>20)clearInterval(t);},1000);})()"

@Composable
fun DouyinPage() {
    val ctx = LocalContext.current
    val web = remember {
        DouyinHolder.web ?: makeWeb(ctx.applicationContext, "抖音").also {
            DouyinHolder.web = it
            it.loadUrl(DOUYIN_HOME)
        }
    }
    BackHandler(enabled = web.canGoBack()) { web.goBack() }
    DisposableEffect(Unit) {
        web.onResume()
        onDispose { web.onPause() }
    }
    AndroidView(factory = { (web.parent as? ViewGroup)?.removeView(web); web }, modifier = Modifier.fillMaxSize())
}

private val LOGIN = listOf(
    Triple("知乎", "https://www.zhihu.com/signin", "z_c0"),
    Triple("B站", "https://passport.bilibili.com/login", "SESSDATA"),
    Triple("抖音", "https://www.douyin.com/", "sessionid"),
)

/** 用网页登录一次，Cookie 跟接口共用。 */
@Composable
fun LoginPage(site: Int) {
    val ctx = LocalContext.current
    val (name, url, key) = LOGIN[site]
    val web = remember {
        makeWeb(ctx, name).also {
            // 知乎登录页桌面版在手机上表单会被挤出屏幕，改用手机版
            if (name == "知乎") {
                it.settings.userAgentString = android.webkit.WebSettings.getDefaultUserAgent(ctx).replace("; wv", "")
                it.settings.useWideViewPort = false
            }
        }
    }
    var progress by remember { mutableIntStateOf(0) }
    remember {
        web.webChromeClient = object : WebChromeClient() {
            override fun onProgressChanged(view: WebView, p: Int) { progress = p }
        }
        web.loadUrl(url)
        if (site == 2) {
            // 抖音没有单独登录页：首页加载后自动点“登录”，没弹出来就隔几秒再点
            val click = "(function(){var p=document.getElementById('douyin_login_comp_flat_panel')||document.querySelector('[id*=login_comp]');if(p&&p.offsetParent)return 'open';" +
                "var b=document.querySelector('[data-e2e=\"login-button\"]');if(!b){var a=document.querySelectorAll('button,div,span,p');for(var i=0;i<a.length;i++){if(a[i].children.length===0&&(a[i].textContent||'').trim()==='登录'){b=a[i];break;}}}" +
                "if(b){b.click();return 'click';}return 'none';})()"
            fun tryClick(n: Int) {
                web.postDelayed({
                    web.evaluateJavascript(click) { r -> if (!r.contains("open") && n < 6) tryClick(n + 1) }
                }, if (n == 0) 4000L else 3000L)
            }
            tryClick(0)
        }
        0
    }
    DisposableEffect(Unit) {
        onDispose {
            CookieManager.getInstance().flush()
            web.destroy()
            if (site == 2) DouyinHolder.web?.reload()
            // 登录后刷新对应列表
            CoroutineScope(Dispatchers.Main).launch {
                if (site == 0) { ZhihuState.rcmd.refresh(); ZhihuState.hot.refresh() }
                if (site == 1) { BiliState.rcmd.refresh() }
            }
        }
    }
    Column(Modifier.fillMaxSize()) {
        Row(Modifier.fillMaxWidth().padding(horizontal = 6.dp, vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
            Text("‹", fontSize = 28.sp, modifier = Modifier.clickable { Nav.back() }.padding(horizontal = 10.dp))
            Text("登录$name", fontSize = 16.sp, modifier = Modifier.weight(1f))
            Text("完成", color = Accent, fontSize = 15.sp, modifier = Modifier.clickable {
                val ok = CookieManager.getInstance().getCookie(url)?.contains("$key=") == true
                Toast.makeText(ctx, if (ok) "已登录$name" else "还没检测到登录", Toast.LENGTH_SHORT).show()
                if (ok) Nav.back()
            }.padding(horizontal = 14.dp))
        }
        // 登录步骤写清楚（用户反馈：抖音两个二维码分不清先扫哪个）
        Text(
            when (name) {
                "抖音" -> "抖音登录步骤：① 先用手机号验证码登录 → ② 然后抖音会让你扫脸验证，拿另一台设备扫。别一上来就找二维码扫。登录一次后状态会记住，下次不用重复扫。登好点右上角“完成”。"
                else -> "用手机号验证码或密码登录，扫码在同一台手机上用不了。登录一次后状态会记住，下次不用重复登录。登好点右上角“完成”。"
            },
            color = Sub, fontSize = 12.sp, modifier = Modifier.padding(horizontal = 14.dp)
        )
        Box(Modifier.fillMaxSize()) {
            AndroidView(factory = { web }, modifier = Modifier.fillMaxSize())
            if (progress in 1..99) LinearProgressIndicator(progress = { progress / 100f }, color = Accent, modifier = Modifier.fillMaxWidth())
            if (progress < 30) Text("加载中…", color = Sub, modifier = Modifier.align(Alignment.Center))
        }
    }
}
