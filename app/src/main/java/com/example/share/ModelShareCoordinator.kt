package com.example.share

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.util.Log
import com.example.tts.TtsModelManager
import com.example.voice.VoiceModelManager
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import java.io.File

enum class ModelShareMode {
    CLOSED,
    SENDING,
    RECEIVING
}

enum class ModelShareTransferPhase {
    IDLE,
    PACKAGING,
    HOSTING_READY,
    TRANSFERRING,
    INSTALLING,
    SUCCESS,
    ERROR
}

enum class ModelShareErrorReason {
    MODEL_NOT_INSTALLED,
    PACKAGING_FAILED,
    NETWORK_UNREACHABLE,
    BLUETOOTH_UNAVAILABLE,
    INVALID_BUNDLE,
    TRANSFER_FAILED
}

data class ModelShareUiState(
    val mode: ModelShareMode = ModelShareMode.CLOSED,
    val phase: ModelShareTransferPhase = ModelShareTransferPhase.IDLE,
    val sharingModel: ShareableModelInfo? = null,
    val bundleFile: File? = null,
    val bundleSizeBytes: Long = 0L,
    val wifiEndpoint: WifiHostEndpoint? = null,
    val bluetoothHostingActive: Boolean = false,
    val bluetoothAvailability: BluetoothAvailability = BluetoothAvailability.READY,
    val discoveredWifiPeers: List<DiscoveredWifiPeer> = emptyList(),
    val pairedBluetoothDevices: List<BluetoothPeerDevice> = emptyList(),
    val activeTransferPercent: Int = 0,
    val activeTransferBytes: Long = 0L,
    val activeTransferTotalBytes: Long = 0L,
    val activeTransferLabel: String = "",
    val completedTransfersCount: Int = 0,
    val installedResult: InstalledBundleResult? = null,
    val errorReason: ModelShareErrorReason? = null
)

/**
 * Coordinates offline peer-to-peer model sharing between AVA SMS installations over:
 * 1) Standard Wi-Fi LAN (mDNS NsdManager discovery + HTTP/1.1 ServerSocket streaming)
 * 2) Standard Bluetooth RFCOMM / SPP (direct app-to-app socket transfer)
 * 3) Standard System Share (Bluetooth OPP / Quick Share via FileProvider) & SAF `.avamodel` import
 */
class ModelShareCoordinator(
    context: Context,
    private val voiceModelManager: VoiceModelManager,
    private val ttsModelManager: TtsModelManager,
    private val onModelInstalledFromShare: (InstalledBundleResult) -> Unit
) {
    private val appContext = context.applicationContext
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    private val wifiProtocol = WifiModelShareProtocol(appContext)
    private val bluetoothProtocol = BluetoothModelShareProtocol(appContext)

    private val _state = MutableStateFlow(ModelShareUiState())
    val state: StateFlow<ModelShareUiState> = _state.asStateFlow()

    private var activeTaskJob: Job? = null

    fun startSendingModel(info: ShareableModelInfo) {
        stopAllAndReset(keepClosed = false)

        val sourceDir = when (info.kind) {
            ShareableModelKind.VOICE_STT -> voiceModelManager.getInstalledModelStorageDir(info.modelId)
            ShareableModelKind.NEURAL_TTS -> ttsModelManager.getInstalledModelStorageDir(info.modelId)
        }
        if (sourceDir == null || !sourceDir.isDirectory) {
            _state.value = ModelShareUiState(
                mode = ModelShareMode.SENDING,
                phase = ModelShareTransferPhase.ERROR,
                sharingModel = info,
                errorReason = ModelShareErrorReason.MODEL_NOT_INSTALLED
            )
            return
        }

        _state.value = ModelShareUiState(
            mode = ModelShareMode.SENDING,
            phase = ModelShareTransferPhase.PACKAGING,
            sharingModel = info,
            bluetoothAvailability = bluetoothProtocol.checkAvailability(),
            activeTransferPercent = 0
        )

        activeTaskJob = scope.launch {
            try {
                val (bundleFile, manifest) = ModelBundleCodec.packInstalledModel(
                    context = appContext,
                    info = info,
                    sourceDir = sourceDir,
                    checkActive = { isActive },
                    onProgress = { pct ->
                        _state.update { it.copy(activeTransferPercent = pct) }
                    }
                )
                if (!isActive) return@launch

                val wifiEndpoint = wifiProtocol.startHosting(
                    manifest = manifest,
                    bundleFile = bundleFile,
                    onClientTransferProgress = { sent, total, pct ->
                        _state.update {
                            it.copy(
                                phase = ModelShareTransferPhase.TRANSFERRING,
                                activeTransferBytes = sent,
                                activeTransferTotalBytes = total,
                                activeTransferPercent = pct
                            )
                        }
                    },
                    onClientTransferCompleted = {
                        _state.update {
                            it.copy(
                                phase = ModelShareTransferPhase.HOSTING_READY,
                                activeTransferPercent = 100,
                                completedTransfersCount = it.completedTransfersCount + 1
                            )
                        }
                    }
                )

                val btAvailability = bluetoothProtocol.checkAvailability()
                val btStarted = if (btAvailability == BluetoothAvailability.READY) {
                    bluetoothProtocol.startHosting(
                        manifest = manifest,
                        bundleFile = bundleFile,
                        onClientTransferProgress = { sent, total, pct ->
                            _state.update {
                                it.copy(
                                    phase = ModelShareTransferPhase.TRANSFERRING,
                                    activeTransferBytes = sent,
                                    activeTransferTotalBytes = total,
                                    activeTransferPercent = pct
                                )
                            }
                        },
                        onClientTransferCompleted = {
                            _state.update {
                                it.copy(
                                    phase = ModelShareTransferPhase.HOSTING_READY,
                                    activeTransferPercent = 100,
                                    completedTransfersCount = it.completedTransfersCount + 1
                                )
                            }
                        }
                    )
                } else {
                    false
                }

                _state.update {
                    it.copy(
                        phase = ModelShareTransferPhase.HOSTING_READY,
                        bundleFile = bundleFile,
                        bundleSizeBytes = bundleFile.length(),
                        wifiEndpoint = wifiEndpoint,
                        bluetoothHostingActive = btStarted,
                        bluetoothAvailability = btAvailability,
                        activeTransferPercent = 0,
                        errorReason = null
                    )
                }
            } catch (_: CancellationException) {
                // Closed by user
            } catch (t: Throwable) {
                Log.e(TAG, "Failed to package/host model ${info.modelId}", t)
                _state.update {
                    it.copy(
                        phase = ModelShareTransferPhase.ERROR,
                        errorReason = ModelShareErrorReason.PACKAGING_FAILED
                    )
                }
            }
        }
    }

    /**
     * Called after Bluetooth permission is granted or Bluetooth is turned on while already in Send mode.
     */
    fun refreshBluetoothHostingIfSending() {
        val current = _state.value
        val btAvail = bluetoothProtocol.checkAvailability()
        if (current.mode == ModelShareMode.SENDING) {
            val bundle = current.bundleFile
            val info = current.sharingModel
            if (btAvail == BluetoothAvailability.READY && !current.bluetoothHostingActive && bundle != null && info != null) {
                val manifest = ModelBundleManifest(
                    kind = info.kind,
                    modelId = info.modelId,
                    nameFa = info.nameFa,
                    nameEn = info.nameEn,
                    deviceName = ModelBundleCodec.deviceDisplayName(),
                    bundleSizeBytes = bundle.length()
                )
                val started = bluetoothProtocol.startHosting(
                    manifest = manifest,
                    bundleFile = bundle,
                    onClientTransferProgress = { sent, total, pct ->
                        _state.update {
                            it.copy(
                                phase = ModelShareTransferPhase.TRANSFERRING,
                                activeTransferBytes = sent,
                                activeTransferTotalBytes = total,
                                activeTransferPercent = pct
                            )
                        }
                    },
                    onClientTransferCompleted = {
                        _state.update {
                            it.copy(
                                phase = ModelShareTransferPhase.HOSTING_READY,
                                activeTransferPercent = 100,
                                completedTransfersCount = it.completedTransfersCount + 1
                            )
                        }
                    }
                )
                _state.update {
                    it.copy(
                        bluetoothAvailability = btAvail,
                        bluetoothHostingActive = started
                    )
                }
            } else {
                _state.update { it.copy(bluetoothAvailability = btAvail) }
            }
        } else if (current.mode == ModelShareMode.RECEIVING) {
            _state.update {
                it.copy(
                    bluetoothAvailability = btAvail,
                    pairedBluetoothDevices = bluetoothProtocol.getPairedDevices()
                )
            }
        }
    }

    fun buildSystemShareIntentForActiveBundle(chooserTitle: String): Intent? {
        val file = _state.value.bundleFile ?: return null
        if (!file.isFile) return null
        return ModelBundleCodec.buildSystemShareIntent(appContext, file, chooserTitle)
    }

    fun openReceiveSheet() {
        stopAllAndReset(keepClosed = false)
        val btAvail = bluetoothProtocol.checkAvailability()
        _state.value = ModelShareUiState(
            mode = ModelShareMode.RECEIVING,
            phase = ModelShareTransferPhase.IDLE,
            bluetoothAvailability = btAvail,
            pairedBluetoothDevices = bluetoothProtocol.getPairedDevices()
        )
        wifiProtocol.startDiscovery { peers ->
            _state.update { it.copy(discoveredWifiPeers = peers) }
        }
    }

    fun refreshReceivePeers() {
        val btAvail = bluetoothProtocol.checkAvailability()
        _state.update {
            it.copy(
                bluetoothAvailability = btAvail,
                pairedBluetoothDevices = bluetoothProtocol.getPairedDevices(),
                errorReason = null
            )
        }
        wifiProtocol.startDiscovery { peers ->
            _state.update { it.copy(discoveredWifiPeers = peers) }
        }
    }

    fun receiveFromWifiPeer(host: String, port: Int, label: String = "") {
        activeTaskJob?.cancel()
        val destFile = File(ModelBundleCodec.sharedModelsCacheDir(appContext), "wifi_rx_${System.currentTimeMillis()}.avamodel")

        _state.update {
            it.copy(
                phase = ModelShareTransferPhase.TRANSFERRING,
                activeTransferPercent = 0,
                activeTransferBytes = 0L,
                activeTransferTotalBytes = 0L,
                activeTransferLabel = label.ifBlank { "$host:$port" },
                errorReason = null,
                installedResult = null
            )
        }

        activeTaskJob = scope.launch {
            try {
                val ok = wifiProtocol.downloadBundleFromPeer(
                    host = host.trim(),
                    port = port,
                    destFile = destFile,
                    checkActive = { isActive },
                    onProgress = { read, total, pct ->
                        _state.update {
                            it.copy(
                                activeTransferBytes = read,
                                activeTransferTotalBytes = total,
                                activeTransferPercent = pct
                            )
                        }
                    }
                )
                if (!ok || !destFile.isFile) {
                    destFile.delete()
                    _state.update {
                        it.copy(
                            phase = ModelShareTransferPhase.ERROR,
                            errorReason = ModelShareErrorReason.NETWORK_UNREACHABLE
                        )
                    }
                    return@launch
                }

                installDownloadedBundle(destFile)
            } catch (_: CancellationException) {
                destFile.delete()
                _state.update { it.copy(phase = ModelShareTransferPhase.IDLE) }
            } catch (t: Throwable) {
                Log.e(TAG, "Wi-Fi receive failed from $host:$port", t)
                destFile.delete()
                _state.update {
                    it.copy(
                        phase = ModelShareTransferPhase.ERROR,
                        errorReason = ModelShareErrorReason.NETWORK_UNREACHABLE
                    )
                }
            }
        }
    }

    fun receiveFromBluetoothDevice(device: BluetoothPeerDevice) {
        if (bluetoothProtocol.checkAvailability() != BluetoothAvailability.READY) {
            _state.update {
                it.copy(
                    phase = ModelShareTransferPhase.ERROR,
                    bluetoothAvailability = bluetoothProtocol.checkAvailability(),
                    errorReason = ModelShareErrorReason.BLUETOOTH_UNAVAILABLE
                )
            }
            return
        }

        activeTaskJob?.cancel()
        val destFile = File(ModelBundleCodec.sharedModelsCacheDir(appContext), "bt_rx_${System.currentTimeMillis()}.avamodel")

        _state.update {
            it.copy(
                phase = ModelShareTransferPhase.TRANSFERRING,
                activeTransferPercent = 0,
                activeTransferBytes = 0L,
                activeTransferTotalBytes = 0L,
                activeTransferLabel = device.name,
                errorReason = null,
                installedResult = null
            )
        }

        activeTaskJob = scope.launch {
            try {
                val manifest = bluetoothProtocol.receiveFromDevice(
                    deviceAddress = device.address,
                    destFile = destFile,
                    checkActive = { isActive },
                    onManifestReceived = { m ->
                        _state.update {
                            it.copy(
                                activeTransferLabel = "${device.name} • ${m.nameFa}",
                                activeTransferTotalBytes = m.bundleSizeBytes
                            )
                        }
                    },
                    onProgress = { read, total, pct ->
                        _state.update {
                            it.copy(
                                activeTransferBytes = read,
                                activeTransferTotalBytes = total,
                                activeTransferPercent = pct
                            )
                        }
                    }
                )
                if (manifest == null || !destFile.isFile) {
                    destFile.delete()
                    _state.update {
                        it.copy(
                            phase = ModelShareTransferPhase.ERROR,
                            errorReason = ModelShareErrorReason.BLUETOOTH_UNAVAILABLE
                        )
                    }
                    return@launch
                }

                installDownloadedBundle(destFile)
            } catch (_: CancellationException) {
                destFile.delete()
                _state.update { it.copy(phase = ModelShareTransferPhase.IDLE) }
            } catch (t: Throwable) {
                Log.e(TAG, "Bluetooth receive failed from ${device.name}", t)
                destFile.delete()
                _state.update {
                    it.copy(
                        phase = ModelShareTransferPhase.ERROR,
                        errorReason = ModelShareErrorReason.TRANSFER_FAILED
                    )
                }
            }
        }
    }

    fun importFromFileUri(uri: Uri) {
        activeTaskJob?.cancel()
        _state.update {
            it.copy(
                mode = ModelShareMode.RECEIVING,
                phase = ModelShareTransferPhase.INSTALLING,
                activeTransferPercent = 5,
                errorReason = null,
                installedResult = null
            )
        }

        activeTaskJob = scope.launch {
            val tempBundle = ModelBundleCodec.copyUriToTempBundle(appContext, uri)
            if (tempBundle == null) {
                _state.update {
                    it.copy(
                        phase = ModelShareTransferPhase.ERROR,
                        errorReason = ModelShareErrorReason.INVALID_BUNDLE
                    )
                }
                return@launch
            }
            installDownloadedBundle(tempBundle)
        }
    }

    private fun installDownloadedBundle(bundleFile: File) {
        try {
            _state.update {
                it.copy(
                    phase = ModelShareTransferPhase.INSTALLING,
                    activeTransferPercent = 0
                )
            }
            val result = ModelBundleCodec.inspectAndInstallBundle(
                context = appContext,
                bundleFile = bundleFile,
                voiceModelManager = voiceModelManager,
                ttsModelManager = ttsModelManager,
                checkActive = { activeTaskJob?.isActive != false },
                onProgress = { pct ->
                    _state.update { it.copy(activeTransferPercent = pct) }
                }
            )
            bundleFile.delete()
            if (result == null) {
                _state.update {
                    it.copy(
                        phase = ModelShareTransferPhase.ERROR,
                        errorReason = ModelShareErrorReason.INVALID_BUNDLE
                    )
                }
                return
            }
            _state.update {
                it.copy(
                    phase = ModelShareTransferPhase.SUCCESS,
                    activeTransferPercent = 100,
                    installedResult = result,
                    errorReason = null
                )
            }
            onModelInstalledFromShare(result)
        } catch (t: Throwable) {
            Log.e(TAG, "Bundle installation failed", t)
            bundleFile.delete()
            _state.update {
                it.copy(
                    phase = ModelShareTransferPhase.ERROR,
                    errorReason = ModelShareErrorReason.INVALID_BUNDLE
                )
            }
        }
    }

    fun cancelActiveTransfer() {
        wifiProtocol.cancelActiveDownload()
        bluetoothProtocol.cancelActiveReceive()
        activeTaskJob?.cancel()
        activeTaskJob = null
        _state.update {
            it.copy(
                phase = if (it.mode == ModelShareMode.SENDING && it.bundleFile != null) {
                    ModelShareTransferPhase.HOSTING_READY
                } else {
                    ModelShareTransferPhase.IDLE
                },
                activeTransferPercent = 0,
                errorReason = null
            )
        }
    }

    fun close() {
        stopAllAndReset(keepClosed = true)
    }

    private fun stopAllAndReset(keepClosed: Boolean) {
        wifiProtocol.cancelActiveDownload()
        bluetoothProtocol.cancelActiveReceive()
        wifiProtocol.stopHosting()
        wifiProtocol.stopDiscovery()
        bluetoothProtocol.stopHosting()
        activeTaskJob?.cancel()
        activeTaskJob = null
        if (keepClosed) {
            _state.value = ModelShareUiState(mode = ModelShareMode.CLOSED)
        }
    }

    companion object {
        private const val TAG = "ModelShareCoord"
    }
}
