package com.ps4mobile.manager.library

import androidx.room.Room
import com.ps4mobile.manager.storage.Documents
import com.ps4mobile.manager.storage.GrantFixtureProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withContext
import org.junit.Assert.*
import org.junit.Assume.assumeTrue
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class UpgradeDeviceTest {
    @Test fun upgradedInstallationPreservesV1RowsAndMigratesSchema() = runBlocking {
        assumeTrue(InstrumentationRegistry.getArguments().getString("upgradeFixture") == "true")
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val uri = GrantFixtureProvider.UPGRADE
        assertTrue(context.contentResolver.persistedUriPermissions.any { it.uri == uri && it.isReadPermission })
        assertTrue(Documents(context.contentResolver).readable(uri.toString()))
        assertArrayEquals(GrantFixtureProvider.BYTES,
            requireNotNull(context.contentResolver.openInputStream(uri)).use { it.readBytes() })
        Room.databaseBuilder(context, LibraryDatabase::class.java, "library.db")
            .addMigrations(LibraryDatabase.MIGRATION_1_2).build().withOpenRoom { db ->
                assertEquals(listOf(PackageEntry(GrantFixtureProvider.UPGRADE.toString(), "test.pkg", GrantFixtureProvider.BYTES.size.toLong())),
                    db.packages().observe("", false, 51, 0).first())
                assertTrue(db.devices().observe().first().isEmpty()) // v1 had no device profiles.
                withContext(Dispatchers.IO) {
                    val sqlite = db.openHelper.writableDatabase
                    sqlite.query("PRAGMA integrity_check").use { assertTrue(it.moveToFirst()); assertEquals("ok", it.getString(0)) }
                    sqlite.query("PRAGMA user_version").use { assertTrue(it.moveToFirst()); assertEquals(2, it.getInt(0)) }
                }
                db.devices().save(DeviceProfile(name = "Fixture", host = "console.local", port = 12800))
            }
        Room.databaseBuilder(context, LibraryDatabase::class.java, "library.db")
            .addMigrations(LibraryDatabase.MIGRATION_1_2).build().withOpenRoom { reopened ->
                assertEquals("Fixture", reopened.devices().observe().first().single().name)
                assertEquals("test.pkg", reopened.packages().observe("", false, 51, 0).first().single().name)
            }
    }
}
