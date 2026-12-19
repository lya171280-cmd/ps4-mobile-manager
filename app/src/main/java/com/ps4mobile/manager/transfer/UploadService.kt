package com.ps4mobile.manager.transfer

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.net.Uri
import android.os.Build
import android.os.IBinder
import androidx.core.app.ServiceCompat
import androidx.core.app.NotificationCompat
import androidx.core.content.ContextCompat
import com.ps4mobile.manager.R
import com.ps4mobile.manager.library.PackageEntry
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import org.json.JSONArray
import org.json.JSONObject
import java.util.UUID

internal data class ApprovedUpload(val target: FtpTarget, val login: FtpLogin, val directory: FtpDirectory, val file: PackageEntry)
internal data class UploadView(val running: Boolean = false, val progress: UploadProgress? = null,
    val outcome: String? = null, val matched: Boolean = false)
internal data class UploadHistory(val id: String, val name: String, val outcome: String)

internal object UploadRuntime {
    private var pending: ApprovedUpload? = null
    internal val state = MutableStateFlow(UploadView())
    private val records = MutableStateFlow<List<UploadHistory>>(emptyList())
    val history = records.asStateFlow()
    @Synchronized fun start(context: Context, upload: ApprovedUpload): Boolean {
        if (pending != null || state.value.running) return false
        pending = upload
        state.value = UploadView(running = true)
        return try {
            ContextCompat.startForegroundService(context, Intent(context, UploadService::class.java))
            true
        } catch (_: RuntimeException) {
            pending = null; state.value = UploadView(outcome = "START_FAILED"); false
        }
    }
    @Synchronized fun take(): ApprovedUpload? = pending.also { pending = null }
    @Synchronized fun load(context: Context) {
        val json = runCatching { JSONArray(prefs(context).getString("items", "[]")) }.getOrDefault(JSONArray())
        records.value = (0 until json.length()).mapNotNull { i -> json.optJSONObject(i)?.let {
            UploadHistory(it.optString("id"), it.optString("name"), it.optString("outcome"))
        } }
    }
    @Synchronized fun record(context: Context, item: UploadHistory) {
        load(context)
        records.value = (listOf(item) + records.value.filterNot { it.id == item.id }).take(30)
        val data = JSONArray()
        records.value.forEach { data.put(JSONObject().put("id", it.id).put("name", it.name).put("outcome", it.outcome)) }
        prefs(context).edit().putString("items", data.toString()).commit()
    }
    private fun prefs(context: Context) = context.getSharedPreferences("ftp_history", Context.MODE_PRIVATE)
}

/** Foreground-only transfer worker; process restart never restarts an upload or persists credentials. */
class UploadService : Service() {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private var work: Job? = null
    override fun onBind(intent: Intent?): IBinder? = null
    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (intent?.action == CANCEL) {
            work?.cancel(); if (work == null) stopSelf(); return START_NOT_STICKY
        }
        if (work != null) return START_NOT_STICKY
        val upload = UploadRuntime.take() ?: run { stopSelf(); return START_NOT_STICKY }
        val manager = getSystemService(NotificationManager::class.java)
        manager.createNotificationChannel(NotificationChannel(CHANNEL, getString(R.string.ftp_upload_title), NotificationManager.IMPORTANCE_LOW))
        try {
            ServiceCompat.startForeground(this, 12, notification(null),
                if (Build.VERSION.SDK_INT >= 29) ServiceInfo.FOREGROUND_SERVICE_TYPE_DATA_SYNC else 0)
        } catch (_: RuntimeException) {
            UploadRuntime.state.value = UploadView(outcome = "START_FAILED"); stopSelf(); return START_NOT_STICKY
        }
        val id = UUID.randomUUID().toString()
        work = scope.launch(start = CoroutineStart.UNDISPATCHED) {
            var outcome = "INTERRUPTED"
            var matched = false
            try {
                withContext(Dispatchers.IO) { UploadRuntime.record(this@UploadService, UploadHistory(id, upload.file.name, "INTERRUPTED")) }
                val receipt = FtpUpload().send(upload.target, upload.login, upload.directory, upload.file.size, {
                    val uri = Uri.parse(upload.file.uri)
                    if (uri.scheme != "content" || contentResolver.persistedUriPermissions.none { it.uri == uri && it.isReadPermission }) {
                        throw UploadFailure(UploadError.SOURCE)
                    }
                    contentResolver.openInputStream(uri) ?: throw UploadFailure(UploadError.SOURCE)
                }) { snapshot ->
                    UploadRuntime.state.value = UploadView(running = true, progress = snapshot)
                    manager.notify(12, notification(snapshot.fraction))
                }
                outcome = "COMPLETED"; matched = receipt.sizeMatched
            } catch (_: CancellationException) { outcome = "CANCELLED" }
            catch (e: UploadFailure) { outcome = e.reason.name }
            finally {
                withContext(NonCancellable + Dispatchers.IO) {
                    UploadRuntime.record(this@UploadService, UploadHistory(id, upload.file.name, outcome))
                }
                UploadRuntime.state.value = UploadRuntime.state.value.copy(running = false, outcome = outcome, matched = matched)
                stopSelf()
            }
        }
        return START_NOT_STICKY
    }
    override fun onTimeout(startId: Int, fgsType: Int) { work?.cancel(); stopSelf() }
    override fun onDestroy() { scope.cancel(); super.onDestroy() }
    private fun notification(fraction: Float?): Notification {
        val stop = PendingIntent.getService(this, 0, Intent(this, UploadService::class.java).setAction(CANCEL),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)
        return NotificationCompat.Builder(this, CHANNEL).setContentTitle(getString(R.string.ftp_upload_title))
            .setSmallIcon(android.R.drawable.stat_sys_upload).setOnlyAlertOnce(true).setOngoing(true)
            .setProgress(100, ((fraction ?: 0f) * 100).toInt(), fraction == null)
            .addAction(android.R.drawable.ic_menu_close_clear_cancel, getString(R.string.cancel), stop).build()
    }
    companion object {
        internal const val CANCEL = "com.ps4mobile.manager.cancelFtp"
        private const val CHANNEL = "ftp_transfer"
    }
}
