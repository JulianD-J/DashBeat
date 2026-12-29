package com.example.media

import android.content.Context
import android.media.MediaMetadataRetriever
import android.net.Uri
import java.io.File
import java.io.InputStream
import java.nio.charset.Charset
import java.nio.charset.StandardCharsets

data class AcousticTags(
    val genre: String? = null,
    val releaseYear: Int? = null,
    val bpm: Int? = null,
    val replayGainDb: Float? = null
)

/**
 * Lightweight ID3v2 (TBPM, TCON, TYER, TDRC, TXXX ReplayGain) + FLAC/OGG/MP4 ReplayGain +
 * MediaMetadataRetriever acoustic tag parser.
 * Reads small header windows so batch indexing stays well under 15 MB heap.
 */
object Id3AcousticExtractor {

    private val id3v1Genres = listOf(
        "Blues", "Classic Rock", "Country", "Dance", "Disco", "Funk", "Grunge", "Hip-Hop",
        "Jazz", "Metal", "New Age", "Oldies", "Other", "Pop", "R&B", "Rap", "Reggae", "Rock",
        "Techno", "Industrial", "Alternative", "Ska", "Death Metal", "Pranks", "Soundtrack",
        "Euro-Techno", "Ambient", "Trip-Hop", "Vocal", "Jazz+Funk", "Fusion", "Trance",
        "Classical", "Instrumental", "Acid", "House", "Game", "Sound Clip", "Gospel", "Noise",
        "AlternRock", "Bass", "Soul", "Punk", "Space", "Meditative", "Instrumental Pop",
        "Instrumental Rock", "Ethnic", "Gothic", "Darkwave", "Techno-Industrial", "Electronic",
        "Pop-Folk", "Eurodance", "Dream", "Southern Rock", "Comedy", "Cult", "Gangsta",
        "Top 40", "Christian Rap", "Pop/Funk", "Jungle", "Native American", "Cabaret",
        "New Wave", "Psychadelic", "Rave", "Showtunes", "Trailer", "Lo-Fi", "Tribal",
        "Acid Punk", "Acid Jazz", "Polka", "Retro", "Musical", "Rock & Roll", "Hard Rock"
    )

    fun extractFromRetrieverAndFile(
        retriever: MediaMetadataRetriever,
        file: File
    ): AcousticTags {
        val rawGenre = runCatching { retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_GENRE) }.getOrNull()
        val rawYear = runCatching { retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_YEAR) }.getOrNull()
            ?: runCatching { retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DATE) }.getOrNull()
        val headerTags = runCatching {
            file.inputStream().use { parseStreamTags(it) }
        }.getOrDefault(AcousticTags())

        return AcousticTags(
            genre = normalizeGenre(rawGenre) ?: headerTags.genre,
            releaseYear = parseYear(rawYear) ?: headerTags.releaseYear,
            bpm = headerTags.bpm,
            replayGainDb = headerTags.replayGainDb
        )
    }

    fun extractFromRetrieverAndUri(
        context: Context,
        retriever: MediaMetadataRetriever,
        uri: Uri
    ): AcousticTags {
        val rawGenre = runCatching { retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_GENRE) }.getOrNull()
        val rawYear = runCatching { retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_YEAR) }.getOrNull()
            ?: runCatching { retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DATE) }.getOrNull()
        val headerTags = runCatching {
            context.contentResolver.openInputStream(uri)?.use { parseStreamTags(it) }
        }.getOrNull() ?: AcousticTags()

        return AcousticTags(
            genre = normalizeGenre(rawGenre) ?: headerTags.genre,
            releaseYear = parseYear(rawYear) ?: headerTags.releaseYear,
            bpm = headerTags.bpm,
            replayGainDb = headerTags.replayGainDb
        )
    }

    fun parseStreamTags(input: InputStream): AcousticTags {
        val buffered = input.buffered(16 * 1024)
        buffered.mark(16)
        val probe = ByteArray(12)
        val read = buffered.read(probe)
        buffered.reset()
        if (read < 4) return AcousticTags()

        return when {
            probe[0] == 'I'.code.toByte() &&
                probe[1] == 'D'.code.toByte() &&
                probe[2] == '3'.code.toByte() -> parseId3v2Tags(buffered)
            probe[0] == 'f'.code.toByte() &&
                probe[1] == 'L'.code.toByte() &&
                probe[2] == 'a'.code.toByte() &&
                probe[3] == 'C'.code.toByte() -> parseVorbisCommentWindow(buffered)
            probe[0] == 'O'.code.toByte() &&
                probe[1] == 'g'.code.toByte() &&
                probe[2] == 'g'.code.toByte() &&
                probe[3] == 'S'.code.toByte() -> parseVorbisCommentWindow(buffered)
            read >= 8 &&
                probe[4] == 'f'.code.toByte() &&
                probe[5] == 't'.code.toByte() &&
                probe[6] == 'y'.code.toByte() &&
                probe[7] == 'p'.code.toByte() -> parseMp4ReplayGainWindow(buffered)
            else -> AcousticTags()
        }
    }

    fun parseId3v2Tags(input: InputStream): AcousticTags {
        val header = ByteArray(10)
        if (input.read(header) < 10) return AcousticTags()
        if (header[0] != 'I'.code.toByte() ||
            header[1] != 'D'.code.toByte() ||
            header[2] != '3'.code.toByte()
        ) {
            return AcousticTags()
        }

        val majorVersion = header[3].toInt() and 0xFF
        val flags = header[5].toInt() and 0xFF
        val tagSize = syncSafeInt(header[6], header[7], header[8], header[9])
        if (tagSize <= 0) return AcousticTags()

        val readLimit = tagSize.coerceAtMost(128 * 1024)
        val buffer = ByteArray(readLimit)
        var totalRead = 0
        while (totalRead < readLimit) {
            val n = input.read(buffer, totalRead, readLimit - totalRead)
            if (n <= 0) break
            totalRead += n
        }
        if (totalRead <= 10) return AcousticTags()

        var pos = 0
        if ((flags and 0x40) != 0 && totalRead >= 4) {
            val extSize = if (majorVersion >= 4) {
                syncSafeInt(buffer[0], buffer[1], buffer[2], buffer[3])
            } else {
                bigEndianInt(buffer[0], buffer[1], buffer[2], buffer[3])
            }
            pos += extSize.coerceIn(0, totalRead)
        }

        var genre: String? = null
        var releaseYear: Int? = null
        var bpm: Int? = null
        var trackGainDb: Float? = null
        var albumGainDb: Float? = null

        val frameHeaderSize = if (majorVersion >= 3) 10 else 6
        while (pos + frameHeaderSize <= totalRead) {
            if (buffer[pos] == 0.toByte()) break

            val frameId: String
            val frameSize: Int
            if (majorVersion >= 3) {
                frameId = String(buffer, pos, 4, StandardCharsets.ISO_8859_1)
                frameSize = if (majorVersion == 4) {
                    syncSafeInt(buffer[pos + 4], buffer[pos + 5], buffer[pos + 6], buffer[pos + 7])
                } else {
                    bigEndianInt(buffer[pos + 4], buffer[pos + 5], buffer[pos + 6], buffer[pos + 7])
                }
                pos += 10
            } else {
                frameId = String(buffer, pos, 3, StandardCharsets.ISO_8859_1)
                frameSize = ((buffer[pos + 3].toInt() and 0xFF) shl 16) or
                    ((buffer[pos + 4].toInt() and 0xFF) shl 8) or
                    (buffer[pos + 5].toInt() and 0xFF)
                pos += 6
            }

            if (frameSize <= 0 || pos + frameSize > totalRead) break

            when (frameId) {
                "TBPM", "TBP" -> {
                    val text = decodeTextFrame(buffer, pos, frameSize)
                    bpm = parseBpm(text) ?: bpm
                }
                "TCON", "TCO" -> {
                    val text = decodeTextFrame(buffer, pos, frameSize)
                    genre = normalizeGenre(text) ?: genre
                }
                "TYER", "TDRC", "TYE" -> {
                    val text = decodeTextFrame(buffer, pos, frameSize)
                    releaseYear = parseYear(text) ?: releaseYear
                }
                "TXXX", "TXX" -> {
                    val (desc, value) = decodeUserTextFrame(buffer, pos, frameSize)
                    when {
                        desc.equals("REPLAYGAIN_TRACK_GAIN", ignoreCase = true) -> {
                            trackGainDb = parseReplayGainDb(value) ?: trackGainDb
                        }
                        desc.equals("REPLAYGAIN_ALBUM_GAIN", ignoreCase = true) -> {
                            albumGainDb = parseReplayGainDb(value) ?: albumGainDb
                        }
                    }
                }
            }
            pos += frameSize
        }

        return AcousticTags(
            genre = genre,
            releaseYear = releaseYear,
            bpm = bpm,
            replayGainDb = trackGainDb ?: albumGainDb
        )
    }

    private fun parseVorbisCommentWindow(input: InputStream): AcousticTags {
        val window = ByteArray(128 * 1024)
        var total = 0
        while (total < window.size) {
            val n = input.read(window, total, window.size - total)
            if (n <= 0) break
            total += n
        }
        if (total <= 12) return AcousticTags()
        val text = String(window, 0, total, StandardCharsets.UTF_8)
        val trackGain = Regex("(?i)REPLAYGAIN_TRACK_GAIN=([-+]?\\d+(?:[.,]\\d+)?)")
            .find(text)?.groupValues?.get(1)?.let { parseReplayGainDb(it) }
        val albumGain = Regex("(?i)REPLAYGAIN_ALBUM_GAIN=([-+]?\\d+(?:[.,]\\d+)?)")
            .find(text)?.groupValues?.get(1)?.let { parseReplayGainDb(it) }
        val bpm = Regex("(?i)(?:BPM|TEMPO)=(\\d{2,3}(?:\\.\\d+)?)")
            .find(text)?.groupValues?.get(1)?.let { parseBpm(it) }
        val genre = Regex("(?i)GENRE=([^\\r\\n\\u0000]{2,32})")
            .find(text)?.groupValues?.get(1)?.let { normalizeGenre(it) }
        return AcousticTags(
            genre = genre,
            bpm = bpm,
            replayGainDb = trackGain ?: albumGain
        )
    }

    private fun parseMp4ReplayGainWindow(input: InputStream): AcousticTags {
        val window = ByteArray(128 * 1024)
        var total = 0
        while (total < window.size) {
            val n = input.read(window, total, window.size - total)
            if (n <= 0) break
            total += n
        }
        if (total <= 16) return AcousticTags()
        val text = String(window, 0, total, StandardCharsets.ISO_8859_1)
        val trackMatch = Regex("(?i)replaygain_track_gain.{0,40}?([-+]?\\d+(?:[.,]\\d+)?)\\s*(?:dB)?")
            .find(text)?.groupValues?.get(1)?.let { parseReplayGainDb(it) }
        val albumMatch = Regex("(?i)replaygain_album_gain.{0,40}?([-+]?\\d+(?:[.,]\\d+)?)\\s*(?:dB)?")
            .find(text)?.groupValues?.get(1)?.let { parseReplayGainDb(it) }
        return AcousticTags(replayGainDb = trackMatch ?: albumMatch)
    }

    fun parseReplayGainDb(raw: String?): Float? {
        val cleaned = raw?.trim()?.replace(',', '.') ?: return null
        val number = Regex("[-+]?\\d+(?:\\.\\d+)?").find(cleaned)?.value?.toFloatOrNull() ?: return null
        return number.takeIf { it in -24f..24f }
    }

    private fun decodeTextFrame(buf: ByteArray, offset: Int, length: Int): String {
        if (length <= 1) return ""
        val encodingByte = buf[offset].toInt() and 0xFF
        val charset: Charset = when (encodingByte) {
            1 -> Charsets.UTF_16
            2 -> Charsets.UTF_16BE
            3 -> Charsets.UTF_8
            else -> StandardCharsets.ISO_8859_1
        }
        return runCatching {
            String(buf, offset + 1, length - 1, charset)
                .replace("\u0000", "")
                .trim()
        }.getOrDefault("")
    }

    private fun decodeUserTextFrame(buf: ByteArray, offset: Int, length: Int): Pair<String, String> {
        if (length <= 2) return "" to ""
        val encodingByte = buf[offset].toInt() and 0xFF
        val charset: Charset = when (encodingByte) {
            1 -> Charsets.UTF_16
            2 -> Charsets.UTF_16BE
            3 -> Charsets.UTF_8
            else -> StandardCharsets.ISO_8859_1
        }
        val payload = runCatching {
            String(buf, offset + 1, length - 1, charset)
        }.getOrDefault("")
        val parts = payload.split('\u0000').filter { it.isNotBlank() }
        val desc = parts.getOrNull(0)?.trim().orEmpty()
        val value = parts.getOrNull(1)?.trim().orEmpty()
        return desc to value
    }

    fun normalizeGenre(raw: String?): String? {
        val cleaned = raw?.trim()?.takeIf { it.isNotEmpty() } ?: return null
        // Resolve numeric ID3v1 genre codes like "(17)" or "17"
        val parenMatch = Regex("^\\((\\d{1,3})\\)(.*)$").find(cleaned)
        if (parenMatch != null) {
            val suffix = parenMatch.groupValues[2].trim()
            if (suffix.isNotEmpty()) return suffix
            val idx = parenMatch.groupValues[1].toIntOrNull()
            if (idx != null && idx in id3v1Genres.indices) return id3v1Genres[idx]
        }
        val numOnly = cleaned.toIntOrNull()
        if (numOnly != null && numOnly in id3v1Genres.indices) {
            return id3v1Genres[numOnly]
        }
        return cleaned.takeIf { !it.equals("unknown", ignoreCase = true) }
    }

    fun parseYear(raw: String?): Int? {
        val cleaned = raw?.trim() ?: return null
        val match = Regex("(19\\d{2}|20\\d{2})").find(cleaned) ?: return null
        return match.value.toIntOrNull()?.takeIf { it in 1900..2100 }
    }

    fun parseBpm(raw: String?): Int? {
        val cleaned = raw?.trim()?.replace(',', '.') ?: return null
        val number = Regex("\\d+(?:\\.\\d+)?").find(cleaned)?.value?.toFloatOrNull() ?: return null
        val rounded = kotlin.math.round(number).toInt()
        return rounded.takeIf { it in 35..260 }
    }

    private fun syncSafeInt(b0: Byte, b1: Byte, b2: Byte, b3: Byte): Int {
        return ((b0.toInt() and 0x7F) shl 21) or
            ((b1.toInt() and 0x7F) shl 14) or
            ((b2.toInt() and 0x7F) shl 7) or
            (b3.toInt() and 0x7F)
    }

    private fun bigEndianInt(b0: Byte, b1: Byte, b2: Byte, b3: Byte): Int {
        return ((b0.toInt() and 0xFF) shl 24) or
            ((b1.toInt() and 0xFF) shl 16) or
            ((b2.toInt() and 0xFF) shl 8) or
            (b3.toInt() and 0xFF)
    }
}
