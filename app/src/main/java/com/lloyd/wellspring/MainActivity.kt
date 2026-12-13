package com.lloyd.wellspring

import android.annotation.SuppressLint
import android.app.Activity
import android.app.Application
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.ArrowForward
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.view.WindowCompat
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.NavController
import androidx.navigation.NavType
import androidx.navigation.compose.*
import androidx.navigation.navArgument
import androidx.compose.foundation.lazy.grid.*
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.graphics.graphicsLayer
import androidx.core.net.toUri
import com.lloyd.wellspring.update.UpdateManager
import com.lloyd.wellspring.util.HmsUtils
import com.lloyd.wellspring.widget.VerseWidgetProvider
import com.lloyd.wellspring.data.Verse
import com.lloyd.wellspring.data.toVerse
import com.lloyd.wellspring.data.ApiBible
import com.lloyd.wellspring.data.BookmarkSync
import com.lloyd.wellspring.data.BookmarkDatabase
import com.lloyd.wellspring.data.BibleVersion
import com.lloyd.wellspring.data.BibleTranslation
import com.lloyd.wellspring.data.AppTheme
import com.lloyd.wellspring.data.BibleRepository
import com.lloyd.wellspring.data.UserPreferencesRepository
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.FlowPreview
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.*
import kotlinx.coroutines.launch
import kotlin.random.Random

// The app version whose changes are highlighted on the "What's New" screen. Bumping this
// causes the screen to be shown once on the next launch.
const val WHATS_NEW_VERSION = "2.4.0"

// MARK: - Theme Setup
private val DarkColorScheme = darkColorScheme(
    primary = Color(0xFF90CAF9),
    background = Color(0xFF121212),
    surface = Color(0xFF1E1E1E),
    onPrimary = Color.Black,
    onBackground = Color.White,
    onSurface = Color.White,
)

private val LightColorScheme = lightColorScheme(
    primary = Color(0xFF2196F3),
    background = Color(0xFFF2F2F7),
    surface = Color.White,
    onPrimary = Color.White,
    onBackground = Color.Black,
    onSurface = Color.Black
)

val OpenDyslexicFontFamily = FontFamily(
    Font(R.font.open_dyslexic_regular),
    Font(R.font.open_dyslexic_bold, FontWeight.Bold),
    Font(R.font.open_dyslexic_italic, style = FontStyle.Italic),
    Font(R.font.open_dyslexic_bold_italic, FontWeight.Bold, style = FontStyle.Italic)
)

val LocalVerseFontFamily = compositionLocalOf<FontFamily> { FontFamily.Serif }
val LocalVerseFontScale = compositionLocalOf { 1.0f }

@Composable
fun WellspringTheme(
    appTheme: AppTheme = AppTheme.SYSTEM,
    useOpenDyslexic: Boolean = false,
    content: @Composable () -> Unit
) {
    val darkTheme = when (appTheme) {
        AppTheme.LIGHT -> false
        AppTheme.DARK -> true
        AppTheme.SYSTEM -> isSystemInDarkTheme()
    }
    val colorScheme = if (darkTheme) DarkColorScheme else LightColorScheme
    val view = LocalView.current

    if (!view.isInEditMode) {
        SideEffect {
            val window = (view.context as Activity).window
            WindowCompat.getInsetsController(window, view).isAppearanceLightStatusBars = !darkTheme
        }
    }

    val verseFont = if (useOpenDyslexic) OpenDyslexicFontFamily else FontFamily.Serif
    val fontScale = if (useOpenDyslexic) 0.9f else 1.0f

    val typography = if (useOpenDyslexic) {
        val defaultTypography = Typography()
        // OpenDyslexic often appears larger than standard fonts at the same sp size.
        // We apply a slight scale down to keep the visual size consistent.
        Typography(
            displayLarge = defaultTypography.displayLarge.copy(fontFamily = OpenDyslexicFontFamily, fontSize = defaultTypography.displayLarge.fontSize * fontScale),
            displayMedium = defaultTypography.displayMedium.copy(fontFamily = OpenDyslexicFontFamily, fontSize = defaultTypography.displayMedium.fontSize * fontScale),
            displaySmall = defaultTypography.displaySmall.copy(fontFamily = OpenDyslexicFontFamily, fontSize = defaultTypography.displaySmall.fontSize * fontScale),
            headlineLarge = defaultTypography.headlineLarge.copy(fontFamily = OpenDyslexicFontFamily, fontSize = defaultTypography.headlineLarge.fontSize * fontScale),
            headlineMedium = defaultTypography.headlineMedium.copy(fontFamily = OpenDyslexicFontFamily, fontSize = defaultTypography.headlineMedium.fontSize * fontScale),
            headlineSmall = defaultTypography.headlineSmall.copy(fontFamily = OpenDyslexicFontFamily, fontSize = defaultTypography.headlineSmall.fontSize * fontScale),
            titleLarge = defaultTypography.titleLarge.copy(fontFamily = OpenDyslexicFontFamily, fontSize = defaultTypography.titleLarge.fontSize * fontScale),
            titleMedium = defaultTypography.titleMedium.copy(fontFamily = OpenDyslexicFontFamily, fontSize = defaultTypography.titleMedium.fontSize * fontScale),
            titleSmall = defaultTypography.titleSmall.copy(fontFamily = OpenDyslexicFontFamily, fontSize = defaultTypography.titleSmall.fontSize * fontScale),
            bodyLarge = defaultTypography.bodyLarge.copy(fontFamily = OpenDyslexicFontFamily, fontSize = defaultTypography.bodyLarge.fontSize * fontScale),
            bodyMedium = defaultTypography.bodyMedium.copy(fontFamily = OpenDyslexicFontFamily, fontSize = defaultTypography.bodyMedium.fontSize * fontScale),
            bodySmall = defaultTypography.bodySmall.copy(fontFamily = OpenDyslexicFontFamily, fontSize = defaultTypography.bodySmall.fontSize * fontScale),
            labelLarge = defaultTypography.labelLarge.copy(fontFamily = OpenDyslexicFontFamily, fontSize = defaultTypography.labelLarge.fontSize * fontScale),
            labelMedium = defaultTypography.labelMedium.copy(fontFamily = OpenDyslexicFontFamily, fontSize = defaultTypography.labelMedium.fontSize * fontScale),
            labelSmall = defaultTypography.labelSmall.copy(fontFamily = OpenDyslexicFontFamily, fontSize = defaultTypography.labelSmall.fontSize * fontScale),
        )
    } else {
        Typography()
    }

    CompositionLocalProvider(
        LocalVerseFontFamily provides verseFont,
        LocalVerseFontScale provides fontScale
    ) {
        MaterialTheme(
            colorScheme = colorScheme,
            typography = typography,
            content = content
        )
    }
}

// MARK: - ViewModels
/**
 * ViewModel responsible for managing verse search, topic filtering, and bookmarking logic.
 *
 * It uses [BibleRepository] for verse data and [BookmarkDatabase] for managing bookmarks.
 * Search results are calculated using a relevance score based on several factors, including fuzzy matching.
 */
@OptIn(FlowPreview::class)
class VerseSearchViewModel(application: Application) : AndroidViewModel(application) {
    private val bibleRepository = BibleRepository(application)
    internal val bookmarkSync = BookmarkSync(application, viewModelScope)
    private val userPreferencesRepository = UserPreferencesRepository(application)

    val currentVersion = bibleRepository.currentVersion
    val connectivityError = bibleRepository.connectivityError

    val popularApiBibles = bibleRepository.cachedApiBibles.map { bibles ->
        val targets = listOf("NKJV", "AMP", "engKJV", "NIV11")
        targets.mapNotNull { target ->
            bibles.find { it.abbreviation.equals(target, ignoreCase = true) }
        }
    }.stateIn(viewModelScope, SharingStarted.Lazily, emptyList())

    private val _showOfflineDialog = MutableStateFlow(false)
    val showOfflineDialog = _showOfflineDialog.asStateFlow()

    init {
        viewModelScope.launch {
            connectivityError.collect {
                _showOfflineDialog.value = true
            }
        }
    }

    fun dismissOfflineDialog() {
        _showOfflineDialog.value = false
        setBibleVersion(BibleVersion.WEB)
    }

    val isShuffled = userPreferencesRepository.isShuffled
    val shuffleSeed = userPreferencesRepository.shuffleSeed
    val appTheme = userPreferencesRepository.appTheme
    val useOpenDyslexic = userPreferencesRepository.useOpenDyslexic
    val whatsNewVersionSeen = userPreferencesRepository.whatsNewVersionSeen
    val hasSeenVerseGestureTip = userPreferencesRepository.hasSeenVerseGestureTip

    /**
     * Marks the current [WHATS_NEW_VERSION] as seen so the "What's New" screen is not shown
     * again automatically until the next version bump.
     */
    fun markWhatsNewSeen() {
        userPreferencesRepository.setWhatsNewVersionSeen(WHATS_NEW_VERSION)
    }

    fun markVerseGestureTipSeen() {
        userPreferencesRepository.markVerseGestureTipSeen()
    }

    fun setShuffled(shuffled: Boolean) {
        userPreferencesRepository.setShuffled(shuffled = shuffled)
    }

    fun refreshShuffle() {
        userPreferencesRepository.setShuffleSeed(System.currentTimeMillis())
        userPreferencesRepository.setShuffled(true)
    }

    fun setBibleVersion(version: BibleVersion) {
        bibleRepository.setVersion(version)
    }

    private val _apiBibleSearchQuery = MutableStateFlow("")
    val apiBibleSearchQuery = _apiBibleSearchQuery.asStateFlow()

    @OptIn(ExperimentalCoroutinesApi::class)
    val apiBibleResults = combine(
        bibleRepository.cachedApiBibles,
        _apiBibleSearchQuery
    ) { bibles, query ->
        bibles to query
    }.flatMapLatest { (bibles, query) ->
        flow {
            _apiBibleSearchError.value = null
            var currentBibles = bibles
            if (currentBibles.isEmpty()) {
                _isSearchingApiBibles.value = true
                try {
                    val result = runCatching { bibleRepository.getApiBibles() }
                    
                    if (result.exceptionOrNull() is CancellationException) {
                        throw result.exceptionOrNull()!!
                    }

                    currentBibles = result.getOrNull()?.sortedWith(
                        compareBy<ApiBible> { it.language }.thenBy { it.name }
                    ) ?: emptyList()
                    
                    if (result.isFailure || currentBibles.isEmpty()) {
                        _apiBibleSearchError.value =
                            "Failed to load translations. Please check your connection."
                    }
                } finally {
                    _isSearchingApiBibles.value = false
                }
            }

            val normalizedQuery = query.trim()
            val filtered = if (normalizedQuery.isEmpty()) {
                currentBibles
            } else {
                val scorer = TopicScorer(normalizedQuery)
                currentBibles.map { bible ->
                    val nameScore = scorer.score(bible.name)
                    val abbrScore = if (bible.abbreviation.contains(normalizedQuery, ignoreCase = true)) 85 else 0
                    val langScore = if (bible.language.contains(normalizedQuery, ignoreCase = true)) 70 else 0
                    val bestScore = maxOf(nameScore, maxOf(abbrScore, langScore))
                    bible to bestScore
                }.filter { it.second > 0 }
                    .sortedByDescending { it.second }
                    .map { it.first }
            }
            emit(filtered)
        }
    }.stateIn(viewModelScope, SharingStarted.Lazily, emptyList())

    private val _isSearchingApiBibles = MutableStateFlow(false)
    val isSearchingApiBibles = _isSearchingApiBibles.asStateFlow()

    private val _apiBibleSearchError = MutableStateFlow<String?>(null)
    val apiBibleSearchError = _apiBibleSearchError.asStateFlow()

    fun updateApiBibleSearchQuery(query: String) {
        _apiBibleSearchQuery.value = query
    }

    fun setApiBibleTranslation(apiBible: ApiBible) {
        bibleRepository.setApiBible(apiBible)
    }

    fun setAppTheme(theme: AppTheme) {
        userPreferencesRepository.setAppTheme(theme)
        // Trigger widget update when theme changes
        val intent = Intent(getApplication(), com.lloyd.wellspring.widget.VerseWidgetProvider::class.java).apply {
            action = com.lloyd.wellspring.widget.VerseWidgetProvider.ACTION_REFRESH
            putExtra("themeOnly", true)
        }
        getApplication<Application>().sendBroadcast(intent)
    }

    fun setUseOpenDyslexic(use: Boolean) {
        userPreferencesRepository.setUseOpenDyslexic(use)
    }

    val bookmarkedVerseIds = bookmarkSync.bookmarkedIds
        .map { it.toSet() }
        .stateIn(viewModelScope, SharingStarted.Lazily, emptySet())

    init {
        viewModelScope.launch {
            bookmarkedVerseIds.drop(1).collectLatest {
                delay(300)
                application.sendBroadcast(Intent(application, VerseWidgetProvider::class.java).apply {
                    action = VerseWidgetProvider.ACTION_REFRESH
                    putExtra("bookmarksOnly", true)
                })
            }
        }
    }

    @OptIn(ExperimentalCoroutinesApi::class)
    val bookmarkedVerses = bookmarkedVerseIds.flatMapLatest { ids ->
        if (ids.isEmpty()) flowOf(emptyList())
        else bibleRepository.getVersesByIdsFlow(ids.toList())
    }.stateIn(viewModelScope, SharingStarted.Lazily, emptyList())

    fun getVersesByTopic(topic: String) = bibleRepository.getVersesByTopic(topic)

    internal fun chapterSelection(reference: String) = bibleRepository.chapterSelection(reference)

    internal suspend fun getChapter(translation: BibleTranslation, bookId: String, chapter: Int) =
        bibleRepository.getChapter(translation, bookId, chapter)

    private val _searchText = MutableStateFlow("")
    val searchText = _searchText.asStateFlow()

    private val _isSearching = MutableStateFlow(false)
    val isSearching = _isSearching.asStateFlow()

    private val _searchProgress = MutableStateFlow(0f)
    val searchProgress = _searchProgress.asStateFlow()

    // Debounce typing so we don't rescore every topic on each keystroke, but emit
    // empty queries immediately so the initial list and the "clear" action stay instant.
    private val debouncedSearchText = _searchText
        .debounce { query -> if (query.isBlank()) 0L else 250L }
        .distinctUntilChanged()

    val uniqueTopics = currentVersion.map { _ ->
        bibleRepository.getAllTopics().map { it.capitalizeNamesOfGod() }
    }.flowOn(Dispatchers.Default).stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())

    val filteredTopics = combine(uniqueTopics, debouncedSearchText, isShuffled, shuffleSeed) { topics, query, shuffled, seed ->
        val trimmedQuery = query.trim()
        if (trimmedQuery.isEmpty()) {
            if (shuffled) topics.shuffled(Random(seed)) else topics
        } else {
            // Precompute the query-derived data once per query instead of per topic.
            val scorer = TopicScorer(trimmedQuery)
            topics.map { it to scorer.score(it) }
                .filter { it.second > 0 }
                .sortedByDescending { it.second }
                .map { it.first }
        }
    }.flowOn(Dispatchers.Default).stateIn(viewModelScope, SharingStarted.Lazily, emptyList())

    fun updateSearchText(newText: String) {
        _searchText.value = newText
    }

    @OptIn(ExperimentalCoroutinesApi::class)
    fun translateVerseIfNeeded(verse: Verse): Flow<Verse> = currentVersion.flatMapLatest { translation ->
        flow {
            val bibleId = translation.apiBibleId
            if (bibleId == null) {
                emit(verse)
            } else {
                val verseId = verse.id ?: -1
                val cached = bibleRepository.getTranslationFromMemory(bibleId, verseId)
                if (cached != null) {
                    emit(verse.copy(verseText = cached))
                } else {
                    emit(verse) // Initial fallback
                    val translated = bibleRepository.translateVerseIfNeeded(verse)
                    if (translated.verseText != verse.verseText) {
                        emit(translated)
                    }
                }
            }
        }.distinctUntilChanged()
    }

    fun getVerseById(id: Int): Flow<Verse?> = flow {
        val webVerse = com.lloyd.wellspring.data.WebAsvDatabase.getDatabase(getApplication()).webVerseDao().getWebVerseById(id)
        val verse = webVerse?.let { wv ->
            val translation = bibleRepository.currentVersion.value
            val localVerse = wv.toVerse(translation.localVersion ?: BibleVersion.WEB)
            val translated = bibleRepository.translateVerseIfNeeded(localVerse)
            if (!translation.isApiTranslation) {
                bibleRepository.statsManager.incrementVersesRead()
            }
            translated
        }
        emit(verse)
    }.flowOn(Dispatchers.Default)

    /**
     * Calculates a relevance score for a topic based on the user's search query.
     *
     * The scoring logic is as follows:
     * - Exact match: 100
     * - Topic contains query as a whole word (starts with): 95
     * - Topic contains query as a whole word (anywhere): 90
     * - Topic starts with query (prefix): 80
     * - Topic contains query (substring): 70
     * - All query terms match (as start/contain) in topic words: 50
     * - Fuzzy match (Levenshtein distance <= 1): 20
     *
     * @param topic The topic string to score.
     * @param query The search query string.
     * @return An integer score representing the relevance.
     */
    /**
     * Scores every topic against a single search query.
     *
     * All query-derived work (lowercasing, regex compilation, splitting into terms) is done
     * once in the constructor and reused across every topic, rather than being repeated for
     * each topic on every keystroke. This keeps filtering cheap enough to run smoothly while
     * the user types.
     *
     * Scoring tiers (highest first):
     * - Exact match: 100
     * - Query as a whole word, topic starts with it: 95; anywhere: 90
     * - Topic starts with query (prefix): 80
     * - Topic contains query (substring): 70
     * - All query terms match topic words: 50; single long term in a multi-word query: 40
     * - Fuzzy match (Levenshtein distance <= 1): 20
     */
    private class TopicScorer(query: String) {
        private val queryLower = query.lowercase().trim()
        private val wordSplitRegex = Regex("[\\s\\p{Punct}]+")
        // Compiled once per query instead of once per (query, topic) pair.
        private val wordRegex = Regex("\\b${Regex.escape(queryLower)}\\b", RegexOption.IGNORE_CASE)
        private val hasSpace = queryLower.contains(" ")
        private val queryTerms = queryLower.split(" ").filter { it.isNotBlank() && it.length > 2 }

        fun score(topic: String): Int {
            if (queryLower.isEmpty()) return 0
            val topicLower = topic.lowercase()

            // Exact match
            if (topicLower == queryLower) return 100

            // Cheap substring test first; the word-boundary regex only needs to run when the
            // query actually appears somewhere in the topic.
            val containsQuery = topicLower.contains(queryLower)

            // Contains as a whole word
            if (containsQuery && wordRegex.containsMatchIn(topicLower)) {
                return if (topicLower.startsWith(queryLower)) 95 else 90
            }

            // Starts with query (prefix)
            if (topicLower.startsWith(queryLower)) return 80

            // Contains query (substring)
            if (containsQuery) return 70

            val topicWords = topicLower.split(wordSplitRegex).filter { it.isNotBlank() }

            // Match all terms (starts with or contains)
            if (queryTerms.size > 1) {
                val allTermsMatch = queryTerms.all { term ->
                    topicWords.any { it.startsWith(term) || it.contains(term) }
                }
                if (allTermsMatch) return 50
            } else if (queryTerms.size == 1 && hasSpace) {
                // If we have multiple words but only one is "long" (e.g. "of God")
                // We still want to check if that long word matches.
                val term = queryTerms[0]
                if (topicWords.any { it.startsWith(term) || it.contains(term) }) {
                    return 40
                }
            }

            // Fuzzy match for individual words - only for single word queries to avoid noise
            if (!hasSpace) {
                var bestFuzzyScore = 0
                for (term in queryTerms) {
                    for (word in topicWords) {
                        if (levenshteinDistance(term, word) <= 1) {
                            bestFuzzyScore = maxOf(bestFuzzyScore, 20)
                        }
                    }
                }
                return bestFuzzyScore
            }

            return 0
        }

        companion object {
            /**
             * Computes the Levenshtein distance between two strings.
             *
             * This is a measure of the similarity between two strings, which is the minimum number of
             * single-character edits (insertions, deletions, or substitutions) required to change one word into the other.
             *
             * @param s1 The first string.
             * @param s2 The second string.
             * @return The edit distance between [s1] and [s2].
             */
            private fun levenshteinDistance(s1: String, s2: String): Int {
                // Handle edge cases: same strings or empty strings.
                if (s1 == s2) return 0
                if (s1.isEmpty()) return s2.length
                if (s2.isEmpty()) return s1.length

                // Space-optimized DP: only the previous row is needed.
                val dp = IntArray(s2.length + 1) { it }
                for (i in 1..s1.length) {
                    var prev = i
                    var prevDiag = i - 1
                    for (j in 1..s2.length) {
                        val nextPrevDiag = dp[j]
                        if (s1[i - 1] == s2[j - 1]) {
                            // Characters match, no change needed.
                            dp[j] = prevDiag
                        } else {
                            // Characters differ, take minimum of insert, delete, or replace.
                            dp[j] = 1 + minOf(dp[j], minOf(prev, prevDiag))
                        }
                        prevDiag = nextPrevDiag
                        prev = dp[j]
                    }
                }
                return dp[s2.length]
            }
        }
    }

    fun toggleBookmark(verseId: Int) {
        viewModelScope.launch { bookmarkSync.toggle(verseId) }
    }

    // List of sacred names to be consistently capitalized in the UI.
    private val namesOfGod = listOf(
        "God", "Jesus", "Christ", "Lord", "Savior", "Saviour",
        "Holy Spirit", "Holy Ghost", "Messiah", "Yahweh", "Jehovah", "Almighty"
    )
    // Pre-compiled regex for each sacred name for performance.
    private val namesOfGodRegex = namesOfGod.map { name ->
        name to Regex("\\b$name\\b", RegexOption.IGNORE_CASE)
    }

    /**
     * Replaces any occurrence of sacred names with their properly capitalized versions.
     */
    private fun String.capitalizeNamesOfGod(): String {
        var result = this
        for ((name, regex) in namesOfGodRegex) {
            result = result.replace(regex, name)
        }
        return result
    }
}

// MARK: - Navigation & Activities
/**
 * The main activity of the Wellspring application.
 *
 * It serves as the entry point for the UI, initializing the theme and setting up navigation.
 * It also handles update checks for HMS-based devices and billing result propagation.
 */
class MainActivity : ComponentActivity() {

    private val intentState = mutableStateOf<Intent?>(null)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        intentState.value = intent
        enableEdgeToEdge()
        setContent {
            val verseViewModel: VerseSearchViewModel = viewModel()
            val appTheme by verseViewModel.appTheme.collectAsState()
            val useOpenDyslexic by verseViewModel.useOpenDyslexic.collectAsState()
            
            WellspringTheme(
                appTheme = appTheme,
                useOpenDyslexic = useOpenDyslexic
            ) {
                AppNavigation(this, intentState.value, verseViewModel)
            }
        }

        if (HmsUtils.isHmsAvailable(application)) {
            UpdateManager.checkForUpdates(this)
        }
    }

    @Deprecated("Deprecated in Java")
    override fun onActivityResult(requestCode: Int, resultCode: Int, data: Intent?) {
        @Suppress("DEPRECATION")
        super.onActivityResult(requestCode, resultCode, data)
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        intentState.value = intent
    }
}

/**
 * Defines the main navigation structure of the app using Jetpack Compose Navigation.
 *
 * Routes:
 * - `search`: The main (home) screen — browse categories and search verses by topic.
 * - `search_results/{query}`: Shows verses for a specific category/topic.
 * - `detail/{id}`: Detailed view of a specific verse.
 * - `bookmarks`: View all bookmarked verses.
 * - `coffee`: Support the developer via in-app purchases.
 * - `settings`: App configuration (e.g., Bible translation).
 * - `about`: Information about the app, vision, and data sources.
 *
 * @param activity The host activity.
 * @param intent The intent that started or updated the activity.
 */
@Composable
fun AppNavigation(activity: ComponentActivity, intent: Intent?, verseViewModel: VerseSearchViewModel) {
    val navController = rememberNavController()
    val showOfflineDialog by verseViewModel.showOfflineDialog.collectAsState()

    if (showOfflineDialog) {
        AlertDialog(
            onDismissRequest = { /* Don't dismiss without clicking Okay */ },
            title = { Text("Translation Unavailable") },
            text = { Text("The selected verse is not available in this translation, or you may be offline. Wellspring will switch to a default offline version to ensure you can continue reading.") },
            confirmButton = {
                TextButton(onClick = { verseViewModel.dismissOfflineDialog() }) {
                    Text("OKAY")
                }
            }
        )
    }

    // Show the "What's New" screen once after a version bump (or on first install).
    LaunchedEffect(Unit) {
        if (verseViewModel.whatsNewVersionSeen.value != WHATS_NEW_VERSION) {
            verseViewModel.markWhatsNewSeen()
            navController.navigate("whats_new")
        }
    }

    // Handle deep link from widget
    LaunchedEffect(intent) {
        val verseId = intent?.getIntExtra("verseId", -1) ?: -1
        if (verseId != -1) {
            navController.navigate("detail/$verseId") {
                // Avoid multiple instances of the same destination when re-launching from widget
                launchSingleTop = true
            }
            // Clear the extra so it doesn't navigate again on recomposition
            intent?.removeExtra("verseId")
        }
    }

    NavHost(navController = navController, startDestination = "search") {
        composable("search") {
            SearchScreen(navController, verseViewModel)
        }
        composable("search_results/{query}") { backStackEntry ->
            val query = backStackEntry.arguments?.getString("query") ?: ""
            SearchResultsScreen(navController, verseViewModel, query)
        }
        composable(
            route = "detail/{id}?topic={topic}&bookmarks={bookmarks}",
            arguments = listOf(
                navArgument("topic") {
                    type = NavType.StringType
                    nullable = true
                    defaultValue = null
                },
                navArgument("bookmarks") {
                    type = NavType.BoolType
                    defaultValue = false
                }
            )
        ) { backStackEntry ->
            val args = backStackEntry.arguments ?: return@composable
            val id = args.getString("id")?.toIntOrNull() ?: return@composable
            DetailScreen(
                navController = navController,
                initialVerseId = id,
                viewModel = verseViewModel,
                topic = args.getString("topic"),
                fromBookmarks = args.getBoolean("bookmarks")
            )
        }
        composable("verse_context/{reference}") { backStackEntry ->
            val reference = backStackEntry.arguments?.getString("reference").orEmpty()
            VerseContextScreen(reference, verseViewModel, onBack = { navController.navigateUp() })
        }
        composable("bookmarks") {
            BookmarksScreen(navController, verseViewModel)
        }
        composable("settings") {
            SettingsScreen(navController, verseViewModel)
        }
        composable("bookmark_sync") {
            BookmarkSyncScreen(verseViewModel.bookmarkSync, onBack = { navController.navigateUp() })
        }
        composable("bible_translation") {
            BibleTranslationScreen(navController, verseViewModel)
        }
        composable("app_theme") {
            AppThemeScreen(navController, verseViewModel)
        }
        composable("widget_info") {
            WidgetInfoScreen(navController)
        }
        composable("about") {
            AboutScreen(navController)
        }
        composable("whats_new") {
            WhatsNewScreen(navController)
        }
        composable("accessibility") {
            AccessibilityScreen(navController, verseViewModel)
        }
    }
}

// MARK: - Views
/**
 * The primary (home) screen of the app.
 *
 * It shows the "Browse Categories" grid of topics. Typing in the "Search by topic" bar narrows
 * the grid down to the categories whose name matches the query. Tapping a category opens its verses.
 * The initial loading indicator is shown while the verse database is still being read.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SearchScreen(navController: NavController, viewModel: VerseSearchViewModel) {
    // Categories browse state.
    val topics by viewModel.filteredTopics.collectAsState()
    val allTopics by viewModel.uniqueTopics.collectAsState()
    val searchText by viewModel.searchText.collectAsState()
    val isShuffled by viewModel.isShuffled.collectAsState()
    val shuffleSeed by viewModel.shuffleSeed.collectAsState()
    val gridState = rememberLazyGridState()

    val categoryColors = listOf(
        Color(0xFF4FC3F7), // Blue
        Color(0xFF81C784), // Green
        Color(0xFFFFB74D), // Orange
        Color(0xFFE57373), // Red
        Color(0xFF9575CD)  // Purple
    )

    val focusManager = LocalFocusManager.current

    // Handle system back button to clear search before exiting
    BackHandler(enabled = searchText.isNotEmpty()) {
        viewModel.updateSearchText("")
    }

    // Track previous search/shuffle state to avoid resetting scroll when returning from other screens
    var lastSearchText by rememberSaveable { mutableStateOf(searchText) }
    var lastIsShuffled by rememberSaveable { mutableStateOf(isShuffled) }
    var lastShuffleSeed by rememberSaveable { mutableStateOf(shuffleSeed) }

    // Reset scroll when results order changes to ensure we're at the top
    LaunchedEffect(searchText, isShuffled, shuffleSeed) {
        if (searchText != lastSearchText || isShuffled != lastIsShuffled || shuffleSeed != lastShuffleSeed) {
            gridState.scrollToItem(0)
            lastSearchText = searchText
            lastIsShuffled = isShuffled
            lastShuffleSeed = shuffleSeed
        }
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("Wellspring", fontWeight = FontWeight.Bold) },
                navigationIcon = {
                    IconButton(onClick = { navController.navigate("settings") }) {
                        Icon(Icons.Filled.Settings, contentDescription = "Settings")
                    }
                },
                actions = {
                    IconButton(onClick = { navController.navigate("bookmarks") }) {
                        Icon(Icons.Filled.Favorite, contentDescription = "Bookmarks")
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = MaterialTheme.colorScheme.background,
                    titleContentColor = MaterialTheme.colorScheme.onBackground,
                    navigationIconContentColor = MaterialTheme.colorScheme.onBackground,
                    actionIconContentColor = MaterialTheme.colorScheme.onBackground
                )
            )
        },
        containerColor = MaterialTheme.colorScheme.background
    ) { paddingValues ->
        Column(
            modifier = Modifier
                .padding(paddingValues)
                .fillMaxSize()
                .pointerInput(Unit) {
                    detectTapGestures {
                        focusManager.clearFocus()
                    }
                }
        ) {
            // The search bar input field.
            OutlinedTextField(
                value = searchText,
                onValueChange = { viewModel.updateSearchText(it) },
                placeholder = { Text("Search by topic...") },
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(16.dp),
                shape = RoundedCornerShape(12.dp),
                singleLine = true,
                trailingIcon = {
                    // Clear button visible only when there is text.
                    if (searchText.isNotEmpty()) {
                        IconButton(onClick = { viewModel.updateSearchText("") }) {
                            Icon(Icons.Default.Clear, contentDescription = "Clear search")
                        }
                    }
                },
                colors = OutlinedTextFieldDefaults.colors(
                    focusedContainerColor = MaterialTheme.colorScheme.surface,
                    unfocusedContainerColor = MaterialTheme.colorScheme.surface,
                    unfocusedBorderColor = Color.Transparent,
                    focusedBorderColor = MaterialTheme.colorScheme.primary,
                    focusedTextColor = MaterialTheme.colorScheme.onSurface,
                    unfocusedTextColor = MaterialTheme.colorScheme.onSurface
                )
            )

            // Main content area: initial loading or the (optionally filtered) category browser.
            Box(modifier = Modifier.fillMaxSize()) {
                if (allTopics.isEmpty()) {
                    // Initial loading state while topics are being read.
                    Box(
                        modifier = Modifier.fillMaxSize(),
                        contentAlignment = Alignment.Center
                    ) {
                        CircularProgressIndicator(color = MaterialTheme.colorScheme.primary)
                    }
                } else if (topics.isEmpty() && searchText.isNotEmpty()) {
                    // No search results found.
                    EmptyStateView(
                        title = "No matches found",
                        subtitle = "Try searching for another topic"
                    )
                } else {
                    // Browse categories, narrowed down by the search query when one is present.
                    CategoriesContent(
                        navController = navController,
                        viewModel = viewModel,
                        displayedTopics = topics,
                        isShuffled = isShuffled,
                        searchActive = searchText.isNotBlank(),
                        categoryColors = categoryColors,
                        gridState = gridState
                    )
                }
            }
        }
    }
}

/**
 * The "Browse Categories" content shown on the home screen.
 *
 * Renders the section header, the Alphabetical/Shuffle toggle, and the grid of topic cards in
 * [displayedTopics] (already narrowed by the search query when [searchActive] is true). Tapping a
 * card opens the verses for that topic.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun CategoriesContent(
    navController: NavController,
    viewModel: VerseSearchViewModel,
    displayedTopics: List<String>,
    isShuffled: Boolean,
    searchActive: Boolean,
    categoryColors: List<Color>,
    gridState: LazyGridState
) {
    Column(modifier = Modifier.fillMaxSize()) {
        Column(
            modifier = Modifier.padding(horizontal = 24.dp, vertical = 8.dp)
        ) {
            Text(
                text = "Browse Categories",
                fontFamily = LocalVerseFontFamily.current,
                fontSize = 22.sp,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.onBackground
            )
            Text(
                text = if (searchActive) {
                    val count = displayedTopics.size
                    "$count ${if (count == 1) "matching topic" else "matching topics"}"
                } else {
                    "${displayedTopics.size} topics for reflection"
                },
                fontSize = 16.sp,
                color = Color.Gray
            )

            // The Alphabetical/Shuffle toggle only applies while browsing. During a search the
            // results are ordered by relevance, so ordering can't be changed — hide the toggle
            // rather than leave it visible but inert.
            if (!searchActive) {
                SingleChoiceSegmentedButtonRow(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(top = 16.dp)
                ) {
                    SegmentedButton(
                        selected = !isShuffled,
                        onClick = { viewModel.setShuffled(false) },
                        shape = SegmentedButtonDefaults.itemShape(index = 0, count = 2),
                        icon = {}
                    ) {
                        Text("Alphabetical")
                    }
                    SegmentedButton(
                        selected = isShuffled,
                        onClick = { viewModel.refreshShuffle() },
                        shape = SegmentedButtonDefaults.itemShape(index = 1, count = 2),
                        icon = {}
                    ) {
                        Text("Shuffle")
                    }
                }
            }
        }

        Box(modifier = Modifier.fillMaxSize()) {
            if (displayedTopics.isEmpty()) {
                // No categories match the current search query.
                EmptyStateView("No Topics Found", "Try searching for a different topic.")
            } else {
                val useOpenDyslexic by viewModel.useOpenDyslexic.collectAsState()
                LazyVerticalGrid(
                    state = gridState,
                    columns = GridCells.Fixed(if (useOpenDyslexic) 1 else 2),
                    contentPadding = PaddingValues(start = 16.dp, end = 24.dp, top = 8.dp, bottom = 8.dp),
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                    modifier = Modifier.fillMaxSize()
                ) {
                    items(displayedTopics.size) { index ->
                        val topic = displayedTopics[index]
                        CategoryCard(
                            topic = topic,
                            accentColor = categoryColors[index % categoryColors.size]
                        ) {
                            navController.navigate("search_results/${Uri.encode(topic)}")
                        }
                    }
                }

                if (!searchActive && !isShuffled) {
                    AlphabetScroller(
                        topics = displayedTopics,
                        gridState = gridState,
                        modifier = Modifier
                            .align(Alignment.CenterEnd)
                            .fillMaxHeight()
                            .padding(vertical = 8.dp)
                    )
                } else {
                    VerticalScrollbar(
                        state = gridState,
                        modifier = Modifier
                            .align(Alignment.CenterEnd)
                            .fillMaxHeight()
                            .padding(vertical = 8.dp)
                    )
                }
            }
        }
    }
}

/**
 * A vertical scroller that allows users to jump to categories by their first letter.
 */
@Composable
private fun AlphabetScroller(
    topics: List<String>,
    gridState: LazyGridState,
    modifier: Modifier = Modifier
) {
    val alphabet = remember { listOf("#") + ('A'..'Z').map { it.toString() } }
    val coroutineScope = rememberCoroutineScope()

    // Map of character to first index in topics
    val indexMap = remember(topics) {
        val map = mutableMapOf<String, Int>()
        topics.forEachIndexed { index, topic ->
            val firstChar = topic.firstOrNull()?.uppercaseChar()?.toString() ?: ""
            val key = if (firstChar.firstOrNull()?.isDigit() == true) "#" else firstChar
            if (key.isNotEmpty() && !map.containsKey(key)) {
                map[key] = index
            }
        }
        map
    }

    BoxWithConstraints(
        modifier = modifier
            .width(24.dp)
            .clip(RoundedCornerShape(12.dp))
            .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.3f))
    ) {
        val scrollerMaxHeight = this.constraints.maxHeight.toFloat()
        val itemHeight = scrollerMaxHeight / alphabet.size

        Column(
            modifier = Modifier
                .fillMaxSize()
                .pointerInput(topics) {
                    detectTapGestures { offset ->
                        val index = (offset.y / itemHeight).toInt().coerceIn(0, alphabet.size - 1)
                        val char = alphabet[index]
                        indexMap[char]?.let { targetIndex ->
                            coroutineScope.launch {
                                gridState.scrollToItem(targetIndex)
                            }
                        }
                    }
                }
                .pointerInput(topics) {
                    detectDragGestures(
                        onDragStart = { offset ->
                            val index = (offset.y / itemHeight).toInt().coerceIn(0, alphabet.size - 1)
                            val char = alphabet[index]
                            indexMap[char]?.let { targetIndex ->
                                coroutineScope.launch {
                                    gridState.scrollToItem(targetIndex)
                                }
                            }
                        },
                        onDrag = { change, _ ->
                            change.consume()
                            val index = (change.position.y / itemHeight).toInt().coerceIn(0, alphabet.size - 1)
                            val char = alphabet[index]
                            indexMap[char]?.let { targetIndex ->
                                coroutineScope.launch {
                                    gridState.scrollToItem(targetIndex)
                                }
                            }
                        }
                    )
                },
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            alphabet.forEach { char ->
                val hasItems = indexMap.containsKey(char)
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth(),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = char,
                        fontSize = 9.sp,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.alpha(if (hasItems) 1f else 0.2f)
                    )
                }
            }
        }
    }
}

@Composable
fun TranslatedVerseRow(
    verse: Verse,
    viewModel: VerseSearchViewModel,
    isBookmarked: Boolean,
    onBookmarkToggle: () -> Unit,
    onClick: () -> Unit
) {
    val displayVerse by remember(verse) {
        viewModel.translateVerseIfNeeded(verse)
    }.collectAsState(initial = verse)

    VerseRow(
        verse = displayVerse,
        isBookmarked = isBookmarked,
        onBookmarkToggle = onBookmarkToggle,
        onClick = onClick
    )
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun VerseRow(verse: Verse, isBookmarked: Boolean, onBookmarkToggle: () -> Unit, onClick: () -> Unit) {
    var showPreview by rememberSaveable(verse.id) { mutableStateOf(false) }

    Card(
        modifier = Modifier
            .fillMaxWidth()
            .shadow(4.dp, RoundedCornerShape(12.dp))
            .combinedClickable(
                onClick = onClick,
                onLongClickLabel = stringResource(R.string.verse_preview),
                onLongClick = { showPreview = true }
            ),
        shape = RoundedCornerShape(12.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
    ) {
        Column(modifier = Modifier.padding(16.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    text = verse.topic?.uppercase() ?: "",
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Bold,
                    color = Color.Gray,
                    letterSpacing = 1.5.sp
                )
                Spacer(modifier = Modifier.weight(1f))
                IconButton(
                    onClick = { onBookmarkToggle() },
                    modifier = Modifier.size(24.dp)
                ) {
                    Icon(
                        imageVector = if (isBookmarked) Icons.Filled.Favorite else Icons.Filled.FavoriteBorder,
                        contentDescription = "Bookmark",
                        tint = if (isBookmarked) Color.Red else Color.Gray,
                        modifier = Modifier.size(20.dp)
                    )
                }
                Spacer(modifier = Modifier.width(8.dp))
                Text(
                    text = verse.reference ?: "",
                    fontFamily = LocalVerseFontFamily.current,
                    fontWeight = FontWeight.SemiBold,
                    fontSize = (14 * LocalVerseFontScale.current).sp,
                    color = MaterialTheme.colorScheme.onSurface
                )
            }
            Spacer(modifier = Modifier.height(8.dp))
            Text(
                text = verse.verseText ?: "",
                fontFamily = LocalVerseFontFamily.current,
                maxLines = 3,
                overflow = TextOverflow.Ellipsis,
                fontSize = (16 * LocalVerseFontScale.current).sp,
                color = MaterialTheme.colorScheme.onSurface
            )
        }
    }

    if (showPreview) {
        AlertDialog(
            onDismissRequest = { showPreview = false },
            title = {
                Text(
                    text = verse.reference.orEmpty().ifBlank { stringResource(R.string.verse_preview) },
                    fontFamily = LocalVerseFontFamily.current,
                    fontWeight = FontWeight.Bold,
                    fontSize = (22 * LocalVerseFontScale.current).sp
                )
            },
            text = {
                Text(
                    text = verse.verseText.orEmpty(),
                    modifier = Modifier.verticalScroll(rememberScrollState()),
                    fontFamily = LocalVerseFontFamily.current,
                    fontSize = (20 * LocalVerseFontScale.current).sp,
                    lineHeight = (30 * LocalVerseFontScale.current).sp
                )
            },
            confirmButton = {
                TextButton(onClick = { showPreview = false }) {
                    Text(stringResource(R.string.verse_preview_close))
                }
            }
        )
    }
}

@Composable
fun DetailScreen(
    navController: NavController,
    initialVerseId: Int,
    viewModel: VerseSearchViewModel,
    topic: String?,
    fromBookmarks: Boolean
) {
    var verseId by rememberSaveable(initialVerseId) { mutableIntStateOf(initialVerseId) }
    val verses by remember(topic, fromBookmarks, viewModel) {
        when {
            topic != null -> viewModel.getVersesByTopic(topic)
            fromBookmarks -> viewModel.bookmarkedVerses
            else -> flowOf(emptyList())
        }
    }.collectAsState(initial = emptyList())
    val verseIds = remember(verses) { verses.mapNotNull { it.id } }
    val index = verseIds.indexOf(verseId)

    // Keep the neighbors available if the reader removes the current bookmark.
    var lastKnownOrder by remember { mutableStateOf(emptyList<Int>()) }
    SideEffect {
        if (fromBookmarks && index >= 0) lastKnownOrder = verseIds
    }
    val order = if (index >= 0) verseIds else lastKnownOrder
    val currentIndex = if (index >= 0) index else order.indexOf(verseId)
    val previousId = order.getOrNull(currentIndex - 1)
    val nextId = if (currentIndex >= 0) order.getOrNull(currentIndex + 1) else null

    val swipeModifier = if (previousId != null || nextId != null) {
        val previousLabel = stringResource(R.string.previous_verse)
        val nextLabel = stringResource(R.string.next_verse)
        Modifier
            .semantics {
                customActions = buildList {
                    previousId?.let { id ->
                        add(CustomAccessibilityAction(previousLabel) {
                            verseId = id
                            true
                        })
                    }
                    nextId?.let { id ->
                        add(CustomAccessibilityAction(nextLabel) {
                            verseId = id
                            true
                        })
                    }
                }
            }
            .pointerInput(previousId, nextId) {
                val swipeThreshold = 56.dp.toPx()
                var dragDistance = 0f
                detectHorizontalDragGestures(
                    onDragStart = { dragDistance = 0f },
                    onDragEnd = {
                        val targetId = when {
                            dragDistance <= -swipeThreshold -> nextId
                            dragDistance >= swipeThreshold -> previousId
                            else -> null
                        }
                        targetId?.let { verseId = it }
                    },
                    onHorizontalDrag = { _, delta -> dragDistance += delta }
                )
            }
    } else {
        Modifier
    }

    key(verseId) {
        VerseDetailContent(navController, verseId, viewModel, swipeModifier)
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun VerseDetailContent(
    navController: NavController,
    verseId: Int,
    viewModel: VerseSearchViewModel,
    modifier: Modifier = Modifier
) {
    val currentVersion by viewModel.currentVersion.collectAsState()
    val verse by remember(verseId, currentVersion, viewModel) {
        viewModel.getVerseById(verseId)
    }.collectAsState(initial = null)
    val context = LocalContext.current
    val showCopied = remember { mutableStateOf(false) }
    val scrollState = rememberScrollState()
    val bookmarkedVerseIds by viewModel.bookmarkedVerseIds.collectAsState()
    val isBookmarked = bookmarkedVerseIds.contains(verseId)

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("Verse") },
                navigationIcon = {
                    IconButton(onClick = { navController.navigateUp() }) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back")
                    }
                },
                actions = {
                    TextButton(onClick = { navController.navigate("bible_translation") }) {
                        Text(currentVersion.abbreviation.uppercase(), fontWeight = FontWeight.Bold)
                    }
                    IconButton(onClick = { viewModel.toggleBookmark(verseId) }) {
                        Icon(
                            imageVector = if (isBookmarked) Icons.Filled.Favorite else Icons.Filled.FavoriteBorder,
                            contentDescription = "Bookmark",
                            tint = if (isBookmarked) Color.Red else MaterialTheme.colorScheme.onBackground
                        )
                    }
                    IconButton(onClick = {
                        verse?.let { v ->
                            val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                            val clip = ClipData.newPlainText("Verse", "${v.reference} - ${v.verseText}")
                            clipboard.setPrimaryClip(clip)
                            showCopied.value = true
                        }
                    }) {
                        Icon(Icons.Filled.ContentCopy, contentDescription = "Copy")
                    }
                    IconButton(onClick = {
                        verse?.let { v ->
                            val shareText = buildString {
                                val formattedTopic = v.topic?.split(" ")
                                    ?.joinToString(" ") { it.replaceFirstChar { char -> char.uppercase() } }
                                appendLine("Topic: $formattedTopic")
                                appendLine()
                                appendLine("\"${v.verseText}\"")
                                appendLine()
                                append("— ${v.reference} (${currentVersion.displayName})")
                            }

                            val sendIntent: Intent = Intent().apply {
                                action = Intent.ACTION_SEND
                                putExtra(Intent.EXTRA_TEXT, shareText)
                                type = "text/plain"
                            }
                            val shareIntent = Intent.createChooser(sendIntent, "Share verse via")
                            context.startActivity(shareIntent)
                        }
                    }) {
                        Icon(Icons.Filled.Share, contentDescription = "Share")
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = MaterialTheme.colorScheme.background,
                    titleContentColor = MaterialTheme.colorScheme.onBackground,
                    navigationIconContentColor = MaterialTheme.colorScheme.onBackground,
                    actionIconContentColor = MaterialTheme.colorScheme.onBackground
                )
            )
        },
        containerColor = MaterialTheme.colorScheme.background
    ) { paddingValues ->
        Box(modifier = Modifier.fillMaxSize().padding(paddingValues).then(modifier)) {
            if (verse == null) {
                Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    CircularProgressIndicator()
                }
            } else {
                val v = verse!!
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .verticalScroll(scrollState)
                        .padding(24.dp)
                ) {
                    Text(
                        text = currentVersion.displayName.uppercase(),
                        fontSize = 10.sp,
                        fontWeight = FontWeight.ExtraBold,
                        color = MaterialTheme.colorScheme.primary.copy(alpha = 0.7f),
                        letterSpacing = 1.sp
                    )
                    Spacer(modifier = Modifier.height(4.dp))
                    Text(
                        text = v.topic?.uppercase() ?: "",
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Bold,
                        color = Color.Gray,
                        letterSpacing = 2.sp
                    )
                    Spacer(modifier = Modifier.height(8.dp))
                    Text(
                        text = v.reference ?: "",
                        fontFamily = LocalVerseFontFamily.current,
                        fontWeight = FontWeight.Bold,
                        fontSize = (22 * LocalVerseFontScale.current).sp,
                        color = MaterialTheme.colorScheme.onBackground
                    )
                    v.reference?.takeIf { it.isNotBlank() }?.let { reference ->
                        TextButton(
                            onClick = { navController.navigate("verse_context/${Uri.encode(reference)}") }
                        ) {
                            Text(stringResource(R.string.read_in_context))
                        }
                    }
                    HorizontalDivider(modifier = Modifier.padding(vertical = 16.dp), color = Color.Gray.copy(alpha = 0.3f))
                    Text(
                        text = v.verseText ?: "",
                        fontFamily = LocalVerseFontFamily.current,
                        fontSize = (20 * LocalVerseFontScale.current).sp,
                        lineHeight = (30 * LocalVerseFontScale.current).sp,
                        color = MaterialTheme.colorScheme.onBackground
                    )
                    Spacer(modifier = Modifier.height(32.dp))
                }
            }

            AnimatedVisibility(
                visible = showCopied.value,
                enter = fadeIn() + slideInVertically(initialOffsetY = { -50 }),
                exit = fadeOut(animationSpec = tween(durationMillis = 500)),
                modifier = Modifier.align(Alignment.TopCenter).padding(top = 16.dp)
            ) {
                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(50))
                        .background(MaterialTheme.colorScheme.onBackground.copy(alpha = 0.9f))
                        .padding(horizontal = 24.dp, vertical = 12.dp)
                ) {
                    Text("Copied to clipboard!", color = MaterialTheme.colorScheme.background, fontWeight = FontWeight.Bold)
                }
            }

            LaunchedEffect(showCopied.value) {
                if (showCopied.value) {
                    delay(2000)
                    showCopied.value = false
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SettingsScreen(navController: NavController, viewModel: VerseSearchViewModel) {
    val currentVersion by viewModel.currentVersion.collectAsState()
    val currentTheme by viewModel.appTheme.collectAsState()

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("Settings", fontWeight = FontWeight.Bold) },
                navigationIcon = {
                    IconButton(onClick = { navController.navigateUp() }) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back")
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = MaterialTheme.colorScheme.background,
                    titleContentColor = MaterialTheme.colorScheme.onBackground,
                    navigationIconContentColor = MaterialTheme.colorScheme.onBackground
                )
            )
        },
        containerColor = MaterialTheme.colorScheme.background
    ) { paddingValues ->
        Column(
            modifier = Modifier
                .padding(paddingValues)
                .fillMaxSize()
                .padding(16.dp)
                .verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            SettingsItem(
                title = "Bible Translation",
                subtitle = currentVersion.displayName,
                onClick = { navController.navigate("bible_translation") }
            )

            HorizontalDivider(color = Color.Gray.copy(alpha = 0.3f))

            SettingsItem(
                title = "App Theme",
                subtitle = currentTheme.displayName,
                onClick = { navController.navigate("app_theme") }
            )

            HorizontalDivider(color = Color.Gray.copy(alpha = 0.3f))

            SettingsItem(
                title = "Accessibility",
                onClick = { navController.navigate("accessibility") }
            )

            if (viewModel.bookmarkSync.available) {
                HorizontalDivider(color = Color.Gray.copy(alpha = 0.3f))
                SettingsItem(
                    title = stringResource(R.string.bookmark_sync_title),
                    onClick = { navController.navigate("bookmark_sync") }
                )
            }

            HorizontalDivider(color = Color.Gray.copy(alpha = 0.3f))

            val context = LocalContext.current
            SettingsItem(
                title = "Rate Wellspring",
                onClick = {
                    val packageName = context.packageName
                    try {
                        context.startActivity(Intent(Intent.ACTION_VIEW, "market://details?id=$packageName".toUri()))
                    } catch (_: android.content.ActivityNotFoundException) {
                        context.startActivity(Intent(Intent.ACTION_VIEW, "https://play.google.com/store/apps/details?id=$packageName".toUri()))
                    }
                }
            )

            HorizontalDivider(color = Color.Gray.copy(alpha = 0.3f))

            SettingsItem(
                title = "Homescreen Widget",
                onClick = { navController.navigate("widget_info") }
            )

            HorizontalDivider(color = Color.Gray.copy(alpha = 0.3f))

            SettingsItem(
                title = "What's New",
                onClick = { navController.navigate("whats_new") }
            )

            HorizontalDivider(color = Color.Gray.copy(alpha = 0.3f))

            SettingsItem(
                title = "About Wellspring",
                onClick = { navController.navigate("about") }
            )
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AccessibilityScreen(navController: NavController, viewModel: VerseSearchViewModel) {
    val useOpenDyslexic by viewModel.useOpenDyslexic.collectAsState()

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("Accessibility", fontWeight = FontWeight.Bold) },
                navigationIcon = {
                    IconButton(onClick = { navController.navigateUp() }) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back")
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = MaterialTheme.colorScheme.background,
                    titleContentColor = MaterialTheme.colorScheme.onBackground,
                    navigationIconContentColor = MaterialTheme.colorScheme.onBackground
                )
            )
        },
        containerColor = MaterialTheme.colorScheme.background
    ) { paddingValues ->
        Column(
            modifier = Modifier
                .padding(paddingValues)
                .fillMaxSize()
                .padding(16.dp)
                .verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(vertical = 12.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "OpenDyslexic Font",
                        fontSize = 16.sp,
                        fontWeight = FontWeight.Medium,
                        color = MaterialTheme.colorScheme.onBackground
                    )
                    Text(
                        text = "Use a font designed for dyslexia",
                        fontSize = 14.sp,
                        color = MaterialTheme.colorScheme.primary,
                        fontWeight = FontWeight.Normal
                    )
                }
                Switch(
                    checked = useOpenDyslexic,
                    onCheckedChange = { viewModel.setUseOpenDyslexic(it) }
                )
            }
        }
    }
}

@Composable
fun SettingsItem(
    title: String,
    subtitle: String? = null,
    onClick: () -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = title,
                fontSize = 16.sp,
                fontWeight = FontWeight.Medium,
                color = MaterialTheme.colorScheme.onBackground
            )
            if (subtitle != null) {
                Text(
                    text = subtitle,
                    fontSize = 14.sp,
                    color = MaterialTheme.colorScheme.primary,
                    fontWeight = FontWeight.Normal
                )
            }
        }
        Icon(Icons.Default.ChevronRight, contentDescription = null, tint = Color.Gray)
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun BibleTranslationScreen(navController: NavController, viewModel: VerseSearchViewModel) {
    val currentVersion by viewModel.currentVersion.collectAsState()
    val popularOnlineTranslations by viewModel.popularApiBibles.collectAsState()
    val focusManager = LocalFocusManager.current

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("Bible Translation", fontWeight = FontWeight.Bold) },
                navigationIcon = {
                    IconButton(onClick = { navController.navigateUp() }) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back")
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = MaterialTheme.colorScheme.background,
                    titleContentColor = MaterialTheme.colorScheme.onBackground,
                    navigationIconContentColor = MaterialTheme.colorScheme.onBackground
                )
            )
        },
        containerColor = MaterialTheme.colorScheme.background
    ) { paddingValues ->
        Column(
            modifier = Modifier
                .padding(paddingValues)
                .fillMaxSize()
                .pointerInput(Unit) {
                    detectTapGestures {
                        focusManager.clearFocus()
                    }
                }
                .padding(16.dp)
                .verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            Text(
                text = "Offline Translations",
                fontWeight = FontWeight.Bold,
                fontSize = 18.sp,
                color = MaterialTheme.colorScheme.onBackground
            )

            SingleChoiceSegmentedButtonRow(
                modifier = Modifier.fillMaxWidth()
            ) {
                BibleTranslation.localTranslations.forEachIndexed { index, translation ->
                    SegmentedButton(
                        shape = SegmentedButtonDefaults.itemShape(
                            index = index,
                            count = BibleTranslation.localTranslations.size
                        ),
                        onClick = { translation.localVersion?.let(viewModel::setBibleVersion) },
                        selected = currentVersion.localVersion == translation.localVersion,
                        label = { Text(translation.abbreviation) }
                    )
                }
            }

            HorizontalDivider(color = Color.Gray.copy(alpha = 0.3f))

            Text(
                text = "Online Translations",
                fontWeight = FontWeight.Bold,
                fontSize = 18.sp,
                color = MaterialTheme.colorScheme.onBackground
            )

            if (popularOnlineTranslations.isNotEmpty()) {
                popularOnlineTranslations.chunked(2).forEach { rowTranslations ->
                    SingleChoiceSegmentedButtonRow(
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        rowTranslations.forEachIndexed { index, bible ->
                            SegmentedButton(
                                shape = SegmentedButtonDefaults.itemShape(
                                    index = index,
                                    count = rowTranslations.size
                                ),
                                onClick = { viewModel.setApiBibleTranslation(bible) },
                                selected = currentVersion.apiBibleId == bible.id,
                                label = { 
                                    val displayName = when (bible.abbreviation.uppercase()) {
                                        "ENGKJV" -> "KJV"
                                        "NIV11" -> "NIV"
                                        else -> bible.abbreviation.uppercase()
                                    }
                                    Text(displayName) 
                                }
                            )
                        }
                    }
                }
            }

            ApiBibleTranslationSearch(viewModel = viewModel, currentVersion = currentVersion)
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AppThemeScreen(navController: NavController, viewModel: VerseSearchViewModel) {
    val currentTheme by viewModel.appTheme.collectAsState()

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("App Theme", fontWeight = FontWeight.Bold) },
                navigationIcon = {
                    IconButton(onClick = { navController.navigateUp() }) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back")
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = MaterialTheme.colorScheme.background,
                    titleContentColor = MaterialTheme.colorScheme.onBackground,
                    navigationIconContentColor = MaterialTheme.colorScheme.onBackground
                )
            )
        },
        containerColor = MaterialTheme.colorScheme.background
    ) { paddingValues ->
        Column(
            modifier = Modifier
                .padding(paddingValues)
                .fillMaxSize()
                .padding(16.dp)
                .verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            Text(
                text = "Select Theme",
                fontWeight = FontWeight.Bold,
                fontSize = 18.sp,
                color = MaterialTheme.colorScheme.onBackground
            )

            SingleChoiceSegmentedButtonRow(
                modifier = Modifier.fillMaxWidth()
            ) {
                AppTheme.entries.forEachIndexed { index, theme ->
                    SegmentedButton(
                        shape = SegmentedButtonDefaults.itemShape(index = index, count = AppTheme.entries.size),
                        onClick = { viewModel.setAppTheme(theme) },
                        selected = currentTheme == theme,
                        label = { Text(theme.displayName) }
                    )
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun WidgetInfoScreen(navController: NavController) {
    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("Homescreen Widget", fontWeight = FontWeight.Bold) },
                navigationIcon = {
                    IconButton(onClick = { navController.navigateUp() }) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back")
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = MaterialTheme.colorScheme.background,
                    titleContentColor = MaterialTheme.colorScheme.onBackground,
                    navigationIconContentColor = MaterialTheme.colorScheme.onBackground
                )
            )
        },
        containerColor = MaterialTheme.colorScheme.background
    ) { paddingValues ->
        Column(
            modifier = Modifier
                .padding(paddingValues)
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(24.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Icon(
                Icons.Filled.Widgets,
                contentDescription = null,
                modifier = Modifier.size(80.dp),
                tint = MaterialTheme.colorScheme.primary
            )

            Spacer(modifier = Modifier.height(24.dp))

            Text(
                text = "Verses on your Homescreen",
                fontFamily = LocalVerseFontFamily.current,
                fontSize = 24.sp,
                fontWeight = FontWeight.Bold,
                textAlign = TextAlign.Center,
                color = MaterialTheme.colorScheme.onBackground
            )

            Spacer(modifier = Modifier.height(16.dp))

            Text(
                text = "Keep encouraging scriptures in view throughout your day with the Wellspring widget.",
                textAlign = TextAlign.Center,
                color = Color.Gray,
                fontSize = 16.sp
            )

            Spacer(modifier = Modifier.height(40.dp))

            Column(
                modifier = Modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(24.dp)
            ) {
                WidgetGuideStep(
                    number = "1",
                    title = "Long-press your homescreen",
                    description = "Find an empty spot on your Android homescreen and press and hold."
                )
                WidgetGuideStep(
                    number = "2",
                    title = "Select 'Widgets'",
                    description = "Tap the Widgets button that appears in the menu."
                )
                WidgetGuideStep(
                    number = "3",
                    title = "Find Wellspring",
                    description = "Scroll through the list to find Wellspring, then drag the widget to your screen."
                )
                WidgetGuideStep(
                    number = "4",
                    title = "Configure your view",
                    description = "Choose to see random verses, verses from a specific topic, or just your bookmarks. You can also set how often it refreshes!"
                )
            }

            Spacer(modifier = Modifier.height(48.dp))
            
            Card(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(16.dp),
                colors = CardDefaults.cardColors(
                    containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f)
                )
            ) {
                Row(
                    modifier = Modifier.padding(16.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(Icons.Default.Lightbulb, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                    Spacer(modifier = Modifier.width(16.dp))
                    Text(
                        text = "Tip: You can add multiple widgets with different topics!",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        }
    }
}

@Composable
fun WidgetGuideStep(number: String, title: String, description: String) {
    Row(modifier = Modifier.fillMaxWidth()) {
        Box(
            modifier = Modifier
                .size(32.dp)
                .clip(RoundedCornerShape(8.dp))
                .background(MaterialTheme.colorScheme.primary.copy(alpha = 0.15f)),
            contentAlignment = Alignment.Center
        ) {
            Text(
                text = number,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.primary
            )
        }
        Spacer(modifier = Modifier.width(16.dp))
        Column {
            Text(
                text = title,
                fontWeight = FontWeight.Bold,
                fontSize = 16.sp,
                color = MaterialTheme.colorScheme.onBackground
            )
            Text(
                text = description,
                fontSize = 14.sp,
                color = Color.Gray
            )
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun WhatsNewScreen(navController: NavController) {
    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("What's New", fontWeight = FontWeight.Bold) },
                navigationIcon = {
                    IconButton(onClick = { navController.navigateUp() }) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back")
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = MaterialTheme.colorScheme.background,
                    titleContentColor = MaterialTheme.colorScheme.onBackground,
                    navigationIconContentColor = MaterialTheme.colorScheme.onBackground
                )
            )
        },
        containerColor = MaterialTheme.colorScheme.background
    ) { paddingValues ->
        Column(
            modifier = Modifier
                .padding(paddingValues)
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(24.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Icon(
                Icons.Filled.AutoAwesome,
                contentDescription = null,
                modifier = Modifier.size(80.dp),
                tint = MaterialTheme.colorScheme.primary
            )

            Spacer(modifier = Modifier.height(24.dp))

            Text(
                text = "What's New",
                fontFamily = LocalVerseFontFamily.current,
                fontSize = 28.sp,
                fontWeight = FontWeight.Bold,
                textAlign = TextAlign.Center,
                color = MaterialTheme.colorScheme.onBackground
            )

            Text(
                text = "Version $WHATS_NEW_VERSION",
                color = Color.Gray,
                fontSize = 14.sp
            )

            Spacer(modifier = Modifier.height(16.dp))

            Text(
                text = "We're constantly improving Wellspring to help you stay connected with God's word.",
                textAlign = TextAlign.Center,
                color = Color.Gray,
                fontSize = 16.sp
            )

            Spacer(modifier = Modifier.height(32.dp))

            Card(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(16.dp),
                colors = CardDefaults.cardColors(
                    containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f)
                )
            ) {
                Column(
                    modifier = Modifier.padding(20.dp),
                    verticalArrangement = Arrangement.spacedBy(16.dp)
                ) {
                    Text(
                        text = "• Bookmark Sync. Sign in under Settings → Bookmark Sync to find your saved verses on other devices or restore them on a new phone.",
                        fontSize = 15.sp,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Text(
                        text = "• Minor updates and bug fixes.",
                        fontSize = 15.sp,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                }
            }

            Spacer(modifier = Modifier.height(40.dp))

            Button(
                onClick = { navController.navigateUp() },
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(12.dp)
            ) {
                Text(
                    text = "Continue",
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier.padding(vertical = 4.dp)
                )
            }
        }
    }
}



@Composable
fun ApiBibleTranslationSearch(viewModel: VerseSearchViewModel, currentVersion: BibleTranslation) {
    val query by viewModel.apiBibleSearchQuery.collectAsState()
    val results by viewModel.apiBibleResults.collectAsState()
    val isSearching by viewModel.isSearchingApiBibles.collectAsState()
    val error by viewModel.apiBibleSearchError.collectAsState()
    var isFocused by remember { mutableStateOf(false) }

    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        OutlinedTextField(
            value = query,
            onValueChange = { viewModel.updateApiBibleSearchQuery(it) },
            modifier = Modifier
                .fillMaxWidth()
                .onFocusChanged { isFocused = it.isFocused },
            singleLine = true,
            label = { Text("Search more translations") },
            leadingIcon = { Icon(Icons.Default.Search, contentDescription = null) },
            trailingIcon = {
                if (isSearching) {
                    CircularProgressIndicator(
                        modifier = Modifier.size(20.dp),
                        strokeWidth = 2.dp
                    )
                } else if (query.isNotEmpty()) {
                    IconButton(onClick = { viewModel.updateApiBibleSearchQuery("") }) {
                        Icon(Icons.Default.Clear, contentDescription = "Clear")
                    }
                }
            },
            colors = OutlinedTextFieldDefaults.colors(
                focusedContainerColor = MaterialTheme.colorScheme.surface,
                unfocusedContainerColor = MaterialTheme.colorScheme.surface,
                unfocusedBorderColor = Color.Gray.copy(alpha = 0.3f),
                focusedBorderColor = MaterialTheme.colorScheme.primary,
                focusedTextColor = MaterialTheme.colorScheme.onSurface,
                unfocusedTextColor = MaterialTheme.colorScheme.onSurface
            )
        )

        if (error != null) {
            Text(
                text = error ?: "",
                color = MaterialTheme.colorScheme.error,
                fontSize = 13.sp
            )
        }

        AnimatedVisibility(visible = isFocused || query.isNotEmpty()) {
            Box(modifier = Modifier.heightIn(max = 300.dp)) {
                LazyColumn(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    items(results) { bible ->
                        Surface(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(8.dp))
                                .clickable { viewModel.setApiBibleTranslation(bible) },
                            color = if (currentVersion.apiBibleId == bible.id) {
                                MaterialTheme.colorScheme.primary.copy(alpha = 0.12f)
                            } else {
                                MaterialTheme.colorScheme.surface
                            },
                            tonalElevation = 1.dp,
                            shape = RoundedCornerShape(8.dp)
                        ) {
                            Row(
                                modifier = Modifier.padding(12.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = bible.name,
                                        color = MaterialTheme.colorScheme.onSurface,
                                        fontWeight = FontWeight.SemiBold,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    Text(
                                        text = listOf(bible.abbreviation.uppercase(), bible.language)
                                            .filter { it.isNotBlank() }
                                            .joinToString(" - "),
                                        color = Color.Gray,
                                        fontSize = 12.sp,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                                if (currentVersion.apiBibleId == bible.id) {
                                    Icon(
                                        imageVector = Icons.Default.Check,
                                        contentDescription = "Selected",
                                        tint = MaterialTheme.colorScheme.primary
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AboutScreen(navController: NavController) {
    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("") },
                actions = {
                    TextButton(onClick = { navController.navigateUp() }) {
                        Text("Done", fontWeight = FontWeight.Bold, fontSize = 16.sp, color = MaterialTheme.colorScheme.primary)
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = MaterialTheme.colorScheme.background
                )
            )
        },
        containerColor = MaterialTheme.colorScheme.background
    ) { paddingValues ->
        Column(
            modifier = Modifier
                .padding(paddingValues)
                .fillMaxSize()
                .verticalScroll(rememberScrollState()),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Spacer(modifier = Modifier.height(40.dp))

            Image(
                painter = painterResource(id = R.mipmap.ic_launcher_foreground),
                contentDescription = "App Icon",
                modifier = Modifier.size(80.dp)
            )

            Spacer(modifier = Modifier.height(24.dp))

            Text(
                text = "Wellspring",
                fontFamily = LocalVerseFontFamily.current,
                fontSize = 32.sp,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.onBackground
            )
            Text(
                text = "Version $WHATS_NEW_VERSION",
                color = Color.Gray,
                fontSize = 14.sp
            )

            Spacer(modifier = Modifier.height(32.dp))

            Text(
                text = "Wellspring was created to help you find comfort and guidance through Scripture, organized by the topics and emotions we face every day.",
                fontFamily = LocalVerseFontFamily.current,
                textAlign = TextAlign.Center,
                color = MaterialTheme.colorScheme.onBackground,
                modifier = Modifier.padding(horizontal = 30.dp)
            )

            Spacer(modifier = Modifier.height(24.dp))
            HorizontalDivider(modifier = Modifier.padding(horizontal = 16.dp), color = Color.Gray.copy(alpha = 0.3f))
            Spacer(modifier = Modifier.height(24.dp))

            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 30.dp),
                verticalArrangement = Arrangement.spacedBy(20.dp)
            ) {
                AboutSection(title = "The Vision", content = "To provide a clean, distraction-free environment for reflection on timeless wisdom.")
                AboutSection(
                    title = "Reading Scripture",
                    content = "Long-press a verse in a topic or in Bookmarks to preview it. Open a verse and swipe left for the next one or right for the previous one. Tap Read in context to open the full chapter. Chapter reading requires an internet connection."
                )
                AboutSection(title = "The Developer", content = "Built with care by Lloyd Bamuza.")
                AboutSection(
                    title = "Privacy",
                    content = "Topic searches and reading preferences stay on your device. If you enable Bookmark Sync, Firebase stores your account email and bookmarked verse IDs so you can access them on other devices. When fetching an online verse or chapter, Wellspring sends the requested Scripture reference and translation to the relevant provider."
                )
                AboutSectionWithLinks(
                    title = "Data Sources",
                    content = "Scripture quotations stored locally are from the World English Bible (WEB) and American Standard Version (ASV), both of which are in the public domain. Topical data provided by OpenBible.info (Editor: Stephen Smith). Used under CC BY 4.0 license. Data may have been modified for formatting. Full WEB and ASV chapters are provided by bible-api.com. Online translations and their chapters are provided by API.Bible.",
                    links = listOf(
                        "Visit OpenBible.info" to "https://www.openbible.info",
                        "View License (CC BY 4.0)" to "https://creativecommons.org/licenses/by/4.0/",
                        "Visit bible-api.com" to "https://bible-api.com/",
                        "Visit API.Bible" to "https://www.api.bible/"
                    )
                )

                AboutSectionWithLinks(
                    title = "Typography",
                    content = "Wellspring includes the OpenDyslexic font, designed to increase readability for readers with dyslexia. Copyright (c) 2011-2019, Abelardo Gonzalez.",
                    links = listOf(
                        "OpenDyslexic Website" to "https://opendyslexic.org/",
                        "Font License (OFL)" to "https://scripts.sil.org/OFL"
                    )
                )
            }

            Spacer(modifier = Modifier.height(40.dp))
        }
    }
}

@Composable
fun AboutSection(title: String, content: String) {
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Text(
            text = title,
            fontWeight = FontWeight.Bold,
            color = MaterialTheme.colorScheme.primary,
            fontSize = 16.sp
        )
        Text(
            text = content,
            color = Color.Gray,
            fontSize = 14.sp
        )
    }
}

@Composable
fun AboutSectionWithLinks(
    title: String,
    content: String,
    links: List<Pair<String, String>> = emptyList()
) {
    val uriHandler = LocalUriHandler.current
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Text(
            text = title,
            fontWeight = FontWeight.Bold,
            color = MaterialTheme.colorScheme.primary,
            fontSize = 16.sp
        )
        Text(
            text = content,
            color = Color.Gray,
            fontSize = 14.sp
        )
        links.forEach { (label, url) ->
            Text(
                text = label,
                color = MaterialTheme.colorScheme.primary,
                fontSize = 14.sp,
                fontWeight = FontWeight.Medium,
                modifier = Modifier.clickable { uriHandler.openUri(url) }
            )
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun BookmarksScreen(navController: NavController, viewModel: VerseSearchViewModel) {
    val bookmarkedVerses by viewModel.bookmarkedVerses.collectAsState()
    val bookmarkedVerseIds by viewModel.bookmarkedVerseIds.collectAsState()
    val listState = rememberLazyListState()

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("Bookmarks", fontWeight = FontWeight.Bold) },
                navigationIcon = {
                    IconButton(onClick = { navController.navigateUp() }) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back")
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = MaterialTheme.colorScheme.background,
                    titleContentColor = MaterialTheme.colorScheme.onBackground,
                    navigationIconContentColor = MaterialTheme.colorScheme.onBackground
                )
            )
        },
        containerColor = MaterialTheme.colorScheme.background
    ) { paddingValues ->
        Box(modifier = Modifier.fillMaxSize().padding(paddingValues)) {
            if (bookmarkedVerses.isEmpty()) {
                EmptyStateView("No Bookmarks", "Saved verses will appear here.")
            } else {
                VerseGestureTip(viewModel)
                LazyColumn(
                    state = listState,
                    contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    items(
                        items = bookmarkedVerses,
                        key = { it.id ?: -1 }
                    ) { verse ->
                        TranslatedVerseRow(
                            verse = verse,
                            viewModel = viewModel,
                            isBookmarked = bookmarkedVerseIds.contains(verse.id ?: -1),
                            onBookmarkToggle = { viewModel.toggleBookmark(verse.id ?: -1) }
                        ) {
                            verse.id?.let { navController.navigate("detail/$it?bookmarks=true") }
                        }
                    }
                }
            }
        }
    }
}

@SuppressLint("UnusedBoxWithConstraintsScope")
@Composable
fun VerticalScrollbar(
    state: LazyGridState,
    modifier: Modifier = Modifier
) {
    val coroutineScope = rememberCoroutineScope()

    BoxWithConstraints(modifier = modifier.width(30.dp)) {
        val maxHeight = constraints.maxHeight.toFloat()
        
        val scrollbarInfo by remember {
            derivedStateOf {
                val layoutInfo = state.layoutInfo
                val totalItems = layoutInfo.totalItemsCount
                if (totalItems == 0) return@derivedStateOf null

                val visibleItemsInfo = layoutInfo.visibleItemsInfo
                if (visibleItemsInfo.isEmpty()) return@derivedStateOf null

                val firstVisibleItem = visibleItemsInfo.first()
                val lastVisibleItem = visibleItemsInfo.last()
                val visibleItemsCount = lastVisibleItem.index - firstVisibleItem.index + 1
                
                // Calculate position more precisely including the partial scroll of the first item
                val firstItemHeight = firstVisibleItem.size.height.toFloat()
                val scrollOffsetFraction = if (firstItemHeight > 0) {
                    state.firstVisibleItemScrollOffset.toFloat() / firstItemHeight
                } else 0f
                
                val scrollPosition = firstVisibleItem.index.toFloat() + scrollOffsetFraction
                val scrollbarHeightFraction = (visibleItemsCount.toFloat() / totalItems).coerceIn(0.1f, 1f)
                val scrollbarTopFraction = (scrollPosition / totalItems).coerceIn(0f, 1f - scrollbarHeightFraction)
                
                Triple(scrollbarHeightFraction, scrollbarTopFraction, totalItems)
            }
        }

        val info = scrollbarInfo ?: return@BoxWithConstraints
        val (heightFraction, topFraction, totalItems) = info

        Box(
            modifier = Modifier
                .fillMaxSize()
                .pointerInput(totalItems) {
                    detectDragGestures { change, _ ->
                        change.consume()
                        val dragY = change.position.y
                        val newScrollFraction = (dragY / maxHeight).coerceIn(0f, 1f)
                        val targetItemIndex = (newScrollFraction * totalItems).toInt()
                        coroutineScope.launch {
                            state.scrollToItem(targetItemIndex.coerceIn(0, totalItems - 1))
                        }
                    }
                }
        ) {
            Box(
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .padding(end = 6.dp)
                    .fillMaxHeight(heightFraction)
                    .fillMaxWidth(0.15f)
                    .graphicsLayer {
                        translationY = topFraction * maxHeight
                    }
                    .clip(RoundedCornerShape(4.dp))
                    .background(Color.Gray.copy(alpha = 0.5f))
            )
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SearchResultsScreen(navController: NavController, viewModel: VerseSearchViewModel, query: String) {
    val bookmarkedVerseIds by viewModel.bookmarkedVerseIds.collectAsState()
    val listState = rememberLazyListState()
    
    val filteredVerses by remember(query) {
        viewModel.getVersesByTopic(query)
    }.collectAsState(initial = emptyList())

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(query, fontWeight = FontWeight.Bold) },
                navigationIcon = {
                    IconButton(onClick = { navController.navigateUp() }) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back")
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = MaterialTheme.colorScheme.background,
                    titleContentColor = MaterialTheme.colorScheme.onBackground,
                    navigationIconContentColor = MaterialTheme.colorScheme.onBackground
                )
            )
        },
        containerColor = MaterialTheme.colorScheme.background
    ) { paddingValues ->
        Box(modifier = Modifier.padding(paddingValues).fillMaxSize()) {
            if (filteredVerses.isEmpty()) {
                EmptyStateView("No Verses Found", "Try a different topic.")
            } else {
                VerseGestureTip(viewModel)
                LazyColumn(
                    state = listState,
                    contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    items(
                        items = filteredVerses,
                        key = { it.id ?: -1 }
                    ) { verse ->
                        TranslatedVerseRow(
                            verse = verse,
                            viewModel = viewModel,
                            isBookmarked = bookmarkedVerseIds.contains(verse.id ?: -1),
                            onBookmarkToggle = { viewModel.toggleBookmark(verse.id ?: -1) }
                        ) {
                            verse.id?.let {
                                navController.navigate("detail/$it?topic=${Uri.encode(query)}")
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun CategoryCard(topic: String, accentColor: Color, onClick: () -> Unit) {
    Card(
        modifier = Modifier
            .fillMaxWidth()
            .height(80.dp)
            .clickable { onClick() },
        shape = RoundedCornerShape(12.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
    ) {
        Row(
            modifier = Modifier
                .fillMaxSize()
                .padding(12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                modifier = Modifier
                    .width(4.dp)
                    .fillMaxHeight()
                    .clip(RoundedCornerShape(2.dp))
                    .background(accentColor)
            )
            
            Spacer(modifier = Modifier.width(12.dp))
            
            Text(
                text = topic,
                fontSize = 16.sp,
                fontWeight = FontWeight.SemiBold,
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f)
            )
            
            Icon(
                imageVector = Icons.Default.ChevronRight,
                contentDescription = null,
                tint = Color.Gray.copy(alpha = 0.5f),
                modifier = Modifier.size(20.dp)
            )
        }
    }
}

@Composable
fun EmptyStateView(title: String, subtitle: String) {
    Column(
        modifier = Modifier.fillMaxSize(),
        verticalArrangement = Arrangement.Center,
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Icon(Icons.Filled.Search, contentDescription = "Search", modifier = Modifier.size(60.dp), tint = Color.Gray)
        Spacer(modifier = Modifier.height(16.dp))
        Text(title, fontSize = 20.sp, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.onBackground)
        Text(subtitle, color = Color.Gray)
    }
}
