package de.hippokratius.epubreader.reader

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import de.hippokratius.epubreader.R
import org.readium.r2.shared.publication.Link
import org.readium.r2.shared.publication.Locator

/**
 * Das Inhaltsverzeichnis kann jederzeit während des Lesens geöffnet werden. Verschachtelte
 * Einträge werden über [flatten] eingerückt dargestellt, statt sie aufklappbar zu machen —
 * bei EPUBs ist die Hierarchie fast immer nur zwei Ebenen tief.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun TableOfContentsSheet(
    entries: List<Link>,
    currentLocator: Locator?,
    onSelect: (Link) -> Unit,
    onDismiss: () -> Unit,
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val flattened = remember(entries) { entries.flattenToc() }
    val listState = rememberLazyListState()

    val currentIndex = remember(flattened, currentLocator) {
        val href = currentLocator?.href ?: return@remember -1
        flattened.indexOfLast { it.link.url().removeFragment() == href.removeFragment() }
    }

    // Beim Öffnen mitten im Buch soll das aktuelle Kapitel sichtbar sein, nicht der Buchanfang.
    LaunchedEffect(currentIndex) {
        if (currentIndex >= 0) listState.scrollToItem(currentIndex)
    }

    ModalBottomSheet(onDismissRequest = onDismiss, sheetState = sheetState) {
        Text(
            text = stringResource(R.string.reader_toc),
            style = MaterialTheme.typography.titleMedium,
            modifier = Modifier.padding(horizontal = 24.dp, vertical = 8.dp),
        )

        if (flattened.isEmpty()) {
            Box(
                modifier = Modifier.fillMaxWidth().padding(24.dp),
                contentAlignment = Alignment.Center,
            ) { Text(stringResource(R.string.toc_empty)) }
            return@ModalBottomSheet
        }

        LazyColumn(
            state = listState,
            contentPadding = PaddingValues(bottom = 32.dp),
        ) {
            itemsIndexed(flattened, key = { _, entry -> entry.link.href.toString() }) { index, entry ->
                val isCurrent = index == currentIndex
                Text(
                    text = entry.link.title
                        ?: entry.link.url().toString().substringAfterLast('/'),
                    style = MaterialTheme.typography.bodyLarge,
                    fontWeight = if (isCurrent) FontWeight.Bold else FontWeight.Normal,
                    color = if (isCurrent) {
                        MaterialTheme.colorScheme.primary
                    } else {
                        MaterialTheme.colorScheme.onSurface
                    },
                    modifier = Modifier
                        .fillMaxWidth()
                        .then(
                            if (isCurrent) {
                                Modifier.background(
                                    MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.3f),
                                )
                            } else {
                                Modifier
                            },
                        )
                        .clickable { onSelect(entry.link) }
                        .padding(
                            start = 24.dp + (entry.depth * 16).dp,
                            end = 24.dp,
                            top = 12.dp,
                            bottom = 12.dp,
                        ),
                )
            }
        }
    }
}

