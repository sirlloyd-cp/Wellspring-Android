package com.lloyd.wellspring.data

import android.content.Context
import androidx.room.*
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase
import kotlinx.coroutines.flow.Flow

/**
 * Room Entity representing a bookmarked verse.
 *
 * @property verseId The ID of the verse being bookmarked.
 */
@Entity(tableName = "bookmarks")
data class Bookmark(
    @PrimaryKey @ColumnInfo(name = "verse_id") val verseId: Int
)

/**
 * Data Access Object for managing verse bookmarks.
 */
@Dao
interface BookmarkDao {
    /**
     * Adds a new bookmark to the database.
     */
    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertBookmark(bookmark: Bookmark)

    /**
     * Removes a bookmark from the database.
     */
    @Delete
    suspend fun deleteBookmark(bookmark: Bookmark)

    /**
     * Returns a Flow of all verse IDs that have been bookmarked.
     */
    @Query("SELECT verse_id FROM bookmarks")
    fun getBookmarkedVerseIds(): Flow<List<Int>>

    @Query("SELECT EXISTS(SELECT 1 FROM bookmarks WHERE verse_id = :verseId)")
    suspend fun contains(verseId: Int): Boolean

    @Query("DELETE FROM bookmarks")
    suspend fun clear()
}

/**
 * Room Database class for storing user bookmarks.
 */
@Database(entities = [Bookmark::class, SyncedBookmark::class], version = 3, exportSchema = false)
abstract class BookmarkDatabase : RoomDatabase() {
    abstract fun bookmarkDao(): BookmarkDao
    internal abstract fun syncDao(): BookmarkSyncDao

    companion object {
        private fun addSyncTable(fromVersion: Int) = object : Migration(fromVersion, 3) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS synced_bookmarks (
                        account_id TEXT NOT NULL,
                        verse_id INTEGER NOT NULL,
                        saved INTEGER NOT NULL,
                        edited_at INTEGER NOT NULL,
                        edit_id TEXT NOT NULL,
                        pending INTEGER NOT NULL,
                        import_only INTEGER NOT NULL,
                        PRIMARY KEY (account_id, verse_id)
                    )
                    """.trimIndent()
                )
            }
        }

        @Volatile
        private var INSTANCE: BookmarkDatabase? = null

        /**
         * Gets the singleton instance of [BookmarkDatabase].
         */
        fun getDatabase(context: Context): BookmarkDatabase {
            return INSTANCE ?: synchronized(this) {
                INSTANCE ?: buildDatabase(context).also { INSTANCE = it }
            }
        }

        private fun buildDatabase(context: Context): BookmarkDatabase =
            Room.databaseBuilder(context.applicationContext, BookmarkDatabase::class.java, "bookmarks.db")
                .addMigrations(addSyncTable(1), addSyncTable(2))
                .build()
    }
}
