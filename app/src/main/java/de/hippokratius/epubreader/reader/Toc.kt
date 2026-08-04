package de.hippokratius.epubreader.reader

import org.readium.r2.shared.publication.Link
import org.readium.r2.shared.publication.Locator
import org.readium.r2.shared.publication.Publication
import org.readium.r2.shared.util.Url

/** Ein Inhaltsverzeichnis-Eintrag samt seiner Verschachtelungstiefe. */
data class TocEntry(val link: Link, val depth: Int)

/**
 * Das Inhaltsverzeichnis eines EPUBs ist ein Baum. Für Anzeige und Titelsuche reicht eine flache
 * Liste mit Tiefenangabe — sie behält die Reihenfolge des Buchs bei.
 */
fun List<Link>.flattenToc(depth: Int = 0): List<TocEntry> =
    flatMap { link -> listOf(TocEntry(link, depth)) + link.children.flattenToc(depth + 1) }

fun Publication.tocOrReadingOrder(): List<Link> = tableOfContents.ifEmpty { readingOrder }

/**
 * Ermittelt den Kapitelnamen zu einer Stelle im Buch.
 *
 * Nur Locators aus dem Inhaltsverzeichnis oder aus der Suche tragen selbst einen Titel; beim
 * normalen Blättern liefert Readium keinen. Deshalb wird notfalls über die Ressource nachgeschlagen
 * — sonst hieße jedes Lesezeichen nur „Position bei 48 %“.
 */
fun Publication.chapterTitleFor(locator: Locator): String? {
    locator.title?.takeIf { it.isNotBlank() }?.let { return it }

    val href = locator.href.removeFragment()
    val entries = tocOrReadingOrder().flattenToc()

    // Der letzte passende Eintrag gewinnt: liegen mehrere Kapitel in derselben Datei, ist das der
    // zuletzt begonnene Abschnitt und damit der plausiblere Name.
    return entries.lastOrNull { it.link.matches(href) }?.link?.title?.takeIf { it.isNotBlank() }
        ?: readingOrder.firstOrNull { it.matches(href) }?.title?.takeIf { it.isNotBlank() }
}

private fun Link.matches(href: Url): Boolean = url().removeFragment() == href
