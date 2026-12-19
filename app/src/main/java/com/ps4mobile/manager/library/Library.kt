package com.ps4mobile.manager.library

import androidx.room.*
import kotlinx.coroutines.flow.Flow

@Entity(tableName = "packages")
data class PackageEntry(@PrimaryKey val uri: String, val name: String, val size: Long?)

@Dao
interface PackageLibrary {
    @Query("SELECT * FROM packages ORDER BY name COLLATE NOCASE, uri")
    fun observe(): Flow<List<PackageEntry>>
    @Upsert suspend fun save(entry: PackageEntry)
}

@Database(entities = [PackageEntry::class], version = 1, exportSchema = true)
abstract class LibraryDatabase : RoomDatabase() {
    abstract fun packages(): PackageLibrary
}
