package com.forest.app

import com.forest.app.domain.PcSyncProtocol
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class PcSyncProtocolTest {
    @Test
    fun normalizesAddressForms() {
        assertEquals("http://192.168.1.10:47821", PcSyncProtocol.normalizeAddress("192.168.1.10"))
        assertEquals("http://192.168.1.10:47821", PcSyncProtocol.normalizeAddress(" 192.168.1.10:47821 "))
        assertEquals("http://192.168.1.10:47821", PcSyncProtocol.normalizeAddress("http://192.168.1.10:47821/"))
        assertEquals("https://pc.local:9000", PcSyncProtocol.normalizeAddress("https://pc.local:9000"))
        assertEquals("", PcSyncProtocol.normalizeAddress(""))
        assertEquals("", PcSyncProtocol.normalizeAddress("not an address"))
        assertEquals("", PcSyncProtocol.normalizeAddress("ftp://192.168.1.10"))
    }

    @Test
    fun buildsSyncUrlAndCleansCode() {
        assertEquals(
            "http://192.168.1.10:47821/api/sync",
            PcSyncProtocol.syncUrl(PcSyncProtocol.normalizeAddress("192.168.1.10"))
        )
        assertEquals("123456", PcSyncProtocol.cleanCode(" 12-34-5678 "))
        assertEquals("456", PcSyncProtocol.cleanCode("\u0661\u0662\u0663456"))
    }

    @Test
    fun parsesSuccessAndErrors() {
        val ok = PcSyncProtocol.parseResponse(
            "{\"ok\":true,\"events\":3,\"tasks\":2,\"notes\":1}",
            200
        )
        assertTrue(ok.ok)
        assertEquals(3, ok.events)
        assertEquals(2, ok.tasks)
        assertEquals(1, ok.notes)

        val badCode = PcSyncProtocol.parseResponse("{\"ok\":false,\"error\":\"bad_code\"}", 403)
        assertFalse(badCode.ok)
        assertEquals("bad_code", badCode.error)

        val html = PcSyncProtocol.parseResponse("<html>nope</html>", 500)
        assertFalse(html.ok)
        assertEquals("server", html.error)
    }
}
