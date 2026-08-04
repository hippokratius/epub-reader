package de.hippokratius.epubreader.readium

import android.content.Context
import java.io.File
import org.readium.r2.shared.publication.Publication
import org.readium.r2.shared.publication.protection.ContentProtection
import org.readium.r2.shared.publication.services.isRestricted
import org.readium.r2.shared.util.asset.AssetRetriever
import org.readium.r2.shared.util.format.Specification
import org.readium.r2.shared.util.http.DefaultHttpClient
import org.readium.r2.streamer.PublicationOpener
import org.readium.r2.streamer.parser.DefaultPublicationParser

/**
 * Bündelt die Readium-Bausteine, die genau einmal pro Prozess existieren sollen.
 */
class Readium(context: Context) {

    private val appContext = context.applicationContext

    private val httpClient = DefaultHttpClient()

    private val assetRetriever = AssetRetriever(appContext.contentResolver, httpClient)

    private val publicationOpener = PublicationOpener(
        publicationParser = DefaultPublicationParser(
            context = appContext,
            httpClient = httpClient,
            assetRetriever = assetRetriever,
            pdfFactory = null,
        ),
        contentProtections = emptyList<ContentProtection>(),
    )

    /**
     * Öffnet eine EPUB-Datei. Fehler kommen als [OpenResult.Failure] zurück statt als Exception,
     * damit Import und Reader denselben Pfad für „Datei kaputt“ und „DRM“ nutzen können.
     */
    suspend fun openPublication(file: File): OpenResult {
        val asset = assetRetriever.retrieve(file).getOrNull()
            ?: return OpenResult.Failure(OpenFailure.NotAnEpub)

        if (!asset.format.conformsTo(Specification.Epub)) {
            asset.close()
            return OpenResult.Failure(OpenFailure.NotAnEpub)
        }

        val publication = publicationOpener.open(asset, allowUserInteraction = false).getOrNull()
            ?: run {
                asset.close()
                return OpenResult.Failure(OpenFailure.Unreadable)
            }

        // PublicationOpener hängt automatisch eine FallbackContentProtection an, die LCP und
        // Adobe ADEPT erkennt — ohne sie entschlüsseln zu können.
        if (publication.isRestricted) {
            publication.close()
            return OpenResult.Failure(OpenFailure.DrmProtected)
        }

        return OpenResult.Success(publication)
    }

    sealed interface OpenResult {
        data class Success(val publication: Publication) : OpenResult

        data class Failure(val reason: OpenFailure) : OpenResult
    }

    enum class OpenFailure { NotAnEpub, DrmProtected, Unreadable }
}
