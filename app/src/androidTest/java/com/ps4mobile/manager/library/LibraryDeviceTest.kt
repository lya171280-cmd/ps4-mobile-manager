package com.ps4mobile.manager.library

import androidx.room.Room
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.ps4mobile.manager.storage.Documents
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import java.io.File

@RunWith(AndroidJUnit4::class)
class LibraryDeviceTest {
    private val context get() = InstrumentationRegistry.getInstrumentation().targetContext

    @Test fun duplicateImportAndIndexRemovalLeaveOriginalUntouched() = runBlocking {
        val original = File.createTempFile("source", ".pkg", context.cacheDir)
        val bytes = byteArrayOf(3, 7, 12)
        original.writeBytes(bytes)
        try {
            Room.inMemoryDatabaseBuilder(context, LibraryDatabase::class.java).build().withOpenRoom { db ->
                val dao = db.packages()
                val entry = PackageEntry(original.toURI().toString(), original.name, bytes.size.toLong())
                dao.save(entry)
                dao.save(entry)
                assertEquals(listOf(entry), dao.observe("", false, 51, 0).first())
                assertEquals(1, dao.remove(entry.uri))
                assertTrue(dao.observe("", false, 51, 0).first().isEmpty())
                assertArrayEquals(bytes, original.readBytes())
            }
        } finally { original.delete() }
    }

    @Test fun missingGrantAndConflictingReplacementDoNotDropOldEntry() = runBlocking {
        Room.inMemoryDatabaseBuilder(context, LibraryDatabase::class.java).build().withOpenRoom { db ->
            val dao = db.packages()
            val old = PackageEntry("content://example.invalid/old", "old.pkg", null)
            val duplicate = PackageEntry("content://example.invalid/duplicate", "duplicate.pkg", null)
            dao.save(old)
            dao.save(duplicate)
            assertFalse(Documents(context.contentResolver).readable(old.uri))
            assertTrue(runCatching { dao.replace(old.uri, duplicate) }.isFailure)
            assertTrue(dao.contains(old.uri))
            val replacement = old.copy(uri = "content://example.invalid/replacement")
            dao.replace(old.uri, replacement)
            assertFalse(dao.contains(old.uri))
            assertTrue(dao.contains(replacement.uri))
        }
    }
}
