package com.lloyd.wellspring.data

import android.content.Context
import androidx.room.*
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

/**
 * Room Entity representing a row in the `topics_verses` table.
 * This table contains verse text for both WEB and ASV translations.
 */
@Entity(tableName = "topics_verses")
data class WebVerse(
    @PrimaryKey
    @ColumnInfo(name = "id") val id: Int?,
    @ColumnInfo(name = "topic") val topic: String?,
    @ColumnInfo(name = "reference") val reference: String?,
    @ColumnInfo(name = "web") val web: String?,
    @ColumnInfo(name = "asv") val asv: String?,
)

/**
 * Extension function to convert a [WebVerse] database entity into a [Verse] domain object
 * based on the requested [BibleVersion].
 */
fun WebVerse.toVerse(version: BibleVersion) = Verse(
    id = id,
    topic = topic,
    reference = reference,
    verseText = if (version == BibleVersion.ASV) asv else web
)

/**
 * Data Access Object for interacting with the `topics_verses` table.
 */
@Dao
interface WebVerseDao {
    /**
     * Returns a Flow of all [WebVerse] entities in the database.
     */
    @Query("SELECT * FROM topics_verses")
    fun getAllWebVerses(): Flow<List<WebVerse>>

    @Query("SELECT * FROM topics_verses WHERE topic = :topic COLLATE NOCASE")
    fun getWebVersesByTopic(topic: String): Flow<List<WebVerse>>

    @Query("SELECT * FROM topics_verses WHERE id IN (:ids)")
    fun getWebVersesByIdsFlow(ids: List<Int>): Flow<List<WebVerse>>

    /**
     * Returns a Flow of all verses, converted to the domain [Verse] object using the specified [version].
     */
    fun getAllVerses(version: BibleVersion): Flow<List<Verse>> {
        return getAllWebVerses().map { list -> list.map { it.toVerse(version) } }
    }

    fun getVersesByTopic(topic: String, version: BibleVersion): Flow<List<Verse>> {
        return getWebVersesByTopic(topic).map { list -> list.map { it.toVerse(version) } }
    }

    fun getVersesByIdsFlow(ids: List<Int>, version: BibleVersion): Flow<List<Verse>> {
        return getWebVersesByIdsFlow(ids).map { list -> list.map { it.toVerse(version) } }
    }

    /**
     * Fetches a specific [WebVerse] by its ID.
     */
    @Query("SELECT * FROM topics_verses WHERE id = :id")
    suspend fun getWebVerseById(id: Int): WebVerse?

    /**
     * Fetches a specific [Verse] by its ID and returns it in the requested [version].
     */
    suspend fun getVerseById(id: Int, version: BibleVersion): Verse? {
        return getWebVerseById(id)?.toVerse(version)
    }

    /**
     * Fetches a single random [WebVerse] from the entire database.
     */
    @Query("SELECT * FROM topics_verses ORDER BY RANDOM() LIMIT 1")
    suspend fun getRandomWebVerse(): WebVerse?

    /**
     * Fetches a single random [WebVerse] for a specific topic.
     */
    @Query("SELECT * FROM topics_verses WHERE topic = :topic COLLATE NOCASE ORDER BY RANDOM() LIMIT 1")
    suspend fun getRandomWebVerseByTopic(topic: String): WebVerse?

    /**
     * Fetches multiple [WebVerse] entities by their IDs.
     */
    @Query("SELECT * FROM topics_verses WHERE id IN (:ids)")
    suspend fun getWebVersesByIds(ids: List<Int>): List<WebVerse>

    /**
     * Returns a list of all unique topics available in the database.
     */
    @Query("SELECT DISTINCT topic FROM topics_verses ORDER BY topic ASC")
    suspend fun getAllTopics(): List<String>
}

/**
 * Room Database class for accessing the pre-populated WEB/ASV Bible verse database.
 * This database is packaged in the assets folder and contains topical verse mappings.
 */
@Database(entities = [WebVerse::class], version = 7, exportSchema = false)
abstract class WebAsvDatabase : RoomDatabase() {
    abstract fun webVerseDao(): WebVerseDao

    companion object {
        @Volatile
        private var INSTANCE: WebAsvDatabase? = null

        /**
         * Gets the singleton instance of [WebAsvDatabase].
         * Initializes it from the asset file "topics_web_asv.db".
         */
        fun getDatabase(context: Context): WebAsvDatabase {
            // Using Double-Check Locking to ensure thread-safety during singleton initialization.
            return INSTANCE ?: synchronized(this) {
                val instance = Room.databaseBuilder(
                    context.applicationContext,
                    WebAsvDatabase::class.java,
                    "topics_web_asv.db"
                )
                    // Loads the initial database state from the assets/ folder.
                    .createFromAsset("topics_web_asv.db")
                    // Destructive migration is used because the source of truth is the asset file.
                    .fallbackToDestructiveMigration()
                    .build()
                INSTANCE = instance
                instance
            }
        }
    }
}
