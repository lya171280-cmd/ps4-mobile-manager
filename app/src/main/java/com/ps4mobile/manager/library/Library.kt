package com.ps4mobile.manager.library

import androidx.room.*
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase
import kotlinx.coroutines.flow.Flow

@Entity(tableName = "packages")
data class PackageEntry(@PrimaryKey val uri: String, val name: String, val size: Long?)

@Entity(tableName = "devices")
data class DeviceProfile(@PrimaryKey(autoGenerate = true) val id: Long = 0, val name: String, val host: String, val port: Int)

@Dao
interface PackageLibrary {
    @Query("SELECT * FROM packages WHERE instr(lower(name), lower(:term)) > 0 ORDER BY CASE WHEN :bySize THEN size IS NULL END, CASE WHEN :bySize THEN size END DESC, name COLLATE NOCASE, uri LIMIT :limit OFFSET :offset")
    fun observe(term: String, bySize: Boolean, limit: Int, offset: Long): Flow<List<PackageEntry>>
    @Upsert suspend fun save(entry: PackageEntry)
    @Query("DELETE FROM packages WHERE uri = :uri") suspend fun remove(uri: String): Int
    @Query("SELECT EXISTS(SELECT 1 FROM packages WHERE uri = :uri)") suspend fun contains(uri: String): Boolean
    @Transaction suspend fun replace(old: String, entry: PackageEntry) {
        check(contains(old))
        require(old == entry.uri || !contains(entry.uri))
        save(entry)
        if (old != entry.uri) remove(old)
    }
}

@Dao
interface DevicesDao {
    @Query("SELECT * FROM devices ORDER BY name COLLATE NOCASE, id") fun observe(): Flow<List<DeviceProfile>>
    @Upsert suspend fun save(device: DeviceProfile)
    @Delete suspend fun remove(device: DeviceProfile)
}

@Database(entities = [PackageEntry::class, DeviceProfile::class], version = 2, exportSchema = true)
abstract class LibraryDatabase : RoomDatabase() {
    abstract fun packages(): PackageLibrary
    abstract fun devices(): DevicesDao
    companion object {
        val MIGRATION_1_2 = object : Migration(1, 2) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("CREATE TABLE IF NOT EXISTS `devices` (`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, `name` TEXT NOT NULL, `host` TEXT NOT NULL, `port` INTEGER NOT NULL)")
            }
        }
    }
}
