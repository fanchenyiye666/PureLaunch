package cn.purelaunch

import java.util.Locale

object Rules {
    @Volatile var smart = true
    private val adHost = Regex("""(?:splash[-_]?ads?|ads?[-_]?splash|adserver|adservice|adsdk|adcdn|adscdn|adconfig|adexchange|ad-delivery|adnetwork|adtrack|ads-tracker|admob|mobileads|appopenads|startupads)(?:-?[0-9]{1,2})?""")
    fun dedicated(host: String) = host.count { it == '.' } >= 2 &&
        adHost.matches(host.substringBefore('.')) && !host.endsWith(".local")
    const val test = "splash.purelaunch.test"
    @Volatile var domains = setOf(
        "a.wkanx.com", "ad.wkanx.com", "ad.51y5.net", "ad.wifi.com",
        "pangolin-sdk-toutiao.com", "pangolin-sdk-toutiao-b.com", "pangolin-sdk-toutiao1.com",
        "pangolin-dsp-toutiao.com", "pangolin-dsp-toutiao-b.com", "pangolin.snssdk.com",
        "pangolin-hl.snssdk.com", "pangolin-lf.snssdk.com", "pangolin-lq.snssdk.com",
        "ad.toutiao.com", "ad.snssdk.com", "ad.kuaishou.com", "ad.partner.gifshow.com",
        "ad.vivo.com.cn", "ad.xiaomi.com", "ad.oppomobile.com", "ad.meizu.com",
        "ad.hicloud.com", "adsmind.gdtimg.com", "mi.gdt.qq.com", "gdt.qq.com",
        "mobads.baidu.com", "mobads-logs.baidu.com", "cpro.baidu.com", "union.baidu.com",
        "ads.sina.com.cn", "ad.doubleclick.net", "googleads.g.doubleclick.net",
        "pagead2.googlesyndication.com", "ads.flurry.com", "admob.com", "ads.adfox.ru"
    )
        private set

    fun install(extra: Collection<String>) { domains = domains + extra }

    fun blocks(host: String): Boolean {
        var name = host.lowercase(Locale.ROOT).removeSuffix(".")
        if (name == test || smart && dedicated(name)) return true
        while (true) {
            if (name in domains) return true
            val dot = name.indexOf('.')
            if (dot < 0) return false
            name = name.substring(dot + 1)
        }
    }
}

private fun ByteArray.u(i: Int) = this[i].toInt() and 255
private fun ByteArray.word(i: Int) = u(i) * 256 + u(i + 1)
private fun ByteArray.put(i: Int, n: Int) {
    this[i] = (n ushr 8).toByte()
    this[i + 1] = n.toByte()
}

data class Question(val host: String, val end: Int) {
    companion object {
        fun parse(q: ByteArray): Question? {
            if (q.size < 17 || q.word(2) and 0xf800 != 0 || q.word(4) != 1) return null
            var pos = 12
            val labels = mutableListOf<String>()
            while (pos < q.size) {
                val n = q.u(pos++)
                if (pos > 267 || n > 63 || pos + n > q.size) return null
                if (n == 0) return if (pos + 4 <= q.size)
                    Question(labels.joinToString(".").lowercase(Locale.ROOT), pos + 4) else null
                if ((pos until pos + n).any { q.u(it) !in 33..126 || q.u(it) == 46 }) return null
                labels.add(String(q, pos, n, Charsets.US_ASCII))
                pos += n
            }
            return null
        }
    }

    // RFC 2308: small negative TTL, scoped to the blocked name. Resolvers may ignore it.
    fun blocked(q: ByteArray): ByteArray {
        val answer = error(q,3)
        if (q.word(end-2) != 1 || host.isBlank()) return answer
        answer.put(8,1)
        return answer + byteArrayOf(
            -64,12, 0,6, 0,1, 0,0,0,15, 0,22, // NAME, SOA, IN, TTL, length
            0,0, 0,0,0,1, 0,0,0,15, 0,0,0,15, 0,0,0,60, 0,0,0,15)
    }

    // Echo a single question. Do not copy EDNS options or cached answer records.
    fun error(q: ByteArray, code: Int) = q.copyOf(end).apply {
        put(2, 0x8080 or (q.word(2) and 0x110) or code)
        fill(0, 6, 12)
    }
}

class Packet private constructor(val frame: ByteArray, val query: ByteArray) {
    companion object {
        const val address = "192.0.2.53"
        fun parse(b: ByteArray): Packet? {
            if (b.size < 40 || b.u(0) ushr 4 != 4 || b.word(2) != b.size ||
                b.u(9) != 17 || b.word(6) and 0x3fff != 0 ||
                b.word(16) != 0xc000 || b.word(18) != 0x0235) return null
            val h = (b.u(0) and 15) * 4
            if (h < 20 || h + 20 > b.size || b.word(h + 2) != 53 ||
                b.word(h + 4) != b.size - h) return null
            return Packet(b, b.copyOfRange(h + 8, b.size))
        }

        fun checksum(b: ByteArray): Int {
            var sum = (0 until 20 step 2).sumOf { b.word(it) }
            while (sum > 65535) sum = (sum and 65535) + (sum ushr 16)
            return sum.inv() and 65535
        }
    }

    fun reply(dns: ByteArray) = ByteArray(28 + dns.size).apply {
        this[0] = 0x45
        put(2, size)
        this[8] = 64
        this[9] = 17
        frame.copyInto(this, 12, 16, 20)
        frame.copyInto(this, 16, 12, 16)
        put(10, checksum(this))
        put(20, 53)
        put(22, frame.word((frame.u(0) and 15) * 4))
        put(24, dns.size + 8)
        // IPv4 permits a zero UDP checksum.
        dns.copyInto(this, 28)
        query.copyInto(this, 28, 0, 2)
    }
}
