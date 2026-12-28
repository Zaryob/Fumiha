package io.github.zaryob.fumiha.share

import android.content.Context
import android.net.ConnectivityManager
import android.net.Uri
import android.net.wifi.WifiManager
import android.os.Build
import android.net.nsd.NsdManager
import android.net.nsd.NsdServiceInfo
import android.provider.Settings
import android.util.Base64
import java.io.DataInputStream
import java.io.DataOutputStream
import java.io.IOException
import java.io.InputStream
import java.io.OutputStream
import java.net.Inet4Address
import java.net.InetAddress
import java.net.InetSocketAddress
import java.net.ServerSocket
import java.net.Socket
import io.github.zaryob.fumiha.data.NEARBY_BOOK_LIMIT_BYTES
import io.github.zaryob.fumiha.data.isNearbyAddress
import java.security.SecureRandom
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import javax.crypto.Cipher
import javax.crypto.Mac
import javax.crypto.spec.GCMParameterSpec
import javax.crypto.spec.SecretKeySpec
import kotlin.concurrent.thread
import org.json.JSONObject

/**
 * A book sent straight from one device to another on the same Wi-Fi; it never goes through a server.
 *
 * The sender listens on the local network, announces itself by mDNS as [SERVICE_TYPE] and shows a
 * QR code of a fumiha://receive link holding its address, its port, its service name, the name it
 * goes by and a key made for this one sending. The receiver, which reads the code with its camera,
 * connects and the book comes in frames sealed with AES-256-GCM under that key: only a device that
 * saw the code can read it, and a changed byte is caught. iOS speaks the same; see NearbyShare.swift.
 *
 * The receiver opens with [GREETING]; the sender answers with [SALT] random bytes, and every frame
 * after is sealed under a key of this connection alone, drawn from the code's key and those bytes
 * ([sessionKey]), so no two connections ever seal under the same key and nonce.
 *
 * Frames: a 4-byte length, then the sealed bytes; the nonce is 4 zero bytes and the frame's number.
 * The first holds the header (JSON: name, format, size, title, author), the rest the file in pieces,
 * and an empty one ends it.
 */
internal object NearbyShare {
    const val SERVICE_TYPE = "_fumiha._tcp."
    /** The second form: the first sealed every connection under the code's key itself. */
    const val GREETING = "FUMIHA2\n"
    const val SALT = 16
    private const val CHUNK = 64 * 1024
    private const val MAX_CLIENTS = 4

    /** [wifi] and [passphrase] name the sender's own hotspot when it was on no Wi-Fi. */
    data class Link(
        val host: String,
        val port: Int,
        val key: ByteArray,
        val service: String,
        val wifi: String = "",
        val passphrase: String = "",
        /** The sender's own name for itself; empty from a build that was not told it. */
        val device: String = "",
    )

    fun parse(uri: Uri?): Link? {
        if (uri?.scheme != "fumiha" || uri.host != "receive") return null
        val host = uri.getQueryParameter("h") ?: return null
        val port = uri.getQueryParameter("p")?.toIntOrNull() ?: return null
        val key = runCatching { Base64.decode(uri.getQueryParameter("k"), Base64.URL_SAFE) }.getOrNull()
            ?.takeIf { it.size == 32 } ?: return null
        return Link(
            host, port, key, uri.getQueryParameter("s").orEmpty(),
            uri.getQueryParameter("w").orEmpty(), uri.getQueryParameter("x").orEmpty(),
            uri.getQueryParameter("d").orEmpty(),
        )
    }

    fun link(
        host: String,
        port: Int,
        key: ByteArray,
        service: String,
        hotspot: HotspotInfo? = null,
        device: String = "",
    ): String =
        "fumiha://receive?h=$host&p=$port&k=" +
            Base64.encodeToString(key, Base64.URL_SAFE or Base64.NO_PADDING or Base64.NO_WRAP) +
            "&s=" + Uri.encode(service) +
            (device.takeIf(String::isNotEmpty)?.let { "&d=" + Uri.encode(it) } ?: "") +
            (hotspot?.let { "&w=" + Uri.encode(it.ssid) + "&x=" + Uri.encode(it.passphrase) } ?: "")

    /**
     * The name this phone is known by, which the other device is shown with the code: the one the
     * reader gave it, or the model it is when nobody has named it.
     */
    fun deviceName(context: Context): String =
        runCatching { Settings.Global.getString(context.contentResolver, Settings.Global.DEVICE_NAME) }
            .getOrNull()?.trim()?.takeIf { it.isNotEmpty() } ?: Build.MODEL

    data class HotspotInfo(val ssid: String, val passphrase: String, val host: String)

    /**
     * A Wi-Fi network of this phone's own, with no internet, for when it is on none: the other
     * device joins it from the code. Android starts and names it; it lasts until [stop].
     */
    class Hotspot(private val context: Context) {
        private var reservation: WifiManager.LocalOnlyHotspotReservation? = null

        /** Set once the wait for the network is given up: one that starts after that is closed at once. */
        @Volatile
        private var givenUp = false

        fun start(): HotspotInfo? {
            val wifi = context.applicationContext.getSystemService(WifiManager::class.java) ?: return null
            val started = CountDownLatch(1)
            var info: Pair<String, String>? = null
            val callback = object : WifiManager.LocalOnlyHotspotCallback() {
                override fun onStarted(reservation: WifiManager.LocalOnlyHotspotReservation) {
                    if (givenUp) return reservation.close()
                    this@Hotspot.reservation = reservation
                    info = if (Build.VERSION.SDK_INT >= 30) {
                        val config = reservation.softApConfiguration
                        @Suppress("DEPRECATION")
                        val ssid = if (Build.VERSION.SDK_INT >= 33) config.wifiSsid?.toString()?.trim('"') else config.ssid
                        ssid.orEmpty() to config.passphrase.orEmpty()
                    } else {
                        @Suppress("DEPRECATION")
                        val config = reservation.wifiConfiguration
                        @Suppress("DEPRECATION")
                        config?.SSID.orEmpty().trim('"') to config?.preSharedKey.orEmpty().trim('"')
                    }
                    started.countDown()
                }
                override fun onFailed(reason: Int) = started.countDown()
                override fun onStopped() = Unit
            }
            try {
                wifi.startLocalOnlyHotspot(callback, android.os.Handler(android.os.Looper.getMainLooper()))
            } catch (_: SecurityException) {
                return null
            } catch (_: IllegalStateException) {
                return null
            }
            started.await(15, TimeUnit.SECONDS)
            val (ssid, passphrase) = info ?: return null.also {
                givenUp = true
                stop()
            }
            // The hotspot's own address shows on its interface a moment after it starts.
            repeat(30) {
                hotspotAddress()?.let { return HotspotInfo(ssid, passphrase, it) }
                Thread.sleep(100)
            }
            stop()
            return null
        }

        fun stop() {
            runCatching { reservation?.close() }
            reservation = null
        }

        private fun hotspotAddress(): String? = java.net.NetworkInterface.getNetworkInterfaces()?.toList().orEmpty()
            .filter { it.isUp && !it.isLoopback && (it.name.contains("ap") || it.name.startsWith("swlan") || it.name.startsWith("wlan")) }
            .flatMap { it.inetAddresses.toList() }
            .firstOrNull { it is Inet4Address && it.isSiteLocalAddress }
            ?.hostAddress
    }

    /** This device's address on the Wi-Fi it is on, or null when it is on none. */
    fun localAddress(context: Context): String? {
        val connectivity = context.getSystemService(ConnectivityManager::class.java) ?: return null
        val network = connectivity.activeNetwork ?: return null
        // Mobile data can hand out private addresses too; only Wi-Fi and Ethernet reach the other device.
        val capabilities = connectivity.getNetworkCapabilities(network) ?: return null
        if (!capabilities.hasTransport(android.net.NetworkCapabilities.TRANSPORT_WIFI) &&
            !capabilities.hasTransport(android.net.NetworkCapabilities.TRANSPORT_ETHERNET)
        ) return null
        return connectivity.getLinkProperties(network)?.linkAddresses
            ?.map { it.address }
            ?.firstOrNull { it is Inet4Address && !it.isLoopbackAddress && it.isSiteLocalAddress }
            ?.hostAddress
    }

    /** The key of one connection: HKDF-SHA256 of the code's [key] with the sender's [salt]. */
    fun sessionKey(key: ByteArray, salt: ByteArray): ByteArray {
        fun hmac(key: ByteArray, data: ByteArray) =
            Mac.getInstance("HmacSHA256").apply { init(SecretKeySpec(key, "HmacSHA256")) }.doFinal(data)
        val pseudoRandom = hmac(salt, key)
        return hmac(pseudoRandom, "fumiha nearby".toByteArray() + byteArrayOf(1))
    }

    class Sealer(private val key: ByteArray) {
        private var counter = 0L

        fun write(out: DataOutputStream, plain: ByteArray, length: Int = plain.size) {
            val cipher = Cipher.getInstance("AES/GCM/NoPadding")
            cipher.init(Cipher.ENCRYPT_MODE, SecretKeySpec(key, "AES"), GCMParameterSpec(128, nonce(counter++)))
            val sealed = cipher.doFinal(plain, 0, length)
            out.writeInt(sealed.size)
            out.write(sealed)
        }

        fun read(input: DataInputStream): ByteArray {
            val length = input.readInt()
            if (length !in 16..CHUNK + 16) throw IOException("Bad frame")
            val sealed = ByteArray(length)
            input.readFully(sealed)
            val cipher = Cipher.getInstance("AES/GCM/NoPadding")
            cipher.init(Cipher.DECRYPT_MODE, SecretKeySpec(key, "AES"), GCMParameterSpec(128, nonce(counter++)))
            return cipher.doFinal(sealed)
        }

        private fun nonce(n: Long) = ByteArray(12).also { for (i in 0 until 8) it[4 + i] = (n ushr (56 - 8 * i)).toByte() }
    }

    /** Sends one book to every device that reads the code, until [stop]. */
    class Sender(
        private val context: Context,
        private val header: JSONObject,
        private val open: () -> InputStream,
        private val onSent: () -> Unit,
    ) {
        private val key = ByteArray(32).also(SecureRandom()::nextBytes)
        private val service = "Fumiha-" + ByteArray(3).also(SecureRandom()::nextBytes).joinToString("") { "%02x".format(it) }
        private var server: ServerSocket? = null
        private var registration: NsdManager.RegistrationListener? = null
        private var hotspot: Hotspot? = null

        /**
         * The link to show, or null when this device is on no Wi-Fi and cannot start one of its own.
         * With [allowHotspot], a phone on no Wi-Fi offers its own hotspot for the other to join.
         */
        fun start(allowHotspot: Boolean = false): String? {
            var spot: HotspotInfo? = null
            val host = localAddress(context) ?: run {
                if (!allowHotspot) return null
                val own = Hotspot(context)
                spot = own.start() ?: return null
                hotspot = own
                spot!!.host
            }
            val socket = ServerSocket(0)
            server = socket
            announce(socket.localPort)
            val serving = java.util.concurrent.atomic.AtomicInteger()
            thread(name = "nearby-send", isDaemon = true) {
                while (!socket.isClosed) {
                    val client = runCatching { socket.accept() }.getOrNull() ?: break
                    // A handful of devices read one code; more connections than that at once are not readers.
                    if (serving.incrementAndGet() > MAX_CLIENTS) {
                        serving.decrementAndGet()
                        runCatching { client.close() }
                        continue
                    }
                    thread(isDaemon = true) {
                        try {
                            if (runCatching { serve(client) }.isSuccess) onSent()
                        } finally {
                            serving.decrementAndGet()
                        }
                    }
                }
            }
            return link(host, socket.localPort, key, service, spot, deviceName(context))
        }

        fun stop() {
            runCatching { server?.close() }
            server = null
            hotspot?.stop()
            hotspot = null
            registration?.let { listener ->
                runCatching { context.getSystemService(NsdManager::class.java)?.unregisterService(listener) }
            }
            registration = null
        }

        private fun announce(port: Int) {
            val nsd = context.getSystemService(NsdManager::class.java) ?: return
            val info = NsdServiceInfo().apply {
                serviceName = service
                serviceType = SERVICE_TYPE
                setPort(port)
            }
            val listener = object : NsdManager.RegistrationListener {
                override fun onServiceRegistered(info: NsdServiceInfo) = Unit
                override fun onRegistrationFailed(info: NsdServiceInfo, code: Int) = Unit
                override fun onServiceUnregistered(info: NsdServiceInfo) = Unit
                override fun onUnregistrationFailed(info: NsdServiceInfo, code: Int) = Unit
            }
            runCatching { nsd.registerService(info, NsdManager.PROTOCOL_DNS_SD, listener) }.onSuccess { registration = listener }
        }

        private fun serve(client: Socket) = client.use { socket ->
            socket.soTimeout = 30_000
            val input = DataInputStream(socket.getInputStream())
            val greeting = ByteArray(GREETING.length)
            input.readFully(greeting)
            if (String(greeting) != GREETING) throw IOException("Not a reader")
            val out = DataOutputStream(socket.getOutputStream().buffered(CHUNK + 32))
            val salt = ByteArray(SALT).also(SecureRandom()::nextBytes)
            out.write(salt)
            val sealer = Sealer(sessionKey(key, salt))
            sealer.write(out, header.toString().toByteArray())
            val buffer = ByteArray(CHUNK)
            open().use { book ->
                while (true) {
                    val read = book.read(buffer)
                    if (read < 0) break
                    if (read > 0) sealer.write(out, buffer, read)
                }
            }
            sealer.write(out, ByteArray(0))
            out.flush()
        }
    }

    /** Takes a book from the device whose code was read. */
    class Receiver(private val context: Context, private val link: Link) : AutoCloseable {
        private var socket: Socket? = null
        private lateinit var input: DataInputStream
        private lateinit var sealer: Sealer
        private var joined: ConnectivityManager.NetworkCallback? = null

        /** Connects and returns the book's header. */
        fun open(): JSONObject {
            // The reader has checked this already; a book is never fetched from out on the internet.
            if (!isNearbyAddress(link.host)) throw IOException("Not a nearby address")
            val connected = connect(link.host, link.port) ?: resolve()?.let { (host, port) -> connect(host, port) }
                ?: joinHotspot()?.let { network -> connect(link.host, link.port, network) }
                ?: throw IOException("Sender not found")
            socket = connected
            connected.getOutputStream().apply { write(GREETING.toByteArray()); flush() }
            input = DataInputStream(connected.getInputStream().buffered(CHUNK + 32))
            val salt = ByteArray(SALT)
            input.readFully(salt)
            sealer = Sealer(sessionKey(link.key, salt))
            return JSONObject(String(sealer.read(input)))
        }

        /**
         * Writes the book to [out] and checks that all of it came. It stops at the size the sender
         * gave, and at [NEARBY_BOOK_LIMIT_BYTES] whatever it gave, so nothing can fill the storage.
         */
        fun copyTo(out: OutputStream, size: Long) {
            if (size > NEARBY_BOOK_LIMIT_BYTES) throw IOException("Book too large")
            val limit = if (size >= 0) size else NEARBY_BOOK_LIMIT_BYTES
            var total = 0L
            while (true) {
                val piece = sealer.read(input)
                if (piece.isEmpty()) break
                total += piece.size
                if (total > limit) throw IOException("More than the book")
                out.write(piece)
            }
            if (size >= 0 && total != size) throw IOException("Book cut short")
        }

        override fun close() {
            runCatching { socket?.close() }
            joined?.let { callback ->
                runCatching { context.getSystemService(ConnectivityManager::class.java)?.unregisterNetworkCallback(callback) }
            }
            joined = null
        }

        private fun connect(host: String, port: Int, network: android.net.Network? = null): Socket? = runCatching {
            (network?.socketFactory?.createSocket() ?: Socket()).apply {
                connect(InetSocketAddress(host, port), 5_000)
                soTimeout = 30_000
            }
        }.getOrNull()

        /** Joins the sender's own hotspot from the code; Android asks the reader first. */
        private fun joinHotspot(): android.net.Network? {
            if (link.wifi.isEmpty() || Build.VERSION.SDK_INT < 29) return null
            val connectivity = context.getSystemService(ConnectivityManager::class.java) ?: return null
            val specifier = android.net.wifi.WifiNetworkSpecifier.Builder().setSsid(link.wifi).apply {
                if (link.passphrase.isNotEmpty()) setWpa2Passphrase(link.passphrase)
            }.build()
            val request = android.net.NetworkRequest.Builder()
                .addTransportType(android.net.NetworkCapabilities.TRANSPORT_WIFI)
                .removeCapability(android.net.NetworkCapabilities.NET_CAPABILITY_INTERNET)
                .setNetworkSpecifier(specifier)
                .build()
            val ready = CountDownLatch(1)
            var network: android.net.Network? = null
            val callback = object : ConnectivityManager.NetworkCallback() {
                override fun onAvailable(available: android.net.Network) {
                    network = available
                    ready.countDown()
                }
                override fun onUnavailable() = ready.countDown()
            }
            runCatching { connectivity.requestNetwork(request, callback) }.onFailure { return null }
            joined = callback
            ready.await(60, TimeUnit.SECONDS)
            return network
        }

        /** Finds the sender by its mDNS name when its address changed since the code was shown. */
        private fun resolve(): Pair<String, Int>? {
            if (link.service.isEmpty()) return null
            val nsd = context.getSystemService(NsdManager::class.java) ?: return null
            val found = CountDownLatch(1)
            var result: Pair<String, Int>? = null
            val discovery = object : NsdManager.DiscoveryListener {
                override fun onDiscoveryStarted(type: String) = Unit
                override fun onDiscoveryStopped(type: String) = Unit
                override fun onStartDiscoveryFailed(type: String, code: Int) = found.countDown()
                override fun onStopDiscoveryFailed(type: String, code: Int) = Unit
                override fun onServiceLost(info: NsdServiceInfo) = Unit
                override fun onServiceFound(info: NsdServiceInfo) {
                    if (info.serviceName != link.service) return
                    @Suppress("DEPRECATION")
                    nsd.resolveService(info, object : NsdManager.ResolveListener {
                        override fun onResolveFailed(info: NsdServiceInfo, code: Int) = Unit
                        override fun onServiceResolved(info: NsdServiceInfo) {
                            @Suppress("DEPRECATION")
                            val host: InetAddress? = info.host
                            if (host != null) result = host.hostAddress.orEmpty() to info.port
                            found.countDown()
                        }
                    })
                }
            }
            runCatching { nsd.discoverServices(SERVICE_TYPE, NsdManager.PROTOCOL_DNS_SD, discovery) }.onFailure { return null }
            found.await(8, TimeUnit.SECONDS)
            runCatching { nsd.stopServiceDiscovery(discovery) }
            return result
        }
    }
}
