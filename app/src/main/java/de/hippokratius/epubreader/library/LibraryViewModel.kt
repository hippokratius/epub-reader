package de.hippokratius.epubreader.library

import android.app.Application
import android.net.Uri
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import de.hippokratius.epubreader.app
import de.hippokratius.epubreader.data.ImportError
import de.hippokratius.epubreader.data.ImportResult
import de.hippokratius.epubreader.data.db.BookEntity
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

class LibraryViewModel(application: Application) : AndroidViewModel(application) {

    private val repository = application.app.bookRepository

    val books: StateFlow<LibraryState> = repository.observeBooks()
        .map { LibraryState.Loaded(it) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), LibraryState.Loading)

    private val _importing = MutableStateFlow(false)
    val importing: StateFlow<Boolean> = _importing.asStateFlow()

    private val _message = MutableStateFlow<LibraryMessage?>(null)
    val message: StateFlow<LibraryMessage?> = _message.asStateFlow()

    fun import(uri: Uri) {
        if (_importing.value) return
        _importing.value = true
        viewModelScope.launch {
            when (val result = repository.importBook(uri)) {
                is ImportResult.Success -> Unit
                is ImportResult.AlreadyPresent ->
                    _message.value = LibraryMessage.AlreadyPresent

                is ImportResult.Failure ->
                    _message.value = LibraryMessage.ImportFailed(result.error)
            }
            _importing.value = false
        }
    }

    fun delete(book: BookEntity) {
        viewModelScope.launch { repository.deleteBook(book) }
    }

    fun consumeMessage() {
        _message.value = null
    }
}

sealed interface LibraryState {
    data object Loading : LibraryState

    data class Loaded(val books: List<BookEntity>) : LibraryState
}

sealed interface LibraryMessage {
    data object AlreadyPresent : LibraryMessage

    data class ImportFailed(val error: ImportError) : LibraryMessage
}
