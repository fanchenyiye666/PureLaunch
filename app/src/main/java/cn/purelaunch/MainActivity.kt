package cn.purelaunch

import android.app.Activity
import android.content.Intent
import android.net.*
import android.os.Bundle
import android.provider.Settings
import androidx.activity.ComponentActivity
import androidx.activity.compose.*
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.*
import androidx.compose.material.icons.automirrored.rounded.HelpOutline
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.*
import androidx.compose.ui.graphics.*
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.*
import kotlinx.coroutines.*
import java.net.DatagramPacket
import java.net.DatagramSocket
import java.net.InetAddress
import cn.purelaunch.Protection as P

class MainActivity : ComponentActivity() {
    private var dialog by mutableStateOf("")
    private val request = registerForActivityResult(ActivityResultContracts.StartActivityForResult()) {
        if (it.resultCode == Activity.RESULT_OK) connect()
        else P.message = "未授权 VPN，DNS 过滤未开启"
    }
    private fun connect() {
        P.dns = true
        P.enabled = true
        P.message = ""
        P.sync(this)
    }
    private fun startDns() {
        val cm = getSystemService(ConnectivityManager::class.java)
        if (!P.connected && cm.getNetworkCapabilities(cm.activeNetwork)?.hasTransport(NetworkCapabilities.TRANSPORT_VPN) == true) {
            dialog = "conflict"
        } else runCatching {
            val intent = VpnService.prepare(this)
            if (intent != null) dialog = "dns" else connect()
        }.onFailure { P.message = "本机无法准备 VPN，请检查系统设置" }
    }
    private fun toggle() {
        P.message = ""
        when {
            P.enabled -> P.pause(this)
            P.dns -> startDns()
            P.skip && P.bound -> { P.enabled = true; P.rememberRun() }
            P.skip -> dialog = "skip"
            else -> startDns()
        }
    }
    override fun onResume() {
        super.onResume()
        P.refresh(this)
    }
    private fun accessibilitySettings() {
        runCatching { startActivity(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS)) }
            .onFailure { P.message = "请从系统设置打开无障碍服务" }
    }
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        P.init(this)
        enableEdgeToEdge()
        setContent {
            LaunchedEffect(Unit) {
                while (true) {
                    if (lifecycle.currentState.isAtLeast(androidx.lifecycle.Lifecycle.State.RESUMED)) {
                        P.refresh(this@MainActivity)
                    }
                    delay(1000)
                }
            }
            MaterialTheme(colorScheme = lightColorScheme(primary = pine, onSurface = ink,
                surface = white, surfaceContainerHigh = white, background = paper)) {
                var page by rememberSaveable { mutableStateOf("") }
                BackHandler(page != "") { page = "" }
                Box(Modifier.fillMaxSize().background(paper).safeDrawingPadding(),
                    contentAlignment = Alignment.TopCenter) {
                    Column(Modifier.widthIn(max = 540.dp).fillMaxSize().padding(horizontal = 18.dp)) {
                        if (page == "") Home { page = it }
                        else {
                            Row(Modifier.height(68.dp), verticalAlignment = Alignment.CenterVertically) {
                                IconButton(onClick = { page = "" }) {
                                    Icon(Icons.AutoMirrored.Rounded.ArrowBack, "返回", tint = ink)
                                }
                                Text(page, color = ink, fontWeight = FontWeight.Bold, fontSize = 21.sp)
                            }
                            when (page) {
                                "应用白名单" -> Exceptions()
                                "高级防护" -> PowerPanel()
                                else -> Guide(page == "保护自测")
                            }
                        }
                    }
                }
                if (dialog != "") Prompt()
            }
        }
    }

    @Composable private fun Home(open: (String) -> Unit) {
        Column(Modifier.verticalScroll(rememberScrollState()).padding(bottom = 22.dp)) {
            Row(Modifier.fillMaxWidth().height(72.dp), verticalAlignment = Alignment.CenterVertically) {
                Image(painterResource(R.drawable.mark), null, Modifier.size(36.dp))
                Spacer(Modifier.width(8.dp))
                Text("净启", color = ink, fontWeight = FontWeight.Bold, fontSize = 23.sp)
                Text("  PureLaunch", color = muted, fontSize = 13.sp, fontWeight = FontWeight.Medium)
                Spacer(Modifier.weight(1f))
                IconButton(onClick = { open("使用指南") }) {
                    Icon(Icons.AutoMirrored.Rounded.HelpOutline, "使用指南", tint = ink)
                }
            }
            Landscape(P.enabled, ::toggle)
            if (P.message.isNotEmpty()) {
                Text(P.message,
                    Modifier.padding(10.dp), color = Color(0xff964517), fontSize = 13.sp)
            }
            if (P.skip && !P.bound) {
                TextButton(onClick = ::accessibilitySettings) {
                    Text(if (P.authorized) "已授权，等待系统连接 · 检查服务" else "无障碍尚未启用 · 前往系统设置")
                }
            } else if (P.enabled && P.dns && !P.connected && P.assisting) {
                TextButton(onClick = ::startDns) { Text("DNS 已断开 · 重新连接") }
            }
            Spacer(Modifier.height(14.dp))
            Row(Modifier.fillMaxWidth().background(white, shape).padding(vertical = 18.dp),
                verticalAlignment = Alignment.CenterVertically) {
                Metric(P.hits, "拦截查询")
                VerticalDivider(Modifier.height(35.dp), color = paper)
                Metric(P.clicks, "辅助点击")
                VerticalDivider(Modifier.height(35.dp), color = paper)
                Metric(P.exceptions.size, "白名单应用")
            }
            Text("保护设置", Modifier.padding(start = 4.dp, top = 23.dp, bottom = 10.dp),
                color = ink, fontWeight = FontWeight.Bold, fontSize = 16.sp)
            Column(Modifier.background(white, shape)) {
                Option(Icons.Rounded.Dns, "DNS 过滤", if (P.connected) "运行中 · ${Rules.domains.size} 条域名规则"
                    else "用本地 VPN 过滤广告请求", P.dns) {
                    if (P.dns) {
                        P.dns = false
                        if (!P.assisting) P.enabled = false
                        P.sync(this@MainActivity)
                    } else if (P.enabled) startDns() else { P.dns = true; P.save() }
                }
                Line()
                Option(Icons.Rounded.TouchApp, "辅助跳过", when {
                    P.assisting -> "运行中 · 连续识别最多 4 层"
                    P.bound -> if (P.skip) "服务已连接 · 总开关暂停中" else "服务已连接 · 功能未开启"
                    P.authorized -> "已授权 · 等待系统连接"
                    else -> "可选 · 需要无障碍授权"
                }, P.skip) {
                    if (P.skip) {
                        P.skip = false
                        P.rememberRun()
                        if (!P.dns) P.pause(this@MainActivity) else P.save()
                    } else if (P.bound) { P.skip = true; P.rememberRun(); P.save(); P.message = "" }
                    else dialog = "skip"
                }
                Line()
                if (P.skip) {
                    Option(Icons.Rounded.TouchApp, "增强点按", "仅在明确的广告控件内模拟轻触", P.gestures) {
                        P.gestures = !P.gestures
                        P.save()
                    }
                    Line()
                }
                Option(Icons.Rounded.Widgets, "应用白名单", "对指定应用停用两种保护") { open("应用白名单") }
                Line()
                Option(Icons.Rounded.BatteryChargingFull, "高级防护", "限制后台预加载 · 电池优化") { open("高级防护") }
                Line()
                Option(Icons.Rounded.Science, "保护自测", "检查 DNS 拦截与正常解析") { open("保护自测") }
            }
            Row(Modifier.fillMaxWidth().padding(top = 18.dp), horizontalArrangement = Arrangement.Center,
                verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Rounded.Lock, null, Modifier.size(14.dp), tint = muted)
                Text("  本机处理 · 不保存域名和屏幕内容", color = muted, fontSize = 12.sp)
            }
        }
    }

    @Composable private fun RowScope.Metric(n: Int, label: String) {
        Column(Modifier.weight(1f), horizontalAlignment = Alignment.CenterHorizontally) {
            Text(n.toString(), color = ink, fontSize = 25.sp, fontWeight = FontWeight.Bold)
            Text(label, color = muted, fontSize = 12.sp)
        }
    }
    @Composable private fun Line() {
        HorizontalDivider(Modifier.padding(start = 68.dp, end = 16.dp), color = paper)
    }
    @Composable private fun Option(icon: ImageVector, title: String, desc: String,
                                   checked: Boolean? = null, click: () -> Unit) {
        Row(Modifier.fillMaxWidth().clickable(onClick = click).padding(horizontal = 16.dp, vertical = 13.dp),
            verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.size(39.dp).background(Color(0xffe6f4eb), CircleShape), contentAlignment = Alignment.Center) {
                Icon(icon, null, Modifier.size(21.dp), tint = pine)
            }
            Column(Modifier.weight(1f).padding(horizontal = 11.dp)) {
                Text(title, color = ink, fontWeight = FontWeight.SemiBold, fontSize = 16.sp)
                Text(desc, color = muted, fontSize = 12.sp, lineHeight = 18.sp)
            }
            if (checked != null) Switch(checked, onCheckedChange = null, colors = SwitchDefaults.colors(
                uncheckedBorderColor = Color.Transparent, uncheckedTrackColor = Color(0xffc7d2ce), uncheckedThumbColor = white))
            else Icon(Icons.Rounded.ChevronRight, null, tint = muted)
        }
    }

    @Composable private fun Prompt() {
        val (title, body, ok) = when (dialog) {
            "dns" -> Triple("允许本地 VPN？", "净启仅接管本地 DNS 查询。命中规则时返回域名不存在，其余交给当前网络的系统解析器。不会解密网页或记录域名。\n\nAndroid 同时只能使用一个 VPN，继续可能会断开原连接。", "继续授权")
            "skip" -> Triple("启用辅助跳过？", "无障碍服务可读取应用窗口内容并执行点击。净启在应用切换后 12 秒内识别广告跳过按钮，最多尝试 4 次。增强点按会在明确的广告控件内模拟轻触，仍可能误点，可单独关闭。内容不保存、不上传。\n\n请在系统的已下载服务中开启「净启 · 辅助跳过」，返回后确认总开关已开启，无需设置快捷方式。可在同一位置撤销。", "前往设置")
            else -> Triple("其他 VPN 正在使用", "请先手动断开其他 VPN，再启动 DNS 过滤。也可以关闭 DNS 过滤，单独使用辅助跳过。", "知道了")
        }
        AlertDialog(onDismissRequest = { dialog = "" }, title = { Text(title) }, text = { Text(body) },
            confirmButton = { TextButton(onClick = {
                val kind = dialog
                dialog = ""
                runCatching {
                    if (kind == "dns") VpnService.prepare(this)?.let { request.launch(it) } ?: connect()
                    if (kind == "skip") {
                        P.skip = true
                        P.rememberRun()
                        P.save()
                        P.message = ""
                        accessibilitySettings()
                    }
                }.onFailure { P.message = "请在系统设置中检查权限" }
            }) { Text(ok) } }, dismissButton = { TextButton(onClick = { dialog = "" }) { Text("取消") } })
    }

    @Composable private fun Exceptions() {
        var query by remember { mutableStateOf("") }
        val apps by produceState<List<Pair<String,String>>?>(null) {
            value = withContext(Dispatchers.IO) {
                packageManager.queryIntentActivities(Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER), 0)
                    .filter { it.activityInfo.packageName != packageName }
                    .map { it.activityInfo.packageName to it.loadLabel(packageManager).toString() }
                    .distinctBy { it.first }.sortedBy { it.second }
            }
        }
        Text("勾选后立即放行。DNS 运行时会重建连接，已缓存的结果可能需要重开应用。", color = muted, fontSize = 14.sp)
        OutlinedTextField(query, { query = it }, Modifier.fillMaxWidth().padding(vertical = 14.dp),
            singleLine = true, placeholder = { Text("搜索应用或包名") }, shape = shape)
        val list = apps.orEmpty() + (P.exceptions - apps.orEmpty().map { it.first }.toSet()).map { it to "未找到应用" }
        val visible = list.filter { it.first.contains(query,true) || it.second.contains(query,true) }
            .sortedByDescending { it.first in P.exceptions }
        if (apps == null) CircularProgressIndicator()
        else if (visible.isEmpty()) Text("没有匹配的应用", color = muted)
        else LazyColumn(Modifier.background(white, shape)) {
            items(visible, key = { it.first }) { (pkg, label) ->
                val selected = pkg in P.exceptions
                Row(Modifier.fillMaxWidth().clickable {
                    P.exceptions = if (selected) P.exceptions - pkg else P.exceptions + pkg
                    P.sync(this@MainActivity)
                }.padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text(label, color = ink, fontWeight = FontWeight.Medium)
                        Text(pkg, color = muted, fontSize = 12.sp)
                    }
                    Checkbox(selected, null)
                }
            }
        }
    }

    @Composable private fun Guide(checkPage: Boolean) {
        Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(14.dp)) {
            if (checkPage) TestPanel() else {
                Note("01   打开保护", "首页大开关控制运行与暂停，下方小开关选择保护方式。两项均关闭时，启动默认选用 DNS。服务重连后会恢复上次启用的辅助跳过。VPN 中断后请手动重连。")
                Note("02   遇到误拦截", "先暂停，或在白名单勾选应用后重开。DNS 过滤也可能影响开屏以外的内容。其他 VPN、私人 DNS、自建解析或缓存会影响效果。")
                Note("03   已缓存的广告", "切换应用后观察 12 秒，最多尝试 4 次。增强点按仅作用于识别出的广告控件，遇到误点请关闭。服务无法阻止传感器触发，遇到摇一摇广告仍请保持手机平稳。")
                Note("04   怎样看效果", "首页累计统计查询命中与点击动作，不能换算成广告数或节省时间。请从打开应用计时到首页真的能滑动，白屏等待也算在内。")
                Note("隐私与权限", "普通查询交给当前网络的 DNS 解析器。仅本地保存开关偏好、白名单和两项计数。暂停会停止过滤与点击，无障碍授权可在系统设置撤销。")
                Text("净启  PureLaunch   /   0.3.0", color = muted, modifier = Modifier.padding(bottom = 24.dp))
            }
        }
    }

    @Composable private fun Note(title: String, body: String) {
        Column(Modifier.fillMaxWidth().background(white, shape).padding(20.dp)) {
            Text(title, color = ink, fontSize = 17.sp, fontWeight = FontWeight.Bold)
            Spacer(Modifier.height(8.dp))
            Text(body, color = muted, lineHeight = 23.sp, fontSize = 14.sp)
        }
    }
    @Composable private fun TestPanel() {
        val scope = rememberCoroutineScope()
        var result by remember(P.connected) { mutableStateOf("") }
        var busy by remember { mutableStateOf(false) }
        Note("辅助服务", (when {
            P.assisting -> "服务已连接，正在检测"
            P.bound -> "服务已连接，应用内功能未运行"
            P.authorized -> "系统已授权，尚未连接。请检查电池和后台运行限制。"
            else -> "系统未授权。请在无障碍设置中开启服务本身，快捷方式不是必需项。"
        }) + (if (P.lastAction.isEmpty()) "" else "\n最近动作 · " + P.lastAction))
        Option(Icons.Rounded.Dns, "广告主机识别", "按专用主机名称过滤，误拦时可关闭", P.smart) {
            P.smart = !P.smart
            P.save()
        }
        Note("本地 DNS 通道", if (P.connected) "本次连接已转发 ${P.forwarded} 次，解析异常 ${P.failures} 次。"
            else "请回首页选择 DNS 过滤并打开总开关。")
        Note("两次真实查询", "向本地 VPN 发送测试域名，预期被拦截且不计入统计。随后查询 example.com，确认正常域名可以解析。不会访问网页。")
        Button(onClick = {
            busy = true
            scope.launch {
                val blocked = probe(Rules.test, 3)
                val allowed = probe("example.com", 0)
                result = "测试域名  ·  " + (if (blocked) "已拦截" else "未确认") +
                    "\n正常域名  ·  " + (if (allowed) "解析成功" else "未确认，请检查网络")
                busy = false
            }
        }, enabled = P.connected && !busy, modifier = Modifier.fillMaxWidth().height(52.dp)) {
            Text(if (busy) "正在检测…" else "开始检测")
        }
        if (result.isNotEmpty()) Note("检测结果", result)
        Note("检测范围", "此检测直接测试净启的 DNS 通道。个别应用可能绕过系统解析，实际效果以启动测试为准。")
    }
    private suspend fun probe(host: String, expected: Int) = withContext(Dispatchers.IO) {
        runCatching {
            val q = byteArrayOf(42,9,1,0,0,1,0,0,0,0,0,0) +
                host.split('.').flatMap { listOf(it.length.toByte()) + it.toByteArray().toList() }.toByteArray() +
                byteArrayOf(0,0,1,0,1)
            DatagramSocket().use { socket ->
                socket.soTimeout = 6500
                socket.connect(InetAddress.getByName(Packet.address), 53)
                socket.send(DatagramPacket(q, q.size))
                val r = DatagramPacket(ByteArray(1600), 1600)
                socket.receive(r)
                r.length >= 12 && r.data[0] == q[0] && r.data[1] == q[1] &&
                    r.data[3].toInt() and 15 == expected && (expected != 0 || r.data[7].toInt() != 0)
            }
        }.getOrDefault(false)
    }
}
