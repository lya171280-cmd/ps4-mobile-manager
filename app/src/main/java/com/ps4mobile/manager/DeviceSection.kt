package com.ps4mobile.manager

import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.ps4mobile.manager.integration.*
import com.ps4mobile.manager.library.DeviceProfile
import kotlinx.coroutines.launch
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.Job
import kotlinx.coroutines.CancellationException
import android.util.Log

@Composable
internal fun DeviceSection(devices: List<DeviceProfile>, probe: Ps4ConnectionAdapter, save: (DeviceProfile) -> Unit, remove: (DeviceProfile) -> Unit, goldHenProbe: (suspend (GoldHenEndpoint) -> FtpStatus)? = null) {
    var id by remember { mutableLongStateOf(0) }
    var name by remember { mutableStateOf("") }
    var host by remember { mutableStateOf("") }
    var port by remember { mutableStateOf("12800") }
    val valid = name.isNotBlank() && runCatching { systemUrl(host.trim(), port.toInt()) }.isSuccess
    val scope = rememberCoroutineScope()
    var busy by remember { mutableStateOf(false) }
    var result by remember { mutableStateOf<ProbeResult?>(null) }
    var tested by remember { mutableStateOf<DeviceProfile?>(null) }
    var running by remember { mutableStateOf<Job?>(null) }
    var cancelled by remember { mutableStateOf(false) }
    fun test(device: DeviceProfile) {
        if (busy) return
        busy = true; result = null; cancelled = false; tested = device
        running = scope.launch(start = CoroutineStart.UNDISPATCHED) {
            try {
                val outcome = probe.check(ConsoleEndpoint(device.host, device.port))
                result = outcome
                // Strict allow-list: no endpoint, body, exception message, device name or service text.
                Log.i("Ps4Probe", "state=${outcome.state} http=${outcome.httpCode} responseMs=${outcome.responseMillis}")
            } catch (e: CancellationException) {
                Log.i("Ps4Probe", "state=CANCELLED")
                throw e
            } finally { busy = false }
        }
    }
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        GoldHenSection(goldHenProbe)
        HorizontalDivider()
        Text(stringResource(R.string.nextgen_optional), style = MaterialTheme.typography.titleMedium)
        OutlinedTextField(name, { name = it.take(80) }, label = { Text(stringResource(R.string.device_name)) }, singleLine = true)
        OutlinedTextField(host, { host = it.take(253) }, modifier = Modifier.testTag("nextgen_host"), label = { Text(stringResource(R.string.device_host)) }, singleLine = true)
        OutlinedTextField(port, { port = it.take(5) }, modifier = Modifier.testTag("nextgen_port"), label = { Text(stringResource(R.string.nextgen_port)) }, singleLine = true)
        if (!valid) Text(stringResource(R.string.invalid_endpoint))
        Button(enabled = valid, onClick = {
            save(DeviceProfile(id, name.trim(), host.trim(), port.toInt())); id = 0; name = ""; host = ""; port = "12800"
        }) { Text(stringResource(R.string.save_device)) }
        if (busy) {
            Text(stringResource(R.string.checking))
            TextButton(onClick = { cancelled = true; running?.cancel() }) { Text(stringResource(R.string.cancel)) }
        }
        if (cancelled) Text(stringResource(R.string.probe_cancelled))
        result?.let {
            tested?.let { device -> Text(device.name) }
            Text(stringResource(when (it.state) {
                ProbeState.INVALID_ENDPOINT -> R.string.invalid_endpoint
                ProbeState.ADDRESS_UNAVAILABLE -> R.string.probe_address
                ProbeState.CONNECTION_REFUSED -> R.string.probe_refused
                ProbeState.INVALID_RESPONSE -> R.string.probe_bad_response
                ProbeState.TIMEOUT -> R.string.probe_timeout
                ProbeState.UNREACHABLE -> R.string.probe_unreachable
                ProbeState.SERVICE_UNAVAILABLE -> R.string.probe_unavailable
                ProbeState.SERVICE_REPORTED -> R.string.probe_available
            }))
            it.version?.let { version -> Text(stringResource(R.string.reported_version, version)) }
            it.responseMillis?.let { time -> Text(stringResource(R.string.probe_latency, time)) }
            it.httpCode?.let { status -> Text(stringResource(R.string.probe_http, status)) }
            Text(stringResource(R.string.install_unknown))
            Text(stringResource(R.string.firmware_unknown))
        }
        if (!busy && (result != null || cancelled)) {
            val sameProfile = devices.firstOrNull { it == tested }
            if (sameProfile != null) TextButton(onClick = { test(sameProfile) }) { Text(stringResource(R.string.probe_retry)) }
        }
        devices.forEach { device ->
            key(device.id) {
                Card(Modifier.fillMaxWidth()) { Column(Modifier.padding(12.dp)) {
                    Text(device.name)
                    Text("${device.host} · ${device.port}")
                    TextButton(onClick = { id = device.id; name = device.name; host = device.host; port = device.port.toString() }) { Text(stringResource(R.string.edit_device)) }
                    TextButton(onClick = { remove(device); if (id == device.id) { id = 0; name = ""; host = ""; port = "12800" } }) { Text(stringResource(R.string.remove_device)) }
                    TextButton(enabled = !busy, onClick = { test(device) }) { Text(stringResource(R.string.test_device)) }
                } }
            }
        }
    }
}
