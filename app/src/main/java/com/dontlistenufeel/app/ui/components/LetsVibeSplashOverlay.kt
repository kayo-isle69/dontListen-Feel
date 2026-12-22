package com.dontlistenufeel.app.ui.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.delay

@Composable
fun LetsVibeSplashOverlay(
    visible: Boolean,
    onFinished: () -> Unit,
) {
    var animateIn by remember { mutableStateOf(false) }

    LaunchedEffect(visible) {
        if (visible) {
            animateIn = true
            delay(1350L)
            onFinished()
        }
    }

    val logoScale by animateFloatAsState(
        targetValue = if (animateIn) 1f else 0.84f,
        animationSpec = tween(durationMillis = 550, easing = FastOutSlowInEasing),
        label = "splash_scale",
    )
    val contentAlpha by animateFloatAsState(
        targetValue = if (animateIn) 1f else 0f,
        animationSpec = tween(durationMillis = 480, easing = FastOutSlowInEasing),
        label = "splash_alpha",
    )

    AnimatedVisibility(
        visible = visible,
        exit = fadeOut(animationSpec = tween(durationMillis = 360)),
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(
                    Brush.verticalGradient(
                        colors = listOf(
                            Color(0xFF141118),
                            Color(0xFF101012),
                            Color(0xFF1A1016),
                        )
                    )
                ),
            contentAlignment = Alignment.Center,
        ) {
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                modifier = Modifier
                    .scale(logoScale)
                    .alpha(contentAlpha),
            ) {
                LetsVibeLogoMark(sizeDp = 92)
                Spacer(Modifier.height(22.dp))
                Text(
                    text = "Let's Vibe",
                    style = MaterialTheme.typography.headlineLarge.copy(
                        fontWeight = FontWeight.Bold,
                    ),
                    color = Color(0xFFF7F4EF),
                )
                Spacer(Modifier.height(8.dp))
                Text(
                    text = "We don't listen, we feel.",
                    style = MaterialTheme.typography.titleMedium.copy(
                        fontStyle = FontStyle.Italic,
                    ),
                    color = Color(0xFFC2C2C1),
                )
            }
        }
    }
}

@Composable
fun LetsVibeLogoMark(
    sizeDp: Int = 40,
    modifier: Modifier = Modifier,
) {
    val scale = sizeDp / 92f
    Box(
        modifier = modifier
            .size(sizeDp.dp)
            .clip(CircleShape)
            .background(
                Brush.linearGradient(
                    colors = listOf(
                        Color(0xFFE66121),
                        Color(0xFFE64468),
                        Color(0xFFFD429C),
                    )
                )
            ),
        contentAlignment = Alignment.Center,
    ) {
        Row(
            horizontalArrangement = Arrangement.spacedBy((5f * scale).dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            val barHeights = listOf(18f, 34f, 44f, 24f)
            barHeights.forEach { h ->
                Box(
                    modifier = Modifier
                        .width((7f * scale).dp)
                        .height((h * scale).dp)
                        .clip(RoundedCornerShape(999.dp))
                        .background(Color(0xFFF7F4EF)),
                )
            }
        }
    }
}
