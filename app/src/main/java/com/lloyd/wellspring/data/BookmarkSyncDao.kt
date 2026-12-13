package com.lloyd.wellspring.data

import androidx.room.ColumnInfo
import androidx.room.Dao
import androidx.room.Entity
import androidx.room.Query
import androidx.room.Upsert
import kotlinx.coroutines.flow.Flow

@Entity(tableName = "synced_bookmarks", primaryKeys = ["account_id", "verse_id"])
internal data class SyncedBookmark(
    @ColumnInfo(name = "account_id") val accountId: String,
    @ColumnInfo(name = "verse_id") val verseId: Int,
    val saved: Boolean,
    @ColumnInfo(name = "edited_at") val editedAt: Long,
    @ColumnInfo(name = "edit_id") val editId: String,
    val pending: Boolean = false,
    @ColumnInfo(name = "import_only") val importOnly: Boolean = false
) {
    fun isNewerThan(other: SyncedBookmark): Boolean =
        editedAt > other.editedAt || (editedAt == other.editedAt && editId > other.editId)

    fun cloudWinner(remote: SyncedBookmark?): SyncedBookmark =
        if (remote != null && (importOnly || !isNewerThan(remote))) {
            remote
        } else {
            copy(pending = false, importOnly = false)
        }
}

@Dao
internal interface BookmarkSyncDao {
    @Query("SELECT verse_id FROM synced_bookmarks WHERE account_id = :accountId AND saved = 1")
    fun observeSavedIds(accountId: String): Flow<List<Int>>

    @Query("SELECT * FROM synced_bookmarks WHERE account_id = :accountId AND pending = 1 ORDER BY edited_at, edit_id LIMIT 1")
    fun observePending(accountId: String): Flow<List<SyncedBookmark>>

    @Query("SELECT * FROM synced_bookmarks WHERE account_id = :accountId")
    suspend fun getAll(accountId: String): List<SyncedBookmark>

    @Query("SELECT * FROM synced_bookmarks WHERE account_id = :accountId AND verse_id = :verseId")
    suspend fun get(accountId: String, verseId: Int): SyncedBookmark?

    @Query("DELETE FROM synced_bookmarks WHERE account_id = :accountId")
    suspend fun clear(accountId: String)

    @Upsert
    suspend fun save(bookmark: SyncedBookmark)

    @Upsert
    suspend fun save(bookmarks: List<SyncedBookmark>)
}
