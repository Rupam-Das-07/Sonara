package com.example.sonara.feature.shell

import androidx.compose.animation.Crossfade
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.material3.ripple
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.unit.dp
import com.example.sonara.core.ui.haptics.LocalSonaraHaptics
import com.example.sonara.core.ui.motion.LocalReduceMotion
import com.example.sonara.core.ui.theme.SonaraTheme

// Navigation tab motion constants (shared across bottom nav and rail)
internal const val NAV_SELECTION_REST_SCALE = 1.0f
internal const val NAV_SELECTION_DEFLECTION_SCALE = 0.88f
internal const val NAV_SELECTION_SPRING_DAMPING = 0.6f
internal const val NAV_SELECTION_SPRING_STIFFNESS = 600f
internal const val NAV_COLOR_TRANSITION_MS = 180
internal const val NAV_ICON_CROSSFADE_MS = 150

/**
 * Bottom Navigation Bar with Phosphor Icons and localized labels.
 */
@Composable
fun SonaraBottomNavBar(
    currentRoute: String,
    onNavigate: (NavigationDestination) -> Unit,
    modifier: Modifier = Modifier
) {
    val colors = SonaraTheme.colors
    val materials = SonaraTheme.materials
    val typography = SonaraTheme.typography
    val dimensions = SonaraTheme.dimensions
    val haptics = LocalSonaraHaptics.current
    val reduceMotion = LocalReduceMotion.current

    val capsuleShape = RoundedCornerShape(28.dp)
    val isDark = colors.isDark
    val capsuleBorder = colors.divider
    val shadowSpot = if (isDark) Color.Black.copy(alpha = 0.45f) else Color.Black.copy(alpha = 0.16f)
    val shadowAmbient = if (isDark) Color.Black.copy(alpha = 0.25f) else Color.Black.copy(alpha = 0.08f)

    Column(
        modifier = modifier
            .fillMaxWidth()
            .windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Horizontal + WindowInsetsSides.Bottom))
            .padding(horizontal = dimensions.spaceLg, vertical = dimensions.spaceSm)
            .shadow(
                elevation = 12.dp,
                shape = capsuleShape,
                clip = false,
                spotColor = shadowSpot,
                ambientColor = shadowAmbient
            )
            .clip(capsuleShape)
            .background(materials.navigation)
            .border(
                width = 1.dp,
                color = capsuleBorder,
                shape = capsuleShape
            )
            .testTag("floating-navigation")
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(vertical = dimensions.spaceXs),
            horizontalArrangement = Arrangement.SpaceAround,
            verticalAlignment = Alignment.CenterVertically
        ) {
            NavigationDestination.items.forEach { item ->
                val isSelected = currentRoute == item.route
                val localizedTitle = stringResource(item.titleResId)
                val displayIcon = if (isSelected) item.selectedIcon else item.icon

                val animatedContentColor by animateColorAsState(
                    targetValue = if (isSelected) colors.accent else colors.secondaryText,
                    animationSpec = tween(durationMillis = if (reduceMotion) 0 else NAV_COLOR_TRANSITION_MS),
                    label = "NavContentColor"
                )

                val iconScale = remember { Animatable(NAV_SELECTION_REST_SCALE) }
                LaunchedEffect(isSelected) {
                    if (isSelected && !reduceMotion) {
                        iconScale.snapTo(NAV_SELECTION_DEFLECTION_SCALE)
                        iconScale.animateTo(
                            targetValue = NAV_SELECTION_REST_SCALE,
                            animationSpec = spring(
                                dampingRatio = NAV_SELECTION_SPRING_DAMPING,
                                stiffness = NAV_SELECTION_SPRING_STIFFNESS
                            )
                        )
                    } else {
                        iconScale.snapTo(NAV_SELECTION_REST_SCALE)
                    }
                }

                val pillAlpha by animateFloatAsState(
                    targetValue = if (isSelected) 1f else 0f,
                    animationSpec = tween(durationMillis = if (reduceMotion) 0 else NAV_COLOR_TRANSITION_MS),
                    label = "NavPillAlpha"
                )

                Column(
                    modifier = Modifier
                        .weight(1f)
                        .semantics { selected = isSelected }
                        .clickable(
                            interactionSource = remember { MutableInteractionSource() },
                            indication = ripple(bounded = false, radius = 24.dp),
                            role = Role.Tab,
                            onClick = {
                                if (!isSelected) {
                                    haptics.performTick()
                                }
                                onNavigate(item)
                            }
                        )
                        .padding(vertical = dimensions.spaceXs),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(2.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(14.dp))
                            .background(colors.accent.copy(alpha = 0.10f * pillAlpha))
                            .padding(horizontal = 12.dp, vertical = 2.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Crossfade(
                            targetState = displayIcon,
                            animationSpec = tween(durationMillis = if (reduceMotion) 0 else NAV_ICON_CROSSFADE_MS),
                            label = "NavIconCrossfade"
                        ) { icon ->
                            Icon(
                                imageVector = icon,
                                contentDescription = localizedTitle,
                                tint = animatedContentColor,
                                modifier = Modifier
                                    .size(24.dp)
                                    .graphicsLayer {
                                        scaleX = iconScale.value
                                        scaleY = iconScale.value
                                    }
                            )
                        }
                    }
                    Text(
                        text = localizedTitle,
                        style = typography.caption,
                        color = animatedContentColor
                    )
                }
            }
        }
    }
}
