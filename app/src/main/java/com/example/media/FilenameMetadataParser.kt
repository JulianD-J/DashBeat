package com.example.media

import com.example.data.local.TrackEntity
import java.util.Locale

data class ParsedTrackMetadata(
    val title: String,
    val artist: String,
    val album: String,
    val trackNumber: Int
)

/**
 * Resilient zero-metadata parser for old USB/SD MP3/WAV files where ID3 tags are missing,
 * corrupt, or filled with "<unknown>" / "Unknown Artist" / "Track 01" placeholders.
 */
object FilenameMetadataParser {

    private val placeholderSet = setOf(
        "", "unknown", "unknown artist", "<unknown>", "unknown album",
        "desconocido", "artista desconocido", "album desconocido",
        "n/a", "none", "null", "artist", "album", "untitled", "local", "various", "various artists"
    )

    private val genericTrackNumberRegex = Regex("""^(?:track|pista|audio|song)\s*[-_#.]?\s*\d+$""", RegexOption.IGNORE_CASE)
    private val leadingTrackPrefixRegex = Regex("""^\s*(?:\[(\d{1,3})\]|\((\d{1,3})\)|(\d{1,3}))\s*[-._)\]]+\s*""")
    private val artistTitleDashSplitRegex = Regex("""\s+[-–—]\s+""")
    private val multiSpaceRegex = Regex("""\s+""")

    fun isPlaceholderTag(raw: String?): Boolean {
        val trimmed = raw?.trim().orEmpty()
        if (trimmed.isEmpty()) return true
        val lower = trimmed.lowercase(Locale.ROOT)
        if (lower in placeholderSet) return true
        if (genericTrackNumberRegex.matches(trimmed)) return true
        return false
    }

    private fun stripExtension(rawFilename: String): String {
        val nameOnly = rawFilename.replace('\\', '/').substringAfterLast('/').trim()
        return if (nameOnly.contains('.')) {
            val ext = nameOnly.substringAfterLast('.')
            if (ext.length in 2..5) nameOnly.substringBeforeLast('.') else nameOnly
        } else {
            nameOnly
        }
    }

    fun cleanFilenameBase(rawFilename: String): String {
        return stripExtension(rawFilename)
            .replace('_', ' ')
            .replace(multiSpaceRegex, " ")
            .trim()
    }

    fun parse(
        rawFilename: String,
        embeddedTitle: String? = null,
        embeddedArtist: String? = null,
        embeddedAlbum: String? = null,
        embeddedTrackNo: Int = 0,
        folderName: String = ""
    ): ParsedTrackMetadata {
        val noExt = stripExtension(rawFilename)
        val rawBase = noExt.replace('_', ' ').replace(multiSpaceRegex, " ").trim()

        var parsedTrackNo = embeddedTrackNo.coerceAtLeast(0)
        var strippedBase = noExt
        val prefixMatch = leadingTrackPrefixRegex.find(strippedBase)
        if (prefixMatch != null) {
            val num = (1..3).firstNotNullOfOrNull { idx -> prefixMatch.groupValues[idx].toIntOrNull() }
            if (num != null && parsedTrackNo == 0) {
                parsedTrackNo = num
            }
            val remainder = strippedBase.removeRange(prefixMatch.range).trim()
            if (remainder.isNotBlank()) {
                strippedBase = remainder
            }
        }
        strippedBase = strippedBase.replace('_', ' ').replace(multiSpaceRegex, " ").trim()

        // Check for "Artist - Title" inside cleaned filename
        var filenameArtist = ""
        var filenameTitle = strippedBase
        val splitParts = artistTitleDashSplitRegex.split(strippedBase, limit = 2)
        if (splitParts.size == 2) {
            val candArtist = splitParts[0].trim()
            val candTitle = splitParts[1].trim()
            if (candArtist.isNotBlank() && candTitle.isNotBlank() && candArtist.any { it.isLetter() }) {
                filenameArtist = candArtist
                filenameTitle = candTitle
            }
        }

        val finalArtist = when {
            !isPlaceholderTag(embeddedArtist) -> embeddedArtist!!.trim()
            !isPlaceholderTag(filenameArtist) -> filenameArtist
            else -> ""
        }

        val finalTitle = when {
            !isPlaceholderTag(embeddedTitle) -> embeddedTitle!!.trim()
            filenameTitle.isNotBlank() -> filenameTitle
            rawBase.isNotBlank() -> rawBase
            else -> folderName.trim().ifBlank { "Audio Track" }
        }

        val finalAlbum = when {
            !isPlaceholderTag(embeddedAlbum) -> embeddedAlbum!!.trim()
            else -> ""
        }

        return ParsedTrackMetadata(
            title = finalTitle,
            artist = finalArtist,
            album = finalAlbum,
            trackNumber = parsedTrackNo
        )
    }

    fun displayArtist(track: TrackEntity): String {
        val trimmed = track.artist.trim()
        return if (isPlaceholderTag(trimmed)) "" else trimmed
    }

    fun displayAlbum(track: TrackEntity): String {
        val trimmed = track.album.trim()
        return if (isPlaceholderTag(trimmed)) "" else trimmed
    }

    /**
     * Clean car-friendly subtitle that never prints ugly "Unknown Artist • Unknown Album" clutter.
     */
    fun formatTrackSubtitle(track: TrackEntity): String {
        val artist = displayArtist(track)
        val album = displayAlbum(track)
        val folder = track.folderName.trim().takeUnless { isPlaceholderTag(it) }.orEmpty()

        return when {
            artist.isNotEmpty() && album.isNotEmpty() && !album.equals(artist, ignoreCase = true) ->
                "$artist • $album"
            artist.isNotEmpty() && folder.isNotEmpty() && !folder.equals(artist, ignoreCase = true) ->
                "$artist • $folder"
            artist.isNotEmpty() -> artist
            album.isNotEmpty() && folder.isNotEmpty() && !folder.equals(album, ignoreCase = true) ->
                "$album • $folder"
            album.isNotEmpty() -> album
            folder.isNotEmpty() -> "Folder: $folder"
            else -> track.sourceLabel.ifBlank { "USB Audio" }
        }
    }
}
