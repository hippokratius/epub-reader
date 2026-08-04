package de.hippokratius.epubreader.reader

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.outlined.List
import androidx.compose.material.icons.filled.Bookmark
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.outlined.BookmarkBorder
import androidx.compose.material.icons.outlined.Bookmarks
import androidx.compose.material.icons.outlined.TextFields
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import de.hippokratius.epubreader.R
import de.hippokratius.epubreader.readium.Readium
import kotlin.math.roundToInt
import org.readium.r2.shared.publication.Link
import org.readium.r2.shared.publication.Locator

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ReaderOverlay(
    viewModel: ReaderViewModel,
    onGoToLocator: (Locator) -> Unit,
    onGoToLink: (Link) -> Unit,
    onClose: () -> Unit,
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val chromeVisible by viewModel.chromeVisible.collectAsStateWithLifecycle()
    val openSheet by viewModel.openSheet.collectAsStateWithLifecycle()
    val locator by viewModel.currentLocator.collectAsStateWithLifecycle()
    val bookmarkedHere by viewModel.bookmarkedHere.collectAsStateWithLifecycle()

    when (val current = state) {
        ReaderState.Loading -> LoadingScreen()

        is ReaderState.Failed -> ErrorScreen(reason = current.reason, onClose = onClose)

        is ReaderState.Ready -> {
            Box(Modifier.fillMaxSize()) {
                AnimatedVisibility(
                    visible = chromeVisible,
                    enter = slideInVertically { -it },
                    exit = slideOutVertically { -it },
                    modifier = Modifier.align(Alignment.TopCenter),
                ) {
                    TopAppBar(
                        title = {
                            Text(
                                text = current.title,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        },
                        navigationIcon = {
                            IconButton(onClick = onClose) {
                                Icon(
                                    Icons.AutoMirrored.Filled.ArrowBack,
                                    stringResource(R.string.reader_back),
                                )
                            }
                        },
                        actions = {
                            IconButton(onClick = viewModel::toggleBookmark) {
                                Icon(
                                    imageVector = if (bookmarkedHere) {
                                        Icons.Default.Bookmark
                                    } else {
                                        Icons.Outlined.BookmarkBorder
                                    },
                                    contentDescription = stringResource(
                                        if (bookmarkedHere) {
                                            R.string.reader_bookmark_remove
                                        } else {
                                            R.string.reader_bookmark_add
                                        },
                                    ),
                                )
                            }
                            IconButton(
                                onClick = { viewModel.openSheet(ReaderSheet.TableOfContents) },
                            ) {
                                Icon(
                                    Icons.AutoMirrored.Outlined.List,
                                    stringResource(R.string.reader_toc),
                                )
                            }
                        },
                        colors = TopAppBarDefaults.topAppBarColors(
                            containerColor = MaterialTheme.colorScheme.surface,
                        ),
                    )
                }

                AnimatedVisibility(
                    visible = chromeVisible,
                    enter = slideInVertically { it },
                    exit = slideOutVertically { it },
                    modifier = Modifier.align(Alignment.BottomCenter),
                ) {
                    BottomBar(
                        locator = locator,
                        onSeek = { fraction -> viewModel.seekTo(fraction, onGoToLocator) },
                        onOpenBookmarks = { viewModel.openSheet(ReaderSheet.Bookmarks) },
                        onOpenSearch = { viewModel.openSheet(ReaderSheet.Search) },
                        onOpenSettings = { viewModel.openSheet(ReaderSheet.Settings) },
                    )
                }
            }

            when (openSheet) {
                ReaderSheet.TableOfContents -> TableOfContentsSheet(
                    entries = remember(current.publication) { viewModel.tableOfContents() },
                    currentLocator = locator,
                    onSelect = {
                        onGoToLink(it)
                        viewModel.closeSheet()
                        viewModel.hideChrome()
                    },
                    onDismiss = viewModel::closeSheet,
                )

                ReaderSheet.Bookmarks -> BookmarksSheet(
                    viewModel = viewModel,
                    onSelect = {
                        onGoToLocator(it)
                        viewModel.closeSheet()
                        viewModel.hideChrome()
                    },
                    onDismiss = viewModel::closeSheet,
                )

                ReaderSheet.Search -> SearchSheet(
                    viewModel = viewModel,
                    onSelect = {
                        onGoToLocator(it)
                        viewModel.closeSheet()
                        viewModel.hideChrome()
                    },
                    onDismiss = viewModel::closeSheet,
                )

                ReaderSheet.Settings -> SettingsSheet(
                    viewModel = viewModel,
                    onDismiss = viewModel::closeSheet,
                )

                null -> Unit
            }
        }
    }
}

@Composable
private fun BottomBar(
    locator: Locator?,
    onSeek: (Float) -> Unit,
    onOpenBookmarks: () -> Unit,
    onOpenSearch: () -> Unit,
    onOpenSettings: () -> Unit,
) {
    val progression = (locator?.locations?.totalProgression ?: 0.0).toFloat()
    // Während des Ziehens folgt der Regler dem Finger, nicht der (noch alten) Leseposition.
    var dragged by remember { mutableFloatStateOf(Float.NaN) }
    val shown = if (dragged.isNaN()) progression else dragged

    Surface(
        color = MaterialTheme.colorScheme.surface,
        tonalElevation = 3.dp,
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column(
            modifier = Modifier
                .windowInsetsPadding(WindowInsets.navigationBars)
                .padding(horizontal = 8.dp, vertical = 4.dp),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Slider(
                    value = shown.coerceIn(0f, 1f),
                    onValueChange = { dragged = it },
                    onValueChangeFinished = {
                        if (!dragged.isNaN()) {
                            onSeek(dragged)
                            dragged = Float.NaN
                        }
                    },
                    modifier = Modifier.weight(1f).padding(horizontal = 8.dp),
                )
                Text(
                    text = "${(shown * 100).roundToInt()} %",
                    style = MaterialTheme.typography.labelMedium,
                    modifier = Modifier.padding(end = 8.dp),
                )
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceEvenly,
            ) {
                IconButton(onClick = onOpenBookmarks) {
                    Icon(Icons.Outlined.Bookmarks, stringResource(R.string.reader_bookmarks))
                }
                IconButton(onClick = onOpenSearch) {
                    Icon(Icons.Default.Search, stringResource(R.string.reader_search))
                }
                IconButton(onClick = onOpenSettings) {
                    Icon(Icons.Outlined.TextFields, stringResource(R.string.reader_settings))
                }
            }
        }
    }
}

@Composable
private fun LoadingScreen() {
    Box(
        modifier = Modifier.fillMaxSize().background(MaterialTheme.colorScheme.surface),
        contentAlignment = Alignment.Center,
    ) {
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            CircularProgressIndicator()
            Text(
                text = stringResource(R.string.reader_loading),
                style = MaterialTheme.typography.bodyMedium,
                modifier = Modifier.padding(top = 16.dp),
            )
        }
    }
}

@Composable
private fun ErrorScreen(reason: Readium.OpenFailure, onClose: () -> Unit) {
    Box(
        modifier = Modifier.fillMaxSize().background(MaterialTheme.colorScheme.surface),
        contentAlignment = Alignment.Center,
    ) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            modifier = Modifier.padding(32.dp),
        ) {
            Text(
                text = stringResource(
                    when (reason) {
                        Readium.OpenFailure.DrmProtected -> R.string.error_drm_protected
                        Readium.OpenFailure.NotAnEpub -> R.string.error_not_an_epub
                        Readium.OpenFailure.Unreadable -> R.string.error_open_failed
                    },
                ),
                style = MaterialTheme.typography.bodyLarge,
            )
            TextButton(onClick = onClose, modifier = Modifier.padding(top = 8.dp)) {
                Text(stringResource(R.string.error_dismiss))
            }
        }
    }
}
