package cn.purelaunch

import android.content.Context
import android.content.Intent
import android.content.SharedPreferences
import androidx.compose.runtime.*

object Protection {
    private lateinit var prefs: SharedPreferences
    var dns by mutableStateOf(true)
    var skip by mutableStateOf(false)
    var enabled by mutableStateOf(false)
    var connected by mutableStateOf(false)
    var bound by mutableStateOf(false)
    var authorized by mutableStateOf(false)
    var gestures by mutableStateOf(true)
    var smart by mutableStateOf(true)
    var lastAction by mutableStateOf("")
    fun refresh(c: Context) {
        val mine = android.content.ComponentName(c,SkipService::class.java)
        val listed = android.provider.Settings.Secure.getString(c.contentResolver,
            android.provider.Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES).orEmpty().split(':')
        authorized = bound || listed.any { android.content.ComponentName.unflattenFromString(it) == mine }
    }
    fun restoreAssist() {
        if (bound && skip && prefs.getBoolean("resumeAssist",false)) enabled = true
    }
    fun rememberRun() {
        prefs.edit().putBoolean("resumeAssist",enabled && skip).apply()
    }
    var message by mutableStateOf("")
    var exceptions by mutableStateOf(emptySet<String>())
    var hits by mutableIntStateOf(0)
    var clicks by mutableIntStateOf(0)
    var forwarded by mutableIntStateOf(0)
    var failures by mutableIntStateOf(0)
    val assisting get() = enabled && skip && bound

    fun init(c: Context) {
        if (::prefs.isInitialized) return
        c.assets.open("hosts.txt").bufferedReader().use { Rules.install(it.readLines()) }
        prefs = c.getSharedPreferences("local", Context.MODE_PRIVATE)
        dns = prefs.getBoolean("dns", true)
        skip = prefs.getBoolean("skip", false)
        gestures = prefs.getBoolean("gestures",true)
        smart = prefs.getBoolean("smart",true)
        Rules.smart = smart
        exceptions = prefs.getStringSet("except", emptySet()).orEmpty().toSet()
        hits = prefs.getInt("hits", 0)
        clicks = prefs.getInt("clicks", 0)
    }
    fun save() {
        Rules.smart = smart
        prefs.edit().putBoolean("gestures",gestures).putBoolean("smart",smart).putBoolean("dns", dns).putBoolean("skip", skip)
            .putStringSet("except", exceptions).putInt("hits", hits).putInt("clicks", clicks).apply()
    }
    fun sync(c: Context) {
        rememberRun()
        save()
        val service = Intent(c, DnsService::class.java)
        if (!dns && !skip) enabled = false
        if (enabled && dns) {
            runCatching { c.startForegroundService(service) }.onFailure {
                enabled = skip && bound
                message = "系统未允许启动 VPN，请在前台重试"
            }
        } else {
            connected = false
            DnsService.disconnect()
            c.stopService(service)
        }
    }
    fun pause(c: Context) {
        enabled = false
        message = ""
        sync(c)
    }
}
