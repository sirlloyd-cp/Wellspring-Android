package com.lloyd.wellspring.data

import android.content.Context
import androidx.core.content.edit
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * Repository class for managing user interface preferences, such as category shuffling.
 *
 * @param context Application context used for SharedPreferences access.
 */
class UserPreferencesRepository(context: Context) {
    private val prefs = context.getSharedPreferences("user_prefs", Context.MODE_PRIVATE)

    private val _isShuffled = MutableStateFlow(prefs.getBoolean(KEY_IS_SHUFFLED, false))
    
    /**
     * A [StateFlow] indicating whether categories should be shuffled on the categories screen.
     */
    val isShuffled: StateFlow<Boolean> = _isShuffled.asStateFlow()

    private val _shuffleSeed = MutableStateFlow(prefs.getLong(KEY_SHUFFLE_SEED, 0L))
    
    /**
     * A [StateFlow] containing the current random seed used for shuffling.
     */
    val shuffleSeed: StateFlow<Long> = _shuffleSeed.asStateFlow()

    private val _appTheme = MutableStateFlow(
        AppTheme.valueOf(prefs.getString(KEY_APP_THEME, AppTheme.SYSTEM.name) ?: AppTheme.SYSTEM.name),
    )

    /**
     * A [StateFlow] containing the current app theme preference.
     */
    val appTheme: StateFlow<AppTheme> = _appTheme.asStateFlow()

    private val _useOpenDyslexic = MutableStateFlow(prefs.getBoolean(KEY_USE_OPEN_DYSLEXIC, false))

    /**
     * A [StateFlow] indicating whether the OpenDyslexic font should be used.
     */
    val useOpenDyslexic: StateFlow<Boolean> = _useOpenDyslexic.asStateFlow()

    private val _whatsNewVersionSeen = MutableStateFlow(prefs.getString(KEY_WHATS_NEW_SEEN, "") ?: "")

    /**
     * A [StateFlow] containing the app version for which the user has already seen the
     * "What's New" screen. Empty if it has never been shown.
     */
    val whatsNewVersionSeen: StateFlow<String> = _whatsNewVersionSeen.asStateFlow()

    private val _hasSeenVerseGestureTip = MutableStateFlow(prefs.getBoolean(KEY_VERSE_GESTURE_TIP_SEEN, false))
    val hasSeenVerseGestureTip: StateFlow<Boolean> = _hasSeenVerseGestureTip.asStateFlow()

    /**
     * Sets whether category shuffling is enabled and persists the setting.
     */
    fun setShuffled(shuffled: Boolean) {
        _isShuffled.value = shuffled
        prefs.edit { putBoolean(KEY_IS_SHUFFLED, shuffled) }
    }

    /**
     * Updates the shuffle seed and persists it. Changing the seed triggers a reshuffle
     * on the categories screen.
     */
    fun setShuffleSeed(seed: Long) {
        _shuffleSeed.value = seed
        prefs.edit { putLong(KEY_SHUFFLE_SEED, seed) }
    }

    /**
     * Sets the app theme preference and persists it.
     */
    fun setAppTheme(theme: AppTheme) {
        _appTheme.value = theme
        prefs.edit { putString(KEY_APP_THEME, theme.name) }
    }

    /**
     * Sets whether the OpenDyslexic font should be used and persists the setting.
     */
    fun setUseOpenDyslexic(use: Boolean) {
        _useOpenDyslexic.value = use
        prefs.edit { putBoolean(KEY_USE_OPEN_DYSLEXIC, use) }
    }

    /**
     * Records the app version for which the user has seen the "What's New" screen and persists it.
     */
    fun setWhatsNewVersionSeen(version: String) {
        _whatsNewVersionSeen.value = version
        prefs.edit { putString(KEY_WHATS_NEW_SEEN, version) }
    }

    fun markVerseGestureTipSeen() {
        _hasSeenVerseGestureTip.value = true
        prefs.edit { putBoolean(KEY_VERSE_GESTURE_TIP_SEEN, true) }
    }

    companion object {
        private const val KEY_IS_SHUFFLED = "is_shuffled"
        private const val KEY_SHUFFLE_SEED = "shuffle_seed"
        private const val KEY_APP_THEME = "app_theme"
        private const val KEY_USE_OPEN_DYSLEXIC = "use_open_dyslexic"
        private const val KEY_WHATS_NEW_SEEN = "whats_new_version_seen"
        private const val KEY_VERSE_GESTURE_TIP_SEEN = "verse_gesture_tip_seen"
    }
}
