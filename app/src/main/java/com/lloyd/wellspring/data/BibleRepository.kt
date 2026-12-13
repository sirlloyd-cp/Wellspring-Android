package com.lloyd.wellspring.data

import android.content.Context
import androidx.core.content.edit
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.*
import java.util.concurrent.ConcurrentHashMap

/**
 * Repository class that abstracts the access to Bible verse data and manages the user's
 * preferred Bible translation.
 *
 * @param context Application context used for SharedPreferences and database access.
 */
class BibleRepository(private val context: Context) {
    private val prefs = context.getSharedPreferences("bible_prefs", Context.MODE_PRIVATE)
    val statsManager = StatsManager(context)
    private val apiBibleClient = ApiBibleClient(statsManager)
    private val cacheDao = CacheDatabase.getDatabase(context).cacheDao()
    
    // In-memory cache for verse translations to prevent flickering during scroll
    private val translationMemoryCache = ConcurrentHashMap<Pair<String, Int>, String>()
    
    private val _currentVersion = MutableStateFlow(getSelectedTranslation())
    
    /**
     * A [StateFlow] emitting the currently selected [BibleTranslation].
     */
    val currentVersion: StateFlow<BibleTranslation> = _currentVersion.asStateFlow()

    private val _connectivityError = MutableSharedFlow<Unit>()
    val connectivityError = _connectivityError.asSharedFlow()

    private val _cachedApiBibles = MutableStateFlow<List<ApiBible>>(emptyList())
    val cachedApiBibles: StateFlow<List<ApiBible>> = _cachedApiBibles.asStateFlow()

    /**
     * Retrieves the saved Bible translation from [android.content.SharedPreferences], defaulting to [BibleVersion.WEB].
     */
    private fun getSelectedTranslation(): BibleTranslation {
        val apiBibleId = prefs.getString("selected_api_bible_id", null)
        if (!apiBibleId.isNullOrBlank()) {
            return BibleTranslation(
                localVersion = null,
                apiBibleId = apiBibleId,
                displayName = prefs.getString("selected_api_bible_name", null) ?: "api.bible",
                abbreviation = prefs.getString("selected_api_bible_abbreviation", null) ?: "API"
            )
        }

        val name = prefs.getString("selected_version", BibleVersion.WEB.name)
        val version = try {
            BibleVersion.valueOf(name ?: BibleVersion.WEB.name)
        } catch (_: Exception) {
            BibleVersion.WEB
        }
        return if (version == BibleVersion.ASV) BibleTranslation.ASV else BibleTranslation.WEB
    }

    /**
     * Updates the user's preferred Bible translation and saves it to [android.content.SharedPreferences].
     */
    fun setVersion(version: BibleVersion) {
        val translation = if (version == BibleVersion.ASV) BibleTranslation.ASV else BibleTranslation.WEB
        prefs.edit {
            putString("selected_version", version.name)
            remove("selected_api_bible_id")
            remove("selected_api_bible_name")
            remove("selected_api_bible_abbreviation")
        }
        _currentVersion.value = translation
    }

    fun setApiBible(apiBible: ApiBible) {
        val translation = BibleTranslation(
            localVersion = null,
            apiBibleId = apiBible.id,
            displayName = apiBible.name,
            abbreviation = apiBible.abbreviation.ifBlank { "API" }
        )
        prefs.edit {
            putString("selected_api_bible_id", apiBible.id)
            putString("selected_api_bible_name", apiBible.name)
            putString("selected_api_bible_abbreviation", translation.abbreviation)
        }
        _currentVersion.value = translation
    }

    suspend fun getApiBibles(): List<ApiBible> {
        if (_cachedApiBibles.value.isNotEmpty()) return _cachedApiBibles.value

        val cached = cacheDao.getAllBibles()
        if (cached.isNotEmpty()) {
            val mapped = cached.map {
                ApiBible(it.id, it.name, it.abbreviation, it.language)
            }
            _cachedApiBibles.value = mapped
            return mapped
        }

        val remote = apiBibleClient.getBibles()
        if (remote.isNotEmpty()) {
            _cachedApiBibles.value = remote
            cacheDao.insertBibles(remote.map {
                ApiBibleCache(it.id, it.name, it.abbreviation, it.language)
            })
        }
        return remote
    }

    suspend fun refreshApiBibles(): List<ApiBible> {
        val remote = apiBibleClient.getBibles()
        if (remote.isNotEmpty()) {
            cacheDao.clearBibles()
            cacheDao.insertBibles(remote.map {
                ApiBibleCache(it.id, it.name, it.abbreviation, it.language)
            })
            _cachedApiBibles.value = remote
        }
        return remote
    }


    /**
     * A [Flow] of all verses in the database, automatically refreshed when the [currentVersion] changes.
     */
    @OptIn(ExperimentalCoroutinesApi::class)
    val allVerses: Flow<List<Verse>> = _currentVersion.flatMapLatest { translation ->
        val version = translation.localVersion ?: BibleVersion.WEB
        WebAsvDatabase.getDatabase(context).webVerseDao().getAllVerses(version)
    }

    @OptIn(ExperimentalCoroutinesApi::class)
    fun getVersesByTopic(topic: String): Flow<List<Verse>> = _currentVersion.flatMapLatest { translation ->
        val version = translation.localVersion ?: BibleVersion.WEB
        WebAsvDatabase.getDatabase(context).webVerseDao().getVersesByTopic(topic, version)
    }

    @OptIn(ExperimentalCoroutinesApi::class)
    fun getVersesByIdsFlow(ids: List<Int>): Flow<List<Verse>> = _currentVersion.flatMapLatest { translation ->
        val version = translation.localVersion ?: BibleVersion.WEB
        WebAsvDatabase.getDatabase(context).webVerseDao().getVersesByIdsFlow(ids, version)
    }

    /**
     * Fetches a single random verse from the database using the currently selected version.
     */
    suspend fun getRandomVerse(): Verse? {
        return WebAsvDatabase.getDatabase(context).webVerseDao().getRandomWebVerse()
            ?.toVerseForCurrentTranslation()
    }

    /**
     * Fetches a single random verse for a specific topic using the currently selected version.
     */
    suspend fun getRandomVerseByTopic(topic: String): Verse? {
        return WebAsvDatabase.getDatabase(context).webVerseDao().getRandomWebVerseByTopic(topic)
            ?.toVerseForCurrentTranslation()
    }

    /**
     * Fetches a list of verses by their IDs using the currently selected version.
     */
    suspend fun getVersesByIds(ids: List<Int>): List<Verse> {
        return WebAsvDatabase.getDatabase(context).webVerseDao().getWebVersesByIds(ids)
            .map { it.toVerseForCurrentTranslation() }
    }

    internal fun chapterSelection(reference: String) = apiBibleClient.chapterSelection(reference)

    internal suspend fun getChapter(translation: BibleTranslation, bookId: String, chapter: Int) =
        apiBibleClient.getChapter(translation, bookId, chapter)

    suspend fun translateVerseIfNeeded(verse: Verse): Verse {
        val translation = _currentVersion.value
        val bibleId = translation.apiBibleId ?: return verse
        val verseId = verse.id ?: return verse
        val reference = verse.reference ?: return verse

        // 1. Check memory cache (fastest)
        translationMemoryCache[bibleId to verseId]?.let {
            statsManager.incrementVersesRead()
            return verse.copy(verseText = it)
        }

        // 2. Check DB cache
        val cachedText = cacheDao.getVerseText(bibleId, verseId)
        if (!cachedText.isNullOrBlank()) {
            translationMemoryCache[bibleId to verseId] = cachedText
            statsManager.incrementVersesRead()
            return verse.copy(verseText = cachedText)
        }

        // Migration from old SharedPreferences cache if exists
        val oldCacheKey = "api_verse_${bibleId}_$verseId"
        val oldCachedText = prefs.getString(oldCacheKey, null)
        if (!oldCachedText.isNullOrBlank()) {
            cacheDao.insertVerse(ApiVerseCache(bibleId, verseId, oldCachedText))
            prefs.edit { remove(oldCacheKey) }
            translationMemoryCache[bibleId to verseId] = oldCachedText
            statsManager.incrementVersesRead()
            return verse.copy(verseText = oldCachedText)
        }

        val text = try {
            apiBibleClient.getVerseText(bibleId, reference)
        } catch (e: Exception) {
            _connectivityError.emit(Unit)
            null
        } ?: return verse
        
        cacheDao.insertVerse(ApiVerseCache(bibleId, verseId, text))
        translationMemoryCache[bibleId to verseId] = text
        statsManager.incrementVersesRead()
        return verse.copy(verseText = text)
    }

    /**
     * Synchronously checks if a translation is available in the memory cache.
     */
    fun getTranslationFromMemory(bibleId: String, verseId: Int): String? {
        return translationMemoryCache[bibleId to verseId]
    }

    private suspend fun WebVerse.toVerseForCurrentTranslation(): Verse {
        val translation = _currentVersion.value
        val localVerse = toVerse(translation.localVersion ?: BibleVersion.WEB)
        return translateVerseIfNeeded(localVerse)
    }

    /**
     * Fetches a list of all unique topics in the database.
     */
    suspend fun getAllTopics(): List<String> {
        return WebAsvDatabase.getDatabase(context).webVerseDao().getAllTopics()
    }
}
