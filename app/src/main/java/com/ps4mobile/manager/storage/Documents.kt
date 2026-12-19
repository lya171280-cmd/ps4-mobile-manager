package com.ps4mobile.manager.storage

import android.content.ContentResolver
import android.content.Intent
import android.net.Uri
import android.provider.OpenableColumns
import com.ps4mobile.manager.library.PackageEntry
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.IOException

class Documents(private val resolver: ContentResolver) {
    private fun hasGrant(uri: Uri) = resolver.persistedUriPermissions.any { it.uri == uri && it.isReadPermission }
    private fun verify(uri: Uri) {
        check(hasGrant(uri))
        resolver.openFileDescriptor(uri, "r")?.use { } ?: throw IOException("No readable descriptor")
    }
    suspend fun readable(uri: String): Boolean = withContext(Dispatchers.IO) {
        try { verify(Uri.parse(uri)); true }
        catch (_: IOException) { false }
        catch (_: SecurityException) { false }
        catch (_: IllegalArgumentException) { false }
        catch (_: IllegalStateException) { false }
    }
    suspend fun import(uri: Uri): PackageEntry = withContext(Dispatchers.IO) {
        require(uri.scheme == ContentResolver.SCHEME_CONTENT)
        val entry = resolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME, OpenableColumns.SIZE), null, null, null)?.use { c ->
            check(c.moveToFirst())
            val nameIndex = c.getColumnIndex(OpenableColumns.DISPLAY_NAME)
            val name = if (nameIndex >= 0) c.getString(nameIndex) else null
            if (name.isNullOrBlank()) throw MissingDocumentName()
            require(name.endsWith(".pkg", ignoreCase = true))
            val size = c.getColumnIndex(OpenableColumns.SIZE)
            PackageEntry(uri.toString(), name, if (size >= 0 && !c.isNull(size)) c.getLong(size).takeIf { it >= 0 } else null)
        } ?: throw MissingDocumentName()
        resolver.takePersistableUriPermission(uri, Intent.FLAG_GRANT_READ_URI_PERMISSION)
        verify(uri)
        entry
    }
}
class MissingDocumentName : IOException()
