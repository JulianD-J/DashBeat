package com.example.ui.theme

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Matrix
import androidx.compose.ui.graphics.Outline
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.asComposePath
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.LayoutDirection
import androidx.graphics.shapes.CornerRounding
import androidx.graphics.shapes.Morph
import androidx.graphics.shapes.RoundedPolygon
import androidx.graphics.shapes.circle
import androidx.graphics.shapes.rectangle
import androidx.graphics.shapes.star
import androidx.graphics.shapes.toPath
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

/**
 * Material Expressive 35-Shape Library built with androidx.graphics.shapes.RoundedPolygon.
 * All shapes live in centered [-1, 1] x [-1, 1] space so any pair can morph seamlessly
 * with [Morph] and [ExpressiveMorphShape].
 */
enum class ExpressiveShapeToken(val displayName: String) {
    CIRCLE("Circle"),
    SQUARE("Square"),
    SLANTED("Slanted"),
    ARCH("Arch"),
    FAN("Fan"),
    ARROW("Arrow"),
    SEMI_CIRCLE("Semi-Circle"),
    OVAL("Oval"),
    PILL("Pill"),
    TRIANGLE("Triangle"),
    DIAMOND("Diamond"),
    CLAM_SHELL("Clam Shell"),
    PENTAGON("Pentagon"),
    GEM("Gem"),
    VERY_SUNNY("Very Sunny"),
    SUNNY("Sunny"),
    COOKIE_4("Cookie 4"),
    COOKIE_6("Cookie 6"),
    COOKIE_7("Cookie 7"),
    COOKIE_9("Cookie 9"),
    COOKIE_12("Cookie 12"),
    GHOSTISH("Ghost-ish"),
    CLOVER_4("Clover 4"),
    CLOVER_8("Clover 8"),
    BURST("Burst"),
    SOFT_BURST("Soft Burst"),
    BOOM("Boom"),
    SOFT_BOOM("Soft Boom"),
    FLOWER("Flower"),
    PUFFY("Puffy"),
    PUFFY_DIAMOND("Puffy Diamond"),
    PIXEL_CIRCLE("Pixel Circle"),
    PIXEL_TRIANGLE("Pixel Triangle"),
    BUN("Bun"),
    HEART("Heart");

    fun toRoundedPolygon(): RoundedPolygon = ExpressiveShapeCatalog.polygonFor(this)
}

object ExpressiveShapeCatalog {

    private val cache = mutableMapOf<ExpressiveShapeToken, RoundedPolygon>()

    fun polygonFor(token: ExpressiveShapeToken): RoundedPolygon {
        return cache.getOrPut(token) { buildPolygon(token) }
    }

    private fun buildPolygon(token: ExpressiveShapeToken): RoundedPolygon = when (token) {
        ExpressiveShapeToken.CIRCLE -> RoundedPolygon.circle(numVertices = 12, radius = 1f)
        ExpressiveShapeToken.SQUARE -> RoundedPolygon.rectangle(
            width = 1.92f,
            height = 1.92f,
            rounding = CornerRounding(0.28f, smoothing = 0.5f)
        )
        ExpressiveShapeToken.SLANTED -> polarPolygon(
            anglesDeg = floatArrayOf(35f, 145f, 215f, 325f),
            radii = floatArrayOf(1f, 0.94f, 1f, 0.94f),
            rounding = CornerRounding(0.22f, smoothing = 0.4f)
        )
        ExpressiveShapeToken.ARCH -> RoundedPolygon(
            vertices = floatArrayOf(
                -0.88f, 0.92f,
                -0.88f, -0.15f,
                -0.55f, -0.82f,
                0f, -1f,
                0.55f, -0.82f,
                0.88f, -0.15f,
                0.88f, 0.92f
            ),
            perVertexRounding = listOf(
                CornerRounding(0.16f),
                CornerRounding(0.45f),
                CornerRounding(0.55f),
                CornerRounding(0.55f),
                CornerRounding(0.55f),
                CornerRounding(0.45f),
                CornerRounding(0.16f)
            )
        )
        ExpressiveShapeToken.FAN -> polarPolygon(
            anglesDeg = floatArrayOf(-140f, -90f, -40f, 35f, 145f),
            radii = floatArrayOf(0.95f, 1f, 0.95f, 0.52f, 0.52f),
            rounding = CornerRounding(0.28f, smoothing = 0.5f)
        )
        ExpressiveShapeToken.ARROW -> RoundedPolygon(
            vertices = floatArrayOf(
                0f, -1f,
                0.96f, 0.08f,
                0.42f, 0.08f,
                0.42f, 0.96f,
                -0.42f, 0.96f,
                -0.42f, 0.08f,
                -0.96f, 0.08f
            ),
            rounding = CornerRounding(0.16f, smoothing = 0.35f)
        )
        ExpressiveShapeToken.SEMI_CIRCLE -> RoundedPolygon(
            vertices = floatArrayOf(
                -0.98f, 0.58f,
                -0.82f, -0.35f,
                -0.42f, -0.85f,
                0f, -0.98f,
                0.42f, -0.85f,
                0.82f, -0.35f,
                0.98f, 0.58f
            ),
            perVertexRounding = listOf(
                CornerRounding(0.22f),
                CornerRounding(0.55f),
                CornerRounding(0.55f),
                CornerRounding(0.55f),
                CornerRounding(0.55f),
                CornerRounding(0.55f),
                CornerRounding(0.22f)
            )
        )
        ExpressiveShapeToken.OVAL -> RoundedPolygon.rectangle(
            width = 2f,
            height = 1.38f,
            rounding = CornerRounding(0.68f, smoothing = 0.8f)
        )
        ExpressiveShapeToken.PILL -> RoundedPolygon.rectangle(
            width = 2f,
            height = 1.06f,
            rounding = CornerRounding(0.53f, smoothing = 1f)
        )
        ExpressiveShapeToken.TRIANGLE -> RoundedPolygon(
            numVertices = 3,
            radius = 1f,
            rounding = CornerRounding(0.22f, smoothing = 0.5f)
        )
        ExpressiveShapeToken.DIAMOND -> RoundedPolygon(
            numVertices = 4,
            radius = 1f,
            rounding = CornerRounding(0.20f, smoothing = 0.4f)
        )
        ExpressiveShapeToken.CLAM_SHELL -> alternatingStar(
            points = 6,
            outerRadius = 1f,
            innerRadius = 0.72f,
            outerRound = 0.36f,
            innerRound = 0.14f
        )
        ExpressiveShapeToken.PENTAGON -> RoundedPolygon(
            numVertices = 5,
            radius = 1f,
            rounding = CornerRounding(0.22f, smoothing = 0.5f)
        )
        ExpressiveShapeToken.GEM -> RoundedPolygon(
            numVertices = 6,
            radius = 1f,
            rounding = CornerRounding(0.16f, smoothing = 0.25f)
        )
        ExpressiveShapeToken.VERY_SUNNY -> RoundedPolygon.star(
            numVerticesPerRadius = 10,
            radius = 1f,
            innerRadius = 0.72f,
            rounding = CornerRounding(0.16f),
            innerRounding = CornerRounding(0.16f)
        )
        ExpressiveShapeToken.SUNNY -> RoundedPolygon.star(
            numVerticesPerRadius = 8,
            radius = 1f,
            innerRadius = 0.78f,
            rounding = CornerRounding(0.20f),
            innerRounding = CornerRounding(0.20f)
        )
        ExpressiveShapeToken.COOKIE_4 -> RoundedPolygon.star(
            numVerticesPerRadius = 4,
            radius = 1f,
            innerRadius = 0.78f,
            rounding = CornerRounding(0.32f, smoothing = 0.7f),
            innerRounding = CornerRounding(0.28f, smoothing = 0.6f)
        )
        ExpressiveShapeToken.COOKIE_6 -> RoundedPolygon.star(
            numVerticesPerRadius = 6,
            radius = 1f,
            innerRadius = 0.80f,
            rounding = CornerRounding(0.26f, smoothing = 0.7f),
            innerRounding = CornerRounding(0.24f, smoothing = 0.6f)
        )
        ExpressiveShapeToken.COOKIE_7 -> RoundedPolygon.star(
            numVerticesPerRadius = 7,
            radius = 1f,
            innerRadius = 0.82f,
            rounding = CornerRounding(0.26f, smoothing = 0.7f),
            innerRounding = CornerRounding(0.24f, smoothing = 0.6f)
        )
        ExpressiveShapeToken.COOKIE_9 -> RoundedPolygon.star(
            numVerticesPerRadius = 9,
            radius = 1f,
            innerRadius = 0.84f,
            rounding = CornerRounding(0.24f, smoothing = 0.7f),
            innerRounding = CornerRounding(0.22f, smoothing = 0.6f)
        )
        ExpressiveShapeToken.COOKIE_12 -> RoundedPolygon.star(
            numVerticesPerRadius = 12,
            radius = 1f,
            innerRadius = 0.86f,
            rounding = CornerRounding(0.22f, smoothing = 0.7f),
            innerRounding = CornerRounding(0.20f, smoothing = 0.6f)
        )
        ExpressiveShapeToken.GHOSTISH -> RoundedPolygon(
            vertices = floatArrayOf(
                0f, -1f,
                0.76f, -0.76f,
                0.92f, 0.2f,
                0.76f, 0.94f,
                0.35f, 0.72f,
                0f, 0.96f,
                -0.35f, 0.72f,
                -0.76f, 0.94f,
                -0.92f, 0.2f,
                -0.76f, -0.76f
            ),
            rounding = CornerRounding(0.26f, smoothing = 0.6f)
        )
        ExpressiveShapeToken.CLOVER_4 -> RoundedPolygon.star(
            numVerticesPerRadius = 4,
            radius = 1f,
            innerRadius = 0.56f,
            rounding = CornerRounding(0.45f, smoothing = 0.9f),
            innerRounding = CornerRounding(0.18f)
        )
        ExpressiveShapeToken.CLOVER_8 -> RoundedPolygon.star(
            numVerticesPerRadius = 8,
            radius = 1f,
            innerRadius = 0.66f,
            rounding = CornerRounding(0.36f, smoothing = 0.85f),
            innerRounding = CornerRounding(0.14f)
        )
        ExpressiveShapeToken.BURST -> RoundedPolygon.star(
            numVerticesPerRadius = 12,
            radius = 1f,
            innerRadius = 0.62f,
            rounding = CornerRounding(0.06f),
            innerRounding = CornerRounding(0.06f)
        )
        ExpressiveShapeToken.SOFT_BURST -> RoundedPolygon.star(
            numVerticesPerRadius = 10,
            radius = 1f,
            innerRadius = 0.68f,
            rounding = CornerRounding(0.22f, smoothing = 0.6f),
            innerRounding = CornerRounding(0.22f, smoothing = 0.6f)
        )
        ExpressiveShapeToken.BOOM -> RoundedPolygon.star(
            numVerticesPerRadius = 15,
            radius = 1f,
            innerRadius = 0.56f,
            rounding = CornerRounding(0.05f),
            innerRounding = CornerRounding(0.05f)
        )
        ExpressiveShapeToken.SOFT_BOOM -> RoundedPolygon.star(
            numVerticesPerRadius = 14,
            radius = 1f,
            innerRadius = 0.70f,
            rounding = CornerRounding(0.18f, smoothing = 0.5f),
            innerRounding = CornerRounding(0.18f, smoothing = 0.5f)
        )
        ExpressiveShapeToken.FLOWER -> RoundedPolygon.star(
            numVerticesPerRadius = 6,
            radius = 1f,
            innerRadius = 0.64f,
            rounding = CornerRounding(0.42f, smoothing = 0.9f),
            innerRounding = CornerRounding(0.16f)
        )
        ExpressiveShapeToken.PUFFY -> RoundedPolygon.star(
            numVerticesPerRadius = 8,
            radius = 1f,
            innerRadius = 0.86f,
            rounding = CornerRounding(0.42f, smoothing = 1f),
            innerRounding = CornerRounding(0.34f, smoothing = 0.9f)
        )
        ExpressiveShapeToken.PUFFY_DIAMOND -> alternatingStar(
            points = 4,
            outerRadius = 1f,
            innerRadius = 0.74f,
            outerRound = 0.42f,
            innerRound = 0.30f
        )
        ExpressiveShapeToken.PIXEL_CIRCLE -> RoundedPolygon(
            numVertices = 16,
            radius = 1f,
            rounding = CornerRounding(0.04f)
        )
        ExpressiveShapeToken.PIXEL_TRIANGLE -> RoundedPolygon(
            numVertices = 3,
            radius = 1f,
            rounding = CornerRounding(0.04f)
        )
        ExpressiveShapeToken.BUN -> RoundedPolygon.rectangle(
            width = 1.92f,
            height = 1.48f,
            rounding = CornerRounding(0.56f, smoothing = 0.85f)
        )
        ExpressiveShapeToken.HEART -> {
            val vertices = floatArrayOf(
                radialX(0.84f, 0f), radialY(0.84f, 0f),
                radialX(1f, 90f), radialY(1f, 90f),
                radialX(0.84f, 180f), radialY(0.84f, 180f),
                radialX(1f, 250f), radialY(1f, 250f),
                radialX(0.16f, 270f), radialY(0.16f, 270f),
                radialX(1f, 290f), radialY(1f, 290f)
            )
            val rounding = listOf(
                CornerRounding(0.58f),
                CornerRounding(0.04f),
                CornerRounding(0.58f),
                CornerRounding(0.58f),
                CornerRounding(0.06f),
                CornerRounding(0.58f)
            )
            RoundedPolygon(vertices = vertices, perVertexRounding = rounding)
        }
    }

    private fun radialX(radius: Float, angleDeg: Float): Float =
        radius * cos(angleDeg * PI.toFloat() / 180f)

    private fun radialY(radius: Float, angleDeg: Float): Float =
        radius * sin(angleDeg * PI.toFloat() / 180f)

    private fun polarPolygon(
        anglesDeg: FloatArray,
        radii: FloatArray,
        rounding: CornerRounding
    ): RoundedPolygon {
        val verts = FloatArray(anglesDeg.size * 2)
        for (i in anglesDeg.indices) {
            verts[i * 2] = radialX(radii[i], anglesDeg[i])
            verts[i * 2 + 1] = radialY(radii[i], anglesDeg[i])
        }
        return RoundedPolygon(vertices = verts, rounding = rounding)
    }

    private fun alternatingStar(
        points: Int,
        outerRadius: Float,
        innerRadius: Float,
        outerRound: Float,
        innerRound: Float
    ): RoundedPolygon = RoundedPolygon.star(
        numVerticesPerRadius = points,
        radius = outerRadius,
        innerRadius = innerRadius,
        rounding = CornerRounding(outerRound, smoothing = 0.7f),
        innerRounding = CornerRounding(innerRound, smoothing = 0.6f)
    )
}

/**
 * Morphs cleanly between any two shapes in [ExpressiveShapeToken] and adapts to the composable's size.
 */
class ExpressiveMorphShape(
    private val morph: Morph,
    private val progress: Float,
    private val rotationDegrees: Float = 0f
) : Shape {
    override fun createOutline(
        size: Size,
        layoutDirection: LayoutDirection,
        density: Density
    ): Outline {
        if (android.os.Build.VERSION.SDK_INT <= android.os.Build.VERSION_CODES.Q) {
            val radius = (minOf(size.width, size.height) * 0.28f).coerceAtLeast(4f)
            return Outline.Rounded(
                androidx.compose.ui.geometry.RoundRect(
                    left = 0f,
                    top = 0f,
                    right = size.width,
                    bottom = size.height,
                    radiusX = radius,
                    radiusY = radius
                )
            )
        }
        val matrix = Matrix()
        matrix.scale(size.width / 2f, size.height / 2f)
        matrix.translate(1f, 1f)
        if (rotationDegrees != 0f) {
            matrix.rotateZ(rotationDegrees)
        }
        val path = morph.toPath(progress = progress.coerceIn(0f, 1f)).asComposePath()
        path.transform(matrix)
        return Outline.Generic(path)
    }
}

/** Static shape adapter for any [ExpressiveShapeToken]. */
class ExpressivePolygonShape(
    private val polygon: RoundedPolygon,
    private val rotationDegrees: Float = 0f
) : Shape {
    override fun createOutline(
        size: Size,
        layoutDirection: LayoutDirection,
        density: Density
    ): Outline {
        if (android.os.Build.VERSION.SDK_INT <= android.os.Build.VERSION_CODES.Q) {
            val radius = (minOf(size.width, size.height) * 0.28f).coerceAtLeast(4f)
            return Outline.Rounded(
                androidx.compose.ui.geometry.RoundRect(
                    left = 0f,
                    top = 0f,
                    right = size.width,
                    bottom = size.height,
                    radiusX = radius,
                    radiusY = radius
                )
            )
        }
        val matrix = Matrix()
        matrix.scale(size.width / 2f, size.height / 2f)
        matrix.translate(1f, 1f)
        if (rotationDegrees != 0f) {
            matrix.rotateZ(rotationDegrees)
        }
        val path = polygon.toPath().asComposePath()
        path.transform(matrix)
        return Outline.Generic(path)
    }
}

@Composable
fun rememberExpressiveMorphShape(
    from: ExpressiveShapeToken,
    to: ExpressiveShapeToken,
    morphedToTarget: Boolean,
    rotationDegrees: Float = 0f,
    label: String = "morphProgress"
): Shape {
    val morph = remember(from, to) {
        Morph(
            start = ExpressiveShapeCatalog.polygonFor(from),
            end = ExpressiveShapeCatalog.polygonFor(to)
        )
    }
    val progress by animateFloatAsState(
        targetValue = if (morphedToTarget) 1f else 0f,
        animationSpec = ExpressiveMotion.SpatialPlayful,
        label = label
    )
    return remember(morph, progress, rotationDegrees) {
        ExpressiveMorphShape(
            morph = morph,
            progress = progress,
            rotationDegrees = rotationDegrees
        )
    }
}

fun profileShapeToken(iconKey: String, profileName: String): ExpressiveShapeToken {
    val lower = profileName.lowercase()
    return when {
        "mom" in lower || "dad" in lower -> ExpressiveShapeToken.HEART
        "julian" in lower -> ExpressiveShapeToken.SOFT_BURST
        "ivan" in lower -> ExpressiveShapeToken.COOKIE_9
        iconKey == "steering" -> ExpressiveShapeToken.CLOVER_4
        iconKey == "headphones" -> ExpressiveShapeToken.COOKIE_7
        iconKey == "bolt" -> ExpressiveShapeToken.BURST
        iconKey == "coffee" -> ExpressiveShapeToken.FLOWER
        iconKey == "rocket" -> ExpressiveShapeToken.SUNNY
        else -> ExpressiveShapeToken.PUFFY_DIAMOND
    }
}
