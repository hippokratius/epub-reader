package de.hippokratius.epubreader.data

import android.content.Context
import android.graphics.Bitmap
import android.net.Uri
import de.hippokratius.epubreader.data.db.BookDao
import de.hippokratius.epubreader.data.db.BookEntity
import de.hippokratius.epubreader.data.db.BookmarkDao
import de.hippokratius.epubreader.data.db.BookmarkEntity
import de.hippokratius.epubreader.readium.Readium
import java.io.File
import java.io.IOException
import java.util.UUID
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.withContext
import org.json.JSONException
import org.json.JSONObject
import org.readium.r2.shared.publication.Locator
import org.readium.r2.shared.publication.services.cover
import timber.log.Timber

class BookRepository(
    context: Context,
    private val bookDao: BookDao,
    private val bookmarkDao: BookmarkDao,
    private val readium: Readium,
) {

    private val appContext = context.applicationContext
    private val booksDir = File(appContext.filesDir, "books")
    private val coversDir = File(appContext.filesDir, "covers")

    fun observeBooks(): Flow<List<BookEntity>> = bookDao.observeAll()

    suspend fun findBook(id: Long): BookEntity? = bookDao.findById(id)

    fun observeBookmarks(bookId: Long): Flow<List<BookmarkEntity>> =
        bookmarkDao.observeForBook(bookId)

    // ---------------------------------------------------------------- Import

    /**
     * Kopiert das EPUB in den App-Speicher und legt es mit seinen Metadaten in der Bibliothek ab.
     *
     * Die Kopie ist nötig, weil SAF-URIs einen Geräteneustart oder das Verschieben der Quelldatei
     * nicht überleben — die Bibliothek würde sonst auf tote Verweise zeigen.
     */
    suspend fun importBook(uri: Uri): ImportResult = withContext(Dispatchers.IO) {
        booksDir.mkdirs()
        val target = File(booksDir, "${UUID.randomUUID()}.epub")

        try {
            appContext.contentResolver.openInputStream(uri)?.use { input ->
                target.outputStream().use { output -> input.copyTo(output) }
            } ?: return@withContext ImportResult.Failure(ImportError.CopyFailed)
        } catch (e: IOException) {
            Timber.w(e, "EPUB konnte nicht kopiert werden")
            target.delete()
            return@withContext ImportResult.Failure(ImportError.CopyFailed)
        }

        when (val opened = readium.openPublication(target)) {
            is Readium.OpenResult.Failure -> {
                target.delete()
                ImportResult.Failure(
                    when (opened.reason) {
                        Readium.OpenFailure.DrmProtected -> ImportError.DrmProtected
                        Readium.OpenFailure.NotAnEpub -> ImportError.NotAnEpub
                        Readium.OpenFailure.Unreadable -> ImportError.CopyFailed
                    },
                )
            }

            is Readium.OpenResult.Success -> {
                val publication = opened.publication
                try {
                    val identifier = publication.metadata.identifier.orEmpty()
                    val existing = identifier
                        .takeIf { it.isNotEmpty() }
                        ?.let { bookDao.findByIdentifier(it) }

                    if (existing != null && File(existing.filePath).exists()) {
                        target.delete()
                        return@withContext ImportResult.AlreadyPresent(existing.id)
                    }

                    val now = System.currentTimeMillis()
                    val id = bookDao.insert(
                        BookEntity(
                            identifier = identifier,
                            title = publication.metadata.title
                                ?: target.nameWithoutExtension,
                            author = publication.metadata.authors
                                .map { it.name }
                                .filter { it.isNotBlank() }
                                .takeIf { it.isNotEmpty() }
                                ?.joinToString(", "),
                            filePath = target.absolutePath,
                            coverPath = saveCover(publication.cover()),
                            addedAt = now,
                            lastOpenedAt = 0L,
                        ),
                    )
                    ImportResult.Success(id)
                } finally {
                    publication.close()
                }
            }
        }
    }

    private fun saveCover(bitmap: Bitmap?): String? {
        if (bitmap == null) return null
        coversDir.mkdirs()
        val file = File(coversDir, "${UUID.randomUUID()}.png")
        return try {
            file.outputStream().use { bitmap.compress(Bitmap.CompressFormat.PNG, 100, it) }
            file.absolutePath
        } catch (e: IOException) {
            Timber.w(e, "Cover konnte nicht gespeichert werden")
            file.delete()
            null
        }
    }

    suspend fun deleteBook(book: BookEntity) = withContext(Dispatchers.IO) {
        bookDao.delete(book)
        File(book.filePath).delete()
        book.coverPath?.let { File(it).delete() }
    }

    // -------------------------------------------------------------- Position

    /** Merkt sich die aktuelle Lesestelle; wird beim Lesen laufend aufgerufen. */
    suspend fun savePosition(bookId: Long, locator: Locator) {
        bookDao.updatePosition(
            id = bookId,
            locatorJson = locator.toJSON().toString(),
            progression = locator.locations.totalProgression ?: 0.0,
            timestamp = System.currentTimeMillis(),
        )
    }

    suspend fun markOpened(bookId: Long) {
        bookDao.touch(bookId, System.currentTimeMillis())
    }

    // ------------------------------------------------------------ Lesezeichen

    suspend fun addBookmark(bookId: Long, locator: Locator, chapterTitle: String?): Long =
        bookmarkDao.insert(
            BookmarkEntity(
                bookId = bookId,
                locatorJson = locator.toJSON().toString(),
                chapterTitle = chapterTitle,
                snippet = locator.text.highlight?.takeIf { it.isNotBlank() }
                    ?: locator.text.before?.takeIf { it.isNotBlank() }
                    ?: locator.text.after?.takeIf { it.isNotBlank() },
                progression = locator.locations.totalProgression ?: 0.0,
                createdAt = System.currentTimeMillis(),
            ),
        )

    suspend fun deleteBookmark(id: Long) = bookmarkDao.deleteById(id)

    companion object {
        /**
         * Wandelt gespeichertes Locator-JSON zurück. Gibt `null` zurück, wenn der Eintrag aus einer
         * früheren Version stammt und nicht mehr gelesen werden kann — dann startet das Buch eben
         * von vorn, statt abzustürzen.
         */
        fun parseLocator(json: String?): Locator? {
            if (json.isNullOrBlank()) return null
            return try {
                Locator.fromJSON(JSONObject(json))
            } catch (e: JSONException) {
                Timber.w(e, "Locator konnte nicht gelesen werden")
                null
            }
        }
    }
}

sealed interface ImportResult {
    data class Success(val bookId: Long) : ImportResult

    data class AlreadyPresent(val bookId: Long) : ImportResult

    data class Failure(val error: ImportError) : ImportResult
}

enum class ImportError { NotAnEpub, DrmProtected, CopyFailed }
