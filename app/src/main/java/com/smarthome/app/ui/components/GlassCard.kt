package com.smarthome.app.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

/**
 * Glassmorphism-inspired card that explicitly provides [MaterialTheme.colorScheme.onSurface]
 * as [LocalContentColor] so child Text/Icons NEVER fall back to black on dark surfaces.
 */
@Composable
fun GlassCard(
    modifier: Modifier = Modifier,
    accentColor: Color = MaterialTheme.colorScheme.primary,
    glowing: Boolean = false,
    cornerRadius: Dp = 20.dp,
    contentPadding: Dp = 16.dp,
    onClick: (() -> Unit)? = null,
    content: @Composable BoxScope.() -> Unit
) {
    val shape = RoundedCornerShape(cornerRadius)
    val surfaceColor = MaterialTheme.colorScheme.surface
    val surfaceHigh = MaterialTheme.colorScheme.surfaceVariant
    val outlineColor = MaterialTheme.colorScheme.outline

    val bgBrush = if (glowing) {
        Brush.linearGradient(
            colors = listOf(
                accentColor.copy(alpha = 0.16f),
                surfaceColor.copy(alpha = 0.96f),
                surfaceHigh.copy(alpha = 0.90f)
            )
        )
    } else {
        Brush.linearGradient(
            colors = listOf(
                surfaceHigh.copy(alpha = 0.78f),
                surfaceColor.copy(alpha = 0.94f)
            )
        )
    }

    val borderBrush = if (glowing) {
        Brush.linearGradient(
            colors = listOf(
                accentColor.copy(alpha = 0.72f),
                accentColor.copy(alpha = 0.24f)
            )
        )
    } else {
        Brush.linearGradient(
            colors = listOf(
                outlineColor.copy(alpha = 0.9f),
                outlineColor.copy(alpha = 0.4f)
            )
        )
    }

    CompositionLocalProvider(
        LocalContentColor provides MaterialTheme.colorScheme.onSurface
    ) {
        Box(
            modifier = modifier
                .clip(shape)
                .background(bgBrush)
                .border(width = 1.dp, brush = borderBrush, shape = shape)
                .then(if (onClick != null) Modifier.clickable(onClick = onClick) else Modifier)
                .padding(contentPadding),
            content = content
        )
    }
}
