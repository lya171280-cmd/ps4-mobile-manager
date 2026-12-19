package com.ps4mobile.manager.transfer

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.ps4mobile.manager.R
import com.ps4mobile.manager.integration.goldHenEndpoint
import com.ps4mobile.manager.library.DeviceProfile
import com.ps4mobile.manager.library.PackageEntry
import com.ps4mobile.manager.storage.Documents
import kotlinx.coroutines.*

@Composable
internal fun TransferCenter(devices: List<DeviceProfile>) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val upload by UploadRuntime.state.collectAsStateWithLifecycle()
    val history by UploadRuntime.history.collectAsStateWithLifecycle()
    LaunchedEffect(Unit) { withContext(Dispatchers.IO) { UploadRuntime.load(context) } }
    var host by remember { mutableStateOf("") }
    var port by remember { mutableStateOf("2121") }
    var user by remember { mutableStateOf("") }
    var password by remember { mutableStateOf("") }
    var credentials by remember { mutableStateOf(false) }
    var menu by remember { mutableStateOf(false) }
    var file by remember { mutableStateOf<PackageEntry?>(null) }
    var listing by remember { mutableStateOf<FtpListing?>(null) }
    var selected by remember { mutableStateOf<FtpDirectory?>(null) }
    var error by remember { mutableStateOf<String?>(null) }
    var browsing by remember { mutableStateOf(false) }
    var browseJob by remember { mutableStateOf<Job?>(null) }
    var confirm by remember { mutableStateOf(false) }
    val picker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) scope.launch {
            error = null
            try { file = Documents(context.contentResolver).import(uri) }
            catch (e: CancellationException) { throw e }
            catch (_: Exception) { file = null; error = "SOURCE" }
        }
    }
    val requestNotification = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        if (!granted) error = "NOTIFICATION"
    }
    val endpoint = goldHenEndpoint(host, port)?.takeIf { ':' in it.host || it.host.all { c -> c.isDigit() || c == '.' } }
    val locked = browsing || upload.running
    fun invalidate() { listing = null; selected = null; error = null }
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(stringResource(R.string.ftp_transfer_intro))
        Button(enabled = !locked, onClick = { picker.launch(arrayOf("*/*")) }) { Text(stringResource(R.string.add)) }
        file?.let { Text(it.name) }
        Box {
            OutlinedButton(enabled = !locked && devices.isNotEmpty(), onClick = { menu = true }) { Text(stringResource(R.string.goldhen_select)) }
            DropdownMenu(expanded = menu, onDismissRequest = { menu = false }) {
                devices.forEach { device -> DropdownMenuItem(text = { Text(device.name) }, onClick = { host = device.host; invalidate(); menu = false }) }
            }
        }
        OutlinedTextField(host, { host = it.take(253); invalidate() }, enabled = !locked, singleLine = true,
            label = { Text(stringResource(R.string.ftp_transfer_ip)) }, isError = host.isNotBlank() && endpoint == null)
        OutlinedTextField(port, { port = it.take(8); invalidate() }, enabled = !locked, singleLine = true,
            label = { Text(stringResource(R.string.goldhen_port)) })
        if (host.isNotBlank() && endpoint == null) Text(stringResource(R.string.ftp_input_error))
        TextButton(enabled = !locked, onClick = { credentials = !credentials; user = ""; password = ""; invalidate() }) {
            Text(stringResource(R.string.ftp_credentials))
        }
        if (credentials) {
            Text(stringResource(R.string.ftp_cleartext))
            OutlinedTextField(user, { user = it.take(128); invalidate() }, enabled = !locked, singleLine = true,
                label = { Text(stringResource(R.string.ftp_user)) })
            OutlinedTextField(password, { password = it.take(256); invalidate() }, enabled = !locked, singleLine = true,
                visualTransformation = PasswordVisualTransformation(), label = { Text(stringResource(R.string.ftp_password)) })
        }
        Button(enabled = !locked && endpoint != null && (!credentials || user.isNotBlank()), onClick = {
            val e = endpoint ?: return@Button
            invalidate(); browsing = true
            browseJob = scope.launch(start = CoroutineStart.UNDISPATCHED) {
                try { listing = FtpUpload().browse(FtpTarget(e.host, e.port), FtpLogin(user, password)) }
                catch (e: UploadFailure) { error = e.reason.name }
                finally { browsing = false }
            }
        }) { Text(stringResource(R.string.ftp_list)) }
        if (browsing) TextButton(onClick = { browseJob?.cancel() }) { Text(stringResource(R.string.cancel)) }
        listing?.let { list ->
            Text(stringResource(R.string.ftp_destination))
            if (!list.uniqueAdvertised) Text(stringResource(R.string.ftp_unsupported))
            if (list.directories.none { it.canCreate }) Text(stringResource(R.string.ftp_no_destination))
            list.directories.forEach { directory ->
                Row(verticalAlignment = androidx.compose.ui.Alignment.CenterVertically) {
                    RadioButton(selected = selected == directory, enabled = list.uniqueAdvertised && directory.canCreate && !locked, onClick = { selected = directory })
                    Text(directory.child ?: stringResource(R.string.ftp_current))
                }
            }
            Text(stringResource(if (list.restAdvertised) R.string.ftp_resume_advertised else R.string.ftp_resume_unknown))
        }
        Button(enabled = !locked && file != null && listing?.uniqueAdvertised == true && selected != null && endpoint != null, onClick = {
            if (Build.VERSION.SDK_INT >= 33 && context.checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED) {
                requestNotification.launch(Manifest.permission.POST_NOTIFICATIONS)
            } else confirm = true
        }) { Text(stringResource(R.string.ftp_start)) }
        if (confirm) AlertDialog(onDismissRequest = { confirm = false }, title = { Text(stringResource(R.string.ftp_start)) },
            text = { Text(stringResource(R.string.ftp_confirm, file?.name.orEmpty(), selected?.let { d ->
                if (d.child == null) d.root else "${d.root.trimEnd('/')}/${d.child}"
            }.orEmpty())) },
            confirmButton = { TextButton(onClick = {
                confirm = false
                val e = endpoint; val f = file; val d = selected
                if (e != null && f != null && d != null && UploadRuntime.start(context,
                    ApprovedUpload(FtpTarget(e.host, e.port), FtpLogin(user, password), d, f))) {
                    password = ""; invalidate()
                }
            }) { Text(stringResource(R.string.ftp_start)) } },
            dismissButton = { TextButton(onClick = { confirm = false }) { Text(stringResource(R.string.cancel)) } })
        upload.progress?.let { snapshot ->
            val fraction = snapshot.fraction
            if (fraction == null) LinearProgressIndicator(Modifier.fillMaxWidth())
            else LinearProgressIndicator(progress = { fraction }, modifier = Modifier.fillMaxWidth())
            Text(stringResource(R.string.ftp_bytes, snapshot.bytes, snapshot.total?.toString() ?: "?"))
            Text(stringResource(R.string.ftp_rate, snapshot.bytesPerSecond / 1_000_000))
            fraction?.let { Text(stringResource(R.string.ftp_percent, (it * 100).toInt())) }
            snapshot.secondsRemaining?.let { Text(stringResource(R.string.ftp_eta, it)) }
        }
        if (upload.running) TextButton(onClick = { context.startService(Intent(context, UploadService::class.java).setAction(UploadService.CANCEL)) }) {
            Text(stringResource(R.string.cancel))
        }
        (error ?: upload.outcome)?.let { Text(stringResource(uploadMessage(it))) }
        if (upload.outcome == "COMPLETED") Text(stringResource(if (upload.matched) R.string.ftp_size_only else R.string.ftp_integrity_unknown))
        Text(stringResource(R.string.ftp_history), style = MaterialTheme.typography.titleMedium)
        history.take(10).forEach { Text("${it.name} — ${stringResource(uploadMessage(it.outcome))}") }
    }
}

private fun uploadMessage(outcome: String) = when (outcome) {
    "COMPLETED" -> R.string.ftp_completed
    "CANCELLED" -> R.string.ftp_cancelled_partial
    "INTERRUPTED" -> R.string.ftp_interrupted_partial
    "UNSUPPORTED" -> R.string.ftp_unsupported
    "AUTH_REQUIRED" -> R.string.ftp_auth_required
    "AUTH_REJECTED" -> R.string.ftp_auth_rejected
    "NOT_WRITABLE", "DESTINATION_CHANGED" -> R.string.ftp_destination_changed
    "SOURCE" -> R.string.ftp_source_error
    "STORE_REFUSED" -> R.string.ftp_store_refused
    "SIZE_MISMATCH" -> R.string.ftp_size_mismatch
    "PASSIVE" -> R.string.ftp_passive_error
    "TIMEOUT" -> R.string.probe_timeout
    "CONNECTION" -> R.string.probe_unreachable
    "NOTIFICATION", "START_FAILED" -> R.string.ftp_notification_needed
    else -> R.string.ftp_protocol_error
}
