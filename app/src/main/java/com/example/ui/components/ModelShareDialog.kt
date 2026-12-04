package com.example.ui.components

import android.content.Intent
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Bluetooth
import androidx.compose.material.icons.filled.BluetoothDisabled
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.ErrorOutline
import androidx.compose.material.icons.filled.FolderOpen
import androidx.compose.material.icons.filled.PhoneAndroid
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.Wifi
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.share.BluetoothAvailability
import com.example.share.BluetoothModelShareProtocol
import com.example.share.BluetoothPeerDevice
import com.example.share.ModelShareErrorReason
import com.example.share.ModelShareMode
import com.example.share.ModelShareTransferPhase
import com.example.share.ModelShareUiState
import com.example.util.LocalAppStrings
import com.example.util.PhoneNumberUtilsExt
import java.util.Locale

private enum class ReceiveTransportTab { WIFI, BLUETOOTH, FILE }

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun ModelShareDialog(
    state: ModelShareUiState,
    onRefreshPeers: () -> Unit,
    onRefreshBluetoothState: () -> Unit,
    onReceiveFromWifi: (host: String, port: Int, label: String) -> Unit,
    onReceiveFromBluetooth: (BluetoothPeerDevice) -> Unit,
    onImportFromUri: (Uri) -> Unit,
    onBuildSystemShareIntent: (String) -> Intent?,
    onCancelTransfer: () -> Unit,
    onDismiss: () -> Unit,
    onFeedback: (String) -> Unit
) {
    if (state.mode == ModelShareMode.CLOSED) return

    val strings = LocalAppStrings.current
    val context = LocalContext.current
    val clipboard = LocalClipboardManager.current

    val btPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestMultiplePermissions()
    ) {
        onRefreshBluetoothState()
    }

    val openFileLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) {
            onImportFromUri(uri)
        }
    }

    val isSending = state.mode == ModelShareMode.SENDING

    AlertDialog(
        onDismissRequest = onDismiss,
        icon = {
            Icon(
                imageVector = if (isSending) Icons.Filled.Share else Icons.Filled.Download,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary
            )
        },
        title = {
            Text(
                text = if (isSending) strings.modelShareSendTitle else strings.modelShareReceiveTitle,
                style = MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.Bold
            )
        },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(max = 480.dp)
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                if (isSending) {
                    SendModelContent(
                        state = state,
                        onCopyAddress = { addr ->
                            clipboard.setText(AnnotatedString(addr))
                            onFeedback(strings.messageCopied)
                        },
                        onRequestBtPermission = {
                            val perms = BluetoothModelShareProtocol.requiredRuntimePermissions()
                            if (perms.isNotEmpty()) {
                                btPermissionLauncher.launch(perms)
                            } else {
                                onRefreshBluetoothState()
                            }
                        },
                        onOpenBtSettings = {
                            BluetoothModelShareProtocol.openBluetoothSettings(context)
                        },
                        onRefreshBt = onRefreshBluetoothState,
                        onLaunchSystemShare = {
                            val title = state.sharingModel?.let {
                                if (strings.isPersian) it.nameFa else it.nameEn
                            } ?: strings.modelShareSendTitle
                            val shareIntent = onBuildSystemShareIntent(title)
                            if (shareIntent != null) {
                                runCatching { context.startActivity(shareIntent) }
                            }
                        }
                    )
                } else {
                    ReceiveModelContent(
                        state = state,
                        onRefreshPeers = onRefreshPeers,
                        onRequestBtPermission = {
                            val perms = BluetoothModelShareProtocol.requiredRuntimePermissions()
                            if (perms.isNotEmpty()) {
                                btPermissionLauncher.launch(perms)
                            } else {
                                onRefreshPeers()
                            }
                        },
                        onOpenBtSettings = {
                            BluetoothModelShareProtocol.openBluetoothSettings(context)
                        },
                        onReceiveFromWifi = onReceiveFromWifi,
                        onReceiveFromBluetooth = onReceiveFromBluetooth,
                        onPickBundleFile = {
                            openFileLauncher.launch(arrayOf("*/*"))
                        },
                        onCancelTransfer = onCancelTransfer
                    )
                }
            }
        },
        confirmButton = {
            TextButton(
                onClick = onDismiss,
                modifier = Modifier.testTag("model_share_close_button")
            ) {
                Text(strings.modelShareDone)
            }
        }
    )
}

@Composable
private fun SendModelContent(
    state: ModelShareUiState,
    onCopyAddress: (String) -> Unit,
    onRequestBtPermission: () -> Unit,
    onOpenBtSettings: () -> Unit,
    onRefreshBt: () -> Unit,
    onLaunchSystemShare: () -> Unit
) {
    val strings = LocalAppStrings.current
    val model = state.sharingModel
    val modelName = model?.let { if (strings.isPersian) it.nameFa else it.nameEn }.orEmpty()

    if (modelName.isNotBlank()) {
        Surface(
            shape = RoundedCornerShape(14.dp),
            color = MaterialTheme.colorScheme.surfaceContainerHigh,
            modifier = Modifier.fillMaxWidth()
        ) {
            Row(
                modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text(
                    text = modelName,
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onSurface,
                    modifier = Modifier.weight(1f)
                )
                if (state.bundleSizeBytes > 0L) {
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = formatShareSize(state.bundleSizeBytes, strings.isPersian),
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.primary,
                        fontWeight = FontWeight.SemiBold
                    )
                }
            }
        }
    }

    when (state.phase) {
        ModelShareTransferPhase.PACKAGING -> {
            val pct = PhoneNumberUtilsExt.localizeDigits("${state.activeTransferPercent}%", strings.isPersian)
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    text = "${strings.modelSharePackaging} ($pct)",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.primary,
                    fontWeight = FontWeight.SemiBold
                )
                LinearProgressIndicator(
                    progress = { (state.activeTransferPercent / 100f).coerceIn(0f, 1f) },
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(7.dp)
                        .clip(RoundedCornerShape(6.dp))
                )
            }
        }

        ModelShareTransferPhase.ERROR -> {
            ShareErrorBanner(reason = state.errorReason)
        }

        else -> {
            Text(
                text = strings.modelShareReadySubtitle,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )

            // Live outgoing transfer indicator if a peer is currently pulling the bundle
            if (state.phase == ModelShareTransferPhase.TRANSFERRING) {
                val pct = PhoneNumberUtilsExt.localizeDigits("${state.activeTransferPercent}%", strings.isPersian)
                val sentText = formatShareSize(state.activeTransferBytes, strings.isPersian)
                val totalText = formatShareSize(state.activeTransferTotalBytes, strings.isPersian)
                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.55f),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(12.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Text(
                            text = "${strings.modelShareTransferring} $sentText / $totalText ($pct)",
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.onPrimaryContainer
                        )
                        LinearProgressIndicator(
                            progress = { (state.activeTransferPercent / 100f).coerceIn(0f, 1f) },
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(6.dp)
                                .clip(RoundedCornerShape(6.dp))
                        )
                    }
                }
            }

            if (state.completedTransfersCount > 0) {
                val countStr = PhoneNumberUtilsExt.localizeDigits(
                    state.completedTransfersCount.toString(),
                    strings.isPersian
                )
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = MaterialTheme.colorScheme.tertiaryContainer,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Filled.CheckCircle,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.onTertiaryContainer,
                            modifier = Modifier.size(16.dp)
                        )
                        Text(
                            text = String.format(strings.modelShareSentCountFormat, countStr),
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onTertiaryContainer,
                            fontWeight = FontWeight.SemiBold
                        )
                    }
                }
            }

            // 1. Standard Wi-Fi LAN (mDNS + HTTP) Card
            state.wifiEndpoint?.let { ep ->
                val addressText = "${ep.ipAddress}:${ep.port}"
                Surface(
                    shape = RoundedCornerShape(16.dp),
                    color = MaterialTheme.colorScheme.surface,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.45f)),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(12.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Filled.Wifi,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(18.dp)
                            )
                            Text(
                                text = strings.modelShareWifiReadyTitle,
                                style = MaterialTheme.typography.labelLarge,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                        }
                        Text(
                            text = strings.modelShareWifiHint,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Surface(
                            shape = RoundedCornerShape(10.dp),
                            color = MaterialTheme.colorScheme.surfaceContainerHigh,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = strings.modelShareWifiAddressLabel,
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                    Text(
                                        text = addressText,
                                        style = MaterialTheme.typography.titleSmall,
                                        fontWeight = FontWeight.Bold,
                                        color = MaterialTheme.colorScheme.primary
                                    )
                                }
                                IconButton(
                                    onClick = { onCopyAddress(addressText) },
                                    modifier = Modifier
                                        .size(40.dp)
                                        .testTag("share_copy_wifi_address")
                                ) {
                                    Icon(
                                        imageVector = Icons.Filled.ContentCopy,
                                        contentDescription = strings.copyText,
                                        modifier = Modifier.size(18.dp)
                                    )
                                }
                            }
                        }
                    }
                }
            }

            // 2. Standard Bluetooth RFCOMM Card
            Surface(
                shape = RoundedCornerShape(16.dp),
                color = MaterialTheme.colorScheme.surface,
                border = BorderStroke(
                    1.dp,
                    if (state.bluetoothHostingActive) {
                        MaterialTheme.colorScheme.primary.copy(alpha = 0.45f)
                    } else {
                        MaterialTheme.colorScheme.outlineVariant
                    }
                ),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier.padding(12.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Icon(
                            imageVector = if (state.bluetoothHostingActive) {
                                Icons.Filled.Bluetooth
                            } else {
                                Icons.Filled.BluetoothDisabled
                            },
                            contentDescription = null,
                            tint = if (state.bluetoothHostingActive) {
                                MaterialTheme.colorScheme.primary
                            } else {
                                MaterialTheme.colorScheme.onSurfaceVariant
                            },
                            modifier = Modifier.size(18.dp)
                        )
                        Text(
                            text = when {
                                state.bluetoothHostingActive -> strings.modelShareBluetoothReady
                                state.bluetoothAvailability == BluetoothAvailability.PERMISSION_REQUIRED ->
                                    strings.modelShareBluetoothNeedPermission
                                state.bluetoothAvailability == BluetoothAvailability.DISABLED ->
                                    strings.modelShareBluetoothDisabled
                                else -> strings.modelShareBluetoothNoHardware
                            },
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurface,
                            modifier = Modifier.weight(1f)
                        )
                    }

                    if (!state.bluetoothHostingActive) {
                        when (state.bluetoothAvailability) {
                            BluetoothAvailability.PERMISSION_REQUIRED -> {
                                FilledTonalButton(
                                    onClick = onRequestBtPermission,
                                    shape = RoundedCornerShape(12.dp),
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .testTag("share_grant_bt_permission")
                                ) {
                                    Text(strings.modelShareBluetoothGrantPermission)
                                }
                            }
                            BluetoothAvailability.DISABLED -> {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    OutlinedButton(
                                        onClick = onOpenBtSettings,
                                        shape = RoundedCornerShape(12.dp),
                                        modifier = Modifier.weight(1f)
                                    ) {
                                        Icon(
                                            imageVector = Icons.Filled.Settings,
                                            contentDescription = null,
                                            modifier = Modifier.size(16.dp)
                                        )
                                        Spacer(modifier = Modifier.width(6.dp))
                                        Text(
                                            text = strings.modelShareBluetoothOpenSettings,
                                            style = MaterialTheme.typography.labelSmall,
                                            maxLines = 1
                                        )
                                    }
                                    IconButton(
                                        onClick = onRefreshBt,
                                        modifier = Modifier.size(44.dp)
                                    ) {
                                        Icon(
                                            imageVector = Icons.Filled.Refresh,
                                            contentDescription = strings.modelShareRefresh
                                        )
                                    }
                                }
                            }
                            else -> Unit
                        }
                    }
                }
            }

            // 3. Standard Android System Share (Bluetooth OPP / Quick Share / Wi-Fi Direct)
            FilledTonalButton(
                onClick = onLaunchSystemShare,
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("share_system_sheet_button")
            ) {
                Icon(
                    imageVector = Icons.Filled.Share,
                    contentDescription = null,
                    modifier = Modifier.size(18.dp)
                )
                Spacer(modifier = Modifier.width(8.dp))
                Text(
                    text = strings.modelShareSystemShareButton,
                    style = MaterialTheme.typography.labelMedium,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            Text(
                text = strings.modelShareSystemShareDesc,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun ReceiveModelContent(
    state: ModelShareUiState,
    onRefreshPeers: () -> Unit,
    onRequestBtPermission: () -> Unit,
    onOpenBtSettings: () -> Unit,
    onReceiveFromWifi: (String, Int, String) -> Unit,
    onReceiveFromBluetooth: (BluetoothPeerDevice) -> Unit,
    onPickBundleFile: () -> Unit,
    onCancelTransfer: () -> Unit
) {
    val strings = LocalAppStrings.current
    var activeTab by remember { mutableStateOf(ReceiveTransportTab.WIFI) }
    var manualAddress by remember { mutableStateOf("") }

    when (state.phase) {
        ModelShareTransferPhase.TRANSFERRING,
        ModelShareTransferPhase.INSTALLING -> {
            val isInstalling = state.phase == ModelShareTransferPhase.INSTALLING
            val pct = PhoneNumberUtilsExt.localizeDigits("${state.activeTransferPercent}%", strings.isPersian)
            val statusLine = if (isInstalling) {
                "${strings.modelShareInstalling} ($pct)"
            } else {
                val readTxt = formatShareSize(state.activeTransferBytes, strings.isPersian)
                val totalTxt = if (state.activeTransferTotalBytes > 0L) {
                    " / ${formatShareSize(state.activeTransferTotalBytes, strings.isPersian)}"
                } else {
                    ""
                }
                "${strings.modelShareTransferring} $readTxt$totalTxt ($pct)"
            }

            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                if (state.activeTransferLabel.isNotBlank()) {
                    Text(
                        text = state.activeTransferLabel,
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                }
                Text(
                    text = statusLine,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.primary,
                    fontWeight = FontWeight.SemiBold
                )
                LinearProgressIndicator(
                    progress = { (state.activeTransferPercent / 100f).coerceIn(0.02f, 1f) },
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(8.dp)
                        .clip(RoundedCornerShape(8.dp))
                )
                OutlinedButton(
                    onClick = onCancelTransfer,
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("receive_cancel_transfer")
                ) {
                    Text(strings.cancel)
                }
            }
            return
        }

        ModelShareTransferPhase.SUCCESS -> {
            val installed = state.installedResult
            val installedName = installed?.let {
                if (strings.isPersian) it.nameFa else it.nameEn
            }.orEmpty()
            Surface(
                shape = RoundedCornerShape(16.dp),
                color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.65f),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier.padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Icon(
                        imageVector = Icons.Filled.CheckCircle,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(34.dp)
                    )
                    Text(
                        text = strings.modelShareReceivedSuccessTitle,
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onPrimaryContainer
                    )
                    if (installedName.isNotBlank()) {
                        Text(
                            text = installedName,
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onPrimaryContainer
                        )
                    }
                }
            }
            return
        }

        else -> Unit
    }

    if (state.phase == ModelShareTransferPhase.ERROR && state.errorReason != null) {
        ShareErrorBanner(reason = state.errorReason)
    }

    // Transport Tabs: Local Wi-Fi / Bluetooth / .avamodel File
    FlowRow(
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        FilterChip(
            selected = activeTab == ReceiveTransportTab.WIFI,
            onClick = { activeTab = ReceiveTransportTab.WIFI },
            leadingIcon = {
                Icon(Icons.Filled.Wifi, contentDescription = null, modifier = Modifier.size(16.dp))
            },
            label = { Text(strings.modelShareWifiTab) },
            modifier = Modifier.testTag("receive_tab_wifi")
        )
        FilterChip(
            selected = activeTab == ReceiveTransportTab.BLUETOOTH,
            onClick = { activeTab = ReceiveTransportTab.BLUETOOTH },
            leadingIcon = {
                Icon(Icons.Filled.Bluetooth, contentDescription = null, modifier = Modifier.size(16.dp))
            },
            label = { Text(strings.modelShareBluetoothTab) },
            modifier = Modifier.testTag("receive_tab_bluetooth")
        )
        FilterChip(
            selected = activeTab == ReceiveTransportTab.FILE,
            onClick = { activeTab = ReceiveTransportTab.FILE },
            leadingIcon = {
                Icon(Icons.Filled.FolderOpen, contentDescription = null, modifier = Modifier.size(16.dp))
            },
            label = { Text(strings.modelShareFileTab) },
            modifier = Modifier.testTag("receive_tab_file")
        )
    }

    when (activeTab) {
        ReceiveTransportTab.WIFI -> {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.weight(1f)
                ) {
                    CircularProgressIndicator(
                        modifier = Modifier.size(15.dp),
                        strokeWidth = 2.dp
                    )
                    Text(
                        text = strings.modelShareScanningWifi,
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.primary
                    )
                }
                IconButton(
                    onClick = onRefreshPeers,
                    modifier = Modifier
                        .size(40.dp)
                        .testTag("receive_refresh_wifi")
                ) {
                    Icon(
                        imageVector = Icons.Filled.Refresh,
                        contentDescription = strings.modelShareRefresh,
                        modifier = Modifier.size(18.dp)
                    )
                }
            }

            if (state.discoveredWifiPeers.isEmpty()) {
                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = MaterialTheme.colorScheme.surfaceContainerHigh,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(
                        text = strings.modelShareNoWifiPeersYet,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(12.dp)
                    )
                }
            } else {
                state.discoveredWifiPeers.forEach { peer ->
                    val peerModelName = if (strings.isPersian) peer.manifest.nameFa else peer.manifest.nameEn
                    val sizeTxt = formatShareSize(peer.manifest.bundleSizeBytes, strings.isPersian)
                    Surface(
                        shape = RoundedCornerShape(14.dp),
                        color = MaterialTheme.colorScheme.surface,
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.4f)),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(
                            modifier = Modifier.padding(12.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Filled.PhoneAndroid,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.primary,
                                    modifier = Modifier.size(16.dp)
                                )
                                Text(
                                    text = peer.manifest.deviceName,
                                    style = MaterialTheme.typography.labelLarge,
                                    fontWeight = FontWeight.Bold,
                                    modifier = Modifier.weight(1f)
                                )
                                Text(
                                    text = sizeTxt,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.secondary
                                )
                            }
                            Text(
                                text = peerModelName,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            Button(
                                onClick = {
                                    onReceiveFromWifi(
                                        peer.hostAddress,
                                        peer.port,
                                        "${peer.manifest.deviceName} • $peerModelName"
                                    )
                                },
                                shape = RoundedCornerShape(10.dp),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("receive_wifi_peer_${peer.serviceName}")
                            ) {
                                Icon(
                                    imageVector = Icons.Filled.Download,
                                    contentDescription = null,
                                    modifier = Modifier.size(16.dp)
                                )
                                Spacer(modifier = Modifier.width(6.dp))
                                Text(strings.modelShareConnectReceive)
                            }
                        }
                    }
                }
            }

            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f))

            // Manual IP:Port Hotspot fallback
            Text(
                text = strings.modelShareManualIpTitle,
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            OutlinedTextField(
                value = manualAddress,
                onValueChange = { manualAddress = it },
                placeholder = { Text(strings.modelShareManualIpHint, style = MaterialTheme.typography.bodySmall) },
                singleLine = true,
                shape = RoundedCornerShape(12.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("receive_manual_ip_input")
            )
            val parsedManual = parseHostPort(manualAddress)
            FilledTonalButton(
                onClick = {
                    if (parsedManual != null) {
                        onReceiveFromWifi(parsedManual.first, parsedManual.second, manualAddress.trim())
                    }
                },
                enabled = parsedManual != null,
                shape = RoundedCornerShape(12.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("receive_manual_ip_button")
            ) {
                Icon(Icons.Filled.Wifi, contentDescription = null, modifier = Modifier.size(16.dp))
                Spacer(modifier = Modifier.width(6.dp))
                Text(strings.modelShareConnectReceive)
            }
        }

        ReceiveTransportTab.BLUETOOTH -> {
            when (state.bluetoothAvailability) {
                BluetoothAvailability.PERMISSION_REQUIRED -> {
                    Text(
                        text = strings.modelShareBluetoothNeedPermission,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Button(
                        onClick = onRequestBtPermission,
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("receive_grant_bt_permission")
                    ) {
                        Text(strings.modelShareBluetoothGrantPermission)
                    }
                }

                BluetoothAvailability.DISABLED -> {
                    Text(
                        text = strings.modelShareBluetoothDisabled,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Button(
                            onClick = onOpenBtSettings,
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier.weight(1f)
                        ) {
                            Text(strings.modelShareBluetoothOpenSettings)
                        }
                        IconButton(onClick = onRefreshPeers, modifier = Modifier.size(48.dp)) {
                            Icon(Icons.Filled.Refresh, contentDescription = strings.modelShareRefresh)
                        }
                    }
                }

                BluetoothAvailability.NO_HARDWARE -> {
                    Text(
                        text = strings.modelShareBluetoothNoHardware,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }

                BluetoothAvailability.READY -> {
                    Text(
                        text = strings.modelShareBtReceiveHint,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text(
                            text = strings.modelSharePairedDevicesTitle,
                            style = MaterialTheme.typography.labelLarge,
                            fontWeight = FontWeight.SemiBold
                        )
                        Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                            IconButton(onClick = onRefreshPeers, modifier = Modifier.size(38.dp)) {
                                Icon(
                                    Icons.Filled.Refresh,
                                    contentDescription = strings.modelShareRefresh,
                                    modifier = Modifier.size(18.dp)
                                )
                            }
                            IconButton(onClick = onOpenBtSettings, modifier = Modifier.size(38.dp)) {
                                Icon(
                                    Icons.Filled.Settings,
                                    contentDescription = strings.modelShareBluetoothOpenSettings,
                                    modifier = Modifier.size(18.dp)
                                )
                            }
                        }
                    }

                    if (state.pairedBluetoothDevices.isEmpty()) {
                        Surface(
                            shape = RoundedCornerShape(14.dp),
                            color = MaterialTheme.colorScheme.surfaceContainerHigh,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text(
                                text = strings.modelShareNoPairedDevices,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.padding(12.dp)
                            )
                        }
                    } else {
                        state.pairedBluetoothDevices.forEach { dev ->
                            Surface(
                                shape = RoundedCornerShape(14.dp),
                                color = MaterialTheme.colorScheme.surface,
                                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.SpaceBetween
                                ) {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                                        modifier = Modifier.weight(1f)
                                    ) {
                                        Icon(
                                            imageVector = Icons.Filled.Bluetooth,
                                            contentDescription = null,
                                            tint = MaterialTheme.colorScheme.primary,
                                            modifier = Modifier.size(18.dp)
                                        )
                                        Text(
                                            text = dev.name,
                                            style = MaterialTheme.typography.bodyMedium,
                                            fontWeight = FontWeight.SemiBold,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }
                                    FilledTonalButton(
                                        onClick = { onReceiveFromBluetooth(dev) },
                                        shape = RoundedCornerShape(10.dp),
                                        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp),
                                        modifier = Modifier.testTag("receive_bt_device_${dev.address}")
                                    ) {
                                        Text(
                                            text = strings.modelShareConnectReceive,
                                            style = MaterialTheme.typography.labelSmall
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }

        ReceiveTransportTab.FILE -> {
            Surface(
                shape = RoundedCornerShape(14.dp),
                color = MaterialTheme.colorScheme.surfaceContainerHigh,
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier.padding(12.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Text(
                        text = strings.modelShareImportFileDesc,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Button(
                        onClick = onPickBundleFile,
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("receive_import_file_button")
                    ) {
                        Icon(
                            imageVector = Icons.Filled.FolderOpen,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(strings.modelShareImportFileButton)
                    }
                }
            }
        }
    }
}

@Composable
private fun ShareErrorBanner(reason: ModelShareErrorReason?) {
    val strings = LocalAppStrings.current
    val msg = when (reason) {
        ModelShareErrorReason.NETWORK_UNREACHABLE -> strings.modelShareErrNetwork
        ModelShareErrorReason.BLUETOOTH_UNAVAILABLE -> strings.modelShareErrBluetooth
        ModelShareErrorReason.INVALID_BUNDLE -> strings.modelShareErrInvalidBundle
        else -> strings.modelShareErrGeneric
    }
    Surface(
        shape = RoundedCornerShape(12.dp),
        color = MaterialTheme.colorScheme.errorContainer,
        modifier = Modifier.fillMaxWidth()
    ) {
        Row(
            modifier = Modifier.padding(10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Icon(
                imageVector = Icons.Filled.ErrorOutline,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onErrorContainer,
                modifier = Modifier.size(18.dp)
            )
            Text(
                text = msg,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onErrorContainer
            )
        }
    }
}

private fun parseHostPort(input: String): Pair<String, Int>? {
    val clean = input.trim().removePrefix("http://").removePrefix("https://").substringBefore('/')
    val colonIdx = clean.lastIndexOf(':')
    if (colonIdx <= 0 || colonIdx >= clean.lastIndex) return null
    val host = clean.substring(0, colonIdx).trim()
    val port = clean.substring(colonIdx + 1).trim().toIntOrNull() ?: return null
    if (host.isBlank() || port !in 1..65535) return null
    return host to port
}

private fun formatShareSize(bytes: Long, isPersian: Boolean): String {
    val mb = bytes / (1024.0 * 1024.0)
    val raw = when {
        mb >= 1024.0 -> String.format(Locale.US, "%.1f GB", mb / 1024.0)
        mb >= 10.0 -> String.format(Locale.US, "%.0f MB", mb)
        mb >= 0.1 -> String.format(Locale.US, "%.1f MB", mb)
        else -> "0 MB"
    }
    return PhoneNumberUtilsExt.localizeDigits(raw, isPersian)
}
