package cn.purelaunch

import android.content.*
import android.os.IBinder
import androidx.annotation.Keep
import kotlinx.coroutines.*
import rikka.shizuku.Shizuku
import java.util.concurrent.TimeUnit
import kotlin.system.exitProcess

// No caller-controlled package names, command arguments, paths or arbitrary shell IPC.
object PowerBridge {
    fun command(enable: Boolean) = "/system/bin/cmd deviceidle whitelist " +
        (if (enable) "+" else "-") + "cn.purelaunch"

    fun execute(enable: Boolean, root: Boolean): Boolean {
        val cmd = command(enable)
        val argv = if (root) listOf("su","-c",cmd) else cmd.split(' ')
        val p = ProcessBuilder(argv).redirectErrorStream(true).start()
        return try { p.waitFor(15, TimeUnit.SECONDS) && p.exitValue() == 0 }
        finally { if (p.isAlive) p.destroyForcibly(); p.inputStream.close() }
    }

    suspend fun viaShizuku(c: Context, enable: Boolean, uid: Int?, action: Int): Int {
        val args = Shizuku.UserServiceArgs(ComponentName(c, PowerUserService::class.java))
            .daemon(false).tag("pure-power").processNameSuffix("power").version(3)
        val binder = CompletableDeferred<IBinder>()
        val conn = object : ServiceConnection {
            override fun onServiceConnected(name: ComponentName, service: IBinder) { binder.complete(service) }
            override fun onServiceDisconnected(name: ComponentName) { binder.cancel() }
        }
        try {
            Shizuku.bindUserService(args,conn)
            val api = IPower.Stub.asInterface(withTimeout(8000) { binder.await() })
            return withContext(Dispatchers.IO) {
                if (uid == null) { if (api.applyExemption(enable)) 1 else -1 }
                else api.networkLimit(uid,action)
            }
        } finally {
            runCatching { Shizuku.unbindUserService(args,conn,true) }
        }
    }
}

@Keep
class PowerUserService : IPower.Stub() {
    override fun applyExemption(enable: Boolean) =
        runCatching { PowerBridge.execute(enable, false) }.getOrDefault(false)
    override fun networkLimit(uid: Int, action: Int) = NetworkLimit.apply(uid,action,false)
    override fun destroy() { exitProcess(0) }
}
