package de.hippokratius.epubreader.library

import android.os.Bundle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.viewModels
import androidx.appcompat.app.AppCompatActivity
import de.hippokratius.epubreader.reader.ReaderActivity
import de.hippokratius.epubreader.ui.theme.EpubReaderTheme

class MainActivity : AppCompatActivity() {

    private val viewModel: LibraryViewModel by viewModels()

    /**
     * Neben `application/epub+zip` steht `application/octet-stream` in der Liste, weil manche
     * Dateimanager und Cloud-Anbieter für EPUBs keinen spezifischen MIME-Typ melden — die Datei
     * wäre sonst in der Auswahl ausgegraut.
     */
    private val pickEpub = registerForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        uri?.let(viewModel::import)
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge()
        super.onCreate(savedInstanceState)

        setContent {
            EpubReaderTheme {
                LibraryScreen(
                    viewModel = viewModel,
                    onOpenBook = { startActivity(ReaderActivity.intent(this, it)) },
                    onPickFile = {
                        pickEpub.launch(
                            arrayOf("application/epub+zip", "application/octet-stream"),
                        )
                    },
                )
            }
        }
    }
}
