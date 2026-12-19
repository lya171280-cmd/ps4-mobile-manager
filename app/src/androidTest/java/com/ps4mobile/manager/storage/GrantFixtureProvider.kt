package com.ps4mobile.manager.storage

import android.content.ContentProvider
import android.content.ContentValues
import android.content.Intent
import android.database.Cursor
import android.database.MatrixCursor
import android.net.Uri
import android.os.Binder
import android.os.Bundle
import android.os.ParcelFileDescriptor
import android.provider.OpenableColumns
import java.io.File

/** Test APK only; control calls are restricted to the debug app under test. */
class GrantFixtureProvider : ContentProvider() {
    companion object {
        const val AUTH = "com.ps4mobile.manager.test.grantfixture"
        val uri: Uri = Uri.parse("content://$AUTH/test.pkg")
        val bytes = byteArrayOf(48, 11, 92)
    }
    private val fixture get() = File(requireNotNull(context).filesDir, "test.pkg")
    override fun onCreate() = true
    override fun call(method: String, arg: String?, extras: Bundle?): Bundle {
        val ctx = requireNotNull(context)
        check(Binder.getCallingUid() == ctx.packageManager.getPackageUid("com.ps4mobile.manager", 0))
        val identity = Binder.clearCallingIdentity()
        try {
        when (method) {
            "grant" -> {
                fixture.writeBytes(bytes)
                ctx.grantUriPermission("com.ps4mobile.manager", uri,
                    Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_PERSISTABLE_URI_PERMISSION)
            }
            "revoke" -> ctx.revokeUriPermission(uri, Intent.FLAG_GRANT_READ_URI_PERMISSION)
            "unavailable" -> check(fixture.renameTo(File(fixture.parentFile, "unavailable.pkg")))
            "restore" -> check(File(fixture.parentFile, "unavailable.pkg").renameTo(fixture))
            else -> error("Unsupported test method")
        }
        return Bundle().apply { putBoolean("ok", true) }
        } finally { Binder.restoreCallingIdentity(identity) }
    }
    override fun query(uri: Uri, projection: Array<out String>?, selection: String?, selectionArgs: Array<out String>?, sortOrder: String?): Cursor {
        require(uri == Companion.uri)
        return MatrixCursor(arrayOf(OpenableColumns.DISPLAY_NAME, OpenableColumns.SIZE)).apply {
            if (fixture.exists()) addRow(arrayOf(fixture.name, fixture.length()))
        }
    }
    override fun openFile(uri: Uri, mode: String): ParcelFileDescriptor {
        require(uri == Companion.uri && mode == "r")
        return ParcelFileDescriptor.open(fixture, ParcelFileDescriptor.MODE_READ_ONLY)
    }
    override fun getType(uri: Uri) = "application/octet-stream"
    override fun insert(uri: Uri, values: ContentValues?): Uri? = error("read-only")
    override fun delete(uri: Uri, selection: String?, selectionArgs: Array<out String>?): Int = error("read-only")
    override fun update(uri: Uri, values: ContentValues?, selection: String?, selectionArgs: Array<out String>?): Int = error("read-only")
}
