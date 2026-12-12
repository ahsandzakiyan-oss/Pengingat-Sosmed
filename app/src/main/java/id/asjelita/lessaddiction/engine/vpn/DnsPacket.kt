package id.asjelita.lessaddiction.engine.vpn

/**
 * Membaca dan membuat paket IPv4/UDP berisi DNS, hanya sebatas yang dibutuhkan
 * penyaring DNS lokal. Tidak ada isi lain yang dibaca atau disimpan.
 */
object DnsPacket {

    /** Permintaan DNS yang dibaca dari antarmuka VPN. */
    class Query(
        val srcIp: ByteArray,
        val dstIp: ByteArray,
        val srcPort: Int,
        val dstPort: Int,
        /** Muatan DNS lengkap (header + pertanyaan + tambahan). */
        val dns: ByteArray,
        /** Nama yang ditanyakan, mis. "www.youtube.com". */
        val name: String,
        /** Panjang header + bagian pertanyaan (tanpa record tambahan). */
        val questionEnd: Int,
    )

    /** Mengembalikan null bila paket bukan permintaan DNS IPv4/UDP yang valid. */
    fun parse(packet: ByteArray, length: Int): Query? {
        if (length < 28) return null
        val version = (packet[0].toInt() shr 4) and 0xF
        if (version != 4) return null
        val ihl = (packet[0].toInt() and 0xF) * 4
        if (ihl < 20 || length < ihl + 8) return null
        if (packet[9].toInt() and 0xFF != 17) return null // bukan UDP
        val totalLen = u16(packet, 2).coerceAtMost(length)
        val srcPort = u16(packet, ihl)
        val dstPort = u16(packet, ihl + 2)
        if (dstPort != 53) return null
        val udpLen = u16(packet, ihl + 4)
        val dnsStart = ihl + 8
        val dnsEnd = minOf(totalLen, ihl + udpLen)
        if (dnsEnd - dnsStart < 12) return null
        val dns = packet.copyOfRange(dnsStart, dnsEnd)
        if (u16(dns, 4) < 1) return null // tidak ada pertanyaan

        // Nama pada pertanyaan pertama.
        val sb = StringBuilder()
        var i = 12
        while (true) {
            if (i >= dns.size) return null
            val len = dns[i].toInt() and 0xFF
            if (len == 0) { i++; break }
            if (len and 0xC0 != 0) return null // kompresi tidak dipakai di pertanyaan
            if (i + 1 + len > dns.size) return null
            if (sb.isNotEmpty()) sb.append('.')
            for (k in 0 until len) sb.append((dns[i + 1 + k].toInt() and 0xFF).toChar())
            i += 1 + len
        }
        val questionEnd = i + 4 // QTYPE + QCLASS
        if (questionEnd > dns.size) return null

        return Query(
            srcIp = packet.copyOfRange(12, 16),
            dstIp = packet.copyOfRange(16, 20),
            srcPort = srcPort,
            dstPort = dstPort,
            dns = dns,
            name = sb.toString().lowercase(),
            questionEnd = questionEnd,
        )
    }

    /** Jawaban "domain tidak ada" (NXDOMAIN) untuk situs yang diblokir. */
    fun blockedResponse(q: Query): ByteArray {
        val dns = q.dns.copyOfRange(0, q.questionEnd)
        val rd = dns[2].toInt() and 0x01
        dns[2] = (0x80 or (dns[2].toInt() and 0x78) or rd).toByte() // QR=1, opcode tetap, RD disalin
        dns[3] = (0x80 or 0x03).toByte() // RA=1, RCODE=3 (NXDOMAIN)
        dns[4] = 0; dns[5] = 1 // QDCOUNT = 1
        for (k in 6..11) dns[k] = 0 // ANCOUNT, NSCOUNT, ARCOUNT = 0
        return wrap(q, dns)
    }

    /** Membungkus jawaban DNS ke paket IPv4/UDP balasan untuk aplikasi peminta. */
    fun wrap(q: Query, dns: ByteArray): ByteArray {
        val total = 20 + 8 + dns.size
        val p = ByteArray(total)
        p[0] = 0x45
        put16(p, 2, total)
        p[6] = 0x40 // Don't Fragment
        p[8] = 64 // TTL
        p[9] = 17 // UDP
        System.arraycopy(q.dstIp, 0, p, 12, 4) // dari server DNS virtual
        System.arraycopy(q.srcIp, 0, p, 16, 4) // ke aplikasi peminta
        put16(p, 10, checksum(p, 0, 20))
        put16(p, 20, q.dstPort)
        put16(p, 22, q.srcPort)
        put16(p, 24, 8 + dns.size)
        // Checksum UDP 0 = tidak dipakai (diizinkan pada IPv4).
        System.arraycopy(dns, 0, p, 28, dns.size)
        return p
    }

    private fun u16(b: ByteArray, off: Int): Int = ((b[off].toInt() and 0xFF) shl 8) or (b[off + 1].toInt() and 0xFF)

    private fun put16(b: ByteArray, off: Int, v: Int) {
        b[off] = (v shr 8).toByte()
        b[off + 1] = v.toByte()
    }

    private fun checksum(b: ByteArray, off: Int, len: Int): Int {
        var sum = 0L
        var i = off
        while (i < off + len - 1) {
            sum += u16(b, i)
            i += 2
        }
        if (len % 2 == 1) sum += (b[off + len - 1].toInt() and 0xFF) shl 8
        while (sum shr 16 != 0L) sum = (sum and 0xFFFF) + (sum shr 16)
        return (sum.inv() and 0xFFFF).toInt()
    }
}
