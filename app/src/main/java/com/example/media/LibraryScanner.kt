package com.example.media

import android.content.ContentUris
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Shader
import android.media.MediaMetadataRetriever
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import androidx.documentfile.provider.DocumentFile
import com.example.data.local.DashBeatRepository
import com.example.data.local.PlaylistEntity
import com.example.data.local.TrackEntity
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.FileOutputStream
import kotlin.math.PI
import kotlin.math.sin

data class ScanProgress(
    val isScanning: Boolean = false,
    val statusText: String = "",
    val scannedCount: Int = 0
)

data class FolderImportResult(
    val playlistId: Long,
    val playlistName: String,
    val trackCount: Int,
    val m3uPlaylistsCreated: Int
)

class LibraryScanner(
    private val context: Context,
    private val repository: DashBeatRepository
) {
    private val audioExtensions = setOf(
        "mp3", "flac", "wav", "m4a", "aac", "ogg", "oga", "opus", "wma",
        "alac", "aiff", "aif", "amr", "ape", "webm", "mka", "mp2", "mp4",
        "3gp", "mid", "midi", "wv", "mpc"
    )

    suspend fun scanDeviceMediaStore(
        onProgress: (ScanProgress) -> Unit = {}
    ): Int = withContext(Dispatchers.IO) {
        onProgress(ScanProgress(true, "Buscando música en el dispositivo...", 0))
        val batch = mutableListOf<TrackEntity>()
        var totalSaved = 0
        val seenRelativePaths = HashSet<String>(4096)
        val seenAbsolutePaths = HashSet<String>(4096)
        val seenNameSizeKeys = HashSet<String>(4096)

        val projection = mutableListOf(
            MediaStore.Audio.Media._ID,
            MediaStore.Audio.Media.TITLE,
            MediaStore.Audio.Media.ARTIST,
            MediaStore.Audio.Media.ALBUM,
            MediaStore.Audio.Media.ALBUM_ID,
            MediaStore.Audio.Media.DURATION,
            MediaStore.Audio.Media.TRACK,
            MediaStore.Audio.Media.MIME_TYPE,
            MediaStore.Audio.Media.DATE_ADDED,
            MediaStore.Audio.Media.YEAR,
            MediaStore.Audio.Media.DISPLAY_NAME
        ).apply {
            @Suppress("DEPRECATION")
            add(MediaStore.Audio.Media.DATA)
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                add(MediaStore.Audio.Media.RELATIVE_PATH)
            }
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                add(MediaStore.Audio.Media.GENRE)
            }
        }.toTypedArray()

        // Do NOT restrict by IS_MUSIC != 0 or DURATION >= 15000 because many Android 10
        // Allwinner head units store valid songs with IS_MUSIC = 0 or DURATION = 0/NULL.
        val sortOrder = "${MediaStore.Audio.Media.TITLE} COLLATE NOCASE ASC"

        suspend fun flushBatch() {
            if (batch.isEmpty()) return
            val snapshot = ArrayList(batch)
            batch.clear()
            runCatching { repository.upsertScannedTracks(snapshot) }
            totalSaved += snapshot.size
            onProgress(
                ScanProgress(
                    isScanning = true,
                    statusText = "Indexando $totalSaved canciones...",
                    scannedCount = totalSaved
                )
            )
        }

        runCatching {
            context.contentResolver.query(
                MediaStore.Audio.Media.EXTERNAL_CONTENT_URI,
                projection,
                null,
                null,
                sortOrder
            )?.use { cursor ->
                val idCol = cursor.getColumnIndex(MediaStore.Audio.Media._ID)
                val titleCol = cursor.getColumnIndex(MediaStore.Audio.Media.TITLE)
                val artistCol = cursor.getColumnIndex(MediaStore.Audio.Media.ARTIST)
                val albumCol = cursor.getColumnIndex(MediaStore.Audio.Media.ALBUM)
                val albumIdCol = cursor.getColumnIndex(MediaStore.Audio.Media.ALBUM_ID)
                val durationCol = cursor.getColumnIndex(MediaStore.Audio.Media.DURATION)
                val trackCol = cursor.getColumnIndex(MediaStore.Audio.Media.TRACK)
                val mimeCol = cursor.getColumnIndex(MediaStore.Audio.Media.MIME_TYPE)
                val dateCol = cursor.getColumnIndex(MediaStore.Audio.Media.DATE_ADDED)
                val yearCol = cursor.getColumnIndex(MediaStore.Audio.Media.YEAR)
                val displayNameCol = cursor.getColumnIndex(MediaStore.Audio.Media.DISPLAY_NAME)
                val genreCol = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                    cursor.getColumnIndex(MediaStore.Audio.Media.GENRE)
                } else {
                    -1
                }
                @Suppress("DEPRECATION")
                val dataCol = cursor.getColumnIndex(MediaStore.Audio.Media.DATA)
                val relDirCol = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                    cursor.getColumnIndex(MediaStore.Audio.Media.RELATIVE_PATH)
                } else {
                    -1
                }

                while (cursor.moveToNext()) {
                    if (idCol < 0) continue
                    val id = cursor.getLong(idCol)
                    val duration = if (durationCol >= 0) cursor.getLong(durationCol) else 0L
                    val absPath = if (dataCol >= 0) cursor.getString(dataCol).orEmpty() else ""
                    val relDir = if (relDirCol >= 0) cursor.getString(relDirCol).orEmpty() else ""
                    val displayName = if (displayNameCol >= 0) cursor.getString(displayNameCol).orEmpty() else ""

                    val combinedPath = when {
                        absPath.isNotBlank() -> absPath
                        relDir.isNotBlank() && displayName.isNotBlank() -> "${relDir.trimEnd('/')}/$displayName"
                        relDir.isNotBlank() -> relDir
                        else -> displayName
                    }
                    val lowerPath = combinedPath.lowercase().replace('\\', '/')
                    val isSystemTone = (
                        "/ringtones/" in lowerPath ||
                            "/notifications/" in lowerPath ||
                            "/alarms/" in lowerPath ||
                            "/ui/" in lowerPath
                        )
                    if (isSystemTone && duration in 1L..999L) continue
                    // Skip tiny notification blips under 1s unless duration is unknown (0)
                    if (duration in 1L..999L) continue

                    val contentUri = ContentUris.withAppendedId(
                        MediaStore.Audio.Media.EXTERNAL_CONTENT_URI,
                        id
                    )
                    val albumId = if (albumIdCol >= 0) cursor.getLong(albumIdCol) else 0L
                    val albumArtUri = if (albumId > 0L) {
                        ContentUris.withAppendedId(
                            Uri.parse("content://media/external/audio/albumart"),
                            albumId
                        ).toString()
                    } else {
                        null
                    }

                    val folder = extractFolderName(combinedPath)
                    val rawTitle = if (titleCol >= 0) cursor.getString(titleCol).orEmpty() else ""
                    val rawArtist = if (artistCol >= 0) cursor.getString(artistCol).orEmpty() else ""
                    val rawAlbum = if (albumCol >= 0) cursor.getString(albumCol).orEmpty() else ""
                    val rawTrackNo = if (trackCol >= 0) (cursor.getInt(trackCol) % 1000).coerceAtLeast(0) else 0
                    val fileNameForMeta = displayName.ifBlank {
                        combinedPath.substringAfterLast('/').ifBlank {
                            rawTitle.ifBlank { "Track $id" }
                        }
                    }
                    val parsedMeta = FilenameMetadataParser.parse(
                        rawFilename = fileNameForMeta,
                        embeddedTitle = rawTitle,
                        embeddedArtist = rawArtist,
                        embeddedAlbum = rawAlbum,
                        embeddedTrackNo = rawTrackNo,
                        folderName = folder
                    )
                    val relPath = buildRelativePathFromRaw(
                        rawPath = combinedPath,
                        fallbackTitle = fileNameForMeta.ifBlank { parsedMeta.title }
                    )
                    val mime = if (mimeCol >= 0) {
                        cursor.getString(mimeCol).orEmpty().ifBlank { guessMimeFromExtension(fileNameForMeta) }
                    } else {
                        guessMimeFromExtension(fileNameForMeta)
                    }
                    val mediaYear = if (yearCol >= 0) cursor.getInt(yearCol).takeIf { it in 1900..2100 } else null
                    val mediaGenre = if (genreCol >= 0) Id3AcousticExtractor.normalizeGenre(cursor.getString(genreCol)) else null
                    val dateAddedMs = if (dateCol >= 0) cursor.getLong(dateCol) * 1000L else System.currentTimeMillis()

                    if (absPath.isNotBlank()) {
                        val normAbs = absPath.replace('\\', '/').lowercase()
                        seenAbsolutePaths.add(normAbs)
                        val fileObj = File(absPath)
                        if (fileObj.exists()) {
                            seenNameSizeKeys.add("${fileObj.name.lowercase()}|${fileObj.length()}")
                        }
                    }
                    seenRelativePaths.add(relPath.lowercase())

                    batch.add(
                        TrackEntity(
                            uri = contentUri.toString(),
                            relativePath = relPath,
                            isUsbRelative = false,
                            title = parsedMeta.title,
                            artist = parsedMeta.artist,
                            album = parsedMeta.album,
                            genre = mediaGenre,
                            releaseYear = mediaYear,
                            durationMs = duration.coerceAtLeast(0L),
                            trackNumber = parsedMeta.trackNumber,
                            mimeType = mime,
                            folderName = folder,
                            sourceLabel = "Biblioteca del dispositivo",
                            albumArtUri = albumArtUri,
                            dateAdded = dateAddedMs
                        )
                    )

                    if (batch.size >= SCAN_BATCH_SIZE) {
                        flushBatch()
                    }
                }
            }
        }
        flushBatch()

        // Direct internal storage fallback walk (unlocked on API 29 by requestLegacyExternalStorage)
        // Catches audio files that Android 10 MediaStore missed or failed to classify as music.
        val internalRoot = runCatching { Environment.getExternalStorageDirectory() }.getOrNull()
        if (internalRoot != null && internalRoot.exists() && internalRoot.isDirectory && internalRoot.canRead()) {
            onProgress(
                ScanProgress(
                    isScanning = true,
                    statusText = "Revisando almacenamiento interno ($totalSaved encontradas)...",
                    scannedCount = totalSaved
                )
            )
            val rootPathNormalized = internalRoot.absolutePath.replace('\\', '/').trimEnd('/')
            val skipDirNames = setOf("data", "obb", ".thumbnails", "cache", "code_cache")
            var walkedExtra = 0

            runCatching {
                internalRoot.walkTopDown()
                    .maxDepth(8)
                    .onEnter { dir ->
                        val name = dir.name
                        if (name.startsWith('.') && dir != internalRoot) return@onEnter false
                        val lowerName = name.lowercase()
                        if (lowerName in skipDirNames) {
                            val parentLower = dir.parentFile?.name?.lowercase().orEmpty()
                            if (lowerName == ".thumbnails" || parentLower == "android") return@onEnter false
                        }
                        true
                    }
                    .forEach { file ->
                        if (!file.isFile) return@forEach
                        val ext = file.extension.lowercase()
                        if (ext !in audioExtensions) return@forEach
                        val absPath = file.absolutePath.replace('\\', '/')
                        val lowerAbs = absPath.lowercase()
                        if ("/ringtones/" in lowerAbs || "/notifications/" in lowerAbs || "/alarms/" in lowerAbs) {
                            return@forEach
                        }
                        val nameSizeKey = "${file.name.lowercase()}|${file.length()}"
                        val relFromRoot = absPath.removePrefix(rootPathNormalized).trimStart('/')
                        if (lowerAbs in seenAbsolutePaths ||
                            nameSizeKey in seenNameSizeKeys ||
                            relFromRoot.lowercase() in seenRelativePaths
                        ) {
                            return@forEach
                        }

                        seenAbsolutePaths.add(lowerAbs)
                        seenNameSizeKeys.add(nameSizeKey)
                        seenRelativePaths.add(relFromRoot.lowercase())

                        val folder = file.parentFile?.name ?: "Music"
                        val parsedMeta = FilenameMetadataParser.parse(
                            rawFilename = file.name,
                            embeddedTitle = "",
                            embeddedArtist = "",
                            embeddedAlbum = "",
                            embeddedTrackNo = 0,
                            folderName = folder
                        )
                        batch.add(
                            TrackEntity(
                                uri = Uri.fromFile(file).toString(),
                                relativePath = relFromRoot.ifBlank { file.name },
                                isUsbRelative = false,
                                title = parsedMeta.title,
                                artist = parsedMeta.artist,
                                album = parsedMeta.album,
                                durationMs = 0L,
                                trackNumber = parsedMeta.trackNumber,
                                mimeType = guessMimeFromExtension(file.name),
                                folderName = folder,
                                sourceLabel = "Almacenamiento interno",
                                albumArtUri = null,
                                dateAdded = file.lastModified().takeIf { it > 0L } ?: System.currentTimeMillis()
                            )
                        )
                        walkedExtra++
                        if (batch.size >= SCAN_BATCH_SIZE) {
                            flushBatch()
                        }
                    }
            }
            flushBatch()
            if (walkedExtra > 0) {
                onProgress(
                    ScanProgress(
                        isScanning = true,
                        statusText = "Se agregaron $walkedExtra canciones extra del almacenamiento interno...",
                        scannedCount = totalSaved
                    )
                )
            }
        }

        val finalCount = totalSaved
        onProgress(ScanProgress(false, "Escaneo completo: $finalCount canciones encontradas", finalCount))
        finalCount
    }

    companion object {
        private const val SCAN_BATCH_SIZE = 250
    }

    /**
     * Scans a physical USB flash drive mount root (e.g. /storage/udisk1 or /storage/1234-5678),
     * stores all tracks using relative paths (e.g. "Mom/song.mp3"), caches metadata in Room,
     * and binds matching top-level folders to family profiles automatically.
     */
    suspend fun scanMountedUsbRoot(
        usbRootPath: String,
        onProgress: (ScanProgress) -> Unit = {}
    ): Int = withContext(Dispatchers.IO) {
        val rootDir = File(usbRootPath)
        if (!rootDir.exists() || !rootDir.isDirectory || !rootDir.canRead()) {
            return@withContext 0
        }

        onProgress(ScanProgress(true, "Scanning USB root ${rootDir.name}...", 0))
        val audioFiles = mutableListOf<File>()
        val coverByDir = mutableMapOf<String, String>()

        rootDir.walkTopDown().maxDepth(8).forEach { file ->
            if (file.isFile) {
                val ext = file.extension.lowercase()
                val lowerName = file.name.lowercase()
                when {
                    ext in audioExtensions -> audioFiles.add(file)
                    lowerName in setOf("cover.jpg", "cover.png", "folder.jpg", "album.jpg", "artwork.jpg") -> {
                        file.parentFile?.absolutePath?.let { parent ->
                            coverByDir.putIfAbsent(parent, Uri.fromFile(file).toString())
                        }
                    }
                }
            }
        }

        if (audioFiles.isEmpty()) {
            onProgress(ScanProgress(false, "No audio files found on USB", 0))
            return@withContext 0
        }

        val parsedTracks = mutableListOf<TrackEntity>()
        audioFiles.forEachIndexed { index, file ->
            val relPath = file.relativeTo(rootDir).path.replace('\\', '/')
            val folderName = file.parentFile?.name ?: rootDir.name
            val coverFallback = file.parentFile?.absolutePath?.let { coverByDir[it] }
            val track = extractFileMetadata(
                file = file,
                relativePath = relPath,
                folderName = folderName,
                sourceLabel = "USB Flash Drive",
                fallbackCoverUri = coverFallback
            )
            parsedTracks.add(track)
            if ((index + 1) % 20 == 0 || index == audioFiles.lastIndex) {
                onProgress(
                    ScanProgress(
                        isScanning = true,
                        statusText = "Cached ${index + 1} / ${audioFiles.size} USB tracks...",
                        scannedCount = parsedTracks.size
                    )
                )
            }
        }

        val savedTracks = repository.upsertScannedTracks(parsedTracks)

        // Auto-bind folder playlists to matching family profiles (Mom & Dad, JulianD, Ivan, etc.)
        val profiles = repository.getAllProfilesSnapshot()
        val tracksByTopFolder = savedTracks.groupBy { track ->
            track.relativePath.substringBefore('/', track.folderName)
        }

        tracksByTopFolder.forEach { (topFolder, folderTracks) ->
            val matchingProfile = profiles.find { prof ->
                prof.name.equals(topFolder, ignoreCase = true) ||
                    (prof.boundFolderHint.isNotBlank() && prof.boundFolderHint.equals(topFolder, ignoreCase = true)) ||
                    (prof.name.equals("Mom & Dad", ignoreCase = true) &&
                        (topFolder.equals("Mom", ignoreCase = true) ||
                            topFolder.equals("Dad", ignoreCase = true) ||
                            topFolder.equals("Mom & Dad", ignoreCase = true))) ||
                    (prof.name.equals("JulianD", ignoreCase = true) && topFolder.equals("Julian", ignoreCase = true))
            }
            val topTreeUri = Uri.fromFile(File(rootDir, topFolder)).toString()
            if (matchingProfile != null) {
                repository.assignFolderToProfile(
                    profileId = matchingProfile.id,
                    folderKey = topFolder,
                    displayName = topFolder,
                    relativePathPrefix = topFolder,
                    treeUri = topTreeUri,
                    exclusive = true
                )
            }
            repository.saveImportedFolderPlaylist(
                name = "$topFolder USB",
                description = "USB folder $topFolder • ${folderTracks.size} tracks",
                sourceType = PlaylistEntity.SOURCE_USB_IMPORT,
                sourceTreeUri = topTreeUri,
                tracks = folderTracks,
                bindToProfileId = matchingProfile?.id
            )
        }

        onProgress(ScanProgress(false, "USB library cached (${savedTracks.size} tracks)", savedTracks.size))
        savedTracks.size
    }

    /**
     * Parses a user-selected Folder or USB Drive via Storage Access Framework (SAF).
     * Stores relative paths inside the tree, extracts audio metadata, and parses .m3u/.m3u8 files.
     */
    suspend fun importFolderOrUsb(
        treeUri: Uri,
        customPlaylistName: String?,
        isUsbDrive: Boolean,
        bindToProfileId: Long? = null,
        bindToProfileIds: Set<Long> = emptySet(),
        onProgress: (ScanProgress) -> Unit = {}
    ): FolderImportResult = withContext(Dispatchers.IO) {
        val targetOwners = if (bindToProfileIds.isNotEmpty()) {
            bindToProfileIds
        } else {
            listOfNotNull(bindToProfileId).toSet()
        }
        runCatching {
            val flags = Intent.FLAG_GRANT_READ_URI_PERMISSION
            context.contentResolver.takePersistableUriPermission(treeUri, flags)
        }

        val rootDoc = DocumentFile.fromTreeUri(context, treeUri)
        val folderTitle = customPlaylistName?.trim()?.takeIf { it.isNotEmpty() }
            ?: rootDoc?.name?.takeIf { it.isNotBlank() }
            ?: if (isUsbDrive) "USB Drive Mix" else "Imported Folder"

        val sourceLabel = if (isUsbDrive) "USB: $folderTitle" else "Folder: $folderTitle"
        val sourceType = if (isUsbDrive) PlaylistEntity.SOURCE_USB_IMPORT else PlaylistEntity.SOURCE_FOLDER_IMPORT

        onProgress(ScanProgress(true, "Walking $folderTitle...", 0))

        val audioFiles = mutableListOf<Triple<DocumentFile, String, String>>() // doc, folderName, relPath
        val m3uFiles = mutableListOf<DocumentFile>()
        val folderCoverMap = mutableMapOf<String, String>()

        if (rootDoc != null) {
            walkDocumentTree(rootDoc, folderTitle, "", audioFiles, m3uFiles, folderCoverMap)
        }

        val parsedTracks = mutableListOf<TrackEntity>()
        val fileNameToTrack = mutableMapOf<String, TrackEntity>()

        audioFiles.forEachIndexed { index, (doc, dirName, relPath) ->
            val coverFallback = folderCoverMap[dirName] ?: folderCoverMap[folderTitle]
            val track = extractDocumentMetadata(
                doc = doc,
                relativePath = relPath,
                isUsbRelative = isUsbDrive,
                folderName = dirName,
                sourceLabel = sourceLabel,
                fallbackCoverUri = coverFallback
            )
            if (track != null) {
                parsedTracks.add(track)
                doc.name?.lowercase()?.let { fileNameToTrack[it] = track }
            }
            if ((index + 1) % 10 == 0 || index == audioFiles.lastIndex) {
                onProgress(
                    ScanProgress(
                        isScanning = true,
                        statusText = "Parsed ${index + 1} / ${audioFiles.size} files from $folderTitle",
                        scannedCount = parsedTracks.size
                    )
                )
            }
        }

        if (targetOwners.isNotEmpty()) {
            repository.setFolderOwners(
                folderKey = folderTitle,
                displayName = folderTitle,
                relativePathPrefix = folderTitle,
                treeUri = treeUri.toString(),
                profileIds = targetOwners
            )
        }

        val mainPlaylistId = repository.saveImportedFolderPlaylist(
            name = folderTitle,
            description = "$sourceLabel • ${parsedTracks.size} tracks",
            sourceType = sourceType,
            sourceTreeUri = treeUri.toString(),
            tracks = parsedTracks,
            bindToProfileIds = targetOwners
        )

        var m3uCreated = 0
        m3uFiles.forEach { m3uDoc ->
            val m3uTracks = parseM3uAgainstFolder(m3uDoc, fileNameToTrack)
            if (m3uTracks.isNotEmpty()) {
                val savedM3uTracks = repository.upsertScannedTracks(m3uTracks)
                val m3uName = m3uDoc.name?.substringBeforeLast('.') ?: "USB M3U Mix"
                val m3uPlId = repository.createPlaylist(
                    name = m3uName,
                    description = "Imported M3U from $folderTitle",
                    sourceType = PlaylistEntity.SOURCE_M3U_IMPORT,
                    initialTrackIds = savedM3uTracks.map { it.id },
                    coverTrackUri = savedM3uTracks.firstOrNull()?.uri,
                    bindToProfileId = targetOwners.firstOrNull()
                )
                targetOwners.drop(1).forEach { extraOwner ->
                    repository.togglePlaylistProfileBinding(extraOwner, m3uPlId, true)
                }
                m3uCreated++
            }
        }

        onProgress(ScanProgress(false, "Imported ${parsedTracks.size} tracks", parsedTracks.size))
        FolderImportResult(
            playlistId = mainPlaylistId,
            playlistName = folderTitle,
            trackCount = parsedTracks.size,
            m3uPlaylistsCreated = m3uCreated
        )
    }

    private fun walkDocumentTree(
        dir: DocumentFile,
        currentFolderName: String,
        relPrefix: String,
        audioOut: MutableList<Triple<DocumentFile, String, String>>,
        m3uOut: MutableList<DocumentFile>,
        coverMap: MutableMap<String, String>,
        depth: Int = 0
    ) {
        if (depth > 8) return
        val children = runCatching { dir.listFiles() }.getOrNull() ?: return
        for (child in children) {
            val childName = child.name.orEmpty()
            val childRel = if (relPrefix.isEmpty()) childName else "$relPrefix/$childName"
            if (child.isDirectory) {
                val subName = childName.ifEmpty { currentFolderName }
                walkDocumentTree(child, subName, childRel, audioOut, m3uOut, coverMap, depth + 1)
            } else if (child.isFile) {
                val ext = childName.substringAfterLast('.', "").lowercase()
                when {
                    ext in audioExtensions -> audioOut.add(Triple(child, currentFolderName, childRel))
                    ext == "m3u" || ext == "m3u8" -> m3uOut.add(child)
                    childName.lowercase() in setOf("cover.jpg", "cover.png", "folder.jpg", "album.jpg", "artwork.jpg") -> {
                        coverMap.putIfAbsent(currentFolderName, child.uri.toString())
                    }
                }
            }
        }
    }

    private fun extractFileMetadata(
        file: File,
        relativePath: String,
        folderName: String,
        sourceLabel: String,
        fallbackCoverUri: String?
    ): TrackEntity {
        val fallbackParsed = FilenameMetadataParser.parse(
            rawFilename = file.name,
            folderName = folderName
        )
        val retriever = MediaMetadataRetriever()
        return try {
            retriever.setDataSource(file.absolutePath)
            val embeddedTitle = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_TITLE)
            val embeddedArtist = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_ARTIST)
            val embeddedAlbum = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_ALBUM)
            val durationMs = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)
                ?.toLongOrNull() ?: 0L
            val trackNo = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_CD_TRACK_NUMBER)
                ?.substringBefore('/')?.trim()?.toIntOrNull() ?: 0
            val bitrate = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_BITRATE)
                ?.toIntOrNull()?.div(1000) ?: 0
            val sampleRate = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                runCatching {
                    retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_SAMPLERATE)
                        ?.toIntOrNull() ?: 0
                }.getOrDefault(0)
            } else {
                0
            }

            val parsed = FilenameMetadataParser.parse(
                rawFilename = file.name,
                embeddedTitle = embeddedTitle,
                embeddedArtist = embeddedArtist,
                embeddedAlbum = embeddedAlbum,
                embeddedTrackNo = trackNo,
                folderName = folderName
            )
            val acoustic = Id3AcousticExtractor.extractFromRetrieverAndFile(retriever, file)

            TrackEntity(
                uri = Uri.fromFile(file).toString(),
                relativePath = relativePath,
                isUsbRelative = true,
                title = parsed.title,
                artist = parsed.artist,
                album = parsed.album,
                genre = acoustic.genre,
                releaseYear = acoustic.releaseYear,
                bpm = acoustic.bpm,
                durationMs = durationMs.coerceAtLeast(0L),
                trackNumber = parsed.trackNumber,
                mimeType = guessMimeFromExtension(file.name),
                bitrateKbps = bitrate,
                sampleRateHz = sampleRate,
                replayGainDb = acoustic.replayGainDb,
                folderName = folderName,
                sourceLabel = sourceLabel,
                albumArtUri = fallbackCoverUri
            )
        } catch (_: Throwable) {
            TrackEntity(
                uri = Uri.fromFile(file).toString(),
                relativePath = relativePath,
                isUsbRelative = true,
                title = fallbackParsed.title,
                artist = fallbackParsed.artist,
                album = fallbackParsed.album,
                durationMs = 0L,
                trackNumber = fallbackParsed.trackNumber,
                mimeType = guessMimeFromExtension(file.name),
                folderName = folderName,
                sourceLabel = sourceLabel,
                albumArtUri = fallbackCoverUri
            )
        } finally {
            runCatching { retriever.release() }
        }
    }

    private fun extractDocumentMetadata(
        doc: DocumentFile,
        relativePath: String,
        isUsbRelative: Boolean,
        folderName: String,
        sourceLabel: String,
        fallbackCoverUri: String?
    ): TrackEntity? {
        val rawName = doc.name ?: return null
        val fallbackParsed = FilenameMetadataParser.parse(
            rawFilename = rawName,
            folderName = folderName
        )
        val retriever = MediaMetadataRetriever()
        return try {
            retriever.setDataSource(context, doc.uri)
            val embeddedTitle = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_TITLE)
            val embeddedArtist = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_ARTIST)
            val embeddedAlbum = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_ALBUM)
            val durationMs = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)
                ?.toLongOrNull() ?: 0L
            val trackNo = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_CD_TRACK_NUMBER)
                ?.substringBefore('/')?.trim()?.toIntOrNull() ?: 0
            val bitrate = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_BITRATE)
                ?.toIntOrNull()?.div(1000) ?: 0
            val sampleRate = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                runCatching {
                    retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_SAMPLERATE)
                        ?.toIntOrNull() ?: 0
                }.getOrDefault(0)
            } else {
                0
            }

            val parsed = FilenameMetadataParser.parse(
                rawFilename = rawName,
                embeddedTitle = embeddedTitle,
                embeddedArtist = embeddedArtist,
                embeddedAlbum = embeddedAlbum,
                embeddedTrackNo = trackNo,
                folderName = folderName
            )
            val acoustic = Id3AcousticExtractor.extractFromRetrieverAndUri(context, retriever, doc.uri)

            TrackEntity(
                uri = doc.uri.toString(),
                relativePath = relativePath,
                isUsbRelative = isUsbRelative,
                title = parsed.title,
                artist = parsed.artist,
                album = parsed.album,
                genre = acoustic.genre,
                releaseYear = acoustic.releaseYear,
                bpm = acoustic.bpm,
                durationMs = durationMs.coerceAtLeast(0L),
                trackNumber = parsed.trackNumber,
                mimeType = doc.type ?: guessMimeFromExtension(rawName),
                bitrateKbps = bitrate,
                sampleRateHz = sampleRate,
                replayGainDb = acoustic.replayGainDb,
                folderName = folderName,
                sourceLabel = sourceLabel,
                albumArtUri = fallbackCoverUri
            )
        } catch (_: Throwable) {
            TrackEntity(
                uri = doc.uri.toString(),
                relativePath = relativePath,
                isUsbRelative = isUsbRelative,
                title = fallbackParsed.title,
                artist = fallbackParsed.artist,
                album = fallbackParsed.album,
                durationMs = 0L,
                trackNumber = fallbackParsed.trackNumber,
                mimeType = doc.type ?: guessMimeFromExtension(rawName),
                folderName = folderName,
                sourceLabel = sourceLabel,
                albumArtUri = fallbackCoverUri
            )
        } finally {
            runCatching { retriever.release() }
        }
    }

    private fun parseM3uAgainstFolder(
        m3uDoc: DocumentFile,
        fileNameMap: Map<String, TrackEntity>
    ): List<TrackEntity> {
        val matched = mutableListOf<TrackEntity>()
        runCatching {
            context.contentResolver.openInputStream(m3uDoc.uri)?.bufferedReader()?.useLines { lines ->
                lines.forEach { rawLine ->
                    val line = rawLine.trim()
                    if (line.isNotEmpty() && !line.startsWith("#")) {
                        val fileName = line.replace('\\', '/').substringAfterLast('/').lowercase()
                        fileNameMap[fileName]?.let { matched.add(it) }
                    }
                }
            }
        }
        return matched
    }

    suspend fun createSampleSynthPack(bindToProfileId: Long?): FolderImportResult =
        withContext(Dispatchers.IO) {
            val outDir = File(context.filesDir, "synth_pack").apply { mkdirs() }
            data class SynthSpec(
                val fileName: String,
                val coverName: String,
                val title: String,
                val artist: String,
                val album: String,
                val baseFreqs: List<Double>,
                val colorTop: Int,
                val colorBottom: Int,
                val accentColor: Int
            )

            val specs = listOf(
                SynthSpec(
                    fileName = "01_sunset_overdrive.wav",
                    coverName = "cover_sunset.png",
                    title = "Sunset Overdrive",
                    artist = "DashBeat Synth Lab",
                    album = "Midnight Highway",
                    baseFreqs = listOf(220.0, 277.18, 329.63, 440.0),
                    colorTop = 0xFFFF5E3A.toInt(),
                    colorBottom = 0xFF2B1055.toInt(),
                    accentColor = 0xFFFFC857.toInt()
                ),
                SynthSpec(
                    fileName = "02_emerald_tunnel.wav",
                    coverName = "cover_emerald.png",
                    title = "Emerald Tunnel Run",
                    artist = "Analog Telemetry",
                    album = "Night Circuit",
                    baseFreqs = listOf(196.0, 246.94, 293.66, 392.0),
                    colorTop = 0xFF00D2A0.toInt(),
                    colorBottom = 0xFF0B1F3A.toInt(),
                    accentColor = 0xFF7BF1A8.toInt()
                ),
                SynthSpec(
                    fileName = "03_electric_aurora.wav",
                    coverName = "cover_aurora.png",
                    title = "Electric Aurora",
                    artist = "DashBeat Synth Lab",
                    album = "Horizon Telemetry",
                    baseFreqs = listOf(261.63, 329.63, 392.0, 523.25),
                    colorTop = 0xFF38BDF8.toInt(),
                    colorBottom = 0xFF3B0764.toInt(),
                    accentColor = 0xFFF472B6.toInt()
                )
            )

            val tracks = specs.mapIndexed { idx, spec ->
                val wavFile = File(outDir, spec.fileName)
                val coverFile = File(outDir, spec.coverName)
                if (!wavFile.exists()) {
                    writeSynthChordWav(wavFile, spec.baseFreqs, durationSec = 18)
                }
                if (!coverFile.exists()) {
                    writeProceduralAlbumArt(coverFile, spec.colorTop, spec.colorBottom, spec.accentColor, idx)
                }
                val acoustic = when (idx) {
                    0 -> AcousticTags(genre = "Synthwave", releaseYear = 2024, bpm = 118)
                    1 -> AcousticTags(genre = "Synthwave", releaseYear = 2023, bpm = 124)
                    else -> AcousticTags(genre = "Ambient Synth", releaseYear = 2025, bpm = 96)
                }
                TrackEntity(
                    uri = Uri.fromFile(wavFile).toString(),
                    relativePath = "synth_pack/${spec.fileName}",
                    isUsbRelative = true,
                    title = spec.title,
                    artist = spec.artist,
                    album = spec.album,
                    genre = acoustic.genre,
                    releaseYear = acoustic.releaseYear,
                    bpm = acoustic.bpm,
                    durationMs = 18_000L,
                    trackNumber = idx + 1,
                    mimeType = "audio/wav",
                    bitrateKbps = 705,
                    sampleRateHz = 44100,
                    folderName = "Synth Drive Pack",
                    sourceLabel = "Offline Synth Pack",
                    albumArtUri = Uri.fromFile(coverFile).toString()
                )
            }

            val playlistId = repository.saveImportedFolderPlaylist(
                name = "Night Drive Synths",
                description = "Offline synthesized test mix • 3 WAV tracks",
                sourceType = PlaylistEntity.SOURCE_CUSTOM,
                sourceTreeUri = Uri.fromFile(outDir).toString(),
                tracks = tracks,
                bindToProfileId = bindToProfileId
            )

            FolderImportResult(
                playlistId = playlistId,
                playlistName = "Night Drive Synths",
                trackCount = tracks.size,
                m3uPlaylistsCreated = 0
            )
        }

    /**
     * Background ID3 acoustic tag enrichment (50 tracks per batch) to populate TBPM, TCON, TYER
     * on previously indexed libraries without memory spikes on 4GB Android 10 head units.
     */
    suspend fun enrichMissingAcousticMetadata(
        onProgress: (ScanProgress) -> Unit = {}
    ): Int = withContext(Dispatchers.IO) {
        val pending = repository.getTracksMissingAcousticMetadata()
        if (pending.isEmpty()) return@withContext 0

        var enrichedCount = 0
        pending.chunked(50).forEach { batch ->
            val updatedBatch = mutableListOf<TrackEntity>()
            batch.forEach { track ->
                val uri = runCatching { Uri.parse(track.uri) }.getOrNull() ?: return@forEach
                val retriever = MediaMetadataRetriever()
                val tags = try {
                    if (uri.scheme == "file" && uri.path != null) {
                        val file = File(uri.path!!)
                        if (file.exists()) {
                            retriever.setDataSource(file.absolutePath)
                            Id3AcousticExtractor.extractFromRetrieverAndFile(retriever, file)
                        } else AcousticTags()
                    } else {
                        retriever.setDataSource(context, uri)
                        Id3AcousticExtractor.extractFromRetrieverAndUri(context, retriever, uri)
                    }
                } catch (_: Throwable) {
                    AcousticTags()
                } finally {
                    runCatching { retriever.release() }
                }

                if (tags.genre != null || tags.releaseYear != null || tags.bpm != null || tags.replayGainDb != null) {
                    updatedBatch.add(
                        track.copy(
                            genre = track.genre ?: tags.genre,
                            releaseYear = track.releaseYear ?: tags.releaseYear,
                            bpm = track.bpm ?: tags.bpm,
                            replayGainDb = track.replayGainDb ?: tags.replayGainDb
                        )
                    )
                }
            }
            if (updatedBatch.isNotEmpty()) {
                repository.upsertScannedTracks(updatedBatch)
                enrichedCount += updatedBatch.size
            }
            onProgress(ScanProgress(true, "Analyzed acoustic tags ($enrichedCount updated)...", enrichedCount))
        }
        onProgress(ScanProgress(false, "Acoustic tag enrichment finished", enrichedCount))
        enrichedCount
    }

    private fun writeSynthChordWav(file: File, freqs: List<Double>, durationSec: Int) {
        val sampleRate = 44100
        val numSamples = sampleRate * durationSec
        val dataSize = numSamples * 2
        val header = ByteArrayOutputStream(44).apply {
            write("RIFF".toByteArray())
            writeIntLE(36 + dataSize)
            write("WAVE".toByteArray())
            write("fmt ".toByteArray())
            writeIntLE(16)
            writeShortLE(1)
            writeShortLE(1)
            writeIntLE(sampleRate)
            writeIntLE(sampleRate * 2)
            writeShortLE(2)
            writeShortLE(16)
            write("data".toByteArray())
            writeIntLE(dataSize)
        }.toByteArray()

        FileOutputStream(file).use { out ->
            out.write(header)
            val buffer = ByteArray(4096)
            var bufIdx = 0
            for (i in 0 until numSamples) {
                val t = i.toDouble() / sampleRate
                val bar = (t * 2.0).toInt() % freqs.size
                val root = freqs[0]
                val arp = freqs[bar]
                val envelope = 0.65 + 0.35 * sin(2.0 * PI * 1.5 * t)
                val fadeIn = (t / 0.4).coerceIn(0.0, 1.0)
                val fadeOut = ((durationSec - t) / 0.6).coerceIn(0.0, 1.0)
                val wave = (
                    0.45 * sin(2.0 * PI * root * t) +
                        0.30 * sin(2.0 * PI * (arp * 0.5) * t) +
                        0.25 * sin(2.0 * PI * arp * t)
                    ) * envelope * fadeIn * fadeOut * 0.45
                val sample = (wave * Short.MAX_VALUE).toInt().coerceIn(Short.MIN_VALUE.toInt(), Short.MAX_VALUE.toInt())
                buffer[bufIdx++] = (sample and 0xFF).toByte()
                buffer[bufIdx++] = ((sample shr 8) and 0xFF).toByte()
                if (bufIdx >= buffer.size) {
                    out.write(buffer, 0, bufIdx)
                    bufIdx = 0
                }
            }
            if (bufIdx > 0) out.write(buffer, 0, bufIdx)
        }
    }

    private fun writeProceduralAlbumArt(
        file: File,
        colorTop: Int,
        colorBottom: Int,
        accentColor: Int,
        variant: Int
    ) {
        val size = 360
        val bmp = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bmp)
        val bgPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            shader = LinearGradient(
                0f, 0f, size.toFloat(), size.toFloat(),
                colorTop, colorBottom, Shader.TileMode.CLAMP
            )
        }
        canvas.drawRect(0f, 0f, size.toFloat(), size.toFloat(), bgPaint)

        val ringPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = accentColor
            alpha = 210
            style = Paint.Style.STROKE
            strokeWidth = 14f
        }
        val cx = size * 0.5f
        val cy = size * 0.5f
        canvas.drawCircle(cx, cy, 98f, ringPaint)
        ringPaint.strokeWidth = 6f
        ringPaint.alpha = 130
        canvas.drawCircle(cx, cy, 134f, ringPaint)

        val sunPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = accentColor
            alpha = 230
        }
        canvas.drawCircle(cx + (variant - 1) * 18f, cy - 12f, 44f, sunPaint)

        FileOutputStream(file).use { out ->
            bmp.compress(Bitmap.CompressFormat.PNG, 92, out)
        }
        bmp.recycle()
    }

    private fun ByteArrayOutputStream.writeIntLE(value: Int) {
        write(value and 0xFF)
        write((value shr 8) and 0xFF)
        write((value shr 16) and 0xFF)
        write((value shr 24) and 0xFF)
    }

    private fun ByteArrayOutputStream.writeShortLE(value: Int) {
        write(value and 0xFF)
        write((value shr 8) and 0xFF)
    }

    private fun extractFolderName(rawPath: String): String {
        val cleaned = rawPath.trim().replace('\\', '/').trimEnd('/')
        if (cleaned.isEmpty()) return "Music"
        val parts = cleaned.split('/').filter { it.isNotBlank() }
        return if (rawPath.contains('.')) {
            parts.dropLast(1).lastOrNull() ?: "Music"
        } else {
            parts.lastOrNull() ?: "Music"
        }
    }

    private fun buildRelativePathFromRaw(rawPath: String, fallbackTitle: String): String {
        val cleaned = rawPath.trim().replace('\\', '/').trim('/')
        if (cleaned.isEmpty()) return fallbackTitle
        return if (cleaned.contains('/')) cleaned else "$cleaned/$fallbackTitle"
    }

    private fun guessMimeFromExtension(name: String): String {
        return when (name.substringAfterLast('.', "").lowercase()) {
            "flac" -> "audio/flac"
            "wav" -> "audio/wav"
            "m4a", "aac" -> "audio/mp4"
            "ogg", "opus" -> "audio/ogg"
            else -> "audio/mpeg"
        }
    }
}
