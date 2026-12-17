package com.pulselink.app.ui.screens

import androidx.compose.animation.core.*
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlin.math.PI
import kotlin.math.sin

@Composable
fun LoadingScreen(statusText: String = "PulseLink ulanmoqda...") {
    val infinite = rememberInfiniteTransition(label = "pulselink_loading")

    // Expanding radar rings
    val ring1 by infinite.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(2000, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "ring1"
    )
    val ring2 by infinite.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(2000, delayMillis = 650, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "ring2"
    )
    val ring3 by infinite.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(2000, delayMillis = 1300, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "ring3"
    )

    // Orb breathing scale
    val orbScale by infinite.animateFloat(
        initialValue = 0.94f,
        targetValue = 1.06f,
        animationSpec = infiniteRepeatable(
            animation = tween(1200, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "orbScale"
    )

    // Live animated pulse wave phase
    val wavePhase by infinite.animateFloat(
        initialValue = 0f,
        targetValue = (2f * PI).toFloat(),
        animationSpec = infiniteRepeatable(
            animation = tween(1400, easing = LinearEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "wavePhase"
    )

    // Bouncing dots phase
    val dotPhase by infinite.animateFloat(
        initialValue = 0f,
        targetValue = 3f,
        animationSpec = infiniteRepeatable(
            animation = tween(900, easing = LinearEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "dotPhase"
    )

    val bgBrush = Brush.verticalGradient(
        colors = listOf(
            Color(0xFF060A14),
            Color(0xFF0D1528),
            Color(0xFF080D1A)
        )
    )

    val cyan = Color(0xFF22D3EE)
    val indigo = Color(0xFF6366F1)
    val electricBlue = Color(0xFF3B82F6)

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(bgBrush),
        contentAlignment = Alignment.Center
    ) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center
        ) {
            Box(
                modifier = Modifier.size(220.dp),
                contentAlignment = Alignment.Center
            ) {
                // Concentric animated signal rings
                Canvas(modifier = Modifier.fillMaxSize()) {
                    val center = Offset(size.width / 2f, size.height / 2f)
                    val maxRadius = size.minDimension / 2f

                    listOf(ring1, ring2, ring3).forEachIndexed { idx, progress ->
                        val radius = 44.dp.toPx() + progress * (maxRadius - 44.dp.toPx())
                        val alpha = (1f - progress) * 0.45f
                        drawCircle(
                            color = (if (idx % 2 == 0) cyan else indigo).copy(alpha = alpha),
                            radius = radius,
                            center = center,
                            style = Stroke(width = 2.dp.toPx())
                        )
                    }

                    // Soft radial glow behind the center orb
                    drawCircle(
                        brush = Brush.radialGradient(
                            colors = listOf(
                                electricBlue.copy(alpha = 0.35f),
                                indigo.copy(alpha = 0.14f),
                                Color.Transparent
                            ),
                            center = center,
                            radius = 90.dp.toPx()
                        ),
                        radius = 90.dp.toPx(),
                        center = center
                    )
                }

                // Breathing center emblem with animated pulse waveform
                Box(
                    modifier = Modifier
                        .size(96.dp)
                        .scale(orbScale)
                        .clip(CircleShape)
                        .background(
                            Brush.linearGradient(
                                colors = listOf(Color(0xFF1E3A8A), Color(0xFF312E81), Color(0xFF0E7490))
                            )
                        ),
                    contentAlignment = Alignment.Center
                ) {
                    Canvas(modifier = Modifier.size(64.dp)) {
                        val midY = size.height / 2f
                        val width = size.width
                        val path = Path()
                        val steps = 40
                        for (i in 0..steps) {
                            val t = i.toFloat() / steps
                            val x = t * width
                            // Envelope keeps waveform smooth at edges and lively in the center
                            val env = sin(t * PI).toFloat()
                            val spike = when {
                                t in 0.38f..0.44f -> -size.height * 0.34f * sin(((t - 0.38f) / 0.06f) * PI).toFloat()
                                t in 0.44f..0.52f -> size.height * 0.38f * sin(((t - 0.44f) / 0.08f) * PI).toFloat()
                                t in 0.52f..0.60f -> -size.height * 0.22f * sin(((t - 0.52f) / 0.08f) * PI).toFloat()
                                else -> sin(t * 10f - wavePhase) * size.height * 0.06f * env
                            }
                            val y = midY + spike
                            if (i == 0) path.moveTo(x, y) else path.lineTo(x, y)
                        }

                        // Soft glow stroke
                        drawPath(
                            path = path,
                            brush = Brush.horizontalGradient(listOf(indigo, cyan, electricBlue)),
                            style = Stroke(
                                width = 7.dp.toPx(),
                                cap = StrokeCap.Round,
                                join = StrokeJoin.Round
                            ),
                            alpha = 0.28f
                        )
                        // Crisp foreground waveform stroke
                        drawPath(
                            path = path,
                            brush = Brush.horizontalGradient(listOf(Color(0xFF93C5FD), Color.White, cyan)),
                            style = Stroke(
                                width = 3.2.dp.toPx(),
                                cap = StrokeCap.Round,
                                join = StrokeJoin.Round
                            )
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.height(14.dp))

            Text(
                text = "PulseLink",
                fontSize = 30.sp,
                fontWeight = FontWeight.ExtraBold,
                letterSpacing = 0.8.sp,
                color = Color.White
            )

            Spacer(modifier = Modifier.height(8.dp))

            Text(
                text = statusText,
                fontSize = 14.sp,
                color = Color(0xFF94A3B8)
            )

            Spacer(modifier = Modifier.height(18.dp))

            // 3 smooth pulsing dots
            Row(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                for (i in 0..2) {
                    val distance = kotlin.math.abs(dotPhase - i)
                    val active = (1f - distance.coerceIn(0f, 1f))
                    Box(
                        modifier = Modifier
                            .size((7 + active * 4).dp)
                            .alpha(0.35f + active * 0.65f)
                            .clip(CircleShape)
                            .background(if (i == 1) cyan else electricBlue)
                    )
                }
            }
        }

        // Footer version hint
        Text(
            text = "Real-time Chat • HD Audio & Video",
            fontSize = 11.sp,
            color = Color(0xFF475569),
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .padding(bottom = 32.dp)
        )
    }
}
