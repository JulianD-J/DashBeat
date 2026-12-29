package com.example

import android.app.Application
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Outline
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.graphics.shapes.Morph
import androidx.graphics.shapes.toPath
import androidx.media3.common.Player
import androidx.room.Room
import androidx.sqlite.db.SupportSQLiteDatabase
import androidx.sqlite.db.SupportSQLiteOpenHelper
import androidx.sqlite.db.framework.FrameworkSQLiteOpenHelperFactory
import androidx.test.core.app.ApplicationProvider
import com.example.bluetooth.RealBluetoothEngine
import com.example.data.local.ArtistPreferenceScope
import com.example.data.local.BlockTargetType
import com.example.data.local.BluetoothAction
import com.example.data.local.BluetoothMatchMode
import com.example.data.local.BluetoothTriggerEvent
import com.example.data.local.BluetoothTriggerRuleEntity
import com.example.data.local.CockpitContextSnapshot
import com.example.data.local.CockpitPreferences
import com.example.data.local.ColeShufflePreset
import com.example.data.local.ConditionOperator
import com.example.data.local.DashBeatDatabase
import com.example.data.local.DashBeatRepository
import com.example.data.local.DriverProfileEntity
import com.example.data.local.PlaceholderTagGuard
import com.example.data.local.PlaylistEntity
import com.example.data.local.PlaylistTrackCrossRef
import com.example.data.local.ProfileFavoriteCrossRef
import com.example.data.local.ProfilePlaybackState
import com.example.data.local.ProfilePlaybackStateStore
import com.example.data.local.ProfilePlaylistCrossRef
import com.example.data.local.SeatPosition
import com.example.data.local.ShuffleMode
import com.example.data.local.SmartAutoPlaylistKind
import com.example.data.local.TrackCandidateRow
import com.example.data.local.TrackEntity
import com.example.data.local.TrackLikeState
import com.example.data.local.TrackTelemetryEntity
import com.example.media.AlbumArtCache
import com.example.media.EmbeddedLyricsExtractor
import com.example.media.FilenameMetadataParser
import com.example.media.Id3AcousticExtractor
import com.example.media.LibraryCleanupScanner
import com.example.media.LocalLibrarySearchEngine
import com.example.media.SearchMatchResult
import com.example.media.UsbStorageResolver
import com.example.playback.AeroDashBridge
import com.example.playback.AeroDashCommandPayload
import com.example.playback.AeroDashCommandReceiver
import com.example.playback.PlayerVolumeController
import com.example.playback.SmartShuffleContext
import com.example.playback.SmartShuffleEngine
import com.example.ui.components.formatDurationMs
import com.example.ui.components.formatTrackDurationLabel
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.nio.charset.StandardCharsets
import kotlin.random.Random
import androidx.compose.ui.graphics.Color
import com.example.media.AdaptivePaletteColors
import com.example.ui.theme.ExpressiveMorphShape
import com.example.ui.theme.ExpressivePolygonShape
import com.example.ui.theme.ExpressiveShapeCatalog
import com.example.ui.theme.ExpressiveShapeToken
import com.example.ui.theme.expressiveGroupedShape
import com.example.ui.theme.profileShapeToken
import com.example.ui.theme.resolveCockpitTargetTokens
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import java.io.File

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [29, 31, 33])
class ExampleRobolectricTest {

    @Test
    fun `app name and duration formatting work`() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        assertEquals("DashBeat", context.getString(R.string.app_name))
        assertEquals("03:05", formatDurationMs(185_000L))
    }

    @Test
    fun `three united cabin seat profiles seed and bind playlists in Room`() = runTest {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val db = Room.inMemoryDatabaseBuilder(context, DashBeatDatabase::class.java)
            .allowMainThreadQueries()
            .build()
        val stateStore = ProfilePlaybackStateStore(context)
        val repo = DashBeatRepository(db.dashBeatDao(), CockpitPreferences(context), stateStore)

        repo.ensureDefaultProfiles()
        val profiles = repo.profilesWithPlaylists.first()
        assertEquals(3, profiles.size)
        assertEquals(
            listOf("Mom & Dad", "JulianD", "Ivan"),
            profiles.map { it.profile.name }
        )
        assertEquals(
            listOf(
                SeatPosition.FRONT_CABIN.name,
                SeatPosition.REAR_LEFT.name,
                SeatPosition.REAR_RIGHT.name
            ),
            profiles.map { it.profile.seatPosition }
        )

        val julianId = profiles.first { it.profile.name == "JulianD" }.profile.id
        val savedTracks = repo.upsertScannedTracks(
            listOf(
                TrackEntity(
                    uri = "file:///storage/udisk1/JulianD/MidnightDrive.flac",
                    relativePath = "JulianD/MidnightDrive.flac",
                    isUsbRelative = true,
                    title = "Midnight Drive",
                    artist = "Synth Lab",
                    album = "Highway 101",
                    durationMs = 210_000L,
                    mimeType = "audio/flac"
                )
            )
        )

        val playlistId = repo.createPlaylist(
            name = "JulianD USB Mix",
            sourceType = PlaylistEntity.SOURCE_USB_IMPORT,
            initialTrackIds = savedTracks.map { it.id },
            bindToProfileId = julianId
        )

        val updatedJulian = repo.profilesWithPlaylists.first().first { it.profile.id == julianId }
        assertTrue(updatedJulian.boundPlaylists.any { it.id == playlistId })
        assertEquals(playlistId, updatedJulian.profile.defaultPlaylistId)

        val added = repo.toggleFavorite(julianId, savedTracks.first().id)
        assertTrue(added)

        db.close()
    }

    @Test
    fun `legacy migration unites Mom and Dad merges playlists favorites rules and respects default deletion`() = runTest {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val db = Room.inMemoryDatabaseBuilder(context, DashBeatDatabase::class.java)
            .allowMainThreadQueries()
            .build()
        val dao = db.dashBeatDao()
        val stateStore = ProfilePlaybackStateStore(context)
        val repo = DashBeatRepository(dao, CockpitPreferences(context), stateStore)

        // Seed legacy v3 install with separate Mom, Dad, Julian, Ivan + Family/Guest + custom Demo
        val idsByName = LinkedHashMap<String, Long>()
        listOf("Mom", "Dad", "Julian", "Ivan", "Family", "Guest", "Demo").forEach { n ->
            val id = dao.insertProfile(
                DriverProfileEntity(
                    name = n,
                    tagline = "Legacy",
                    iconKey = "steering",
                    accentColorArgb = 0xFF38BDF8
                )
            )
            idsByName[n] = id
        }

        val dadId = idsByName.getValue("Dad")
        val momId = idsByName.getValue("Mom")
        stateStore.setActiveProfileId(dadId, commitSync = true)

        val trackId = dao.upsertTracksBatched(
            listOf(
                TrackEntity(
                    uri = "file:///storage/udisk1/Dad/Classic.mp3",
                    relativePath = "Dad/Classic.mp3",
                    isUsbRelative = true,
                    title = "Classic Highway",
                    artist = "Road King",
                    album = "Dad Classics",
                    durationMs = 195_000L
                )
            )
        ).first().id

        val dadPlaylistId = dao.insertPlaylist(PlaylistEntity(name = "Dad Classic Rock"))
        dao.replacePlaylistTracks(dadPlaylistId, listOf(trackId))
        dao.bindPlaylistToProfile(ProfilePlaylistCrossRef(dadId, dadPlaylistId))
        dao.addFavorite(ProfileFavoriteCrossRef(dadId, trackId))
        dao.insertBluetoothRule(
            BluetoothTriggerRuleEntity(
                profileId = dadId,
                ruleName = "Dad Watch",
                deviceName = "Dad-Garmin"
            )
        )

        repo.ensureDefaultProfiles()
        val migrated = repo.profilesWithPlaylists.first()
        assertEquals(listOf("Mom & Dad", "JulianD", "Ivan", "Demo"), migrated.map { it.profile.name })

        // Verify Dad's playlist, favorite, BT rule, and active state survived into united Mom & Dad
        val united = migrated.first { it.profile.name == "Mom & Dad" }
        assertEquals(momId, united.profile.id)
        assertEquals(SeatPosition.FRONT_CABIN.name, united.profile.seatPosition)
        assertTrue(united.boundPlaylists.any { it.id == dadPlaylistId })
        assertTrue(dao.getFavoriteTrackIdsSnapshot(united.profile.id).contains(trackId))
        assertTrue(dao.getBluetoothRulesSnapshot().any { it.profileId == united.profile.id && it.ruleName == "Dad Watch" })
        assertEquals(united.profile.id, stateStore.getActiveProfileId(-1L))

        // Delete default profiles — must delete the 3 defaults, keep "Demo", and NOT respawn defaults on restart
        repo.deleteAllDefaultProfiles()
        assertEquals(listOf("Demo"), repo.profilesWithPlaylists.first().map { it.profile.name })

        repo.ensureDefaultProfiles()
        assertEquals(listOf("Demo"), repo.profilesWithPlaylists.first().map { it.profile.name })

        // Explicit restore brings back the 3 united seat defaults alongside "Demo"
        repo.restoreCabinSeatProfiles()
        val restored = repo.profilesWithPlaylists.first().map { it.profile.name }
        assertTrue(restored.containsAll(listOf("Mom & Dad", "JulianD", "Ivan", "Demo")))

        db.close()
    }

    @Test
    fun `compound logic operators SINGLE AND OR EITHER evaluate accurate truth tables`() = runTest {
        // 1. Direct operator truth tables
        assertTrue(RealBluetoothEngine.evaluateRuleConditions(true, ConditionOperator.SINGLE, false))
        assertFalse(RealBluetoothEngine.evaluateRuleConditions(false, ConditionOperator.SINGLE, true))

        assertFalse(RealBluetoothEngine.evaluateRuleConditions(true, ConditionOperator.AND, false))
        assertTrue(RealBluetoothEngine.evaluateRuleConditions(true, ConditionOperator.AND, true))

        assertTrue(RealBluetoothEngine.evaluateRuleConditions(true, ConditionOperator.OR, false))
        assertTrue(RealBluetoothEngine.evaluateRuleConditions(true, ConditionOperator.OR, true))
        assertFalse(RealBluetoothEngine.evaluateRuleConditions(false, ConditionOperator.OR, false))

        // EITHER (XOR) must fire ONLY when one is true and one is false
        assertTrue(RealBluetoothEngine.evaluateRuleConditions(true, ConditionOperator.EITHER, false))
        assertTrue(RealBluetoothEngine.evaluateRuleConditions(false, ConditionOperator.EITHER, true))
        assertFalse(RealBluetoothEngine.evaluateRuleConditions(true, ConditionOperator.EITHER, true))
        assertFalse(RealBluetoothEngine.evaluateRuleConditions(false, ConditionOperator.EITHER, false))

        // 2. End-to-end context trigger evaluation in RealBluetoothEngine
        val context = ApplicationProvider.getApplicationContext<Context>()
        val db = Room.inMemoryDatabaseBuilder(context, DashBeatDatabase::class.java)
            .allowMainThreadQueries()
            .build()
        val repo = DashBeatRepository(db.dashBeatDao(), CockpitPreferences(context), ProfilePlaybackStateStore(context))
        repo.ensureDefaultProfiles()
        val frontDuoId = repo.profilesWithPlaylists.first().first { it.profile.name == "Mom & Dad" }.profile.id

        repo.saveBluetoothRule(
            BluetoothTriggerRuleEntity(
                profileId = frontDuoId,
                ruleName = "USB + Night Lounge",
                deviceName = "USB Flash",
                triggerEvent = BluetoothTriggerEvent.ON_USB_MOUNTED.name,
                logicOperator = ConditionOperator.AND.name,
                secondaryEvent = BluetoothTriggerEvent.ON_NIGHT_TIME.name,
                priority = 95,
                actionsCsv = "${BluetoothAction.ENABLE_NIGHT_DIMMER.name},${BluetoothAction.APPLY_EQ_NIGHT_LOUNGE.name}"
            )
        )

        val engine = RealBluetoothEngine(context, repo)
        val daytimeUsb = engine.evaluateContextTrigger(
            CockpitContextSnapshot(
                incomingEvent = BluetoothTriggerEvent.ON_USB_MOUNTED,
                isUsbMounted = true,
                hourOfDay = 14
            )
        )
        assertTrue(daytimeUsb.isEmpty()) // Daytime (14:00) -> B is false -> AND must NOT fire

        val nightUsb = engine.evaluateContextTrigger(
            CockpitContextSnapshot(
                incomingEvent = BluetoothTriggerEvent.ON_USB_MOUNTED,
                isUsbMounted = true,
                hourOfDay = 22
            )
        )
        assertEquals(1, nightUsb.size)
        assertTrue(nightUsb.first().actions.contains(BluetoothAction.APPLY_EQ_NIGHT_LOUNGE))

        db.close()
    }

    @Test
    fun `bluetooth training rules persist multiple actions and randomized MAC detection works`() = runTest {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val db = Room.inMemoryDatabaseBuilder(context, DashBeatDatabase::class.java)
            .allowMainThreadQueries()
            .build()
        val stateStore = ProfilePlaybackStateStore(context)
        val repo = DashBeatRepository(db.dashBeatDao(), CockpitPreferences(context), stateStore)

        repo.ensureDefaultProfiles()
        val julianD = repo.profilesWithPlaylists.first().first { it.profile.name == "JulianD" }

        assertTrue(RealBluetoothEngine.isLocallyAdministeredMac("DA:A1:19:00:11:22"))
        assertFalse(RealBluetoothEngine.isLocallyAdministeredMac("C8:47:8C:AA:BB:CC"))

        val actions = listOf(
            BluetoothAction.SWITCH_PROFILE,
            BluetoothAction.SHUFFLE_FAVORITES,
            BluetoothAction.SET_MEDIA_VOLUME,
            BluetoothAction.ANNOUNCE_TTS_GREETING,
            BluetoothAction.PUSH_AERODASH_STATE
        )
        val ruleId = repo.saveBluetoothRule(
            BluetoothTriggerRuleEntity(
                profileId = julianD.profile.id,
                ruleName = "JulianD MiBand + Phone",
                deviceName = "Julian-Pixel",
                macAddress = "DA:A1:19:00:11:22",
                deviceSignatureId = RealBluetoothEngine.buildSignatureId("Julian-Pixel", 0x020C),
                deviceKind = "PHONE",
                matchMode = BluetoothMatchMode.NAME_AND_DEVICE_ID.name,
                triggerEvent = BluetoothTriggerEvent.ON_CONNECT.name,
                logicOperator = ConditionOperator.EITHER.name,
                secondaryEvent = BluetoothTriggerEvent.ON_MORNING_COMMUTE.name,
                minRssiDbm = -75,
                priority = 90,
                actionsCsv = actions.joinToString(",") { it.name },
                targetVolumePercent = 72,
                ttsGreetingTemplate = "Welcome {profile} in {seat}"
            )
        )

        val savedRule = repo.bluetoothRulesFlow.first().find { it.id == ruleId }
        assertNotNull(savedRule)
        assertEquals(julianD.profile.id, savedRule?.profileId)
        assertEquals(ConditionOperator.EITHER.name, savedRule?.logicOperator)
        assertEquals(72, savedRule?.targetVolumePercent)
        assertTrue(savedRule!!.actionsCsv.contains(BluetoothAction.PUSH_AERODASH_STATE.name))

        db.close()
    }

    @Test
    fun `aeroDash bridge builds complete broadcast intent with active_profile and compressed jpeg art`() {
        val largeBitmap = Bitmap.createBitmap(800, 600, Bitmap.Config.ARGB_8888)
        val jpegBytes = AlbumArtCache.compressBitmapForBinder(
            source = largeBitmap,
            maxEdgePx = AeroDashBridge.MAX_ARTWORK_DIM_PX,
            maxBytes = AeroDashBridge.MAX_ARTWORK_BYTES
        )
        assertNotNull(jpegBytes)
        assertTrue(jpegBytes!!.size <= AeroDashBridge.MAX_ARTWORK_BYTES)

        // Repeat mapping check (Media3 ONE=1, ALL=2 -> AeroDash ALL=1, ONE=2)
        assertEquals(0, AeroDashBridge.mapMedia3RepeatToAeroDash(Player.REPEAT_MODE_OFF))
        assertEquals(1, AeroDashBridge.mapMedia3RepeatToAeroDash(Player.REPEAT_MODE_ALL))
        assertEquals(2, AeroDashBridge.mapMedia3RepeatToAeroDash(Player.REPEAT_MODE_ONE))

        val intent = AeroDashBridge.buildMusicStateIntent(
            title = "Midnight Drive",
            artist = "Synth Lab",
            album = "Highway 101",
            isPlaying = true,
            positionMs = 42_000L,
            durationMs = 210_000L,
            shuffleEnabled = true,
            repeatMode = AeroDashBridge.mapMedia3RepeatToAeroDash(Player.REPEAT_MODE_ONE),
            nextTitle = "Sunset Cruise",
            audioSessionId = 77,
            albumArtBytes = jpegBytes,
            activeProfile = "Mom & Dad",
            activeProfileSeat = "Front Duo"
        )

        assertEquals(AeroDashBridge.ACTION_MUSIC_STATE, intent.action)
        assertEquals("com.aistudio.aerodash.launcher", intent.`package`)
        assertEquals(BuildConfig.APPLICATION_ID, intent.getStringExtra(AeroDashBridge.EXTRA_SOURCE_PACKAGE))
        assertEquals("Midnight Drive", intent.getStringExtra(AeroDashBridge.EXTRA_TITLE))
        assertEquals("Synth Lab", intent.getStringExtra(AeroDashBridge.EXTRA_ARTIST))
        assertEquals("Highway 101", intent.getStringExtra(AeroDashBridge.EXTRA_ALBUM))
        assertTrue(intent.getBooleanExtra(AeroDashBridge.EXTRA_IS_PLAYING, false))
        assertEquals(42_000L, intent.getLongExtra(AeroDashBridge.EXTRA_POSITION_MS, -1L))
        assertEquals(210_000L, intent.getLongExtra(AeroDashBridge.EXTRA_DURATION_MS, -1L))
        assertTrue(intent.getBooleanExtra(AeroDashBridge.EXTRA_SHUFFLE_ENABLED, false))
        assertEquals(2, intent.getIntExtra(AeroDashBridge.EXTRA_REPEAT_MODE, -1))
        assertEquals("Sunset Cruise", intent.getStringExtra(AeroDashBridge.EXTRA_NEXT_TITLE))
        assertEquals(77, intent.getIntExtra(AeroDashBridge.EXTRA_AUDIO_SESSION_ID, -1))
        assertEquals("Mom & Dad", intent.getStringExtra(AeroDashBridge.EXTRA_ACTIVE_PROFILE))
        assertEquals("Front Duo", intent.getStringExtra(AeroDashBridge.EXTRA_ACTIVE_PROFILE_SEAT))
        assertEquals(jpegBytes.size, intent.getByteArrayExtra(AeroDashBridge.EXTRA_ALBUM_ART_BYTES)?.size)

        // When no profile is active, active_profile extra is omitted cleanly
        val noProfileIntent = AeroDashBridge.buildMusicStateIntent(
            title = "Track",
            artist = "Artist",
            album = "Album",
            isPlaying = false,
            positionMs = 0L,
            durationMs = 1000L,
            shuffleEnabled = false,
            repeatMode = 0,
            activeProfile = ""
        )
        assertNull(noProfileIntent.getStringExtra(AeroDashBridge.EXTRA_ACTIVE_PROFILE))
    }

    @Test
    fun `per profile playback state and 45 minute fresh session timer behave accurately`() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val store = ProfilePlaybackStateStore(context)

        store.saveProfileState(
            profileId = 3L,
            state = ProfilePlaybackState(
                lastRelativePath = "JulianD/Track01.mp3",
                lastPositionMs = 48_250L,
                queueIds = listOf(10L, 11L, 12L),
                wasPlaying = true,
                playlistName = "JulianD USB"
            ),
            commitSync = true
        )

        val loaded = store.getProfileState(3L)
        assertEquals("JulianD/Track01.mp3", loaded.lastRelativePath)
        assertEquals(48_250L, loaded.lastPositionMs)
        assertEquals(listOf(10L, 11L, 12L), loaded.queueIds)
        assertTrue(loaded.wasPlaying)

        val now = 1_700_000_000_000L
        store.updateLastActiveTimestamp(now - 20L * 60L * 1000L, commitSync = true)
        assertFalse(store.isFreshSession(now)) // 20 mins -> errand stop, skip prompt

        store.updateLastActiveTimestamp(now - 50L * 60L * 1000L, commitSync = true)
        assertTrue(store.isFreshSession(now)) // 50 mins -> fresh session
    }

    @Test
    fun `usb relative path dynamically resolves across changing mount roots`() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val resolver = UsbStorageResolver(context)
        val fakeRoot = File(context.cacheDir, "fake_udisk_1234").apply { mkdirs() }
        val songFile = File(fakeRoot, "Dad/ClassicRock.mp3").apply {
            parentFile?.mkdirs()
            writeBytes(byteArrayOf(1, 2, 3))
        }

        val track = TrackEntity(
            uri = "file:///storage/udisk1/Dad/ClassicRock.mp3",
            relativePath = "Dad/ClassicRock.mp3",
            isUsbRelative = true,
            title = "Classic Rock",
            artist = "Highway",
            album = "Dad Mix",
            durationMs = 120_000L
        )

        val resolved = resolver.resolvePlayableUri(track, listOf(fakeRoot.absolutePath))
        assertEquals(android.net.Uri.fromFile(songFile).toString(), resolved.toString())
        fakeRoot.deleteRecursively()
    }

    @Test
    fun `material expressive 35 shape catalog builds valid polygons and morph outlines`() {
        assertEquals(35, ExpressiveShapeToken.entries.size)
        val density = Density(2f)
        val canvasSize = Size(120f, 120f)

        ExpressiveShapeToken.entries.forEach { token ->
            val polygon = ExpressiveShapeCatalog.polygonFor(token)
            val androidPath = polygon.toPath()
            assertFalse("Path for ${token.name} should not be empty", androidPath.isEmpty)

            val outline = ExpressivePolygonShape(polygon).createOutline(
                size = canvasSize,
                layoutDirection = LayoutDirection.Ltr,
                density = density
            )
            if (android.os.Build.VERSION.SDK_INT <= android.os.Build.VERSION_CODES.Q) {
                assertTrue("Outline for ${token.name} should use safe Rounded fallback on API 29", outline is Outline.Rounded)
            } else {
                assertTrue("Outline for ${token.name} should be Generic", outline is Outline.Generic)
                assertFalse(
                    "Compose outline path for ${token.name} should not be empty",
                    (outline as Outline.Generic).path.isEmpty
                )
            }
        }

        val morphPairs = listOf(
            ExpressiveShapeToken.CIRCLE to ExpressiveShapeToken.COOKIE_7,
            ExpressiveShapeToken.HEART to ExpressiveShapeToken.SOFT_BURST,
            ExpressiveShapeToken.FLOWER to ExpressiveShapeToken.PILL,
            ExpressiveShapeToken.ARCH to ExpressiveShapeToken.GEM,
            ExpressiveShapeToken.SQUARE to ExpressiveShapeToken.COOKIE_7
        )
        morphPairs.forEach { (startToken, endToken) ->
            val morph = Morph(
                ExpressiveShapeCatalog.polygonFor(startToken),
                ExpressiveShapeCatalog.polygonFor(endToken)
            )
            val midAndroidPath = morph.toPath(progress = 0.5f)
            assertFalse("Morph path $startToken -> $endToken should not be empty", midAndroidPath.isEmpty)

            val morphOutline = ExpressiveMorphShape(morph, progress = 0.5f).createOutline(
                size = canvasSize,
                layoutDirection = LayoutDirection.Ltr,
                density = density
            )
            if (android.os.Build.VERSION.SDK_INT <= android.os.Build.VERSION_CODES.Q) {
                assertTrue(morphOutline is Outline.Rounded)
            } else {
                assertTrue(morphOutline is Outline.Generic)
                assertFalse((morphOutline as Outline.Generic).path.isEmpty)
            }
        }

        assertEquals(ExpressiveShapeToken.HEART, profileShapeToken("steering", "Mom & Dad"))
        assertEquals(ExpressiveShapeToken.SOFT_BURST, profileShapeToken("headphones", "JulianD"))
        assertEquals(ExpressiveShapeToken.COOKIE_9, profileShapeToken("bolt", "Ivan"))
    }

    @Test
    fun `expressiveGroupedShape varies outer and inner corner radii by list position`() {
        val density = Density(1f)
        val size = Size(200f, 80f)

        val single = expressiveGroupedShape(index = 0, count = 1, outerRadius = 26.dp, innerRadius = 8.dp) as RoundedCornerShape
        assertEquals(26f, single.topStart.toPx(size, density), 0.01f)
        assertEquals(26f, single.bottomEnd.toPx(size, density), 0.01f)

        val first = expressiveGroupedShape(index = 0, count = 3, outerRadius = 26.dp, innerRadius = 8.dp) as RoundedCornerShape
        val middle = expressiveGroupedShape(index = 1, count = 3, outerRadius = 26.dp, innerRadius = 8.dp) as RoundedCornerShape
        val last = expressiveGroupedShape(index = 2, count = 3, outerRadius = 26.dp, innerRadius = 8.dp) as RoundedCornerShape

        assertEquals(26f, first.topStart.toPx(size, density), 0.01f)
        assertEquals(26f, first.topEnd.toPx(size, density), 0.01f)
        assertEquals(8f, first.bottomStart.toPx(size, density), 0.01f)
        assertEquals(8f, first.bottomEnd.toPx(size, density), 0.01f)

        assertEquals(8f, middle.topStart.toPx(size, density), 0.01f)
        assertEquals(8f, middle.bottomEnd.toPx(size, density), 0.01f)

        assertEquals(8f, last.topStart.toPx(size, density), 0.01f)
        assertEquals(8f, last.topEnd.toPx(size, density), 0.01f)
        assertEquals(26f, last.bottomStart.toPx(size, density), 0.01f)
        assertEquals(26f, last.bottomEnd.toPx(size, density), 0.01f)
    }

    @Test
    fun `PlayerVolumeController handles set volume, step up down, mute unmute, persistence, and non-destructive voice duck`() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val store = ProfilePlaybackStateStore(context)
        val controller = PlayerVolumeController(store, smoothStepDelayMs = 0L)

        // SET_VOLUME persists user volume
        assertEquals(0.45f, controller.setVolume(0.45f), 0.001f)
        assertEquals(0.45f, controller.nonDuckedVolume, 0.001f)

        // Re-creating controller restores persisted user volume across process restarts
        val reloaded = PlayerVolumeController(store, smoothStepDelayMs = 0L)
        assertEquals(0.45f, reloaded.nonDuckedVolume, 0.001f)

        // VOLUME_UP by 2 steps (+0.16f) -> 0.61f
        assertEquals(0.61f, reloaded.volumeUp(2), 0.001f)
        // VOLUME_DOWN by 3 steps (-0.24f) -> 0.37f
        assertEquals(0.37f, reloaded.volumeDown(3), 0.001f)

        // Clamp upper and lower bounds
        assertEquals(1.0f, reloaded.volumeUp(20), 0.001f)
        assertEquals(0.0f, reloaded.volumeDown(20), 0.001f)
        assertEquals(1.0f, reloaded.unmute(), 0.001f)

        // When pre-mute volume is 0f, UNMUTE falls back to default 0.7f
        store.savePlayerVolume(volume = 0f, preMuteVolume = 0f, isMuted = true, commitSync = true)
        val mutedZeroDefault = PlayerVolumeController(store, smoothStepDelayMs = 0L)
        assertEquals(0.7f, mutedZeroDefault.unmute(), 0.001f)

        reloaded.setVolume(0.62f)
        assertEquals(0.0f, reloaded.mute(), 0.001f)
        assertTrue(reloaded.muted)
        assertEquals(0.62f, reloaded.unmute(), 0.001f)
        assertFalse(reloaded.muted)

        // MUTE then VOLUME_UP unmutes cleanly
        assertEquals(0.0f, reloaded.mute(), 0.001f)
        val afterUpFromMute = reloaded.volumeUp(1)
        assertFalse(reloaded.muted)
        assertEquals(0.08f, afterUpFromMute, 0.001f)

        // VOICE_DUCK is non-destructive and VOICE_UNDUCK restores without changing saved user volume
        reloaded.setVolume(0.64f)
        assertEquals(0.15f, reloaded.voiceDuck(0.15f), 0.001f)
        assertEquals(0.64f, reloaded.nonDuckedVolume, 0.001f)
        assertEquals(0.64f, store.getPlayerVolume(), 0.001f)

        // If user volume is already quieter than duck level, min(stored, duck) preserves quieter level
        reloaded.setVolume(0.10f)
        assertEquals(0.10f, reloaded.voiceDuck(0.15f), 0.001f)
        reloaded.setVolume(0.64f)
        assertEquals(0.15f, reloaded.voiceDuck(0.15f), 0.001f)

        var restoredVol = -1f
        reloaded.voiceUnduckSmooth(CoroutineScope(SupervisorJob() + Dispatchers.Unconfined), 0.15f) {
            restoredVol = it
        }
        assertEquals(0.64f, restoredVol, 0.001f)
        assertEquals(0.64f, reloaded.nonDuckedVolume, 0.001f)
    }

    @Test
    fun `AeroDashBridge state includes volume_level and builds command result intents accurately`() {
        val stateIntent = AeroDashBridge.buildMusicStateIntent(
            title = "Normal",
            artist = "Feid",
            album = "Feliz Cumpleaños Ferxxo",
            isPlaying = true,
            positionMs = 15_000L,
            durationMs = 170_000L,
            shuffleEnabled = false,
            repeatMode = AeroDashBridge.AERO_REPEAT_OFF,
            volumeLevel = 0.56f
        )
        assertEquals(0.56f, stateIntent.getFloatExtra(AeroDashBridge.EXTRA_VOLUME_LEVEL, -1f), 0.001f)

        val resultIntent = AeroDashBridge.buildCommandResultIntent(
            requestId = "req-hey-cole-42",
            success = true,
            matchedType = SearchMatchResult.TYPE_ARTIST,
            matchedTitle = "Normal",
            matchedArtist = "Feid",
            queuedCount = 7
        )
        assertEquals(AeroDashBridge.ACTION_MUSIC_COMMAND_RESULT, resultIntent.action)
        assertEquals(AeroDashBridge.AERODASH_PACKAGE, resultIntent.`package`)
        assertEquals("req-hey-cole-42", resultIntent.getStringExtra(AeroDashBridge.EXTRA_REQUEST_ID))
        assertTrue(resultIntent.getBooleanExtra(AeroDashBridge.EXTRA_SUCCESS, false))
        assertEquals("ARTIST", resultIntent.getStringExtra(AeroDashBridge.EXTRA_MATCHED_TYPE))
        assertEquals("Normal", resultIntent.getStringExtra(AeroDashBridge.EXTRA_MATCHED_TITLE))
        assertEquals("Feid", resultIntent.getStringExtra(AeroDashBridge.EXTRA_MATCHED_ARTIST))
        assertEquals(7, resultIntent.getIntExtra(AeroDashBridge.EXTRA_QUEUED_COUNT, -1))

        val incoming = Intent(AeroDashBridge.ACTION_MUSIC_COMMAND).apply {
            putExtra(AeroDashBridge.EXTRA_COMMAND, AeroDashBridge.CMD_SEARCH_AND_PLAY)
            putExtra(AeroDashBridge.EXTRA_REQUEST_ID, "req-99")
            putExtra(AeroDashBridge.EXTRA_SEARCH_QUERY, "pon fate")
            putExtra(AeroDashBridge.EXTRA_NORMALIZED_QUERY, "fate")
            putExtra(AeroDashBridge.EXTRA_SEARCH_TYPE, "ANY")
            putExtra(AeroDashBridge.EXTRA_LANGUAGE, "es")
            putExtra(AeroDashBridge.EXTRA_DELTA_STEPS, 2)
            putExtra(AeroDashBridge.EXTRA_DUCK_LEVEL, 0.12f)
            putExtra(AeroDashBridge.EXTRA_VOLUME_LEVEL, 0.80f)
        }
        val parsed = AeroDashCommandPayload.fromIntent(incoming)
        assertNotNull(parsed)
        assertEquals(AeroDashBridge.CMD_SEARCH_AND_PLAY, parsed!!.command)
        assertEquals("req-99", parsed.requestId)
        assertEquals("fate", parsed.normalizedQuery)
        assertEquals(2, parsed.deltaSteps)
        assertEquals(0.12f, parsed.duckLevel, 0.001f)
        assertEquals(0.80f, parsed.volumeLevel ?: -1f, 0.001f)
    }

    @Test
    fun `LocalLibrarySearchEngine handles ES EN STT quirks normalization and priority order`() {
        val library = listOf(
            TrackEntity(
                id = 1L,
                uri = "file:///storage/udisk1/Reggaeton/Feid/Normal.mp3",
                relativePath = "Reggaeton/Feid/Normal.mp3",
                title = "Normal",
                artist = "Feid",
                album = "Feliz Cumpleaños Ferxxo",
                durationMs = 171_000L,
                trackNumber = 1,
                folderName = "Feid"
            ),
            TrackEntity(
                id = 2L,
                uri = "file:///storage/udisk1/Reggaeton/Feid/Classy101.mp3",
                relativePath = "Reggaeton/Feid/Classy101.mp3",
                title = "Classy 101 (feat. Young Miko)",
                artist = "Feid feat. Young Miko",
                album = "Ferxxocalipsis",
                durationMs = 195_000L,
                trackNumber = 2,
                folderName = "Feid"
            ),
            TrackEntity(
                id = 3L,
                uri = "file:///storage/udisk1/Urbano/Provenza.mp3",
                relativePath = "Urbano/Provenza.mp3",
                title = "Provenza",
                artist = "Karol G",
                album = "Mañana Será Bonito",
                durationMs = 210_000L,
                trackNumber = 4,
                folderName = "Urbano"
            ),
            TrackEntity(
                id = 4L,
                uri = "file:///storage/udisk1/Urbano/TQG.mp3",
                relativePath = "Urbano/TQG.mp3",
                title = "TQG",
                artist = "Karol G & Shakira",
                album = "Mañana Será Bonito",
                durationMs = 198_000L,
                trackNumber = 2,
                folderName = "Urbano"
            ),
            TrackEntity(
                id = 5L,
                uri = "file:///storage/udisk1/SalsaUSB/CaliPachanguero.mp3",
                relativePath = "SalsaUSB/CaliPachanguero.mp3",
                title = "Cali Pachanguero",
                artist = "Grupo Niche",
                album = "No Hay Quinto Malo",
                durationMs = 290_000L,
                trackNumber = 1,
                folderName = "Salsa Clasica"
            )
        )

        // Normalization check: diacritics & feat. tags stripped cleanly
        assertEquals("cancion bonita", LocalLibrarySearchEngine.normalize("Canción Bonita (feat. Carlos Vives)"))
        assertEquals("manana sera bonito", LocalLibrarySearchEngine.normalize("Mañana Será Bonito"))

        // 1. "fate" -> matches artist "Feid" (queues all Feid tracks)
        val fateResult = LocalLibrarySearchEngine.search(
            tracks = library,
            rawQuery = "fate",
            normalizedQueryExtra = "fate",
            searchTypeRaw = "ANY",
            language = "en"
        )
        assertTrue(fateResult.success)
        assertEquals(SearchMatchResult.TYPE_ARTIST, fateResult.matchedType)
        assertTrue(fateResult.matchedArtist.contains("Feid", ignoreCase = true))
        assertEquals(2, fateResult.queuedCount)

        // 2. "carol ji" -> matches artist "Karol G" (including collaborator track)
        val carolResult = LocalLibrarySearchEngine.search(
            tracks = library,
            rawQuery = "carol ji",
            normalizedQueryExtra = "carol ji",
            searchTypeRaw = "ANY",
            language = "es"
        )
        assertTrue(carolResult.success)
        assertEquals(SearchMatchResult.TYPE_ARTIST, carolResult.matchedType)
        assertEquals(2, carolResult.queuedCount)

        // 3. Phonetic "chaquira" -> matches "Shakira"
        val shakiraResult = LocalLibrarySearchEngine.search(
            tracks = library,
            rawQuery = "chaquira",
            normalizedQueryExtra = "chaquira",
            searchTypeRaw = "ANY",
            language = "es"
        )
        assertTrue(shakiraResult.success)
        assertEquals(SearchMatchResult.TYPE_ARTIST, shakiraResult.matchedType)
        assertEquals(1, shakiraResult.queuedCount)

        // 4. FOLDER searchType skips Artist priority and matches folder cleanly
        val folderResult = LocalLibrarySearchEngine.search(
            tracks = library,
            rawQuery = "salsa clasica",
            normalizedQueryExtra = "salsa clasica",
            searchTypeRaw = "FOLDER",
            language = "es"
        )
        assertTrue(folderResult.success)
        assertEquals(SearchMatchResult.TYPE_FOLDER, folderResult.matchedType)
        assertEquals("Salsa Clasica", folderResult.matchedTitle)
        assertEquals(1, folderResult.queuedCount)

        // 5. ALBUM match queues album tracks ordered by trackNumber
        val albumResult = LocalLibrarySearchEngine.search(
            tracks = library,
            rawQuery = "manana sera bonito",
            normalizedQueryExtra = "manana sera bonito",
            searchTypeRaw = "ALBUM",
            language = "es"
        )
        assertTrue(albumResult.success)
        assertEquals(SearchMatchResult.TYPE_ALBUM, albumResult.matchedType)
        assertEquals(2, albumResult.queuedCount)
        assertEquals("TQG", albumResult.queue.first().title) // trackNumber 2 before trackNumber 4

        // 6. Track TITLE match plays winner first + related tracks in same album/folder
        val titleResult = LocalLibrarySearchEngine.search(
            tracks = library,
            rawQuery = "provenza",
            normalizedQueryExtra = "provenza",
            searchTypeRaw = "ANY",
            language = "es"
        )
        assertTrue(titleResult.success)
        assertEquals(SearchMatchResult.TYPE_TITLE, titleResult.matchedType)
        assertEquals("Provenza", titleResult.matchedTitle)
        assertEquals("Provenza", titleResult.queue.first().title)
        assertEquals(2, titleResult.queuedCount)

        // 7. Zero matches returns NONE with empty queue
        val noneResult = LocalLibrarySearchEngine.search(
            tracks = library,
            rawQuery = "beethoven symphony 9",
            normalizedQueryExtra = "beethoven symphony 9",
            searchTypeRaw = "ANY",
            language = "en"
        )
        assertFalse(noneResult.success)
        assertEquals(SearchMatchResult.TYPE_NONE, noneResult.matchedType)
        assertEquals("", noneResult.matchedTitle)
        assertEquals("", noneResult.matchedArtist)
        assertEquals(0, noneResult.queuedCount)
    }

    @Test
    fun `AeroDashCommandReceiver updates volume and replies immediately on zero-match SEARCH_AND_PLAY`() {
        val app = ApplicationProvider.getApplicationContext<DashBeatApplication>()
        val shadowApp = shadowOf(app as Application)
        shadowApp.clearBroadcastIntents()

        val receiver = AeroDashCommandReceiver()

        // Cold-start SET_VOLUME updates volumeController without needing FGS
        receiver.onReceive(
            app,
            Intent(AeroDashBridge.ACTION_MUSIC_COMMAND).apply {
                putExtra(AeroDashBridge.EXTRA_COMMAND, AeroDashBridge.CMD_SET_VOLUME)
                putExtra(AeroDashBridge.EXTRA_VOLUME_LEVEL, 0.35f)
            }
        )
        assertEquals(0.35f, app.container.volumeController.nonDuckedVolume, 0.001f)

        // Cold-start SEARCH_AND_PLAY with no matching track immediately emits failure ACTION_MUSIC_COMMAND_RESULT
        receiver.onReceive(
            app,
            Intent(AeroDashBridge.ACTION_MUSIC_COMMAND).apply {
                putExtra(AeroDashBridge.EXTRA_COMMAND, AeroDashBridge.CMD_SEARCH_AND_PLAY)
                putExtra(AeroDashBridge.EXTRA_REQUEST_ID, "req-zero-match")
                putExtra(AeroDashBridge.EXTRA_SEARCH_QUERY, "zzzz nonexistent song")
                putExtra(AeroDashBridge.EXTRA_NORMALIZED_QUERY, "zzzz nonexistent song")
                putExtra(AeroDashBridge.EXTRA_SEARCH_TYPE, "ANY")
            }
        )

        // Wait for goAsync IO coroutine to emit broadcast cleanly across cold Room init
        val deadline = System.currentTimeMillis() + 10_000L
        var resultBroadcast: Intent? = null
        while (System.currentTimeMillis() < deadline && resultBroadcast == null) {
            resultBroadcast = shadowApp.broadcastIntents.find {
                it.action == AeroDashBridge.ACTION_MUSIC_COMMAND_RESULT &&
                    it.getStringExtra(AeroDashBridge.EXTRA_REQUEST_ID) == "req-zero-match"
            }
            if (resultBroadcast == null) Thread.sleep(25L)
        }
        assertNotNull(resultBroadcast)
        assertEquals(AeroDashBridge.AERODASH_PACKAGE, resultBroadcast!!.`package`)
        assertFalse(resultBroadcast.getBooleanExtra(AeroDashBridge.EXTRA_SUCCESS, true))
        assertEquals(SearchMatchResult.TYPE_NONE, resultBroadcast.getStringExtra(AeroDashBridge.EXTRA_MATCHED_TYPE))
        assertEquals(0, resultBroadcast.getIntExtra(AeroDashBridge.EXTRA_QUEUED_COUNT, -1))
    }

    @Test
    fun `ShuffleMode cycles Spotify style OFF STANDARD COLE_SHUFFLE and persists in DataStore`() = runTest {
        assertEquals(ShuffleMode.STANDARD, ShuffleMode.OFF.next())
        assertEquals(ShuffleMode.COLE_SHUFFLE, ShuffleMode.STANDARD.next())
        assertEquals(ShuffleMode.OFF, ShuffleMode.COLE_SHUFFLE.next())
        assertFalse(ShuffleMode.OFF.isEnabled)
        assertTrue(ShuffleMode.STANDARD.isEnabled)
        assertTrue(ShuffleMode.COLE_SHUFFLE.isEnabled)

        val context = ApplicationProvider.getApplicationContext<Context>()
        val prefs = CockpitPreferences(context)
        prefs.setShuffleModeAndRepeat(ShuffleMode.COLE_SHUFFLE, Player.REPEAT_MODE_ALL)
        prefs.setColeShufflePreset(ColeShufflePreset.VIBE_LOCK)

        val loaded = prefs.settingsFlow.first()
        assertEquals(ShuffleMode.COLE_SHUFFLE, loaded.shuffleMode)
        assertTrue(loaded.shuffleEnabled)
        assertEquals(Player.REPEAT_MODE_ALL, loaded.repeatMode)
        assertEquals(ColeShufflePreset.VIBE_LOCK, loaded.coleShufflePreset)

        // AeroDash intent carries both shuffle_enabled and shuffle_mode
        val aeroIntent = AeroDashBridge.buildMusicStateIntent(
            title = "Road Groove",
            artist = "Artist",
            album = "Album",
            isPlaying = true,
            positionMs = 1000L,
            durationMs = 180_000L,
            shuffleEnabled = true,
            repeatMode = 0,
            shuffleModeName = ShuffleMode.COLE_SHUFFLE.name
        )
        assertTrue(aeroIntent.getBooleanExtra(AeroDashBridge.EXTRA_SHUFFLE_ENABLED, false))
        assertEquals("COLE_SHUFFLE", aeroIntent.getStringExtra(AeroDashBridge.EXTRA_SHUFFLE_MODE))
    }

    @Test
    fun `SmartShuffleEngine enforces disliked exclusion, acoustic bridge, GPS speed, artist spread, and presets`() {
        val currentTrack = TrackEntity(
            id = 1L,
            uri = "file:///usb/a.mp3",
            title = "Current Groove",
            artist = "Alpha Band",
            album = "Drive",
            durationMs = 200_000L,
            genre = "Synthwave",
            releaseYear = 2022,
            bpm = 122
        )
        val matchedHighwayGem = TrackCandidateRow(
            track = TrackEntity(
                id = 2L,
                uri = "file:///usb/b.mp3",
                title = "Highway Surge",
                artist = "Beta Synth",
                album = "Night",
                durationMs = 200_000L,
                genre = "Synthwave",
                releaseYear = 2023,
                bpm = 124
            ),
            telemetry = TrackTelemetryEntity(
                trackId = 2L,
                playCount = 4,
                skipCount = 0,
                nightPlays = 4,
                userRating = 1
            )
        )
        val dislikedTrack = TrackCandidateRow(
            track = TrackEntity(
                id = 3L,
                uri = "file:///usb/c.mp3",
                title = "Disliked Song",
                artist = "Gamma",
                album = "X",
                durationMs = 200_000L,
                genre = "Synthwave",
                bpm = 122
            ),
            telemetry = TrackTelemetryEntity(trackId = 3L, userRating = -1)
        )
        val recentArtistPenalized = TrackCandidateRow(
            track = TrackEntity(
                id = 4L,
                uri = "file:///usb/d.mp3",
                title = "Alpha B-Side",
                artist = "Alpha Band",
                album = "Drive",
                durationMs = 190_000L,
                genre = "Synthwave",
                bpm = 120
            ),
            telemetry = TrackTelemetryEntity(trackId = 4L, playCount = 2)
        )
        val forgottenDeepCut = TrackCandidateRow(
            track = TrackEntity(
                id = 5L,
                uri = "file:///usb/e.mp3",
                title = "Dusty Vinyl",
                artist = "Delta",
                album = "Vault",
                durationMs = 210_000L,
                genre = "Rock",
                releaseYear = 1998,
                bpm = 96
            ),
            telemetry = TrackTelemetryEntity(
                trackId = 5L,
                playCount = 0,
                lastPlayedAt = 0L
            )
        )

        val highwayCtx = SmartShuffleContext(
            preset = ColeShufflePreset.AUTO_DRIVE,
            currentTrack = currentTrack,
            hourOfDay = 21, // Night
            gpsSpeedKmh = 95f, // Highway > 70 km/h
            elapsedSinceBootMs = 3L * 60L * 1000L, // Cold boot < 10 min
            recentArtistsRing = listOf("Alpha Band")
        )

        // Disliked track strictly scores 0.0
        assertEquals(0.0, SmartShuffleEngine.scoreCandidate(dislikedTrack, highwayCtx), 0.001)

        // Highway matched track outscores same-artist penalized track and cold unplayed cut
        val gemScore = SmartShuffleEngine.scoreCandidate(matchedHighwayGem, highwayCtx)
        val penalizedScore = SmartShuffleEngine.scoreCandidate(recentArtistPenalized, highwayCtx)
        val forgottenScoreAuto = SmartShuffleEngine.scoreCandidate(forgottenDeepCut, highwayCtx)
        assertTrue(gemScore > forgottenScoreAuto)
        assertTrue(penalizedScore < 0.0) // -100 artist cooldown penalty pushes it below 0

        // FORGOTTEN_GEMS preset boosts unplayed/deep cuts and penalizes recent replays
        val gemsCtx = highwayCtx.copy(preset = ColeShufflePreset.FORGOTTEN_GEMS, recentArtistsRing = emptyList())
        assertTrue(SmartShuffleEngine.scoreCandidate(forgottenDeepCut, gemsCtx) > forgottenScoreAuto)
        assertTrue(SmartShuffleEngine.scoreCandidate(matchedHighwayGem, gemsCtx) < gemScore)
        val neutralGemsCtx = SmartShuffleContext(preset = ColeShufflePreset.FORGOTTEN_GEMS)
        assertTrue(
            SmartShuffleEngine.scoreCandidate(forgottenDeepCut, neutralGemsCtx) >
                SmartShuffleEngine.scoreCandidate(matchedHighwayGem, neutralGemsCtx)
        )

        // VIBE_LOCK gives extra +25 genre +22 BPM bonus vs CROWD_PLEASER
        val vibeCtx = highwayCtx.copy(preset = ColeShufflePreset.VIBE_LOCK)
        assertTrue(SmartShuffleEngine.scoreCandidate(matchedHighwayGem, vibeCtx) > gemScore)

        // Batch selection with 6 diverse artists should produce 5 distinct tracks without adjacent duplicates
        val pool = (1..8).map { i ->
            TrackCandidateRow(
                track = TrackEntity(
                    id = 100L + i,
                    uri = "file:///usb/$i.mp3",
                    title = "Track $i",
                    artist = "Artist $i",
                    album = "Album",
                    durationMs = 180_000L,
                    genre = "Synthwave",
                    bpm = 120
                ),
                telemetry = TrackTelemetryEntity(trackId = 100L + i, playCount = i % 3)
            )
        }
        val batch = SmartShuffleEngine.selectWeightedBatch(
            candidates = pool,
            context = SmartShuffleContext(preset = ColeShufflePreset.AUTO_DRIVE),
            batchSize = 6,
            random = Random(42)
        )
        assertEquals(6, batch.selectedTracks.size)
        assertEquals(6, batch.selectedTracks.map { it.id }.toSet().size)
    }

    @Test
    fun `Room telemetry tracks completions, early skips, dislikes, and pool cooldown relaxation`() = runTest {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val db = Room.inMemoryDatabaseBuilder(context, DashBeatDatabase::class.java)
            .allowMainThreadQueries()
            .build()
        val repo = DashBeatRepository(db.dashBeatDao(), CockpitPreferences(context), ProfilePlaybackStateStore(context))

        val saved = repo.upsertScannedTracks(
            listOf(
                TrackEntity(
                    uri = "file:///usb/t1.mp3",
                    title = "Sunny Drive",
                    artist = "Artist A",
                    album = "Summer",
                    durationMs = 180_000L,
                    genre = "Pop",
                    releaseYear = 2021,
                    bpm = 118
                ),
                TrackEntity(
                    uri = "file:///usb/t2.mp3",
                    title = "Late Highway",
                    artist = "Artist B",
                    album = "Night",
                    durationMs = 200_000L,
                    genre = "Pop",
                    releaseYear = 2022,
                    bpm = 124
                ),
                TrackEntity(
                    uri = "file:///usb/t3.mp3",
                    title = "Skip This",
                    artist = "Artist C",
                    album = "Mix",
                    durationMs = 190_000L,
                    genre = "Rock",
                    releaseYear = 2010,
                    bpm = 92
                )
            )
        )
        val t1 = saved[0]
        val t2 = saved[1]
        val t3 = saved[2]

        val now = 1_750_000_000_000L
        repo.recordTrackCompleted(t1.id, nowMs = now, hourOfDay = 9, speedKmh = 85f)
        val tel1 = repo.getTelemetryForTrack(t1.id)
        assertNotNull(tel1)
        assertEquals(1, tel1!!.playCount)
        assertEquals(1, tel1.morningPlays)
        assertEquals(1, tel1.highSpeedPlays)

        repo.recordTrackSkippedEarly(t2.id, nowMs = now)
        val tel2 = repo.getTelemetryForTrack(t2.id)
        assertEquals(1, tel2!!.skipCount)

        // Dislike hides track completely from Smart Shuffle SQL pool
        repo.setTrackUserRating(t3.id, -1)
        val pool = repo.querySmartShuffleCandidatePool(
            preset = ColeShufflePreset.AUTO_DRIVE,
            currentTrack = null,
            excludedTrackIds = emptySet(),
            nowMs = now + 1000L,
            limit = 60
        )
        assertFalse(pool.any { it.track.id == t3.id })
        // Since library has < 150 tracks, cooldown relaxes and includes t1 & t2 even though played 1s ago
        assertTrue(pool.any { it.track.id == t1.id })
        assertTrue(pool.any { it.track.id == t2.id })

        // Reset cooldowns zeroes lastPlayedAt cleanly
        repo.resetAllRecencyCooldowns()
        assertEquals(0L, repo.getTelemetryForTrack(t1.id)?.lastPlayedAt)

        db.close()
    }

    @Test
    fun `Id3AcousticExtractor decodes TBPM TCON TYER frames cleanly`() {
        fun frame(id: String, text: String): ByteArray {
            val payload = byteArrayOf(0x03) + text.toByteArray(StandardCharsets.UTF_8) // UTF-8
            val out = ByteArrayOutputStream()
            out.write(id.toByteArray(StandardCharsets.ISO_8859_1))
            out.write((payload.size ushr 24) and 0xFF)
            out.write((payload.size ushr 16) and 0xFF)
            out.write((payload.size ushr 8) and 0xFF)
            out.write(payload.size and 0xFF)
            out.write(0)
            out.write(0)
            out.write(payload)
            return out.toByteArray()
        }

        val frames = frame("TBPM", "126.4") + frame("TCON", "(17)") + frame("TYER", "2023")
        val size = frames.size
        val header = byteArrayOf(
            'I'.code.toByte(), 'D'.code.toByte(), '3'.code.toByte(),
            3, 0, 0, // ID3v2.3
            ((size ushr 21) and 0x7F).toByte(),
            ((size ushr 14) and 0x7F).toByte(),
            ((size ushr 7) and 0x7F).toByte(),
            (size and 0x7F).toByte()
        )
        val tags = Id3AcousticExtractor.parseId3v2Tags(ByteArrayInputStream(header + frames))
        assertEquals(126, tags.bpm)
        assertEquals("Rock", tags.genre) // ID3v1 code (17) -> Rock
        assertEquals(2023, tags.releaseYear)
    }

    @Test
    fun `DashBeatDatabase MIGRATION_4_5 upgrades tracks and creates track_telemetry table cleanly`() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val dbFile = context.getDatabasePath("test_mig_4_5.db")
        if (dbFile.exists()) dbFile.delete()

        val config = SupportSQLiteOpenHelper.Configuration.builder(context)
            .name(dbFile.name)
            .callback(object : SupportSQLiteOpenHelper.Callback(4) {
                override fun onCreate(db: SupportSQLiteDatabase) {
                    db.execSQL(
                        """
                        CREATE TABLE IF NOT EXISTS `tracks` (
                            `id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                            `uri` TEXT NOT NULL,
                            `relativePath` TEXT NOT NULL,
                            `isUsbRelative` INTEGER NOT NULL,
                            `title` TEXT NOT NULL,
                            `artist` TEXT NOT NULL,
                            `album` TEXT NOT NULL,
                            `durationMs` INTEGER NOT NULL,
                            `mimeType` TEXT NOT NULL,
                            `bitrateKbps` INTEGER NOT NULL,
                            `sampleRateHz` INTEGER NOT NULL,
                            `trackNumber` INTEGER NOT NULL,
                            `folderName` TEXT NOT NULL,
                            `albumArtUri` TEXT,
                            `dateAdded` INTEGER NOT NULL
                        )
                        """.trimIndent()
                    )
                    db.execSQL(
                        "INSERT INTO tracks (id, uri, relativePath, isUsbRelative, title, artist, album, durationMs, mimeType, bitrateKbps, sampleRateHz, trackNumber, folderName, albumArtUri, dateAdded) " +
                            "VALUES (10, 'file:///usb/v4.mp3', 'v4.mp3', 1, 'Old Track', 'Artist', 'Album', 180000, 'audio/mpeg', 320, 44100, 1, 'USB', NULL, 1000)"
                    )
                }

                override fun onUpgrade(db: SupportSQLiteDatabase, oldVersion: Int, newVersion: Int) {}
            })
            .build()

        val helper = FrameworkSQLiteOpenHelperFactory().create(config)
        val rawDb = helper.writableDatabase
        DashBeatDatabase.MIGRATION_4_5.migrate(rawDb)

        rawDb.query("SELECT genre, releaseYear, bpm FROM tracks WHERE id = 10").use { c ->
            assertTrue(c.moveToFirst())
            assertNull(c.getString(0))
            assertTrue(c.isNull(1))
            assertTrue(c.isNull(2))
        }
        rawDb.execSQL("INSERT INTO track_telemetry (trackId, playCount) VALUES (10, 5)")
        rawDb.query("SELECT playCount FROM track_telemetry WHERE trackId = 10").use { c ->
            assertTrue(c.moveToFirst())
            assertEquals(5, c.getInt(0))
        }
        helper.close()
        dbFile.delete()
    }

    @Test
    fun `FilenameMetadataParser handles old untagged MP3 WAV files and formats clean subtitles`() {
        val vallenato = FilenameMetadataParser.parse(
            rawFilename = "01 - Diomedes Diaz - La Plata.mp3",
            embeddedTitle = "Track 01",
            embeddedArtist = "<unknown>",
            embeddedAlbum = "Unknown Album",
            folderName = "Vallenato"
        )
        assertEquals("La Plata", vallenato.title)
        assertEquals("Diomedes Diaz", vallenato.artist)
        assertEquals("", vallenato.album)
        assertEquals(1, vallenato.trackNumber)

        val wavUnderscore = FilenameMetadataParser.parse(
            rawFilename = "05_Backroad_Anthem.wav",
            embeddedTitle = null,
            embeddedArtist = "Unknown Artist",
            embeddedAlbum = "",
            folderName = "JulianD"
        )
        assertEquals("Backroad Anthem", wavUnderscore.title)
        assertEquals("", wavUnderscore.artist)
        assertEquals(5, wavUnderscore.trackNumber)

        val untaggedTrack = TrackEntity(
            uri = "file:///usb/JulianD/05_Backroad_Anthem.wav",
            relativePath = "JulianD/05_Backroad_Anthem.wav",
            title = wavUnderscore.title,
            artist = wavUnderscore.artist,
            album = wavUnderscore.album,
            folderName = "JulianD",
            durationMs = 0L
        )
        assertEquals("Folder: JulianD", FilenameMetadataParser.formatTrackSubtitle(untaggedTrack))
        assertEquals("--:--", formatTrackDurationLabel(0L))
        assertEquals("03:05", formatTrackDurationLabel(185_000L))
    }

    @Test
    fun `strict per-profile folder ownership isolates JulianD and Mom & Dad across library and ColeShuffle`() = runTest {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val db = Room.inMemoryDatabaseBuilder(context, DashBeatDatabase::class.java)
            .allowMainThreadQueries()
            .build()
        val prefs = CockpitPreferences(context)
        prefs.setStrictFolderOwnership(true)
        val repo = DashBeatRepository(db.dashBeatDao(), prefs, ProfilePlaybackStateStore(context))
        repo.ensureDefaultProfiles()

        val profiles = repo.profilesWithPlaylists.first()
        val momDadId = profiles.first { it.profile.name == "Mom & Dad" }.profile.id
        val julianId = profiles.first { it.profile.name == "JulianD" }.profile.id

        val saved = repo.upsertScannedTracks(
            listOf(
                TrackEntity(
                    uri = "file:///usb/JulianD/TrackA.mp3",
                    relativePath = "JulianD/TrackA.mp3",
                    isUsbRelative = true,
                    title = "Track A",
                    artist = "",
                    album = "",
                    folderName = "JulianD",
                    durationMs = 0L
                ),
                TrackEntity(
                    uri = "file:///usb/JulianD/TrackB.mp3",
                    relativePath = "JulianD/TrackB.mp3",
                    isUsbRelative = true,
                    title = "Track B",
                    artist = "",
                    album = "",
                    folderName = "JulianD",
                    durationMs = 0L
                ),
                TrackEntity(
                    uri = "file:///usb/MomDadMix/Bolero.mp3",
                    relativePath = "MomDadMix/Bolero.mp3",
                    isUsbRelative = true,
                    title = "Bolero Clasico",
                    artist = "Trio",
                    album = "",
                    folderName = "MomDadMix",
                    durationMs = 190_000L
                )
            )
        )
        val julianA = saved[0]
        val julianB = saved[1]
        val momTrack = saved[2]

        repo.assignFolderToProfile(julianId, "juliand", "JulianD", "JulianD", exclusive = true)
        repo.assignFolderToProfile(momDadId, "momdadmix", "MomDadMix", "MomDadMix", exclusive = true)

        val julianScoped = repo.getScopedTracksForProfile(julianId)
        assertEquals(setOf(julianA.id, julianB.id), julianScoped.map { it.id }.toSet())
        assertFalse(julianScoped.any { it.id == momTrack.id })

        val momScoped = repo.getScopedTracksForProfile(momDadId)
        assertEquals(setOf(momTrack.id), momScoped.map { it.id }.toSet())

        // ColeShuffle candidate query strictly honors allowedTrackIds so Mom & Dad never get JulianD songs
        val poolForMom = repo.querySmartShuffleCandidatePool(
            preset = ColeShufflePreset.AUTO_DRIVE,
            currentTrack = null,
            excludedTrackIds = emptySet(),
            allowedTrackIds = momScoped.map { it.id }.toSet(),
            limit = 60
        )
        assertEquals(listOf(momTrack.id), poolForMom.map { it.track.id })

        // Reassign MomDadMix to JulianD cleanly moves ownership without mix-ups
        repo.assignFolderToProfile(julianId, "momdadmix", "MomDadMix", "MomDadMix", exclusive = true)
        assertEquals(3, repo.getScopedTracksForProfile(julianId).size)
        assertTrue(repo.getScopedTracksForProfile(momDadId).isEmpty())

        // Unassign makes MomDadMix shared (unclaimed) again
        repo.unassignFolder("momdadmix")
        assertTrue(repo.getScopedTracksForProfile(momDadId).any { it.id == momTrack.id })

        db.close()
    }

    @Test
    fun `SmartShuffleEngine boosts same-folder tracks when ID3 acoustic tags are missing`() {
        val currentUntagged = TrackEntity(
            id = 1L,
            uri = "file:///usb/OldSalsa/01.mp3",
            relativePath = "OldSalsa/01.mp3",
            title = "01",
            artist = "",
            album = "",
            folderName = "OldSalsa",
            durationMs = 0L,
            genre = null,
            releaseYear = null,
            bpm = null
        )
        val sameFolderCandidate = TrackCandidateRow(
            track = TrackEntity(
                id = 2L,
                uri = "file:///usb/OldSalsa/02.mp3",
                relativePath = "OldSalsa/02.mp3",
                title = "02",
                artist = "",
                album = "",
                folderName = "OldSalsa",
                durationMs = 0L,
                genre = null,
                releaseYear = null,
                bpm = null
            ),
            telemetry = null
        )
        val otherFolderCandidate = TrackCandidateRow(
            track = TrackEntity(
                id = 3L,
                uri = "file:///usb/OtherCrate/09.mp3",
                relativePath = "OtherCrate/09.mp3",
                title = "09",
                artist = "",
                album = "",
                folderName = "OtherCrate",
                durationMs = 0L,
                genre = null,
                releaseYear = null,
                bpm = null
            ),
            telemetry = null
        )

        val ctx = SmartShuffleContext(
            preset = ColeShufflePreset.VIBE_LOCK,
            currentTrack = currentUntagged,
            recentArtistsRing = emptyList()
        )
        val sameScore = SmartShuffleEngine.scoreCandidate(sameFolderCandidate, ctx)
        val otherScore = SmartShuffleEngine.scoreCandidate(otherFolderCandidate, ctx)
        assertTrue(sameScore > otherScore)
        val batchResult = SmartShuffleEngine.selectWeightedBatch(
            candidates = listOf(sameFolderCandidate),
            context = ctx,
            batchSize = 1,
            random = Random(1)
        )
        assertTrue(batchResult.reasonSummary.contains("Crate: OldSalsa"))
    }

    @Test
    fun `DashBeatDatabase MIGRATION_5_6 creates profile_folder_ownership and backfills boundFolderHint`() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val dbFile = context.getDatabasePath("test_mig_5_6.db")
        if (dbFile.exists()) dbFile.delete()

        val config = SupportSQLiteOpenHelper.Configuration.builder(context)
            .name(dbFile.name)
            .callback(object : SupportSQLiteOpenHelper.Callback(5) {
                override fun onCreate(db: SupportSQLiteDatabase) {
                    db.execSQL(
                        """
                        CREATE TABLE IF NOT EXISTS `driver_profiles` (
                            `id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                            `name` TEXT NOT NULL,
                            `tagline` TEXT NOT NULL,
                            `iconKey` TEXT NOT NULL,
                            `accentColorArgb` INTEGER NOT NULL,
                            `boundFolderHint` TEXT NOT NULL,
                            `defaultPlaylistId` INTEGER,
                            `autoPlayOnSelect` INTEGER NOT NULL,
                            `seatPosition` TEXT NOT NULL,
                            `isDefaultProfile` INTEGER NOT NULL,
                            `createdAt` INTEGER NOT NULL
                        )
                        """.trimIndent()
                    )
                    db.execSQL(
                        "INSERT INTO driver_profiles (id, name, tagline, iconKey, accentColorArgb, boundFolderHint, defaultPlaylistId, autoPlayOnSelect, seatPosition, isDefaultProfile, createdAt) " +
                            "VALUES (7, 'JulianD', 'Back Seat', 'bolt', 4294929226, 'JulianD', NULL, 1, 'REAR_LEFT', 1, 5000)"
                    )
                }

                override fun onUpgrade(db: SupportSQLiteDatabase, oldVersion: Int, newVersion: Int) {}
            })
            .build()

        val helper = FrameworkSQLiteOpenHelperFactory().create(config)
        val rawDb = helper.writableDatabase
        DashBeatDatabase.MIGRATION_5_6.migrate(rawDb)

        rawDb.query("SELECT profileId, folderKey, displayName, isExclusive FROM profile_folder_ownership WHERE profileId = 7").use { c ->
            assertTrue(c.moveToFirst())
            assertEquals("juliand", c.getString(1))
            assertEquals("JulianD", c.getString(2))
            assertEquals(1, c.getInt(3))
        }
        helper.close()
        dbFile.delete()
    }

    @Test
    fun `CockpitPreferences persists setupWizardCompleted and strictFolderOwnership`() = runTest {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val prefs = CockpitPreferences(context)
        val initial = prefs.settingsFlow.first()
        assertFalse(initial.setupWizardCompleted)
        assertTrue(initial.strictFolderOwnership)

        prefs.setSetupWizardCompleted(true)
        prefs.setStrictFolderOwnership(false)

        val updated = prefs.settingsFlow.first()
        assertTrue(updated.setupWizardCompleted)
        assertFalse(updated.strictFolderOwnership)
    }

    @Test
    fun `CockpitPreferences persists drivingModeEnabled and theme resolves high contrast tokens`() = runTest {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val prefs = CockpitPreferences(context)
        assertFalse(prefs.settingsFlow.first().drivingModeEnabled)

        prefs.setDrivingModeEnabled(true)
        assertTrue(prefs.settingsFlow.first().drivingModeEnabled)

        prefs.setDrivingModeEnabled(false)
        assertFalse(prefs.settingsFlow.first().drivingModeEnabled)

        val seedPalette = AdaptivePaletteColors.fromSeed(Color(0xFFFF6B4A))
        val standardTokens = resolveCockpitTargetTokens(
            adaptiveColors = seedPalette,
            nightDimmerEnabled = false,
            drivingModeEnabled = false
        )
        assertFalse(standardTokens.drivingModeActive)

        val drivingDayTokens = resolveCockpitTargetTokens(
            adaptiveColors = seedPalette,
            nightDimmerEnabled = false,
            drivingModeEnabled = true
        )
        assertTrue(drivingDayTokens.drivingModeActive)
        assertEquals(Color(0xFF000000), drivingDayTokens.deepBackdrop)
        assertEquals(Color(0xFFFFFFFF), drivingDayTokens.textPrimary)
        assertTrue(drivingDayTokens.glassSurface.alpha >= 0.95f)
        assertTrue(drivingDayTokens.glassBorder.alpha >= 0.70f)

        val drivingNightTokens = resolveCockpitTargetTokens(
            adaptiveColors = seedPalette,
            nightDimmerEnabled = true,
            drivingModeEnabled = true
        )
        assertTrue(drivingNightTokens.drivingModeActive)
        assertTrue(drivingNightTokens.nightDimmerActive)
        assertEquals(Color(0xFF000000), drivingNightTokens.deepBackdrop)
        assertEquals(Color(0xFFFFFFFF), drivingNightTokens.textPrimary)
        assertTrue(drivingNightTokens.glassBorder.alpha >= 0.50f)
    }

    @Test
    fun `CockpitPreferences allowFullDeviceLibraryScan defaults false and persists opt-in`() = runTest {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val prefs = CockpitPreferences(context)
        assertFalse(prefs.settingsFlow.first().allowFullDeviceLibraryScan)

        prefs.setAllowFullDeviceLibraryScan(true)
        assertTrue(prefs.settingsFlow.first().allowFullDeviceLibraryScan)

        prefs.setAllowFullDeviceLibraryScan(false)
        assertFalse(prefs.settingsFlow.first().allowFullDeviceLibraryScan)
    }

    @Test
    fun `DashBeatDatabase MIGRATION_6_7 supports multi-user folder ownership while deduplicating pairs`() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val dbFile = context.getDatabasePath("test_mig_6_7.db")
        if (dbFile.exists()) dbFile.delete()

        val config = SupportSQLiteOpenHelper.Configuration.builder(context)
            .name(dbFile.name)
            .callback(object : SupportSQLiteOpenHelper.Callback(6) {
                override fun onCreate(db: SupportSQLiteDatabase) {
                    db.execSQL(
                        """
                        CREATE TABLE IF NOT EXISTS `driver_profiles` (
                            `id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                            `name` TEXT NOT NULL,
                            `tagline` TEXT NOT NULL,
                            `iconKey` TEXT NOT NULL,
                            `accentColorArgb` INTEGER NOT NULL,
                            `boundFolderHint` TEXT NOT NULL,
                            `defaultPlaylistId` INTEGER,
                            `autoPlayOnSelect` INTEGER NOT NULL,
                            `seatPosition` TEXT NOT NULL,
                            `isDefaultProfile` INTEGER NOT NULL,
                            `createdAt` INTEGER NOT NULL
                        )
                        """.trimIndent()
                    )
                    db.execSQL(
                        "INSERT INTO driver_profiles (id, name, tagline, iconKey, accentColorArgb, boundFolderHint, defaultPlaylistId, autoPlayOnSelect, seatPosition, isDefaultProfile, createdAt) " +
                            "VALUES (1, 'JulianD', 'Back Seat', 'bolt', 4294929226, 'JulianD', NULL, 1, 'REAR_LEFT', 1, 1000)"
                    )
                    db.execSQL(
                        "INSERT INTO driver_profiles (id, name, tagline, iconKey, accentColorArgb, boundFolderHint, defaultPlaylistId, autoPlayOnSelect, seatPosition, isDefaultProfile, createdAt) " +
                            "VALUES (2, 'Ivan', 'Back Seat', 'star', 4282682111, 'Ivan', NULL, 1, 'REAR_RIGHT', 1, 1000)"
                    )
                    db.execSQL(
                        """
                        CREATE TABLE IF NOT EXISTS `profile_folder_ownership` (
                            `id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                            `profileId` INTEGER NOT NULL,
                            `folderKey` TEXT NOT NULL,
                            `displayName` TEXT NOT NULL,
                            `relativePathPrefix` TEXT NOT NULL DEFAULT '',
                            `treeUri` TEXT,
                            `isExclusive` INTEGER NOT NULL DEFAULT 1,
                            `createdAt` INTEGER NOT NULL DEFAULT 0,
                            FOREIGN KEY(`profileId`) REFERENCES `driver_profiles`(`id`) ON UPDATE NO ACTION ON DELETE CASCADE
                        )
                        """.trimIndent()
                    )
                    db.execSQL("CREATE INDEX IF NOT EXISTS `index_profile_folder_ownership_profileId` ON `profile_folder_ownership` (`profileId`)")
                    db.execSQL("CREATE UNIQUE INDEX IF NOT EXISTS `index_profile_folder_ownership_folderKey` ON `profile_folder_ownership` (`folderKey`)")
                    db.execSQL(
                        "INSERT INTO profile_folder_ownership (profileId, folderKey, displayName, relativePathPrefix, treeUri, isExclusive, createdAt) " +
                            "VALUES (1, 'backseat_mix', 'BackseatMix', 'BackseatMix', NULL, 1, 2000)"
                    )
                }

                override fun onUpgrade(db: SupportSQLiteDatabase, oldVersion: Int, newVersion: Int) {}
            })
            .build()

        val helper = FrameworkSQLiteOpenHelperFactory().create(config)
        val rawDb = helper.writableDatabase
        DashBeatDatabase.MIGRATION_6_7.migrate(rawDb)

        // Multiple profiles can now own the same folderKey
        rawDb.execSQL(
            "INSERT INTO profile_folder_ownership (profileId, folderKey, displayName, relativePathPrefix, treeUri, isExclusive, createdAt) " +
                "VALUES (2, 'backseat_mix', 'BackseatMix', 'BackseatMix', NULL, 1, 3000)"
        )
        // Duplicate (profileId, folderKey) is ignored under composite unique index
        rawDb.execSQL(
            "INSERT OR IGNORE INTO profile_folder_ownership (profileId, folderKey, displayName, relativePathPrefix, treeUri, isExclusive, createdAt) " +
                "VALUES (1, 'backseat_mix', 'BackseatMix', 'BackseatMix', NULL, 1, 4000)"
        )

        rawDb.query("SELECT profileId FROM profile_folder_ownership WHERE folderKey = 'backseat_mix' ORDER BY profileId ASC").use { c ->
            val owners = mutableListOf<Long>()
            while (c.moveToNext()) {
                owners.add(c.getLong(0))
            }
            assertEquals(listOf(1L, 2L), owners)
        }
        helper.close()
        dbFile.delete()
    }

    @Test
    fun `multi-user exclusive folder binding scopes tracks to bound users and hides from others`() = runTest {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val db = Room.inMemoryDatabaseBuilder(context, DashBeatDatabase::class.java)
            .allowMainThreadQueries()
            .build()
        val repo = DashBeatRepository(db.dashBeatDao(), CockpitPreferences(context), ProfilePlaybackStateStore(context))
        repo.ensureDefaultProfiles()

        val profiles = repo.profilesWithPlaylists.first()
        val momDadId = profiles.first { it.profile.name == "Mom & Dad" }.profile.id
        val julianId = profiles.first { it.profile.name == "JulianD" }.profile.id
        val ivanId = profiles.first { it.profile.name == "Ivan" }.profile.id

        val saved = repo.upsertScannedTracks(
            listOf(
                TrackEntity(
                    uri = "file:///usb/KidsCrate/Track1.mp3",
                    relativePath = "KidsCrate/Track1.mp3",
                    isUsbRelative = true,
                    title = "Track 1",
                    artist = "Synth",
                    album = "",
                    folderName = "KidsCrate",
                    durationMs = 150_000L
                ),
                TrackEntity(
                    uri = "file:///usb/ParentBoleros/Track2.mp3",
                    relativePath = "ParentBoleros/Track2.mp3",
                    isUsbRelative = true,
                    title = "Track 2",
                    artist = "Bolero",
                    album = "",
                    folderName = "ParentBoleros",
                    durationMs = 160_000L
                )
            )
        )
        val kidsTrack = saved[0]
        val parentTrack = saved[1]

        // Bind KidsCrate strictly to JulianD + Ivan only
        repo.setFolderOwners(
            folderKey = "kidscrate",
            displayName = "KidsCrate",
            relativePathPrefix = "KidsCrate",
            profileIds = setOf(julianId, ivanId)
        )
        // Bind ParentBoleros strictly to Mom & Dad
        repo.setFolderOwners(
            folderKey = "parentboleros",
            displayName = "ParentBoleros",
            relativePathPrefix = "ParentBoleros",
            profileIds = setOf(momDadId)
        )

        val julianScoped = repo.getScopedTracksForProfile(julianId).map { it.id }.toSet()
        val ivanScoped = repo.getScopedTracksForProfile(ivanId).map { it.id }.toSet()
        val momScoped = repo.getScopedTracksForProfile(momDadId).map { it.id }.toSet()

        assertEquals(setOf(kidsTrack.id), julianScoped)
        assertEquals(setOf(kidsTrack.id), ivanScoped)
        assertEquals(setOf(parentTrack.id), momScoped)

        // Toggle JulianD off from KidsCrate -> now only Ivan owns KidsCrate
        repo.toggleFolderOwner(
            folderKey = "kidscrate",
            displayName = "KidsCrate",
            relativePathPrefix = "KidsCrate",
            treeUri = null,
            profileId = julianId
        )
        assertTrue(repo.getScopedTracksForProfile(julianId).isEmpty())
        assertEquals(setOf(kidsTrack.id), repo.getScopedTracksForProfile(ivanId).map { it.id }.toSet())
        assertEquals(setOf(parentTrack.id), repo.getScopedTracksForProfile(momDadId).map { it.id }.toSet())

        db.close()
    }

    @Test
    fun `EmbeddedLyricsExtractor parses ID3v2 USLT, LRC, SYLT, FLAC, MP4 and returns null when absent`() {
        // 1) ID3v2.3 USLT plain unsynced lyrics
        val usltBody = ByteArrayOutputStream().apply {
            write(3) // UTF-8 encoding
            write("eng".toByteArray(StandardCharsets.ISO_8859_1))
            write(0) // empty content descriptor + null
            write("Night highway lights\nCruising past the bay".toByteArray(StandardCharsets.UTF_8))
        }.toByteArray()
        val mp3Plain = buildSyntheticId3v23(frameId = "USLT", frameBody = usltBody)
        val plainResult = EmbeddedLyricsExtractor.extractFromStream(ByteArrayInputStream(mp3Plain))
        assertNotNull(plainResult)
        assertFalse(plainResult!!.isSynced)
        assertEquals(listOf("Night highway lights", "Cruising past the bay"), plainResult.lines.map { it.text })

        // 2) ID3v2.3 USLT with LRC timestamps
        val lrcBody = ByteArrayOutputStream().apply {
            write(3) // UTF-8
            write("eng".toByteArray(StandardCharsets.ISO_8859_1))
            write(0)
            write("[00:12.50]Engine humming low\n[00:18.00]Neon horizon".toByteArray(StandardCharsets.UTF_8))
        }.toByteArray()
        val mp3Lrc = buildSyntheticId3v23(frameId = "USLT", frameBody = lrcBody)
        val lrcResult = EmbeddedLyricsExtractor.extractFromStream(ByteArrayInputStream(mp3Lrc))
        assertNotNull(lrcResult)
        assertTrue(lrcResult!!.isSynced)
        assertEquals(12_500L, lrcResult.lines[0].timestampMs)
        assertEquals("Engine humming low", lrcResult.lines[0].text)
        assertEquals(18_000L, lrcResult.lines[1].timestampMs)

        // 3) ID3v2.3 SYLT millisecond-synced frame
        val syltBody = ByteArrayOutputStream().apply {
            write(3) // UTF-8
            write("eng".toByteArray(StandardCharsets.ISO_8859_1))
            write(2) // timestamp format = milliseconds
            write(1) // content type = lyrics
            write(0) // descriptor null
            write("First beat".toByteArray(StandardCharsets.UTF_8))
            write(0)
            write(byteArrayOf(0x00, 0x00, 0x0F, 0xA0.toByte())) // 4000 ms
            write("Chorus drop".toByteArray(StandardCharsets.UTF_8))
            write(0)
            write(byteArrayOf(0x00, 0x00, 0x27, 0x10)) // 10000 ms
        }.toByteArray()
        val mp3Sylt = buildSyntheticId3v23(frameId = "SYLT", frameBody = syltBody)
        val syltResult = EmbeddedLyricsExtractor.extractFromStream(ByteArrayInputStream(mp3Sylt))
        assertNotNull(syltResult)
        assertTrue(syltResult!!.isSynced)
        assertEquals(4_000L, syltResult.lines[0].timestampMs)
        assertEquals("First beat", syltResult.lines[0].text)
        assertEquals(10_000L, syltResult.lines[1].timestampMs)

        // 4) FLAC Vorbis comment block with LYRICS tag
        val vorbisPayload = ByteArrayOutputStream().apply {
            fun writeIntLE(v: Int) {
                write(v and 0xFF)
                write((v ushr 8) and 0xFF)
                write((v ushr 16) and 0xFF)
                write((v ushr 24) and 0xFF)
            }
            val vendor = "DashBeatTest".toByteArray(StandardCharsets.UTF_8)
            writeIntLE(vendor.size)
            write(vendor)
            writeIntLE(1)
            val comment = "LYRICS=[00:05.00]Flac midnight drive".toByteArray(StandardCharsets.UTF_8)
            writeIntLE(comment.size)
            write(comment)
        }.toByteArray()
        val flacBytes = ByteArrayOutputStream().apply {
            write("fLaC".toByteArray(StandardCharsets.ISO_8859_1))
            val len = vorbisPayload.size
            write(0x80 or 4) // last block + VORBIS_COMMENT (4)
            write((len ushr 16) and 0xFF)
            write((len ushr 8) and 0xFF)
            write(len and 0xFF)
            write(vorbisPayload)
        }.toByteArray()
        val flacResult = EmbeddedLyricsExtractor.extractFromStream(ByteArrayInputStream(flacBytes))
        assertNotNull(flacResult)
        assertTrue(flacResult!!.isSynced)
        assertEquals(5_000L, flacResult.lines[0].timestampMs)
        assertEquals("Flac midnight drive", flacResult.lines[0].text)

        // 5) MP4/M4A moov -> udta -> meta -> ilst -> ©lyr -> data atom
        fun mp4Box(typeBytes: ByteArray, payload: ByteArray): ByteArray {
            val total = 8 + payload.size
            return ByteArrayOutputStream().apply {
                write((total ushr 24) and 0xFF)
                write((total ushr 16) and 0xFF)
                write((total ushr 8) and 0xFF)
                write(total and 0xFF)
                write(typeBytes)
                write(payload)
            }.toByteArray()
        }
        val ftyp = mp4Box("ftyp".toByteArray(StandardCharsets.ISO_8859_1), "M4A ".toByteArray(StandardCharsets.ISO_8859_1))
        val dataPayload = ByteArrayOutputStream().apply {
            write(byteArrayOf(0, 0, 0, 1)) // UTF-8 data type
            write(byteArrayOf(0, 0, 0, 0)) // locale
            write("Stereo cabin echo".toByteArray(StandardCharsets.UTF_8))
        }.toByteArray()
        val dataBox = mp4Box("data".toByteArray(StandardCharsets.ISO_8859_1), dataPayload)
        val lyrBox = mp4Box(byteArrayOf(0xA9.toByte(), 'l'.code.toByte(), 'y'.code.toByte(), 'r'.code.toByte()), dataBox)
        val ilstBox = mp4Box("ilst".toByteArray(StandardCharsets.ISO_8859_1), lyrBox)
        val metaPayload = byteArrayOf(0, 0, 0, 0) + ilstBox
        val metaBox = mp4Box("meta".toByteArray(StandardCharsets.ISO_8859_1), metaPayload)
        val udtaBox = mp4Box("udta".toByteArray(StandardCharsets.ISO_8859_1), metaBox)
        val moovBox = mp4Box("moov".toByteArray(StandardCharsets.ISO_8859_1), udtaBox)
        val mp4Result = EmbeddedLyricsExtractor.extractFromStream(ByteArrayInputStream(ftyp + moovBox))
        assertNotNull(mp4Result)
        assertFalse(mp4Result!!.isSynced)
        assertEquals("Stereo cabin echo", mp4Result.lines.single().text)

        // 6) Untagged MP3 without lyrics returns null
        val tit2Body = byteArrayOf(3) + "No Lyrics Track".toByteArray(StandardCharsets.UTF_8)
        val untaggedMp3 = buildSyntheticId3v23(frameId = "TIT2", frameBody = tit2Body)
        assertNull(EmbeddedLyricsExtractor.extractFromStream(ByteArrayInputStream(untaggedMp3)))
    }

    private fun buildSyntheticId3v23(frameId: String, frameBody: ByteArray): ByteArray {
        val frameSize = frameBody.size
        val frameHeader = ByteArrayOutputStream().apply {
            write(frameId.toByteArray(StandardCharsets.ISO_8859_1))
            write((frameSize ushr 24) and 0xFF)
            write((frameSize ushr 16) and 0xFF)
            write((frameSize ushr 8) and 0xFF)
            write(frameSize and 0xFF)
            write(0)
            write(0)
        }.toByteArray()
        val tagPayload = frameHeader + frameBody
        val tagLen = tagPayload.size
        val synchsafe = byteArrayOf(
            ((tagLen ushr 21) and 0x7F).toByte(),
            ((tagLen ushr 14) and 0x7F).toByte(),
            ((tagLen ushr 7) and 0x7F).toByte(),
            (tagLen and 0x7F).toByte()
        )
        return "ID3".toByteArray(StandardCharsets.ISO_8859_1) +
            byteArrayOf(3, 0, 0) +
            synchsafe +
            tagPayload +
            ByteArray(32)
    }

    @Test
    fun `DashBeatDatabase MIGRATION_7_8 adds replayGainDb and all five taste tables cleanly`() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val dbFile = context.getDatabasePath("test_mig_7_8.db")
        if (dbFile.exists()) dbFile.delete()

        val config = SupportSQLiteOpenHelper.Configuration.builder(context)
            .name(dbFile.name)
            .callback(object : SupportSQLiteOpenHelper.Callback(7) {
                override fun onCreate(db: SupportSQLiteDatabase) {
                    db.execSQL(
                        """
                        CREATE TABLE IF NOT EXISTS `driver_profiles` (
                            `id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                            `name` TEXT NOT NULL,
                            `tagline` TEXT NOT NULL,
                            `iconKey` TEXT NOT NULL,
                            `accentColorArgb` INTEGER NOT NULL,
                            `boundFolderHint` TEXT NOT NULL,
                            `defaultPlaylistId` INTEGER,
                            `autoPlayOnSelect` INTEGER NOT NULL,
                            `seatPosition` TEXT NOT NULL,
                            `isDefaultProfile` INTEGER NOT NULL,
                            `createdAt` INTEGER NOT NULL
                        )
                        """.trimIndent()
                    )
                    db.execSQL(
                        """
                        CREATE TABLE IF NOT EXISTS `tracks` (
                            `id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                            `uri` TEXT NOT NULL,
                            `relativePath` TEXT NOT NULL,
                            `isUsbRelative` INTEGER NOT NULL,
                            `title` TEXT NOT NULL,
                            `artist` TEXT NOT NULL,
                            `album` TEXT NOT NULL,
                            `genre` TEXT,
                            `releaseYear` INTEGER,
                            `bpm` INTEGER,
                            `durationMs` INTEGER NOT NULL,
                            `trackNumber` INTEGER NOT NULL,
                            `mimeType` TEXT NOT NULL,
                            `bitrateKbps` INTEGER NOT NULL,
                            `sampleRateHz` INTEGER NOT NULL,
                            `folderName` TEXT NOT NULL,
                            `sourceLabel` TEXT NOT NULL,
                            `albumArtUri` TEXT,
                            `dateAdded` INTEGER NOT NULL
                        )
                        """.trimIndent()
                    )
                    db.execSQL(
                        "INSERT INTO driver_profiles (id, name, tagline, iconKey, accentColorArgb, boundFolderHint, defaultPlaylistId, autoPlayOnSelect, seatPosition, isDefaultProfile, createdAt) " +
                            "VALUES (1, 'Mom & Dad', 'Cabin', 'person', 4294929226, '', NULL, 1, 'FRONT_CABIN', 1, 1000)"
                    )
                    db.execSQL(
                        "INSERT INTO tracks (id, uri, relativePath, isUsbRelative, title, artist, album, genre, releaseYear, bpm, durationMs, trackNumber, mimeType, bitrateKbps, sampleRateHz, folderName, sourceLabel, albumArtUri, dateAdded) " +
                            "VALUES (10, 'file:///usb/A.flac', 'A.flac', 1, 'Midnight', 'Synth Lab', 'Road', 'Synthwave', 2022, 110, 180000, 1, 'audio/flac', 980, 44100, 'Road', 'USB', NULL, 2000)"
                    )
                }

                override fun onUpgrade(db: SupportSQLiteDatabase, oldVersion: Int, newVersion: Int) {}
            })
            .build()

        val helper = FrameworkSQLiteOpenHelperFactory().create(config)
        val rawDb = helper.writableDatabase
        DashBeatDatabase.MIGRATION_7_8.migrate(rawDb)

        rawDb.execSQL("UPDATE tracks SET replayGainDb = -4.5 WHERE id = 10")
        rawDb.execSQL("INSERT INTO profile_track_ratings (profileId, trackId, rating, updatedAt) VALUES (1, 10, 1, 5000)")
        rawDb.execSQL("INSERT INTO profile_artist_prefs (profileId, scopeType, normalizedKey, displayName, sentiment, updatedAt) VALUES (1, 'ARTIST', 'synth lab', 'Synth Lab', 1, 5000)")
        rawDb.execSQL("INSERT INTO profile_blocklist (profileId, targetType, normalizedKey, displayLabel, createdAt) VALUES (1, 'TRACK', 'a.flac', 'Midnight', 5000)")
        rawDb.execSQL("INSERT INTO training_sessions (profileId, orderedTrackIdsCsv, currentIndex, reviewedTrackIdsCsv, likedCount, dislikedCount, skippedCount, previewSeconds, isActive, isCompleted, updatedAt) VALUES (1, '10', 0, '', 0, 0, 0, 30, 1, 0, 5000)")
        rawDb.execSQL("INSERT INTO track_lyric_offsets (trackKey, offsetMs, updatedAt) VALUES ('a.flac', 500, 5000)")

        rawDb.query("SELECT replayGainDb FROM tracks WHERE id = 10").use { c ->
            assertTrue(c.moveToFirst())
            assertEquals(-4.5f, c.getFloat(0), 0.01f)
        }
        rawDb.query("SELECT offsetMs FROM track_lyric_offsets WHERE trackKey = 'a.flac'").use { c ->
            assertTrue(c.moveToFirst())
            assertEquals(500L, c.getLong(0))
        }
        helper.close()
        dbFile.delete()
    }

    @Test
    fun `Id3AcousticExtractor parses ReplayGain TXXX and PlayerVolumeController preserves nonDuckedVolume`() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        assertEquals(-6.5f, Id3AcousticExtractor.parseReplayGainDb("-6.50 dB")!!, 0.01f)
        assertEquals(2.25f, Id3AcousticExtractor.parseReplayGainDb("+2,25 dB")!!, 0.01f)

        val txxxBody = ByteArrayOutputStream().apply {
            write(3) // UTF-8
            write("REPLAYGAIN_TRACK_GAIN".toByteArray(StandardCharsets.UTF_8))
            write(0)
            write("-6.0 dB".toByteArray(StandardCharsets.UTF_8))
        }.toByteArray()
        val mp3WithRg = buildSyntheticId3v23(frameId = "TXXX", frameBody = txxxBody)
        val parsed = Id3AcousticExtractor.parseId3v2Tags(ByteArrayInputStream(mp3WithRg))
        assertEquals(-6.0f, parsed.replayGainDb!!, 0.01f)

        val controller = PlayerVolumeController(ProfilePlaybackStateStore(context), smoothStepDelayMs = 1L)
        controller.setVolume(0.8f)
        assertEquals(0.8f, controller.nonDuckedVolume, 0.01f)

        val rgVol = controller.setReplayGainState(enabled = true, gainDb = -6.0f)
        // -6 dB ~= 0.5012x => 0.8 * 0.5012 ~= 0.401
        assertEquals(0.401f, rgVol, 0.02f)
        assertEquals(0.8f, controller.nonDuckedVolume, 0.01f)

        val fadeVol = controller.setCrossfadeMultiplier(0.5f)
        assertEquals(0.2005f, fadeVol, 0.02f)
        assertEquals(0.8f, controller.nonDuckedVolume, 0.01f)

        controller.setReplayGainState(enabled = false, gainDb = -6.0f)
        controller.setCrossfadeMultiplier(1.0f)
        assertEquals(0.8f, controller.currentPlaybackVolume(), 0.01f)
    }

    @Test
    fun `EmbeddedLyricsExtractor resolves sibling LRC sidecar and persists track lyric offset`() = runTest {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val tempDir = File(context.cacheDir, "lrc_sidecar_test_${System.nanoTime()}").apply { mkdirs() }
        val mp3File = File(tempDir, "Highway_Night.mp3").apply {
            writeBytes(buildSyntheticId3v23(frameId = "TIT2", frameBody = byteArrayOf(3) + "Highway Night".toByteArray()))
        }
        val lrcFile = File(tempDir, "Highway_Night.lrc").apply {
            writeText("[00:08.50]Open road ahead\n[00:14.00]City lights fade out")
        }

        try {
            val extracted = EmbeddedLyricsExtractor.extractWithSidecar(
                context = context,
                uri = android.net.Uri.fromFile(mp3File),
                relativePath = "Road/Highway_Night.mp3"
            )
            assertNotNull(extracted)
            assertTrue(extracted!!.isSynced)
            assertTrue(extracted.sourceFormat.contains("Sidecar", ignoreCase = true))
            assertEquals(8_500L, extracted.lines[0].timestampMs)
            assertEquals("Open road ahead", extracted.lines[0].text)

            val db = Room.inMemoryDatabaseBuilder(context, DashBeatDatabase::class.java)
                .allowMainThreadQueries()
                .build()
            val repo = DashBeatRepository(db.dashBeatDao(), CockpitPreferences(context), ProfilePlaybackStateStore(context))
            val key = PlaceholderTagGuard.lyricOffsetKey(
                TrackEntity(
                    uri = android.net.Uri.fromFile(mp3File).toString(),
                    relativePath = "Road/Highway_Night.mp3",
                    title = "Highway Night",
                    artist = "Synth Lab",
                    album = "Drive",
                    durationMs = 200_000L
                )
            )
            assertEquals(0L, repo.getTrackLyricOffsetMs(key))
            assertEquals(500L, repo.setTrackLyricOffsetMs(key, 500L))
            assertEquals(15_000L, repo.setTrackLyricOffsetMs(key, 25_000L)) // clamped
            assertEquals(15_000L, repo.getTrackLyricOffsetMs(key))
            db.close()
        } finally {
            lrcFile.delete()
            mp3File.delete()
            tempDir.delete()
        }
    }

    @Test
    fun `SmartShuffleEngine evaluates Likes, Artist Subscribe-Dislike, Blocklist, Pivot Penalty, and PlaceholderGuard`() {
        assertFalse(PlaceholderTagGuard.isMeaningfulArtist("Unknown Artist"))
        assertFalse(PlaceholderTagGuard.isMeaningfulArtist("Various Artists"))
        assertFalse(PlaceholderTagGuard.isMeaningfulArtist("Track"))
        assertFalse(PlaceholderTagGuard.isMeaningfulAlbum("Unknown Album"))
        assertTrue(PlaceholderTagGuard.isMeaningfulArtist("Daft Punk"))

        val likedRow = TrackCandidateRow(
            track = TrackEntity(
                id = 1L,
                uri = "file:///usb/Mix/Liked.mp3",
                relativePath = "Mix/Liked.mp3",
                title = "Starlight",
                artist = "Muse",
                album = "Black Holes",
                genre = "Rock",
                durationMs = 220_000L,
                folderName = "Mix"
            ),
            telemetry = null
        )
        val subscribedArtistRow = TrackCandidateRow(
            track = TrackEntity(
                id = 2L,
                uri = "file:///usb/Mix/Sub.mp3",
                relativePath = "Mix/Sub.mp3",
                title = "Voyager",
                artist = "Daft Punk",
                album = "Discovery",
                genre = "Electronic",
                durationMs = 210_000L,
                folderName = "Mix"
            ),
            telemetry = null
        )
        val dislikedArtistRow = TrackCandidateRow(
            track = TrackEntity(
                id = 3L,
                uri = "file:///usb/Mix/DislikedArtist.mp3",
                relativePath = "Mix/DislikedArtist.mp3",
                title = "Slow Tune",
                artist = "Skip Band",
                album = "Filler",
                genre = "Rock",
                durationMs = 195_000L,
                folderName = "Mix"
            ),
            telemetry = null
        )
        val blockedRow = TrackCandidateRow(
            track = TrackEntity(
                id = 4L,
                uri = "file:///usb/Mix/Blocked.mp3",
                relativePath = "Mix/Blocked.mp3",
                title = "Banned Track",
                artist = "Muse",
                album = "Black Holes",
                genre = "Rock",
                durationMs = 180_000L,
                folderName = "Mix"
            ),
            telemetry = null
        )

        val ctx = SmartShuffleContext(
            preset = ColeShufflePreset.AUTO_DRIVE,
            likedTrackIds = setOf(1L),
            subscribedArtists = setOf("daft punk"),
            dislikedArtists = setOf("skip band"),
            blockedTrackIds = setOf(4L),
            sessionPenalizedPockets = setOf("genre:rock")
        )

        val likedScore = SmartShuffleEngine.scoreCandidate(likedRow, ctx)
        val subScore = SmartShuffleEngine.scoreCandidate(subscribedArtistRow, ctx)
        val dislikedArtistScore = SmartShuffleEngine.scoreCandidate(dislikedArtistRow, ctx)
        val blockedScore = SmartShuffleEngine.scoreCandidate(blockedRow, ctx)

        assertEquals(0.0, blockedScore, 0.001)
        assertTrue(subScore > dislikedArtistScore)
        assertTrue(likedScore > dislikedArtistScore)

        // With genre:rock penalized by skip-streak pivot, electronic subscribed artist outscores rock track
        assertTrue(subScore > likedScore)

        val batch = SmartShuffleEngine.selectWeightedBatch(
            candidates = listOf(likedRow, subscribedArtistRow, dislikedArtistRow, blockedRow),
            context = ctx,
            batchSize = 10,
            random = Random(42)
        )
        assertFalse(batch.selectedTracks.any { it.id == 4L })
        assertEquals(3, batch.selectedTracks.size)
    }

    @Test
    fun `DashBeatRepository training mode persists cursor across sessions and JSON export-import restores brain`() = runTest {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val db = Room.inMemoryDatabaseBuilder(context, DashBeatDatabase::class.java)
            .allowMainThreadQueries()
            .build()
        val repo = DashBeatRepository(db.dashBeatDao(), CockpitPreferences(context), ProfilePlaybackStateStore(context))
        repo.ensureDefaultProfiles()
        val profiles = repo.profilesWithPlaylists.first()
        val julianId = profiles.first { it.profile.name == "JulianD" }.profile.id
        val ivanId = profiles.first { it.profile.name == "Ivan" }.profile.id

        val saved = repo.upsertScannedTracks(
            listOf(
                TrackEntity(
                    uri = "file:///usb/JulianD/01.mp3",
                    relativePath = "JulianD/01.mp3",
                    title = "First Song",
                    artist = "The Midnight",
                    album = "Endless Summer",
                    genre = "Synthwave",
                    bpm = 102,
                    durationMs = 200_000L,
                    trackNumber = 1,
                    folderName = "JulianD",
                    dateAdded = 3_000L
                ),
                TrackEntity(
                    uri = "file:///usb/JulianD/02.mp3",
                    relativePath = "JulianD/02.mp3",
                    title = "Second Song",
                    artist = "Unknown Artist",
                    album = "Unknown Album",
                    genre = "Lo-Fi",
                    bpm = 84,
                    durationMs = 190_000L,
                    trackNumber = 2,
                    folderName = "JulianD",
                    dateAdded = 2_000L
                ),
                TrackEntity(
                    uri = "file:///usb/JulianD/03.mp3",
                    relativePath = "JulianD/03.mp3",
                    title = "Third Song",
                    artist = "Gunship",
                    album = "Unicorn",
                    genre = "Synthwave",
                    bpm = 115,
                    durationMs = 240_000L,
                    trackNumber = 3,
                    folderName = "JulianD",
                    dateAdded = 1_000L
                )
            )
        )

        // Placeholder protection rejects "Unknown Artist", allows real artist & folder boost
        assertFalse(repo.setArtistOrFolderPreference(julianId, ArtistPreferenceScope.ARTIST, "Unknown Artist", 1))
        assertTrue(repo.setArtistOrFolderPreference(julianId, ArtistPreferenceScope.ARTIST, "The Midnight", 1))
        assertTrue(repo.setArtistOrFolderPreference(julianId, ArtistPreferenceScope.FOLDER, "JulianD", 1))

        // Like track 1
        assertEquals(TrackLikeState.LIKED, repo.toggleTrackLike(julianId, saved[0].id))

        // Block track 3 without deleting it
        assertTrue(repo.addBlockRuleForTrack(julianId, saved[2], BlockTargetType.TRACK))
        val unblocked = repo.getUnblockedScopedTracksForProfile(julianId)
        assertEquals(2, unblocked.size)
        assertFalse(unblocked.any { it.id == saved[2].id })

        // Start training over all 2 unblocked tracks, review first track, then close/re-open session without reset
        val started = repo.startOrResumeTrainingSession(julianId, unblocked, previewSeconds = 30)
        assertEquals(0, started.currentIndex)
        assertEquals(2, started.totalTracks)

        val afterFirst = repo.recordTrainingReview(julianId, started.orderedTrackIds[0], "LIKE")!!
        assertEquals(1, afterFirst.currentIndex)
        assertEquals(1, afterFirst.likedCount)
        assertFalse(afterFirst.isCompleted)

        // Simulate coming back from the mall: resuming keeps currentIndex = 1 and likedCount = 1
        val resumed = repo.startOrResumeTrainingSession(julianId, unblocked, previewSeconds = 30)
        assertEquals(1, resumed.currentIndex)
        assertEquals(1, resumed.likedCount)
        assertEquals(setOf(started.orderedTrackIds[0]), resumed.reviewedTrackIds)

        // Wrapped & Smart Auto-Playlists
        repo.recordTrackCompleted(saved[0].id, hourOfDay = 23, speedKmh = 65f)
        val allTel = db.dashBeatDao().getAllTelemetrySnapshot()
        val autoMixes = repo.buildSmartAutoPlaylists(unblocked, allTel)
        assertTrue(autoMixes.any { it.kind == SmartAutoPlaylistKind.RECENTLY_ADDED })
        assertTrue(autoMixes.any { it.kind == SmartAutoPlaylistKind.LATE_NIGHT_CHILL })
        val wrapped = repo.buildWrappedStats(julianId, "JulianD", unblocked)
        assertEquals(1, wrapped.likedTracksCount)
        assertEquals(1, wrapped.subscribedArtistsCount)
        assertEquals(1, wrapped.blockedRulesCount)

        // Export JSON from JulianD and import into Ivan
        val exportedJson = repo.exportColeShuffleBrainJson(julianId)
        val applied = repo.importColeShuffleBrainJson(ivanId, exportedJson)
        assertTrue(applied >= 3)
        assertEquals(1, repo.getProfileTrackRatingsSnapshot(ivanId).count { it.rating == 1 })
        assertTrue(repo.getProfileArtistPreferencesSnapshot(ivanId).any { it.displayName == "The Midnight" })
        assertEquals(1, repo.getProfileBlocklistSnapshot(ivanId).size)

        db.close()
    }

    @Test
    fun `LibraryCleanupScanner is strictly read-only until confirmation and ranks FLAC above MP3 duplicates`() = runTest {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val dir = File(context.cacheDir, "cleanup_test_${System.nanoTime()}").apply { mkdirs() }
        val flacFile = File(dir, "01_Track.flac").apply { writeBytes(ByteArray(1024) { 1 }) }
        val mp3DupFile = File(dir, "01_Track (1).mp3").apply { writeBytes(ByteArray(512) { 2 }) }
        val zeroByteFile = File(dir, "broken.mp3").apply { writeBytes(ByteArray(0)) }

        try {
            val db = Room.inMemoryDatabaseBuilder(context, DashBeatDatabase::class.java)
                .allowMainThreadQueries()
                .build()
            val repo = DashBeatRepository(db.dashBeatDao(), CockpitPreferences(context), ProfilePlaybackStateStore(context))
            val tracks = repo.upsertScannedTracks(
                listOf(
                    TrackEntity(
                        uri = android.net.Uri.fromFile(flacFile).toString(),
                        relativePath = "Music/01_Track.flac",
                        title = "Sunset Cruise",
                        artist = "FM-84",
                        album = "Atlas",
                        durationMs = 200_000L,
                        mimeType = "audio/flac",
                        bitrateKbps = 950,
                        sampleRateHz = 44_100
                    ),
                    TrackEntity(
                        uri = android.net.Uri.fromFile(mp3DupFile).toString(),
                        relativePath = "Music/01_Track (1).mp3",
                        title = "Sunset Cruise (1)",
                        artist = "FM-84",
                        album = "Atlas",
                        durationMs = 200_500L,
                        mimeType = "audio/mpeg",
                        bitrateKbps = 128,
                        sampleRateHz = 44_100
                    ),
                    TrackEntity(
                        uri = android.net.Uri.fromFile(zeroByteFile).toString(),
                        relativePath = "Music/broken.mp3",
                        title = "Corrupt Audio",
                        artist = "Unknown Artist",
                        album = "Unknown Album",
                        durationMs = 150_000L,
                        mimeType = "audio/mpeg",
                        bitrateKbps = 128,
                        sampleRateHz = 44_100
                    )
                )
            )

            val scan = LibraryCleanupScanner.scanTracksReadOnly(context, tracks)
            assertEquals(3, scan.scannedTrackCount)
            assertEquals(1, scan.corruptedTracks.size)
            assertEquals(tracks[2].id, scan.corruptedTracks.single().track.id)
            assertEquals(1, scan.duplicateGroups.size)
            assertEquals(tracks[0].id, scan.duplicateGroups.single().keepTrack.id)
            assertEquals(listOf(tracks[1].id), scan.duplicateGroups.single().duplicateTracks.map { it.id })

            // Read-only guarantee: all disk files & DB rows remain untouched
            assertTrue(zeroByteFile.exists())
            assertTrue(mp3DupFile.exists())
            assertEquals(3, db.dashBeatDao().getAllTracksSnapshot().size)

            // Explicit user confirmation deletes selected rows and optional disk files
            val confirmedToDelete = listOf(tracks[1], tracks[2])
            val deletedFiles = LibraryCleanupScanner.deleteConfirmedFilesFromDisk(context, confirmedToDelete)
            assertEquals(2, deletedFiles)
            repo.removeTracksAfterConfirmation(confirmedToDelete.map { it.id })

            assertFalse(mp3DupFile.exists())
            assertFalse(zeroByteFile.exists())
            assertTrue(flacFile.exists())
            assertEquals(listOf(tracks[0].id), db.dashBeatDao().getAllTracksSnapshot().map { it.id })

            db.close()
        } finally {
            flacFile.delete()
            mp3DupFile.delete()
            zeroByteFile.delete()
            dir.delete()
        }
    }

    @Test
    fun `ColeShuffle always surfaces 3 Liked tracks in large untrained library and respects SQLite bind guard`() = runTest {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val db = Room.inMemoryDatabaseBuilder(context, DashBeatDatabase::class.java)
            .allowMainThreadQueries()
            .build()
        val repo = DashBeatRepository(db.dashBeatDao(), CockpitPreferences(context), ProfilePlaybackStateStore(context))
        repo.ensureDefaultProfiles()
        val profileId = repo.profilesWithPlaylists.first().first().profile.id

        // Seed 130 neutral untrained tracks so ORDER BY RANDOM() LIMIT 60 would normally drop 3 Likes
        val rawTracks = (1..130).map { i ->
            TrackEntity(
                uri = "file:///usb/MegaMix/Track_$i.mp3",
                relativePath = "MegaMix/Track_$i.mp3",
                title = "Road Song $i",
                artist = "Artist $i",
                album = "Album ${(i % 10) + 1}",
                genre = if (i % 2 == 0) "Pop" else "Rock",
                durationMs = 190_000L,
                folderName = "MegaMix"
            )
        }
        val saved = repo.upsertScannedTracks(rawTracks)
        assertEquals(130, saved.size)

        // User gives Likes to only 3 specific tracks (at spread indices 10, 75, 125)
        val likedTargets = listOf(saved[10], saved[75], saved[125])
        likedTargets.forEach { repo.toggleTrackLike(profileId, it.id) }
        val likedIds = likedTargets.map { it.id }.toSet()

        // Candidate pool query must ALWAYS include all 3 liked tracks even with >60 total tracks
        val pool = repo.querySmartShuffleCandidatePool(
            preset = ColeShufflePreset.AUTO_DRIVE,
            currentTrack = null,
            excludedTrackIds = emptySet(),
            allowedTrackIds = saved.map { it.id }.toSet(),
            profileId = profileId
        )
        val poolIds = pool.map { it.track.id }.toSet()
        assertTrue(
            "Expected all 3 Liked tracks in SmartShuffle pool despite LIMIT 60 sampling",
            poolIds.containsAll(likedIds)
        )

        // SmartShuffleEngine batch must rank & reason with Liked tracks clearly boosted
        val batch = SmartShuffleEngine.generateNextBatch(
            repository = repo,
            context = SmartShuffleContext(
                profileId = profileId,
                preset = ColeShufflePreset.AUTO_DRIVE,
                likedTrackIds = likedIds
            ),
            excludedTrackIds = emptySet(),
            allowedTrackIds = saved.map { it.id }.toSet(),
            batchSize = 18,
            random = Random(7)
        )
        assertTrue(batch.selectedTracks.any { it.id in likedIds })
        assertTrue(batch.reasonSummary.contains("Liked/Fav"))

        // Verify Android 10 (API 29) SQLite 999 bind-parameter guard with >550 excluded IDs & >450 allowed IDs
        val oversizedExcluded = (10_000L..10_600L).toSet()
        val guardedPool = repo.querySmartShuffleCandidatePool(
            preset = ColeShufflePreset.AUTO_DRIVE,
            currentTrack = null,
            excludedTrackIds = oversizedExcluded,
            allowedTrackIds = (1L..500L).toSet(),
            profileId = profileId
        )
        assertTrue(guardedPool.isNotEmpty())

        db.close()
    }

    @Test
    fun `getTracksByIdsOrdered chunks over 999 ids without SQLite crash`() = runTest {
        val context = ApplicationProvider.getApplicationContext<Application>()
        val db = Room.inMemoryDatabaseBuilder(context, DashBeatDatabase::class.java)
            .allowMainThreadQueries()
            .build()
        val repo = DashBeatRepository(db.dashBeatDao(), CockpitPreferences(context), ProfilePlaybackStateStore(context))

        val tracks = (1..1250).map { idx ->
            TrackEntity(
                uri = "content://media/external/audio/media/$idx",
                relativePath = "Musica/Pista $idx.mp3",
                isUsbRelative = false,
                title = "Pista $idx",
                artist = "Artista $idx",
                album = "Álbum",
                durationMs = 180_000L,
                trackNumber = idx,
                mimeType = "audio/mpeg",
                folderName = "Musica",
                sourceLabel = "Biblioteca",
                albumArtUri = null,
                dateAdded = idx.toLong()
            )
        }
        val saved = repo.upsertScannedTracks(tracks)
        assertEquals(1250, saved.size)

        val reversedIds = saved.map { it.id }.reversed()
        val fetched = repo.getTracksByIdsOrdered(reversedIds)
        assertEquals(1250, fetched.size)
        assertEquals(reversedIds.first(), fetched.first().id)
        assertEquals(reversedIds.last(), fetched.last().id)

        assertEquals(1250, repo.getTracksCount())
        assertEquals(120, repo.getFirstTracksChunk(120).size)

        db.close()
    }

    @Test
    fun `ProfilePlaybackStateStore caps saved queueIds to 150 for 10k track libraries`() {
        val context = ApplicationProvider.getApplicationContext<Application>()
        val store = ProfilePlaybackStateStore(context)
        val hugeQueue = (1L..10_000L).toList()

        store.saveProfileState(
            profileId = 99L,
            state = ProfilePlaybackState(
                lastRelativePath = "Musica/Cancion5.mp3",
                lastPositionMs = 42_000L,
                queueIds = hugeQueue,
                wasPlaying = true,
                playlistName = "Biblioteca"
            ),
            commitSync = true
        )

        val loaded = store.getProfileState(99L)
        assertTrue(
            "Expected persisted queueIds to be capped <= 150, got ${loaded.queueIds.size}",
            loaded.queueIds.size <= 150
        )
        assertEquals("Musica/Cancion5.mp3", loaded.lastRelativePath)
        assertEquals(42_000L, loaded.lastPositionMs)
    }

    @Test
    fun `UsbStorageResolver resolves spaces accents and raw paths without throwing`() {
        val context = ApplicationProvider.getApplicationContext<Application>()
        val resolver = UsbStorageResolver(context)
        val rawFile = java.io.File(context.cacheDir, "Música Española/Canción Bonita (1).mp3")
        rawFile.parentFile?.mkdirs()
        rawFile.writeBytes(byteArrayOf(0x01, 0x02, 0x03))
        try {
            val track = TrackEntity(
                uri = rawFile.absolutePath,
                relativePath = "Música Española/Canción Bonita (1).mp3",
                isUsbRelative = false,
                title = "Canción Bonita",
                artist = "Carlos",
                album = "Éxitos",
                durationMs = 120_000L,
                trackNumber = 1,
                mimeType = "audio/mpeg",
                folderName = "Música Española",
                sourceLabel = "Almacenamiento interno",
                albumArtUri = null,
                dateAdded = 1L
            )
            val resolved = resolver.resolvePlayableUri(track, emptyList(), verifyDiskAccess = true)
            assertTrue(resolved.toString().contains("Canci"))

            val encodedUriTrack = track.copy(uri = android.net.Uri.fromFile(rawFile).toString())
            val resolvedEncoded = resolver.resolvePlayableUri(encodedUriTrack, emptyList(), verifyDiskAccess = true)
            assertEquals("file", resolvedEncoded.scheme)
        } finally {
            rawFile.parentFile?.deleteRecursively()
        }
    }

    @Test
    fun `default string resources are localized in Spanish`() {
        val context = ApplicationProvider.getApplicationContext<Application>()
        assertEquals("Reproductor", context.getString(R.string.nav_now_playing))
        assertEquals("Biblioteca", context.getString(R.string.nav_library))
        assertEquals("Listas", context.getString(R.string.nav_playlists))
        assertEquals("Favoritos", context.getString(R.string.nav_favorites))
        assertEquals("Perfiles", context.getString(R.string.nav_profiles))
        assertEquals("Ajustes", context.getString(R.string.nav_settings))
        assertEquals("¿Quién escucha hoy?", context.getString(R.string.whos_listening_title))
    }

    @Test
    fun `ExpressiveShapes produce valid rounded outlines on Android 10 API 29`() {
        val start = com.example.ui.theme.ExpressiveShapeCatalog.polygonFor(
            com.example.ui.theme.ExpressiveShapeToken.SQUARE
        )
        val end = com.example.ui.theme.ExpressiveShapeCatalog.polygonFor(
            com.example.ui.theme.ExpressiveShapeToken.COOKIE_7
        )
        val morphShape = com.example.ui.theme.ExpressiveMorphShape(Morph(start, end), progress = 0.5f)
        val polygonShape = com.example.ui.theme.ExpressivePolygonShape(end)
        val outline1 = morphShape.createOutline(Size(100f, 100f), LayoutDirection.Ltr, Density(1f))
        val outline2 = polygonShape.createOutline(Size(100f, 100f), LayoutDirection.Ltr, Density(1f))
        assertTrue(outline1 is Outline.Rounded || outline1 is Outline.Generic)
        assertTrue(outline2 is Outline.Rounded || outline2 is Outline.Generic)
    }

    @Test
    fun `CockpitPreferences defaults appLanguageCode to es and persists ES EN toggle and carFastMode`() = runTest {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val prefs = CockpitPreferences(context)
        val initial = prefs.settingsFlow.first()
        assertEquals("es", initial.appLanguageCode)

        prefs.setAppLanguageCode("en")
        assertEquals("en", prefs.settingsFlow.first().appLanguageCode)

        prefs.setAppLanguageCode("es")
        assertEquals("es", prefs.settingsFlow.first().appLanguageCode)

        prefs.setCarFastModeEnabled(true)
        assertTrue(prefs.settingsFlow.first().carFastModeEnabled)
        prefs.setCarFastModeEnabled(false)
        assertFalse(prefs.settingsFlow.first().carFastModeEnabled)
    }

    @Test
    fun `SettingsPinGuard only unlocks with PIN 2048`() {
        assertTrue(com.example.ui.i18n.SettingsPinGuard.verify("2048"))
        assertFalse(com.example.ui.i18n.SettingsPinGuard.verify("0000"))
        assertFalse(com.example.ui.i18n.SettingsPinGuard.verify("1234"))
        assertFalse(com.example.ui.i18n.SettingsPinGuard.verify("2047"))
        assertFalse(com.example.ui.i18n.SettingsPinGuard.verify(""))
        assertEquals(4, com.example.ui.i18n.SettingsPinGuard.PIN_LENGTH)
    }

    @Test
    fun `AppLanguageSupport resolves localized labels for Spanish and English`() {
        assertEquals("es", com.example.ui.i18n.AppLanguage.fromCode(null).code)
        assertEquals("es", com.example.ui.i18n.AppLanguage.fromCode("fr").code)
        assertEquals("en", com.example.ui.i18n.AppLanguage.fromCode("EN").code)

        assertEquals(
            "Ajustes",
            com.example.ui.i18n.tr(com.example.ui.i18n.AppLanguage.ES, "Ajustes", "Settings")
        )
        assertEquals(
            "Settings",
            com.example.ui.i18n.tr(com.example.ui.i18n.AppLanguage.EN, "Ajustes", "Settings")
        )
    }

    @Test
    fun `CrashAndAeroLogStore persists crashes and AeroDash events caps at 40 and clears`() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val store = com.example.diagnostics.CrashAndAeroLogStore(context)
        store.clearAll()

        store.recordCrash("main", IllegalStateException("Test Allwinner OOM"))
        store.recordAeroDashEvent("Wake play broadcast", "action=PLAY")
        assertEquals(1, store.crashCount)
        assertEquals(1, store.errorCount)
        assertEquals(2, store.entries.value.size)

        val report = store.buildFormattedReport(trackCount = 10000, carFastModeActive = true)
        assertTrue(report.contains("DashBeat Diagnostic Report"))
        assertTrue(report.contains("Test Allwinner OOM"))
        assertTrue(report.contains("Wake play broadcast"))
        assertTrue(report.contains("Tracks=10000"))

        repeat(50) { idx ->
            store.recordAeroDashEvent("Burst event #$idx", "seq=$idx")
        }
        assertEquals(40, store.entries.value.size)
        val distinctIds = store.entries.value.map { it.id }.toSet()
        assertEquals(40, distinctIds.size)

        store.clearAll()
        assertTrue(store.entries.value.isEmpty())
    }

    @Test
    fun `StartupPerformanceTracker snapshot returns non-negative metrics safely`() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val start = com.example.diagnostics.StartupPerformanceTracker.markAppStart()
        com.example.diagnostics.StartupPerformanceTracker.markAppOnCreateFinished(start)
        com.example.diagnostics.StartupPerformanceTracker.markActivityOnCreate()
        val snap = com.example.diagnostics.StartupPerformanceTracker.snapshot(context, carFastModeActive = true)
        assertTrue(snap.appOnCreateMs >= 0L)
        assertTrue(snap.totalRamMb >= 0L)
        assertTrue(snap.availRamMb >= 0L)
        assertTrue(snap.isCarFastModeActive)
    }
}
