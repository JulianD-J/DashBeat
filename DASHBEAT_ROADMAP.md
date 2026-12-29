# DashBeat Feature Roadmap & Design Notes

Saved from user selection on **2026-11-28** (`DashBeat` / `com.aistudio.dashbeat.krmvpx`, current compiled version `1.3` / `versionCode 4`).
Target compatibility: **Android 10 (API 29) & Android 12+**, offline-first USB / SD / Local audio, `minSdk = 26`, `targetSdk = 33`.

---

## Approved Feature Backlog (Selected From 30-Idea Proposal)

### Section 1 — Daily Phone Music Player Upgrades
- **[1.3] Gapless Playback & Smooth Crossfade**
  - **Goal:** Seamless transitions between tracks without jarring pauses.
  - **Context:** Configure ExoPlayer gapless offloading for continuous/live albums plus an optional user-adjustable crossfade duration (e.g., Off / 2s / 4s / 6s) in Settings (`CockpitPreferences`).
- **[1.4] Offline Loudness Normalization (ReplayGain)**
  - **Goal:** Prevent sudden volume jumps between quiet older MP3s and loudly mastered modern FLAC/AAC tracks.
  - **Context:** Parse `REPLAYGAIN_TRACK_GAIN` / `REPLAYGAIN_ALBUM_GAIN` (ID3v2 `TXXX` / Vorbis comments / MP4 atoms) or cached track peak gain and apply non-destructive gain scaling inside `PlayerVolumeController` / ExoPlayer `volume` without fighting user volume or AeroDash `VOICE_DUCK`.

### Section 2 — Audio, Lyrics & Old-File Smarts
- **[2.1] Sidecar `.lrc` File Support + In-Player Timing Chooser in Lyric Mode**
  - **Goal:** Support external `.lrc` files and let the user adjust lyric timing live if synced lines drift slightly.
  - **Context:**
    - When `EmbeddedLyricsExtractor` checks a track (`file://` or DocumentFile SAF folder), also look for a matching `<audio_filename_without_ext>.lrc` sidecar file in the same directory.
    - **Explicit User Requirement:** Expose a compact **Timing Chooser / Sync Offset** control directly inside **Lyric Mode** (`LyricStageView`), e.g. `-0.5s` / `Reset (0.0s)` / `+0.5s` (or fine step), persisted per track or lyric session so users can immediately dial sync while listening.
- **[2.5] Hi-Res Format & Bitrate Pill**
  - **Goal:** Show rich technical audio transparency at a glance.
  - **Context:** Display a clickable audio badge pill on the Now Playing stage (e.g., `FLAC • 24-bit / 96 kHz` or `MP3 • 320 kbps`) that expands into codec, sample rate, bitrate, channel count, and active AudioFX/EQ path details.

### Section 3 — Smarter ColeShuffle & Queue Blending
- **[3.1] "More Like This" Instant Seed Radio**
  - **Goal:** Launch an immediate vibe-matched ColeShuffle queue from any track.
  - **Context:** Long-press (or overflow action) on a track in Library/Playlist/Queue seeds `SmartShuffleContext(currentTrack = seedTrack, preset = VIBE_LOCK or AUTO_DRIVE)` and immediately queues matching tracks scoped strictly to the active profile's allowed folders.
- **[3.3] Smart Auto-Playlists (Dynamic Offline Lists)**
  - **Goal:** Automatically curated playlists generated from local SQLite telemetry (`tracks` + `track_telemetry` + `profile_favorites`), strictly filtered by the active profile's folder ownership.
  - **Context:**
    - *Recently Added*
    - *Forgotten Gems* (60–180+ days unplayed or `playCount == 0`)
    - *Most Played*
    - *Late-Night Chill* (tracks frequently completed during `TimeBucket.NIGHT` or lower BPM)
- **[3.5] Skip-Streak Auto-Pivot**
  - **Goal:** Stop ColeShuffle from keeping you stuck in a vibe you aren't feeling right now.
  - **Context:** Track consecutive early skips (`>= 3` skips in a short window without completion) in `PlaybackController` / `SmartShuffleEngine` and automatically re-roll the remaining batch while temporarily penalizing the skipped folder/genre/era pocket for the current drive.

### Section 4 — Visual Polish & Material Expressive Motion
- **[4.3] Bass-Reactive Ambient Edge Glow**
  - **Goal:** Immersive visual feedback that stays readable and OLED-friendly.
  - **Context:** Drive a subtle, smooth perimeter border halo around the Now Playing / root container using `visualizerFrame.bassEnergy` and `uiState.adaptivePalette`, automatically toned down or kept high-contrast in Driving Mode / Night Dimmer.
- **[4.4] 4-Tile Auto-Generated Folder Collages**
  - **Goal:** Give folders and playlists rich cover art even when old MP3s have sparse artwork.
  - **Context:** Sample up to 4 distinct embedded cover arts from tracks inside a folder/playlist and compose a 2×2 Material Expressive collage (or color-coded geometric monogram tile when tracks have zero embedded art).
- **[4.5] Standby "Desk & Dash Poster" Mode**
  - **Goal:** Clean, distraction-free full-screen ambient view for parked night listening or phone desk-stand charging.
  - **Context:** Large clock, breathing album artwork, subtle palette backdrop, track title/artist, and optional floating active lyric line with tap-to-exit.

### Section 5 — Car Cockpit, Head Unit & AeroDash Synergy
- *(None selected from Section 5 in this batch.)*

### Section 6 — Library Tools, Stats & Portability
- **[6.1] DashBeat Wrapped (Offline Listening Stats)**
  - **Goal:** Surface meaningful personal listening insights per cabin profile completely offline.
  - **Context:** Aggregate `track_telemetry`, `playCount`, `skipCount`, time-of-day buckets (`morningPlays` / `afternoonPlays` / `nightPlays`), top folders, and top tracks per active profile.
- **[6.2] Duplicate & Corrupted Track Cleaner (Confirmation-Gated)**
  - **Goal:** Help tidy messy old USB/phone music folders safely.
  - **Context & Explicit Safety Constraint:** Scan bound folders for 0-byte/unplayable files or duplicate audio tracks (comparing normalized title/artist/duration and flagging lower-bitrate MP3s when a higher-bitrate MP3/FLAC copy exists). **CRITICAL: Always show a review list and ask explicit user confirmation before hiding, unlinking, or modifying/deleting any file or database record.**

---

## Next Planning Focus: ColeShuffle Intelligence & User Preferences
Under evaluation before implementation:
1. Dedicated Like button / distinction vs. Favorite (`Heart` vs. `ThumbUp` / `ThumbDown`)
2. Sequential Resumable "Training Mode" (tracks full-library progress across sessions + permanent DB storage + JSON Export/Import)
3. Artist Subscribe / Artist Dislike controls
4. Non-destructive Block / Ban for Artist, Album, or Song (excluded from playback/shuffle without deleting files)
