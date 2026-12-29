package com.myair.manager.ui.shell

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.myair.manager.ui.theme.CyanAccent
import com.myair.manager.ui.theme.TealPrimary
import dev.chrisbanes.haze.HazeState
import dev.chrisbanes.haze.HazeStyle
import dev.chrisbanes.haze.HazeTint
import dev.chrisbanes.haze.hazeEffect

/**
 * Premium Liquid Glass floating bottom navigation bar:
 * - Dynamic GPU backdrop blur of scrolling content underneath via Haze (Android 12+ RenderEffect,
 *   graceful translucent scrim fallback on Android 8-11).
 * - Soft feathered bottom atmospheric veil so the bar blends seamlessly with scrolled content.
 * - Single sliding liquid bubble indicator moving with an elastic spring animation.
 */
@Composable
fun LiquidGlassBottomBar(
    selectedTab: MainTab,
    onSelectTab: (MainTab) -> Unit,
    hazeState: HazeState,
    modifier: Modifier = Modifier
) {
    val isDark = MaterialTheme.colorScheme.background.luminance() < 0.5f
    val pillShape = RoundedCornerShape(32.dp)
    val tabs = MainTab.entries

    val baseBg = MaterialTheme.colorScheme.background

    val pillHazeStyle = remember(isDark) {
        HazeStyle(
            backgroundColor = if (isDark) Color(0xFF0E1B22) else Color(0xFFFFFFFF),
            tint = HazeTint(
                color = if (isDark) {
                    Color(0xFF102028).copy(alpha = 0.54f)
                } else {
                    Color.White.copy(alpha = 0.52f)
                }
            ),
            blurRadius = 22.dp,
            noiseFactor = 0.03f
        )
    }

    val surfaceSheen = if (isDark) {
        Brush.verticalGradient(
            colors = listOf(
                Color.White.copy(alpha = 0.14f),
                Color(0xFF06B6D4).copy(alpha = 0.05f),
                Color.White.copy(alpha = 0.04f)
            )
        )
    } else {
        Brush.verticalGradient(
            colors = listOf(
                Color.White.copy(alpha = 0.55f),
                Color(0xFF06B6D4).copy(alpha = 0.04f),
                Color(0xFF0D9488).copy(alpha = 0.06f)
            )
        )
    }

    val rimBorder = if (isDark) {
        Brush.verticalGradient(
            colors = listOf(
                Color.White.copy(alpha = 0.34f),
                Color(0xFF4DD0E1).copy(alpha = 0.18f),
                Color.White.copy(alpha = 0.10f)
            )
        )
    } else {
        Brush.verticalGradient(
            colors = listOf(
                Color.White.copy(alpha = 0.96f),
                Color(0xFF06B6D4).copy(alpha = 0.20f),
                Color(0xFF0D9488).copy(alpha = 0.18f)
            )
        )
    }

    val topSpecular = Brush.horizontalGradient(
        colors = listOf(
            Color.Transparent,
            Color.White.copy(alpha = if (isDark) 0.28f else 0.85f),
            Color.Transparent
        )
    )

    val shadowColor = if (isDark) {
        Color.Black.copy(alpha = 0.55f)
    } else {
        Color(0xFF0B3B4B).copy(alpha = 0.16f)
    }

    // Soft atmospheric bottom backdrop blending content into the floating glass bar
    Box(
        modifier = modifier
            .fillMaxWidth()
            .background(
                Brush.verticalGradient(
                    colors = listOf(
                        Color.Transparent,
                        baseBg.copy(alpha = if (isDark) 0.30f else 0.28f),
                        baseBg.copy(alpha = if (isDark) 0.62f else 0.58f)
                    )
                )
            )
            .navigationBarsPadding()
            .padding(horizontal = 16.dp, vertical = 12.dp),
        contentAlignment = Alignment.Center
    ) {
        // Outer floating frosted glass capsule
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(64.dp)
                .shadow(
                    elevation = 10.dp,
                    shape = pillShape,
                    ambientColor = shadowColor,
                    spotColor = shadowColor
                )
                .clip(pillShape)
                .hazeEffect(state = hazeState, style = pillHazeStyle)
                .background(surfaceSheen)
                .border(width = 0.9.dp, brush = rimBorder, shape = pillShape)
        ) {
            // Subtle upper specular reflection line
            Box(
                modifier = Modifier
                    .align(Alignment.TopCenter)
                    .fillMaxWidth(0.72f)
                    .padding(top = 1.dp)
                    .height(1.dp)
                    .background(topSpecular)
            )

            // Sliding elastic liquid bubble + 5 navigation items
            BoxWithConstraints(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(horizontal = 6.dp, vertical = 6.dp)
            ) {
                val tabWidth = maxWidth / tabs.size
                val targetIndex = tabs.indexOf(selectedTab).coerceAtLeast(0)

                val bubbleOffsetX by animateDpAsState(
                    targetValue = tabWidth * targetIndex,
                    animationSpec = spring(
                        dampingRatio = 0.72f,
                        stiffness = Spring.StiffnessMediumLow
                    ),
                    label = "liquidBubbleOffsetX"
                )

                val bubbleShape = RoundedCornerShape(26.dp)
                val bubbleFill = if (isDark) {
                    Brush.verticalGradient(
                        colors = listOf(
                            CyanAccent.copy(alpha = 0.28f),
                            TealPrimary.copy(alpha = 0.20f)
                        )
                    )
                } else {
                    Brush.verticalGradient(
                        colors = listOf(
                            Color.White.copy(alpha = 0.72f),
                            CyanAccent.copy(alpha = 0.16f),
                            TealPrimary.copy(alpha = 0.14f)
                        )
                    )
                }

                val bubbleRim = if (isDark) {
                    Brush.verticalGradient(
                        colors = listOf(
                            Color.White.copy(alpha = 0.30f),
                            CyanAccent.copy(alpha = 0.22f)
                        )
                    )
                } else {
                    Brush.verticalGradient(
                        colors = listOf(
                            Color.White.copy(alpha = 0.95f),
                            TealPrimary.copy(alpha = 0.22f)
                        )
                    )
                }

                // Single gliding active bubble indicator
                Box(
                    modifier = Modifier
                        .offset(x = bubbleOffsetX)
                        .width(tabWidth)
                        .fillMaxHeight()
                        .shadow(
                            elevation = if (isDark) 4.dp else 3.dp,
                            shape = bubbleShape,
                            ambientColor = TealPrimary.copy(alpha = 0.20f),
                            spotColor = CyanAccent.copy(alpha = 0.22f)
                        )
                        .clip(bubbleShape)
                        .background(bubbleFill)
                        .border(width = 0.8.dp, brush = bubbleRim, shape = bubbleShape)
                )

                Row(
                    modifier = Modifier.fillMaxSize(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    tabs.forEach { tab ->
                        LiquidGlassNavItem(
                            tab = tab,
                            selected = selectedTab == tab,
                            isDark = isDark,
                            onClick = { onSelectTab(tab) },
                            modifier = Modifier
                                .weight(1f)
                                .fillMaxHeight()
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun LiquidGlassNavItem(
    tab: MainTab,
    selected: Boolean,
    isDark: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val iconScale by animateFloatAsState(
        targetValue = if (selected) 1.08f else 0.96f,
        animationSpec = spring(
            dampingRatio = 0.65f,
            stiffness = Spring.StiffnessMedium
        ),
        label = "navIconScale"
    )

    val contentColor by animateColorAsState(
        targetValue = if (selected) {
            if (isDark) Color(0xFF67E8F9) else Color(0xFF0A6C74)
        } else {
            MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = if (isDark) 0.78f else 0.82f)
        },
        animationSpec = tween(durationMillis = 220),
        label = "navContentColor"
    )

    val interactionSource = remember { MutableInteractionSource() }

    Column(
        modifier = modifier
            .clip(RoundedCornerShape(26.dp))
            .clickable(
                interactionSource = interactionSource,
                indication = null,
                onClick = onClick
            ),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center
    ) {
        Icon(
            imageVector = tab.icon,
            contentDescription = tab.label,
            tint = contentColor,
            modifier = Modifier
                .size(21.dp)
                .scale(iconScale)
        )
        Spacer(modifier = Modifier.height(2.dp))
        Text(
            text = tab.label,
            color = contentColor,
            fontSize = 10.sp,
            fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}
