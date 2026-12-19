package com.novi.cleanfeed.daily

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import com.novi.cleanfeed.Nav
import com.novi.cleanfeed.Screen
import com.novi.cleanfeed.ui.Accent
import com.novi.cleanfeed.ui.Body
import com.novi.cleanfeed.ui.Card2
import com.novi.cleanfeed.ui.ErrorBox
import com.novi.cleanfeed.ui.Loading
import com.novi.cleanfeed.ui.Refreshable
import com.novi.cleanfeed.ui.Sub
import com.novi.cleanfeed.ui.Txt
import com.novi.cleanfeed.ui.glass
import kotlinx.coroutines.launch

/** 今日精选：约 20 条，看完就到底，不再往下刷 */
@Composable
fun DailyScreen() {
    val scope = rememberCoroutineScope()
    var refreshing by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) { Daily.ensure() }
    Refreshable(refreshing, { scope.launch { refreshing = true; Daily.build(); refreshing = false } }) {
        LazyColumn(
            contentPadding = PaddingValues(start = 14.dp, end = 14.dp, top = 12.dp, bottom = 120.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
            modifier = Modifier.fillMaxSize(),
        ) {
            item {
                Column(Modifier.padding(start = 4.dp, bottom = 4.dp)) {
                    Text("今日精选", fontSize = 26.sp, fontWeight = FontWeight.Bold, color = Txt)
                    Text(
                        if (Daily.picks.isEmpty()) Daily.day else "${Daily.day} · ${Daily.picks.size} 条，看完就到底",
                        fontSize = 13.sp, color = Sub,
                    )
                }
            }
            var lastCat = -1
            Daily.picks.forEach { pk ->
                if (pk.cat != lastCat) {
                    lastCat = pk.cat
                    val c = pk.cat
                    item(key = "h$c") { Text(Daily.CATS[c], fontSize = 15.sp, fontWeight = FontWeight.SemiBold, color = Accent, modifier = Modifier.padding(start = 4.dp, top = 8.dp)) }
                }
                item(key = pk.key) { PickCard(pk) }
            }
            item {
                when {
                    Daily.loading && !refreshing -> Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.fillMaxWidth()) {
                        Loading(); Text("正在从知乎和 B 站挑今天的内容…", color = Sub, fontSize = 13.sp)
                    }
                    Daily.error != null && Daily.picks.isEmpty() -> ErrorBox(Daily.error!!, { scope.launch { Daily.build() } })
                    Daily.picks.isNotEmpty() -> Column(Modifier.fillMaxWidth().padding(vertical = 24.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                        Text("今天就这些，看完了", color = Txt, fontSize = 15.sp, fontWeight = FontWeight.SemiBold)
                        Text("明天再来。下拉可以重新挑一批", color = Sub, fontSize = 12.sp, modifier = Modifier.padding(top = 4.dp))
                    }
                }
            }
        }
    }
}

@Composable
private fun PickCard(pk: Pick) {
    val shape = RoundedCornerShape(14.dp)
    Column(
        Modifier.fillMaxWidth().glass(shape).clip(shape).clickable {
            pk.z?.let { z -> if (z.type == "question") Nav.go(Screen.ZQuestion(z)) else Nav.go(Screen.ZAnswer(z)) }
            pk.b?.let { b -> Nav.go(Screen.BiliVideo(b)) }
        }.padding(14.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
                (if (pk.z != null) "知乎" else "B站") + " · " + pk.reason,
                fontSize = 12.sp, color = Sub, modifier = Modifier.weight(1f), maxLines = 1, overflow = TextOverflow.Ellipsis,
            )
            Text("不感兴趣", fontSize = 12.sp, color = Sub, modifier = Modifier.clip(RoundedCornerShape(50)).clickable { Daily.dismiss(pk) }.padding(horizontal = 8.dp, vertical = 2.dp))
        }
        Row(Modifier.padding(top = 6.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            pk.b?.let { b ->
                Box(Modifier.size(width = 112.dp, height = 70.dp).clip(RoundedCornerShape(10.dp)).background(Card2)) {
                    AsyncImage(model = b.cover + "@320w_200h_1c.webp", contentDescription = null, contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize())
                }
            }
            Column(Modifier.weight(1f)) {
                Text(pk.z?.title ?: pk.b!!.title, fontSize = 16.sp, fontWeight = FontWeight.SemiBold, color = Txt, maxLines = 2, overflow = TextOverflow.Ellipsis)
                val sub = pk.z?.let { z -> (if (z.author.isNotBlank()) z.author + "：" else "") + z.excerpt } ?: pk.b!!.owner
                if (sub.isNotBlank()) Text(sub, fontSize = 13.sp, color = Body, maxLines = 3, overflow = TextOverflow.Ellipsis, modifier = Modifier.padding(top = 4.dp))
            }
        }
    }
}
