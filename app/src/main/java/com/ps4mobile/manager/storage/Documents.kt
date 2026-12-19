package com.ps4mobile.manager.storage

import android.content.ContentResolver
import android.content.Intent
import android.net.Uri
import android.provider.OpenableColumns
import com.ps4mobile.manager.library.PackageEntry
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

class Documents(private val resolver: ContentResolver) {
    suspend fun import(uri: Uri): PackageEntry = withContext(Dispatchers.IO) {
        require(uri.scheme == ContentResolver.SCHEME_CONTENT)
        val entry = resolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME, OpenableColumns.SIZE), null, null, null)?.use { c ->
            check(c.moveToFirst())
            val name = c.getString(c.getColumnIndexOrThrow(OpenableColumns.DISPLAY_NAME))
            require(name.endsWith(".pkg", ignoreCase = true))
            val size = c.getColumnIndex(OpenableColumns.SIZE)
            PackageEntry(uri.toString(), name, if (size >= 0 && !c.isNull(size)) c.getLong(size) else null)
        } ?: error("Document metadata unavailable")
        resolver.takePersistableUriPermission(uri, Intent.FLAG_GRANT_READ_URI_PERMISSION)
        entry
    }
}
