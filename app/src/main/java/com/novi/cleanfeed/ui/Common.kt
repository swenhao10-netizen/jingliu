package com.novi.cleanfeed.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

private fun mixC(a: Color, b: Color, t: Float) = androidx.compose.ui.graphics.lerp(a, b, t)
private val P get() = Theme.palette
private val D get() = Theme.dark
val Accent: Color get() = Theme.accent
val Accent2: Color get() = P.accent(D)
val Bg: Color get() = if (D) Color(0xFF000000) else P.base(false)
val Card: Color get() = if (D) Color(0xFF16181C) else mixC(P.base(false), Color.White, 0.65f)
val Card2: Color get() = if (D) Color(0xFF202327) else mixC(Bg, Txt, 0.07f)
val Bar: Color get() = if (D) Color(0xFF000000) else Card
val Txt: Color get() = if (D) Color(0xFFE7E9EA) else P.ink(false)
val Sub: Color get() = if (D) Color(0xFF71767B) else mixC(Txt, Bg, 0.45f)
val Line: Color get() = if (D) Color(0xFF2F3336) else mixC(Txt, Bg, 0.82f)
val Body: Color get() = if (D) Color(0xFFD6D9DB) else mixC(Txt, Bg, 0.16f)

val ZhihuBlue: Color get() = Accent
val BiliPink: Color get() = Accent2
val DouyinRed: Color get() = Accent2

@Composable
fun glassStyle(fg: Color = Txt): com.qyin.liquidglass.GlassStyle {
    val f = fg.toArgb(); val a = Accent.toArgb()
    return remember(f, a) { com.qyin.liquidglass.GlassStyle().apply { foreground = f; accent = a } }
}

@Composable
fun AppTheme(content: @Composable () -> Unit) {
    val scheme = if (Theme.dark) darkColorScheme(
        primary = Accent, background = Bg, surface = Bar, surfaceVariant = Card,
        onBackground = Txt, onSurface = Txt, onSurfaceVariant = Sub, outline = Line,
    ) else lightColorScheme(
        primary = Accent, background = Bg, surface = Bar, surfaceVariant = Card,
        onBackground = Txt, onSurface = Txt, onSurfaceVariant = Sub, outline = Line,
    )
    MaterialTheme(colorScheme = scheme) {
        // 没包 Surface 时 Text 默认黑字，这里统一给浅色
        CompositionLocalProvider(LocalContentColor provides Txt) { content() }
    }
}

@Composable
fun Loading() {
    Box(Modifier.fillMaxWidth().padding(24.dp), contentAlignment = Alignment.Center) {
        CircularProgressIndicator(color = Accent, strokeWidth = 2.5.dp, modifier = Modifier.size(28.dp))
    }
}

@Composable
fun ErrorBox(msg: String, onRetry: () -> Unit, extra: (@Composable () -> Unit)? = null) {
    Column(Modifier.fillMaxWidth().padding(28.dp), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(14.dp)) {
        Text(msg, color = Sub, textAlign = TextAlign.Center, fontSize = 14.sp)
        Pill("重试", Accent, onRetry)
        extra?.invoke()
    }
}

@Composable
fun Pill(text: String, color: Color, onClick: () -> Unit, filled: Boolean = false) {
    Box(
        Modifier.clip(RoundedCornerShape(50))
            .then(if (filled) Modifier.background(color) else Modifier.border(1.dp, color.copy(alpha = 0.6f), RoundedCornerShape(50)))
            .clickable(onClick = onClick).padding(horizontal = 18.dp, vertical = 8.dp),
    ) { Text(text, color = if (filled) Color.White else color, fontSize = 14.sp) }
}

/** 站点标题 + 圆角搜索框 */
@Composable
fun SiteHeader(title: String, color: Color, hint: String, onSearch: (String) -> Unit) {
    var q by remember { mutableStateOf("") }
    Row(Modifier.fillMaxWidth().padding(start = 16.dp, end = 12.dp, top = 10.dp, bottom = 8.dp), verticalAlignment = Alignment.CenterVertically) {
        Text(title, color = color, fontSize = 22.sp, fontWeight = FontWeight.Bold)
        Spacer(Modifier.width(12.dp))
        Box(
            Modifier.weight(1f).height(40.dp).glass(RoundedCornerShape(20.dp)).padding(horizontal = 14.dp),
            contentAlignment = Alignment.CenterStart,
        ) {
            if (q.isEmpty()) Text("🔍  $hint", color = Sub, fontSize = 14.sp)
            BasicTextField(
                value = q, onValueChange = { q = it }, singleLine = true,
                textStyle = TextStyle(color = Txt, fontSize = 14.sp),
                cursorBrush = SolidColor(Accent),
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                keyboardActions = KeyboardActions(onSearch = { if (q.isNotBlank()) onSearch(q.trim()) }),
                modifier = Modifier.fillMaxWidth(),
            )
        }
    }
}

/** 胶囊式分段标签 */
@Composable
fun Segments(tabs: List<String>, selected: Int, color: Color = Accent, onSelect: (Int) -> Unit) {
    com.qyin.liquidglass.compose.GlassTabs(
        tabs.size, selected.coerceIn(0, tabs.size - 1), onSelect,
        Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 4.dp).height(42.dp),
        style = glassStyle(),
    ) { i ->
        val on = i == selected
        Text(tabs[i], color = if (on) color else Sub, fontSize = 14.sp, fontWeight = if (on) FontWeight.SemiBold else FontWeight.Normal, maxLines = 1)
    }
}

@Composable
fun SearchingBar(word: String, color: Color, onClose: () -> Unit) {
    Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
        Text("搜索「$word」", color = Sub, fontSize = 13.sp, modifier = Modifier.weight(1f))
        Text("关闭", color = color, fontSize = 13.sp, modifier = Modifier.clip(RoundedCornerShape(50)).clickable(onClick = onClose).padding(horizontal = 10.dp, vertical = 4.dp))
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun Refreshable(refreshing: Boolean, onRefresh: () -> Unit, content: @Composable BoxScope.() -> Unit) {
    PullToRefreshBox(isRefreshing = refreshing, onRefresh = onRefresh, modifier = Modifier.fillMaxSize(), content = content)
}

@Composable
fun TopBack(title: String, onBack: () -> Unit) {
    Row(Modifier.fillMaxWidth().padding(horizontal = 4.dp, vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
        Box(Modifier.size(44.dp).clip(RoundedCornerShape(50)).clickable(onClick = onBack), contentAlignment = Alignment.Center) {
            Text("‹", fontSize = 30.sp, color = Txt)
        }
        Text(title, fontSize = 16.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, modifier = Modifier.weight(1f).padding(end = 12.dp))
    }
}

@Composable
fun EmptyHint(text: String) {
    Text(text, color = Sub, fontSize = 13.sp, textAlign = TextAlign.Center, modifier = Modifier.fillMaxWidth().padding(20.dp))
}

fun fmtCount(n: Long): String = when {
    n >= 100_000_000 -> String.format("%.1f亿", n / 100_000_000.0)
    n >= 10_000 -> String.format("%.1f万", n / 10_000.0)
    else -> n.toString()
}

fun fmtDur(s: Int): String = if (s >= 3600) String.format("%d:%02d:%02d", s / 3600, s / 60 % 60, s % 60) else String.format("%02d:%02d", s / 60, s % 60)

/** 滑动自动隐藏顶栏/底栏：往下滑藏，往上滑出来。 */
object Bars {
    var visible by mutableStateOf(true)
    val shown: Boolean get() = visible || !Theme.autoHide
}

val BarsScroll = object : androidx.compose.ui.input.nestedscroll.NestedScrollConnection {
    private var acc = 0f
    override fun onPostScroll(consumed: androidx.compose.ui.geometry.Offset, available: androidx.compose.ui.geometry.Offset, source: androidx.compose.ui.input.nestedscroll.NestedScrollSource): androidx.compose.ui.geometry.Offset {
        val dy = consumed.y
        if (dy == 0f) return androidx.compose.ui.geometry.Offset.Zero
        if ((dy > 0) != (acc > 0)) acc = 0f
        acc += dy
        if (acc < -120f) Bars.visible = false else if (acc > 120f) Bars.visible = true
        return androidx.compose.ui.geometry.Offset.Zero
    }
}

/** 顶栏浮在列表上方：隐藏时只是往上平移，列表位置不动，滑动不会跳 */
@Composable
fun HeaderOverlay(header: @Composable () -> Unit, content: @Composable (androidx.compose.ui.unit.Dp) -> Unit) {
    var h by remember { androidx.compose.runtime.mutableIntStateOf(0) }
    val density = androidx.compose.ui.platform.LocalDensity.current
    val off by androidx.compose.animation.core.animateFloatAsState(if (Bars.shown) 0f else -h.toFloat(), label = "hdr")
    // 裁掉超出区域，顶栏往上滑走时不会露在状态栏里
    Box(Modifier.fillMaxSize().clipToBounds()) {
        content(with(density) { h.toDp() })
        Column(
            Modifier.fillMaxWidth()
                .onSizeChanged { h = it.height }
                .graphicsLayer { translationY = off }
                .glass(RoundedCornerShape(bottomStart = 18.dp, bottomEnd = 18.dp), if (Theme.dark) Color(0x99101014) else Color(0xB3F4F5F8), blurDp = 24f, lensDp = 0f),
        ) { header() }
    }
}

@Composable
fun Collapsible(content: @Composable () -> Unit) {
    androidx.compose.animation.AnimatedVisibility(
        visible = Bars.shown,
        enter = androidx.compose.animation.expandVertically() + androidx.compose.animation.fadeIn(),
        exit = androidx.compose.animation.shrinkVertically() + androidx.compose.animation.fadeOut(),
    ) { Column { content() } }
}

@Composable
fun DayNightToggle() {
    val night = Theme.dark
    val t by androidx.compose.animation.core.animateFloatAsState(if (night) 1f else 0f, androidx.compose.animation.core.spring(0.7f, 400f), label = "dn")
    val ink = Txt
    Box(
        Modifier.size(width = 64.dp, height = 34.dp).glass(RoundedCornerShape(50)).clip(RoundedCornerShape(50))
            .clickable { Theme.mode = if (night) 1 else 2; Theme.save() },
    ) {
        androidx.compose.foundation.Canvas(Modifier.fillMaxSize().padding(4.dp)) {
            val d = size.height
            val cx = d / 2 + (size.width - d) * t
            val c = androidx.compose.ui.geometry.Offset(cx, d / 2)
            drawCircle(ink.copy(alpha = 0.12f), d / 2, c)
            val r = d * 0.22f
            drawCircle(ink, r, c)
            if (t > 0.5f) drawCircle(Bg.copy(alpha = 1f), r * 0.9f, c + androidx.compose.ui.geometry.Offset(r * 0.55f, -r * 0.45f))
            else for (i in 0 until 8) {
                val a = Math.toRadians(i * 45.0)
                val o = androidx.compose.ui.geometry.Offset(Math.cos(a).toFloat(), Math.sin(a).toFloat())
                drawLine(ink, c + o * (r * 1.45f), c + o * (r * 1.9f), d * 0.06f, androidx.compose.ui.graphics.StrokeCap.Round)
            }
        }
    }
}
