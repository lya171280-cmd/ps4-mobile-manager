package com.ps4mobile.manager.storage

import android.os.ParcelFileDescriptor
import androidx.room.Room
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.ps4mobile.manager.library.LibraryDatabase
import com.ps4mobile.manager.library.withOpenRoom
import kotlinx.coroutines.runBlocking
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class GrantRecoveryTest {
    private val instrumentation get() = InstrumentationRegistry.getInstrumentation()
    private fun provider(method: String) {
        val cmd = "sh -c 'content call --uri content://${GrantFixtureProvider.AUTH}/control --method $method 2>&1'"
        val output = ParcelFileDescriptor.AutoCloseInputStream(instrumentation.uiAutomation.executeShellCommand(cmd))
            .bufferedReader().use { it.readText() }
        assertTrue("Fixture method $method: $output", output.contains("ok=true"))
    }

    @Test fun persistedGrantLossMissingDocumentAndRecoveryKeepIndexAndSourceSafe() = runBlocking {
        val context = instrumentation.targetContext
        val uri = GrantFixtureProvider.uri
        val docs = Documents(context.contentResolver)
        provider("grant")
        try {
            Room.inMemoryDatabaseBuilder(context, LibraryDatabase::class.java).build().withOpenRoom { db ->
                val dao = db.packages()
                val indexed = docs.import(uri)
                dao.save(indexed)
                assertTrue(context.contentResolver.persistedUriPermissions.any { it.uri == uri && it.isReadPermission })
                assertTrue(Documents(context.contentResolver).readable(indexed.uri))
                provider("unavailable")
                try {
                    assertFalse(docs.readable(indexed.uri))
                    assertTrue(dao.contains(indexed.uri))
                } finally { provider("restore") }
                provider("revoke")
                assertFalse(docs.readable(indexed.uri))
                assertTrue(dao.contains(indexed.uri))
                provider("grant")
                dao.replace(indexed.uri, docs.import(uri))
                assertTrue(docs.readable(indexed.uri))
                assertEquals(1, dao.remove(indexed.uri))
                val original = requireNotNull(context.contentResolver.openInputStream(uri)).use { it.readBytes() }
                assertArrayEquals(GrantFixtureProvider.bytes, original)
            }
        } finally { provider("revoke") }
    }
}
