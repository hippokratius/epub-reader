package de.hippokratius.epubreader

import android.app.Application
import android.content.Context
import de.hippokratius.epubreader.data.BookRepository
import de.hippokratius.epubreader.data.ReaderPreferencesStore
import de.hippokratius.epubreader.data.db.AppDatabase
import de.hippokratius.epubreader.readium.Readium
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import timber.log.Timber

/**
 * Die App ist klein genug, dass ein Service-Locator hier ehrlicher ist als ein DI-Framework.
 */
class EpubReaderApp : Application() {

    /** Für Schreibvorgänge, die einen ViewModel-Scope überleben müssen — etwa die Leseposition. */
    val applicationScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    val readium: Readium by lazy { Readium(this) }

    private val database: AppDatabase by lazy { AppDatabase.create(this) }

    val bookRepository: BookRepository by lazy {
        BookRepository(
            context = this,
            bookDao = database.bookDao(),
            bookmarkDao = database.bookmarkDao(),
            readium = readium,
        )
    }

    val readerPreferences: ReaderPreferencesStore by lazy { ReaderPreferencesStore(this) }

    override fun onCreate() {
        super.onCreate()
        if (BuildConfig.DEBUG) {
            Timber.plant(Timber.DebugTree())
        }
    }
}

val Context.app: EpubReaderApp
    get() = applicationContext as EpubReaderApp
