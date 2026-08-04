package de.hippokratius.epubreader.data.db

import androidx.room.Dao
import androidx.room.Delete
import androidx.room.Insert
import androidx.room.Query
import androidx.room.Update
import kotlinx.coroutines.flow.Flow

@Dao
interface BookDao {

    @Query("SELECT * FROM books ORDER BY lastOpenedAt DESC, addedAt DESC")
    fun observeAll(): Flow<List<BookEntity>>

    @Query("SELECT * FROM books WHERE id = :id")
    suspend fun findById(id: Long): BookEntity?

    @Query("SELECT * FROM books WHERE identifier = :identifier AND identifier != '' LIMIT 1")
    suspend fun findByIdentifier(identifier: String): BookEntity?

    @Insert
    suspend fun insert(book: BookEntity): Long

    @Update
    suspend fun update(book: BookEntity)

    @Delete
    suspend fun delete(book: BookEntity)

    /** Position und Fortschritt sind das Einzige, was beim Lesen laufend geschrieben wird. */
    @Query(
        "UPDATE books SET locator_json = :locatorJson, progression = :progression, " +
            "lastOpenedAt = :timestamp WHERE id = :id",
    )
    suspend fun updatePosition(id: Long, locatorJson: String, progression: Double, timestamp: Long)

    @Query("UPDATE books SET lastOpenedAt = :timestamp WHERE id = :id")
    suspend fun touch(id: Long, timestamp: Long)
}

@Dao
interface BookmarkDao {

    @Query("SELECT * FROM bookmarks WHERE bookId = :bookId ORDER BY progression ASC, createdAt ASC")
    fun observeForBook(bookId: Long): Flow<List<BookmarkEntity>>

    @Insert
    suspend fun insert(bookmark: BookmarkEntity): Long

    @Query("DELETE FROM bookmarks WHERE id = :id")
    suspend fun deleteById(id: Long)

    @Query("SELECT COUNT(*) FROM bookmarks WHERE bookId = :bookId")
    suspend fun countForBook(bookId: Long): Int
}
