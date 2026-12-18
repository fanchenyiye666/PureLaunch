package cn.purelaunch

import java.util.concurrent.TimeUnit

/** Only Android's owner profile and ordinary app UIDs. Never execute arbitrary input. */
object NetworkLimit {
    private const val base = "/system/bin/cmd netpolicy"
    private const val denied = "restrict-background-blacklist"
    private const val allowed = "restrict-background-whitelist"
    fun command(uid: Int, limit: Boolean): String {
        require(uid in 10000..19999)
        return "$base ${if (limit) "add" else "remove"} $denied $uid"
    }
    fun contains(output: String, uid: Int): Boolean {
        require(output.contains("UIDs:") && !output.contains("Exception"))
        return output.substringAfter("UIDs:").split(Regex("[,\\s]+")).any { it.toIntOrNull() == uid }
    }
    private fun run(cmd: String, root: Boolean): String {
        val argv = if (root) listOf("su","-c",cmd) else cmd.split(' ')
        val process = ProcessBuilder(argv).redirectErrorStream(true).start()
        return try {
            check(process.waitFor(15,TimeUnit.SECONDS) && process.exitValue() == 0)
            process.inputStream.bufferedReader().use { it.readText() }
        } finally {
            if (process.isAlive) process.destroyForcibly()
            process.inputStream.close()
        }
    }

    // -1 error, 0 unrestricted, 1 limited, 2 explicit system allowance (preserve it).
    fun apply(uid: Int, action: Int, root: Boolean): Int = runCatching {
        require(uid in 10000..19999 && action in 0..2)
        fun has(list: String) = contains(run("$base list $list",root), uid)
        if (has(allowed)) return 2
        val before = has(denied)
        if (action == 0 || before == (action == 1)) return if (before) 1 else 0
        run(command(uid,action == 1), root)
        if (has(denied)) 1 else 0
    }.getOrDefault(-1)
}
