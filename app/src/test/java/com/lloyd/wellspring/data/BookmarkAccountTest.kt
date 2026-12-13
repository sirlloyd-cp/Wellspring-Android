package com.lloyd.wellspring.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class BookmarkAccountTest {
    @Test
    fun signOutKeepsTheSameLocalBookmarkList() {
        val account = BookmarkAccount("first", "first@example.com", verified = true)
        assertEquals("first", account.localBookmarkOwner(null))
        assertEquals("first", (null as BookmarkAccount?).localBookmarkOwner("first"))
    }

    @Test
    fun signedInAccountUsesItsOwnListInsteadOfTheRetainedList() {
        val account = BookmarkAccount("second", "second@example.com", verified = true)
        assertEquals("second", account.localBookmarkOwner("first"))
    }

    @Test
    fun unverifiedAccountUsesGuestBookmarksInsteadOfTheRetainedList() {
        val account = BookmarkAccount("second", "second@example.com", verified = false)
        assertNull(account.localBookmarkOwner("first"))
    }

    @Test
    fun guestWithoutARetainedAccountUsesGuestBookmarks() {
        val account: BookmarkAccount? = null
        assertNull(account.localBookmarkOwner(null))
    }
}
