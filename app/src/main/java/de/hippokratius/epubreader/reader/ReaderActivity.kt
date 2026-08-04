package de.hippokratius.epubreader.reader

import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.os.Bundle
import androidx.activity.addCallback
import androidx.activity.viewModels
import androidx.appcompat.app.AppCompatActivity
import androidx.compose.ui.platform.ViewCompositionStrategy
import androidx.core.view.isVisible
import androidx.fragment.app.commitNow
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.repeatOnLifecycle
import de.hippokratius.epubreader.databinding.ActivityReaderBinding
import de.hippokratius.epubreader.ui.theme.EpubReaderTheme
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.filterIsInstance
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import org.readium.r2.navigator.epub.EpubNavigatorFactory
import org.readium.r2.navigator.epub.EpubNavigatorFragment
import org.readium.r2.navigator.input.InputListener
import org.readium.r2.navigator.input.TapEvent
import org.readium.r2.navigator.util.DirectionalNavigationAdapter
import org.readium.r2.shared.util.AbsoluteUrl
import org.readium.r2.shared.util.toUri
import timber.log.Timber

class ReaderActivity : AppCompatActivity() {

    private lateinit var binding: ActivityReaderBinding
    private val viewModel: ReaderViewModel by viewModels()

    private var navigator: EpubNavigatorFragment? = null

    override fun onCreate(savedInstanceState: Bundle?) {
        // Bewusst `null`: Android würde das Navigator-Fragment sonst wiederherstellen, bevor die
        // FragmentFactory gesetzt werden kann — und die braucht die erst asynchron geöffnete
        // Publication. Die Leseposition geht dabei nicht verloren, sie kommt aus der Datenbank.
        super.onCreate(null)

        binding = ActivityReaderBinding.inflate(layoutInflater)
        setContentView(binding.root)

        val bookId = intent.getLongExtra(EXTRA_BOOK_ID, -1L)
        if (bookId < 0) {
            finish()
            return
        }
        viewModel.load(bookId)

        setUpOverlay()
        observeState()

        onBackPressedDispatcher.addCallback(this) {
            when {
                viewModel.openSheet.value != null -> viewModel.closeSheet()
                viewModel.chromeVisible.value -> viewModel.hideChrome()
                else -> finish()
            }
        }
    }

    private fun setUpOverlay() {
        binding.overlay.setViewCompositionStrategy(
            ViewCompositionStrategy.DisposeOnViewTreeLifecycleDestroyed,
        )
        binding.overlay.setContent {
            EpubReaderTheme {
                ReaderOverlay(
                    viewModel = viewModel,
                    onGoToLocator = { locator -> navigator?.go(locator, animated = false) },
                    onGoToLink = { link -> navigator?.go(link, animated = false) },
                    onClose = { finish() },
                )
            }
        }
    }

    private fun observeState() {
        lifecycleScope.launch {
            repeatOnLifecycle(Lifecycle.State.STARTED) {
                // Die Bedienoberfläche ist eine Android-View über dem Navigator: solange sie
                // sichtbar ist, schluckt sie dessen Wisch- und Tippgesten. Deshalb wird sie
                // vollständig ausgeblendet, sobald weder Leisten noch Lade-/Fehleranzeige nötig
                // sind — leeres Rendern würde nicht reichen.
                combine(viewModel.chromeVisible, viewModel.state) { chrome, state ->
                    chrome || state !is ReaderState.Ready
                }.collectLatest { binding.overlay.isVisible = it }
            }
        }

        lifecycleScope.launch {
            // Erst ab STARTED: `commitNow` nach `onSaveInstanceState` würde eine
            // IllegalStateException werfen, wenn der Nutzer den Reader während des Ladens verlässt.
            repeatOnLifecycle(Lifecycle.State.STARTED) {
                val ready = viewModel.state.filterIsInstance<ReaderState.Ready>().first()
                attachNavigator(ready)
            }
        }
    }

    private fun attachNavigator(state: ReaderState.Ready) {
        if (navigator != null) return

        val factory = EpubNavigatorFactory(state.publication)
        supportFragmentManager.fragmentFactory = factory.createFragmentFactory(
            initialLocator = state.initialLocator,
            initialPreferences = viewModel.preferences.value,
            listener = object : EpubNavigatorFragment.Listener {
                override fun onExternalLinkActivated(url: AbsoluteUrl) {
                    // Links nach außen gehören in den Browser, nicht in die Lese-WebView.
                    if (!url.isHttp) return
                    try {
                        startActivity(Intent(Intent.ACTION_VIEW, url.toUri()))
                    } catch (e: ActivityNotFoundException) {
                        Timber.w(e, "Kein Browser für %s gefunden", url)
                    }
                }
            },
        )

        supportFragmentManager.commitNow {
            replace(
                binding.navigatorContainer.id,
                EpubNavigatorFragment::class.java,
                Bundle(),
                NAVIGATOR_TAG,
            )
        }

        val fragment = supportFragmentManager
            .findFragmentByTag(NAVIGATOR_TAG) as EpubNavigatorFragment
        navigator = fragment

        // Reihenfolge zählt: die Listener werden über `any { it.onTap(...) }` abgearbeitet, der
        // erste, der `true` liefert, gewinnt. Der Blätter-Adapter muss deshalb vorn stehen, sonst
        // würde das Umschalten der Leisten im Blättermodus jeden Randtipp schlucken. Beim Scrollen
        // hält er sich von selbst heraus.
        fragment.addInputListener(DirectionalNavigationAdapter(fragment))
        fragment.addInputListener(object : InputListener {
            override fun onTap(event: TapEvent): Boolean {
                viewModel.toggleChrome()
                return true
            }
        })

        lifecycleScope.launch {
            repeatOnLifecycle(Lifecycle.State.STARTED) {
                launch {
                    fragment.currentLocator.collectLatest(viewModel::onLocatorChanged)
                }
                launch {
                    // Änderungen an Schriftgröße, Farbschema und Lesemodus wirken sofort.
                    viewModel.preferences.collectLatest(fragment::submitPreferences)
                }
            }
        }
    }

    override fun onStop() {
        super.onStop()
        viewModel.persistPosition()
    }

    companion object {
        private const val EXTRA_BOOK_ID = "book_id"
        private const val NAVIGATOR_TAG = "navigator"

        fun intent(context: Context, bookId: Long): Intent =
            Intent(context, ReaderActivity::class.java).putExtra(EXTRA_BOOK_ID, bookId)
    }
}
