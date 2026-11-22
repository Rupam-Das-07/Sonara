package com.example.sonara.feature.settings.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.sonara.R
import com.example.sonara.core.ui.components.PhosphorIcons
import com.example.sonara.core.ui.theme.DynamicColorProvider
import com.example.sonara.core.ui.theme.SonaraColors
import com.example.sonara.core.ui.theme.SonaraPalettePresets
import com.example.sonara.core.ui.theme.SonaraTheme
import com.example.sonara.domain.model.ColorPalette

/**
 * Returns the localized string resource for a given [ColorPalette] display name.
 */
fun getPaletteDisplayNameRes(palette: ColorPalette): Int {
    return when (palette) {
        ColorPalette.SONARA_CLASSIC -> R.string.palette_sonara_classic
        ColorPalette.OCEAN_BLUE -> R.string.palette_ocean_blue
        ColorPalette.ROSE -> R.string.palette_rose
        ColorPalette.FOREST_GREEN -> R.string.palette_forest_green
        ColorPalette.LAVENDER -> R.string.palette_lavender
        ColorPalette.MIDNIGHT -> R.string.palette_midnight
        ColorPalette.AMOLED_BLACK -> R.string.palette_amoled_black
        ColorPalette.DYNAMIC_WALLPAPER -> R.string.palette_dynamic_wallpaper
        ColorPalette.PEACH_SUNSET -> R.string.palette_peach_sunset
        ColorPalette.BURGUNDY -> R.string.palette_burgundy
        ColorPalette.ARCTIC_TEAL -> R.string.palette_arctic_teal
        ColorPalette.MOCHA -> R.string.palette_mocha
        ColorPalette.GOLDEN_HOUR -> R.string.palette_golden_hour
        ColorPalette.CHERRY_COLA -> R.string.palette_cherry_cola
        ColorPalette.CITRUS_GROVE -> R.string.palette_citrus_grove
        ColorPalette.AURORA_BOREALIS -> R.string.palette_aurora_borealis
    }
}

/**
 * Returns the localized string resource for a given [ColorPalette] short description.
 */
fun getPaletteDescriptionRes(palette: ColorPalette): Int {
    return when (palette) {
        ColorPalette.SONARA_CLASSIC -> R.string.palette_sonara_classic_desc
        ColorPalette.OCEAN_BLUE -> R.string.palette_ocean_blue_desc
        ColorPalette.ROSE -> R.string.palette_rose_desc
        ColorPalette.FOREST_GREEN -> R.string.palette_forest_green_desc
        ColorPalette.LAVENDER -> R.string.palette_lavender_desc
        ColorPalette.MIDNIGHT -> R.string.palette_midnight_desc
        ColorPalette.AMOLED_BLACK -> R.string.palette_amoled_black_desc
        ColorPalette.DYNAMIC_WALLPAPER -> R.string.palette_dynamic_wallpaper_desc
        ColorPalette.PEACH_SUNSET -> R.string.palette_peach_sunset_desc
        ColorPalette.BURGUNDY -> R.string.palette_burgundy_desc
        ColorPalette.ARCTIC_TEAL -> R.string.palette_arctic_teal_desc
        ColorPalette.MOCHA -> R.string.palette_mocha_desc
        ColorPalette.GOLDEN_HOUR -> R.string.palette_golden_hour_desc
        ColorPalette.CHERRY_COLA -> R.string.palette_cherry_cola_desc
        ColorPalette.CITRUS_GROVE -> R.string.palette_citrus_grove_desc
        ColorPalette.AURORA_BOREALIS -> R.string.palette_aurora_borealis_desc
    }
}

/**
 * Calculates responsive column count based on available content width inside the palette selection dialog.
 * - Standard phones and wider (available width >= 240.dp): Retains the preferred 4-column presentation.
 * - Narrow windows / compact split screen (180.dp <= width < 240.dp): Adapts to 3 columns to prevent clipping.
 * - Ultra-narrow viewports (width < 180.dp): Adapts to 2 columns for optimal touch target and label legibility.
 */
fun calculatePaletteGridColumnCount(availableWidthDp: Float): Int = when {
    availableWidthDp < 180f -> 2
    availableWidthDp < 240f -> 3
    else -> 4
}

/**
 * Modal selection dialog displaying all 16 curated Sonara colour palettes in an adaptive 4-column grid.
 *
 * Each option renders a segmented circular preview illustrating the coordinated:
 * [Background (top-left) | Surface (top-right) | Accent (bottom-right) | AccentSoft (bottom-left)] tokens.
 *
 * Previews respect the application's currently resolved Dark/Light mode and update
 * immediately when the system theme changes.
 */
@Composable
fun ColorPaletteSelectorDialog(
    currentPalette: ColorPalette,
    onSelect: (ColorPalette) -> Unit,
    onDismiss: () -> Unit
) {
    val colors = SonaraTheme.colors
    val typography = SonaraTheme.typography
    val configuration = LocalConfiguration.current
    val maxListHeight = (configuration.screenHeightDp.dp - 140.dp).coerceIn(200.dp, 520.dp)

    AlertDialog(
        onDismissRequest = onDismiss,
        modifier = Modifier.widthIn(max = 480.dp),
        containerColor = colors.surface,
        shape = RoundedCornerShape(16.dp),
        title = {
            Text(
                text = stringResource(R.string.setting_color_palette),
                style = typography.cardTitle,
                color = colors.primaryText
            )
        },
        text = {
            BoxWithConstraints(modifier = Modifier.fillMaxWidth()) {
                val columnCount = calculatePaletteGridColumnCount(maxWidth.value)
                LazyVerticalGrid(
                    columns = GridCells.Fixed(columnCount),
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(max = maxListHeight),
                    contentPadding = PaddingValues(vertical = 4.dp),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    items(ColorPalette.entries, key = { it.name }) { palette ->
                        PaletteGridItem(
                            palette = palette,
                            isSelected = currentPalette == palette,
                            onSelect = { onSelect(palette) }
                        )
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) {
                Text(
                    text = stringResource(R.string.action_close),
                    color = colors.accent,
                    style = typography.buttonLabel
                )
            }
        }
    )
}

/**
 * Grid item representing a single selectable palette.
 * Displays a segmented circular color preview on top with the palette name directly underneath.
 */
@Composable
fun PaletteGridItem(
    palette: ColorPalette,
    isSelected: Boolean,
    onSelect: () -> Unit,
    modifier: Modifier = Modifier
) {
    val colors = SonaraTheme.colors
    val typography = SonaraTheme.typography
    val isDynamic = palette == ColorPalette.DYNAMIC_WALLPAPER
    val isDynamicSupported = isDynamic && DynamicColorProvider.isDynamicColorAvailable()

    Column(
        modifier = modifier
            .clip(RoundedCornerShape(12.dp))
            .clickable(onClick = onSelect)
            .padding(horizontal = 2.dp, vertical = 6.dp)
            .semantics {
                role = Role.RadioButton
                this.selected = isSelected
            },
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        SegmentedPaletteCircle(
            palette = palette,
            isSelected = isSelected
        )

        Text(
            text = stringResource(getPaletteDisplayNameRes(palette)),
            style = typography.caption.copy(
                fontSize = 11.sp,
                lineHeight = 13.sp,
                fontWeight = if (isSelected) FontWeight.SemiBold else FontWeight.Normal
            ),
            color = if (isSelected) colors.accent else colors.primaryText,
            textAlign = TextAlign.Center,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.fillMaxWidth()
        )

        if (isDynamic && !isDynamicSupported) {
            Text(
                text = stringResource(R.string.palette_dynamic_wallpaper_unsupported),
                style = typography.caption.copy(fontSize = 9.sp, lineHeight = 10.sp),
                color = colors.warning,
                textAlign = TextAlign.Center,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

/**
 * Segmented circular preview card for an individual [ColorPalette].
 *
 * Draws 4 quadrants representing:
 * - Top-Left (180°..270°): Canvas / Background
 * - Top-Right (270°..360°): Elevated Surface
 * - Bottom-Right (0°..90°): Accent
 * - Bottom-Left (90°..180°): AccentSoft
 *
 * When selected, an outer accent ring and a central checkmark badge are displayed.
 */
@Composable
fun SegmentedPaletteCircle(
    palette: ColorPalette,
    isSelected: Boolean,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val colors = SonaraTheme.colors
    val isDark = colors.isDark

    val previewColors = remember(palette, isDark, context) {
        SonaraPalettePresets.colorsFor(palette, isDark, context)
    }

    val outerSize = 52.dp
    val circleSize = 42.dp

    Box(
        modifier = modifier
            .size(outerSize)
            .then(
                if (isSelected) {
                    Modifier.border(2.dp, colors.accent, CircleShape)
                } else {
                    Modifier
                }
            ),
        contentAlignment = Alignment.Center
    ) {
        Canvas(
            modifier = Modifier
                .size(circleSize)
                .clip(CircleShape)
        ) {
            val diameter = size.minDimension
            val radius = diameter / 2f

            // Top-Left: Background (180° to 270°)
            drawArc(
                color = previewColors.background,
                startAngle = 180f,
                sweepAngle = 90f,
                useCenter = true
            )
            // Top-Right: Surface (270° to 360°)
            drawArc(
                color = previewColors.surface,
                startAngle = 270f,
                sweepAngle = 90f,
                useCenter = true
            )
            // Bottom-Right: Accent (0° to 90°)
            drawArc(
                color = previewColors.accent,
                startAngle = 0f,
                sweepAngle = 90f,
                useCenter = true
            )
            // Bottom-Left: AccentSoft (90° to 180°)
            drawArc(
                color = previewColors.accentSoft,
                startAngle = 90f,
                sweepAngle = 90f,
                useCenter = true
            )

            // Inner dividing cross lines for crisp segment boundaries
            val dividerStroke = 1.dp.toPx()
            val dividerColor = colors.divider.copy(alpha = 0.5f)
            // Horizontal split line
            drawLine(
                color = dividerColor,
                start = Offset(0f, radius),
                end = Offset(diameter, radius),
                strokeWidth = dividerStroke
            )
            // Vertical split line
            drawLine(
                color = dividerColor,
                start = Offset(radius, 0f),
                end = Offset(radius, diameter),
                strokeWidth = dividerStroke
            )

            // Hairline perimeter boundary stroke
            drawCircle(
                color = colors.divider.copy(alpha = 0.6f),
                radius = radius - dividerStroke / 2f,
                style = Stroke(width = dividerStroke)
            )
        }

        if (isSelected) {
            Box(
                modifier = Modifier
                    .size(18.dp)
                    .background(colors.accent, CircleShape)
                    .border(1.5.dp, colors.surface, CircleShape),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = PhosphorIcons.Check,
                    contentDescription = null,
                    tint = colors.onAccent,
                    modifier = Modifier.size(11.dp)
                )
            }
        }
    }
}

/**
 * Compact horizontal swatch pill illustrating the coordinated:
 * [Background / Canvas | Surface | Accent | Primary Text] tokens.
 * Retained for backward compatibility.
 */
@Composable
fun PaletteSwatchPill(
    colors: SonaraColors,
    modifier: Modifier = Modifier
) {
    val pillShape = RoundedCornerShape(8.dp)
    Row(
        modifier = modifier
            .size(width = 52.dp, height = 30.dp)
            .clip(pillShape)
            .border(0.75.dp, SonaraTheme.colors.divider, pillShape)
    ) {
        // Canvas / Background
        Box(
            modifier = Modifier
                .weight(1f)
                .fillMaxHeight()
                .background(colors.background)
        )
        // Surface
        Box(
            modifier = Modifier
                .weight(1f)
                .fillMaxHeight()
                .background(colors.surface)
        )
        // Accent
        Box(
            modifier = Modifier
                .weight(1f)
                .fillMaxHeight()
                .background(colors.accent)
        )
        // Primary Text
        Box(
            modifier = Modifier
                .weight(1f)
                .fillMaxHeight()
                .background(colors.primaryText)
        )
    }
}
