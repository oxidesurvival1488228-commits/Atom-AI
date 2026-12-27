package com.atomai

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.delay
import kotlin.math.cos
import kotlin.math.sin

private val SingularityVoid = Color(0xFF030405)
private val SingularityGold = Color(0xFFE7BD78)
private val SingularityWhite = Color(0xFFFFEBD0)

@Composable
fun SingularityBlackHole(modifier: Modifier = Modifier, active: Boolean = false) {
    val transition = rememberInfiniteTransition(label = "singularity-accretion")
    val rotation by transition.animateFloat(
        initialValue = 0f,
        targetValue = 360f,
        animationSpec = infiniteRepeatable(
            animation = tween(if (active) 2600 else 7800, easing = LinearEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "accretion-rotation"
    )
    val pulse by transition.animateFloat(
        initialValue = 0.88f,
        targetValue = 1.08f,
        animationSpec = infiniteRepeatable(
            animation = tween(2100, easing = androidx.compose.animation.core.FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "event-horizon-pulse"
    )

    Canvas(modifier = modifier) {
        val center = Offset(size.width * 0.5f, size.height * 0.5f)
        val radius = size.minDimension * 0.19f
        val diskWidth = radius * 3.9f
        val diskHeight = radius * 1.14f
        drawCircle(
            brush = Brush.radialGradient(
                colors = listOf(SingularityGold.copy(alpha = 0.22f * pulse), Color(0xFF9D5E2E).copy(alpha = 0.08f), Color.Transparent),
                center = center,
                radius = radius * 3.8f
            ),
            radius = radius * 3.8f,
            center = center
        )
        rotate(rotation, center) {
            drawOval(
                brush = Brush.sweepGradient(
                    colors = listOf(
                        Color(0xFF7C3D1D).copy(alpha = 0.16f),
                        SingularityGold.copy(alpha = 0.98f),
                        SingularityWhite,
                        Color(0xFFB66A36).copy(alpha = 0.9f),
                        Color(0xFF6D321C).copy(alpha = 0.18f)
                    ),
                    center = center
                ),
                topLeft = Offset(center.x - diskWidth / 2f, center.y - diskHeight / 2f),
                size = Size(diskWidth, diskHeight),
                style = Stroke(width = radius * 0.30f, cap = StrokeCap.Round)
            )
            drawArc(
                brush = Brush.linearGradient(listOf(Color.Transparent, SingularityWhite, SingularityGold, Color.Transparent)),
                startAngle = 188f,
                sweepAngle = 164f,
                useCenter = false,
                topLeft = Offset(center.x - diskWidth / 2.2f, center.y - diskHeight / 2.2f),
                size = Size(diskWidth / 1.1f, diskHeight / 1.1f),
                style = Stroke(width = radius * 0.075f, cap = StrokeCap.Round)
            )
        }
        drawCircle(
            brush = Brush.radialGradient(
                colors = listOf(Color(0xFF101114), Color(0xFF020203), Color.Black),
                center = Offset(center.x - radius * 0.18f, center.y - radius * 0.2f),
                radius = radius * 1.35f
            ),
            radius = radius * 0.91f,
            center = center
        )
        drawCircle(
            color = SingularityGold.copy(alpha = 0.48f),
            radius = radius * 0.93f,
            center = center,
            style = Stroke(width = radius * 0.025f)
        )
    }
}

@Composable
fun SingularityIntro(onFinished: () -> Unit) {
    LaunchedEffect(Unit) {
        delay(2650)
        onFinished()
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(
                Brush.verticalGradient(
                    listOf(Color(0xFF020304), Color(0xFF08090B), Color(0xFF020304))
                )
            )
            .clickable(onClick = onFinished),
        contentAlignment = Alignment.Center
    ) {
        Canvas(Modifier.fillMaxSize()) {
            val stars = listOf(
                0.08f to 0.15f, 0.18f to 0.28f, 0.83f to 0.13f, 0.91f to 0.31f,
                0.12f to 0.68f, 0.78f to 0.76f, 0.90f to 0.62f, 0.28f to 0.84f,
                0.62f to 0.18f, 0.42f to 0.10f, 0.05f to 0.48f, 0.95f to 0.88f
            )
            stars.forEachIndexed { index, point ->
                drawCircle(
                    color = if (index % 3 == 0) SingularityGold.copy(alpha = 0.62f) else Color.White.copy(alpha = 0.34f),
                    radius = if (index % 4 == 0) 2.1.dp.toPx() else 1.1.dp.toPx(),
                    center = Offset(size.width * point.first, size.height * point.second)
                )
            }
            val glowCenter = Offset(size.width * 0.5f, size.height * 0.42f)
            drawCircle(
                brush = Brush.radialGradient(
                    listOf(Color(0xFF8A4C24).copy(alpha = 0.13f), Color.Transparent),
                    center = glowCenter,
                    radius = size.minDimension * 0.64f
                ),
                radius = size.minDimension * 0.64f,
                center = glowCenter
            )
        }
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center
        ) {
            SingularityBlackHole(Modifier.size(300.dp), active = true)
            Spacer(Modifier.height(22.dp))
            Text(
                "SINGULARITY",
                color = Color(0xFFF4EDE2),
                fontSize = 25.sp,
                fontWeight = FontWeight.Light,
                letterSpacing = 6.sp
            )
            Spacer(Modifier.height(9.dp))
            Text(
                "BEYOND THE EVENT HORIZON",
                color = SingularityGold.copy(alpha = 0.76f),
                fontSize = 9.sp,
                letterSpacing = 2.8.sp,
                textAlign = TextAlign.Center
            )
            Spacer(Modifier.height(38.dp))
            Text(
                "КОСНИТЕСЬ, ЧТОБЫ ПРОДОЛЖИТЬ",
                color = Color.White.copy(alpha = 0.42f),
                fontSize = 9.sp,
                letterSpacing = 1.8.sp
            )
        }
    }
}
