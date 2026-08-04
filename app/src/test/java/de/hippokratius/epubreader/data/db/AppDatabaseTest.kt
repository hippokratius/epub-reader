package de.hippokratius.epubreader.data.db

import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class AppDatabaseTest {

    private lateinit var database: AppDatabase
    private lateinit var bookDao: BookDao
    private lateinit var bookmarkDao: BookmarkDao

    @Before
    fun setUp() {
        database = Room.inMemoryDatabaseBuilder(
            ApplicationProvider.getApplicationContext(),
            AppDatabase::class.java,
        ).build()
        bookDao = database.bookDao()
        bookmarkDao = database.bookmarkDao()
    }

    @After
    fun tearDown() {
        database.close()
    }

    @Test
    fun `Leseposition wird ueberschrieben statt dupliziert`() = runTest {
        val id = bookDao.insert(book())

        bookDao.updatePosition(id, """{"href":"/ch1.xhtml"}""", progression = 0.1, timestamp = 10)
        bookDao.updatePosition(id, """{"href":"/ch5.xhtml"}""", progression = 0.5, timestamp = 20)

        val stored = requireNotNull(bookDao.findById(id))
        assertEquals("""{"href":"/ch5.xhtml"}""", stored.locatorJson)
        assertEquals(0.5, stored.progression, 0.0001)
        assertEquals(20L, stored.lastOpenedAt)
        assertEquals(1, bookDao.observeAll().first().size)
    }

    @Test
    fun `neu importiertes Buch hat noch keine Position`() = runTest {
        val id = bookDao.insert(book())

        assertNull(requireNotNull(bookDao.findById(id)).locatorJson)
        assertEquals(0.0, requireNotNull(bookDao.findById(id)).progression, 0.0001)
    }

    @Test
    fun `Lesezeichen kommen nach Fortschritt sortiert zurueck`() = runTest {
        val id = bookDao.insert(book())

        bookmarkDao.insert(bookmark(id, progression = 0.8, createdAt = 1))
        bookmarkDao.insert(bookmark(id, progression = 0.2, createdAt = 2))
        bookmarkDao.insert(bookmark(id, progression = 0.5, createdAt = 3))

        val progressions = bookmarkDao.observeForBook(id).first().map { it.progression }
        assertEquals(listOf(0.2, 0.5, 0.8), progressions)
    }

    @Test
    fun `Lesezeichen gehoeren nur zu ihrem Buch`() = runTest {
        val first = bookDao.insert(book(identifier = "urn:isbn:1"))
        val second = bookDao.insert(book(identifier = "urn:isbn:2"))

        bookmarkDao.insert(bookmark(first, progression = 0.3, createdAt = 1))
        bookmarkDao.insert(bookmark(second, progression = 0.4, createdAt = 2))

        assertEquals(1, bookmarkDao.countForBook(first))
        assertEquals(1, bookmarkDao.countForBook(second))
    }

    @Test
    fun `Loeschen eines Buchs raeumt seine Lesezeichen mit ab`() = runTest {
        val id = bookDao.insert(book())
        bookmarkDao.insert(bookmark(id, progression = 0.3, createdAt = 1))
        bookmarkDao.insert(bookmark(id, progression = 0.6, createdAt = 2))

        bookDao.delete(requireNotNull(bookDao.findById(id)))

        assertEquals(0, bookmarkDao.countForBook(id))
    }

    @Test
    fun `Dublettenerkennung ignoriert Buecher ohne Identifier`() = runTest {
        bookDao.insert(book(identifier = ""))

        assertNull(bookDao.findByIdentifier(""))
    }

    private fun book(identifier: String = "urn:uuid:test") = BookEntity(
        identifier = identifier,
        title = "Ein Testbuch",
        author = "A. Autorin",
        filePath = "/tmp/test.epub",
        coverPath = null,
        addedAt = 0L,
        lastOpenedAt = 0L,
    )

    private fun bookmark(bookId: Long, progression: Double, createdAt: Long) = BookmarkEntity(
        bookId = bookId,
        locatorJson = """{"href":"/ch1.xhtml"}""",
        chapterTitle = "Kapitel 1",
        snippet = null,
        progression = progression,
        createdAt = createdAt,
    )
}
