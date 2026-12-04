package com.example.share

import android.Manifest
import android.annotation.SuppressLint
import android.bluetooth.BluetoothAdapter
import android.bluetooth.BluetoothManager
import android.bluetooth.BluetoothServerSocket
import android.bluetooth.BluetoothSocket
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.provider.Settings
import android.util.Log
import androidx.core.content.ContextCompat
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import java.io.BufferedInputStream
import java.io.BufferedOutputStream
import java.io.DataInputStream
import java.io.DataOutputStream
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import java.util.UUID
import java.util.concurrent.atomic.AtomicBoolean

data class BluetoothPeerDevice(
    val name: String,
    val address: String
)

enum class BluetoothAvailability {
    READY,
    NO_HARDWARE,
    DISABLED,
    PERMISSION_REQUIRED
}

/**
 * Standard Bluetooth RFCOMM / SPP model sharing protocol for direct phone-to-phone
 * transfers between devices running AVA SMS.
 * Wire format: 4-byte magic ("AVAM") + 4-byte manifest length + UTF-8 JSON manifest +
 * 8-byte payload byte length + raw `.avamodel` ZIP stream + 1-byte receiver ACK (0x06).
 */
class BluetoothModelShareProtocol(context: Context) {

    private val appContext = context.applicationContext
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    @Volatile
    private var serverSocket: BluetoothServerSocket? = null

    @Volatile
    private var serverJob: Job? = null

    @Volatile
    private var activeClientSocket: BluetoothSocket? = null

    private val isHostingFlag = AtomicBoolean(false)

    private fun bluetoothAdapter(): BluetoothAdapter? {
        val manager = appContext.getSystemService(Context.BLUETOOTH_SERVICE) as? BluetoothManager
        return manager?.adapter
    }

    fun hasConnectPermission(): Boolean {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            ContextCompat.checkSelfPermission(
                appContext,
                Manifest.permission.BLUETOOTH_CONNECT
            ) == PackageManager.PERMISSION_GRANTED
        } else {
            true
        }
    }

    fun checkAvailability(): BluetoothAvailability {
        val adapter = bluetoothAdapter() ?: return BluetoothAvailability.NO_HARDWARE
        if (!hasConnectPermission()) return BluetoothAvailability.PERMISSION_REQUIRED
        return if (adapter.isEnabled) {
            BluetoothAvailability.READY
        } else {
            BluetoothAvailability.DISABLED
        }
    }

    @SuppressLint("MissingPermission")
    fun getPairedDevices(): List<BluetoothPeerDevice> {
        if (checkAvailability() != BluetoothAvailability.READY) return emptyList()
        val adapter = bluetoothAdapter() ?: return emptyList()
        return runCatching {
            adapter.bondedDevices.orEmpty()
                .map { dev ->
                    BluetoothPeerDevice(
                        name = dev.name?.takeIf { it.isNotBlank() } ?: dev.address,
                        address = dev.address
                    )
                }
                .sortedBy { it.name.lowercase() }
        }.getOrDefault(emptyList())
    }

    @SuppressLint("MissingPermission")
    fun startHosting(
        manifest: ModelBundleManifest,
        bundleFile: File,
        onClientTransferProgress: (bytesSent: Long, totalBytes: Long, percent: Int) -> Unit,
        onClientTransferCompleted: () -> Unit
    ): Boolean {
        stopHosting()
        if (checkAvailability() != BluetoothAvailability.READY) return false
        val adapter = bluetoothAdapter() ?: return false

        val server = runCatching {
            adapter.listenUsingRfcommWithServiceRecord(SERVICE_NAME, SERVICE_UUID)
        }.onFailure {
            Log.w(TAG, "Failed to open Bluetooth RFCOMM server", it)
        }.getOrNull() ?: return false

        serverSocket = server
        isHostingFlag.set(true)

        serverJob = scope.launch {
            while (isActive && isHostingFlag.get()) {
                val client = try {
                    server.accept()
                } catch (_: Throwable) {
                    break
                }
                try {
                    sendBundleOverSocket(
                        socket = client,
                        manifest = manifest,
                        bundleFile = bundleFile,
                        onProgress = onClientTransferProgress,
                        onCompleted = onClientTransferCompleted
                    )
                } catch (t: Throwable) {
                    Log.w(TAG, "Bluetooth RFCOMM send error: ${t.message}")
                } finally {
                    runCatching { client.close() }
                }
            }
        }
        return true
    }

    fun stopHosting() {
        isHostingFlag.set(false)
        runCatching { serverSocket?.close() }
        serverSocket = null
        serverJob?.cancel()
        serverJob = null
    }

    @SuppressLint("MissingPermission")
    fun receiveFromDevice(
        deviceAddress: String,
        destFile: File,
        checkActive: () -> Boolean,
        onManifestReceived: (ModelBundleManifest) -> Unit,
        onProgress: (bytesRead: Long, totalBytes: Long, percent: Int) -> Unit
    ): ModelBundleManifest? {
        if (checkAvailability() != BluetoothAvailability.READY) return null
        val adapter = bluetoothAdapter() ?: return null
        val device = runCatching { adapter.getRemoteDevice(deviceAddress) }.getOrNull() ?: return null

        // Cancel Bluetooth discovery before connecting RFCOMM as recommended by Android docs
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.S ||
            ContextCompat.checkSelfPermission(appContext, Manifest.permission.BLUETOOTH_SCAN) == PackageManager.PERMISSION_GRANTED
        ) {
            runCatching { if (adapter.isDiscovering) adapter.cancelDiscovery() }
        }

        val socket = runCatching {
            device.createRfcommSocketToServiceRecord(SERVICE_UUID)
        }.getOrNull() ?: return null

        activeClientSocket = socket
        return try {
            socket.connect()
            val dis = DataInputStream(BufferedInputStream(socket.inputStream, 32 * 1024))
            val dos = DataOutputStream(BufferedOutputStream(socket.outputStream))

            // 1. Verify magic header "AVAM"
            val magic = ByteArray(4)
            dis.readFully(magic)
            if (!magic.contentEquals(MAGIC_BYTES)) {
                return null
            }

            // 2. Read manifest JSON
            val manifestLen = dis.readInt()
            if (manifestLen <= 0 || manifestLen > MAX_MANIFEST_BYTES) {
                return null
            }
            val manifestBytes = ByteArray(manifestLen)
            dis.readFully(manifestBytes)
            val manifest = ModelBundleManifest.fromJsonString(String(manifestBytes, Charsets.UTF_8))
                ?: return null
            onManifestReceived(manifest)

            // 3. Read payload length and stream to destFile
            val payloadLength = dis.readLong()
            if (payloadLength <= 0L) return null

            destFile.parentFile?.mkdirs()
            var remaining = payloadLength
            var received = 0L
            var lastEmitMs = 0L
            val buf = ByteArray(16 * 1024)

            FileOutputStream(destFile).use { fos ->
                while (remaining > 0L) {
                    if (!checkActive()) throw CancellationException("Bluetooth receive cancelled")
                    val toRead = minOf(buf.size.toLong(), remaining).toInt()
                    val n = dis.read(buf, 0, toRead)
                    if (n == -1) return null
                    fos.write(buf, 0, n)
                    remaining -= n
                    received += n

                    val now = System.currentTimeMillis()
                    if (now - lastEmitMs >= 100L) {
                        lastEmitMs = now
                        val pct = ((received * 100L) / payloadLength).toInt().coerceIn(0, 99)
                        onProgress(received, payloadLength, pct)
                    }
                }
                fos.flush()
            }

            // 4. Send 1-byte ACK so sender knows transfer succeeded cleanly
            runCatching {
                dos.writeByte(ACK_BYTE)
                dos.flush()
            }

            onProgress(payloadLength, payloadLength, 100)
            manifest
        } finally {
            runCatching { socket.close() }
            if (activeClientSocket === socket) {
                activeClientSocket = null
            }
        }
    }

    fun cancelActiveReceive() {
        runCatching { activeClientSocket?.close() }
        activeClientSocket = null
    }

    private fun sendBundleOverSocket(
        socket: BluetoothSocket,
        manifest: ModelBundleManifest,
        bundleFile: File,
        onProgress: (Long, Long, Int) -> Unit,
        onCompleted: () -> Unit
    ) {
        val totalBytes = bundleFile.length()
        if (!bundleFile.isFile || totalBytes <= 0L) return

        val finalManifest = manifest.copy(bundleSizeBytes = totalBytes)
        val manifestBytes = finalManifest.toJsonString().toByteArray(Charsets.UTF_8)

        val dos = DataOutputStream(BufferedOutputStream(socket.outputStream, 32 * 1024))
        val dis = DataInputStream(socket.inputStream)

        dos.write(MAGIC_BYTES)
        dos.writeInt(manifestBytes.size)
        dos.write(manifestBytes)
        dos.writeLong(totalBytes)
        dos.flush()

        var sent = 0L
        var lastEmitMs = 0L
        val buf = ByteArray(16 * 1024)

        FileInputStream(bundleFile).use { fis ->
            while (isHostingFlag.get()) {
                val n = fis.read(buf)
                if (n == -1) break
                dos.write(buf, 0, n)
                sent += n

                val now = System.currentTimeMillis()
                if (now - lastEmitMs >= 100L) {
                    lastEmitMs = now
                    val pct = ((sent * 100L) / totalBytes).toInt().coerceIn(0, 99)
                    onProgress(sent, totalBytes, pct)
                }
            }
        }
        dos.flush()

        // Wait briefly for receiver ACK byte (0x06)
        runCatching { dis.readByte() }
        onProgress(totalBytes, totalBytes, 100)
        onCompleted()
    }

    companion object {
        private const val TAG = "BtModelShare"
        const val SERVICE_NAME = "AVA SMS Model Share"
        val SERVICE_UUID: UUID = UUID.fromString("8c4e3b2a-7d19-4f86-9a35-1e6b2c9f4d71")
        private val MAGIC_BYTES = byteArrayOf('A'.code.toByte(), 'V'.code.toByte(), 'A'.code.toByte(), 'M'.code.toByte())
        private const val ACK_BYTE = 0x06
        private const val MAX_MANIFEST_BYTES = 64 * 1024

        fun requiredRuntimePermissions(): Array<String> {
            return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                arrayOf(
                    Manifest.permission.BLUETOOTH_CONNECT,
                    Manifest.permission.BLUETOOTH_SCAN
                )
            } else {
                emptyArray()
            }
        }

        fun openBluetoothSettings(context: Context): Boolean {
            return runCatching {
                context.startActivity(
                    Intent(Settings.ACTION_BLUETOOTH_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                )
                true
            }.getOrDefault(false)
        }
    }
}
