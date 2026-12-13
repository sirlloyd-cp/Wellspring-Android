package com.lloyd.wellspring

import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.lloyd.wellspring.data.ApiBibleCache
import com.lloyd.wellspring.data.ApiVerseCache
import com.lloyd.wellspring.data.CacheDao
import com.lloyd.wellspring.data.CacheDatabase
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import java.io.IOException

@RunWith(AndroidJUnit4::class)
class CacheDaoTest {
    private lateinit var cacheDao: CacheDao
    private lateinit var db: CacheDatabase

    @Before
    fun createDb() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        db = Room.inMemoryDatabaseBuilder(context, CacheDatabase::class.java).build()
        cacheDao = db.cacheDao()
    }

    @After
    @Throws(IOException::class)
    fun closeDb() {
        db.close()
    }

    @Test
    @Throws(Exception::class)
    fun insertAndGetBibles() = runBlocking {
        val bibles = listOf(
            ApiBibleCache("1", "Bible 1", "B1", "English"),
            ApiBibleCache("2", "Bible 2", "B2", "Spanish")
        )
        cacheDao.insertBibles(bibles)
        val result = cacheDao.getAllBibles()
        assertEquals(2, result.size)
        assertEquals("Bible 1", result.find { it.id == "1" }?.name)
    }

    @Test
    @Throws(Exception::class)
    fun clearBibles() = runBlocking {
        val bibles = listOf(ApiBibleCache("1", "Bible 1", "B1", "English"))
        cacheDao.insertBibles(bibles)
        cacheDao.clearBibles()
        val result = cacheDao.getAllBibles()
        assertEquals(0, result.size)
    }

    @Test
    @Throws(Exception::class)
    fun insertAndGetVerse() = runBlocking {
        val verse = ApiVerseCache("bible_id", 123, "Verse text")
        cacheDao.insertVerse(verse)
        val text = cacheDao.getVerseText("bible_id", 123)
        assertEquals("Verse text", text)
    }

    @Test
    @Throws(Exception::class)
    fun getNonExistentVerse() = runBlocking {
        val text = cacheDao.getVerseText("unknown", 999)
        assertNull(text)
    }

    @Test
    @Throws(Exception::class)
    fun clearVerses() = runBlocking {
        cacheDao.insertVerse(ApiVerseCache("b1", 1, "text"))
        cacheDao.clearVerses()
        val text = cacheDao.getVerseText("b1", 1)
        assertNull(text)
    }
}
