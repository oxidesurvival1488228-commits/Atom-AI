package com.atomai

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.slideInVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

/**
 * SINGULARITY visual system: event-horizon darkness, stellar gold, tactile glass
 * and motion that communicates state rather than decorating it.
 */
object AtomDesignTokens {
    // Purposeful motion tokens inspired by Emil Kowalski's interaction principles.
    val MotionFastMs = 140
    val MotionStandardMs = 220
    val MotionDrawerMs = 320
    val EaseOut = CubicBezierEasing(0.23f, 1f, 0.32f, 1f)
    val EaseInOut = CubicBezierEasing(0.77f, 0f, 0.175f, 1f)

    // SINGULARITY identity: event-horizon black, warm stellar white, restrained gold.
    val Night = Color(0xFF050608)
    val NightElevated = Color(0xFF14171B)
    val NightRaised = Color(0xFF1C2025)
    val NightSurface = Color(0xFF0D1014)
    val Blue = Color(0xFFE4B86F)
    val Cyan = Color(0xFFF3E8D6)
    val Violet = Color(0xFF9A9184)
    val LightCanvas = Color(0xFFF4F1EA)
    val LightSurface = Color(0xFFFFFEFA)
    val LightRaised = Color(0xFFECE8DF)
    val LightAccent = Color(0xFFF7DED5)
    val OutlineDark = Color(0xFF39362F)
    val OutlineLight = Color(0xFFDDD7CB)

    val panelShape = RoundedCornerShape(26.dp)
    val cardShape = RoundedCornerShape(22.dp)
    val controlShape = RoundedCornerShape(16.dp)
}

@Composable
fun AtomPageHeader(
    title: String,
    subtitle: String,
    modifier: Modifier = Modifier,
    action: (@Composable () -> Unit)? = null
) {
    Row(
        modifier = modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Text(
                "SINGULARITY  /  WORKSPACE",
                style = MaterialTheme.typography.labelSmall,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.primary,
                letterSpacing = 1.8.sp
            )
            Text(
                title,
                style = MaterialTheme.typography.headlineSmall,
                fontWeight = FontWeight.SemiBold,
                color = MaterialTheme.colorScheme.onBackground,
                letterSpacing = (-0.35).sp
            )
            Text(
                subtitle,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                lineHeight = 19.sp
            )
        }
        if (action != null) action()
    }
}

@Composable
fun AtomPanel(
    modifier: Modifier = Modifier,
    content: @Composable () -> Unit
) {
    Surface(
        modifier = modifier.animateContentSize(),
        shape = AtomDesignTokens.panelShape,
        color = MaterialTheme.colorScheme.surface.copy(alpha = 0.64f),
        contentColor = MaterialTheme.colorScheme.onSurface,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.20f)),
        tonalElevation = 0.dp,
        shadowElevation = 8.dp
    ) {
        content()
    }
}

@Composable
fun AtomEntrance(
    modifier: Modifier = Modifier,
    content: @Composable () -> Unit
) {
    AnimatedVisibility(
        visible = true,
        modifier = modifier,
        enter = fadeIn(animationSpec = tween(320, easing = FastOutSlowInEasing)) +
            slideInVertically(animationSpec = tween(360, easing = FastOutSlowInEasing), initialOffsetY = { it / 18 })
    ) {
        content()
    }
}

@Composable
fun AtomSectionTitle(title: String, modifier: Modifier = Modifier) {
    Text(
        title,
        modifier = modifier,
        style = MaterialTheme.typography.titleMedium,
        fontWeight = FontWeight.SemiBold,
        color = MaterialTheme.colorScheme.onSurface
    )
}
