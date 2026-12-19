package com.ps4mobile.manager

import android.os.Bundle
import android.util.Log
import androidx.activity.compose.setContent
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.enableEdgeToEdge
import androidx.appcompat.app.AppCompatActivity
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.lifecycleScope
import androidx.navigation.compose.*
import androidx.room.Room
import com.ps4mobile.manager.library.LibraryDatabase
import com.ps4mobile.manager.storage.Documents
import com.ps4mobile.manager.storage.Settings
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch

private enum class Page(val title: Int, val summary: Int) {
    Dashboard(R.string.dashboard, R.string.dashboard_info), Library(R.string.library, R.string.library_info),
    Transfers(R.string.transfers, R.string.transfers_info), Installer(R.string.installer, R.string.installer_info),
    Devices(R.string.devices, R.string.devices_info), SettingsPage(R.string.settings, R.string.settings_info)
}

class MainActivity : AppCompatActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        val db = database ?: Room.databaseBuilder(applicationContext, LibraryDatabase::class.java, "library.db").build().also { database = it }
        val library = db.packages()
        val docs = Documents(contentResolver)
        setContent {
            val packages by library.observe().collectAsStateWithLifecycle(initialValue = emptyList())
            val snackbar = remember { SnackbarHostState() }
            val failure = stringResource(R.string.import_error)
            val picker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
                if (uri != null) lifecycleScope.launch {
                    try { library.save(docs.import(uri)) }
                    catch (e: CancellationException) { throw e }
                    catch (e: Exception) { Log.w("PkgLibrary", "Import failed: ${e.javaClass.simpleName}"); snackbar.showSnackbar(failure) }
                }
            }
            MaterialTheme(colorScheme = darkColorScheme(primary = Color(0xFF65A7FF), onPrimary = Color(0xFF001934), background = Color(0xFF090C13), surface = Color(0xFF111827), surfaceVariant = Color(0xFF19263A))) {
                val nav = rememberNavController()
                val entry by nav.currentBackStackEntryAsState()
                val current = Page.entries.firstOrNull { it.name == entry?.destination?.route } ?: Page.Dashboard
                var menu by remember { mutableStateOf(false) }
                fun go(page: Page) { if (page != current) nav.navigate(page.name) { popUpTo(Page.Dashboard.name); launchSingleTop = true } }
                Scaffold(snackbarHost = { SnackbarHost(snackbar) }, topBar = {
                    Surface(color = MaterialTheme.colorScheme.surface) {
                        Row(Modifier.fillMaxWidth().statusBarsPadding().padding(horizontal = 16.dp, vertical = 8.dp), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = androidx.compose.ui.Alignment.CenterVertically) {
                            Text("PS4 MOBILE MANAGER", Modifier.weight(1f), style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.primary)
                            Box {
                                TextButton(onClick = { menu = true }) { Text(stringResource(R.string.navigate)) }
                                DropdownMenu(expanded = menu, onDismissRequest = { menu = false }) {
                                    Page.entries.forEach { page -> DropdownMenuItem(text = { Text(stringResource(page.title)) }, onClick = { menu = false; go(page) }) }
                                }
                            }
                        }
                    }
                }) { inset ->
                    NavHost(nav, Page.Dashboard.name, Modifier.padding(inset)) {
                        Page.entries.forEach { page -> composable(page.name) {
                            Box(Modifier.fillMaxSize(), contentAlignment = androidx.compose.ui.Alignment.TopCenter) {
                                LazyColumn(Modifier.widthIn(max = 760.dp).fillMaxWidth(), contentPadding = PaddingValues(24.dp), verticalArrangement = Arrangement.spacedBy(16.dp)) {
                                    item {
                                        Text(stringResource(R.string.phase), color = MaterialTheme.colorScheme.primary, style = MaterialTheme.typography.labelLarge)
                                        Spacer(Modifier.height(8.dp))
                                        Text(stringResource(page.title), style = MaterialTheme.typography.headlineLarge)
                                    }
                                    item { Card(Modifier.fillMaxWidth()) { Text(stringResource(page.summary), Modifier.padding(20.dp)) } }
                                    when (page) {
                                        Page.Dashboard -> item { Button(onClick = { go(Page.Library) }) { Text(stringResource(R.string.library)) } }
                                        Page.Library -> {
                                            item { Button(onClick = { picker.launch(arrayOf("*/*")) }) { Text(stringResource(R.string.add)) } }
                                            if (packages.isEmpty()) item { Text(stringResource(R.string.empty)) }
                                            items(packages, key = { it.uri }) { file -> Card(Modifier.fillMaxWidth()) { Column(Modifier.padding(16.dp)) {
                                                Text(file.name)
                                                Text(file.size?.let { stringResource(R.string.bytes, it) } ?: stringResource(R.string.unknown_size), style = MaterialTheme.typography.labelMedium)
                                            } } }
                                        }
                                        Page.SettingsPage -> item {
                                            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                                listOf("" to stringResource(R.string.system), "en" to "English", "ar" to "العربية").forEach { (tag, label) ->
                                                    OutlinedButton(onClick = { Settings.setLanguage(tag) }) { Text(label) }
                                                }
                                            }
                                        }
                                        else -> Unit
                                    }
                                }
                            }
                        } }
                    }
                }
            }
        }
    }
    companion object { private var database: LibraryDatabase? = null }
}
