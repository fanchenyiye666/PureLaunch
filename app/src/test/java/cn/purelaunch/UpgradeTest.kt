package cn.purelaunch

import org.junit.Assert.*
import org.junit.Test

class UpgradeTest {
    @Test fun layersAreBounded() {
        val s = SkipWindow()
        s.enter("test",1000)
        repeat(4) {
            assertTrue(s.accept("button$it",1000L + it * 600))
            assertTrue(s.ownClick(1100L + it * 600))
        }
        s.enter("test",5000)
        assertFalse(s.accept("fifth",5000))
    }
    @Test fun sameNodeDoesNotRepeat() {
        val s = SkipWindow()
        s.enter("test",0)
        assertTrue(s.accept("a",10))
        assertFalse(s.accept("a",800))
        s.absent(1100)
        assertFalse(s.accept("a",1120))
        s.absent(1300)
        s.absent(1490)
        assertTrue(s.accept("a",1700))
        assertFalse(s.accept("b",1800))
        s.stop()
        assertFalse(s.accept("b",2100))
    }
    @Test fun launchTimeout() {
        val s = SkipWindow()
        s.enter("x",100)
        assertFalse(s.active(12100))
        s.enter("other",12000)
        assertTrue(s.active(23999))
        assertFalse(s.active(24000))
    }
    @Test fun genericControlIds() {
        assertEquals(3,SkipPolicy.confidence("","vendor_ad_closed",true,false))
        assertEquals(3,SkipPolicy.confidence("5 | 跳过","tv_skip",false,true))
        assertEquals(0,SkipPolicy.confidence("","close",true,true))
        assertEquals(0,SkipPolicy.confidence("跳过","guide_skip",true,true))
        assertEquals(0,SkipPolicy.confidence("","ad_close",false,false))
        assertEquals(0,SkipPolicy.confidence("跳过","skip",false,false))
    }
    @Test fun dedicatedAdHostNames() {
        assertTrue(Rules.blocks("splash-ad12.example.com"))
        assertTrue(Rules.blocks("adsdk.example.com"))
        assertFalse(Rules.blocks("adsdk.com"))
        assertFalse(Rules.blocks("download.example.com"))
        assertFalse(Rules.blocks("adsdk-news.example.com"))
    }
    @Test fun skipVariations() {
        for (label in listOf("5s | 跳过","跳过（12秒）","Skip Ad","跳过广告 3s","关闭广告"))
            assertTrue(label, SkipPolicy.matches(label,true))
        for (label in listOf("下一步","关闭","广告","5","跳过并领取","跳过登录","skip tutorial","跳过 999秒"))
            assertFalse(label, SkipPolicy.matches(label,true))
        assertFalse(SkipPolicy.matches("跳过 5s",false))
    }
    @Test fun wifiDomainsDontBlockWholeSite() {
        assertTrue(Rules.blocks("a.wkanx.com"))
        for (host in listOf("wifi.com","www.wifi.com","51y5.net","api.51y5.net","wkanx.com"))
            assertFalse(Rules.blocks(host))
    }

    private fun response() = byteArrayOf(
        1,2,-127,-128,0,1,0,1,0,0,0,0,
        1,97,3,99,111,109,0,0,1,0,1,
        -64,12,0,5,0,1,0,0,0,60,0,13,
        1,97,5,119,107,97,110,120,3,99,111,109,0)
    @Test fun aliasChainAndOwner() {
        assertTrue(Alias.blocked(response(),"a.com"))
        assertFalse(Alias.blocked(response(),"normal.com"))
        assertFalse(Alias.blocked(response().apply { this[24] = 14 },"a.com"))
    }
    @Test fun corruptAliasIsIgnored() {
        val bytes = response()
        for (i in bytes.indices) assertFalse(Alias.blocked(bytes.copyOf(i),"a.com"))
        assertFalse(Alias.blocked(bytes.apply { this[24] = 23 },"a.com"))
    }
    @Test fun enhancementIsFixedScope() {
        assertEquals("/system/bin/cmd deviceidle whitelist +cn.purelaunch",PowerBridge.command(true))
        assertEquals("/system/bin/cmd deviceidle whitelist -cn.purelaunch",PowerBridge.command(false))
    }
}
