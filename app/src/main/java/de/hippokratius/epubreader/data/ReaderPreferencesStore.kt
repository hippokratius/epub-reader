package de.hippokratius.epubreader.data

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import kotlinx.serialization.json.Json
import org.readium.r2.navigator.epub.EpubPreferences
import timber.log.Timber

private val Context.dataStore: DataStore<Preferences> by preferencesDataStore(name = "reader_prefs")

/**
 * Speichert die Darstellungseinstellungen des Readers. Es gibt bewusst nur einen Satz für alle
 * Bücher — Schriftgröße und Farbschema sind Eigenschaften des Lesers, nicht des Buchs.
 *
 * [EpubPreferences] ist selbst `@Serializable`, deshalb wird es unverändert als JSON abgelegt und
 * überlebt so auch neue Readium-Optionen.
 */
class ReaderPreferencesStore(context: Context) {

    private val dataStore = context.applicationContext.dataStore

    private val json = Json { ignoreUnknownKeys = true }

    val preferences: Flow<EpubPreferences> = dataStore.data.map { prefs ->
        val raw = prefs[KEY_EPUB_PREFERENCES] ?: return@map DEFAULT
        try {
            json.decodeFromString(EpubPreferences.serializer(), raw)
        } catch (e: IllegalArgumentException) {
            Timber.w(e, "Gespeicherte Leseeinstellungen sind unlesbar, nutze Standardwerte")
            DEFAULT
        }
    }

    suspend fun save(preferences: EpubPreferences) {
        val raw = json.encodeToString(EpubPreferences.serializer(), preferences)
        dataStore.edit { it[KEY_EPUB_PREFERENCES] = raw }
    }

    suspend fun reset() {
        dataStore.edit { it.remove(KEY_EPUB_PREFERENCES) }
    }

    private companion object {
        val KEY_EPUB_PREFERENCES = stringPreferencesKey("epub_preferences")

        /**
         * `publisherStyles = false` ist Absicht: sonst überschreibt das Verlags-CSS die
         * eingestellte Schriftgröße und der Zeilenabstand bleibt wirkungslos.
         */
        val DEFAULT = EpubPreferences(
            scroll = true,
            publisherStyles = false,
        )
    }
}
