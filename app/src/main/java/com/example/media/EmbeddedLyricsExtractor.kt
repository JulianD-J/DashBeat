package com.example.media

import android.content.Context
import android.net.Uri
import androidx.documentfile.provider.DocumentFile
import java.io.BufferedInputStream
import java.io.ByteArrayOutputStream
import java.io.EOFException
import java.io.File
import java.io.FileInputStream
import java.io.InputStream
import java.nio.ByteBuffer
import java.nio.charset.Charset
import java.nio.charset.StandardCharsets

data class LyricLine(
    val text: String,
    val timestampMs: Long? = null
)

data class TrackLyrics(
    val lines: List<LyricLine>,
    val isSynced: Boolean,
    val sourceFormat: String
) {
    val rawText: String
        get() = lines.joinToString("\n") { it.text }
}

/**
 * Pure Kotlin offline embedded + sidecar (.lrc) lyrics extractor for car-unit audio files.
 * Checks sibling `<track_basename>.lrc` files (file:// and persisted SAF trees) first, then reads
 * real embedded tags directly from audio headers without network calls:
 * - ID3v2 (v2.2 / v2.3 / v2.4): SYLT/SLT (synced), USLT/ULT (unsynced & LRC), TXXX:LYRICS
 * - FLAC / OGG (Vorbis / Opus): LYRICS, UNSYNCEDLYRICS, SYNCEDLYRICS comments
 * - MP4 / M4A / ALAC / AAC: moov -> udta -> meta -> ilst -> ©lyr atom
 *
 * Returns null whenever neither a sidecar .lrc nor real embedded lyrics exist.
 */
object EmbeddedLyricsExtractor {

    private const val MAX_METADATA_BYTES = 2 * 1024 * 1024
    private val lrcTagRegex = Regex("""\[(\d{1,3}):(\d{2})(?:[.:](\d{1,3}))?]""")
    private val lrcMetaLineRegex = Regex("""^\[(?:ar|ti|al|au|by|length|offset|re|ve):.*]$""", RegexOption.IGNORE_CASE)

    fun extractWithSidecar(
        context: Context,
        uri: Uri,
        relativePath: String = "",
        parentTreeUris: List<String> = emptyList()
    ): TrackLyrics? {
        // 1. Check sibling <basename>.lrc for file:// paths
        if (uri.scheme.equals("file", ignoreCase = true)) {
            val path = uri.path
            if (!path.isNullOrBlank()) {
                val audioFile = File(path)
                findSiblingLrcFile(audioFile)?.let { lrcFile ->
                    readLrcStream(lrcFile.inputStream(), "Sidecar .LRC")?.let { return it }
                }
            }
        }

        // 2. Check sibling <basename>.lrc in persisted SAF DocumentFile trees
        val baseName = relativePath.substringAfterLast('/').substringBeforeLast('.')
            .ifBlank {
                runCatching { DocumentFile.fromSingleUri(context, uri)?.name }
                    .getOrNull()?.substringBeforeLast('.').orEmpty()
            }
        if (baseName.isNotBlank() && parentTreeUris.isNotEmpty()) {
            val targetLrcName = "$baseName.lrc"
            val subFolderParts = relativePath.replace('\\', '/')
                .substringBeforeLast('/', "")
                .split('/')
                .filter { it.isNotBlank() }
            for (treeUriStr in parentTreeUris) {
                val parsedTree = runCatching { Uri.parse(treeUriStr) }.getOrNull() ?: continue
                val rootDoc = runCatching { DocumentFile.fromTreeUri(context, parsedTree) }.getOrNull() ?: continue
                var targetDir: DocumentFile? = rootDoc
                for (part in subFolderParts) {
                    val child = targetDir?.findFile(part)
                    if (child != null && child.isDirectory) {
                        targetDir = child
                    }
                }
                val lrcDoc = targetDir?.findFile(targetLrcName)
                    ?: rootDoc.findFile(targetLrcName)
                if (lrcDoc != null && lrcDoc.isFile) {
                    val opened = runCatching { context.contentResolver.openInputStream(lrcDoc.uri) }.getOrNull()
                    if (opened != null) {
                        readLrcStream(opened, "Sidecar .LRC")?.let { return it }
                    }
                }
            }
        }

        // 3. Fallback to embedded audio tag lyrics
        return extractFromUri(context, uri)
    }

    fun findSiblingLrcFile(audioFile: File): File? {
        val parent = audioFile.parentFile ?: return null
        if (!parent.exists() || !parent.isDirectory) return null
        val exact = File(parent, "${audioFile.nameWithoutExtension}.lrc")
        if (exact.exists() && exact.isFile && exact.canRead()) return exact
        val targetLower = "${audioFile.nameWithoutExtension}.lrc".lowercase()
        return parent.listFiles()?.firstOrNull {
            it.isFile && it.canRead() && it.name.lowercase() == targetLower
        }
    }

    private fun readLrcStream(stream: InputStream, formatLabel: String): TrackLyrics? {
        return runCatching {
            stream.use { input ->
                val rawBytes = input.readBytes()
                if (rawBytes.isEmpty()) return@use null
                val text = decodeUtf8OrLatin1(rawBytes)
                parseLrcOrPlain(text, formatLabel)
            }
        }.getOrNull()
    }

    private fun decodeUtf8OrLatin1(bytes: ByteArray): String {
        val cleaned = if (bytes.size >= 3 &&
            bytes[0] == 0xEF.toByte() &&
            bytes[1] == 0xBB.toByte() &&
            bytes[2] == 0xBF.toByte()
        ) {
            bytes.copyOfRange(3, bytes.size)
        } else {
            bytes
        }
        return String(cleaned, StandardCharsets.UTF_8)
    }

    fun extractFromUri(context: Context, uri: Uri): TrackLyrics? {
        if (uri.scheme.equals("file", ignoreCase = true)) {
            val path = uri.path
            if (!path.isNullOrBlank()) {
                return extractFromFile(File(path))
            }
        }
        return runCatching {
            context.contentResolver.openInputStream(uri)?.use { stream ->
                extractFromStream(stream)
            }
        }.getOrNull()
    }

    fun extractFromFile(file: File): TrackLyrics? {
        if (!file.exists() || !file.isFile || !file.canRead() || file.length() < 12L) {
            return null
        }
        return runCatching {
            FileInputStream(file).use { fis ->
                extractFromStream(fis)
            }
        }.getOrNull()
    }

    fun extractFromStream(input: InputStream): TrackLyrics? {
        val buffered = BufferedInputStream(input, 32 * 1024)
        buffered.mark(64)
        val header = readUpTo(buffered, 16)
        buffered.reset()
        if (header.size < 4) return null

        return when {
            header[0] == 'I'.code.toByte() &&
                header[1] == 'D'.code.toByte() &&
                header[2] == '3'.code.toByte() -> parseId3v2(buffered)

            header[0] == 'f'.code.toByte() &&
                header[1] == 'L'.code.toByte() &&
                header[2] == 'a'.code.toByte() &&
                header[3] == 'C'.code.toByte() -> parseFlac(buffered)

            header[0] == 'O'.code.toByte() &&
                header[1] == 'g'.code.toByte() &&
                header[2] == 'g'.code.toByte() &&
                header[3] == 'S'.code.toByte() -> parseOgg(buffered)

            header.size >= 8 &&
                header[4] == 'f'.code.toByte() &&
                header[5] == 't'.code.toByte() &&
                header[6] == 'y'.code.toByte() &&
                header[7] == 'p'.code.toByte() -> parseMp4(buffered)

            else -> null
        }
    }

    fun parseLrcOrPlain(rawText: String, sourceFormat: String): TrackLyrics? {
        val cleaned = rawText.replace("\r\n", "\n").replace('\r', '\n').trim()
        if (cleaned.isEmpty()) return null

        val syncedLines = mutableListOf<LyricLine>()
        val rawLines = cleaned.lines()

        for (line in rawLines) {
            val trimmed = line.trim()
            if (trimmed.isEmpty() || lrcMetaLineRegex.matches(trimmed)) continue
            val matches = lrcTagRegex.findAll(trimmed).toList()
            if (matches.isNotEmpty()) {
                val content = lrcTagRegex.replace(trimmed, "").trim()
                val text = content.ifEmpty { "♪" }
                for (m in matches) {
                    val mins = m.groupValues[1].toLongOrNull() ?: continue
                    val secs = m.groupValues[2].toLongOrNull() ?: continue
                    val fracRaw = m.groupValues[3]
                    val millis = when (fracRaw.length) {
                        0 -> 0L
                        1 -> (fracRaw.toLongOrNull() ?: 0L) * 100L
                        2 -> (fracRaw.toLongOrNull() ?: 0L) * 10L
                        else -> fracRaw.take(3).toLongOrNull() ?: 0L
                    }
                    val totalMs = (mins * 60_000L) + (secs * 1_000L) + millis
                    syncedLines.add(LyricLine(text = text, timestampMs = totalMs))
                }
            }
        }

        if (syncedLines.isNotEmpty()) {
            val sorted = syncedLines.sortedBy { it.timestampMs ?: 0L }
            return TrackLyrics(
                lines = sorted,
                isSynced = true,
                sourceFormat = sourceFormat
            )
        }

        val plainLines = rawLines
            .map { it.trim() }
            .filter { it.isNotEmpty() }
            .map { LyricLine(text = it, timestampMs = null) }

        if (plainLines.isEmpty()) return null
        return TrackLyrics(
            lines = plainLines,
            isSynced = false,
            sourceFormat = sourceFormat
        )
    }

    // --- ID3v2 (v2.2 / v2.3 / v2.4) ---

    private fun parseId3v2(stream: InputStream): TrackLyrics? {
        val header = readExactOrNull(stream, 10) ?: return null
        if (header[0] != 'I'.code.toByte() || header[1] != 'D'.code.toByte() || header[2] != '3'.code.toByte()) {
            return null
        }
        val majorVersion = header[3].toInt() and 0xFF
        if (majorVersion !in 2..4) return null
        val flags = header[5].toInt() and 0xFF
        val tagSize = readSynchsafeInt(header, 6)
        if (tagSize <= 0 || tagSize > MAX_METADATA_BYTES * 2) return null

        val tagBytes = readExactOrNull(stream, tagSize.coerceAtMost(MAX_METADATA_BYTES)) ?: return null
        var pos = 0

        // Unsynchronization on entire tag isn't common cleanly, handle standard extended header skip for v2.3/v2.4
        if (majorVersion >= 3 && (flags and 0x40) != 0 && pos + 4 <= tagBytes.size) {
            val extSize = if (majorVersion == 4) readSynchsafeInt(tagBytes, pos) else readIntBE(tagBytes, pos) + 4
            if (extSize > 0) pos += extSize
        }

        var bestSynced: TrackLyrics? = null
        var bestUnsynced: String? = null
        var bestUnsyncedFormat = "ID3v2"

        while (pos < tagBytes.size) {
            if (tagBytes[pos] == 0.toByte()) break

            val frameId: String
            val frameSize: Int
            val headerBytes: Int
            if (majorVersion == 2) {
                if (pos + 6 > tagBytes.size) break
                frameId = String(tagBytes, pos, 3, StandardCharsets.ISO_8859_1)
                frameSize = ((tagBytes[pos + 3].toInt() and 0xFF) shl 16) or
                    ((tagBytes[pos + 4].toInt() and 0xFF) shl 8) or
                    (tagBytes[pos + 5].toInt() and 0xFF)
                headerBytes = 6
            } else {
                if (pos + 10 > tagBytes.size) break
                frameId = String(tagBytes, pos, 4, StandardCharsets.ISO_8859_1)
                frameSize = if (majorVersion == 4) {
                    readSynchsafeInt(tagBytes, pos + 4)
                } else {
                    readIntBE(tagBytes, pos + 4)
                }
                headerBytes = 10
            }

            pos += headerBytes
            if (frameSize <= 0 || pos + frameSize > tagBytes.size) break

            val frameData = tagBytes.copyOfRange(pos, pos + frameSize)
            pos += frameSize

            when (frameId) {
                "SYLT", "SLT" -> {
                    parseSyltFrame(frameData)?.let { sylt ->
                        if (bestSynced == null || sylt.lines.size > bestSynced!!.lines.size) {
                            bestSynced = sylt
                        }
                    }
                }
                "USLT", "ULT" -> {
                    val decoded = parseUsltFrame(frameData)
                    if (!decoded.isNullOrBlank() && bestUnsynced.isNullOrBlank()) {
                        bestUnsynced = decoded
                        bestUnsyncedFormat = "ID3 $frameId"
                    }
                }
                "TXXX", "TXX" -> {
                    val (desc, value) = parseTxxxFrame(frameData)
                    if (value.isNotBlank() && isLyricsFieldName(desc) && bestUnsynced.isNullOrBlank()) {
                        bestUnsynced = value
                        bestUnsyncedFormat = "ID3 TXXX"
                    }
                }
            }
        }

        if (bestSynced != null) return bestSynced
        return bestUnsynced?.let { parseLrcOrPlain(it, bestUnsyncedFormat) }
    }

    private fun parseUsltFrame(data: ByteArray): String? {
        if (data.size < 5) return null
        val encoding = data[0].toInt() and 0xFF
        // Bytes 1..3 = ISO-639-2 language code
        val afterDesc = skipNullTerminated(data, 4, encoding)
        if (afterDesc >= data.size) return null
        return decodeId3Text(data, afterDesc, data.size - afterDesc, encoding).trim().takeIf { it.isNotEmpty() }
    }

    private fun parseSyltFrame(data: ByteArray): TrackLyrics? {
        if (data.size < 7) return null
        val encoding = data[0].toInt() and 0xFF
        // Bytes 1..3 = lang, byte 4 = timestamp format (2 = ms, 1 = MPEG frames)
        val tsFormat = data[4].toInt() and 0xFF
        if (tsFormat != 2) return null
        // Byte 5 = content type
        var cursor = skipNullTerminated(data, 6, encoding)
        val lines = mutableListOf<LyricLine>()

        while (cursor < data.size) {
            val textEnd = findNullTerminator(data, cursor, encoding)
            val textLen = (textEnd - cursor).coerceAtLeast(0)
            val rawText = decodeId3Text(data, cursor, textLen, encoding).replace("\r", "").trim()
            val afterNull = textEnd + terminatorWidth(encoding)
            if (afterNull + 4 > data.size) break
            val timestampMs = readIntBE(data, afterNull).toLong() and 0xFFFFFFFFL
            cursor = afterNull + 4
            val cleanText = rawText.trim('\n', ' ')
            if (cleanText.isNotEmpty()) {
                lines.add(LyricLine(text = cleanText, timestampMs = timestampMs))
            }
        }
        if (lines.isEmpty()) return null
        return TrackLyrics(
            lines = lines.sortedBy { it.timestampMs ?: 0L },
            isSynced = true,
            sourceFormat = "ID3 SYLT"
        )
    }

    private fun parseTxxxFrame(data: ByteArray): Pair<String, String> {
        if (data.size < 2) return "" to ""
        val encoding = data[0].toInt() and 0xFF
        val descEnd = findNullTerminator(data, 1, encoding)
        val desc = decodeId3Text(data, 1, (descEnd - 1).coerceAtLeast(0), encoding).trim()
        val valStart = descEnd + terminatorWidth(encoding)
        if (valStart >= data.size) return desc to ""
        val value = decodeId3Text(data, valStart, data.size - valStart, encoding).trim()
        return desc to value
    }

    // --- FLAC (Vorbis Comment block type 4) ---

    private fun parseFlac(stream: InputStream): TrackLyrics? {
        val sig = readExactOrNull(stream, 4) ?: return null
        if (String(sig, StandardCharsets.ISO_8859_1) != "fLaC") return null

        var isLast = false
        while (!isLast) {
            val blockHeader = readExactOrNull(stream, 4) ?: break
            val firstByte = blockHeader[0].toInt() and 0xFF
            isLast = (firstByte and 0x80) != 0
            val blockType = firstByte and 0x7F
            val blockSize = ((blockHeader[1].toInt() and 0xFF) shl 16) or
                ((blockHeader[2].toInt() and 0xFF) shl 8) or
                (blockHeader[3].toInt() and 0xFF)

            if (blockSize < 0) break
            if (blockType == 4 && blockSize <= MAX_METADATA_BYTES) {
                val payload = readExactOrNull(stream, blockSize) ?: break
                parseVorbisCommentPayload(payload, "FLAC Vorbis")?.let { return it }
            } else {
                if (!skipFully(stream, blockSize.toLong())) break
            }
        }
        return null
    }

    // --- OGG (Vorbis / Opus comment packet) ---

    private fun parseOgg(stream: InputStream): TrackLyrics? {
        val packetBuffer = ByteArrayOutputStream()
        var pagesRead = 0

        while (pagesRead < 20 && packetBuffer.size() < MAX_METADATA_BYTES) {
            val pageHeader = readExactOrNull(stream, 27) ?: break
            if (pageHeader[0] != 'O'.code.toByte() ||
                pageHeader[1] != 'g'.code.toByte() ||
                pageHeader[2] != 'g'.code.toByte() ||
                pageHeader[3] != 'S'.code.toByte()
            ) {
                break
            }
            val numSegments = pageHeader[26].toInt() and 0xFF
            val lacing = readExactOrNull(stream, numSegments) ?: break
            var bodyLen = 0
            for (b in lacing) {
                bodyLen += (b.toInt() and 0xFF)
            }
            if (bodyLen <= 0 || bodyLen > MAX_METADATA_BYTES) break
            val body = readExactOrNull(stream, bodyLen) ?: break
            pagesRead++

            // Scan segments inside page for Vorbis (\x03vorbis) or Opus (OpusTags) comment header
            var segOffset = 0
            for (segLenByte in lacing) {
                val segLen = segLenByte.toInt() and 0xFF
                if (segOffset + segLen <= body.size) {
                    packetBuffer.write(body, segOffset, segLen)
                }
                segOffset += segLen
                if (segLen < 255) {
                    val pkt = packetBuffer.toByteArray()
                    packetBuffer.reset()
                    extractVorbisOrOpusComment(pkt)?.let { return it }
                }
            }
        }
        return null
    }

    private fun extractVorbisOrOpusComment(packet: ByteArray): TrackLyrics? {
        if (packet.size > 7 &&
            packet[0] == 3.toByte() &&
            String(packet, 1, 6, StandardCharsets.ISO_8859_1) == "vorbis"
        ) {
            val sub = packet.copyOfRange(7, packet.size)
            return parseVorbisCommentPayload(sub, "OGG Vorbis")
        }
        if (packet.size > 8 &&
            String(packet, 0, 8, StandardCharsets.ISO_8859_1) == "OpusTags"
        ) {
            val sub = packet.copyOfRange(8, packet.size)
            return parseVorbisCommentPayload(sub, "OpusTags")
        }
        return null
    }

    private fun parseVorbisCommentPayload(data: ByteArray, sourceFormat: String): TrackLyrics? {
        if (data.size < 8) return null
        var pos = 0
        val vendorLen = readIntLE(data, pos)
        pos += 4
        if (vendorLen < 0 || pos + vendorLen + 4 > data.size) return null
        pos += vendorLen

        val commentCount = readIntLE(data, pos)
        pos += 4
        if (commentCount <= 0 || commentCount > 2048) return null

        var syncedRaw: String? = null
        var unsyncedRaw: String? = null

        for (i in 0 until commentCount) {
            if (pos + 4 > data.size) break
            val len = readIntLE(data, pos)
            pos += 4
            if (len < 0 || pos + len > data.size) break
            val comment = String(data, pos, len, StandardCharsets.UTF_8)
            pos += len

            val eqIdx = comment.indexOf('=')
            if (eqIdx > 0) {
                val key = comment.substring(0, eqIdx).trim()
                val value = comment.substring(eqIdx + 1).trim()
                if (value.isNotEmpty()) {
                    when {
                        key.equals("SYNCEDLYRICS", ignoreCase = true) -> syncedRaw = value
                        isLyricsFieldName(key) && unsyncedRaw == null -> unsyncedRaw = value
                    }
                }
            }
        }

        val target = syncedRaw ?: unsyncedRaw ?: return null
        return parseLrcOrPlain(target, sourceFormat)
    }

    // --- MP4 / M4A / ALAC (moov -> udta -> meta -> ilst -> ©lyr -> data) ---

    private fun parseMp4(stream: InputStream): TrackLyrics? {
        while (true) {
            val boxHeader = readExactOrNull(stream, 8) ?: break
            var boxSize = readUIntBE(boxHeader, 0)
            val boxType = String(boxHeader, 4, 4, StandardCharsets.ISO_8859_1)
            var headerSize = 8L

            if (boxSize == 1L) {
                val ext = readExactOrNull(stream, 8) ?: break
                boxSize = ByteBuffer.wrap(ext).long
                headerSize = 16L
            } else if (boxSize == 0L) {
                break
            }

            val payloadSize = boxSize - headerSize
            if (payloadSize < 0L) break

            if (boxType == "moov") {
                if (payloadSize > MAX_METADATA_BYTES * 4L) return null
                val moovBytes = readExactOrNull(stream, payloadSize.toInt()) ?: return null
                return searchMp4MoovForLyrics(moovBytes)
            } else {
                if (!skipFully(stream, payloadSize)) break
            }
        }
        return null
    }

    private fun searchMp4MoovForLyrics(moovBytes: ByteArray): TrackLyrics? {
        val udta = findMp4ChildBox(moovBytes, 0, moovBytes.size, "udta") ?: return null
        val meta = findMp4ChildBox(moovBytes, udta.first, udta.second, "meta") ?: return null
        // MP4 'meta' is a FullBox (4-byte version/flags before children)
        val ilstStartSearch = (meta.first + 4).coerceAtMost(meta.second)
        val ilst = findMp4ChildBox(moovBytes, ilstStartSearch, meta.second, "ilst")
            ?: findMp4ChildBox(moovBytes, meta.first, meta.second, "ilst")
            ?: return null

        // ©lyr atom header bytes: 0xA9, 'l', 'y', 'r'
        var pos = ilst.first
        while (pos + 8 <= ilst.second) {
            val size = readUIntBE(moovBytes, pos).toInt()
            if (size < 8 || pos + size > ilst.second) break
            val isLyricsAtom = (moovBytes[pos + 4].toInt() and 0xFF) == 0xA9 &&
                moovBytes[pos + 5] == 'l'.code.toByte() &&
                moovBytes[pos + 6] == 'y'.code.toByte() &&
                moovBytes[pos + 7] == 'r'.code.toByte()
            if (isLyricsAtom) {
                val dataBox = findMp4ChildBox(moovBytes, pos + 8, pos + size, "data")
                if (dataBox != null && dataBox.second - dataBox.first > 8) {
                    // 'data' payload: 4 bytes type indicator + 4 bytes locale + UTF-8 text
                    val textStart = dataBox.first + 8
                    val raw = String(
                        moovBytes,
                        textStart,
                        dataBox.second - textStart,
                        StandardCharsets.UTF_8
                    ).trim()
                    return parseLrcOrPlain(raw, "MP4 ©lyr")
                }
            }
            pos += size
        }
        return null
    }

    private fun findMp4ChildBox(
        bytes: ByteArray,
        start: Int,
        end: Int,
        targetType: String
    ): Pair<Int, Int>? {
        var pos = start
        while (pos + 8 <= end) {
            val boxSize = readUIntBE(bytes, pos)
            if (boxSize < 8L || pos + boxSize > end) break
            val type = String(bytes, pos + 4, 4, StandardCharsets.ISO_8859_1)
            val boxEnd = pos + boxSize.toInt()
            if (type == targetType) {
                return (pos + 8) to boxEnd
            }
            pos = boxEnd
        }
        return null
    }

    // --- Binary Helpers ---

    private fun isLyricsFieldName(key: String): Boolean {
        val norm = key.trim().uppercase()
        return norm == "LYRICS" ||
            norm == "UNSYNCEDLYRICS" ||
            norm == "UNSYNCED LYRICS" ||
            norm == "SYNCEDLYRICS" ||
            norm == "USLT"
    }

    private fun readSynchsafeInt(buf: ByteArray, offset: Int): Int {
        return ((buf[offset].toInt() and 0x7F) shl 21) or
            ((buf[offset + 1].toInt() and 0x7F) shl 14) or
            ((buf[offset + 2].toInt() and 0x7F) shl 7) or
            (buf[offset + 3].toInt() and 0x7F)
    }

    private fun readIntBE(buf: ByteArray, offset: Int): Int {
        return ((buf[offset].toInt() and 0xFF) shl 24) or
            ((buf[offset + 1].toInt() and 0xFF) shl 16) or
            ((buf[offset + 2].toInt() and 0xFF) shl 8) or
            (buf[offset + 3].toInt() and 0xFF)
    }

    private fun readUIntBE(buf: ByteArray, offset: Int): Long {
        return readIntBE(buf, offset).toLong() and 0xFFFFFFFFL
    }

    private fun readIntLE(buf: ByteArray, offset: Int): Int {
        return (buf[offset].toInt() and 0xFF) or
            ((buf[offset + 1].toInt() and 0xFF) shl 8) or
            ((buf[offset + 2].toInt() and 0xFF) shl 16) or
            ((buf[offset + 3].toInt() and 0xFF) shl 24)
    }

    private fun terminatorWidth(encoding: Int): Int =
        if (encoding == 1 || encoding == 2) 2 else 1

    private fun findNullTerminator(data: ByteArray, start: Int, encoding: Int): Int {
        var i = start
        if (encoding == 1 || encoding == 2) {
            while (i + 1 < data.size) {
                if (data[i] == 0.toByte() && data[i + 1] == 0.toByte()) return i
                i += 2
            }
            return data.size
        } else {
            while (i < data.size) {
                if (data[i] == 0.toByte()) return i
                i++
            }
            return data.size
        }
    }

    private fun skipNullTerminated(data: ByteArray, start: Int, encoding: Int): Int {
        val term = findNullTerminator(data, start, encoding)
        return (term + terminatorWidth(encoding)).coerceAtMost(data.size)
    }

    private fun decodeId3Text(data: ByteArray, offset: Int, length: Int, encoding: Int): String {
        if (length <= 0 || offset >= data.size) return ""
        val safeLen = length.coerceAtMost(data.size - offset)
        val charset: Charset = when (encoding) {
            1 -> StandardCharsets.UTF_16
            2 -> StandardCharsets.UTF_16BE
            3 -> StandardCharsets.UTF_8
            else -> StandardCharsets.ISO_8859_1
        }
        return String(data, offset, safeLen, charset).trim('\u0000', '\uFEFF')
    }

    private fun readUpTo(stream: InputStream, count: Int): ByteArray {
        val out = ByteArray(count)
        var total = 0
        while (total < count) {
            val read = stream.read(out, total, count - total)
            if (read <= 0) break
            total += read
        }
        return if (total == count) out else out.copyOf(total)
    }

    private fun readExactOrNull(stream: InputStream, count: Int): ByteArray? {
        if (count < 0) return null
        if (count == 0) return ByteArray(0)
        val out = ByteArray(count)
        var total = 0
        while (total < count) {
            val read = stream.read(out, total, count - total)
            if (read < 0) return null
            total += read
        }
        return out
    }

    private fun skipFully(stream: InputStream, bytes: Long): Boolean {
        var remaining = bytes
        val scratch = ByteArray(4096)
        while (remaining > 0L) {
            val skipped = stream.skip(remaining)
            if (skipped > 0L) {
                remaining -= skipped
            } else {
                val read = stream.read(scratch, 0, remaining.coerceAtMost(scratch.size.toLong()).toInt())
                if (read < 0) throw EOFException("Unexpected EOF")
                remaining -= read
            }
        }
        return true
    }
}
