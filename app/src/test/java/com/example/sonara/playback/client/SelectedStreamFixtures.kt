package com.example.sonara.playback.client

import com.example.sonara.domain.model.SelectedAudioStream

fun youtubeSelectedStream(bitrate: Int = 137) =
    SelectedAudioStream("a".repeat(64), "251", "opus", "audio/webm", true, bitrate)
