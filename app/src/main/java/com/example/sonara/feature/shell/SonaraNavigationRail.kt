package com.example.sonara.feature.shell

import androidx.compose.animation.Crossfade
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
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
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.example.sonara.core.ui.haptics.LocalSonaraHaptics
import com.example.sonara.core.ui.motion.LocalReduceMotion
import com.example.sonara.core.ui.theme.SonaraTheme

/**
 * SonaraNavigationRail — Tablet / Wide Screen adaptive navigation rail.
 */
fun isCompactRailHeight(height: androidx.compose.ui.unit.Dp): Boolean = height < 440.dp

@Composable
fun SonaraNavigationRail(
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

    BoxWithConstraints(
        modifier = modifier
            .fillMaxHeight()
            .background(materials.navigation)
            .windowInsetsPadding(
                WindowInsets.safeDrawing.only(
                    WindowInsetsSides.Start + WindowInsetsSides.Top + WindowInsetsSides.Bottom
                )
            )
            .width(80.dp)
    ) {
        val isCompactHeight = isCompactRailHeight(maxHeight)
        val scrollState = rememberScrollState()

        Column(
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(scrollState)
                .padding(vertical = if (isCompactHeight) 8.dp else dimensions.spaceLg),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Text(
                text = "Sonara",
                style = if (isCompactHeight) typography.sectionTitle else typography.screenTitle,
                color = colors.accent
            )

            Spacer(modifier = Modifier.height(if (isCompactHeight) 8.dp else dimensions.space2Xl))

            NavigationDestination.items.forEach { item ->
                val isSelected = currentRoute == item.route
                val localizedTitle = stringResource(item.titleResId)
                val displayIcon = if (isSelected) item.selectedIcon else item.icon

                val animatedContentColor by animateColorAsState(
                    targetValue = if (isSelected) colors.accent else colors.secondaryText,
                    animationSpec = tween(durationMillis = if (reduceMotion) 0 else NAV_COLOR_TRANSITION_MS),
                    label = "RailContentColor"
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
                    label = "RailPillAlpha"
                )

                Column(
                    modifier = Modifier
                        .padding(vertical = if (isCompactHeight) 3.dp else dimensions.spaceSm)
                    .semantics { selected = isSelected }
                    .clickable(
                        interactionSource = remember { MutableInteractionSource() },
                        indication = ripple(bounded = false, radius = 28.dp),
                        role = Role.Tab,
                        onClick = {
                            if (!isSelected) {
                                haptics.performTick()
                            }
                            onNavigate(item)
                        }
                    ),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(14.dp))
                        .background(colors.accent.copy(alpha = 0.10f * pillAlpha))
                        .padding(horizontal = 16.dp, vertical = 6.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Crossfade(
                        targetState = displayIcon,
                        animationSpec = tween(durationMillis = if (reduceMotion) 0 else NAV_ICON_CROSSFADE_MS),
                        label = "RailIconCrossfade"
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
                    style = typography.navigationLabel,
                    color = animatedContentColor
                )
            }
        }
    }
    }
}