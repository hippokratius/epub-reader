package de.hippokratius.epubreader.data.db

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey

@Entity(tableName = "books", indices = [Index(value = ["identifier"])])
data class BookEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    /** `dc:identifier` aus dem EPUB; leer, wenn das Buch keinen angibt. */
    val identifier: String,
    val title: String,
    val author: String?,
    /** Absoluter Pfad der ins App-Verzeichnis kopierten EPUB-Datei. */
    val filePath: String,
    val coverPath: String?,
    val addedAt: Long,
    val lastOpenedAt: Long,
    /** Gesamtfortschritt 0..1, gespiegelt aus dem Locator für die Bibliotheksliste. */
    val progression: Double = 0.0,
    /** Zuletzt gelesene Stelle als Readium-Locator-JSON. */
    @ColumnInfo(name = "locator_json") val locatorJson: String? = null,
)

@Entity(
    tableName = "bookmarks",
    foreignKeys = [
        ForeignKey(
            entity = BookEntity::class,
            parentColumns = ["id"],
            childColumns = ["bookId"],
            onDelete = ForeignKey.CASCADE,
        ),
    ],
    indices = [Index(value = ["bookId"])],
)
data class BookmarkEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val bookId: Long,
    @ColumnInfo(name = "locator_json") val locatorJson: String,
    val chapterTitle: String?,
    val snippet: String?,
    /** Gesamtfortschritt 0..1, damit die Liste ohne Locator-Parsing sortiert werden kann. */
    val progression: Double,
    val createdAt: Long,
)
