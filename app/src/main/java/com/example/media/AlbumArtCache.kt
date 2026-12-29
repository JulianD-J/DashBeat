package com.example.media

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.media.MediaMetadataRetriever
import android.net.Uri
import android.util.LruCache
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import androidx.core.graphics.ColorUtils
import androidx.palette.graphics.Palette
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

data class AdaptivePaletteColors(
    val primaryAccent: Color,
    val secondaryAccent: Color,
    val glowAmbient: Color,
    val deepBackdrop: Color,
    val cardTint: Color
) {
    companion object {
        fun fromSeed(seedColor: Color): AdaptivePaletteColors {
            val argb = seedColor.toArgb()
            val hsl = FloatArray(3)
            ColorUtils.colorToHSL(argb, hsl)

            val primaryHsl = floatArrayOf(
                hsl[0],
                hsl[1].coerceIn(0.55f, 0.92f),
                hsl[2].coerceIn(0.56f, 0.72f)
            )
            val secondaryHsl = floatArrayOf(
                (hsl[0] + 38f) % 360f,
                hsl[1].coerceIn(0.50f, 0.85f),
                hsl[2].coerceIn(0.58f, 0.74f)
            )
            val deepHsl = floatArrayOf(
                hsl[0],
                (hsl[1] * 0.65f).coerceIn(0.18f, 0.45f),
                0.08f
            )
            val cardHsl = floatArrayOf(
                hsl[0],
                (hsl[1] * 0.50f).coerceIn(0.12f, 0.35f),
                0.15f
            )

            return AdaptivePaletteColors(
                primaryAccent = Color(ColorUtils.HSLToColor(primaryHsl)),
                secondaryAccent = Color(ColorUtils.HSLToColor(secondaryHsl)),
                glowAmbient = Color(ColorUtils.HSLToColor(primaryHsl)).copy(alpha = 0.48f),
                deepBackdrop = Color(ColorUtils.HSLToColor(deepHsl)),
                cardTint = Color(ColorUtils.HSLToColor(cardHsl))
            )
        }
    }
}

data class CachedArtwork(
    val bitmap: Bitmap?,
    val palette: AdaptivePaletteColors?
)

/**
 * Memory-bounded LRU Artwork & Palette Extractor.
 * Capped strictly at ~14 MB so DashBeat remains comfortably within the
 * 200-300 MB automotive head-unit heap budget (CarDev Manual Section 1.2).
 */
class AlbumArtCache(private val context: Context) {

    private val cache = object : LruCache<String, CachedArtwork>(
        if (android.os.Build.VERSION.SDK_INT <= android.os.Build.VERSION_CODES.Q) {
            10 * 1024 * 1024
        } else {
            14 * 1024 * 1024
        }
    ) {
        override fun sizeOf(key: String, value: CachedArtwork): Int {
            val bmp = value.bitmap ?: return 256
            return bmp.allocationByteCount.coerceAtLeast(1024)
        }
    }

    suspend fun loadArtworkAndPalette(
        trackUri: String,
        albumArtUri: String?,
        fallbackAccent: Color
    ): CachedArtwork = withContext(Dispatchers.IO) {
        val cacheKey = "$trackUri|${albumArtUri.orEmpty()}"
        cache.get(cacheKey)?.let { cached ->
            return@withContext cached
        }

        val bitmap = decodeDownsampledArt(trackUri, albumArtUri)
        val palette = if (bitmap != null) {
            withContext(Dispatchers.Default) {
                extractPaletteFromBitmap(bitmap, fallbackAccent)
            }
        } else {
            null
        }

        val result = CachedArtwork(bitmap = bitmap, palette = palette)
        cache.put(cacheKey, result)
        result
    }

    private fun decodeDownsampledArt(trackUri: String, albumArtUri: String?): Bitmap? {
        // 1. Try embedded artwork from the audio file itself (works for USB/SAF/FLAC/MP3)
        val embeddedBytes = runCatching {
            val retriever = MediaMetadataRetriever()
            try {
                retriever.setDataSource(context, Uri.parse(trackUri))
                retriever.embeddedPicture
            } finally {
                runCatching { retriever.release() }
            }
        }.getOrNull()

        if (embeddedBytes != null && embeddedBytes.isNotEmpty()) {
            decodeBytesDownsampled(embeddedBytes, maxDim = 384)?.let { return it }
        }

        // 2. Try MediaStore or local file albumArtUri with bounded buffer (max 2 MB to avoid OOM)
        if (!albumArtUri.isNullOrBlank()) {
            runCatching {
                val uri = Uri.parse(albumArtUri)
                context.contentResolver.openInputStream(uri)?.use { stream ->
                    val bytes = readBoundedBytes(stream, maxBytes = MAX_COVER_READ_BYTES)
                    if (bytes != null) decodeBytesDownsampled(bytes, maxDim = 384) else null
                }
            }.getOrNull()?.let { return it }
        }

        return null
    }

    private fun readBoundedBytes(stream: java.io.InputStream, maxBytes: Int): ByteArray? {
        val out = java.io.ByteArrayOutputStream()
        val buf = ByteArray(16 * 1024)
        var total = 0
        while (true) {
            val read = stream.read(buf)
            if (read == -1) break
            total += read
            if (total > maxBytes) return null
            out.write(buf, 0, read)
        }
        return if (out.size() > 0) out.toByteArray() else null
    }

    private fun decodeBytesDownsampled(bytes: ByteArray, maxDim: Int): Bitmap? {
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeByteArray(bytes, 0, bytes.size, bounds)
        if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return null

        var sampleSize = 1
        while (bounds.outWidth / sampleSize > maxDim * 2 ||
            bounds.outHeight / sampleSize > maxDim * 2
        ) {
            sampleSize *= 2
        }

        val opts = BitmapFactory.Options().apply {
            inSampleSize = sampleSize
            inPreferredConfig = Bitmap.Config.RGB_565
        }
        return BitmapFactory.decodeByteArray(bytes, 0, bytes.size, opts)
    }

    private fun extractPaletteFromBitmap(
        bitmap: Bitmap,
        fallbackAccent: Color
    ): AdaptivePaletteColors {
        val palette = Palette.from(bitmap)
            .maximumColorCount(12)
            .resizeBitmapArea(96 * 96)
            .generate()

        val primaryInt = palette.vibrantSwatch?.rgb
            ?: palette.lightVibrantSwatch?.rgb
            ?: palette.dominantSwatch?.rgb
            ?: palette.mutedSwatch?.rgb
            ?: fallbackAccent.toArgb()

        val secondaryInt = palette.lightVibrantSwatch?.rgb?.takeIf { it != primaryInt }
            ?: palette.mutedSwatch?.rgb?.takeIf { it != primaryInt }
            ?: palette.darkVibrantSwatch?.rgb?.takeIf { it != primaryInt }
            ?: primaryInt

        val deepInt = palette.darkMutedSwatch?.rgb
            ?: palette.darkVibrantSwatch?.rgb
            ?: primaryInt

        val primaryColor = boostForDarkCockpit(Color(primaryInt))
        val secondaryColor = boostForDarkCockpit(Color(secondaryInt), hueShiftFallback = 36f, base = primaryColor)
        val deepColor = darkenForBackdrop(Color(deepInt))
        val cardTint = deepenForGlassTint(Color(deepInt))

        return AdaptivePaletteColors(
            primaryAccent = primaryColor,
            secondaryAccent = secondaryColor,
            glowAmbient = primaryColor.copy(alpha = 0.50f),
            deepBackdrop = deepColor,
            cardTint = cardTint
        )
    }

    private fun boostForDarkCockpit(
        color: Color,
        hueShiftFallback: Float = 0f,
        base: Color? = null
    ): Color {
        val hsl = FloatArray(3)
        ColorUtils.colorToHSL(color.toArgb(), hsl)
        if (base != null && color == base && hueShiftFallback != 0f) {
            hsl[0] = (hsl[0] + hueShiftFallback) % 360f
        }
        hsl[1] = hsl[1].coerceIn(0.48f, 0.94f)
        hsl[2] = hsl[2].coerceIn(0.56f, 0.74f)
        return Color(ColorUtils.HSLToColor(hsl))
    }

    private fun darkenForBackdrop(color: Color): Color {
        val hsl = FloatArray(3)
        ColorUtils.colorToHSL(color.toArgb(), hsl)
        hsl[1] = hsl[1].coerceIn(0.18f, 0.52f)
        hsl[2] = 0.07f
        return Color(ColorUtils.HSLToColor(hsl))
    }

    private fun deepenForGlassTint(color: Color): Color {
        val hsl = FloatArray(3)
        ColorUtils.colorToHSL(color.toArgb(), hsl)
        hsl[1] = hsl[1].coerceIn(0.14f, 0.42f)
        hsl[2] = 0.14f
        return Color(ColorUtils.HSLToColor(hsl))
    }

    fun getCompressedArtworkBytesForBinder(
        trackUri: String,
        albumArtUri: String?,
        maxEdgePx: Int = 300,
        maxBytes: Int = 150 * 1024
    ): ByteArray? {
        val cacheKey = "$trackUri|${albumArtUri.orEmpty()}"
        val bitmap = cache.get(cacheKey)?.bitmap ?: decodeDownsampledArt(trackUri, albumArtUri)
        return compressBitmapForBinder(bitmap, maxEdgePx, maxBytes)
    }

    fun clear() {
        cache.evictAll()
    }

    companion object {
        private const val MAX_COVER_READ_BYTES = 2 * 1024 * 1024

        fun compressBitmapForBinder(
            source: Bitmap?,
            maxEdgePx: Int = 300,
            maxBytes: Int = 150 * 1024
        ): ByteArray? {
            if (source == null || source.isRecycled) return null
            val w = source.width
            val h = source.height
            if (w <= 0 || h <= 0) return null

            val maxDim = maxOf(w, h)
            val scaled = if (maxDim > maxEdgePx) {
                val scale = maxEdgePx.toFloat() / maxDim.toFloat()
                val targetW = (w * scale).toInt().coerceAtLeast(1)
                val targetH = (h * scale).toInt().coerceAtLeast(1)
                Bitmap.createScaledBitmap(source, targetW, targetH, true)
            } else {
                source
            }

            return try {
                var result: ByteArray? = null
                for (quality in intArrayOf(85, 72, 60, 48, 36, 25)) {
                    val out = java.io.ByteArrayOutputStream()
                    scaled.compress(Bitmap.CompressFormat.JPEG, quality, out)
                    val bytes = out.toByteArray()
                    if (bytes.size <= maxBytes) {
                        result = bytes
                        break
                    }
                    result = bytes
                }
                result?.takeIf { it.size <= maxBytes }
            } finally {
                if (scaled !== source && !scaled.isRecycled) {
                    scaled.recycle()
                }
            }
        }
    }
}
