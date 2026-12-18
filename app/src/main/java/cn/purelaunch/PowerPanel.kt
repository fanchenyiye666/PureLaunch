package cn.purelaunch

import android.content.*
import android.content.pm.ApplicationInfo
import android.content.pm.PackageManager
import android.os.PowerManager
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.*
import kotlinx.coroutines.*
import rikka.shizuku.Shizuku

private data class Target(val pkg: String,val label: String,val uid: Int)

@Suppress("DEPRECATION")
private fun Context.eligible(pkg: String): Target? = runCatching {
    val info = packageManager.getPackageInfo(pkg,0)
    val a = info.applicationInfo ?: return null
    if (pkg == packageName || info.sharedUserId != null || a.uid !in 10000..19999 ||
        a.flags and (ApplicationInfo.FLAG_SYSTEM or ApplicationInfo.FLAG_UPDATED_SYSTEM_APP) != 0 ||
        packageManager.getPackagesForUid(a.uid)?.singleOrNull() != pkg) return null
    Target(pkg,a.loadLabel(packageManager).toString(),a.uid)
}.getOrNull()

@Composable
private fun TargetPicker(choose: (Target?) -> Unit) {
    val ctx = LocalContext.current
    var search by remember { mutableStateOf("") }
    val apps by produceState<List<Target>?>(null) {
        value = withContext(Dispatchers.IO) {
            ctx.packageManager.queryIntentActivities(Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER),0)
                .map { it.activityInfo.packageName }.distinct().mapNotNull { ctx.eligible(it) }.sortedBy { it.label }
        }
    }
    AlertDialog(onDismissRequest = { choose(null) },title = { Text("选择普通应用") },
        text = {
            Column {
                OutlinedTextField(search,{ search = it },singleLine = true,placeholder = { Text("名称或包名") })
                if (apps == null) LinearProgressIndicator()
                LazyColumn(Modifier.heightIn(max = 350.dp)) {
                    items(apps.orEmpty().filter { it.label.contains(search,true) || it.pkg.contains(search,true) }) { item ->
                        Column(Modifier.fillMaxWidth().clickable { choose(item) }.padding(vertical = 11.dp)) {
                            Text(item.label,color = ink)
                            Text(item.pkg,color = muted,fontSize = 12.sp)
                        }
                    }
                }
            }
        },confirmButton = { TextButton(onClick = { choose(null) }) { Text("取消") } })
}

@Composable
fun PowerPanel() {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val power = context.getSystemService(PowerManager::class.java)
    fun exempt() = power.isIgnoringBatteryOptimizations(context.packageName)
    var current by remember { mutableStateOf(exempt()) }
    var preload by remember { mutableStateOf(true) }
    var picker by remember { mutableStateOf(false) }
    var target by remember { mutableStateOf<Target?>(null) }
    var action by remember { mutableIntStateOf(0) }
    var busy by remember { mutableStateOf(false) }
    var result by remember { mutableStateOf("") }
    var confirm by remember { mutableStateOf("") }
    val item = if (preload) target else null
    val verb = if (preload) listOf("查询","限制","解除")[action] else if (current) "撤销豁免" else "申请豁免"
    val command = when {
        !preload -> PowerBridge.command(!current)
        item == null -> ""
        action == 0 -> "/system/bin/cmd netpolicy list restrict-background-blacklist"
        else -> NetworkLimit.command(item.uid,action == 1)
    }
    val adb = "adb shell \"$command\""
    DisposableEffect(Unit) {
        val listener = Shizuku.OnRequestPermissionResultListener { id, grant ->
            if (id == 201) result = if (grant == PackageManager.PERMISSION_GRANTED)
                "Shizuku 已授权，请再次点击执行" else "未获得 Shizuku 授权"
        }
        Shizuku.addRequestPermissionResultListener(listener)
        onDispose { Shizuku.removeRequestPermissionResultListener(listener) }
    }
    if (picker) TargetPicker { picked ->
        picker = false
        if (picked != null) { target = picked; action = 0; result = "" }
    }
    Column(Modifier.verticalScroll(rememberScrollState()).padding(bottom = 24.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            listOf("限制后台预加载","净启电池优化").forEachIndexed { index,text ->
                FilterChip(selected = preload == (index == 0),enabled = !busy,onClick = {
                    preload = index == 0; result = ""; current = exempt()
                },label = { Text(text) })
            }
        }
        Column(Modifier.fillMaxWidth().background(white, shape).padding(18.dp)) {
            if (preload) {
                Text(item?.label ?: "按应用限制后台流量",color = ink,fontWeight = FontWeight.Bold,fontSize = 18.sp)
                if (item != null) Text("${item.pkg}  ·  UID ${item.uid}",fontSize = 12.sp,color = muted)
                Text("仅对计费网络的后台流量生效，可减少提前下载的广告。也会影响同步、消息和下载。前台联网及已有缓存不受影响。",color = muted,fontSize = 14.sp)
                TextButton(enabled = !busy,onClick = { picker = true }) { Text(if (item == null) "选择应用" else "更换应用") }
                if (item != null) Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    listOf("查询","限制","解除").forEachIndexed { i,text ->
                        FilterChip(selected = action == i,enabled = !busy,onClick = { action = i; result = "" },label = { Text(text) })
                    }
                }
            } else {
                Text("净启后台运行  ·  " + if (current) "已豁免" else "系统默认", color = ink,fontWeight = FontWeight.Bold)
                Text("减少待机限制，可能增加耗电。无法保证服务常驻，也不更改无障碍授权。",color = muted,fontSize = 14.sp)
                TextButton(enabled = !busy,onClick = { current = exempt(); result = "已刷新" }) { Text("刷新状态") }
            }
        }
        Text("系统策略独立生效，暂停净启或加入白名单不会撤销。请在此解除后再卸载。", color = androidx.compose.ui.graphics.Color(0xff904516),fontSize = 13.sp)
        if (command.isNotEmpty()) {
            if (busy || result.isNotEmpty()) Text(if (busy) "正在核对系统状态…" else result,color = pine)
            for (method in listOf("Shizuku","Root")) {
                OutlinedButton(modifier = Modifier.fillMaxWidth().height(47.dp),enabled = !busy,onClick = {
                    confirm = method
                }) { Text("$method · $verb") }
            }
            Column(Modifier.fillMaxWidth().background(white,shape).padding(16.dp)) {
                Text("ADB  /  电脑执行",color = ink,fontWeight = FontWeight.Bold)
                SelectionContainer { Text(adb,fontFamily = FontFamily.Monospace,fontSize = 13.sp,color = muted) }
                if (item != null) Text("先核对 UID 和已有策略，更新或重装后请重新选择。列表中包含该 UID 即已限制。",fontSize = 12.sp,color = muted)
                TextButton(onClick = {
                    context.getSystemService(ClipboardManager::class.java).setPrimaryClip(ClipData.newPlainText("ADB",adb))
                    result = "命令已复制，未自动执行"
                }) { Text("复制命令") }
            }
        }
    }
    if (confirm.isNotEmpty()) AlertDialog(onDismissRequest = { confirm = "" },
        title = { Text("使用 $confirm · $verb") },
        text = { Text((if (item == null) "目标为净启" else "${item.label}\n${item.pkg}\n若限制后台流量，可能延迟通知和同步。") +
            "\n\n请核对命令，系统策略需单独撤销。\n$command") },
        dismissButton = { TextButton(onClick = { confirm = "" }) { Text("取消") } },
        confirmButton = { TextButton(onClick = {
            val method = confirm
            val enable = !current
            val op = action
            confirm = ""
            busy = true
            scope.launch {
                try {
                    if (item != null && context.eligible(item.pkg)?.uid != item.uid) {
                        result = "应用已变更，请重新选择"
                        return@launch
                    }
                    val status = if (method == "Root") withContext(Dispatchers.IO) {
                        if (item != null) NetworkLimit.apply(item.uid,op,true)
                        else if (PowerBridge.execute(enable,true)) 1 else -1
                    } else {
                        if (!Shizuku.pingBinder()) {
                            result = "未连接 Shizuku，请启动后重试"
                            return@launch
                        }
                        if (Shizuku.checkSelfPermission() != PackageManager.PERMISSION_GRANTED) {
                            result = "请先确认 Shizuku 授权"
                            Shizuku.requestPermission(201)
                            return@launch
                        }
                        PowerBridge.viaShizuku(context,enable,item?.uid,op)
                    }
                    if (item != null) result = when(status) {
                        1 -> "系统核对结果 · 已限制后台计费流量"
                        0 -> "系统核对结果 · 未限制"
                        2 -> "已有系统流量放行策略，未修改"
                        else -> "未能核实，请检查权限或系统支持"
                    } else {
                        delay(450); current = exempt()
                        result = if (status == 1 && current == enable) "已通过系统状态验证" else "未确认变更，请刷新"
                    }
                } catch (_: Exception) { result = "$method 未完成，请检查服务、权限或系统限制" }
                finally { busy = false }
            }
        }) { Text("确认执行") } })
}
