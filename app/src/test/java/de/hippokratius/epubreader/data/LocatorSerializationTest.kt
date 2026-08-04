package de.hippokratius.epubreader.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import org.junit.runner.RunWith
import org.readium.r2.shared.publication.Locator
import org.readium.r2.shared.util.Url
import org.readium.r2.shared.util.mediatype.MediaType
import org.robolectric.RobolectricTestRunner

/**
 * Positionsgedächtnis und Lesezeichen hängen beide daran, dass ein [Locator] verlustfrei durch die
 * Datenbank kommt. Bricht das, springt die App beim nächsten Öffnen an die falsche Stelle.
 */
@RunWith(RobolectricTestRunner::class)
class LocatorSerializationTest {

    @Test
    fun `Locator ueberlebt den Weg durch die Datenbank`() {
        val original = Locator(
            href = Url("chapter03.xhtml")!!,
            mediaType = MediaType.XHTML,
            title = "Drittes Kapitel",
            locations = Locator.Locations(
                fragments = listOf("t=42"),
                progression = 0.42,
                position = 137,
                totalProgression = 0.31,
            ),
            text = Locator.Text(
                before = "Es war ein ",
                highlight = "kalter",
                after = " Morgen im April.",
            ),
        )

        val restored = requireNotNull(BookRepository.parseLocator(original.toJSON().toString()))

        assertEquals(original.href, restored.href)
        assertEquals(original.title, restored.title)
        assertEquals(original.locations.progression, restored.locations.progression)
        assertEquals(original.locations.totalProgression, restored.locations.totalProgression)
        assertEquals(original.locations.position, restored.locations.position)
        assertEquals(original.locations.fragments, restored.locations.fragments)
        assertEquals(original.text.highlight, restored.text.highlight)
        assertEquals(original.text.before, restored.text.before)
        assertEquals(original.text.after, restored.text.after)
    }

    @Test
    fun `unbrauchbares JSON liefert null statt einer Exception`() {
        assertNull(BookRepository.parseLocator("das ist kein JSON"))
        assertNull(BookRepository.parseLocator(""))
        assertNull(BookRepository.parseLocator(null))
    }

    @Test
    fun `JSON ohne href liefert null`() {
        // Readium verlangt ein href; ohne das ist der Eintrag für den Reader wertlos.
        assertNull(BookRepository.parseLocator("""{"locations":{"progression":0.5}}"""))
    }
}
