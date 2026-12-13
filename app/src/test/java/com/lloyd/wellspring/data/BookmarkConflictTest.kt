package com.lloyd.wellspring.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class BookmarkConflictTest {
    private val removal = SyncedBookmark("account", 7, false, 10L, "removal")

    @Test
    fun importDoesNotReviveADeletedBookmark() {
        val imported = removal.copy(saved = true, editedAt = 20L, pending = true, importOnly = true)
        assertEquals(removal, imported.cloudWinner(removal))
        assertTrue(imported.cloudWinner(null).saved)
    }

    @Test
    fun oldOfflineEditDoesNotClobberNewerCloudEdit() {
        val offlineAddition = removal.copy(saved = true, editedAt = 9L, pending = true)
        assertEquals(removal, offlineAddition.cloudWinner(removal))
    }

    @Test
    fun explicitAdditionCanRestoreADeletedBookmarkAndRetrySafely() {
        val addition = removal.copy(saved = true, editedAt = 20L, editId = "addition", pending = true)
        val uploaded = addition.cloudWinner(removal)
        assertTrue(uploaded.saved)
        assertFalse(uploaded.pending)
        assertEquals(uploaded, addition.cloudWinner(uploaded))
    }
}
