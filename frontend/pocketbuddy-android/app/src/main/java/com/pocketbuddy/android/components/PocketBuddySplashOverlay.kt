package com.pocketbuddy.android.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.pocketbuddy.android.app.i18n.tr
import com.pocketbuddy.android.app.theme.PocketForest
import com.pocketbuddy.android.app.theme.PocketSage
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlin.math.cos

/**
 * 60fps Jetpack Compose Animated Splash Screen (~1.35s, tap anywhere to skip immediately).
 * Choreography: anticipation crouch -> joyful frog leap tossing 3D-spinning gold $ coin
 * -> bouncy squash landing + friendly wave -> smooth fade out into the app.
 */
@Composable
fun PocketBuddySplashOverlay(
    visible: Boolean,
    onFinished: () -> Unit
) {
    AnimatedVisibility(
        visible = visible,
        exit = fadeOut(animationSpec = tween(durationMillis = 260))
    ) {
        var mood by remember { mutableStateOf(FrogMood.WELCOME) }

        val jumpY = remember { Animatable(0f) }
        val scaleX = remember { Animatable(1f) }
        val scaleY = remember { Animatable(1f) }
        val coinY = remember { Animatable(32f) }
        val coinSpinRad = remember { Animatable(0f) }
        val waveAngle = remember { Animatable(0f) }
        val sparkleScale = remember { Animatable(0f) }
        val textAlpha = remember { Animatable(0f) }
        val textSlideY = remember { Animatable(18f) }

        LaunchedEffect(Unit) {
            // Fade wordmark smoothly early
            launch {
                textAlpha.animateTo(1f, tween(340, easing = FastOutSlowInEasing))
            }
            launch {
                textSlideY.animateTo(0f, tween(380, easing = FastOutSlowInEasing))
            }

            // Phase 1 (0.00 - 0.16s): Anticipation crouch
            val crouchX = launch { scaleX.animateTo(1.12f, tween(150, easing = FastOutSlowInEasing)) }
            val crouchY = launch { scaleY.animateTo(0.88f, tween(150, easing = FastOutSlowInEasing)) }
            crouchX.join()
            crouchY.join()

            // Phase 2 (0.16 - 0.58s): "Boing!" frog leap + 3D spinning gold $ coin toss + sparkles burst
            mood = FrogMood.HAPPY
            val leapUp = launch {
                jumpY.animateTo(-36f, tween(210, easing = FastOutSlowInEasing))
            }
            val stretchX = launch { scaleX.animateTo(0.93f, tween(180)) }
            val stretchY = launch { scaleY.animateTo(1.09f, tween(180)) }
            val tossCoin = launch {
                coinY.animateTo(-20f, tween(240, easing = FastOutSlowInEasing))
                coinY.animateTo(0f, tween(210, easing = FastOutSlowInEasing))
            }
            val spinCoin = launch {
                coinSpinRad.animateTo(
                    targetValue = (Math.PI * 2.0).toFloat(),
                    animationSpec = tween(460, easing = LinearEasing)
                )
            }
            val popSparkles = launch {
                sparkleScale.animateTo(1.15f, spring(dampingRatio = Spring.DampingRatioMediumBouncy))
                sparkleScale.animateTo(1f, tween(160))
            }
            leapUp.join()
            stretchX.join()
            stretchY.join()

            // Phase 3 (0.58 - 0.92s): Bouncy landing squash -> settle into welcoming wave
            val landY = launch {
                jumpY.animateTo(0f, spring(dampingRatio = Spring.DampingRatioMediumBouncy, stiffness = Spring.StiffnessMedium))
            }
            val squashLandX = launch {
                scaleX.animateTo(1.08f, tween(110))
                scaleX.animateTo(1f, spring(dampingRatio = Spring.DampingRatioMediumBouncy))
            }
            val squashLandY = launch {
                scaleY.animateTo(0.92f, tween(110))
                scaleY.animateTo(1f, spring(dampingRatio = Spring.DampingRatioMediumBouncy))
            }
            tossCoin.join()
            spinCoin.join()
            landY.join()
            squashLandX.join()
            squashLandY.join()
            popSparkles.join()

            mood = FrogMood.WELCOME
            waveAngle.animateTo(12f, tween(120, easing = FastOutSlowInEasing))
            waveAngle.animateTo(-10f, tween(120, easing = FastOutSlowInEasing))
            waveAngle.animateTo(0f, tween(100, easing = FastOutSlowInEasing))

            delay(180)
            onFinished()
        }

        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(PocketForest)
                .clickable(
                    interactionSource = remember { MutableInteractionSource() },
                    indication = null,
                    onClick = onFinished
                ),
            contentAlignment = Alignment.Center
        ) {
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.Center,
                modifier = Modifier.padding(horizontal = 32.dp)
            ) {
                PocketFrogMascot(
                    mood = mood,
                    size = 204.dp,
                    showSparkles = true,
                    darkBackground = true,
                    coinTossOffsetY = coinY.value,
                    coinFlipScaleX = cos(coinSpinRad.value),
                    waveAngleDeg = waveAngle.value,
                    bodyJumpOffsetY = jumpY.value,
                    bodyScaleX = scaleX.value,
                    bodyScaleY = scaleY.value,
                    sparkleScale = sparkleScale.value
                )
                Spacer(modifier = Modifier.height(14.dp))
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    modifier = Modifier.graphicsLayer {
                        alpha = textAlpha.value
                        translationY = textSlideY.value
                    }
                ) {
                    Text(
                        text = "PocketBuddy",
                        fontSize = 30.sp,
                        fontWeight = FontWeight.ExtraBold,
                        color = Color.White,
                        letterSpacing = (-0.5).sp
                    )
                    Spacer(modifier = Modifier.height(4.dp))
                    Text(
                        text = tr(
                            "Kiểm soát dòng tiền theo cách của bạn",
                            "Track your money, effortlessly"
                        ),
                        fontSize = 14.sp,
                        fontWeight = FontWeight.Medium,
                        color = PocketSage.copy(alpha = 0.9f)
                    )
                }
            }
        }
    }
}
