package id.asjelita.lessaddiction.engine.vpn

import android.content.Context
import android.content.Intent
import android.net.VpnService
import android.os.ParcelFileDescriptor
import id.asjelita.lessaddiction.LessAddictionApp
import id.asjelita.lessaddiction.domain.blocking.BlockInputs
import id.asjelita.lessaddiction.domain.blocking.BlockPolicy
import id.asjelita.lessaddiction.domain.blocking.BlockState
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import java.io.FileInputStream
import java.io.FileOutputStream
import java.net.DatagramPacket
import java.net.DatagramSocket
import java.net.InetAddress

/**
 * Penyaring DNS lokal untuk blokir situs.
 *
 * VPN ini hanya menerima lalu lintas ke satu alamat DNS virtual (10.111.222.2).
 * Semua lalu lintas lain tetap lewat jaringan biasa. Untuk setiap nama domain:
 *  - bila sedang diblokir (manual, Blokir Cepat, sesi fokus, atau jadwal) → dijawab "tidak ada";
 *  - bila tidak → diteruskan ke DNS publik dan jawabannya dikembalikan apa adanya.
 * Nama domain tidak pernah disimpan atau dikirim ke mana pun selain server DNS tersebut.
 */
class DnsVpnService : VpnService() {

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private var tun: ParcelFileDescriptor? = null
    private var loop: Job? = null
    private var inputsJob: Job? = null

    @Volatile private var inputs = BlockInputs()
    @Volatile private var cached: BlockState? = null
    @Volatile private var cachedAt = 0L

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (intent?.action == ACTION_STOP) {
            stopVpn()
            stopSelf()
            return START_NOT_STICKY
        }
        if (tun == null) startVpn()
        return START_STICKY
    }

    private fun startVpn() {
        val pfd = runCatching {
            Builder()
                .setSession("LessAddiction")
                .addAddress(VPN_ADDRESS, 32)
                .addDnsServer(VPN_DNS)
                .addRoute(VPN_DNS, 32) // hanya DNS yang lewat VPN
                .setBlocking(true)
                .also { b -> runCatching { b.addDisallowedApplication(packageName) } }
                .establish()
        }.getOrNull()

        if (pfd == null) {
            // Belum ada izin VPN dari pengguna, atau VPN lain sedang aktif.
            running = false
            stopSelf()
            return
        }
        tun = pfd
        running = true

        val c = (application as LessAddictionApp).container
        inputsJob?.cancel()
        inputsJob = scope.launch {
            c.blockingState.inputs.collect {
                inputs = it
                cached = null
            }
        }
        loop = scope.launch { readLoop(pfd) }
    }

    private suspend fun readLoop(pfd: ParcelFileDescriptor) {
        val input = FileInputStream(pfd.fileDescriptor)
        val output = FileOutputStream(pfd.fileDescriptor)
        val buf = ByteArray(32_767)
        while (scope.isActive) {
            val n = try {
                input.read(buf)
            } catch (e: Exception) {
                break
            }
            if (n <= 0) continue
            val q = DnsPacket.parse(buf, n) ?: continue
            if (isBlocked(q.name)) {
                write(output, DnsPacket.blockedResponse(q))
            } else {
                scope.launch { forward(q, output) }
            }
        }
    }

    private fun isBlocked(name: String): Boolean {
        val now = System.currentTimeMillis()
        val state = cached?.takeIf { now - cachedAt < 2_000 }
            ?: BlockPolicy.evaluate(inputs, now).also {
                cached = it
                cachedAt = now
            }
        return state.sourceForDomain(name) != null
    }

    /** Meneruskan pertanyaan ke DNS publik, lalu mengembalikan jawabannya ke aplikasi. */
    private fun forward(q: DnsPacket.Query, output: FileOutputStream) {
        for (server in UPSTREAM) {
            val answer = runCatching {
                DatagramSocket().use { socket ->
                    protect(socket)
                    socket.soTimeout = 4_000
                    val addr = InetAddress.getByName(server)
                    socket.send(DatagramPacket(q.dns, q.dns.size, addr, 53))
                    val resp = ByteArray(4_096)
                    val packet = DatagramPacket(resp, resp.size)
                    socket.receive(packet)
                    resp.copyOf(packet.length)
                }
            }.getOrNull()
            if (answer != null) {
                write(output, DnsPacket.wrap(q, answer))
                return
            }
        }
    }

    private fun write(output: FileOutputStream, packet: ByteArray) {
        synchronized(this) {
            runCatching { output.write(packet) }
        }
    }

    private fun stopVpn() {
        running = false
        loop?.cancel()
        runCatching { tun?.close() }
        tun = null
    }

    /** Pengguna memutus VPN dari pengaturan, atau VPN lain mengambil alih. */
    override fun onRevoke() {
        stopVpn()
        val c = (application as LessAddictionApp).container
        scope.launch { runCatching { c.settings.setSiteBlocking(false) } }
        super.onRevoke()
    }

    override fun onDestroy() {
        stopVpn()
        scope.cancel()
        super.onDestroy()
    }

    companion object {
        private const val ACTION_STOP = "id.asjelita.lessaddiction.vpn.STOP"
        private const val VPN_ADDRESS = "10.111.222.1"
        private const val VPN_DNS = "10.111.222.2"
        private val UPSTREAM = listOf("1.1.1.1", "8.8.8.8")

        /** Sedang berjalan di proses ini. */
        @Volatile var running: Boolean = false
            private set

        /** Null bila izin VPN sudah diberikan; selain itu Intent untuk meminta izin ke pengguna. */
        fun consentIntent(ctx: Context): Intent? = VpnService.prepare(ctx)

        fun start(ctx: Context) {
            if (VpnService.prepare(ctx) != null) return
            runCatching { ctx.startService(Intent(ctx, DnsVpnService::class.java)) }
        }

        fun stop(ctx: Context) {
            runCatching { ctx.startService(Intent(ctx, DnsVpnService::class.java).setAction(ACTION_STOP)) }
        }

        fun sync(ctx: Context, enabled: Boolean) {
            if (enabled) start(ctx) else if (running) stop(ctx)
        }
    }
}
