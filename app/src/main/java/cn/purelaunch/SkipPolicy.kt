package cn.purelaunch

object SkipPolicy {
    private val countdown = """[（(]?(?:[0-9]|1[0-5])(?:秒|s)?[）)]?"""
    private val label = "(?:跳过(?:开屏)?(?:广告)?|关闭广告|skip(?:ads?)?)"
    private val timed = Regex("(?:$label$countdown|$countdown$label)")
    private val explicit = setOf("跳过广告","关闭广告","跳过开屏广告","skipad","skipads")
    private val tokens = Regex("""(?:^|_)(?:skip|skipad|adskip|skipbtn|skipview)(?:_|$)""")
    private val close = Regex("""(?:^|_)(?:close|closed|dismiss)(?:_|$)""")
    private val ad = Regex("""(?:^|_)(?:ad|ads|advert|advertise|advertising|advertisement|splashad|adskip|skipad)(?:_|$)""")
    private val camel = Regex("([a-z0-9])([A-Z])")
    private val reject = Regex("""(?:login|guide|tutorial|onboard|reward|payment|permission|video_player|signup|paywall|thinking)""")
    private val number = Regex("[0-9]s?")
    private val short = setOf("跳过","skip")
    fun norm(s: String) = s.lowercase().filterNot { it.isWhitespace() || it in "|｜·丨" }
    fun matches(text: String, adContext: Boolean): Boolean {
        val t = norm(text)
        return t in explicit || adContext && (t in short || timed.matches(t))
    }
    fun id(value: String) = camel.replace(value.substringAfterLast('/'), "$1_$2").lowercase()
    fun skipId(id: String) = tokens.containsMatchIn(id)
    fun adId(id: String) = ad.containsMatchIn(id)
    fun closeId(id: String) = close.containsMatchIn(id)
    fun hint(id: String) = adId(id) && (id.contains("splash") || id.contains("advert") ||
        id.contains("logo") || id.contains("jump") || id.contains("banner"))
    fun plausible(text: String, id: String) = text.contains("跳过") || text.contains("skip",true) ||
        text.contains("关闭广告") || skipId(id) || adId(id) && closeId(id)

    // A countdown alone, a generic X and a 'skip' on a guide are never sufficient.
    fun confidence(text: String, id: String, evidence: Boolean, splash: Boolean): Int {
        if (reject.containsMatchIn(id)) return 0
        val t = norm(text)
        val named = skipId(id) || closeId(id)
        val adControl = named && adId(id)
        return when {
            t in explicit -> 3
            timed.matches(t) && (evidence || splash || skipId(id) || adControl) -> 3
            t in short && (adControl || evidence || splash && skipId(id)) -> 2
            (t.isEmpty() || t == "关闭" || t == "×" || t == "x" || number.matches(t)) &&
                (adControl && (evidence || splash) || skipId(id) && evidence && splash) -> 3
            else -> 0
        }
    }
    fun corner(left: Int, top: Int, right: Int, bottom: Int, w: Int, h: Int) =
        w > 0 && h > 0 && left >= 0 && right <= w && top >= 0 && bottom <= h &&
            right > left && bottom > top && bottom - top < h * 0.13 && right - left < w * .4 &&
            (left >= w * .56 || right <= w * .35) && (bottom <= h * .25 || top >= h * .72)
}

// An event opens one bounded session. Re-scans never extend its lifetime.
class SkipWindow {
    var app = ""
        private set
    var until = 0L
        private set
    private var lastAction = -1000L
    private var previous: String? = null
    private var attempts = 0
    private var gap = -1L
    private var blocked = false
    fun enter(pkg: String, now: Long) {
        if (app == pkg) return
        app = pkg
        until = now + 12000
        attempts = 0
        gap = -1
        blocked = false
        previous = null
        lastAction = -1000L
    }
    fun active(now: Long) = !blocked && now < until && attempts < 4
    fun stop() { blocked = true }
    fun absent(now: Long) {
        if (gap < 0) gap = now
        if (now - gap >= 100) previous = null
    }
    fun accept(key: String, now: Long): Boolean {
        if (gap >= 0 && now - gap >= 160) previous = null
        gap = -1
        if (!active(now) || now - lastAction < 420 || previous == key) return false
        previous = key
        attempts++
        lastAction = now
        return true
    }
    fun ownClick(now: Long) = now - lastAction in 0..350
}
