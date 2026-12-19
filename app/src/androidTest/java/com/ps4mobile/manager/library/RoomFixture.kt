package com.ps4mobile.manager.library

/** RoomDatabase exposes close(), but does not implement java.io.Closeable. */
internal inline fun LibraryDatabase.withOpenRoom(block: (LibraryDatabase) -> Unit) {
    try { block(this) } finally { close() }
}
