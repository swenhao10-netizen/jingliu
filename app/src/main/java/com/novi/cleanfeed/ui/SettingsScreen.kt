package com.novi.cleanfeed.ui

import android.widget.Toast
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.novi.cleanfeed.Nav
import com.novi.cleanfeed.Screen
import com.novi.cleanfeed.douyin.DouyinHolder
import com.novi.cleanfeed.rules.Rules

@Composable
private fun Header(t: String) = Text(t, color = Accent, fontSize = 15.sp, fontWeight = FontWeight.Bold, modifier = Modifier.padding(top = 18.dp, bottom = 6.dp))

@Composable
fun SettingsScreen() {
    val ctx = LocalContext.current
    val p = Rules.prefs
    var ver by remember { mutableIntStateOf(0) } // 改动后刷新显示
    var showWords by remember { mutableStateOf<String?>(null) }
    var showStats by remember { mutableStateOf(false) }
    var custom by remember { mutableStateOf(p.getString("custom", "")!!) }
    var white by remember { mutableStateOf(p.getString("white", "")!!) }
    var minDur by remember { mutableStateOf(p.getInt("biliMinDur", 0).toString()) }
    var minPlay by remember { mutableStateOf(p.getInt("biliMinPlay", 0).toString()) }

    fun save() {
        p.edit()
            .putString("custom", custom).putString("white", white)
            .putInt("biliMinDur", minDur.toIntOrNull() ?: 0).putInt("biliMinPlay", minPlay.toIntOrNull() ?: 0)
            .apply()
        Rules.rebuild()
        DouyinHolder.web?.reload()
        Toast.makeText(ctx, "已保存，刷新列表生效", Toast.LENGTH_SHORT).show()
    }

    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 18.dp, vertical = 8.dp)) {
        Text("净流 3.0", fontSize = 20.sp, fontWeight = FontWeight.Bold)
        Text("已屏蔽 ${p.getInt("blockedTotal", 0)} 条 · 点这里看记录", color = Sub, fontSize = 13.sp, modifier = Modifier.clickable { showStats = true }.padding(vertical = 6.dp))

        Header("账号")
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            listOf("知乎", "B站", "抖音").forEachIndexed { i, n ->
                OutlinedButton(onClick = { Nav.go(Screen.Login(i)) }) { Text("登录$n") }
            }
        }

        Header("屏蔽词分类（全开）")
        key(ver) {
            Rules.CAT_KEYS.forEach { k ->
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Checkbox(checked = Rules.catOn(k), onCheckedChange = { on -> p.edit().putBoolean("cat_$k", on).apply(); Rules.rebuild(); ver++ })
                    Text("${Rules.catName(k)}  ${Rules.catWords(k).size} 条", modifier = Modifier.weight(1f))
                    TextButton(onClick = { showWords = k }) { Text("看") }
                }
            }
        }

        Header("自己加的规则")
        Text("一行一条。普通词直接写（忽略大小写、空格和标点）；/正则/；@名字 屏蔽博主/UP主；行首 ! 暂停", color = Sub, fontSize = 12.sp)
        OutlinedTextField(custom, { custom = it }, modifier = Modifier.fillMaxWidth().heightIn(min = 110.dp), placeholder = { Text("割韭菜\n/加.?微/\n@某营销号") })

        Header("白名单")
        Text("内容或作者含这些词就不屏蔽", color = Sub, fontSize = 12.sp)
        OutlinedTextField(white, { white = it }, modifier = Modifier.fillMaxWidth().heightIn(min = 70.dp))

        Header("匹配范围")
        key(ver) {
            listOf("title" to "只看标题（最少误伤）", "card" to "标题 + 摘要（推荐）").forEach { (v, label) ->
                Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.clickable { p.edit().putString("scope", v).apply(); ver++ }) {
                    RadioButton(selected = p.getString("scope", "card") == v, onClick = { p.edit().putString("scope", v).apply(); ver++ })
                    Text(label)
                }
            }
            Text("评论区始终按全文过滤。", color = Sub, fontSize = 12.sp)
        }

        Header("B站")
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            OutlinedTextField(minDur, { minDur = it.filter(Char::isDigit) }, label = { Text("最短时长(秒)") }, singleLine = true,
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number), modifier = Modifier.weight(1f))
            OutlinedTextField(minPlay, { minPlay = it.filter(Char::isDigit) }, label = { Text("最少播放") }, singleLine = true,
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number), modifier = Modifier.weight(1f))
        }

        Header("抖音")
        key(ver) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Checkbox(checked = p.getBoolean("skip", true), onCheckedChange = { p.edit().putBoolean("skip", it).apply(); ver++ })
                Text("命中规则自动下一个")
            }
        }

        Button(onClick = { save() }, modifier = Modifier.fillMaxWidth().padding(vertical = 16.dp)) { Text("保存") }

        val off = Rules.disabled()
        if (off.isNotEmpty()) key(ver) {
            Header("已停用（${off.size}）")
            Text(off.joinToString("  "), color = Sub, fontSize = 13.sp)
            TextButton(onClick = { p.edit().remove("disabled").apply(); Rules.rebuild(); ver++ }) { Text("全部恢复") }
        }
        Text("开源：github.com/swenhao10-netizen/jingliu（AGPL-3.0）。知乎接口与签名来自 Zhihu++，B站接口参考 PiliPlus。", color = Sub, fontSize = 11.sp, modifier = Modifier.padding(vertical = 20.dp))
    }

    showWords?.let { k ->
        AlertDialog(
            onDismissRequest = { showWords = null },
            confirmButton = { TextButton(onClick = { showWords = null }) { Text("关闭") } },
            title = { Text(Rules.catName(k)) },
            text = { Column(Modifier.verticalScroll(rememberScrollState())) { Text(Rules.catWords(k).joinToString("  ")) } },
        )
    }
    if (showStats) {
        var tick by remember { mutableIntStateOf(0) }
        AlertDialog(
            onDismissRequest = { showStats = false },
            confirmButton = { TextButton(onClick = { showStats = false }) { Text("关闭") } },
            dismissButton = { TextButton(onClick = { Rules.clearStats(); tick++; ver++ }) { Text("清空") } },
            title = { Text("命中最多的规则（点一条停用）") },
            text = {
                key(tick) {
                    Column(Modifier.verticalScroll(rememberScrollState())) {
                        val hits = Rules.hits()
                        if (hits.isEmpty()) Text("还没有屏蔽记录")
                        hits.take(40).forEach { (r, n) ->
                            Text("$r  ×$n", modifier = Modifier.fillMaxWidth().clickable {
                                if (!r.startsWith("时长") && !r.startsWith("播放")) { Rules.disable(r); Toast.makeText(ctx, "已停用「$r」", Toast.LENGTH_SHORT).show(); tick++; ver++ }
                            }.padding(vertical = 6.dp))
                        }
                        if (hits.isNotEmpty()) {
                            Text("最近记录", color = Accent, modifier = Modifier.padding(top = 12.dp, bottom = 4.dp))
                            Rules.log().take(30).forEach { Text(it, fontSize = 12.sp, color = Sub, modifier = Modifier.padding(vertical = 3.dp)) }
                        }
                    }
                }
            },
        )
    }
}
