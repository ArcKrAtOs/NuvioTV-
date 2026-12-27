@file:OptIn(ExperimentalTvMaterial3Api::class)

package com.nuvio.tv.ui.screens.settings

import android.graphics.Bitmap
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.tv.material3.Button
import androidx.tv.material3.ButtonDefaults
import androidx.tv.material3.ExperimentalTvMaterial3Api
import androidx.tv.material3.MaterialTheme
import androidx.tv.material3.OutlinedButton
import androidx.tv.material3.Text
import com.nuvio.tv.R
import com.nuvio.tv.core.backup.BackupArchive
import com.nuvio.tv.core.backup.BackupParseResult
import com.nuvio.tv.core.backup.BackupTransferMode
import com.nuvio.tv.core.backup.BackupTransferServer
import com.nuvio.tv.core.backup.SavedBackupInfo
import com.nuvio.tv.core.qr.QrCodeGenerator
import com.nuvio.tv.core.server.DeviceIpAddress
import com.nuvio.tv.ui.components.NuvioDialog
import com.nuvio.tv.ui.screens.addon.QrCodeOverlay
import com.nuvio.tv.ui.theme.NuvioTheme
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

private enum class BackupPinPurpose {
    SAVE_LOCAL,
    SAVE_PHONE,
    UNLOCK_RESTORE
}

private data class TransferOverlayState(
    val url: String,
    val qrBitmap: Bitmap?,
    val instruction: String,
    val status: String? = null
)

@Composable
internal fun BackupSettingsContent(
    initialFocusRequester: FocusRequester? = null
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    var includeSecrets by remember { mutableStateOf(true) }
    var busy by remember { mutableStateOf(false) }
    var statusMessage by remember { mutableStateOf<String?>(null) }
    var statusIsError by remember { mutableStateOf(false) }

    var pinPurpose by remember { mutableStateOf<BackupPinPurpose?>(null) }
    var pinInput by remember { mutableStateOf("") }
    var pinError by remember { mutableStateOf<String?>(null) }
    var pendingEncryptedEnvelope by remember { mutableStateOf<JSONObject?>(null) }

    var showLocalPicker by remember { mutableStateOf(false) }
    var localBackups by remember { mutableStateOf<List<SavedBackupInfo>>(emptyList()) }

    var pendingRestorePayload by remember { mutableStateOf<JSONObject?>(null) }
    var restoredCountToRestart by remember { mutableStateOf<Int?>(null) }

    var activeServer by remember { mutableStateOf<BackupTransferServer?>(null) }
    var transferOverlay by remember { mutableStateOf<TransferOverlayState?>(null) }

    fun stopTransferServer() {
        runCatching { activeServer?.stop() }
        activeServer = null
        transferOverlay = null
    }

    DisposableEffect(Unit) {
        onDispose { stopTransferServer() }
    }

    fun showStatus(message: String, isError: Boolean = false) {
        statusMessage = message
        statusIsError = isError
    }

    fun runLocalBackup(pin: String?) {
        scope.launch {
            busy = true
            val result = withContext(Dispatchers.IO) {
                val fileName = BackupArchive.generateFileName()
                val bytes = BackupArchive.createBackupBytes(context, includeSecrets, pin)
                BackupArchive.saveToDownloads(context, fileName, bytes).map { path -> fileName to path }
            }
            busy = false
            result.onSuccess { (_, path) ->
                showStatus("Saved to $path")
            }.onFailure { err ->
                showStatus(err.message ?: "Could not save backup.", isError = true)
            }
        }
    }

    fun startDownloadServer(pin: String?) {
        scope.launch {
            busy = true
            val ip = DeviceIpAddress.get(context)
            if (ip.isNullOrBlank()) {
                busy = false
                showStatus("Connect this box to Wi-Fi or Ethernet first.", isError = true)
                return@launch
            }
            val prepared = withContext(Dispatchers.IO) {
                runCatching {
                    val fileName = BackupArchive.generateFileName()
                    val bytes = BackupArchive.createBackupBytes(context, includeSecrets, pin)
                    fileName to bytes
                }
            }
            busy = false
            prepared.onSuccess { (fileName, bytes) ->
                stopTransferServer()
                val server = BackupTransferServer(
                    mode = BackupTransferMode.DOWNLOAD,
                    downloadFileName = fileName,
                    downloadBytes = bytes
                )
                runCatching {
                    server.start()
                    val url = "http://$ip:${server.listeningPort}/"
                    val qr = runCatching { QrCodeGenerator.generate(url, 420, margin = 1) }.getOrNull()
                    activeServer = server
                    transferOverlay = TransferOverlayState(
                        url = url,
                        qrBitmap = qr,
                        instruction = "Scan on your phone or open the address on the same Wi-Fi to save a copy of your backup."
                    )
                }.onFailure { err ->
                    runCatching { server.stop() }
                    showStatus(err.message ?: "Could not start local backup server.", isError = true)
                }
            }.onFailure { err ->
                showStatus(err.message ?: "Could not create backup.", isError = true)
            }
        }
    }

    fun handleIncomingBackupBytes(bytes: ByteArray) {
        when (val parsed = BackupArchive.parseBackup(bytes)) {
            is BackupParseResult.Plain -> {
                pendingRestorePayload = parsed.payload
            }
            is BackupParseResult.NeedsPin -> {
                pendingEncryptedEnvelope = parsed.envelope
                pinInput = ""
                pinError = null
                pinPurpose = BackupPinPurpose.UNLOCK_RESTORE
            }
            is BackupParseResult.Error -> {
                showStatus(parsed.message, isError = true)
            }
        }
    }

    fun startUploadServer() {
        val ip = DeviceIpAddress.get(context)
        if (ip.isNullOrBlank()) {
            showStatus("Connect this box to Wi-Fi or Ethernet first.", isError = true)
            return
        }
        stopTransferServer()
        val server = BackupTransferServer(
            mode = BackupTransferMode.UPLOAD,
            onUploaded = { _, bytes ->
                scope.launch(Dispatchers.Main) {
                    stopTransferServer()
                    handleIncomingBackupBytes(bytes)
                }
            }
        )
        runCatching {
            server.start()
            val url = "http://$ip:${server.listeningPort}/"
            val qr = runCatching { QrCodeGenerator.generate(url, 420, margin = 1) }.getOrNull()
            activeServer = server
            transferOverlay = TransferOverlayState(
                url = url,
                qrBitmap = qr,
                instruction = "Scan on your phone or open the address on the same Wi-Fi to send a backup file to this TV."
            )
        }.onFailure { err ->
            runCatching { server.stop() }
            showStatus(err.message ?: "Could not start upload server.", isError = true)
        }
    }

    fun openLocalBackupPicker() {
        scope.launch {
            busy = true
            val found = withContext(Dispatchers.IO) { BackupArchive.listSavedBackups(context) }
            busy = false
            localBackups = found
            if (found.isEmpty()) {
                showStatus("No MONuvio backup files found in Downloads.", isError = true)
            } else {
                showLocalPicker = true
            }
        }
    }

    val currentOverlay = transferOverlay
    if (currentOverlay != null) {
        QrCodeOverlay(
            qrBitmap = currentOverlay.qrBitmap,
            serverUrl = currentOverlay.url,
            instruction = currentOverlay.instruction,
            status = currentOverlay.status,
            onClose = { stopTransferServer() }
        )
        return
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = NuvioTheme.spacing.lg)
    ) {
        SettingsDetailHeader(
            title = stringResource(R.string.backup_title),
            subtitle = stringResource(R.string.backup_subtitle)
        )

        if (!statusMessage.isNullOrBlank()) {
            Spacer(modifier = Modifier.height(10.dp))
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(10.dp))
                    .background(
                        if (statusIsError) Color(0xFF5C1E26).copy(alpha = 0.85f)
                        else Color(0xFF173D2C).copy(alpha = 0.85f)
                    )
                    .padding(horizontal = 14.dp, vertical = 10.dp)
            ) {
                Text(
                    text = statusMessage.orEmpty(),
                    style = MaterialTheme.typography.bodySmall,
                    color = Color.White
                )
            }
        }

        Spacer(modifier = Modifier.height(12.dp))

        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            verticalArrangement = Arrangement.spacedBy(16.dp),
            contentPadding = PaddingValues(bottom = 36.dp)
        ) {
            item(key = "backup_group") {
                SettingsGroupCard(title = stringResource(R.string.backup_group_backup)) {
                    SettingsActionRow(
                        title = stringResource(R.string.backup_now),
                        subtitle = if (busy) "Working…" else stringResource(R.string.backup_now_sub),
                        enabled = !busy,
                        modifier = if (initialFocusRequester != null) {
                            Modifier.focusRequester(initialFocusRequester)
                        } else {
                            Modifier
                        },
                        onClick = {
                            if (includeSecrets) {
                                pinInput = ""
                                pinError = null
                                pinPurpose = BackupPinPurpose.SAVE_LOCAL
                            } else {
                                runLocalBackup(null)
                            }
                        }
                    )

                    SettingsToggleRow(
                        title = stringResource(R.string.backup_include_secrets),
                        subtitle = stringResource(R.string.backup_include_secrets_sub),
                        checked = includeSecrets,
                        enabled = !busy,
                        onToggle = { includeSecrets = !includeSecrets }
                    )

                    SettingsActionRow(
                        title = stringResource(R.string.backup_save_phone),
                        subtitle = stringResource(R.string.backup_save_phone_sub),
                        enabled = !busy,
                        onClick = {
                            if (includeSecrets) {
                                pinInput = ""
                                pinError = null
                                pinPurpose = BackupPinPurpose.SAVE_PHONE
                            } else {
                                startDownloadServer(null)
                            }
                        }
                    )
                }
            }

            item(key = "restore_group") {
                SettingsGroupCard(title = stringResource(R.string.backup_group_restore)) {
                    SettingsActionRow(
                        title = stringResource(R.string.backup_restore_box),
                        subtitle = null,
                        enabled = !busy,
                        onClick = { openLocalBackupPicker() }
                    )

                    SettingsActionRow(
                        title = stringResource(R.string.backup_restore_phone),
                        subtitle = stringResource(R.string.backup_restore_phone_sub),
                        enabled = !busy,
                        onClick = { startUploadServer() }
                    )
                }
            }
        }
    }

    // PIN entry dialog (encrypt or decrypt backup)
    val activePinPurpose = pinPurpose
    if (activePinPurpose != null) {
        val title = when (activePinPurpose) {
            BackupPinPurpose.SAVE_LOCAL,
            BackupPinPurpose.SAVE_PHONE -> "Set backup PIN"
            BackupPinPurpose.UNLOCK_RESTORE -> "Enter backup PIN"
        }
        val subtitle = when (activePinPurpose) {
            BackupPinPurpose.SAVE_LOCAL,
            BackupPinPurpose.SAVE_PHONE -> "Use 4 or more digits to lock your passwords and keys."
            BackupPinPurpose.UNLOCK_RESTORE -> "This backup is locked with a PIN."
        }
        BackupPinDialog(
            title = title,
            subtitle = subtitle,
            pin = pinInput,
            error = pinError,
            onDigit = { d ->
                if (pinInput.length < 12) {
                    pinInput += d
                    pinError = null
                }
            },
            onBackspace = {
                if (pinInput.isNotEmpty()) {
                    pinInput = pinInput.dropLast(1)
                    pinError = null
                }
            },
            onConfirm = {
                if (pinInput.length < 4) {
                    pinError = "Enter at least 4 digits."
                    return@BackupPinDialog
                }
                val enteredPin = pinInput
                when (activePinPurpose) {
                    BackupPinPurpose.SAVE_LOCAL -> {
                        pinPurpose = null
                        runLocalBackup(enteredPin)
                    }
                    BackupPinPurpose.SAVE_PHONE -> {
                        pinPurpose = null
                        startDownloadServer(enteredPin)
                    }
                    BackupPinPurpose.UNLOCK_RESTORE -> {
                        val env = pendingEncryptedEnvelope ?: return@BackupPinDialog
                        scope.launch {
                            busy = true
                            val decrypted = withContext(Dispatchers.IO) {
                                BackupArchive.decryptBackup(env, enteredPin)
                            }
                            busy = false
                            decrypted.onSuccess { payload ->
                                pinPurpose = null
                                pendingEncryptedEnvelope = null
                                pendingRestorePayload = payload
                            }.onFailure {
                                pinError = "Wrong PIN or corrupted backup."
                            }
                        }
                    }
                }
            },
            onDismiss = {
                pinPurpose = null
                pendingEncryptedEnvelope = null
            }
        )
    }

    // Local backups picker dialog
    if (showLocalPicker) {
        val formatter = remember { SimpleDateFormat("MMM d, yyyy · HH:mm", Locale.getDefault()) }
        NuvioDialog(
            onDismiss = { showLocalPicker = false },
            title = stringResource(R.string.backup_restore_box),
            subtitle = "Choose a saved backup file to restore",
            width = 520.dp
        ) {
            LazyColumn(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(260.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                items(localBackups, key = { "${it.name}_${it.sizeBytes}" }) { item ->
                    val meta = buildString {
                        append(formatter.format(Date(item.modifiedAtMs)))
                        append(" • ")
                        append("${(item.sizeBytes / 1024).coerceAtLeast(1)} KB")
                        if (item.encrypted) append(" • PIN locked")
                    }
                    SettingsActionRow(
                        title = item.name,
                        subtitle = meta,
                        onClick = {
                            showLocalPicker = false
                            handleIncomingBackupBytes(item.bytes)
                        }
                    )
                }
            }
        }
    }

    // Confirm restore dialog
    val restorePayload = pendingRestorePayload
    if (restorePayload != null) {
        val dsCount = restorePayload.optJSONObject("dataStores")?.length() ?: 0
        val spCount = restorePayload.optJSONObject("sharedPrefs")?.length() ?: 0
        NuvioDialog(
            onDismiss = { pendingRestorePayload = null },
            title = "Restore backup?",
            subtitle = "This will replace your local MONuvio settings ($dsCount data stores, $spCount pref files). The app will restart afterward.",
            width = 480.dp
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(12.dp, Alignment.End)
            ) {
                OutlinedButton(onClick = { pendingRestorePayload = null }) {
                    Text("Cancel")
                }
                Button(
                    onClick = {
                        val toApply = restorePayload
                        pendingRestorePayload = null
                        scope.launch {
                            busy = true
                            val applied = withContext(Dispatchers.IO) {
                                BackupArchive.applyPayload(context, toApply)
                            }
                            busy = false
                            applied.onSuccess { count ->
                                restoredCountToRestart = count
                            }.onFailure { err ->
                                showStatus(err.message ?: "Restore failed.", isError = true)
                            }
                        }
                    }
                ) {
                    Text("Restore now")
                }
            }
        }
    }

    // Restart after restore dialog
    val restoredCount = restoredCountToRestart
    if (restoredCount != null) {
        NuvioDialog(
            onDismiss = { restoredCountToRestart = null },
            title = "Restore complete",
            subtitle = "Restored $restoredCount setting files. Restart MONuvio to apply everything.",
            width = 440.dp
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.End
            ) {
                Button(
                    onClick = { BackupArchive.restartApp(context) }
                ) {
                    Text("Restart MONuvio")
                }
            }
        }
    }
}

@Composable
private fun BackupPinDialog(
    title: String,
    subtitle: String,
    pin: String,
    error: String?,
    onDigit: (String) -> Unit,
    onBackspace: () -> Unit,
    onConfirm: () -> Unit,
    onDismiss: () -> Unit
) {
    val firstKeyFocus = remember { FocusRequester() }
    LaunchedEffect(Unit) {
        runCatching { firstKeyFocus.requestFocus() }
    }

    NuvioDialog(
        onDismiss = onDismiss,
        title = title,
        subtitle = subtitle,
        width = 380.dp
    ) {
        Column(
            modifier = Modifier.fillMaxWidth(),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(12.dp))
                    .background(Color.White.copy(alpha = 0.08f))
                    .padding(vertical = 12.dp),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = if (pin.isEmpty()) "• • • •" else "●".repeat(pin.length),
                    style = MaterialTheme.typography.headlineSmall.copy(fontWeight = FontWeight.SemiBold),
                    color = if (pin.isEmpty()) Color.White.copy(alpha = 0.35f) else Color.White
                )
            }

            if (!error.isNullOrBlank()) {
                Text(
                    text = error,
                    style = MaterialTheme.typography.bodySmall,
                    color = Color(0xFFFF7A85)
                )
            }

            val rows = listOf(
                listOf("1", "2", "3"),
                listOf("4", "5", "6"),
                listOf("7", "8", "9"),
                listOf("DEL", "0", "OK")
            )
            rows.forEachIndexed { rIdx, row ->
                Row(
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    row.forEachIndexed { cIdx, label ->
                        val isPrimary = label == "OK"
                        val modifier = Modifier
                            .width(86.dp)
                            .height(48.dp)
                            .then(
                                if (rIdx == 0 && cIdx == 0) Modifier.focusRequester(firstKeyFocus)
                                else Modifier
                            )
                        if (isPrimary) {
                            Button(
                                onClick = onConfirm,
                                modifier = modifier,
                                colors = ButtonDefaults.colors(
                                    containerColor = Color.White,
                                    contentColor = Color.Black
                                )
                            ) {
                                Text(label, fontWeight = FontWeight.SemiBold)
                            }
                        } else {
                            OutlinedButton(
                                onClick = {
                                    if (label == "DEL") onBackspace() else onDigit(label)
                                },
                                modifier = modifier
                            ) {
                                Text(label, fontWeight = FontWeight.Medium)
                            }
                        }
                    }
                }
            }
        }
    }
}
