package cn.purelaunch

import android.app.*
import android.content.Context
import android.content.Intent
import android.net.*
import android.os.*
import android.system.OsConstants
import java.io.FileOutputStream
import java.io.IOException
import java.util.concurrent.Executor
import java.util.concurrent.atomic.AtomicInteger
import kotlin.concurrent.thread

class DnsService : VpnService() {
    companion object {
        private var running: DnsService? = null
        // stopService alone cannot destroy a service still bound by Android VPN.
        fun disconnect() { running?.releaseTunnel() }
    }
    override fun onCreate() {
        super.onCreate()
        running = this
    }
    private val persistHits = Runnable { Protection.save() }
    private fun recordHit() {
        Protection.hits++
        if (!main.hasCallbacks(persistHits)) main.postDelayed(persistHits,1000)
    }
    private fun releaseTunnel() {
        if (main.hasCallbacks(persistHits)) {
            main.removeCallbacks(persistHits)
            Protection.save()
        }
        val tunnel = active
        active = null
        tunnel?.close()
        stopForeground(STOP_FOREGROUND_REMOVE)
    }
    private val main = Handler(Looper.getMainLooper())
    private var active: Tunnel? = null
    private val cm by lazy { getSystemService(ConnectivityManager::class.java) }

    override fun onStartCommand(intent: Intent?, flags: Int, id: Int): Int {
        if (intent?.action == "pause") {
            Protection.pause(this)
            stopSelf()
            return START_NOT_STICKY
        }
        try {
            if (!Protection.enabled || !Protection.dns) {
                stopSelf()
                return START_NOT_STICKY
            }
            val channel = "protection"
            getSystemService(NotificationManager::class.java).createNotificationChannel(
                NotificationChannel(channel, "保护状态", NotificationManager.IMPORTANCE_LOW))
            val home = PendingIntent.getActivity(this, 0, Intent(this, MainActivity::class.java), PendingIntent.FLAG_IMMUTABLE)
            val pause = PendingIntent.getService(this, 1, Intent(this, DnsService::class.java)
                .setAction("pause"), PendingIntent.FLAG_IMMUTABLE)
            startForeground(1, Notification.Builder(this, channel).setSmallIcon(R.drawable.bird)
                .setContentTitle("净启正在过滤 DNS").setContentText("仅处理 DNS 查询 · 点按管理")
                .setContentIntent(home).setOngoing(true)
                .addAction(Notification.Action.Builder(null, "暂停保护", pause).build()).build())
            val builder = Builder().setSession("净启 · DNS 过滤").setConfigureIntent(home)
                .addAddress("192.0.2.1", 32).addDnsServer(Packet.address).addRoute(Packet.address, 32)
                .allowFamily(OsConstants.AF_INET6).setBlocking(true).setMtu(1500)

            Protection.exceptions.forEach {
                try { builder.addDisallowedApplication(it) }
                catch (_: android.content.pm.PackageManager.NameNotFoundException) { }
            }
            val tunnel = Tunnel(checkNotNull(builder.establish()))
            active?.close()
            active = tunnel
            Protection.connected = true
            Protection.forwarded = 0
            Protection.failures = 0
            thread(name = "pure-dns") { tunnel.read() }
        } catch (_: Exception) {
            fail("VPN 建立失败，请检查系统授权或其他 VPN")
        }
        return START_NOT_STICKY
    }

    private fun fail(reason: String) {
        Protection.connected = false
        Protection.enabled = Protection.skip && Protection.bound
        Protection.message = reason
        releaseTunnel()
        stopSelf()
    }
    override fun onRevoke() { main.post { fail("VPN 已被系统断开") } }
    override fun onDestroy() {
        if (running === this) running = null
        releaseTunnel()
        Protection.connected = false
        if (Protection.dns && !Protection.assisting) Protection.enabled = false
        super.onDestroy()
    }

    @Suppress("DEPRECATION")
    private fun underlying(): Network? {
        val activeNetwork = cm.activeNetwork
        val caps = cm.getNetworkCapabilities(activeNetwork)
        if (caps?.hasCapability(NetworkCapabilities.NET_CAPABILITY_NOT_VPN) == true) return activeNetwork
        val networks = cm.allNetworks
        return networks.mapNotNull { n ->
            val cap = cm.getNetworkCapabilities(n) ?: return@mapNotNull null
            if (!cap.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET) ||
                !cap.hasCapability(NetworkCapabilities.NET_CAPABILITY_NOT_VPN)) null
            else n to ((if (cap.hasCapability(NetworkCapabilities.NET_CAPABILITY_VALIDATED)) 4 else 0)
                    + (if (cap.hasTransport(NetworkCapabilities.TRANSPORT_WIFI)) 2 else 0))
        }.maxByOrNull { it.second }?.first
    }

    private inner class Tunnel(pfd: ParcelFileDescriptor) {
        private val input = ParcelFileDescriptor.AutoCloseInputStream(pfd)
        private val output = FileOutputStream(pfd.fileDescriptor)
        @Volatile private var closed = false
        private val pending = AtomicInteger()
        fun close() {
            closed = true
            runCatching { input.close() }
        }
        fun read() {
            try {
                val buf = ByteArray(65535)
                while (!closed) {
                    val count = input.read(buf)
                    if (count < 0) break
                    val packet = Packet.parse(buf.copyOf(count)) ?: continue
                    val q = Question.parse(packet.query) ?: continue
                    if (Rules.blocks(q.host)) {
                        send(packet, q.blocked(packet.query))
                        if (q.host != Rules.test) main.post { recordHit() }
                    } else resolve(packet, q)
                }
            } catch (_: Exception) {
                // Unexpected TUN failure must release the route.
            } finally {
                main.post { if (active == this && !closed) fail("DNS 连接中断，已恢复系统网络") }
            }
        }

        @Synchronized private fun send(p: Packet, data: ByteArray) {
            if (closed) return
            try { output.write(p.reply(data)) }
            catch (_: IOException) { main.post { if (active == this && !closed) fail("DNS 响应失败，已断开") } }
        }

        private fun resolve(p: Packet, q: Question) {
            val network = underlying()
            if (network == null || pending.get() >= 96) {
                send(p, q.error(p.query, 2))
                main.post { Protection.failures++ }
                return
            }
            pending.incrementAndGet()
            fun finish(data: ByteArray?) {
                pending.decrementAndGet()
                if (closed) return
                val ok = data != null && data.size in 12..1472
                if (ok && Alias.blocked(data!!, q.host)) {
                    send(p, q.blocked(p.query))
                    main.post { recordHit() }
                    return
                }
                send(p, if (ok) data!! else q.error(p.query, 2))
                main.post { if (ok) Protection.forwarded++ else Protection.failures++ }
            }
            try {
                DnsResolver.getInstance().rawQuery(network, p.query, DnsResolver.FLAG_EMPTY,
                    Executor { it.run() }, null, object : DnsResolver.Callback<ByteArray> {
                        override fun onAnswer(answer: ByteArray, rcode: Int) = finish(answer)
                        override fun onError(error: DnsResolver.DnsException) = finish(null)
                    })
            } catch (_: Exception) { finish(null) }
        }
    }
}
