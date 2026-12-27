package com.novi.cleanfeed.bili

import android.app.Activity
import android.content.pm.ActivityInfo
import android.graphics.Paint
import android.graphics.Typeface
import android.view.View
import android.view.ViewGroup
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.annotation.OptIn
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.waitForUpOrCancellation
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Checkbox
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import androidx.media3.common.MediaItem
import androidx.media3.common.util.UnstableApi
import androidx.media3.datasource.okhttp.OkHttpDataSource
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.source.DefaultMediaSourceFactory
import androidx.media3.ui.PlayerView
import coil.compose.AsyncImage
import com.novi.cleanfeed.Nav
import com.novi.cleanfeed.Screen
import com.novi.cleanfeed.net.Http
import com.novi.cleanfeed.rules.Rules
import com.novi.cleanfeed.ui.Accent
import com.novi.cleanfeed.ui.BiliPink
import com.novi.cleanfeed.ui.Body
import com.novi.cleanfeed.ui.Card
import com.novi.cleanfeed.ui.ErrorBox
import com.novi.cleanfeed.ui.Loading
import com.novi.cleanfeed.ui.Sub
import com.novi.cleanfeed.ui.Txt
import com.novi.cleanfeed.ui.fmtCount
import com.novi.cleanfeed.ui.glass
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

private val SPEEDS = listOf(0.5f, 0.75f, 1f, 1.25f, 1.5f, 2f)

/** 弹幕排好轨道：同一轨道前一条走出一段才放下一条，放不下就丢。 */
private class DmLaid(val d: BDanmaku, val lane: Int)

private fun layDanmaku(list: List<BDanmaku>, dur: Float): List<DmLaid> {
    val lanes = FloatArray(14) { -100f }
    val top = FloatArray(6) { -100f }
    val out = ArrayList<DmLaid>()
    for (d in list) {
        if (d.mode == 4 || d.mode == 5) {
            val i = top.indexOfFirst { it + 4f <= d.time }
            if (i >= 0) { top[i] = d.time; out += DmLaid(d, i) }
        } else {
            val i = lanes.indexOfFirst { it + dur * 0.35f <= d.time }
            if (i >= 0) { lanes[i] = d.time; out += DmLaid(d, i) }
        }
    }
    return out
}

@OptIn(UnstableApi::class)
@Composable
fun BiliVideoScreen(v0: BVideo) {
    val ctx = LocalContext.current
    val activity = ctx as Activity
    val scope = rememberCoroutineScope()
    val p = Rules.prefs
    var detail by remember { mutableStateOf<BDetail?>(null) }
    var error by remember { mutableStateOf<String?>(null) }
    var full by remember { mutableStateOf(false) }
    var play by remember { mutableStateOf<BPlay?>(null) }
    var speed by remember { mutableFloatStateOf(p.getFloat("biliSpeed", 1f)) }
    var boosting by remember { mutableStateOf(false) }
    var ctrl by remember { mutableStateOf(true) }
    val posMs = remember { mutableLongStateOf(0L) }
    var dmOn by remember { mutableStateOf(p.getBoolean("dmOn", true)) }
    var dm by remember { mutableStateOf<List<DmLaid>>(emptyList()) }
    var subs by remember { mutableStateOf<List<BSubtitle>>(emptyList()) }
    var subLines by remember { mutableStateOf<List<BSubLine>>(emptyList()) }
    var subName by remember { mutableStateOf<String?>(null) }
    var menu by remember { mutableStateOf<String?>(null) } // qn / speed / sub / coin / fav
    var rel by remember { mutableStateOf(BRelation(false, 0, false)) }
    val folders = remember { mutableStateListOf<BFolder>() }
    val favPick = remember { mutableStateMapOf<Long, Boolean>() }
    val replies = remember { mutableStateListOf<BReply>() }
    var rPage by remember { mutableIntStateOf(0) }
    var rLoading by remember { mutableStateOf(false) }
    val dmDur = 8f / p.getFloat("dmSpeed", 1f)

    val player = remember {
        val ds = OkHttpDataSource.Factory(Http.client).setDefaultRequestProperties(BiliApi.playHeaders)
        ExoPlayer.Builder(ctx).setMediaSourceFactory(DefaultMediaSourceFactory(ds)).build()
    }
    fun toast(s: String) = Toast.makeText(ctx, s, Toast.LENGTH_SHORT).show()

    val hostView = androidx.compose.ui.platform.LocalView.current
    DisposableEffect(player) {
        val l = object : androidx.media3.common.Player.Listener {
            override fun onIsPlayingChanged(isPlaying: Boolean) { hostView.keepScreenOn = isPlaying }
        }
        player.addListener(l)
        onDispose { player.removeListener(l); hostView.keepScreenOn = false }
    }
    val lifecycle = androidx.lifecycle.compose.LocalLifecycleOwner.current.lifecycle
    DisposableEffect(lifecycle) {
        val obs = androidx.lifecycle.LifecycleEventObserver { _, e -> if (e == androidx.lifecycle.Lifecycle.Event.ON_PAUSE) player.pause() }
        lifecycle.addObserver(obs)
        onDispose {
            lifecycle.removeObserver(obs)
            player.release()
            activity.requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED
            WindowInsetsControllerCompat(activity.window, activity.window.decorView).show(WindowInsetsCompat.Type.systemBars())
        }
    }
    fun setFull(f: Boolean) {
        full = f
        val c = WindowInsetsControllerCompat(activity.window, activity.window.decorView)
        if (f) {
            activity.requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE
            c.systemBarsBehavior = WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
            c.hide(WindowInsetsCompat.Type.systemBars())
        } else {
            activity.requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED
            c.show(WindowInsetsCompat.Type.systemBars())
        }
    }
    BackHandler(enabled = full) { setFull(false) }

    suspend fun loadReplies() {
        val d = detail ?: return
        if (rLoading) return
        rLoading = true
        try { replies.addAll(BiliApi.replies(d.video.aid, rPage + 1)); rPage++ } catch (_: Exception) { } finally { rLoading = false }
    }

    suspend fun switchQn(qn: Int) {
        val d = detail ?: return
        try {
            val pos = player.currentPosition
            val pl = BiliPlayer.play(d.video.bvid, d.video.cid, qn)
            play = pl
            player.setMediaItem(MediaItem.fromUri(pl.url))
            player.prepare()
            player.seekTo(pos)
            player.playWhenReady = true
        } catch (e: Exception) { toast("切换失败：${e.message}") }
    }

    LaunchedEffect(v0.bvid) {
        try {
            val d = BiliApi.detail(v0.bvid)
            detail = d
            val want = p.getInt("biliQn", if (BiliPlayer.loggedIn()) 80 else 64)
            val pl = BiliPlayer.play(d.video.bvid, d.video.cid, want)
            play = pl
            player.setMediaItem(MediaItem.fromUri(pl.url))
            player.prepare()
            player.setPlaybackSpeed(speed)
            player.playWhenReady = p.getBoolean("biliAutoPlay", true)
            launch { runCatching { dm = layDanmaku(BiliPlayer.danmaku(d.video.cid), dmDur) } }
            launch {
                runCatching {
                    subs = BiliPlayer.subtitles(d.video.bvid, d.video.cid)
                    if (p.getBoolean("subAuto", true) && subs.isNotEmpty()) {
                        val s = subs.first(); subLines = BiliPlayer.subtitleLines(s.url); subName = s.name
                    }
                }
            }
            launch { if (BiliPlayer.loggedIn()) runCatching { rel = BiliPlayer.relation(d.video.aid) } }
            loadReplies()
        } catch (e: Exception) { error = e.message ?: "加载失败" }
    }
    // 每帧同步播放进度（弹幕、字幕用）
    LaunchedEffect(Unit) {
        while (true) {
            if (player.isPlaying) withFrameNanos { } else delay(250)
            posMs.longValue = player.currentPosition
        }
    }

    val density = LocalDensity.current
    val dmAlpha = p.getFloat("dmAlpha", 0.85f)
    val dmSize = p.getFloat("dmSize", 1f)
    val hideFixed = p.getBoolean("dmHideFixed", false)
    val paint = remember {
        Paint(Paint.ANTI_ALIAS_FLAG).apply {
            typeface = Typeface.DEFAULT_BOLD
            setShadowLayer(3f, 0f, 0f, android.graphics.Color.BLACK)
        }
    }

    val playerBox: @Composable (Modifier) -> Unit = { m ->
        Box(m.background(Color.Black)) {
            AndroidView(
                factory = { c ->
                    PlayerView(c).apply {
                        this.player = player
                        layoutParams = ViewGroup.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT)
                        setFullscreenButtonClickListener { setFull(it) }
                        setControllerVisibilityListener(PlayerView.ControllerVisibilityListener { vis -> ctrl = vis == View.VISIBLE })
                        setBackgroundColor(android.graphics.Color.BLACK)
                    }
                },
                modifier = Modifier.fillMaxSize().pointerInput(Unit) {
                    // 长按临时 2 倍速，不吃掉事件，播放器照常响应点按
                    awaitEachGesture {
                        awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Initial)
                        val up = withTimeoutOrNull(450) { waitForUpOrCancellation(PointerEventPass.Initial) }
                        if (up == null) {
                            boosting = true; player.setPlaybackSpeed(2f)
                            waitForUpOrCancellation(PointerEventPass.Initial)
                            boosting = false; player.setPlaybackSpeed(speed)
                        }
                    }
                },
            )
            // 弹幕层
            if (dmOn && dm.isNotEmpty()) Canvas(Modifier.fillMaxSize()) {
                val pos = posMs.longValue / 1000f
                val fs = with(density) { (17 * dmSize).sp.toPx() }
                paint.textSize = fs
                val lineH = fs * 1.35f
                val maxLanes = ((size.height * 0.6f) / lineH).toInt().coerceAtLeast(1)
                val nc = drawContext.canvas.nativeCanvas
                for (l in dm) {
                    val d = l.d
                    if (d.time > pos) break
                    val fixed = d.mode == 4 || d.mode == 5
                    if (fixed) {
                        if (hideFixed || pos - d.time > 4f || l.lane >= 4) continue
                        paint.color = (0xFF shl 24) or d.color
                        paint.alpha = (255 * dmAlpha).toInt()
                        val tw = paint.measureText(d.text)
                        val y = if (d.mode == 5) lineH * (l.lane + 1) else size.height - lineH * (l.lane + 0.6f)
                        nc.drawText(d.text, (size.width - tw) / 2, y, paint)
                    } else {
                        val t = pos - d.time
                        if (t > dmDur || l.lane >= maxLanes) continue
                        paint.color = (0xFF shl 24) or d.color
                        paint.alpha = (255 * dmAlpha).toInt()
                        val tw = paint.measureText(d.text)
                        val x = size.width - (t / dmDur) * (size.width + tw)
                        nc.drawText(d.text, x, lineH * (l.lane + 1), paint)
                    }
                }
            }
            // 字幕层
            if (subLines.isNotEmpty() && subName != null) {
                val pos = posMs.longValue / 1000f
                val line = subLines.firstOrNull { pos >= it.from && pos <= it.to }
                if (line != null) Text(
                    line.text, color = Color.White, fontSize = if (full) 18.sp else 15.sp, textAlign = TextAlign.Center,
                    modifier = Modifier.align(Alignment.BottomCenter).padding(bottom = if (ctrl) 64.dp else 18.dp, start = 24.dp, end = 24.dp)
                        .background(Color(0x99000000), RoundedCornerShape(6.dp)).padding(horizontal = 8.dp, vertical = 3.dp),
                )
            }
            if (boosting) Text(
                "▶▶ 2.0x", color = Color.White, fontSize = 13.sp,
                modifier = Modifier.align(Alignment.TopCenter).padding(top = 12.dp).background(Color(0x99000000), RoundedCornerShape(50)).padding(horizontal = 12.dp, vertical = 4.dp),
            )
            // 顶部按钮：返回 / 画质 / 倍速 / 字幕 / 弹幕
            if (ctrl) Row(
                Modifier.align(Alignment.TopStart).fillMaxWidth().background(Color(0x55000000)).padding(horizontal = 6.dp, vertical = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Box(Modifier.size(36.dp).clip(CircleShape).clickable { if (full) setFull(false) else Nav.back() }, contentAlignment = Alignment.Center) {
                    Text("‹", color = Color.White, fontSize = 26.sp)
                }
                Spacer(Modifier.weight(1f))
                val qName = play?.let { pl -> pl.qualities.firstOrNull { it.qn == pl.qn }?.name?.substringAfterLast(' ') } ?: "画质"
                listOf(
                    "qn" to qName,
                    "speed" to if (speed == 1f) "倍速" else "${speed}x",
                    "sub" to if (subName != null) "字幕✓" else "字幕",
                    "dm" to if (dmOn) "弹✓" else "弹",
                ).forEach { (k, label) ->
                    Text(label, color = Color.White, fontSize = 13.sp, modifier = Modifier.clip(RoundedCornerShape(50)).clickable {
                        if (k == "dm") { dmOn = !dmOn; p.edit().putBoolean("dmOn", dmOn).apply() } else menu = k
                    }.padding(horizontal = 9.dp, vertical = 6.dp))
                }
            }
        }
    }

    // ---- 菜单 ----
    when (menu) {
        "qn" -> ChoiceDialog("画质", play?.qualities?.map { it.name } ?: emptyList(), play?.qualities?.indexOfFirst { it.qn == play?.qn } ?: -1,
            note = if (!BiliPlayer.loggedIn()) "登录后有 1080P" else null, onDismiss = { menu = null }) { i ->
            val q = play!!.qualities[i]; p.edit().putInt("biliQn", q.qn).apply(); menu = null; scope.launch { switchQn(q.qn) }
        }
        "speed" -> ChoiceDialog("倍速", SPEEDS.map { "${it}x" }, SPEEDS.indexOf(speed), onDismiss = { menu = null }) { i ->
            speed = SPEEDS[i]; player.setPlaybackSpeed(speed); p.edit().putFloat("biliSpeed", speed).apply(); menu = null
        }
        "sub" -> ChoiceDialog("字幕", listOf("关闭") + subs.map { it.name }, if (subName == null) 0 else subs.indexOfFirst { it.name == subName } + 1,
            note = if (subs.isEmpty()) (if (BiliPlayer.loggedIn()) "这个视频没有字幕" else "没有字幕，AI 字幕要登录B站才有") else null, onDismiss = { menu = null }) { i ->
            menu = null
            if (i == 0) { subName = null; subLines = emptyList() } else {
                val s = subs[i - 1]
                scope.launch { runCatching { subLines = BiliPlayer.subtitleLines(s.url); subName = s.name }.onFailure { toast("字幕加载失败") } }
            }
        }
        "coin" -> ChoiceDialog("投币", listOf("投 1 个", "投 2 个"), -1, onDismiss = { menu = null }) { i ->
            menu = null
            val d = detail ?: return@ChoiceDialog
            scope.launch { runCatching { BiliPlayer.coin(d.video.aid, i + 1); rel = rel.copy(coin = rel.coin + i + 1); toast("投币成功") }.onFailure { toast(it.message ?: "投币失败") } }
        }
        "fav" -> AlertDialog(
            onDismissRequest = { menu = null },
            containerColor = Card,
            title = { Text("收藏到") },
            text = {
                Column {
                    if (folders.isEmpty()) Text("加载中…", color = Sub)
                    folders.forEach { f ->
                        Row(Modifier.fillMaxWidth().clickable { favPick[f.id] = !(favPick[f.id] ?: f.faved) }, verticalAlignment = Alignment.CenterVertically) {
                            Checkbox(checked = favPick[f.id] ?: f.faved, onCheckedChange = { favPick[f.id] = it })
                            Text(f.title)
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = {
                    menu = null
                    val d = detail ?: return@TextButton
                    val add = folders.filter { (favPick[it.id] ?: it.faved) && !it.faved }.map { it.id }
                    val del = folders.filter { !(favPick[it.id] ?: it.faved) && it.faved }.map { it.id }
                    if (add.isEmpty() && del.isEmpty()) return@TextButton
                    scope.launch {
                        runCatching { BiliPlayer.setFav(d.video.aid, add, del); rel = rel.copy(fav = folders.any { favPick[it.id] ?: it.faved }); toast("已更新收藏") }
                            .onFailure { toast(it.message ?: "收藏失败") }
                    }
                }) { Text("确定", color = Accent) }
            },
            dismissButton = { TextButton(onClick = { menu = null }) { Text("取消", color = Sub) } },
        )
    }

    if (full) {
        playerBox(Modifier.fillMaxSize())
        return
    }

    Column(Modifier.fillMaxSize()) {
        playerBox(Modifier.fillMaxWidth().aspectRatio(16f / 9f))
        val state = rememberLazyListState()
        LaunchedEffect(state) {
            snapshotFlow { state.layoutInfo.visibleItemsInfo.lastOrNull()?.index ?: 0 }.collect { last ->
                if (detail != null && last >= replies.size - 3 && replies.isNotEmpty()) loadReplies()
            }
        }
        LazyColumn(state = state, modifier = Modifier.fillMaxSize()) {
            item {
                Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text(detail?.video?.title ?: v0.title, fontSize = 17.sp, fontWeight = FontWeight.SemiBold, lineHeight = 24.sp)
                    val d = detail
                    if (d != null) {
                        val date = SimpleDateFormat("yyyy-MM-dd", Locale.CHINA).format(Date(d.pubdate * 1000))
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Box(Modifier.size(26.dp).clip(CircleShape).background(BiliPink.copy(alpha = 0.25f)), contentAlignment = Alignment.Center) {
                                Text(d.video.owner.take(1), color = BiliPink, fontSize = 12.sp)
                            }
                            Text("  ${d.video.owner}", fontSize = 14.sp, modifier = Modifier.weight(1f))
                            Text("▶ ${fmtCount(d.video.view)} · $date", color = Sub, fontSize = 12.sp)
                        }
                        // 三连
                        Row(Modifier.fillMaxWidth().glass(RoundedCornerShape(16.dp)).padding(vertical = 8.dp), horizontalArrangement = Arrangement.SpaceEvenly) {
                            ActionBtn("👍", fmtCount(d.like + if (rel.like) 1 else 0), rel.like) {
                                val on = !rel.like
                                scope.launch { runCatching { BiliPlayer.like(d.video.aid, on); rel = rel.copy(like = on) }.onFailure { toast(it.message ?: "失败") } }
                            }
                            ActionBtn("🪙", fmtCount(d.coin), rel.coin > 0) {
                                if (!BiliPlayer.loggedIn()) toast("先在设置里登录B站") else if (rel.coin >= 2) toast("已经投过 2 个了") else menu = "coin"
                            }
                            ActionBtn("⭐", fmtCount(d.fav), rel.fav) {
                                if (!BiliPlayer.loggedIn()) { toast("先在设置里登录B站"); return@ActionBtn }
                                folders.clear(); favPick.clear(); menu = "fav"
                                scope.launch { runCatching { folders.addAll(BiliPlayer.folders(d.video.aid)) }.onFailure { toast(it.message ?: "加载收藏夹失败"); menu = null } }
                            }
                            ActionBtn("💬", fmtCount(d.reply), false) { scope.launch { state.animateScrollToItem(1) } }
                        }
                        if (d.desc.isNotBlank() && d.desc != "-") {
                            var open by remember { mutableStateOf(false) }
                            Text(
                                d.desc, fontSize = 13.sp, color = Body, lineHeight = 19.sp,
                                maxLines = if (open) 50 else 3, overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.fillMaxWidth().glass(RoundedCornerShape(12.dp)).clip(RoundedCornerShape(12.dp)).clickable { open = !open }.padding(10.dp),
                            )
                        }
                    }
                    error?.let { ErrorBox(it, { scope.launch { error = null; Nav.back(); Nav.go(Screen.BiliVideo(v0)) } }) }
                    Text("评论 · 已过滤", fontSize = 15.sp, fontWeight = FontWeight.SemiBold, modifier = Modifier.padding(top = 4.dp))
                }
            }
            itemsIndexed(replies) { _, r ->
                Row(Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 8.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    AsyncImage(model = r.avatar, contentDescription = null, modifier = Modifier.size(32.dp).clip(CircleShape).background(Card))
                    Column(Modifier.weight(1f)) {
                        Text(r.uname, color = Sub, fontSize = 12.sp)
                        Text(r.message, fontSize = 14.sp, lineHeight = 20.sp, color = Txt)
                        if (r.like > 0) Text("👍 ${r.like}", color = Sub, fontSize = 11.sp)
                    }
                }
            }
            item { if (rLoading) Loading() else Spacer(Modifier.height(40.dp)) }
        }
    }
}

@Composable
private fun ActionBtn(icon: String, count: String, on: Boolean, onClick: () -> Unit) {
    Column(Modifier.clip(RoundedCornerShape(12.dp)).clickable(onClick = onClick).padding(horizontal = 14.dp, vertical = 4.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        Text(icon, fontSize = 20.sp, color = if (on) BiliPink else Txt)
        Text(count, color = if (on) BiliPink else Sub, fontSize = 11.sp)
    }
}

@Composable
fun ChoiceDialog(title: String, items: List<String>, selected: Int, note: String? = null, onDismiss: () -> Unit, onPick: (Int) -> Unit) {
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = Card,
        title = { Text(title) },
        text = {
            Column {
                note?.let { Text(it, color = Sub, fontSize = 13.sp, modifier = Modifier.padding(bottom = 8.dp)) }
                items.forEachIndexed { i, s ->
                    Text(
                        s, color = if (i == selected) Accent else Txt, fontSize = 16.sp,
                        fontWeight = if (i == selected) FontWeight.SemiBold else FontWeight.Normal,
                        modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(10.dp)).clickable { onPick(i) }.padding(horizontal = 8.dp, vertical = 12.dp),
                    )
                }
            }
        },
        confirmButton = { TextButton(onClick = onDismiss) { Text("关闭", color = Sub) } },
    )
}

@Suppress("unused")
private suspend fun idle() = delay(1)
