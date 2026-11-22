package com.example.sonara.feature.player.components

import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.sp
import com.example.sonara.R
import com.example.sonara.core.ui.theme.SonaraTheme
import com.example.sonara.playback.client.PlaybackAudioFormat

/** Only mounted in the expanded player's progress block for audio songs. */
@Composable
internal fun ExpandedPlaybackQuality(
    mediaId: String,
    audioFormat: PlaybackAudioFormat?,
    modifier: Modifier = Modifier,
    isVideo: Boolean = false,
    errorMessage: String? = null
) {
    if (isVideo) return

    val hasError = !errorMessage.isNullOrBlank()
    if (hasError) {
        Text(
            text = errorMessage!!,
            style = SonaraTheme.typography.caption.copy(fontSize = 12.sp, lineHeight = 16.sp),
            color = SonaraTheme.colors.accent,
            textAlign = TextAlign.Center,
            modifier = modifier
        )
        return
    }

    // Also guard at the display boundary: the independent flows can recompose in either order.
    val activeFormat = audioFormat?.forMediaId(mediaId)
    val codec = activeFormat?.codecLabel ?: return
    val text = if (activeFormat.bitrateKbps > 0) {
        stringResource(
            R.string.playback_technical_format,
            codec,
            activeFormat.bitrateKbps
        )
    } else {
        codec
    }
    Text(
        text = text,
        style = SonaraTheme.typography.caption.copy(fontSize = 12.sp, lineHeight = 16.sp),
        color = SonaraTheme.colors.secondaryText,
        textAlign = TextAlign.Center,
        modifier = modifier
    )
}
