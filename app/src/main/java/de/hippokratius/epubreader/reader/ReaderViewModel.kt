package de.hippokratius.epubreader.reader

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import de.hippokratius.epubreader.app
import de.hippokratius.epubreader.data.BookRepository
import de.hippokratius.epubreader.data.db.BookmarkEntity
import de.hippokratius.epubreader.readium.Readium
import java.io.File
import kotlin.math.abs
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.FlowPreview
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.debounce
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import org.readium.r2.navigator.epub.EpubPreferences
import org.readium.r2.shared.publication.Link
import org.readium.r2.shared.publication.Locator
import org.readium.r2.shared.publication.Publication
import org.readium.r2.shared.publication.services.locateProgression
import org.readium.r2.shared.publication.services.search.SearchIterator
import org.readium.r2.shared.publication.services.search.search
import org.readium.r2.shared.util.getOrElse
import timber.log.Timber

/**
 * Hält Publication, Leseposition und Lesezeichen für genau ein Buch.
 *
 * Die [Publication] liegt bewusst hier und nicht in der Activity: Sie muss geöffnet sein, bevor die
 * `FragmentFactory` von Readium gebaut werden kann, und sie muss zuverlässig geschlossen werden.
 */
@OptIn(FlowPreview::class)
class ReaderViewModel(application: Application) : AndroidViewModel(application) {

    private val repository: BookRepository = application.app.bookRepository
    private val readium: Readium = application.app.readium
    private val preferencesStore = application.app.readerPreferences

    private val _state = MutableStateFlow<ReaderState>(ReaderState.Loading)
    val state: StateFlow<ReaderState> = _state.asStateFlow()

    private val _currentLocator = MutableStateFlow<Locator?>(null)
    val currentLocator: StateFlow<Locator?> = _currentLocator.asStateFlow()

    private val _chromeVisible = MutableStateFlow(false)
    val chromeVisible: StateFlow<Boolean> = _chromeVisible.asStateFlow()

    private val _openSheet = MutableStateFlow<ReaderSheet?>(null)
    val openSheet: StateFlow<ReaderSheet?> = _openSheet.asStateFlow()

    private val _preferences = MutableStateFlow(EpubPreferences())
    val preferences: StateFlow<EpubPreferences> = _preferences.asStateFlow()

    private val _search = MutableStateFlow(SearchState())
    val search: StateFlow<SearchState> = _search.asStateFlow()

    private var bookId: Long = 0
    private var publication: Publication? = null
    private var searchIterator: SearchIterator? = null
    private var searchJob: Job? = null

    private val _bookmarks = MutableStateFlow<List<BookmarkEntity>>(emptyList())
    val bookmarks: StateFlow<List<BookmarkEntity>> = _bookmarks.asStateFlow()

    /** True, sobald an der aktuellen Stelle bereits ein Lesezeichen liegt. */
    val bookmarkedHere: StateFlow<Boolean> =
        combine(_bookmarks, _currentLocator) { marks, locator ->
            locator != null && marks.any { it.matches(locator) }
        }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), false)

    fun load(bookId: Long) {
        if (this.bookId == bookId && _state.value !is ReaderState.Loading) return
        this.bookId = bookId

        viewModelScope.launch {
            val book = repository.findBook(bookId)
            if (book == null) {
                _state.value = ReaderState.Failed(Readium.OpenFailure.Unreadable)
                return@launch
            }

            _preferences.value = preferencesStore.preferences.first()

            when (val opened = readium.openPublication(File(book.filePath))) {
                is Readium.OpenResult.Failure -> {
                    _state.value = ReaderState.Failed(opened.reason)
                }

                is Readium.OpenResult.Success -> {
                    publication = opened.publication
                    val restored = BookRepository.parseLocator(book.locatorJson)
                    _currentLocator.value = restored
                    _state.value = ReaderState.Ready(
                        publication = opened.publication,
                        title = book.title,
                        initialLocator = restored,
                    )
                    repository.markOpened(bookId)
                }
            }
        }

        viewModelScope.launch {
            repository.observeBookmarks(bookId).collect { _bookmarks.value = it }
        }
    }

    // ------------------------------------------------------------- Position

    init {
        // Beim Scrollen feuert der Navigator sehr häufig. Die Anzeige folgt sofort, geschrieben
        // wird erst, wenn die Position kurz ruhig bleibt.
        viewModelScope.launch {
            _currentLocator
                .filterNotNull()
                .debounce(POSITION_WRITE_DELAY_MS)
                .collect { repository.savePosition(bookId, it) }
        }
    }

    /** Wird bei jeder Positionsänderung des Navigators aufgerufen. */
    fun onLocatorChanged(locator: Locator) {
        _currentLocator.value = locator
    }

    /** Letzter Schreibvorgang beim Verlassen des Readers, unabhängig vom Lebenszyklus der UI. */
    fun persistPosition() {
        val locator = _currentLocator.value ?: return
        val id = bookId
        // Absichtlich im Application-Scope: viewModelScope ist beim Schließen schon abgebrochen.
        getApplication<Application>().app.applicationScope.launch {
            repository.savePosition(id, locator)
        }
    }

    // ------------------------------------------------------------ Bedienung

    fun toggleChrome() {
        _chromeVisible.value = !_chromeVisible.value
    }

    fun hideChrome() {
        _chromeVisible.value = false
    }

    fun openSheet(sheet: ReaderSheet) {
        _openSheet.value = sheet
    }

    fun closeSheet() {
        _openSheet.value = null
    }

    // ----------------------------------------------------------- Lesezeichen

    fun toggleBookmark() {
        val locator = _currentLocator.value ?: return
        viewModelScope.launch {
            val existing = _bookmarks.value.firstOrNull { it.matches(locator) }
            if (existing != null) {
                repository.deleteBookmark(existing.id)
            } else {
                repository.addBookmark(
                    bookId = bookId,
                    locator = locator,
                    chapterTitle = publication?.chapterTitleFor(locator),
                )
            }
        }
    }

    fun deleteBookmark(id: Long) {
        viewModelScope.launch { repository.deleteBookmark(id) }
    }

    // --------------------------------------------------------- Einstellungen

    fun updatePreferences(preferences: EpubPreferences) {
        _preferences.value = preferences
        viewModelScope.launch { preferencesStore.save(preferences) }
    }

    fun resetPreferences() {
        viewModelScope.launch {
            preferencesStore.reset()
            _preferences.value = preferencesStore.preferences.first()
        }
    }

    // ------------------------------------------------------------- Suche

    fun search(query: String) {
        searchJob?.cancel()
        searchIterator?.close()
        searchIterator = null

        val trimmed = query.trim()
        if (trimmed.isEmpty()) {
            _search.value = SearchState()
            return
        }

        val publication = publication ?: return
        _search.value = SearchState(query = trimmed, loading = true)

        searchJob = viewModelScope.launch {
            val iterator = publication.search(trimmed)
            if (iterator == null) {
                _search.value = SearchState(query = trimmed, failed = true)
                return@launch
            }
            searchIterator = iterator
            loadMoreResults(firstPage = true)
        }
    }

    fun loadMoreSearchResults() {
        if (_search.value.loading || _search.value.exhausted) return
        searchJob = viewModelScope.launch { loadMoreResults(firstPage = false) }
    }

    private suspend fun loadMoreResults(firstPage: Boolean) {
        val iterator = searchIterator ?: return
        _search.update { it.copy(loading = true) }

        val page = iterator.next().getOrElse {
            Timber.w("Suche fehlgeschlagen: %s", it)
            _search.update { state -> state.copy(loading = false, failed = true) }
            return
        }

        // `null` ist Readiums Signal für „keine weiteren Seiten“. Eine leere, aber vorhandene Seite
        // bedeutet nur, dass in dieser Ressource nichts stand — danach kann noch etwas kommen.
        if (page == null) {
            _search.update { it.copy(loading = false, exhausted = true) }
            return
        }

        _search.update { state ->
            state.copy(
                results = if (firstPage) page.locators else state.results + page.locators,
                loading = false,
            )
        }

        // Leere Zwischenseiten würden sonst als „keine Treffer“ erscheinen; also gleich weiterlesen.
        if (page.locators.isEmpty()) {
            loadMoreResults(firstPage = false)
        }
    }

    fun clearSearch() {
        searchJob?.cancel()
        searchIterator?.close()
        searchIterator = null
        _search.value = SearchState()
    }

    // ------------------------------------------------------------ Navigation

    /**
     * Löst einen Gesamtfortschritt in eine echte Stelle auf. Den Locator dafür selbst
     * zusammenzubauen würde nicht reichen — der Sprung muss die Kapitelgrenzen kennen, und die
     * kennt nur der Positions-Service der Publication.
     */
    fun seekTo(fraction: Float, onResolved: (Locator) -> Unit) {
        val publication = publication ?: return
        viewModelScope.launch {
            publication.locateProgression(fraction.toDouble().coerceIn(0.0, 1.0))
                ?.let(onResolved)
        }
    }

    fun tableOfContents(): List<Link> = publication?.tocOrReadingOrder().orEmpty()

    override fun onCleared() {
        super.onCleared()
        searchIterator?.close()
        publication?.close()
        publication = null
    }

    private companion object {
        /**
         * Zwei Positionen gelten als dieselbe Stelle, wenn sie im selben Kapitel liegen und sich im
         * Fortschritt kaum unterscheiden. Ohne diese Toleranz würde das Lesezeichen-Symbol beim
         * kleinsten Scrollen wieder auf „nicht gesetzt“ springen.
         */
        const val SAME_POSITION_TOLERANCE = 0.0005

        const val POSITION_WRITE_DELAY_MS = 600L

        fun BookmarkEntity.matches(locator: Locator): Boolean {
            val own = BookRepository.parseLocator(locatorJson) ?: return false
            if (own.href != locator.href) return false
            val a = own.locations.totalProgression ?: return false
            val b = locator.locations.totalProgression ?: return false
            return abs(a - b) < SAME_POSITION_TOLERANCE
        }
    }
}

sealed interface ReaderState {
    data object Loading : ReaderState

    data class Ready(
        val publication: Publication,
        val title: String,
        val initialLocator: Locator?,
    ) : ReaderState

    data class Failed(val reason: Readium.OpenFailure) : ReaderState
}

enum class ReaderSheet { TableOfContents, Bookmarks, Search, Settings }

data class SearchState(
    val query: String = "",
    val results: List<Locator> = emptyList(),
    val loading: Boolean = false,
    val exhausted: Boolean = false,
    val failed: Boolean = false,
)
