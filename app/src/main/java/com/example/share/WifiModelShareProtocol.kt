package com.example.share

import android.content.Context
import android.net.nsd.NsdManager
import android.net.nsd.NsdServiceInfo
import android.net.wifi.WifiManager
import android.util.Log
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import okhttp3.Call
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.BufferedReader
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import java.io.InputStreamReader
import java.net.Inet4Address
import java.net.NetworkInterface
import java.net.ServerSocket
import java.net.Socket
import java.net.SocketTimeoutException
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicBoolean

data class DiscoveredWifiPeer(
    val serviceName: String,
    val hostAddress: String,
    val port: Int,
    val manifest: ModelBundleManifest
)

data class WifiHostEndpoint(
    val ipAddress: String,
    val port: Int,
    val serviceName: String
)

/**
 * Standard Wi-Fi LAN model sharing protocol:
 * - Service Discovery: standard mDNS / DNS-SD via Android NsdManager (`_avasms-model._tcp.`)
 * - Data Transfer: standard HTTP/1.1 over local TCP (`GET /manifest`, `GET /bundle` with Range support)
 * Works completely offline over any shared Wi-Fi network or mobile hotspot without internet.
 */
class WifiModelShareProtocol(context: Context) {

    private val appContext = context.applicationContext
    private val nsdManager: NsdManager? by lazy {
        runCatching { appContext.getSystemService(Context.NSD_SERVICE) as? NsdManager }.getOrNull()
    }
    private val wifiManager: WifiManager? by lazy {
        runCatching { appContext.getSystemService(Context.WIFI_SERVICE) as? WifiManager }.getOrNull()
    }
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    private val httpClient = OkHttpClient.Builder()
        .connectTimeout(8, TimeUnit.SECONDS)
        .readTimeout(60, TimeUnit.SECONDS)
        .writeTimeout(30, TimeUnit.SECONDS)
        .build()

    @Volatile
    private var serverSocket: ServerSocket? = null

    @Volatile
    private var serverJob: Job? = null

    @Volatile
    private var registrationListener: NsdManager.RegistrationListener? = null

    @Volatile
    private var discoveryListener: NsdManager.DiscoveryListener? = null

    @Volatile
    private var multicastLock: WifiManager.MulticastLock? = null

    @Volatile
    private var activeDownloadCall: Call? = null

    private val discoveredPeers = ConcurrentHashMap<String, DiscoveredWifiPeer>()
    private val isHostingFlag = AtomicBoolean(false)

    fun startHosting(
        manifest: ModelBundleManifest,
        bundleFile: File,
        onClientTransferProgress: (bytesSent: Long, totalBytes: Long, percent: Int) -> Unit,
        onClientTransferCompleted: () -> Unit
    ): WifiHostEndpoint? {
        stopHosting()

        val server = runCatching { ServerSocket(0) }.getOrNull() ?: return null
        serverSocket = server
        isHostingFlag.set(true)

        val localIp = findLocalWifiIpv4Address() ?: "127.0.0.1"
        val port = server.localPort
        val shortName = "AVA_${BuildSafeDeviceTag()}_${port % 1000}"

        // Register standard DNS-SD (mDNS) service so other AVA SMS phones on Wi-Fi discover us automatically
        registerNsdService(shortName, port)

        serverJob = scope.launch {
            while (isActive && isHostingFlag.get() && !server.isClosed) {
                val client = try {
                    server.accept()
                } catch (_: Throwable) {
                    break
                }
                launch {
                    handleHttpClient(
                        socket = client,
                        manifest = manifest,
                        bundleFile = bundleFile,
                        onProgress = onClientTransferProgress,
                        onCompleted = onClientTransferCompleted
                    )
                }
            }
        }

        return WifiHostEndpoint(
            ipAddress = localIp,
            port = port,
            serviceName = shortName
        )
    }

    fun stopHosting() {
        isHostingFlag.set(false)
        registrationListener?.let { listener ->
            runCatching { nsdManager?.unregisterService(listener) }
        }
        registrationListener = null
        runCatching { serverSocket?.close() }
        serverSocket = null
        serverJob?.cancel()
        serverJob = null
    }

    fun startDiscovery(onPeersUpdated: (List<DiscoveredWifiPeer>) -> Unit) {
        stopDiscovery()
        discoveredPeers.clear()
        onPeersUpdated(emptyList())

        val manager = nsdManager ?: return

        runCatching {
            val lock = wifiManager?.createMulticastLock("ava_sms_mdns_lock")?.apply {
                setReferenceCounted(true)
                acquire()
            }
            multicastLock = lock
        }

        val listener = object : NsdManager.DiscoveryListener {
            override fun onStartDiscoveryFailed(serviceType: String?, errorCode: Int) {
                Log.w(TAG, "NSD start discovery failed: $errorCode")
                stopDiscovery()
            }

            override fun onStopDiscoveryFailed(serviceType: String?, errorCode: Int) {
                Log.w(TAG, "NSD stop discovery failed: $errorCode")
            }

            override fun onDiscoveryStarted(serviceType: String?) = Unit
            override fun onDiscoveryStopped(serviceType: String?) = Unit

            override fun onServiceFound(serviceInfo: NsdServiceInfo) {
                if (!serviceInfo.serviceType.contains("avasms-model", ignoreCase = true)) return
                resolvePeerService(serviceInfo, onPeersUpdated)
            }

            override fun onServiceLost(serviceInfo: NsdServiceInfo) {
                discoveredPeers.remove(serviceInfo.serviceName)
                onPeersUpdated(discoveredPeers.values.sortedBy { it.manifest.deviceName })
            }
        }

        discoveryListener = listener
        runCatching {
            manager.discoverServices(SERVICE_TYPE, NsdManager.PROTOCOL_DNS_SD, listener)
        }.onFailure {
            Log.w(TAG, "Failed to start NSD discovery", it)
        }
    }

    fun stopDiscovery() {
        discoveryListener?.let { listener ->
            runCatching { nsdManager?.stopServiceDiscovery(listener) }
        }
        discoveryListener = null
        runCatching {
            if (multicastLock?.isHeld == true) {
                multicastLock?.release()
            }
        }
        multicastLock = null
        discoveredPeers.clear()
    }

    fun fetchManifestFromHost(host: String, port: Int): ModelBundleManifest? {
        val cleanHost = host.trim()
        if (cleanHost.isEmpty() || port !in 1..65535) return null
        val req = Request.Builder()
            .url("http://$cleanHost:$port/manifest")
            .header("User-Agent", "AVASMS-Share/1.0")
            .build()
        return runCatching {
            httpClient.newCall(req).execute().use { resp ->
                if (!resp.isSuccessful) return null
                val body = resp.body?.string() ?: return null
                ModelBundleManifest.fromJsonString(body)
            }
        }.getOrNull()
    }

    fun downloadBundleFromPeer(
        host: String,
        port: Int,
        destFile: File,
        checkActive: () -> Boolean,
        onProgress: (bytesRead: Long, totalBytes: Long, percent: Int) -> Unit
    ): Boolean {
        val req = Request.Builder()
            .url("http://$host:$port/bundle")
            .header("User-Agent", "AVASMS-Share/1.0")
            .build()
        val call = httpClient.newCall(req)
        activeDownloadCall = call

        return try {
            call.execute().use { resp ->
                if (!resp.isSuccessful) return false
                val body = resp.body ?: return false
                val total = body.contentLength().coerceAtLeast(1L)
                destFile.parentFile?.mkdirs()

                var downloaded = 0L
                var lastEmitMs = 0L
                val buf = ByteArray(32 * 1024)

                body.byteStream().use { input ->
                    FileOutputStream(destFile).use { output ->
                        while (true) {
                            if (!checkActive()) throw CancellationException("Wi-Fi receive cancelled")
                            val read = input.read(buf)
                            if (read == -1) break
                            output.write(buf, 0, read)
                            downloaded += read

                            val now = System.currentTimeMillis()
                            if (now - lastEmitMs >= 100L) {
                                lastEmitMs = now
                                val pct = ((downloaded * 100L) / total).toInt().coerceIn(0, 99)
                                onProgress(downloaded, total, pct)
                            }
                        }
                        output.flush()
                    }
                }
                onProgress(downloaded, total, 100)
                true
            }
        } finally {
            activeDownloadCall = null
        }
    }

    fun cancelActiveDownload() {
        activeDownloadCall?.cancel()
        activeDownloadCall = null
    }

    @Suppress("DEPRECATION")
    private fun resolvePeerService(
        serviceInfo: NsdServiceInfo,
        onPeersUpdated: (List<DiscoveredWifiPeer>) -> Unit
    ) {
        val manager = nsdManager ?: return
        runCatching {
            manager.resolveService(serviceInfo, object : NsdManager.ResolveListener {
                override fun onResolveFailed(info: NsdServiceInfo?, errorCode: Int) {
                    Log.w(TAG, "NSD resolve failed for ${info?.serviceName}: $errorCode")
                }

                override fun onServiceResolved(resolved: NsdServiceInfo) {
                    val host = resolved.host?.hostAddress ?: return
                    val port = resolved.port
                    if (port <= 0) return

                    scope.launch {
                        val manifest = fetchManifestFromHost(host, port) ?: return@launch
                        val peer = DiscoveredWifiPeer(
                            serviceName = resolved.serviceName,
                            hostAddress = host,
                            port = port,
                            manifest = manifest
                        )
                        discoveredPeers[resolved.serviceName] = peer
                        onPeersUpdated(discoveredPeers.values.sortedBy { it.manifest.deviceName })
                    }
                }
            })
        }
    }

    private fun registerNsdService(serviceName: String, port: Int) {
        val manager = nsdManager ?: return
        val info = NsdServiceInfo().apply {
            this.serviceName = serviceName
            this.serviceType = SERVICE_TYPE
            this.port = port
        }
        val listener = object : NsdManager.RegistrationListener {
            override fun onServiceRegistered(serviceInfo: NsdServiceInfo?) = Unit
            override fun onRegistrationFailed(serviceInfo: NsdServiceInfo?, errorCode: Int) {
                Log.w(TAG, "NSD register failed: $errorCode")
            }
            override fun onServiceUnregistered(serviceInfo: NsdServiceInfo?) = Unit
            override fun onUnregistrationFailed(serviceInfo: NsdServiceInfo?, errorCode: Int) = Unit
        }
        registrationListener = listener
        runCatching {
            manager.registerService(info, NsdManager.PROTOCOL_DNS_SD, listener)
        }
    }

    private fun handleHttpClient(
        socket: Socket,
        manifest: ModelBundleManifest,
        bundleFile: File,
        onProgress: (Long, Long, Int) -> Unit,
        onCompleted: () -> Unit
    ) {
        socket.use { sock ->
            sock.soTimeout = 20_000
            val reader = BufferedReader(InputStreamReader(sock.getInputStream(), Charsets.US_ASCII))
            val requestLine = try {
                reader.readLine()
            } catch (_: SocketTimeoutException) {
                null
            } ?: return

            // Drain HTTP headers and inspect optional Range header
            var rangeStart = 0L
            while (true) {
                val line = reader.readLine() ?: break
                if (line.isEmpty()) break
                if (line.startsWith("Range:", ignoreCase = true)) {
                    val match = Regex("bytes=(\\d+)-", RegexOption.IGNORE_CASE).find(line)
                    val parsed = match?.groupValues?.getOrNull(1)?.toLongOrNull()
                    if (parsed != null && parsed >= 0L) rangeStart = parsed
                }
            }

            val parts = requestLine.split(' ')
            val path = parts.getOrNull(1)?.substringBefore('?') ?: "/"
            val out = sock.getOutputStream()

            when (path) {
                "/manifest" -> {
                    val jsonBytes = manifest.copy(bundleSizeBytes = bundleFile.length())
                        .toJsonString()
                        .toByteArray(Charsets.UTF_8)
                    val headers = buildString {
                        append("HTTP/1.1 200 OK\r\n")
                        append("Content-Type: application/json; charset=utf-8\r\n")
                        append("Content-Length: ${jsonBytes.size}\r\n")
                        append("Connection: close\r\n\r\n")
                    }
                    out.write(headers.toByteArray(Charsets.US_ASCII))
                    out.write(jsonBytes)
                    out.flush()
                }

                "/bundle" -> {
                    val totalSize = bundleFile.length()
                    if (!bundleFile.isFile || totalSize <= 0L) {
                        out.write("HTTP/1.1 404 Not Found\r\nContent-Length: 0\r\nConnection: close\r\n\r\n".toByteArray(Charsets.US_ASCII))
                        out.flush()
                        return
                    }

                    val isPartial = rangeStart in 1 until totalSize
                    val startOffset = if (isPartial) rangeStart else 0L
                    val remaining = totalSize - startOffset

                    val headers = buildString {
                        if (isPartial) {
                            append("HTTP/1.1 206 Partial Content\r\n")
                            append("Content-Range: bytes $startOffset-${totalSize - 1}/$totalSize\r\n")
                        } else {
                            append("HTTP/1.1 200 OK\r\n")
                        }
                        append("Content-Type: application/octet-stream\r\n")
                        append("Accept-Ranges: bytes\r\n")
                        append("Content-Length: $remaining\r\n")
                        append("Connection: close\r\n\r\n")
                    }
                    out.write(headers.toByteArray(Charsets.US_ASCII))
                    out.flush()

                    val buf = ByteArray(32 * 1024)
                    var sent = startOffset
                    var lastEmitMs = 0L

                    FileInputStream(bundleFile).use { fis ->
                        if (startOffset > 0L) {
                            fis.skip(startOffset)
                        }
                        while (isHostingFlag.get()) {
                            val n = fis.read(buf)
                            if (n == -1) break
                            out.write(buf, 0, n)
                            sent += n

                            val now = System.currentTimeMillis()
                            if (now - lastEmitMs >= 100L) {
                                lastEmitMs = now
                                val pct = ((sent * 100L) / totalSize.coerceAtLeast(1L)).toInt().coerceIn(0, 99)
                                onProgress(sent, totalSize, pct)
                            }
                        }
                        out.flush()
                    }
                    onProgress(totalSize, totalSize, 100)
                    onCompleted()
                }

                else -> {
                    out.write("HTTP/1.1 404 Not Found\r\nContent-Length: 0\r\nConnection: close\r\n\r\n".toByteArray(Charsets.US_ASCII))
                    out.flush()
                }
            }
        }
    }

    private fun BuildSafeDeviceTag(): String {
        return ModelBundleCodec.deviceDisplayName()
            .replace(Regex("[^A-Za-z0-9]"), "")
            .take(12)
            .ifBlank { "Phone" }
    }

    companion object {
        private const val TAG = "WifiModelShare"
        const val SERVICE_TYPE = "_avasms-model._tcp."

        fun findLocalWifiIpv4Address(): String? {
            return runCatching {
                val interfaces = NetworkInterface.getNetworkInterfaces()?.toList().orEmpty()
                val candidates = mutableListOf<Pair<Int, String>>()
                for (ni in interfaces) {
                    if (!ni.isUp || ni.isLoopback) continue
                    val name = ni.name.lowercase()
                    val priority = when {
                        name.startsWith("wlan") -> 1
                        name.startsWith("ap") || name.startsWith("swlan") -> 2
                        name.startsWith("eth") -> 3
                        else -> 4
                    }
                    for (addr in ni.inetAddresses.toList()) {
                        if (addr is Inet4Address && !addr.isLoopbackAddress && !addr.isLinkLocalAddress) {
                            addr.hostAddress?.let { ip -> candidates.add(priority to ip) }
                        }
                    }
                }
                candidates.minByOrNull { it.first }?.second
            }.getOrNull()
        }
    }
}
