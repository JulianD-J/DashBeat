package com.example.media

import com.example.data.local.TrackEntity
import java.text.Normalizer
import java.util.Locale
import kotlin.math.max
import kotlin.math.min

enum class SearchTargetType(val wireValue: String) {
    ANY("ANY"),
    ARTIST("ARTIST"),
    ALBUM("ALBUM"),
    FOLDER("FOLDER"),
    TITLE("TITLE");

    companion object {
        fun fromWire(raw: String?): SearchTargetType {
            return entries.find { it.wireValue.equals(raw?.trim(), ignoreCase = true) } ?: ANY
        }
    }
}

data class SearchMatchResult(
    val success: Boolean,
    val matchedType: String, // "ARTIST", "FOLDER", "ALBUM", "TITLE", or "NONE"
    val matchedTitle: String,
    val matchedArtist: String,
    val queue: List<TrackEntity>,
    val score: Float = 0f
) {
    val queuedCount: Int get() = queue.size

    companion object {
        const val TYPE_ARTIST = "ARTIST"
        const val TYPE_FOLDER = "FOLDER"
        const val TYPE_ALBUM = "ALBUM"
        const val TYPE_TITLE = "TITLE"
        const val TYPE_NONE = "NONE"

        fun none(): SearchMatchResult = SearchMatchResult(
            success = false,
            matchedType = TYPE_NONE,
            matchedTitle = "",
            matchedArtist = "",
            queue = emptyList(),
            score = 0f
        )
    }
}

/**
 * Bilingual (Spanish / English) local library fuzzy search engine tailored for car STT voice commands.
 *
 * Normalizes diacritics (`á->a`, `ñ->n`), strips `"feat."/"ft."` tags and punctuation, and blends
 * Levenshtein similarity, token overlap, and ES/EN phonetic encoding (handling STT quirks like
 * `"fate"` -> `"Feid"`, `"carol ji"` -> `"Karol G"`, `"fercho"` -> `"Ferxxo"`, `"chaquira"` -> `"Shakira"`).
 */
object LocalLibrarySearchEngine {

    const val MATCH_THRESHOLD = 0.70f

    private val unknownPlaceholders = setOf(
        "", "unknown", "unknown artist", "unknown album", "desconocido", "local", "<unknown>"
    )

    private val featRegex = Regex(
        """\b(feat\.?|featuring|ft\.?|con|with)\b.*$""",
        RegexOption.IGNORE_CASE
    )
    private val featWordRegex = Regex(
        """\b(feat\.?|featuring|ft\.?)\b""",
        RegexOption.IGNORE_CASE
    )
    private val collabSeparatorRegex = Regex("""\s*(?:,|&|/|;|\+|\bx\b|\by\b|\band\b)\s*""")
    private val diacriticsRegex = Regex("""\p{InCombiningDiacriticalMarks}+""")
    private val nonAlnumRegex = Regex("""[^a-z0-9\s]""")
    private val multiSpaceRegex = Regex("""\s+""")

    fun search(
        tracks: List<TrackEntity>,
        rawQuery: String,
        normalizedQueryExtra: String = "",
        searchTypeRaw: String = "ANY",
        language: String = "es"
    ): SearchMatchResult {
        if (tracks.isEmpty()) return SearchMatchResult.none()

        val effectiveRaw = normalizedQueryExtra.ifBlank { rawQuery }
        val normalizedQuery = normalize(effectiveRaw, stripFeatTail = true)
        if (normalizedQuery.isBlank()) return SearchMatchResult.none()

        val targetType = SearchTargetType.fromWire(searchTypeRaw)

        return when (targetType) {
            SearchTargetType.FOLDER -> {
                findFolderMatch(tracks, normalizedQuery, language)
                    ?: findAlbumMatch(tracks, normalizedQuery, language)
                    ?: findTitleMatch(tracks, normalizedQuery, language)
                    ?: SearchMatchResult.none()
            }
            SearchTargetType.ALBUM -> {
                findAlbumMatch(tracks, normalizedQuery, language)
                    ?: findFolderMatch(tracks, normalizedQuery, language)
                    ?: findTitleMatch(tracks, normalizedQuery, language)
                    ?: SearchMatchResult.none()
            }
            SearchTargetType.TITLE -> {
                findTitleMatch(tracks, normalizedQuery, language)
                    ?: findArtistMatch(tracks, normalizedQuery, language)
                    ?: findBestFolderOrAlbum(tracks, normalizedQuery, language)
                    ?: SearchMatchResult.none()
            }
            SearchTargetType.ARTIST -> {
                findArtistMatch(tracks, normalizedQuery, language)
                    ?: findBestFolderOrAlbum(tracks, normalizedQuery, language)
                    ?: findTitleMatch(tracks, normalizedQuery, language)
                    ?: SearchMatchResult.none()
            }
            SearchTargetType.ANY -> {
                // Required strict priority order:
                // 1. Artist match -> 2. Folder or Album match -> 3. Track Title match -> 4. None
                findArtistMatch(tracks, normalizedQuery, language)
                    ?: findBestFolderOrAlbum(tracks, normalizedQuery, language)
                    ?: findTitleMatch(tracks, normalizedQuery, language)
                    ?: SearchMatchResult.none()
            }
        }
    }

    private fun findArtistMatch(
        tracks: List<TrackEntity>,
        normalizedQuery: String,
        language: String
    ): SearchMatchResult? {
        data class ArtistCandidate(
            val displayName: String,
            val score: Float,
            val isPrimary: Boolean,
            val track: TrackEntity
        )

        val candidates = mutableListOf<ArtistCandidate>()
        for (track in tracks) {
            val rawArtist = track.artist.trim()
            if (rawArtist.lowercase(Locale.ROOT) in unknownPlaceholders) continue

            val primarySegment = normalize(rawArtist, stripFeatTail = true)
            val primaryScore = if (primarySegment.isNotBlank()) {
                similarity(normalizedQuery, primarySegment, language)
            } else 0f

            // Also test each individual collaborator (e.g. "Karol G feat. Feid" -> ["karol g", "feid"])
            val splitParts = splitArtists(rawArtist)
            var bestCollabScore = 0f
            var bestCollabName = rawArtist
            for (part in splitParts) {
                val normPart = normalize(part, stripFeatTail = false)
                if (normPart.isBlank()) continue
                val s = similarity(normalizedQuery, normPart, language)
                if (s > bestCollabScore) {
                    bestCollabScore = s
                    bestCollabName = part.trim()
                }
            }

            val fullArtistNoTag = normalize(rawArtist, stripFeatTail = false)
            val fullScore = if (fullArtistNoTag.isNotBlank()) {
                similarity(normalizedQuery, fullArtistNoTag, language)
            } else 0f

            val bestScore = maxOf(primaryScore, bestCollabScore, fullScore)
            if (bestScore >= MATCH_THRESHOLD) {
                val isPrimary = primaryScore >= bestCollabScore - 0.02f
                val displayArtist = if (isPrimary && splitParts.isNotEmpty()) {
                    splitParts.first().trim()
                } else {
                    bestCollabName.ifBlank { rawArtist }
                }
                candidates += ArtistCandidate(
                    displayName = displayArtist,
                    score = bestScore + if (isPrimary) 0.01f else 0f,
                    isPrimary = isPrimary,
                    track = track
                )
            }
        }

        if (candidates.isEmpty()) return null
        val top = candidates.maxByOrNull { it.score } ?: return null
        val targetCanonicalArtist = normalize(top.displayName, stripFeatTail = true)

        // Include all tracks sharing that matched artist (primary first, sorted cleanly by album/track/title)
        val matchedTracks = candidates
            .filter { cand ->
                cand.score >= MATCH_THRESHOLD &&
                    similarity(normalize(cand.displayName, stripFeatTail = true), targetCanonicalArtist, language) >= 0.85f
            }
            .sortedWith(
                compareByDescending<ArtistCandidate> { it.isPrimary }
                    .thenBy { it.track.album.lowercase(Locale.ROOT) }
                    .thenBy { it.track.trackNumber }
                    .thenBy { it.track.title.lowercase(Locale.ROOT) }
            )
            .map { it.track }
            .distinctBy { it.id to it.uri }

        if (matchedTracks.isEmpty()) return null
        return SearchMatchResult(
            success = true,
            matchedType = SearchMatchResult.TYPE_ARTIST,
            matchedTitle = matchedTracks.first().title,
            matchedArtist = top.displayName,
            queue = matchedTracks,
            score = top.score.coerceAtMost(1f)
        )
    }

    private fun findBestFolderOrAlbum(
        tracks: List<TrackEntity>,
        normalizedQuery: String,
        language: String
    ): SearchMatchResult? {
        val folderMatch = findFolderMatch(tracks, normalizedQuery, language)
        val albumMatch = findAlbumMatch(tracks, normalizedQuery, language)
        return when {
            folderMatch == null -> albumMatch
            albumMatch == null -> folderMatch
            folderMatch.score >= albumMatch.score -> folderMatch
            else -> albumMatch
        }
    }

    private fun findFolderMatch(
        tracks: List<TrackEntity>,
        normalizedQuery: String,
        language: String
    ): SearchMatchResult? {
        // Group tracks by folder label and any parent folder segments inside relativePath
        val folderBuckets = LinkedHashMap<String, MutableList<TrackEntity>>()
        for (track in tracks) {
            val labels = LinkedHashSet<String>()
            val primaryFolder = track.folderName.trim()
            if (primaryFolder.lowercase(Locale.ROOT) !in unknownPlaceholders) {
                labels += primaryFolder
            }
            if (track.relativePath.isNotBlank()) {
                val segments = track.relativePath.split('/')
                if (segments.size >= 2) {
                    segments.dropLast(1).forEach { seg ->
                        val cleanSeg = seg.trim()
                        if (cleanSeg.isNotBlank() && cleanSeg.lowercase(Locale.ROOT) !in unknownPlaceholders) {
                            labels += cleanSeg
                        }
                    }
                }
            }
            labels.forEach { label ->
                folderBuckets.getOrPut(label) { mutableListOf() }.add(track)
            }
        }

        var bestLabel: String? = null
        var bestScore = 0f
        var bestTracks: List<TrackEntity> = emptyList()

        for ((label, bucketTracks) in folderBuckets) {
            val normFolder = normalize(label, stripFeatTail = false)
            if (normFolder.isBlank()) continue
            val score = similarity(normalizedQuery, normFolder, language)
            if (score >= MATCH_THRESHOLD && score > bestScore) {
                bestScore = score
                bestLabel = label
                bestTracks = bucketTracks
            }
        }

        if (bestLabel == null || bestTracks.isEmpty()) return null
        val ordered = bestTracks
            .distinctBy { it.id to it.uri }
            .sortedWith(
                compareBy<TrackEntity> { it.trackNumber }
                    .thenBy { it.title.lowercase(Locale.ROOT) }
            )
        val dominantArtist = ordered
            .map { it.artist.trim() }
            .filter { it.lowercase(Locale.ROOT) !in unknownPlaceholders }
            .groupingBy { it }
            .eachCount()
            .maxByOrNull { it.value }
            ?.key
            ?: ""

        return SearchMatchResult(
            success = true,
            matchedType = SearchMatchResult.TYPE_FOLDER,
            matchedTitle = bestLabel,
            matchedArtist = dominantArtist,
            queue = ordered,
            score = bestScore
        )
    }

    private fun findAlbumMatch(
        tracks: List<TrackEntity>,
        normalizedQuery: String,
        language: String
    ): SearchMatchResult? {
        val albumBuckets = LinkedHashMap<String, MutableList<TrackEntity>>()
        for (track in tracks) {
            val album = track.album.trim()
            if (album.lowercase(Locale.ROOT) in unknownPlaceholders) continue
            albumBuckets.getOrPut(album) { mutableListOf() }.add(track)
        }

        var bestAlbum: String? = null
        var bestScore = 0f
        var bestTracks: List<TrackEntity> = emptyList()

        for ((album, bucketTracks) in albumBuckets) {
            val normAlbum = normalize(album, stripFeatTail = true)
            if (normAlbum.isBlank()) continue
            val score = similarity(normalizedQuery, normAlbum, language)
            if (score >= MATCH_THRESHOLD && score > bestScore) {
                bestScore = score
                bestAlbum = album
                bestTracks = bucketTracks
            }
        }

        if (bestAlbum == null || bestTracks.isEmpty()) return null
        val ordered = bestTracks
            .distinctBy { it.id to it.uri }
            .sortedWith(
                compareBy<TrackEntity> { it.trackNumber }
                    .thenBy { it.title.lowercase(Locale.ROOT) }
            )
        val dominantArtist = ordered
            .map { it.artist.trim() }
            .filter { it.lowercase(Locale.ROOT) !in unknownPlaceholders }
            .groupingBy { it }
            .eachCount()
            .maxByOrNull { it.value }
            ?.key
            ?: ""

        return SearchMatchResult(
            success = true,
            matchedType = SearchMatchResult.TYPE_ALBUM,
            matchedTitle = bestAlbum,
            matchedArtist = dominantArtist,
            queue = ordered,
            score = bestScore
        )
    }

    private fun findTitleMatch(
        tracks: List<TrackEntity>,
        normalizedQuery: String,
        language: String
    ): SearchMatchResult? {
        var bestTrack: TrackEntity? = null
        var bestScore = 0f

        for (track in tracks) {
            val normTitle = normalize(track.title, stripFeatTail = true)
            val titleScore = if (normTitle.isNotBlank()) similarity(normalizedQuery, normTitle, language) else 0f

            val normFullTitle = normalize(track.title, stripFeatTail = false)
            val fullScore = if (normFullTitle.isNotBlank()) similarity(normalizedQuery, normFullTitle, language) else 0f

            val parsedFromPath = if (track.relativePath.isNotBlank()) {
                FilenameMetadataParser.parse(track.relativePath, folderName = track.folderName).title
            } else ""
            val normPathTitle = normalize(parsedFromPath, stripFeatTail = true)
            val pathScore = if (normPathTitle.isNotBlank()) similarity(normalizedQuery, normPathTitle, language) else 0f

            val score = maxOf(titleScore, fullScore, pathScore)
            if (score >= MATCH_THRESHOLD && score > bestScore) {
                bestScore = score
                bestTrack = track
            }
        }

        val winner = bestTrack ?: return null

        // Queue best matching track first, followed by related tracks in same folder or album
        val related = tracks.filter { candidate ->
            if (candidate.uri == winner.uri && candidate.id == winner.id) return@filter false
            val sameAlbum = winner.album.isNotBlank() &&
                winner.album.lowercase(Locale.ROOT) !in unknownPlaceholders &&
                candidate.album.equals(winner.album, ignoreCase = true)
            val sameFolder = winner.folderName.isNotBlank() &&
                winner.folderName.lowercase(Locale.ROOT) !in unknownPlaceholders &&
                candidate.folderName.equals(winner.folderName, ignoreCase = true)
            sameAlbum || sameFolder
        }.sortedWith(
            compareBy<TrackEntity> { !it.album.equals(winner.album, ignoreCase = true) }
                .thenBy { it.trackNumber }
                .thenBy { it.title.lowercase(Locale.ROOT) }
        )

        val queue = (listOf(winner) + related).distinctBy { it.id to it.uri }
        return SearchMatchResult(
            success = true,
            matchedType = SearchMatchResult.TYPE_TITLE,
            matchedTitle = winner.title,
            matchedArtist = winner.artist,
            queue = queue,
            score = bestScore
        )
    }

    fun normalize(raw: String, stripFeatTail: Boolean = true): String {
        if (raw.isBlank()) return ""
        var text = raw.lowercase(Locale.ROOT)
        text = Normalizer.normalize(text, Normalizer.Form.NFD)
        text = diacriticsRegex.replace(text, "")
        text = if (stripFeatTail) {
            featRegex.replace(text, " ")
        } else {
            featWordRegex.replace(text, " ")
        }
        text = nonAlnumRegex.replace(text, " ")
        text = multiSpaceRegex.replace(text, " ").trim()
        return text
    }

    private fun splitArtists(rawArtist: String): List<String> {
        val withoutFeatTag = featWordRegex.replace(rawArtist, ",")
        return withoutFeatTag.split(collabSeparatorRegex)
            .map { it.trim() }
            .filter { it.isNotBlank() }
    }

    /**
     * Blended normalized Levenshtein + token-overlap + bilingual ES/EN phonetic similarity in 0.0f..1.0f.
     */
    fun similarity(queryNorm: String, candidateNorm: String, language: String = "es"): Float {
        if (queryNorm.isBlank() || candidateNorm.isBlank()) return 0f
        if (queryNorm == candidateNorm) return 1.0f

        val rawLev = levenshteinSimilarity(queryNorm, candidateNorm)

        val qPhon = phoneticPhrase(queryNorm, language)
        val cPhon = phoneticPhrase(candidateNorm, language)
        val phonLev = if (qPhon.isNotBlank() && cPhon.isNotBlank()) {
            if (qPhon == cPhon) 1.0f else levenshteinSimilarity(qPhon, cPhon)
        } else 0f

        val qTokens = queryNorm.split(' ').filter { it.isNotBlank() }
        val cTokens = candidateNorm.split(' ').filter { it.isNotBlank() }
        val tokenOverlap = computeTokenOverlap(qTokens, cTokens, language)

        // Word-boundary substring containment bonus (e.g. query "karol g" in "karol g ft shakira")
        val paddedC = " $candidateNorm "
        val paddedQ = " $queryNorm "
        val containmentBonus = if (paddedC.contains(paddedQ) && queryNorm.length >= 3) {
            val coverage = (queryNorm.length.toFloat() / candidateNorm.length.toFloat()).coerceIn(0f, 1f)
            0.78f + 0.20f * coverage
        } else if (paddedQ.contains(paddedC) && candidateNorm.length >= 4) {
            val coverage = (candidateNorm.length.toFloat() / queryNorm.length.toFloat()).coerceIn(0f, 1f)
            0.74f + 0.20f * coverage
        } else {
            0f
        }

        val blended = 0.34f * rawLev + 0.33f * phonLev + 0.33f * tokenOverlap
        val phoneticHeavy = if (phonLev >= 0.90f && tokenOverlap >= 0.80f) {
            0.28f * rawLev + 0.47f * phonLev + 0.25f * tokenOverlap
        } else 0f
        val exactPhoneticBoost = if (qPhon == cPhon && qPhon.length >= 3) {
            if (rawLev >= 0.20f) 0.76f + 0.24f * rawLev else 0.72f
        } else 0f

        return maxOf(blended, phoneticHeavy, exactPhoneticBoost, containmentBonus).coerceIn(0f, 1f)
    }

    private fun computeTokenOverlap(
        qTokens: List<String>,
        cTokens: List<String>,
        language: String
    ): Float {
        if (qTokens.isEmpty() || cTokens.isEmpty()) return 0f
        var queryMatchSum = 0f
        for (qt in qTokens) {
            var bestTokenMatch = 0f
            val qtPhon = phoneticToken(qt, language)
            for (ct in cTokens) {
                val raw = levenshteinSimilarity(qt, ct)
                val ctPhon = phoneticToken(ct, language)
                val phon = if (qtPhon == ctPhon) 1.0f else levenshteinSimilarity(qtPhon, ctPhon)
                val score = if (qtPhon == ctPhon && qtPhon.length >= 3) {
                    maxOf(raw, 0.20f * raw + 0.80f * phon)
                } else if (qtPhon == ctPhon) {
                    maxOf(raw, 0.30f * raw + 0.70f * phon)
                } else {
                    0.45f * raw + 0.55f * phon
                }
                if (score > bestTokenMatch) bestTokenMatch = score
            }
            queryMatchSum += bestTokenMatch
        }
        val recall = queryMatchSum / qTokens.size.toFloat()
        val lengthPenalty = (min(qTokens.size, cTokens.size).toFloat() /
            max(qTokens.size, cTokens.size).toFloat()).coerceIn(0.45f, 1.0f)
        return recall * (0.65f + 0.35f * lengthPenalty)
    }

    /**
     * Produces a bilingual Spanish/English phonetic signature string for a normalized token.
     */
    internal fun phoneticToken(token: String, language: String = "es"): String {
        if (token.isBlank()) return ""
        // Standalone spoken letter equivalences (e.g., "Karol G" <-> "Carol Ji", "J Balvin" <-> "Jay/Jota Balvin")
        when (token) {
            "g", "ge", "gee", "ji" -> return "ji"
            "j", "jay", "jei", "jota" -> return "jei"
            "k", "ka", "kei" -> return "ka"
        }

        var s = token

        // Silent-e English vowel shift for STT words like "fate" -> "feit", "fade" -> "feid", "mike" -> "maik"
        s = s.replace(Regex("""^([bcdfghjklmnpqrstvwxyz]{1,2})a([bcdfghjklmnpqrstvwxyz])e$"""), "$1ei$2")
        s = s.replace(Regex("""^([bcdfghjklmnpqrstvwxyz]{1,2})i([bcdfghjklmnpqrstvwxyz])e$"""), "$1ai$2")

        // Spanish & English grapheme equivalences
        s = s.replace("xx", "ch")
        s = s.replace("sh", "ch")
        s = s.replace("ph", "f")
        s = s.replace(Regex("""qu([ei])"""), "k$1")
        s = s.replace("qu", "k")
        s = s.replace(Regex("""gu([ei])"""), "g$1")
        s = s.replace(Regex("""c([ei])"""), "s$1")
        s = s.replace("ck", "k")
        s = s.replace("c", "k")
        s = s.replace(Regex("""g([ei])"""), "j$1")
        s = s.replace("ll", "y")
        s = s.replace("v", "b")
        s = s.replace("z", "s")
        s = s.replace("w", "u")
        s = s.replace("ee", "i")
        s = s.replace("oo", "u")
        s = s.replace("ow", "au")
        s = s.replace("ou", "au")

        // Silent 'h' except inside 'ch'
        s = s.replace("ch", "#CH#").replace("h", "").replace("#CH#", "ch")

        // Semivowel 'y' -> 'i'
        s = s.replace("y", "i")

        // Common English /ʌ/ (bunny -> bani) when language is mixed ES/EN
        if (s.contains("un") && s.endsWith("i")) {
            s = s.replace("uni", "ani")
        }

        // Collapse repeated consecutive characters (e.g. "blessd" -> "blesd", "bizarrap" -> "bisarap")
        val collapsed = StringBuilder(s.length)
        var lastChar = '\u0000'
        for (ch in s) {
            if (ch != lastChar) {
                collapsed.append(ch)
                lastChar = ch
            }
        }
        var res = collapsed.toString()

        // Fold terminal voiceless/voiced alveolar stop ('t' -> 'd', so "feit" <-> "feid")
        if (res.length >= 3 && res.endsWith("t")) {
            res = res.dropLast(1) + "d"
        }

        return res
    }

    internal fun phoneticPhrase(phraseNorm: String, language: String = "es"): String {
        if (phraseNorm.isBlank()) return ""
        return phraseNorm.split(' ')
            .filter { it.isNotBlank() }
            .joinToString(" ") { phoneticToken(it, language) }
    }

    fun levenshteinSimilarity(a: String, b: String): Float {
        if (a == b) return 1.0f
        if (a.isEmpty() || b.isEmpty()) return 0f
        val dist = levenshteinDistance(a, b)
        val maxLen = max(a.length, b.length)
        return (1.0f - dist.toFloat() / maxLen.toFloat()).coerceIn(0f, 1f)
    }

    fun levenshteinDistance(a: String, b: String): Int {
        val m = a.length
        val n = b.length
        if (m == 0) return n
        if (n == 0) return m

        var prev = IntArray(n + 1) { it }
        var curr = IntArray(n + 1)

        for (i in 1..m) {
            curr[0] = i
            val ca = a[i - 1]
            for (j in 1..n) {
                val cost = if (ca == b[j - 1]) 0 else 1
                curr[j] = min(
                    min(curr[j - 1] + 1, prev[j] + 1),
                    prev[j - 1] + cost
                )
            }
            val tmp = prev
            prev = curr
            curr = tmp
        }
        return prev[n]
    }
}
