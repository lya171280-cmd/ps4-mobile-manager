package com.ps4mobile.manager.library

import android.net.Uri
import androidx.room.Room
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.ps4mobile.manager.storage.Documents
import com.ps4mobile.manager.storage.GrantFixtureProvider
import kotlinx.coroutines.runBlocking
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith

/** Executed explicitly on the Phase 1 baseline APK, before the candidate is installed. */
@RunWith(AndroidJUnit4::class)
class UpgradeGrantSeedTest {
    @Test fun importsFixtureWithRealPersistableGrantBeforeUpdate() = runBlocking {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val resolver = context.contentResolver
        val control = Uri.parse("content://${GrantFixtureProvider.AUTH}/control")
        val uri = GrantFixtureProvider.UPGRADE
        assertTrue(resolver.call(control, "grant-upgrade", null, null)?.getBoolean("ok") == true)
        val entry = Documents(resolver).import(uri) // Phase 1 implementation on the baseline.
        assertTrue(resolver.persistedUriPermissions.any { it.uri == uri && it.isReadPermission })
        Room.databaseBuilder(context, LibraryDatabase::class.java, "library.db").build().withOpenRoom { db ->
            db.packages().save(entry)
        }
        assertArrayEquals(GrantFixtureProvider.BYTES, requireNotNull(resolver.openInputStream(uri)).use { it.readBytes() })
    }
}
