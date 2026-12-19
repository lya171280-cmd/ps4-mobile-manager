package com.ps4mobile.manager

import android.util.Log
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.ps4mobile.manager.integration.*
import androidx.compose.ui.platform.testTag
import androidx.compose.runtime.saveable.rememberSaveable
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch

@Composable
internal fun GoldHenSection(probe: (suspend (GoldHenEndpoint) -> FtpStatus)? = null) {
    val adapter = remember { GoldHenAdapter() }
    val scope = rememberCoroutineScope()
    var host by rememberSaveable { mutableStateOf("") }
    var port by rememberSaveable { mutableStateOf(GOLDHEN_FTP_PORT.toString()) }
    var busy by remember { mutableStateOf(false) }
    var cancelled by remember { mutableStateOf(false) }
    var result by remember { mutableStateOf<FtpStatus?>(null) }
    var job by remember { mutableStateOf<Job?>(null) }
    val endpoint = remember(host, port) { goldHenEndpoint(host, port) }
    val hostError = remember(host) { host.isNotEmpty() && goldHenHost(host) == null }
    val portError = remember(port) { goldHenPort(port) == null }
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(stringResource(R.string.goldhen_title), style = MaterialTheme.typography.titleLarge)
        Text(stringResource(R.string.goldhen_intro))
        OutlinedTextField(host, { if (it.length <= 253) { host = it; result = null; cancelled = false } },
            modifier = Modifier.fillMaxWidth().testTag("goldhen_host"), enabled = !busy, isError = hostError,
            label = { Text(stringResource(R.string.goldhen_host)) },
            supportingText = { if (hostError) Text(stringResource(R.string.goldhen_host_error)) }, singleLine = true)
        OutlinedTextField(port, { if (it.length <= 8) { port = it; result = null; cancelled = false } },
            modifier = Modifier.fillMaxWidth().testTag("goldhen_port"), enabled = !busy, isError = portError,
            label = { Text(stringResource(R.string.goldhen_port)) },
            supportingText = { if (portError) Text(stringResource(R.string.goldhen_port_error)) }, singleLine = true)
        Button(modifier = Modifier.testTag("goldhen_test"), enabled = !busy && endpoint != null, onClick = {
            val target = endpoint ?: return@Button
            busy = true; cancelled = false; result = null
            job = scope.launch(start = CoroutineStart.UNDISPATCHED) {
                try {
                    val outcome = probe?.invoke(target) ?: adapter.check(target.host, target.port)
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
                FtpState.ADDRESS_UNAVAILABLE -> R.string.probe_address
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
