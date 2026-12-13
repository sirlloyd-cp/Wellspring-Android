package com.lloyd.wellspring.data

import android.content.Context
import androidx.room.*

/**
 * Room Entity representing a cached API Bible translation.
 */
@Entity(tableName = "api_bible_cache")
data class ApiBibleCache(
    @PrimaryKey val id: String,
    val name: String,
    val abbreviation: String,
    val language: String
)

/**
 * Room Entity representing a cached translated verse text.
 */
@Entity(tableName = "api_verse_cache", primaryKeys = ["bibleId", "verseId"])
data class ApiVerseCache(
    val bibleId: String,
    val verseId: Int,
    val text: String
)

/**
 * Data Access Object for managing the API cache.
 */
@Dao
interface CacheDao {
    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertBibles(bibles: List<ApiBibleCache>)

    @Query("SELECT * FROM api_bible_cache")
    suspend fun getAllBibles(): List<ApiBibleCache>

    @Query("DELETE FROM api_bible_cache")
    suspend fun clearBibles()

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertVerse(verse: ApiVerseCache)

    @Query("SELECT text FROM api_verse_cache WHERE bibleId = :bibleId AND verseId = :verseId")
    suspend fun getVerseText(bibleId: String, verseId: Int): String?

    @Query("DELETE FROM api_verse_cache")
    suspend fun clearVerses()
}

/**
 * Room Database class for persistent caching of API data.
 */
@Database(entities = [ApiBibleCache::class, ApiVerseCache::class], version = 1, exportSchema = false)
abstract class CacheDatabase : RoomDatabase() {
    abstract fun cacheDao(): CacheDao

    companion object {
        @Volatile
        private var INSTANCE: CacheDatabase? = null

        fun getDatabase(context: Context): CacheDatabase {
            return INSTANCE ?: synchronized(this) {
                val instance = Room.databaseBuilder(
                    context.applicationContext,
                    CacheDatabase::class.java,
                    "cache.db"
                ).build()
                INSTANCE = instance
                instance
            }
        }
    }
}
