package com.lloyd.wellspring.data

import android.content.Context
import android.content.SharedPreferences
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.mockito.Mock
import org.mockito.Mockito.`when`
import org.mockito.MockitoAnnotations
import org.mockito.kotlin.any
import org.mockito.kotlin.mock
import org.mockito.kotlin.verify

class UserPreferencesRepositoryTest {

    @Mock
    private lateinit var context: Context

    @Mock
    private lateinit var sharedPreferences: SharedPreferences

    @Mock
    private lateinit var editor: SharedPreferences.Editor

    private lateinit var repository: UserPreferencesRepository

    @Before
    fun setUp() {
        MockitoAnnotations.openMocks(this)
        `when`(context.getSharedPreferences("user_prefs", Context.MODE_PRIVATE)).thenReturn(sharedPreferences)
        `when`(sharedPreferences.edit()).thenReturn(editor)
        `when`(editor.putBoolean(any(), any())).thenReturn(editor)
        `when`(editor.putInt(any(), any())).thenReturn(editor)
        `when`(editor.putString(any(), any())).thenReturn(editor)
        `when`(editor.putLong(any(), any())).thenReturn(editor)

        // Default values for flow initialization
        `when`(sharedPreferences.getBoolean("is_shuffled", false)).thenReturn(false)
        `when`(sharedPreferences.getLong("shuffle_seed", 0L)).thenReturn(0L)
        `when`(sharedPreferences.getString("app_theme", AppTheme.SYSTEM.name)).thenReturn(AppTheme.SYSTEM.name)
        `when`(sharedPreferences.getString("whats_new_version_seen", "")).thenReturn("")
        `when`(sharedPreferences.getInt("bookmark_count", 0)).thenReturn(0)
        `when`(sharedPreferences.getBoolean("has_rated", false)).thenReturn(false)

        repository = UserPreferencesRepository(context)
    }

    @Test
    fun testIncrementBookmarkCount() {
        assertEquals(0, repository.bookmarkCount.value)
        repository.incrementBookmarkCount()
        assertEquals(1, repository.bookmarkCount.value)
        verify(editor).putInt("bookmark_count", 1)
        verify(editor).apply()
    }

    @Test
    fun testSetHasRated() {
        assertFalse(repository.hasRated.value)
        repository.setHasRated(true)
        assertTrue(repository.hasRated.value)
        verify(editor).putBoolean("has_rated", true)
        verify(editor).apply()
    }
}
