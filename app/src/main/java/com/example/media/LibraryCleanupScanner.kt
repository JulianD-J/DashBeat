package com.example.media

import android.content.Context
import android.net.Uri
import androidx.documentfile.provider.DocumentFile
import com.example.data.local.CleanupScanResult
import com.example.data.local.CorruptedTrackIssue
import com.example.data.local.DuplicateTrackGroup
import com.example.data.local.PlaceholderTagGuard
import com.example.data.local.TrackEntity
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File

/**
 * Strictly read-only Duplicate & Corrupted Track Scanner for [6.2].
 * Never modifies or deletes tracks on its own — always returns candidate findings
 * so the UI can present a checklist and require explicit user confirmation.
 */
object LibraryCleanupScanner {

    suspend fun scanTracksReadOnly(
        context: Context,
        tracks: List<TrackEntity>
    ): CleanupScanResult = withContext(Dispatchers.IO) {
        val corrupted = mutableListOf<CorruptedTrackIssue>()
        val validForDupCheck = mutableListOf<TrackEntity>()

        for (track in tracks) {
            val issue = inspectTrackHealth(context, track)
            if (issue != null) {
                corrupted.add(issue)
            } else {
                validForDupCheck.add(track)
            }
        }

        val groups = mutableListOf<DuplicateTrackGroup>()
        val groupedBySignature = validForDupCheck.groupBy { buildDuplicateSignature(it) }
        groupedBySignature.forEach { (sig, items) ->
            if (sig.isNotBlank() && items.size >= 2) {
                val sorted = items.sortedByDescending { qualityRank(it) }
                groups.add(
                    DuplicateTrackGroup(
                        normalizedSignature = sig,
                        keepTrack = sorted.first(),
                        duplicateTracks = sorted.drop(1)
                    )
                )
            }
        }

        CleanupScanResult(
            scannedTrackCount = tracks.size,
            corruptedTracks = corrupted,
            duplicateGroups = groups.sortedByDescending { it.duplicateTracks.size }
        )
    }

    private fun inspectTrackHealth(context: Context, track: TrackEntity): CorruptedTrackIssue? {
        val uri = runCatching { Uri.parse(track.uri) }.getOrNull()
            ?: return CorruptedTrackIssue(track, "Malformed track URI", 0L)

        if (uri.scheme.equals("file", ignoreCase = true)) {
            val path = uri.path.orEmpty()
            val file = File(path)
            if (!file.exists()) {
                return CorruptedTrackIssue(track, "File missing from storage", 0L)
            }
            val size = file.length()
            if (size <= 0L) {
                return CorruptedTrackIssue(track, "0-byte empty file", 0L)
            }
            if (size < 128L) {
                return CorruptedTrackIssue(track, "Truncated audio header ($size B)", size)
            }
            return null
        }

        if (uri.scheme.equals("content", ignoreCase = true)) {
            val size = runCatching {
                context.contentResolver.openAssetFileDescriptor(uri, "r")?.use { it.length }
            }.getOrNull()
            if (size == null) {
                val streamOk = runCatching {
                    context.contentResolver.openInputStream(uri)?.use { it.read() >= 0 } ?: false
                }.getOrDefault(false)
                if (!streamOk) {
                    return CorruptedTrackIssue(track, "Unreadable or revoked document", 0L)
                }
            } else if (size == 0L) {
                return CorruptedTrackIssue(track, "0-byte empty document", 0L)
            }
        }

        if (track.durationMs <= 0L) {
            return CorruptedTrackIssue(track, "Missing or 0ms audio duration", 0L)
        }
        return null
    }

    fun buildDuplicateSignature(track: TrackEntity): String {
        val cleanTitle = PlaceholderTagGuard.normalize(track.title)
            .replace(Regex("\\s*\\((?:copy|duplicate|\\d+)\\)$"), "")
        if (cleanTitle.isBlank()) return ""
        val artistPart = if (PlaceholderTagGuard.isMeaningfulArtist(track.artist)) {
            PlaceholderTagGuard.normalize(track.artist)
        } else {
            ""
        }
        val durationBucket = (track.durationMs / 2000L) // ±2s tolerance
        return if (artistPart.isNotBlank()) {
            "$cleanTitle|$artistPart|$durationBucket"
        } else {
            "$cleanTitle|$durationBucket"
        }
    }

    fun qualityRank(track: TrackEntity): Long {
        val mime = track.mimeType.lowercase()
        val formatScore = when {
            mime.contains("flac") || mime.contains("alac") -> 4_000_000L
            mime.contains("wav") || mime.contains("aiff") -> 3_000_000L
            mime.contains("mp4") || mime.contains("aac") || mime.contains("ogg") || mime.contains("opus") -> 2_000_000L
            else -> 1_000_000L
        }
        val bitrateScore = track.bitrateKbps.toLong().coerceAtLeast(0L) * 1_000L
        val sampleScore = (track.sampleRateHz / 1000L).coerceAtLeast(0L) * 10L
        val pathPenalty = track.relativePath.length.coerceAtMost(500)
        return formatScore + bitrateScore + sampleScore - pathPenalty
    }

    /**
     * Executes file-level deletion ONLY after explicit user confirmation when requested.
     */
    suspend fun deleteConfirmedFilesFromDisk(
        context: Context,
        tracks: List<TrackEntity>
    ): Int = withContext(Dispatchers.IO) {
        var deletedFiles = 0
        for (track in tracks) {
            val uri = runCatching { Uri.parse(track.uri) }.getOrNull() ?: continue
            val removed = when {
                uri.scheme.equals("file", ignoreCase = true) -> {
                    val path = uri.path
                    if (!path.isNullOrBlank()) {
                        val file = File(path)
                        !file.exists() || runCatching { file.delete() }.getOrDefault(false)
                    } else false
                }
                uri.scheme.equals("content", ignoreCase = true) -> {
                    runCatching { DocumentFile.fromSingleUri(context, uri)?.delete() == true }
                        .getOrDefault(false)
                }
                else -> false
            }
            if (removed) deletedFiles++
        }
        deletedFiles
    }
}
