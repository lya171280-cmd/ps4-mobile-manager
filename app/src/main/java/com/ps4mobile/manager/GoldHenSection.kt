package com.ps4mobile.manager

import android.util.Log
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.ps4mobile.manager.integration.*
import com.ps4mobile.manager.library.DeviceProfile
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch

@Composable
internal fun GoldHenSection(devices: List<DeviceProfile>) {
    val adapter = remember { GoldHenAdapter() }
    val scope = rememberCoroutineScope()
    var selected by remember { mutableStateOf<DeviceProfile?>(null) }
    var port by remember { mutableStateOf(GOLDHEN_FTP_PORT.toString()) }
    var open by remember { mutableStateOf(false) }
    var busy by remember { mutableStateOf(false) }
    var cancelled by remember { mutableStateOf(false) }
    var result by remember { mutableStateOf<FtpStatus?>(null) }
    var job by remember { mutableStateOf<Job?>(null) }
    val profile = selected?.takeIf { it in devices }
    val number = port.toIntOrNull()
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(stringResource(R.string.goldhen_title), style = MaterialTheme.typography.titleLarge)
        Text(stringResource(R.string.goldhen_intro))
        Box {
            OutlinedButton(enabled = devices.isNotEmpty() && !busy, onClick = { open = true }) {
                Text(profile?.name ?: stringResource(R.string.goldhen_select))
            }
            DropdownMenu(expanded = open, onDismissRequest = { open = false }) {
                devices.forEach { device ->
                    DropdownMenuItem(text = { Text(device.name) }, onClick = {
                        selected = device; result = null; cancelled = false; open = false
                    })
                }
            }
        }
        OutlinedTextField(port, { port = it.filter(Char::isDigit).take(5); result = null; cancelled = false },
            enabled = !busy, label = { Text(stringResource(R.string.goldhen_port)) }, singleLine = true)
        Button(enabled = !busy && profile != null && number != null && number in 1..65535, onClick = {
            val device = profile ?: return@Button
            val ftpPort = number ?: return@Button
            busy = true; cancelled = false; result = null
            job = scope.launch(start = CoroutineStart.UNDISPATCHED) {
                try {
                    val outcome = adapter.check(device.host, ftpPort)
                    result = outcome
                    Log.i("GoldHenProbe", "state=${outcome.state} tcp=${outcome.tcpReached} reply=${outcome.replyCode} responseMs=${outcome.responseMillis}")
                } finally { busy = false }
            }
        }) { Text(stringResource(R.string.goldhen_test)) }
        if (busy) {
            Text(stringResource(R.string.checking))
            TextButton(onClick = { cancelled = true; job?.cancel() }) { Text(stringResource(R.string.cancel)) }
        }
        if (cancelled) Text(stringResource(R.string.probe_cancelled))
        Text(stringResource(when (result?.state) {
            FtpState.DETECTED -> R.string.ftp_detected
            null -> R.string.ftp_unknown
            else -> R.string.ftp_unavailable
        }))
        result?.let { outcome ->
            Text(stringResource(when (outcome.state) {
                FtpState.DETECTED -> R.string.ftp_greeting_ok
                FtpState.INVALID_ADDRESS -> R.string.ftp_input_error
                FtpState.REFUSED -> R.string.probe_refused
                FtpState.UNREACHABLE -> R.string.probe_unreachable
                FtpState.TIMEOUT -> R.string.probe_timeout
                FtpState.UNAVAILABLE -> R.string.ftp_no_greeting
                FtpState.MALFORMED_GREETING -> R.string.ftp_malformed
            }))
            if (outcome.tcpReached) Text(stringResource(R.string.ftp_tcp))
            outcome.replyCode?.let { Text(stringResource(R.string.ftp_reply, it)) }
            outcome.responseMillis?.let { Text(stringResource(R.string.ftp_latency, it)) }
        }
        Text(stringResource(R.string.install_unknown))
        Text(stringResource(R.string.firmware_unknown))
    }
}
