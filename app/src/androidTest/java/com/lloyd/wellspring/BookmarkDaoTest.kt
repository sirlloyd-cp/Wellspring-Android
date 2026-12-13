package com.lloyd.wellspring

import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.lloyd.wellspring.data.Bookmark
import com.lloyd.wellspring.data.BookmarkDao
import com.lloyd.wellspring.data.BookmarkDatabase
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import java.io.IOException

@RunWith(AndroidJUnit4::class)
class BookmarkDaoTest {
    private lateinit var bookmarkDao: BookmarkDao
    private lateinit var db: BookmarkDatabase

    @Before
    fun createDb() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        db = Room.inMemoryDatabaseBuilder(context, BookmarkDatabase::class.java).build()
        bookmarkDao = db.bookmarkDao()
    }

    @After
    @Throws(IOException::class)
    fun closeDb() {
        db.close()
    }

    @Test
    @Throws(Exception::class)
    fun writeBookmarkAndReadInList() = runBlocking {
        val bookmark = Bookmark(1)
        bookmarkDao.insertBookmark(bookmark)
        val bookmarkedIds = bookmarkDao.getBookmarkedVerseIds().first()
        assertTrue(bookmarkedIds.contains(1))
    }

    @Test
    @Throws(Exception::class)
    fun deleteBookmarkAndReadInList() = runBlocking {
        val bookmark = Bookmark(1)
        bookmarkDao.insertBookmark(bookmark)
        bookmarkDao.deleteBookmark(bookmark)
        val bookmarkedIds = bookmarkDao.getBookmarkedVerseIds().first()
        assertTrue(bookmarkedIds.isEmpty())
    }
}
