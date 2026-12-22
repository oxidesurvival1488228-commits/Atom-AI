package com.atomai

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateContentSize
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

/**
 * Atom's native design language: quiet contrast, deliberate spacing, soft surfaces
 * and motion that communicates state rather than decorating it.
 */
object AtomDesignTokens {
    val Night = Color(0xFF080D16)
    val NightElevated = Color(0xFF142033)
    val NightRaised = Color(0xFF1A2A40)
    val NightSurface = Color(0xFF111B2A)
    val Blue = Color(0xFF63A7FF)
    val Cyan = Color(0xFF67E1E8)
    val Violet = Color(0xFF9B8CFF)
    val LightCanvas = Color(0xFFF3F7FC)
    val LightSurface = Color(0xFFFFFFFF)
    val LightRaised = Color(0xFFF8FAFE)
    val LightAccent = Color(0xFFEAF2FF)
    val OutlineDark = Color(0xFF26364B)
    val OutlineLight = Color(0xFFDCE5F0)

    val panelShape = RoundedCornerShape(24.dp)
    val cardShape = RoundedCornerShape(20.dp)
    val controlShape = RoundedCornerShape(14.dp)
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
        Column(modifier = Modifier.weight(1f)) {
            Text(
                title,
                style = MaterialTheme.typography.headlineSmall,
                fontWeight = FontWeight.SemiBold,
                color = MaterialTheme.colorScheme.onBackground
            )
            Spacer(Modifier.height(4.dp))
            Text(
                subtitle,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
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
    val outline = if (MaterialTheme.colorScheme.background.red < 0.2f) {
        AtomDesignTokens.OutlineDark
    } else {
        AtomDesignTokens.OutlineLight
    }
    Surface(
        modifier = modifier.animateContentSize(),
        shape = AtomDesignTokens.panelShape,
        color = MaterialTheme.colorScheme.surface.copy(alpha = 0.94f),
        contentColor = MaterialTheme.colorScheme.onSurface,
        border = BorderStroke(1.dp, outline.copy(alpha = 0.72f)),
        tonalElevation = 1.dp,
        shadowElevation = 2.dp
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
