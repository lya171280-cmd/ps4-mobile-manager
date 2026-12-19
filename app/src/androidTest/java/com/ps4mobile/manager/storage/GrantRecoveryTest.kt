package com.ps4mobile.manager.storage

import android.net.Uri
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
        val uri = Uri.parse("content://${GrantFixtureProvider.AUTH}/control")
        val reply = instrumentation.targetContext.contentResolver.call(uri, method, null, null)
        assertTrue("Fixture method $method: $reply", reply?.getBoolean("ok") == true)
    }

    @Test fun persistedGrantLossMissingDocumentAndRecoveryKeepIndexAndSourceSafe() = runBlocking {
        val context = instrumentation.targetContext
        val uri = GrantFixtureProvider.ORIGINAL
        val recoveredUri = GrantFixtureProvider.RECOVERED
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
                assertFalse(context.contentResolver.persistedUriPermissions.any { it.uri == uri })
                assertThrows(SecurityException::class.java) { context.contentResolver.openInputStream(uri)?.close() }
                provider("reauthorize")
                val recovered = docs.import(recoveredUri)
                dao.replace(indexed.uri, recovered)
                assertFalse(dao.contains(indexed.uri))
                assertTrue(dao.contains(recovered.uri))
                assertTrue(docs.readable(recovered.uri))
                assertEquals(1, dao.remove(recovered.uri))
                val original = requireNotNull(context.contentResolver.openInputStream(recoveredUri)).use { it.readBytes() }
                assertArrayEquals(GrantFixtureProvider.BYTES, original)
            }
        } finally { provider("revoke") }
    }
}
