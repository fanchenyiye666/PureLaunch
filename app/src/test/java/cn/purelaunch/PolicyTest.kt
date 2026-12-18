package cn.purelaunch

import org.junit.Assert.*
import org.junit.Test
import kotlin.random.Random

class PolicyTest {
    private val q = byteArrayOf(12, 34, 1, 0, 0, 1, 0, 0, 0, 0, 0, 0,
        2,97,100,7,116,111,117,116,105,97,111,3,99,111,109,0,0,1,0,1)
    private val frame = byteArrayOf(69,0,0,(28 + q.size).toByte(),0,0,0,0,64,17,0,0,
        10,0,0,2,-64,0,2,53,42,1,0,53,0,(8 + q.size).toByte(),0,0) + q

    @Test fun exactAndSuffix() {
        assertTrue(Rules.blocks("AD.TOUTIAO.COM."))
        assertTrue(Rules.blocks("a.b.ad.toutiao.com"))
        assertTrue(Rules.blocks(Rules.test))
    }
    @Test fun neverMatchSiblingOrParent() {
        for (name in listOf("bad.toutiao.com","toutiao.com","ad.toutiao.com.cn","app.bilibili.com","www.taobao.com"))
            assertFalse(Rules.blocks(name))
    }
    @Test fun dnsResponse() {
        val question = Question.parse(q)!!
        assertEquals("ad.toutiao.com",question.host)
        val r = question.error(q,3)
        assertEquals(0x81,r[2].toInt() and 255)
        assertEquals(0x83,r[3].toInt() and 255)
        assertArrayEquals(q.copyOfRange(4,q.size),r.copyOfRange(4,r.size))
    }
    @Test fun fragmentAndTcpIgnored() {
        for ((i,n) in listOf(6 to 32,9 to 6,19 to 52,23 to 80,25 to 1,0 to 79))
            assertNull(Packet.parse(frame.copyOf().apply { this[i] = n.toByte() }))
    }
    @Test fun packetResponse() {
        val p = Packet.parse(frame)!!
        assertArrayEquals(q,p.query)
        val out = p.reply(Question.parse(q)!!.error(q,2))
        assertEquals(0,Packet.checksum(out))
        assertArrayEquals(byteArrayOf(-64,0,2,53,10,0,0,2,0,53,42,1),out.copyOfRange(12,24))
        assertEquals(12,out[28].toInt())
        assertEquals(34,out[29].toInt())
    }
    @Test fun malformedQuestions() {
        for (i in q.indices) assertNull(Question.parse(q.copyOf(i)))
        for ((i,n) in listOf(12 to 192,5 to 2,2 to 128,13 to 46,15 to 64))
            assertNull(Question.parse(q.copyOf().apply { this[i] = n.toByte() }))
    }
    @Test fun randomGarbageDoesNotCrash() {
        val random = Random(1)
        repeat(10000) {
            val noise = random.nextBytes(random.nextInt(600))
            Packet.parse(noise)
            Question.parse(q.copyOf(12) + noise)
        }
    }
    @Test fun explicitSkipOnly() {
        assertTrue(SkipPolicy.matches("跳过广告",false))
        assertTrue(SkipPolicy.matches("跳过 (3s)",true))
        assertTrue(SkipPolicy.matches("5秒跳过",true))
        assertFalse(SkipPolicy.matches("跳过",false))
        assertFalse(SkipPolicy.matches("跳过 3s",false))
        for (text in listOf("跳过教程","不跳过广告","跳过并购买","去看看","跳过登录","跳过广告领取奖励"))
            assertFalse(SkipPolicy.matches(text,true))
    }
    @Test fun positionGuard() {
        assertTrue(SkipPolicy.corner(800,100,1010,200,1080,2340))
        assertFalse(SkipPolicy.corner(0,100,1010,220,1080,2340))
        assertFalse(SkipPolicy.corner(800,900,1020,1050,1080,2340))
        assertFalse(SkipPolicy.corner(800,50,1020,500,1080,2340))
    }
    @Test fun shortNegativeTtl() {
        val question = Question.parse(q)!!
        val reply = question.blocked(q)
        assertEquals(q.size+34,reply.size)
        assertEquals(1,reply[9].toInt())
        assertEquals(15,reply.last().toInt())
        assertEquals(15,reply[q.size+9].toInt())
        assertEquals(3,reply[3].toInt() and 15)
    }
    @Test fun uidScope() {
        assertFalse(NetworkLimit.contains("Restrict background blacklisted UIDs: 11234 12123", 11230))
        assertTrue(NetworkLimit.contains("Restrict background blacklisted UIDs: 11234 12123", 11234))
        assertTrue(runCatching { NetworkLimit.command(1000,true) }.isFailure)
        assertTrue(runCatching { NetworkLimit.command(110000,true) }.isFailure)
        assertTrue(runCatching { NetworkLimit.contains("not supported",10221) }.isFailure)
        assertTrue(NetworkLimit.command(11001,false).endsWith("remove restrict-background-blacklist 11001"))
    }
}
