# DashBeat Smart Shuffle: Architecture & Implementation Plan

## 1. Executive Summary & System Constraints
**DashBeat** is a standalone, offline-first music player built in **Kotlin** for aftermarket Chinese Android head units running **Android 10 (API 29)** with **4GB RAM**. 

Because the head unit never connects to the internet and operates under aggressive background memory limits, Smart Shuffle must run **100% locally** with minimal memory overhead. Instead of loading full song objects into RAM or relying on cloud recommendation APIs, DashBeat will use a **lightweight SQLite/Room weighted scoring engine** paired with local ID3 metadata, playback telemetry, and hardware sensor signals (offline GPS speed and system clock).

---

## 2. Core Objectives
* **Zero-Cloud Intelligence:** Deliver personalized, context-aware playback queues using strictly on-device metadata and usage history.
* **Low Memory Footprint:** Keep peak heap allocation under 15 MB during queue generation by executing filtering and scoring directly inside SQLite queries.
* **Driver-First UX:** Provide large, glanceable, single-tap mode toggles suited for a landscape automotive touchscreen.
* **Smooth Acoustic Transitions:** Eliminate jarring genre or tempo jumps while preventing artist repetition and "skip fatigue."

---

## 3. Data Layer & Room Database Schema
To support fast weighted queries without blocking the main thread, DashBeat will maintain two core entities in Room.

### 3.1 `TrackEntity` (Cached Audio & Acoustic Metadata)
Populated during initial background library indexing via `MediaMetadataRetriever` / lightweight ID3 tag parsing.

| Column | Type | Description |
| :--- | :--- | :--- |
| `id` | `Long` (PK) | MediaStore audio ID or deterministic file path hash |
| `uri` | `String` | Content URI or local/USB file path |
| `title` | `String` | Track title |
| `artist` | `String` | Primary artist name (normalized for spacing checks) |
| `album` | `String` | Album title |
| `genre` | `String?` | Extracted ID3 genre tag |
| `releaseYear` | `Int?` | 4-digit release year (`TYER` / `TDRC`) |
| `bpm` | `Int?` | Beats per minute (`TBPM`) for tempo ramping |
| `durationMs` | `Long` | Total track duration in milliseconds |
| `dateAdded` | `Long` | Epoch timestamp when indexed |

### 3.2 `TrackTelemetryEntity` (Local Listening Behavior)
Updated asynchronously via `ExoPlayer` / `Media3` playback listeners.

| Column | Type | Description |
| :--- | :--- | :--- |
| `trackId` | `Long` (PK, FK) | References `TrackEntity.id` |
| `playCount` | `Int` | Number of times played past 80% completion |
| `skipCount` | `Int` | Number of times skipped within the first 15 seconds |
| `lastPlayedAt` | `Long` | Epoch timestamp of last playback start |
| `lastCompletedAt` | `Long` | Epoch timestamp of last >80% completion |
| `morningPlays` | `Int` | Completed plays between 05:00 – 11:59 |
| `afternoonPlays` | `Int` | Completed plays between 12:00 – 18:59 |
| `nightPlays` | `Int` | Completed plays between 19:00 – 04:59 |
| `highSpeedPlays` | `Int` | Completed plays while GPS speed > 70 km/h |
| `userRating` | `Int` | Explicit favorite/dislike flag (`-1`, `0`, `1`) |

---

## 4. The Smart Shuffle Scoring Algorithm
Rather than sorting the entire library in Kotlin, DashBeat queries a **candidate pool of 60 tracks** from SQLite using hard exclusion filters, then applies a fast Kotlin scoring pass to select the **next 15 tracks** for the `ExoPlayer` queue.

### 4.1 Hard Exclusion Rules (SQL `WHERE` Clause)
1. **Disliked Tracks:** Exclude where `userRating == -1`.
2. **Recency Cooldown:** Exclude tracks where `lastPlayedAt > (now - 4 days)` (automatically relaxed if the user's total library is under 150 songs).
3. **Active Session Guard:** Exclude any `trackId` already present in the current session's played history.

### 4.2 Dynamic Weight Formula
For each candidate track $T$ evaluated against the currently playing track $C$:

$$W(T) = W_{	ext{base}} + W_{	ext{affinity}} + W_{	ext{acoustic}} + W_{	ext{context}} - P_{	ext{skip}} - P_{	ext{artist}}$$

* **Base Weight ($W_{	ext{base}}$):** `50.0` (ensures every eligible song retains a baseline chance of discovery).
* **Affinity Score ($W_{	ext{affinity}}$):**
  * $+\min(	ext{playCount} 	imes 3.0, 25.0)$
  * $+15.0$ if `userRating == 1` (Favorited)
  * $+10.0$ if `playCount == 0` (Discovery bonus for unplayed tracks)
* **Acoustic & Metadata Bridge ($W_{	ext{acoustic}}$):**
  * $+15.0$ if `T.genre == C.genre`
  * $+12.0$ if $|T.	ext{bpm} - C.	ext{bpm}| \le 15$ (Smooth tempo transition)
  * $+8.0$ if $|T.	ext{releaseYear} - C.	ext{releaseYear}| \le 5$ (Era continuity)
* **Car Context Bonus ($W_{	ext{context}}$):**
  * **Time-of-Day:** $+10.0$ if the track's dominant time bucket (`morningPlays`, `afternoonPlays`, `nightPlays`) matches current system time.
  * **GPS Speed (Offline `LocationManager`):** If speed $> 70	ext{ km/h}$ and `T.bpm >= 115`, add $+12.0$. If speed $< 30	ext{ km/h}$ (city traffic) and `T.bpm <= 105`, add $+8.0$.
  * **Cold Boot Comfort:** Within the first 10 minutes of `ACTION_BOOT_COMPLETED`, add $+15.0$ to tracks with `playCount >= 3` and `skipCount == 0`.
* **Penalties:**
  * **Skip Decay ($P_{	ext{skip}}$):** $-\min(	ext{skipCount} 	imes 6.0, 35.0)$
  * **Artist Spread ($P_{	ext{artist}}$):** $-100.0$ if `T.artist` appears in the last 4 queued tracks.

### 4.3 Weighted Stochastic Selection
Once scored, the top 15 tracks are selected using **roulette-wheel (weighted random) selection** rather than pure descending sort. This keeps the queue fresh across drives while heavily favoring high-scoring matches.

---

## 5. Interactive Car UI Modes
DashBeat will expose **four one-tap Smart Shuffle presets** on the main landscape player screen (using large $\ge 56	ext{dp}$ touch targets for safe driving):

1. **Auto Drive (Default):** Balanced formula combining skip decay, tempo bridging, time-of-day, and GPS speed sensitivity.
2. **Vibe Lock:** Locks the SQL filter to the active track's `genre` and $\pm 10	ext{ BPM}$ range, ideal when the driver hits a groove they want to maintain.
3. **Forgotten Gems:** Overrides affinity weights to heavily boost tracks with `playCount == 0` or `lastPlayedAt < (now - 180 days)`.
4. **Crowd Pleaser:** Filters strictly to the top 25% most-completed tracks (`playCount >= 2` and `skipCount == 0`) for drives with passengers.

---

## 6. Android 10 & Chinese Head Unit Optimizations
* **Foreground Service Resilience:** Run the queue manager inside a `MediaBrowserServiceCompat` foreground service with a persistent notification and `START_STICKY` so the head unit's memory killer does not terminate playback during navigation splits.
* **USB / External Storage Rescanning:** Hook into `Intent.ACTION_MEDIA_MOUNTED` and `Intent.ACTION_MEDIA_SCANNER_FINISHED` so thumb drives inserted into the head unit are indexed incrementally without wiping existing `TrackTelemetryEntity` stats (matched via file hash + duration).
* **GPS Battery/CPU Guard:** Poll `LocationManager.GPS_PROVIDER` passively (`minTimeMs = 15000L`, `minDistanceM = 50f`) only while music is actively playing, and gracefully fall back to time-of-day weighting if GPS permission is denied or signal is lost in tunnels.
* **Queue Pre-fetching:** Trigger queue replenishment asynchronously on `Dispatchers.IO` whenever the remaining `ExoPlayer` queue drops below 4 tracks.

---

## 7. Phased Implementation Roadmap

### Phase 1: Telemetry & Database Foundation (Week 1)
* Set up Room entities (`TrackEntity`, `TrackTelemetryEntity`) and DAOs.
* Build background ID3 metadata extractor (`TBPM`, `TCON`, `TYER`) using `MediaMetadataRetriever` with coroutine batching (50 files per batch to prevent RAM spikes).
* Wire `ExoPlayer` listeners (`onMediaItemTransition`, `onPositionDiscontinuity`) to record completions ($>80\%$) and early skips ($<15	ext{s}$).

### Phase 2: Scoring Engine & Queue Manager (Week 2)
* Implement `SmartShuffleEngine` in Kotlin with SQL candidate filtering and weighted stochastic selection.
* Add artist-spread ring buffer (tracking the last 5 queued artists).
* Connect queue replenishment to `ExoPlayer` playlist updates without interrupting current audio playback.

### Phase 3: Car Context Sensors & UI Modes (Week 3)
* Integrate offline `LocationManager` speed listener with safe fallback logic.
* Implement the 4 preset modes (*Auto Drive*, *Vibe Lock*, *Forgotten Gems*, *Crowd Pleaser*).
* Build landscape UI mode selector pills with Material 3 / glassmorphic styling and steering wheel keycode bindings.

### Phase 4: Head Unit Stress Testing (Week 4)
* Test on the 4GB RAM Android 10 target unit with 3,000+ local/USB MP3 & FLAC files.
* Profile memory usage via Android Studio Profiler during rapid track skipping and USB remounts.
* Fine-tune cooldown days and skip-penalty multipliers based on real-world driving sessions.
