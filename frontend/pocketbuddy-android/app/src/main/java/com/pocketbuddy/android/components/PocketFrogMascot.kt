package com.pocketbuddy.android.components

import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import kotlin.math.abs

enum class FrogMood {
    WELCOME,
    HAPPY,
    DETECTIVE,
    BROKE
}

private object FrogColors {
    val Body = Color(0xFF45C486)
    val BodyHi = Color(0xFF68DCA1)
    val BodyMid = Color(0xFF35AE74)
    val BodyShade = Color(0xFF289260)
    val Belly = Color(0xFFEDF8F2)
    val Pocket = Color(0xFF1F4E3D)
    val PocketAccent = Color(0xFF9AC5AF)
    val Pupil = Color(0xFF152E24)
    val Mouth = Color(0xFF194333)
    val Tongue = Color(0xFFF27B6D)
    val Cheek = Color(0xFFFCA997)
    val Coin = Color(0xFFF7C644)
    val CoinHi = Color(0xFFFDE186)
    val CoinRim = Color(0xFFDC9C1B)
    val CoinInk = Color(0xFF9A6608)
    val Sweat = Color(0xFF7DD3FC)
    val LensFill = Color(0xFFE3F8EE)
    val SparkleGold = Color(0xFFF7C644)
    val SparkleMint = Color(0xFF9FE3C1)
    val ShadowLight = Color(0xFFD2E4DA)
    val ShadowDark = Color(0xFF113025)
}

/**
 * Pure Compose Canvas vector rendering of PocketFrog V2 (Duolingo-style soft geometric mascot).
 * Scales razor-sharp to any size and supports real-time 60fps animation parameters.
 */
@Composable
fun PocketFrogMascot(
    mood: FrogMood,
    modifier: Modifier = Modifier,
    size: Dp = 120.dp,
    showSparkles: Boolean = (mood == FrogMood.WELCOME || mood == FrogMood.HAPPY),
    darkBackground: Boolean = false,
    animateIdle: Boolean = false,
    coinTossOffsetY: Float = 0f,
    coinFlipScaleX: Float = 1f,
    waveAngleDeg: Float = 0f,
    bodyJumpOffsetY: Float = 0f,
    bodyScaleX: Float = 1f,
    bodyScaleY: Float = 1f,
    sparkleScale: Float = 1f
) {
    val idleWave: Float
    val idleFloatY: Float
    if (animateIdle) {
        val infinite = rememberInfiniteTransition(label = "frog_idle")
        idleWave = infinite.animateFloat(
            initialValue = -6f,
            targetValue = 7f,
            animationSpec = infiniteRepeatable(
                animation = tween(1100, easing = FastOutSlowInEasing),
                repeatMode = RepeatMode.Reverse
            ),
            label = "idle_wave"
        ).value
        idleFloatY = infinite.animateFloat(
            initialValue = 0f,
            targetValue = -4f,
            animationSpec = infiniteRepeatable(
                animation = tween(1400, easing = FastOutSlowInEasing),
                repeatMode = RepeatMode.Reverse
            ),
            label = "idle_float"
        ).value
    } else {
        idleWave = 0f
        idleFloatY = 0f
    }

    val effectiveWave = waveAngleDeg + idleWave
    val effectiveJumpY = bodyJumpOffsetY + idleFloatY

    Canvas(modifier = modifier.size(size)) {
        val sx = this.size.width / 360f
        val sy = this.size.height / 360f
        scale(scaleX = sx, scaleY = sy, pivot = Offset.Zero) {
            // Optional soft radial halo on dark Forest Splash background
            if (darkBackground) {
                drawCircle(
                    brush = Brush.radialGradient(
                        colors = listOf(
                            Color(0x38A8F0CC),
                            Color(0x1245C486),
                            Color.Transparent
                        ),
                        center = Offset(180f, 195f),
                        radius = 168f
                    ),
                    radius = 168f,
                    center = Offset(180f, 195f)
                )
            }

            // Soft ground shadow shrinks cleanly when frog jumps
            val baseShadowRx = if (mood == FrogMood.HAPPY) 58f else 82f
            val shadowRx = (baseShadowRx - abs(effectiveJumpY) * 0.45f).coerceAtLeast(36f)
            drawOval(
                color = (if (darkBackground) FrogColors.ShadowDark else FrogColors.ShadowLight)
                    .copy(alpha = if (darkBackground) 0.52f else 0.85f),
                topLeft = Offset(180f - shadowRx, 311f),
                size = Size(shadowRx * 2f, 22f)
            )

            // Main frog body group (supports squash-and-stretch anchored at bottom feet!)
            val moodBaseY = if (mood == FrogMood.HAPPY) -14f else 0f
            withTransform({
                translate(left = 0f, top = moodBaseY + effectiveJumpY)
                scale(scaleX = bodyScaleX, scaleY = bodyScaleY, pivot = Offset(180f, 304f))
            }) {
                drawFrogFeet(mood)
                drawFrogBodyAndBelly()
                drawFrogPocket(mood)
                drawFrogFace(mood)
                drawFrogPaws(
                    mood = mood,
                    waveAngleDeg = effectiveWave,
                    coinTossOffsetY = coinTossOffsetY,
                    coinFlipScaleX = coinFlipScaleX
                )
            }

            if (showSparkles && sparkleScale > 0.05f) {
                drawFrogSparkles(mood, sparkleScale)
            }
        }
    }
}

private fun DrawScope.drawFrogFeet(mood: FrogMood) {
    if (mood == FrogMood.HAPPY) {
        // Joyful mid-air leaping feet
        drawLeapingFoot(cx = 112f, cy = 294f, rot = 24f, flip = false)
        drawLeapingFoot(cx = 248f, cy = 294f, rot = -24f, flip = true)
    } else {
        drawSittingFoot(cx = 116f, cy = 304f, flip = false)
        drawSittingFoot(cx = 244f, cy = 304f, flip = true)
    }
}

private fun DrawScope.drawLeapingFoot(cx: Float, cy: Float, rot: Float, flip: Boolean) {
    withTransform({
        translate(cx, cy)
        rotate(rot, pivot = Offset.Zero)
        if (flip) scale(-1f, 1f, pivot = Offset.Zero)
    }) {
        drawOval(FrogColors.BodyShade, topLeft = Offset(-28f, -15f), size = Size(56f, 30f))
        drawCircle(FrogColors.BodyShade, radius = 8f, center = Offset(-18f, 6f))
        drawCircle(FrogColors.BodyShade, radius = 8f, center = Offset(-6f, 10f))
        drawCircle(FrogColors.BodyShade, radius = 7.5f, center = Offset(7f, 9f))
    }
}

private fun DrawScope.drawSittingFoot(cx: Float, cy: Float, flip: Boolean) {
    withTransform({
        translate(cx, cy)
        if (flip) scale(-1f, 1f, pivot = Offset.Zero)
    }) {
        drawOval(FrogColors.BodyShade, topLeft = Offset(-32f, -15f), size = Size(64f, 30f))
        drawOval(FrogColors.BodyMid, topLeft = Offset(-30f, -14f), size = Size(54f, 22f))
        drawCircle(FrogColors.BodyMid, radius = 8.5f, center = Offset(-22f, 4f))
        drawCircle(FrogColors.BodyMid, radius = 8.5f, center = Offset(-9f, 7f))
        drawCircle(FrogColors.BodyMid, radius = 8f, center = Offset(5f, 7f))
    }
}

private fun DrawScope.drawFrogBodyAndBelly() {
    // Perched frog eye domes
    drawCircle(FrogColors.Body, radius = 44f, center = Offset(122f, 126f))
    drawCircle(FrogColors.Body, radius = 44f, center = Offset(238f, 126f))

    // Soft top highlights on eye domes
    rotate(-18f, pivot = Offset(114f, 100f)) {
        drawOval(
            color = FrogColors.BodyHi.copy(alpha = 0.65f),
            topLeft = Offset(96f, 91f),
            size = Size(36f, 18f)
        )
    }
    rotate(-18f, pivot = Offset(230f, 100f)) {
        drawOval(
            color = FrogColors.BodyHi.copy(alpha = 0.65f),
            topLeft = Offset(212f, 91f),
            size = Size(36f, 18f)
        )
    }

    // Chubby mochi frog torso
    val bodyPath = Path().apply {
        moveTo(74f, 222f)
        cubicTo(74f, 148f, 118f, 112f, 180f, 112f)
        cubicTo(242f, 112f, 286f, 148f, 286f, 222f)
        cubicTo(286f, 286f, 244f, 314f, 180f, 314f)
        cubicTo(116f, 314f, 74f, 286f, 74f, 222f)
        close()
    }
    drawPath(bodyPath, color = FrogColors.Body)

    // Forehead sunlit highlight
    drawOval(
        color = FrogColors.BodyHi.copy(alpha = 0.45f),
        topLeft = Offset(128f, 120f),
        size = Size(104f, 32f)
    )

    // Subtle lower-body shade crescent
    val shadePath = Path().apply {
        moveTo(86f, 254f)
        cubicTo(102f, 296f, 140f, 314f, 180f, 314f)
        cubicTo(220f, 314f, 258f, 296f, 274f, 254f)
        cubicTo(254f, 284f, 220f, 298f, 180f, 298f)
        cubicTo(140f, 298f, 106f, 284f, 86f, 254f)
        close()
    }
    drawPath(shadePath, color = FrogColors.BodyMid.copy(alpha = 0.45f))

    // Cozy cream-sage tummy patch
    drawOval(
        color = FrogColors.Belly,
        topLeft = Offset(112f, 198f),
        size = Size(136f, 100f)
    )
}

private fun DrawScope.drawFrogPocket(mood: FrogMood) {
    // Peeking gold coin inside pocket (hidden in HAPPY because frog tossed it up, and in BROKE because pocket is empty!)
    if (mood == FrogMood.WELCOME || mood == FrogMood.DETECTIVE) {
        drawGoldCoin(cx = 180f, cy = 240f, radius = 21f, flipScaleX = 1f)
    }

    // Forest Green PocketBuddy pouch
    withTransform({ translate(180f, 258f) }) {
        val pocketPath = Path().apply {
            moveTo(-38f, -12f)
            quadraticTo(0f, -6f, 38f, -12f)
            lineTo(38f, -6f)
            cubicTo(38f, 20f, 24f, 35f, 0f, 35f)
            cubicTo(-24f, 35f, -38f, 20f, -38f, -6f)
            close()
        }
        drawPath(pocketPath, color = FrogColors.Pocket)

        // Subtle curved top rim accent
        val rimPath = Path().apply {
            moveTo(-30f, -5f)
            quadraticTo(0f, 0f, 30f, -5f)
        }
        drawPath(
            path = rimPath,
            color = FrogColors.PocketAccent.copy(alpha = 0.65f),
            style = Stroke(width = 2.6f, cap = StrokeCap.Round)
        )

        // Little escaping dust puff in BROKE state
        if (mood == FrogMood.BROKE) {
            val puffPath = Path().apply {
                moveTo(4f, -20f)
                quadraticTo(15f, -34f, 27f, -28f)
            }
            drawPath(
                path = puffPath,
                color = FrogColors.PocketAccent,
                style = Stroke(
                    width = 2.6f,
                    cap = StrokeCap.Round,
                    pathEffect = PathEffect.dashPathEffect(floatArrayOf(3.5f, 4.5f))
                )
            )
            drawCircle(FrogColors.PocketAccent, radius = 3.4f, center = Offset(32f, -30f))
        }
    }
}

private fun DrawScope.drawFrogFace(mood: FrogMood) {
    when (mood) {
        FrogMood.WELCOME -> {
            drawGlossyEye(cx = 122f, cy = 126f, pupilOffsetX = 4f, pupilOffsetY = 2f)
            drawGlossyEye(cx = 238f, cy = 126f, pupilOffsetX = -4f, pupilOffsetY = 2f)
            drawOval(FrogColors.Cheek.copy(alpha = 0.72f), Offset(90f, 170.5f), Size(32f, 19f))
            drawOval(FrogColors.Cheek.copy(alpha = 0.72f), Offset(238f, 170.5f), Size(32f, 19f))
            drawHappySmile(topY = 180f, halfW = 32f, depth = 25f)
        }
        FrogMood.HAPPY -> {
            // Ecstatic curved squint eyes (^ ^)
            drawCircle(Color.White, radius = 29f, center = Offset(122f, 126f))
            drawCircle(Color.White, radius = 29f, center = Offset(238f, 126f))
            val leftArc = Path().apply {
                moveTo(105f, 130f)
                quadraticTo(122f, 110f, 139f, 130f)
            }
            val rightArc = Path().apply {
                moveTo(221f, 130f)
                quadraticTo(238f, 110f, 255f, 130f)
            }
            drawPath(leftArc, FrogColors.Pupil, style = Stroke(7.5f, cap = StrokeCap.Round))
            drawPath(rightArc, FrogColors.Pupil, style = Stroke(7.5f, cap = StrokeCap.Round))
            // Rosy cheeks positioned cleanly beside smile (zero overlap with raised arms!)
            drawOval(FrogColors.Cheek.copy(alpha = 0.78f), Offset(107f, 177f), Size(30f, 18f))
            drawOval(FrogColors.Cheek.copy(alpha = 0.78f), Offset(223f, 177f), Size(30f, 18f))
            drawHappySmile(topY = 178f, halfW = 35f, depth = 32f)
        }
        FrogMood.DETECTIVE -> {
            // Looking curiously left toward the magnifying glass
            drawGlossyEye(cx = 122f, cy = 126f, pupilOffsetX = -8f, pupilOffsetY = 2f, pupilR = 15.5f)
            drawGlossyEye(cx = 238f, cy = 126f, pupilOffsetX = -9f, pupilOffsetY = 2f, pupilR = 15.5f)
            val brow = Path().apply {
                moveTo(218f, 88f)
                quadraticTo(238f, 80f, 256f, 89f)
            }
            drawPath(brow, FrogColors.BodyShade, style = Stroke(5f, cap = StrokeCap.Round))
            drawOval(FrogColors.Cheek.copy(alpha = 0.62f), Offset(91f, 171f), Size(30f, 18f))
            drawOval(FrogColors.Cheek.copy(alpha = 0.62f), Offset(239f, 171f), Size(30f, 18f))
            val smirk = Path().apply {
                moveTo(164f, 186f)
                quadraticTo(180f, 192f, 198f, 183f)
            }
            drawPath(smirk, FrogColors.Mouth, style = Stroke(6.5f, cap = StrokeCap.Round))
        }
        FrogMood.BROKE -> {
            // Cute worried glossy puppy eyes with soft angled upper eyelids
            drawGlossyEye(cx = 122f, cy = 128f, pupilOffsetX = 4f, pupilOffsetY = 4f, pupilR = 16f)
            drawGlossyEye(cx = 238f, cy = 128f, pupilOffsetX = -4f, pupilOffsetY = 4f, pupilR = 16f)
            val leftLid = Path().apply {
                moveTo(94f, 114f)
                quadraticTo(120f, 105f, 144f, 96f)
                lineTo(146f, 84f)
                lineTo(90f, 94f)
                close()
            }
            val rightLid = Path().apply {
                moveTo(266f, 114f)
                quadraticTo(240f, 105f, 216f, 96f)
                lineTo(214f, 84f)
                lineTo(270f, 94f)
                close()
            }
            drawPath(leftLid, FrogColors.Body)
            drawPath(rightLid, FrogColors.Body)

            // Cute blue sweat drop
            val sweat = Path().apply {
                moveTo(284f, 118f)
                cubicTo(284f, 118f, 296f, 135f, 296f, 144f)
                cubicTo(296f, 151f, 290.5f, 156f, 284f, 156f)
                cubicTo(277.5f, 156f, 272f, 151f, 272f, 144f)
                cubicTo(272f, 135f, 284f, 118f, 284f, 118f)
                close()
            }
            drawPath(sweat, FrogColors.Sweat)
            drawOval(Color.White.copy(alpha = 0.8f), Offset(277.2f, 137.5f), Size(5.6f, 11f))

            drawOval(FrogColors.Cheek.copy(alpha = 0.58f), Offset(91f, 173.5f), Size(30f, 17f))
            drawOval(FrogColors.Cheek.copy(alpha = 0.58f), Offset(239f, 173.5f), Size(30f, 17f))

            // Wobbly cute 'uh-oh' mouth
            val wavy = Path().apply {
                moveTo(160f, 190f)
                quadraticTo(170f, 182f, 180f, 189f)
                quadraticTo(190f, 196f, 200f, 188f)
            }
            drawPath(wavy, FrogColors.Mouth, style = Stroke(6.2f, cap = StrokeCap.Round))
        }
    }
}

private fun DrawScope.drawGlossyEye(
    cx: Float,
    cy: Float,
    pupilOffsetX: Float,
    pupilOffsetY: Float,
    pupilR: Float = 16.5f
) {
    drawCircle(Color.White, radius = 29f, center = Offset(cx, cy))
    val px = cx + pupilOffsetX
    val py = cy + pupilOffsetY
    drawCircle(FrogColors.Pupil, radius = pupilR, center = Offset(px, py))
    drawCircle(Color.White, radius = 6f, center = Offset(px + 6f, py - 8f))
    drawCircle(Color.White, radius = 2.6f, center = Offset(px - 5f, py + 7f))
}

private fun DrawScope.drawHappySmile(topY: Float, halfW: Float, depth: Float) {
    val mouthPath = Path().apply {
        moveTo(180f - halfW, topY)
        quadraticTo(180f, topY + 13f, 180f + halfW, topY)
        cubicTo(180f + halfW - 3f, topY + depth, 180f - halfW + 3f, topY + depth, 180f - halfW, topY)
        close()
    }
    drawPath(mouthPath, color = FrogColors.Mouth)

    val tongueW = halfW * 0.58f
    val tongueY = topY + depth * 0.65f
    val tonguePath = Path().apply {
        moveTo(180f - tongueW, tongueY)
        quadraticTo(180f, tongueY - 8.5f, 180f + tongueW, tongueY)
        quadraticTo(180f, tongueY + 10.5f, 180f - tongueW, tongueY)
        close()
    }
    drawPath(tonguePath, color = FrogColors.Tongue)
}

private fun DrawScope.drawFrogPaws(
    mood: FrogMood,
    waveAngleDeg: Float,
    coinTossOffsetY: Float,
    coinFlipScaleX: Float
) {
    when (mood) {
        FrogMood.WELCOME -> {
            // Left waving frog paw
            withTransform({
                translate(76f, 198f)
                rotate(-38f + waveAngleDeg, pivot = Offset(10f, 18f))
            }) {
                drawOval(FrogColors.Body, Offset(-19f, -30f), Size(38f, 60f))
                drawOval(FrogColors.BodyHi.copy(alpha = 0.45f), Offset(-16f, -27f), Size(28f, 22f))
                drawCircle(FrogColors.Body, 6.5f, Offset(-11f, -26f))
                drawCircle(FrogColors.Body, 7f, Offset(0f, -30f))
                drawCircle(FrogColors.Body, 6.5f, Offset(11f, -26f))
            }
            // Right cozy tucked paw
            withTransform({
                translate(264f, 232f)
                rotate(26f, pivot = Offset.Zero)
            }) {
                drawOval(FrogColors.BodyMid, Offset(-18f, -26f), Size(36f, 52f))
                drawOval(FrogColors.Body, Offset(-17f, -24f), Size(30f, 44f))
            }
        }
        FrogMood.HAPPY -> {
            // Both chubby arms raised wide outside cheeks
            withTransform({
                translate(74f, 174f)
                rotate(-48f + waveAngleDeg * 0.7f, pivot = Offset(10f, 14f))
            }) {
                drawOval(FrogColors.Body, Offset(-17f, -29f), Size(34f, 58f))
                drawCircle(FrogColors.Body, 6f, Offset(-10f, -25f))
                drawCircle(FrogColors.Body, 6.5f, Offset(0f, -29f))
                drawCircle(FrogColors.Body, 6f, Offset(10f, -25f))
            }
            withTransform({
                translate(286f, 174f)
                rotate(48f - waveAngleDeg * 0.7f, pivot = Offset(-10f, 14f))
            }) {
                drawOval(FrogColors.Body, Offset(-17f, -29f), Size(34f, 58f))
                drawCircle(FrogColors.Body, 6f, Offset(-10f, -25f))
                drawCircle(FrogColors.Body, 6.5f, Offset(0f, -29f))
                drawCircle(FrogColors.Body, 6f, Offset(10f, -25f))
            }
            // Sparkling tossed gold coin above head (with 3D spin!)
            drawGoldCoin(
                cx = 180f,
                cy = 58f + coinTossOffsetY,
                radius = 28f,
                flipScaleX = coinFlipScaleX
            )
        }
        FrogMood.DETECTIVE -> {
            // Right tucked paw
            withTransform({
                translate(264f, 232f)
                rotate(24f, pivot = Offset.Zero)
            }) {
                drawOval(FrogColors.BodyMid, Offset(-18f, -26f), Size(36f, 52f))
                drawOval(FrogColors.Body, Offset(-17f, -24f), Size(30f, 44f))
            }
            // Left paw holding Forest-Green Magnifying Glass (unmistakably distinct from gold coin!)
            withTransform({
                translate(82f, 206f)
                rotate(-26f + waveAngleDeg * 0.4f, pivot = Offset.Zero)
            }) {
                // Handle + gold cap
                drawRoundRect(
                    color = FrogColors.Pocket,
                    topLeft = Offset(-6.5f, -2f),
                    size = Size(13f, 46f),
                    cornerRadius = CornerRadius(6.5f, 6.5f)
                )
                drawRoundRect(
                    color = FrogColors.Coin,
                    topLeft = Offset(-6.5f, 34f),
                    size = Size(13f, 10f),
                    cornerRadius = CornerRadius(5f, 5f)
                )
                // Clear icy-mint glass lens + Forest rim
                drawCircle(FrogColors.LensFill.copy(alpha = 0.88f), radius = 26f, center = Offset(0f, -26f))
                drawCircle(FrogColors.Pocket, radius = 26f, center = Offset(0f, -26f), style = Stroke(8f))
                // Lens white glare arc
                drawArc(
                    color = Color.White,
                    startAngle = 215f,
                    sweepAngle = 58f,
                    useCenter = false,
                    topLeft = Offset(-16f, -42f),
                    size = Size(32f, 32f),
                    style = Stroke(5f, cap = StrokeCap.Round)
                )
                // Chubby paw gripping mid-handle
                drawOval(FrogColors.Body, Offset(-12f, 2f), Size(34f, 24f))
                drawOval(FrogColors.BodyHi.copy(alpha = 0.45f), Offset(-9f, 5f), Size(22f, 14f))
            }
        }
        FrogMood.BROKE -> {
            withTransform({
                translate(106f, 212f)
                rotate(32f, pivot = Offset.Zero)
            }) {
                drawOval(FrogColors.BodyMid, Offset(-17f, -26f), Size(34f, 52f))
                drawOval(FrogColors.Body, Offset(-12f, -24f), Size(28f, 44f))
            }
            withTransform({
                translate(254f, 212f)
                rotate(-32f, pivot = Offset.Zero)
            }) {
                drawOval(FrogColors.BodyMid, Offset(-17f, -26f), Size(34f, 52f))
                drawOval(FrogColors.Body, Offset(-16f, -24f), Size(28f, 44f))
            }
        }
    }
}

private fun DrawScope.drawGoldCoin(
    cx: Float,
    cy: Float,
    radius: Float,
    flipScaleX: Float = 1f
) {
    val clampedScaleX = flipScaleX.coerceIn(-1f, 1f)
    val absScale = abs(clampedScaleX).coerceAtLeast(0.14f)
    withTransform({
        translate(cx, cy)
        scale(scaleX = absScale, scaleY = 1f, pivot = Offset.Zero)
    }) {
        // Coin 3D edge thickness rim
        drawCircle(FrogColors.CoinRim, radius = radius, center = Offset(2.2f, 2.5f))
        // Coin front face
        drawCircle(FrogColors.Coin, radius = radius, center = Offset.Zero)
        // Inner embossed ring
        drawCircle(
            color = FrogColors.CoinHi,
            radius = radius * 0.78f,
            center = Offset.Zero,
            style = Stroke(width = (radius * 0.11f).coerceAtLeast(2f))
        )
        // Gloss sheen dot
        rotate(-32f, pivot = Offset(-radius * 0.28f, -radius * 0.3f)) {
            drawOval(
                color = Color.White.copy(alpha = 0.52f),
                topLeft = Offset(-radius * 0.5f, -radius * 0.42f),
                size = Size(radius * 0.44f, radius * 0.24f)
            )
        }
        // Pure vector "$" emblem (always crisp on every Android font/DPI!)
        val s = radius / 24f
        drawLine(
            color = FrogColors.CoinInk,
            start = Offset(0f, -12.5f * s),
            end = Offset(0f, 12.5f * s),
            strokeWidth = 2.8f * s,
            cap = StrokeCap.Round
        )
        val sPath = Path().apply {
            moveTo(6.2f * s, -6.2f * s)
            cubicTo(5.6f * s, -10.8f * s, -6.4f * s, -10.8f * s, -6.4f * s, -4.6f * s)
            cubicTo(-6.4f * s, 1.2f * s, 6.8f * s, -0.6f * s, 6.8f * s, 5.2f * s)
            cubicTo(6.8f * s, 10.8f * s, -5.8f * s, 11.2f * s, -6.8f * s, 5.8f * s)
        }
        drawPath(
            path = sPath,
            color = FrogColors.CoinInk,
            style = Stroke(width = 3.2f * s, cap = StrokeCap.Round, join = StrokeJoin.Round)
        )
    }
}

private fun DrawScope.drawFrogSparkles(mood: FrogMood, sparkleScale: Float) {
    if (mood == FrogMood.HAPPY) {
        drawFourPointSparkle(60f, 74f, 15f * sparkleScale, FrogColors.SparkleGold)
        drawFourPointSparkle(302f, 76f, 13f * sparkleScale, FrogColors.SparkleMint)
        drawFourPointSparkle(122f, 40f, 10f * sparkleScale, FrogColors.SparkleMint)
        drawFourPointSparkle(242f, 42f, 11f * sparkleScale, FrogColors.SparkleGold)
    } else if (mood == FrogMood.WELCOME) {
        drawFourPointSparkle(56f, 86f, 13f * sparkleScale, FrogColors.SparkleGold)
        drawFourPointSparkle(304f, 108f, 11f * sparkleScale, FrogColors.SparkleMint)
        drawFourPointSparkle(312f, 260f, 9f * sparkleScale, FrogColors.SparkleGold)
    }
}

private fun DrawScope.drawFourPointSparkle(cx: Float, cy: Float, r: Float, color: Color) {
    val ir = r * 0.28f
    val path = Path().apply {
        moveTo(cx, cy - r)
        lineTo(cx + ir, cy - ir)
        lineTo(cx + r, cy)
        lineTo(cx + ir, cy + ir)
        lineTo(cx, cy + r)
        lineTo(cx - ir, cy + ir)
        lineTo(cx - r, cy)
        lineTo(cx - ir, cy - ir)
        close()
    }
    drawPath(path, color = color)
}

/**
 * Reusable calm empty-state card featuring PocketFrog Detective (holding magnifying glass).
 */
@Composable
fun PocketFrogEmptyStateCard(
    title: String,
    subtitle: String,
    mood: FrogMood = FrogMood.DETECTIVE,
    modifier: Modifier = Modifier,
    action: (@Composable () -> Unit)? = null
) {
    PocketCard(modifier = modifier.fillMaxWidth()) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(vertical = 8.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center
        ) {
            PocketFrogMascot(
                mood = mood,
                size = 92.dp,
                showSparkles = false,
                animateIdle = true
            )
            Spacer(modifier = Modifier.height(8.dp))
            Text(
                text = title,
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.Bold,
                textAlign = TextAlign.Center,
                color = MaterialTheme.colorScheme.onSurface
            )
            Spacer(modifier = Modifier.height(4.dp))
            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodySmall,
                textAlign = TextAlign.Center,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            if (action != null) {
                Spacer(modifier = Modifier.height(12.dp))
                action()
            }
        }
    }
}
