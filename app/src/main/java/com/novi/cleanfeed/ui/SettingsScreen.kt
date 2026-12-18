package com.novi.cleanfeed.ui

import android.net.Uri
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.novi.cleanfeed.Nav
import com.novi.cleanfeed.Screen
import com.novi.cleanfeed.douyin.DouyinHolder
import com.novi.cleanfeed.rules.Rules
import java.io.File

private val p get() = Rules.prefs

@Composable
private fun Header(t: String) = Text(t, color = Sub, fontSize = 13.sp, fontWeight = FontWeight.SemiBold, modifier = Modifier.padding(start = 4.dp, top = 20.dp, bottom = 8.dp))

@Composable
private fun Group(content: @Composable ColumnScope.() -> Unit) =
    Column(Modifier.fillMaxWidth().glass(RoundedCornerShape(18.dp)).padding(horizontal = 14.dp, vertical = 6.dp), content = content)

@Composable
private fun SwitchRow(text: String, sub: String? = null, checked: Boolean, onChange: (Boolean) -> Unit, trailing: (@Composable () -> Unit)? = null) {
    Row(Modifier.fillMaxWidth().clickable { onChange(!checked) }.padding(vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f)) {
            Text(text, fontSize = 15.sp)
            if (sub != null) Text(sub, color = Sub, fontSize = 12.sp)
        }
        trailing?.invoke()
        Switch(checked = checked, onCheckedChange = onChange, colors = SwitchDefaults.colors(checkedTrackColor = Accent))
    }
}

/** 开关直接写进设置 */
@Composable
private fun PrefSwitch(key: String, def: Boolean, text: String, sub: String? = null, after: () -> Unit = {}) {
    var v by remember { mutableStateOf(p.getBoolean(key, def)) }
    SwitchRow(text, sub, v, { v = it; p.edit().putBoolean(key, it).apply(); after() })
}

/** 滑条直接写进设置 */
@Composable
private fun PrefSlider(key: String, def: Float, text: String, range: ClosedFloatingPointRange<Float>, steps: Int = 0, fmt: (Float) -> String) {
    var v by remember { mutableFloatStateOf(p.getFloat(key, def)) }
    Column(Modifier.padding(vertical = 6.dp)) {
        Row { Text(text, fontSize = 15.sp, modifier = Modifier.weight(1f)); Text(fmt(v), color = Accent, fontSize = 14.sp) }
        Slider(v, { v = it }, valueRange = range, steps = steps, onValueChangeFinished = { p.edit().putFloat(key, v).apply() },
            colors = SliderDefaults.colors(thumbColor = Accent, activeTrackColor = Accent))
    }
}

/** 数字输入，失焦即存 */
@Composable
private fun PrefNumber(key: String, text: String, sub: String? = null) {
    var v by remember { mutableStateOf(p.getInt(key, 0).let { if (it == 0) "" else it.toString() }) }
    Row(Modifier.fillMaxWidth().padding(vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f)) {
            Text(text, fontSize = 15.sp)
            if (sub != null) Text(sub, color = Sub, fontSize = 12.sp)
        }
        OutlinedTextField(
            v, { s -> v = s.filter(Char::isDigit).take(7); p.edit().putInt(key, v.toIntOrNull() ?: 0).apply() },
            singleLine = true, placeholder = { Text("不限", color = Sub) },
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number), modifier = Modifier.width(110.dp),
        )
    }
}

@Composable
private fun NavRow(icon: String, color: Color, title: String, sub: String, onClick: () -> Unit) {
    Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).clickable(onClick = onClick).padding(vertical = 12.dp), verticalAlignment = Alignment.CenterVertically) {
        Box(Modifier.size(34.dp).clip(RoundedCornerShape(10.dp)).background(color.copy(alpha = 0.22f)), contentAlignment = Alignment.Center) {
            Text(icon, color = color, fontSize = 16.sp, fontWeight = FontWeight.Bold)
        }
        Column(Modifier.weight(1f).padding(start = 12.dp)) {
            Text(title, fontSize = 15.sp)
            Text(sub, color = Sub, fontSize = 12.sp, maxLines = 1)
        }
        Text("›", color = Sub, fontSize = 22.sp)
    }
}

private fun refreshAll() {
    Rules.rebuild()
    DouyinHolder.web?.reload()
}

/** 设置首页：屏蔽数 + 分类入口 */
@Composable
fun SettingsScreen() {
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 18.dp, vertical = 8.dp)) {
        Text("设置", fontSize = 24.sp, fontWeight = FontWeight.Bold, modifier = Modifier.padding(top = 8.dp))
        Row(
            Modifier.fillMaxWidth().padding(top = 14.dp).glass(RoundedCornerShape(20.dp), Accent.copy(alpha = 0.22f))
                .clip(RoundedCornerShape(20.dp)).clickable { Nav.go(Screen.Settings("stats")) }.padding(18.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(Modifier.weight(1f)) {
                Text("已帮你挡掉", color = Sub, fontSize = 13.sp)
                Text("${p.getInt("blockedTotal", 0)} 条", fontSize = 30.sp, fontWeight = FontWeight.Bold)
            }
            Text("看记录 ›", fontSize = 14.sp)
        }
        Spacer(Modifier.height(16.dp))
        Group {
            NavRow("👤", Accent, "账号", "登录知乎、B站、抖音") { Nav.go(Screen.Settings("account")) }
            NavRow("🛡", Color(0xFF30D158), "屏蔽规则", "分类词库、自定义、白名单、范围") { Nav.go(Screen.Settings("rules")) }
            NavRow("🎨", Color(0xFFBF5AF2), "外观", "白天/黑夜、主题色、背景、滑动隐藏栏") { Nav.go(Screen.Settings("look")) }
        }
        Spacer(Modifier.height(12.dp))
        Group {
            NavRow("知", ZhihuBlue, "知乎", "正文字号、最少赞同、隐藏文章") { Nav.go(Screen.Settings("zhihu")) }
            NavRow("B", BiliPink, "B站", "画质倍速、弹幕、字幕、推荐过滤") { Nav.go(Screen.Settings("bili")) }
            NavRow("抖", DouyinRed, "抖音", "声音、自动跳过、预加载") { Nav.go(Screen.Settings("douyin")) }
        }
        Spacer(Modifier.height(12.dp))
        Group { NavRow("ℹ", Sub, "关于", "版本、开源许可") { Nav.go(Screen.Settings("about")) } }
        Spacer(Modifier.height(120.dp))
    }
}

/** 设置二级页 */
@Composable
fun SettingsPage(page: String) {
    val title = mapOf(
        "account" to "账号", "rules" to "屏蔽规则", "look" to "外观", "zhihu" to "知乎",
        "bili" to "B站", "douyin" to "抖音", "about" to "关于", "stats" to "屏蔽记录",
    )[page] ?: "设置"
    Column(Modifier.fillMaxSize()) {
        TopBack(title) { Nav.back() }
        Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 18.dp)) {
            when (page) {
                "account" -> AccountPage()
                "rules" -> RulesPage()
                "look" -> LookPage()
                "zhihu" -> ZhihuPage()
                "bili" -> BiliPage()
                "douyin" -> DouyinPage()
                "stats" -> StatsPage()
                else -> AboutPage()
            }
            Spacer(Modifier.height(60.dp))
        }
    }
}

@Composable
private fun AccountPage() {
    Header("点一项去登录或切换账号")
    Group {
        listOf(Triple("知乎", ZhihuBlue, "z_c0"), Triple("B站", BiliPink, "SESSDATA"), Triple("抖音", DouyinRed, "sessionid")).forEachIndexed { i, (n, c, k) ->
            val url = listOf("https://www.zhihu.com", "https://www.bilibili.com", "https://www.douyin.com")[i]
            val ok = android.webkit.CookieManager.getInstance().getCookie(url)?.contains("$k=") == true
            Row(Modifier.fillMaxWidth().clickable { Nav.go(Screen.Login(i)) }.padding(vertical = 12.dp), verticalAlignment = Alignment.CenterVertically) {
                Box(Modifier.size(30.dp).clip(CircleShape).background(c.copy(alpha = 0.2f)), contentAlignment = Alignment.Center) { Text(n.take(1), color = c, fontWeight = FontWeight.Bold) }
                Text("  $n", fontSize = 15.sp, modifier = Modifier.weight(1f))
                Text(if (ok) "已登录" else "去登录 ›", color = if (ok) Sub else c, fontSize = 13.sp)
            }
        }
    }
}

@Composable
private fun RulesPage() {
    val ctx = LocalContext.current
    var ver by remember { mutableIntStateOf(0) }
    var showWords by remember { mutableStateOf<String?>(null) }
    var custom by remember { mutableStateOf(p.getString("custom", "")!!) }
    var white by remember { mutableStateOf(p.getString("white", "")!!) }

    Header("分类词库")
    key(ver) {
        Group {
            Rules.CAT_KEYS.forEach { k ->
                SwitchRow(Rules.catName(k), "${Rules.catWords(k).size} 条", Rules.catOn(k), { on -> p.edit().putBoolean("cat_$k", on).apply(); refreshAll(); ver++ }) {
                    TextButton(onClick = { showWords = k }) { Text("查看", color = Accent, fontSize = 13.sp) }
                }
            }
        }
    }
    Header("自己加的规则")
    Group {
        Text("一行一条。普通词直接写；/正则/；@名字 屏蔽博主/UP主；行首 ! 暂停", color = Sub, fontSize = 12.sp, modifier = Modifier.padding(top = 6.dp))
        OutlinedTextField(custom, { custom = it }, modifier = Modifier.fillMaxWidth().heightIn(min = 110.dp).padding(vertical = 8.dp), placeholder = { Text("割韭菜\n/加.?微/\n@某营销号", color = Sub) })
    }
    Header("白名单（含这些词就不屏蔽）")
    Group { OutlinedTextField(white, { white = it }, modifier = Modifier.fillMaxWidth().heightIn(min = 70.dp).padding(vertical = 8.dp)) }
    Text(
        "保存", color = Color.White, fontWeight = FontWeight.SemiBold, fontSize = 15.sp,
        modifier = Modifier.padding(top = 14.dp).fillMaxWidth().clip(RoundedCornerShape(14.dp)).background(Accent)
            .clickable { p.edit().putString("custom", custom).putString("white", white).apply(); refreshAll(); Toast.makeText(ctx, "已保存，刷新列表生效", Toast.LENGTH_SHORT).show() }
            .padding(vertical = 13.dp),
        textAlign = androidx.compose.ui.text.style.TextAlign.Center,
    )
    Header("匹配范围")
    key(ver) {
        Group {
            listOf("title" to "只看标题（最少误伤）", "card" to "标题 + 摘要（推荐）").forEach { (v, label) ->
                Row(Modifier.fillMaxWidth().clickable { p.edit().putString("scope", v).apply(); refreshAll(); ver++ }, verticalAlignment = Alignment.CenterVertically) {
                    RadioButton(selected = p.getString("scope", "card") == v, onClick = { p.edit().putString("scope", v).apply(); refreshAll(); ver++ })
                    Text(label, fontSize = 15.sp)
                }
            }
            Text("评论区始终按全文过滤。", color = Sub, fontSize = 12.sp, modifier = Modifier.padding(bottom = 6.dp))
        }
    }
    val off = Rules.disabled()
    if (off.isNotEmpty()) key(ver) {
        Header("已停用（${off.size}）")
        Group {
            Text(off.joinToString("  "), color = Sub, fontSize = 13.sp, modifier = Modifier.padding(top = 6.dp))
            TextButton(onClick = { p.edit().remove("disabled").apply(); refreshAll(); ver++ }) { Text("全部恢复", color = Accent) }
        }
    }
    showWords?.let { k ->
        AlertDialog(
            onDismissRequest = { showWords = null }, containerColor = Card,
            confirmButton = { TextButton(onClick = { showWords = null }) { Text("关闭", color = Accent) } },
            title = { Text(Rules.catName(k)) },
            text = { Column(Modifier.verticalScroll(rememberScrollState())) { Text(Rules.catWords(k).joinToString("  ")) } },
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun LookPage() {
    val ctx = LocalContext.current
    Header("模式")
    Group {
        Row(Modifier.fillMaxWidth().padding(vertical = 8.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            listOf("跟随系统", "白天", "黑夜").forEachIndexed { i, s ->
                val on = Theme.mode == i
                Text(
                    s, color = if (on) Color.White else Txt, fontSize = 14.sp, textAlign = androidx.compose.ui.text.style.TextAlign.Center,
                    modifier = Modifier.weight(1f).clip(RoundedCornerShape(12.dp)).background(if (on) Accent else Card2.copy(alpha = 0.6f))
                        .clickable { Theme.mode = i; Theme.save(); DouyinHolder.web?.reload() }.padding(vertical = 11.dp),
                )
            }
        }
    }

    Header("主题色")
    Group {
        FlowRow(Modifier.fillMaxWidth().padding(vertical = 10.dp), horizontalArrangement = Arrangement.spacedBy(10.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Theme.presets.forEach { c ->
                val on = Theme.accentArgb == c
                Box(
                    Modifier.size(36.dp).clip(CircleShape).background(Color(c.toInt()))
                        .then(if (on) Modifier.border(3.dp, Txt, CircleShape) else Modifier)
                        .clickable { Theme.accentArgb = c; Theme.save() },
                )
            }
        }
        // 自定义：色相 / 鲜艳度 / 明暗
        val hsl = remember(Theme.accentArgb) { FloatArray(3).also { androidx.core.graphics.ColorUtils.colorToHSL(Theme.accentArgb.toInt(), it) } }
        var h by remember(Theme.accentArgb) { mutableFloatStateOf(hsl[0]) }
        var s by remember(Theme.accentArgb) { mutableFloatStateOf(hsl[1]) }
        var l by remember(Theme.accentArgb) { mutableFloatStateOf(hsl[2]) }
        fun apply() { Theme.accentArgb = Color.hsl(h, s, l).toArgb().toLong() and 0xFFFFFFFFL; Theme.save() }
        Text("色相", fontSize = 13.sp, color = Sub)
        Box(Modifier.fillMaxWidth().height(8.dp).clip(RoundedCornerShape(4.dp)).background(Brush.horizontalGradient((0..6).map { Color.hsl(it * 60f % 360f, 0.8f, 0.55f) })))
        Slider(h, { h = it }, valueRange = 0f..359f, onValueChangeFinished = { apply() }, colors = SliderDefaults.colors(thumbColor = Accent, activeTrackColor = Color.Transparent, inactiveTrackColor = Color.Transparent))
        Text("鲜艳度", fontSize = 13.sp, color = Sub)
        Slider(s, { s = it }, valueRange = 0.1f..1f, onValueChangeFinished = { apply() }, colors = SliderDefaults.colors(thumbColor = Accent, activeTrackColor = Accent))
        Text("明暗", fontSize = 13.sp, color = Sub)
        Slider(l, { l = it }, valueRange = 0.3f..0.8f, onValueChangeFinished = { apply() }, colors = SliderDefaults.colors(thumbColor = Accent, activeTrackColor = Accent))
    }

    Header("背景")
    val picker = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri: Uri? ->
        if (uri != null) {
            runCatching {
                val f = File(ctx.filesDir, "bg_${System.currentTimeMillis()}.jpg")
                ctx.contentResolver.openInputStream(uri)!!.use { i -> f.outputStream().use { o -> i.copyTo(o) } }
                Theme.bgPath?.let { File(it).delete() }
                Theme.bgPath = f.absolutePath; Theme.save()
            }.onFailure { Toast.makeText(ctx, "读取图片失败", Toast.LENGTH_SHORT).show() }
        }
    }
    Group {
        Row(Modifier.fillMaxWidth().padding(vertical = 8.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Text("从相册选图", color = Color.White, fontSize = 14.sp, textAlign = androidx.compose.ui.text.style.TextAlign.Center,
                modifier = Modifier.weight(1f).clip(RoundedCornerShape(12.dp)).background(Accent)
                    .clickable { picker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)) }.padding(vertical = 11.dp))
            Text("恢复默认光斑", fontSize = 14.sp, textAlign = androidx.compose.ui.text.style.TextAlign.Center,
                modifier = Modifier.weight(1f).clip(RoundedCornerShape(12.dp)).background(Card2.copy(alpha = 0.6f))
                    .clickable { Theme.bgPath?.let { File(it).delete() }; Theme.bgPath = null; Theme.save() }.padding(vertical = 11.dp))
        }
        Text(if (Theme.bgPath != null) "正在用自定义图片，会自动压暗/提亮让字看得清" else "正在用主题色光斑", color = Sub, fontSize = 12.sp, modifier = Modifier.padding(bottom = 8.dp))
    }

    Header("界面")
    Group {
        SwitchRow("滑动时自动隐藏顶栏和底栏", "往下滑藏起来，往上滑出来", Theme.autoHide, { Theme.autoHide = it; Theme.save(); if (!it) Bars.visible = true })
    }
}

@Composable
private fun ZhihuPage() {
    Header("阅读")
    Group { PrefSlider("zhFontF", Rules.prefs.getInt("zhFont", 17).toFloat(), "正文字号", 13f..24f, 10) { p.edit().putInt("zhFont", it.toInt()).apply(); "${it.toInt()}" } }
    Header("过滤（来自知乎++）")
    Group {
        PrefNumber("zhMinVote", "最少赞同数", "推荐里赞同数低于这个的回答不显示")
        PrefSwitch("zhHideArticle", false, "隐藏专栏文章", "推荐里只看问答")
    }
}

@Composable
private fun BiliPage() {
    Header("播放（来自 PiliPlus）")
    Group {
        val qs = listOf(16 to "360P", 32 to "480P", 64 to "720P", 80 to "1080P")
        var qn by remember { mutableIntStateOf(p.getInt("biliQn", 80)) }
        Text("默认画质", fontSize = 15.sp, modifier = Modifier.padding(top = 8.dp))
        Row(Modifier.fillMaxWidth().padding(vertical = 8.dp), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            qs.forEach { (q, n) ->
                Text(n, fontSize = 13.sp, color = if (qn == q) Color.White else Txt, textAlign = androidx.compose.ui.text.style.TextAlign.Center,
                    modifier = Modifier.weight(1f).clip(RoundedCornerShape(10.dp)).background(if (qn == q) BiliPink else Card2.copy(alpha = 0.6f))
                        .clickable { qn = q; p.edit().putInt("biliQn", q).apply() }.padding(vertical = 9.dp))
            }
        }
        PrefSlider("biliSpeed", 1f, "默认倍速", 0.5f..2f, 5) { "${(it * 4).toInt() / 4f}x" }
        PrefSwitch("biliAutoPlay", true, "进视频自动播放")
        PrefSwitch("subAuto", true, "有字幕时自动打开", "AI 字幕要登录B站")
    }
    Header("弹幕")
    Group {
        PrefSwitch("dmOn", true, "默认显示弹幕")
        PrefSlider("dmAlpha", 0.85f, "不透明度", 0.2f..1f) { "${(it * 100).toInt()}%" }
        PrefSlider("dmSize", 1f, "字号", 0.7f..1.5f) { "${(it * 100).toInt()}%" }
        PrefSlider("dmSpeed", 1f, "速度", 0.5f..2f) { "${(it * 10).toInt() / 10f}x" }
        PrefSwitch("dmHideFixed", false, "屏蔽顶部/底部固定弹幕")
        PrefSwitch("dmRules", true, "弹幕也用屏蔽词过滤")
    }
    Header("推荐过滤")
    Group {
        PrefNumber("biliMinDur", "最短时长（秒）", "短于这个的不显示")
        PrefNumber("biliMinPlay", "最少播放")
        PrefNumber("biliMinLikePermille", "最低点赞率（‰）", "如 20 = 2%，播放过千的视频才判断")
    }
}

@Composable
private fun DouyinPage() {
    Header("播放")
    Group {
        PrefSwitch("dyUnmute", true, "打开就有声音", "抖音网页默认静音，开着就自动取消静音") { DouyinHolder.web?.reload() }
        PrefSwitch("dyDm", false, "显示弹幕", "抖音的控制条已去掉，弹幕在这里开关") { DouyinHolder.web?.reload() }
        PrefSwitch("skip", true, "命中规则自动下一个") { refreshAll() }
    }
    Header("速度")
    Group { PrefSwitch("dyPreload", true, "启动时后台预加载抖音", "切到抖音不用等；关掉更省流量，下次启动生效") }
}

@Composable
private fun StatsPage() {
    val ctx = LocalContext.current
    var tick by remember { mutableIntStateOf(0) }
    key(tick) {
        val hits = Rules.hits()
        Header("命中最多的规则（点一条停用）")
        Group {
            if (hits.isEmpty()) Text("还没有屏蔽记录", color = Sub, modifier = Modifier.padding(vertical = 10.dp))
            hits.take(40).forEach { (r, n) ->
                Row(Modifier.fillMaxWidth().clickable {
                    if (!r.startsWith("时长") && !r.startsWith("播放")) { Rules.disable(r); Toast.makeText(ctx, "已停用「$r」", Toast.LENGTH_SHORT).show(); tick++ }
                }.padding(vertical = 8.dp)) {
                    Text(r, fontSize = 14.sp, modifier = Modifier.weight(1f))
                    Text("×$n", color = Sub, fontSize = 13.sp)
                }
            }
        }
        if (hits.isNotEmpty()) {
            Header("最近记录")
            Group { Rules.log().take(30).forEach { Text(it, fontSize = 12.sp, color = Sub, modifier = Modifier.padding(vertical = 4.dp)) } }
            TextButton(onClick = { Rules.clearStats(); tick++ }) { Text("清空记录", color = Accent) }
        }
    }
}

@Composable
private fun AboutPage() {
    val ctx = LocalContext.current
    val ver = runCatching { ctx.packageManager.getPackageInfo(ctx.packageName, 0).versionName }.getOrNull() ?: ""
    Header("净流 $ver")
    Group {
        Text(
            "开源：github.com/swenhao10-netizen/jingliu（AGPL-3.0）\n知乎接口与签名来自 Zhihu++（AGPL-3.0），B站接口参考 PiliPlus，玻璃效果来自 AndroidLiquidGlass（Apache-2.0），界面沿用知行。",
            color = Sub, fontSize = 13.sp, lineHeight = 20.sp, modifier = Modifier.padding(vertical = 10.dp),
        )
    }
}
