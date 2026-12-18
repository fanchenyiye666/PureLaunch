package cn.purelaunch

// Follow only CNAMEs belonging to the original question, never unrelated records.
// Unrecognised or malformed upstream responses must not create new block matches.
object Alias {
    fun blocked(data: ByteArray, host: String): Boolean = runCatching {
        fun u(at: Int) = data[at].toInt() and 255
        fun word(i: Int) = (u(i) shl 8) or u(i+1)
        fun name(start: Int): Pair<String, Int> {
            var i = start
            var next = -1
            val labels = mutableListOf<String>()
            repeat(128) {
                val n = u(i)
                if (n == 0) return labels.joinToString(".").lowercase() to (if (next < 0) i + 1 else next)
                if (n >= 192) {
                    val offset = word(i) and 0x3fff
                    require(offset in 12 until i)
                    if (next < 0) next = i + 2
                    i = offset
                } else {
                    require(n in 1..63)
                    i++
                    require((i until i+n).all { u(it) in 33..126 && u(it) != 46 })
                    labels.add(String(data, i, n, Charsets.US_ASCII))
                    i += n
                }
            }
            error("invalid DNS name")
        }
        if (word(2) and 0xfa0f != 0x8000 || word(4) != 1 || word(6) !in 1..64) return false
        val (owner, end) = name(12)
        if (owner != host) return false
        var pos = end + 4
        val cnames = mutableMapOf<String,String>()
        repeat(word(6)) {
            val (from, rr) = name(pos)
            pos = rr + 10 + word(rr+8)
            require(pos <= data.size)
            if (word(rr) == 5 && word(rr+2) == 1) {
                val (target, next) = name(rr+10)
                require(next == pos)
                cnames[from] = target
            }
        }
        var current = owner
        repeat(12) {
            current = cnames[current] ?: return false
            if (Rules.blocks(current)) return true
        }
        false
    }.getOrDefault(false)
}
