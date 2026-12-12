package id.asjelita.lessaddiction

import id.asjelita.lessaddiction.engine.vpn.DnsPacket
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Test
import java.nio.ByteBuffer

class DnsPacketTest {

    private fun query(name: String, withEdns: Boolean = true): ByteArray {
        val dns = ByteBuffer.allocate(512)
        dns.putShort(0x1234.toShort()).putShort(0x0100.toShort()).putShort(1.toShort()).putShort(0.toShort()).putShort(0.toShort())
            .putShort((if (withEdns) 1 else 0).toShort())
        name.split('.').forEach { l -> dns.put(l.length.toByte()); dns.put(l.toByteArray()) }
        dns.put(0.toByte()).putShort(1.toShort()).putShort(1.toShort())
        if (withEdns) dns.put(byteArrayOf(0, 0, 41, 16, 0, 0, 0, 0, 0, 0, 0))
        val payload = dns.array().copyOf(dns.position())
        val total = 20 + 8 + payload.size
        val p = ByteBuffer.allocate(total)
        p.put(0x45.toByte()).put(0.toByte()).putShort(total.toShort()).putShort(0.toShort()).putShort(0x4000.toShort())
            .put(64.toByte()).put(17.toByte()).putShort(0.toShort())
        p.put(byteArrayOf(10, 111, 222.toByte(), 1)).put(byteArrayOf(10, 111, 222.toByte(), 2))
        p.putShort(40000.toShort()).putShort(53.toShort()).putShort((8 + payload.size).toShort()).putShort(0.toShort())
        p.put(payload)
        return p.array()
    }

    private fun u16(b: ByteArray, off: Int) = ((b[off].toInt() and 0xFF) shl 8) or (b[off + 1].toInt() and 0xFF)

    private fun ipChecksumOk(p: ByteArray): Boolean {
        var sum = 0L
        for (i in 0 until 20 step 2) sum += u16(p, i)
        while (sum shr 16 != 0L) sum = (sum and 0xFFFF) + (sum shr 16)
        return sum == 0xFFFFL
    }

    @Test fun parsesQueryName() {
        val pkt = query("m.YouTube.com")
        val q = assertNotNullAnd(DnsPacket.parse(pkt, pkt.size))
        assertEquals("m.youtube.com", q.name)
        assertEquals(40000, q.srcPort)
        assertEquals(53, q.dstPort)
    }

    @Test fun blockedResponseIsNxdomainWithValidHeaders() {
        val pkt = query("youtube.com")
        val q = assertNotNullAnd(DnsPacket.parse(pkt, pkt.size))
        val r = DnsPacket.blockedResponse(q)
        assertEquals(r.size, u16(r, 2)) // panjang IP
        assertEquals(true, ipChecksumOk(r))
        assertArrayEquals(byteArrayOf(10, 111, 222.toByte(), 2), r.copyOfRange(12, 16)) // dari DNS virtual
        assertArrayEquals(byteArrayOf(10, 111, 222.toByte(), 1), r.copyOfRange(16, 20)) // ke peminta
        assertEquals(53, u16(r, 20))
        assertEquals(40000, u16(r, 22))
        val dns = r.copyOfRange(28, r.size)
        assertEquals(0x1234, u16(dns, 0)) // ID sama
        assertEquals(0x81, dns[2].toInt() and 0xFF) // QR + RD
        assertEquals(0x83, dns[3].toInt() and 0xFF) // RA + NXDOMAIN
        assertEquals(1, u16(dns, 4))
        assertEquals(0, u16(dns, 6) + u16(dns, 8) + u16(dns, 10)) // tanpa record tambahan
    }

    @Test fun ignoresNonDnsAndTruncated() {
        val pkt = query("a.com")
        pkt[23] = 80 // port tujuan 80, bukan 53
        assertNull(DnsPacket.parse(pkt, pkt.size))
        val ok = query("a.com")
        assertNull(DnsPacket.parse(ok, 30))
        val v6 = query("a.com").also { it[0] = 0x60 }
        assertNull(DnsPacket.parse(v6, v6.size))
    }

    private fun <T> assertNotNullAnd(v: T?): T {
        assertNotNull(v)
        return v!!
    }
}
