package com.myair.manager.ui.common

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.myair.manager.ui.theme.CardShadowLight
import com.myair.manager.ui.theme.CyanAccent
import com.myair.manager.ui.theme.TealDeep
import com.myair.manager.ui.theme.TealPrimary

/**
 * Brand logo mark for Z-Link 8501: teal/emerald rounded square with a minimalist
 * interconnected "Z" signal wave glyph matching the adaptive launcher icon.
 */
@Composable
fun ZLinkLogoMark(
    size: Dp = 36.dp,
    modifier: Modifier = Modifier
) {
    val cornerRadius = size * 0.30f
    Box(
        modifier = modifier
            .size(size)
            .clip(RoundedCornerShape(cornerRadius))
            .background(
                Brush.linearGradient(
                    colors = listOf(Color(0xFF0A5F66), TealPrimary, CyanAccent)
                )
            ),
        contentAlignment = Alignment.Center
    ) {
        Canvas(modifier = Modifier.fillMaxSize().padding(size * 0.16f)) {
            val w = this.size.width
            val h = this.size.height
            val strokeWidth = (w * 0.13f).coerceAtLeast(2.2f)

            // Minimalist "Z" signal link line
            val zPath = Path().apply {
                moveTo(w * 0.14f, h * 0.34f)
                lineTo(w * 0.84f, h * 0.34f)
                lineTo(w * 0.16f, h * 0.84f)
                lineTo(w * 0.86f, h * 0.84f)
            }
            drawPath(
                path = zPath,
                color = Color.White,
                style = Stroke(
                    width = strokeWidth,
                    cap = StrokeCap.Round,
                    join = StrokeJoin.Round
                )
            )

            // Interconnected node dots
            drawCircle(
                color = Color.White,
                radius = strokeWidth * 0.62f,
                center = Offset(w * 0.14f, h * 0.34f)
            )
            drawCircle(
                color = Color(0xFFA7F3D0),
                radius = strokeWidth * 0.62f,
                center = Offset(w * 0.84f, h * 0.34f)
            )
            drawCircle(
                color = Color.White,
                radius = strokeWidth * 0.62f,
                center = Offset(w * 0.86f, h * 0.84f)
            )

            // Subtle signal arc above the Z
            val arcPath = Path().apply {
                moveTo(w * 0.56f, h * 0.16f)
                quadraticTo(w * 0.72f, h * 0.04f, w * 0.88f, h * 0.16f)
            }
            drawPath(
                path = arcPath,
                color = Color(0xFFCCFBF1),
                style = Stroke(
                    width = (strokeWidth * 0.55f).coerceAtLeast(1.4f),
                    cap = StrokeCap.Round
                )
            )
        }
    }
}

/**
 * Consistent Modern Network Dashboard card: rounded corners, crisp hairline border,
 * and subtle thin shadow adapting to light & dark modes.
 */
@Composable
fun ModernCard(
    modifier: Modifier = Modifier,
    cornerRadius: Dp = 22.dp,
    contentPadding: Dp = 18.dp,
    onClick: (() -> Unit)? = null,
    content: @Composable ColumnScope.() -> Unit
) {
    val isDark = MaterialTheme.colorScheme.background.luminance() < 0.5f
    val shape = RoundedCornerShape(cornerRadius)
    val borderColor = if (isDark) {
        Color.White.copy(alpha = 0.06f)
    } else {
        MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f)
    }

    val containerModifier = modifier.fillMaxWidth()

    if (onClick != null) {
        Surface(
            onClick = onClick,
            shape = shape,
            color = MaterialTheme.colorScheme.surfaceContainer,
            border = BorderStroke(0.8.dp, borderColor),
            modifier = containerModifier
        ) {
            Column(
                modifier = Modifier.padding(contentPadding),
                verticalArrangement = Arrangement.spacedBy(12.dp),
                content = content
            )
        }
    } else {
        Surface(
            shape = shape,
            color = MaterialTheme.colorScheme.surfaceContainer,
            border = BorderStroke(0.8.dp, borderColor),
            modifier = containerModifier
        ) {
            Column(
                modifier = Modifier.padding(contentPadding),
                verticalArrangement = Arrangement.spacedBy(12.dp),
                content = content
            )
        }
    }
}

@Composable
fun SectionHeader(
    icon: ImageVector,
    title: String,
    subtitle: String? = null,
    trailing: (@Composable () -> Unit)? = null
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp),
            modifier = Modifier.weight(1f)
        ) {
            Surface(
                shape = RoundedCornerShape(12.dp),
                color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.7f),
                modifier = Modifier.size(36.dp)
            ) {
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.padding(8.dp)
                )
            }
            Column {
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onSurface
                )
                if (!subtitle.isNullOrBlank()) {
                    Text(
                        text = subtitle,
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        }
        trailing?.invoke()
    }
}

@Composable
fun GradientProgressBar(
    progress: Float,
    colors: List<Color>,
    trackColor: Color = MaterialTheme.colorScheme.surfaceVariant,
    height: Dp = 8.dp,
    modifier: Modifier = Modifier
) {
    val clamped = progress.coerceIn(0f, 1f)
    val shape = RoundedCornerShape(999.dp)
    Box(
        modifier = modifier
            .fillMaxWidth()
            .height(height)
            .clip(shape)
            .background(trackColor)
    ) {
        if (clamped > 0f) {
            Box(
                modifier = Modifier
                    .fillMaxWidth(clamped)
                    .fillMaxHeight()
                    .clip(shape)
                    .background(Brush.horizontalGradient(colors))
            )
        }
    }
}
