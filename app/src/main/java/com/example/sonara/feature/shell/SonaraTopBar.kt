package com.example.sonara.feature.shell

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.material3.Icon
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.platform.testTag
import com.example.sonara.domain.model.ProfileIdentity
import com.example.sonara.feature.profile.ProfileAvatar
import com.example.sonara.R
import com.example.sonara.core.ui.components.PhosphorIcons
import com.example.sonara.core.ui.components.SonaraDivider
import com.example.sonara.core.ui.components.SonaraIconButton
import com.example.sonara.core.ui.components.SonaraIconButtonVariant
import com.example.sonara.core.ui.theme.SonaraTheme

/**
 * Top App Bar containing Sonara branding, section title, Back button (in Settings), Settings entry,
 * and quick Theme Toggle placed on the right side of the settings icon.
 * Opaque Surface ensuring clean native Android top-app-bar/content separation.
 */
@Composable
fun SonaraTopBar(
    currentTitle: String,
    onToggleTheme: () -> Unit = {},
    isSettings: Boolean = false,
    onOpenSettings: () -> Unit = {},
    onBack: () -> Unit = {},
    profileIdentity: ProfileIdentity? = null,
    onOpenProfile: (() -> Unit)? = null,
    backTitle: String? = null,
    modifier: Modifier = Modifier
) {
    val colors = SonaraTheme.colors
    val materials = SonaraTheme.materials
    val typography = SonaraTheme.typography
    val dimensions = SonaraTheme.dimensions
    val topInset = WindowInsets.statusBars.asPaddingValues().calculateTopPadding()

    Surface(
        color = materials.topBar,
        modifier = modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(top = topInset)
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = dimensions.spaceLg, vertical = dimensions.spaceSm),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                if (isSettings || backTitle != null) {
                    Row(
                        modifier = Modifier.weight(1f),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(dimensions.spaceSm)
                    ) {
                        SonaraIconButton(
                            onClick = onBack,
                            contentDescription = stringResource(com.example.sonara.R.string.profile_back),
                            variant = SonaraIconButtonVariant.Ghost
                        ) {
                            Icon(
                                imageVector = PhosphorIcons.ArrowLeft,
                                contentDescription = stringResource(com.example.sonara.R.string.profile_back),
                                tint = colors.primaryText,
                                modifier = Modifier.size(22.dp)
                            )
                        }
                        Text(
                            text = backTitle ?: stringResource(R.string.nav_settings),
                            style = if (backTitle == null) typography.display else typography.screenTitle,
                            maxLines = 1, overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f),
                            color = colors.primaryText
                        )
                    }
                } else {
                    Text(
                        text = "Sonara",
                        modifier = Modifier.weight(1f),
                        maxLines = 1, overflow = TextOverflow.Ellipsis,
                        style = typography.display,
                        color = colors.accent
                    )
                }

                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(dimensions.spaceSm)
                ) {
                    if (!isSettings && backTitle == null) {
                        SonaraIconButton(
                            onClick = onOpenSettings,
                            contentDescription = stringResource(R.string.nav_settings),
                            variant = SonaraIconButtonVariant.Ghost
                        ) {
                            Icon(
                                imageVector = PhosphorIcons.SlidersHorizontal,
                                contentDescription = stringResource(R.string.nav_settings),
                                tint = colors.secondaryText,
                                modifier = Modifier.size(22.dp)
                            )
                        }
                    }

                    onOpenProfile?.let { openProfile ->
                        SonaraIconButton(
                            onClick = openProfile,
                            contentDescription = stringResource(R.string.profile_open),
                            variant = SonaraIconButtonVariant.Ghost,
                            modifier = Modifier.testTag("toolbar-profile")
                        ) { ProfileAvatar(profileIdentity, size = 32.dp) }
                    }

                    // Theme Toggle Icon Button
                    val isDark = colors.isDark
                    val themeIcon = if (isDark) PhosphorIcons.Sun else PhosphorIcons.Moon
                    val themeDescription = if (isDark) "Switch to Light Mode" else "Switch to Dark Mode"

                    SonaraIconButton(
                        modifier = Modifier.testTag("toolbar-theme-toggle"),
                        onClick = onToggleTheme,
                        contentDescription = themeDescription,
                        variant = SonaraIconButtonVariant.Ghost
                    ) {
                        Icon(
                            imageVector = themeIcon,
                            contentDescription = themeDescription,
                            tint = colors.secondaryText,
                            modifier = Modifier.size(22.dp)
                        )
                    }
                }
            }

            if (!isSettings && currentTitle.isNotEmpty() && currentTitle != "Home") {
                Text(
                    text = currentTitle,
                    style = typography.secondaryBody,
                    color = colors.secondaryText,
                    modifier = Modifier.padding(horizontal = dimensions.spaceLg, vertical = dimensions.spaceXs)
                )
            }

            SonaraDivider()
        }
    }
}
