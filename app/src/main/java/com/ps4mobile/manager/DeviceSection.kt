package com.ps4mobile.manager

import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.ps4mobile.manager.integration.*
import com.ps4mobile.manager.library.DeviceProfile
import kotlinx.coroutines.launch

@Composable
internal fun DeviceSection(devices: List<DeviceProfile>, probe: ReadOnlyProbe, save: (DeviceProfile) -> Unit, remove: (DeviceProfile) -> Unit) {
    var id by remember { mutableLongStateOf(0) }
    var name by remember { mutableStateOf("") }
    var host by remember { mutableStateOf("") }
    var port by remember { mutableStateOf("12800") }
    val valid = name.isNotBlank() && runCatching { systemUrl(host.trim(), port.toInt()) }.isSuccess
    val scope = rememberCoroutineScope()
    var busy by remember { mutableStateOf(false) }
    var result by remember { mutableStateOf<ProbeResult?>(null) }
    var tested by remember { mutableStateOf("") }
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        OutlinedTextField(name, { name = it.take(80) }, label = { Text(stringResource(R.string.device_name)) }, singleLine = true)
        OutlinedTextField(host, { host = it.take(253) }, label = { Text(stringResource(R.string.device_host)) }, singleLine = true)
        OutlinedTextField(port, { port = it.take(5) }, label = { Text(stringResource(R.string.device_port)) }, singleLine = true)
        if (!valid) Text(stringResource(R.string.invalid_endpoint))
        Button(enabled = valid, onClick = {
            save(DeviceProfile(id, name.trim(), host.trim(), port.toInt())); id = 0; name = ""; host = ""; port = "12800"
        }) { Text(stringResource(R.string.save_device)) }
        if (busy) Text(stringResource(R.string.checking))
        result?.let {
            Text(tested)
            Text(stringResource(when (it.state) {
                ProbeState.TIMEOUT -> R.string.probe_timeout
                ProbeState.UNREACHABLE -> R.string.probe_unreachable
                ProbeState.SERVICE_UNAVAILABLE -> R.string.probe_unavailable
                ProbeState.SERVICE_REPORTED -> R.string.probe_available
            }))
            it.version?.let { version -> Text(stringResource(R.string.reported_version, version)) }
            Text(stringResource(R.string.install_unknown))
        }
        devices.forEach { device ->
            key(device.id) {
                Card(Modifier.fillMaxWidth()) { Column(Modifier.padding(12.dp)) {
                    Text(device.name)
                    Text("${device.host} · ${device.port}")
                    TextButton(onClick = { id = device.id; name = device.name; host = device.host; port = device.port.toString() }) { Text(stringResource(R.string.edit_device)) }
                    TextButton(onClick = { remove(device); if (id == device.id) { id = 0; name = ""; host = ""; port = "12800" } }) { Text(stringResource(R.string.remove_device)) }
                    TextButton(enabled = !busy, onClick = {
                        busy = true; result = null; tested = "${device.name} · ${device.host}:${device.port}"
                        scope.launch { try { result = probe.check(ConsoleEndpoint(device.host, device.port)) } finally { busy = false } }
                    }) { Text(stringResource(R.string.test_device)) }
                } }
            }
        }
    }
}
