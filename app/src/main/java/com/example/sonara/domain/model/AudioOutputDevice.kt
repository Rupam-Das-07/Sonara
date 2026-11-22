package com.example.sonara.domain.model

/**
 * Categorized audio output hardware types.
 */
enum class AudioDeviceType {
    PHONE_SPEAKER,
    BLUETOOTH_HEADPHONES,
    BLUETOOTH_TWS,
    BLUETOOTH_SPEAKER,
    WIRED_HEADPHONES,
    USB_AUDIO,
    OTHER
}

/**
 * Domain model representing a physical or virtual audio output destination.
 *
 * [id]: Android [android.media.AudioDeviceInfo.getId] or 0 for default phone speaker.
 * [name]: Dynamic human-readable label obtained from the operating system (e.g. "Pixel Buds Pro").
 * [type]: Categorized hardware type for icon and subtitle representation.
 * [isCurrent]: True if this route is the currently active audio output.
 * [rawType]: Android [android.media.AudioDeviceInfo.getType] constant.
 */
data class AudioOutputDevice(
    val id: Int,
    val name: String,
    val type: AudioDeviceType,
    val isCurrent: Boolean = false,
    val rawType: Int = 0,
    val address: String? = null
) {
    /**
     * Visual category resolved using the classification hierarchy:
     * Priority 1 (Android rawType) -> Priority 2 (Model/Brand heuristics) -> Priority 3 (Fallback).
     */
    val visualCategory: AudioOutputVisualCategory
        get() = classifyAudioDeviceCategory(this)
}

/**
 * Visual categories for audio output hardware representation in Sonara's UI.
 */
enum class AudioOutputVisualCategory {
    SOUNDBAR,
    SPEAKER,
    HEADPHONES,
    EARBUDS,
    WIRED_EARPHONES,
    PHONE_SPEAKER,
    GENERIC
}

/**
 * Android AudioDeviceInfo type constants for rawType identification.
 */
object AndroidAudioDeviceRawTypes {
    const val TYPE_BUILTIN_EARPIECE = 1
    const val TYPE_BUILTIN_SPEAKER = 2
    const val TYPE_WIRED_HEADSET = 3
    const val TYPE_WIRED_HEADPHONES = 4
    const val TYPE_LINE_ANALOG = 5
    const val TYPE_LINE_DIGITAL = 6
    const val TYPE_BLUETOOTH_SCO = 7
    const val TYPE_BLUETOOTH_A2DP = 8
    const val TYPE_HDMI = 9
    const val TYPE_HDMI_ARC = 10
    const val TYPE_USB_DEVICE = 11
    const val TYPE_USB_ACCESSORY = 12
    const val TYPE_DOCK = 13
    const val TYPE_FM = 14
    const val TYPE_BUILTIN_MIC = 15
    const val TYPE_FM_TUNER = 16
    const val TYPE_TV_TUNER = 17
    const val TYPE_TELEPHONY = 18
    const val TYPE_AUX_LINE = 19
    const val TYPE_IP = 20
    const val TYPE_BUS = 21
    const val TYPE_USB_HEADSET = 22
    const val TYPE_HEARING_AID = 23
    const val TYPE_BUILTIN_SPEAKER_SAFE = 24
    const val TYPE_REMOTE_SUBMIX = 25
    const val TYPE_BLE_HEADSET = 26
    const val TYPE_BLE_SPEAKER = 27
    const val TYPE_BLE_BROADCAST = 28
    const val TYPE_HDMI_EARC = 29
}

/**
 * Classifies an [AudioOutputDevice] into an [AudioOutputVisualCategory] following a 3-tier hierarchy:
 * 1. Priority 1: Android-reported hardware type (rawType, e.g. HDMI ARC/eARC -> Soundbar, BLE Speaker -> Speaker, Wired -> Earphones).
 * 2. Priority 2: Device name and model heuristics for broad Bluetooth/A2DP audio destinations.
 * 3. Priority 3: Safe, graceful fallback to generic audio icon.
 */
fun classifyAudioDeviceCategory(device: AudioOutputDevice): AudioOutputVisualCategory {
    // 0. Phone Speaker
    if (device.type == AudioDeviceType.PHONE_SPEAKER ||
        device.rawType in listOf(
            AndroidAudioDeviceRawTypes.TYPE_BUILTIN_SPEAKER,
            AndroidAudioDeviceRawTypes.TYPE_BUILTIN_SPEAKER_SAFE,
            AndroidAudioDeviceRawTypes.TYPE_BUILTIN_EARPIECE,
            AndroidAudioDeviceRawTypes.TYPE_TELEPHONY
        ) ||
        device.name.equals("Speakers", ignoreCase = true) ||
        device.name.equals("This Phone", ignoreCase = true)
    ) {
        return AudioOutputVisualCategory.PHONE_SPEAKER
    }

    val lowerName = device.name.lowercase().trim()

    // Priority 1: Hardware-reported rawType
    if (device.rawType == AndroidAudioDeviceRawTypes.TYPE_HDMI_ARC ||
        device.rawType == AndroidAudioDeviceRawTypes.TYPE_HDMI_EARC
    ) {
        return AudioOutputVisualCategory.SOUNDBAR
    }

    if (device.rawType == AndroidAudioDeviceRawTypes.TYPE_BLE_SPEAKER) {
        return AudioOutputVisualCategory.SPEAKER
    }

    if (device.rawType in listOf(
            AndroidAudioDeviceRawTypes.TYPE_WIRED_HEADSET,
            AndroidAudioDeviceRawTypes.TYPE_WIRED_HEADPHONES,
            AndroidAudioDeviceRawTypes.TYPE_USB_HEADSET,
            AndroidAudioDeviceRawTypes.TYPE_LINE_ANALOG,
            AndroidAudioDeviceRawTypes.TYPE_LINE_DIGITAL
        )
    ) {
        return AudioOutputVisualCategory.WIRED_EARPHONES
    }

    // Priority 2: Device name / model heuristics
    // A. Soundbar heuristics
    if (isSoundbarName(lowerName)) {
        return AudioOutputVisualCategory.SOUNDBAR
    }

    // B. Speaker / Speaker Box heuristics
    if (isSpeakerBoxName(lowerName)) {
        return AudioOutputVisualCategory.SPEAKER
    }

    // C. TWS / In-Ear Earbuds heuristics
    if (isEarbudsName(lowerName)) {
        return AudioOutputVisualCategory.EARBUDS
    }

    // D. Over-Ear / On-Ear Headphones heuristics
    if (isOverEarHeadphonesName(lowerName)) {
        return AudioOutputVisualCategory.HEADPHONES
    }

    // E. Wired Earphones fallback (by type or name)
    if (device.type == AudioDeviceType.WIRED_HEADPHONES ||
        device.type == AudioDeviceType.USB_AUDIO ||
        lowerName.contains("wired") ||
        lowerName.contains("3.5mm") ||
        lowerName.contains("iem")
    ) {
        return AudioOutputVisualCategory.WIRED_EARPHONES
    }

    // Category mappings based on pre-classified type
    when (device.type) {
        AudioDeviceType.BLUETOOTH_SPEAKER -> return AudioOutputVisualCategory.SPEAKER
        AudioDeviceType.BLUETOOTH_TWS -> return AudioOutputVisualCategory.EARBUDS
        AudioDeviceType.BLUETOOTH_HEADPHONES -> return AudioOutputVisualCategory.HEADPHONES
        AudioDeviceType.WIRED_HEADPHONES, AudioDeviceType.USB_AUDIO -> return AudioOutputVisualCategory.WIRED_EARPHONES
        AudioDeviceType.PHONE_SPEAKER -> return AudioOutputVisualCategory.PHONE_SPEAKER
        AudioDeviceType.OTHER -> { /* Fall through to Priority 3 */ }
    }

    // Priority 3: Fallback
    return AudioOutputVisualCategory.GENERIC
}

private fun isSoundbarName(lower: String): Boolean {
    if (lower.contains("soundbar") ||
        lower.contains("sound bar") ||
        lower.contains("soundstage") ||
        lower.contains("soundbase") ||
        lower.contains("cinebar")
    ) {
        return true
    }

    // Sonos Soundbars
    if (lower.contains("sonos beam") || lower.contains("sonos arc") || lower.contains("sonos ray") ||
        lower.equals("beam", ignoreCase = true) || lower.equals("arc", ignoreCase = true)
    ) {
        return true
    }

    // Samsung Soundbars (HW-Q*, HW-S*, HW-B*, HW-M*, HW-N*, etc.)
    if (lower.contains("hw-q") || lower.contains("hw-s") || lower.contains("hw-b") ||
        lower.contains("hw-m") || lower.contains("hw-n") || lower.contains("hw-k") ||
        lower.contains("hw-j") || lower.contains("hw-c") || lower.startsWith("hw-")
    ) {
        return true
    }

    // Sony Soundbars (HT-A*, HT-S*, HT-G*, HT-X*, HT-Z*, etc.)
    if (lower.contains("ht-a") || lower.contains("ht-s") || lower.contains("ht-g") ||
        lower.contains("ht-x") || lower.contains("ht-z") || lower.contains("ht-ct") ||
        lower.contains("ht-rt") || lower.startsWith("ht-")
    ) {
        return true
    }

    // Bose Soundbars
    if (lower.contains("bose soundbar") || lower.contains("bose smart soundbar") ||
        lower.contains("bose tv speaker")
    ) {
        return true
    }

    // JBL Soundbars
    if (lower.contains("jbl bar") || lower.contains("cinema sb") ||
        Regex("""\bbar\s*(2\.0|2\.1|5\.1|9\.1|300|500|800|1000|1300)\b""").containsMatchIn(lower)
    ) {
        return true
    }

    // Yamaha / LG Soundbars
    if (lower.contains("yas-") || lower.contains("sr-b") || lower.contains("sr-c") ||
        lower.contains("lg gx soundbar")
    ) {
        return true
    }

    return false
}

private fun isSpeakerBoxName(lower: String): Boolean {
    if (lower.contains("speaker") || lower.contains("speakerbox") || lower.contains("speaker box")) {
        // Exclude TV speaker if handled, but TV speaker is a speaker
        return true
    }

    // JBL Portables
    if (lower.contains("flip") || lower.contains("charge") || lower.contains("boombox") ||
        lower.contains("partybox") || lower.contains("xtreme") || lower.contains("go 2") ||
        lower.contains("go 3") || lower.contains("go 4") || lower.contains("clip 3") ||
        lower.contains("clip 4") || lower.contains("pulse")
    ) {
        return true
    }

    // Ultimate Ears
    if (lower.contains("megaboom") || lower.contains("wonderboom") ||
        lower.contains("hyperboom") || lower.contains("ue boom") || lower.contains("boom 3")
    ) {
        return true
    }

    // Bose Portables
    if (lower.contains("soundlink") || lower.contains("revolve") || lower.contains("bose portable")) {
        return true
    }

    // Marshall
    if (lower.contains("emberton") || lower.contains("stanmore") || lower.contains("acton") ||
        lower.contains("woburn") || lower.contains("middleton") || lower.contains("willen") ||
        lower.contains("stockwell") || lower.contains("kilburn")
    ) {
        return true
    }

    // Smart Speakers
    if (lower.contains("echo dot") || lower.contains("echo studio") || lower.contains("echo show") ||
        lower.contains("echo pop") || lower.equals("echo", ignoreCase = true) ||
        lower.contains("nest audio") || lower.contains("nest mini") || lower.contains("google home") ||
        lower.contains("homepod")
    ) {
        return true
    }

    // Anker / Soundcore
    if (lower.contains("motion+") || lower.contains("motion boom") || lower.contains("motion 300") ||
        lower.contains("motion x600") || lower.contains("soundcore motion") ||
        lower.contains("soundcore flare") || lower.contains("soundcore rave") ||
        lower.contains("soundcore 2") || lower.contains("soundcore 3") || lower.contains("soundcore boost")
    ) {
        return true
    }

    // Beats Pill
    if (lower.contains("pill") || lower.contains("beats pill")) {
        return true
    }

    // Sonos Portables
    if (lower.contains("sonos roam") || lower.contains("sonos move") || lower.contains("sonos one") ||
        lower.contains("era 100") || lower.contains("era 300") || lower.contains("play:1") ||
        lower.contains("play:3") || lower.contains("play:5")
    ) {
        return true
    }

    // Sony Wireless Speakers
    if (lower.contains("srs-xb") || lower.contains("srs-xe") || lower.contains("srs-xg") ||
        lower.contains("srs-ra") || lower.contains("srs-x")
    ) {
        return true
    }

    return false
}

private fun isEarbudsName(lower: String): Boolean {
    // Exclude AirPods Max (which is over-ear)
    if (lower.contains("airpods max")) {
        return false
    }

    if (lower.contains("buds") ||
        lower.contains("earbuds") ||
        lower.contains("tws") ||
        lower.contains("in-ear") ||
        lower.contains("freebuds") ||
        lower.contains("earphones") ||
        lower.contains("airpods")
    ) {
        return true
    }

    // Sony TWS
    if (lower.contains("wf-") || lower.contains("linkbuds")) {
        return true
    }

    // Jabra TWS
    if (lower.contains("elite 3") || lower.contains("elite 4") || lower.contains("elite 5") ||
        lower.contains("elite 7") || lower.contains("elite 8") || lower.contains("elite 65t") ||
        lower.contains("elite 75t") || lower.contains("elite 85t") || lower.contains("elite active 75t")
    ) {
        return true
    }

    // Sennheiser True Wireless
    if (lower.contains("true wireless") || lower.contains("cx plus")) {
        return true
    }

    // Nothing Ear
    if (lower.contains("nothing ear") || lower.contains("ear (1)") || lower.contains("ear (2)") ||
        lower.contains("ear (a)") || lower.contains("ear (stick)")
    ) {
        return true
    }

    // Soundcore TWS
    if (lower.contains("liberty") || lower.contains("space a40") || lower.contains("life p2") ||
        lower.contains("life p3") || lower.contains("r50i")
    ) {
        return true
    }

    return false
}

private fun isOverEarHeadphonesName(lower: String): Boolean {
    // Exclude wired headphones/headsets and earbuds from generic headphone matching
    if (lower.startsWith("wired") || lower.contains("wired headphones") || lower.contains("3.5mm") || lower.contains("iem")) {
        return false
    }

    if (lower.contains("airpods max")) {
        return true
    }

    // Sony Over-Ear
    if (lower.contains("wh-") || lower.contains("mdr-")) {
        return true
    }

    // Bose Over-Ear
    if (lower.contains("quietcomfort 35") || lower.contains("quietcomfort 45") ||
        lower.contains("qc35") || lower.contains("qc45") || lower.contains("qc 35") ||
        lower.contains("qc 45") || lower.contains("qc ultra") || lower.contains("nc 700") ||
        lower.contains("nc700") || lower.contains("headphones 700") ||
        (lower.contains("quietcomfort") && !lower.contains("earbuds"))
    ) {
        return true
    }

    // Sennheiser Over-Ear
    if (lower.contains("momentum 3") || lower.contains("momentum 4") ||
        lower.contains("hd 450bt") || lower.contains("hd 350bt") || lower.contains("hd 250bt") ||
        lower.contains("accentum") || lower.contains("hd 600") || lower.contains("hd 650") ||
        lower.contains("hd 560s") || lower.contains("hd 800")
    ) {
        return true
    }

    // Beats Over-Ear
    if (lower.contains("beats studio") || lower.contains("studio3") || lower.contains("studio pro") ||
        lower.contains("beats solo") || lower.contains("solo3") || lower.contains("solo4") ||
        lower.contains("solo pro")
    ) {
        return true
    }

    // Marshall Over-Ear
    if (lower.contains("major") || lower.contains("monitor")) {
        return true
    }

    // Audio-Technica Over-Ear
    if (lower.contains("ath-m50x") || lower.contains("ath-m40x") || lower.contains("ath-m20x") ||
        lower.contains("ath-m")
    ) {
        return true
    }

    // Generic words
    if (lower.contains("headphones") || lower.contains("over-ear") || lower.contains("on-ear")) {
        return true
    }

    return false
}

/**
 * Observable UI/domain state for audio device routing.
 */
data class AudioOutputState(
    val activeDevice: AudioOutputDevice = AudioOutputDevice(
        id = 0,
        name = "Speakers",
        type = AudioDeviceType.PHONE_SPEAKER,
        isCurrent = true
    ),
    val availableDevices: List<AudioOutputDevice> = listOf(
        AudioOutputDevice(
            id = 0,
            name = "Speakers",
            type = AudioDeviceType.PHONE_SPEAKER,
            isCurrent = true
        )
    ),
    val isSwitching: Boolean = false,
    val errorMessage: String? = null
)
