package com.example.sonara.domain.model

import com.example.sonara.domain.repository.AudioOutputRepository
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class AudioOutputDeviceTest {

    @Test
    fun `default AudioOutputState initializes with Speakers active`() {
        val state = AudioOutputState()
        assertEquals("Speakers", state.activeDevice.name)
        assertEquals(AudioDeviceType.PHONE_SPEAKER, state.activeDevice.type)
        assertTrue(state.activeDevice.isCurrent)
        assertEquals(1, state.availableDevices.size)
        assertFalse(state.isSwitching)
    }

    @Test
    fun `selecting bluetooth device updates activeDevice and marks isCurrent correctly`() {
        val phoneSpeaker = AudioOutputDevice(
            id = 1,
            name = "Speakers",
            type = AudioDeviceType.PHONE_SPEAKER,
            isCurrent = false
        )
        val pixelBuds = AudioOutputDevice(
            id = 2,
            name = "Pixel Buds Pro",
            type = AudioDeviceType.BLUETOOTH_TWS,
            isCurrent = true
        )
        val sonyHeadphones = AudioOutputDevice(
            id = 3,
            name = "Sony WH-1000XM5",
            type = AudioDeviceType.BLUETOOTH_HEADPHONES,
            isCurrent = false
        )

        val fakeRepo = FakeAudioOutputRepository(
            initialDevices = listOf(pixelBuds, sonyHeadphones, phoneSpeaker)
        )

        assertEquals("Pixel Buds Pro", fakeRepo.outputState.value.activeDevice.name)

        // Select Sony headphones
        fakeRepo.selectDevice(sonyHeadphones)
        val updatedState = fakeRepo.outputState.value

        assertEquals("Sony WH-1000XM5", updatedState.activeDevice.name)
        assertEquals(AudioDeviceType.BLUETOOTH_HEADPHONES, updatedState.activeDevice.type)
        assertTrue(updatedState.activeDevice.isCurrent)

        // Verify list states
        val activeInList = updatedState.availableDevices.find { it.name == "Sony WH-1000XM5" }
        val prevInList = updatedState.availableDevices.find { it.name == "Pixel Buds Pro" }
        assertTrue(activeInList?.isCurrent == true)
        assertFalse(prevInList?.isCurrent == true)
    }

    @Test
    fun `switching to Phone Speaker clears external route and displays Speakers`() {
        val phoneSpeaker = AudioOutputDevice(
            id = 1,
            name = "Speakers",
            type = AudioDeviceType.PHONE_SPEAKER,
            isCurrent = false
        )
        val wiredHeadphones = AudioOutputDevice(
            id = 2,
            name = "Sony Wired Headphones",
            type = AudioDeviceType.WIRED_HEADPHONES,
            isCurrent = true
        )

        val fakeRepo = FakeAudioOutputRepository(
            initialDevices = listOf(wiredHeadphones, phoneSpeaker)
        )

        fakeRepo.selectDevice(phoneSpeaker)
        val state = fakeRepo.outputState.value

        assertEquals("Speakers", state.activeDevice.name)
        assertEquals(AudioDeviceType.PHONE_SPEAKER, state.activeDevice.type)
        assertTrue(state.activeDevice.isCurrent)
    }

    @Test
    fun `disconnecting external device falls back to Speakers`() {
        val phoneSpeaker = AudioOutputDevice(
            id = 1,
            name = "Speakers",
            type = AudioDeviceType.PHONE_SPEAKER,
            isCurrent = false
        )
        val bluetoothSpeaker = AudioOutputDevice(
            id = 2,
            name = "JBL Flip 6",
            type = AudioDeviceType.BLUETOOTH_SPEAKER,
            isCurrent = true
        )

        val fakeRepo = FakeAudioOutputRepository(
            initialDevices = listOf(bluetoothSpeaker, phoneSpeaker)
        )
        assertEquals("JBL Flip 6", fakeRepo.outputState.value.activeDevice.name)

        // Simulate bluetooth disconnection
        fakeRepo.updateAvailableDevices(listOf(phoneSpeaker))

        val state = fakeRepo.outputState.value
        assertEquals("Speakers", state.activeDevice.name)
        assertEquals(AudioDeviceType.PHONE_SPEAKER, state.activeDevice.type)
        assertEquals(1, state.availableDevices.size)
    }

    @Test
    fun `device names never expose raw numeric ids or hardware handles`() {
        val devices = listOf(
            AudioOutputDevice(id = 2, name = "Speakers", type = AudioDeviceType.PHONE_SPEAKER),
            AudioOutputDevice(id = 14, name = "Bluetooth Headphones", type = AudioDeviceType.BLUETOOTH_HEADPHONES),
            AudioOutputDevice(id = 8, name = "Wired Headphones", type = AudioDeviceType.WIRED_HEADPHONES),
            AudioOutputDevice(id = 22, name = "USB Audio", type = AudioDeviceType.USB_AUDIO)
        )

        for (device in devices) {
            assertFalse(device.name.all { it.isDigit() })
            assertFalse(device.name.startsWith("0x"))
            assertFalse(device.name.startsWith("audio_device"))
        }
    }

    @Test
    fun `output device display provides direct device name without Current output prefix`() {
        val device = AudioOutputDevice(
            id = 2,
            name = "Pixel Buds Pro",
            type = AudioDeviceType.BLUETOOTH_TWS,
            isCurrent = true
        )
        // Verify device name is direct without any legacy prefix
        assertEquals("Pixel Buds Pro", device.name)
        assertFalse(device.name.startsWith("Current output:"))
    }

    @Test
    fun `priority 1 rawType classifies HDMI ARC and eARC as SOUNDBAR`() {
        val arcDevice = AudioOutputDevice(
            id = 10,
            name = "Living Room TV",
            type = AudioDeviceType.OTHER,
            rawType = AndroidAudioDeviceRawTypes.TYPE_HDMI_ARC
        )
        val eArcDevice = AudioOutputDevice(
            id = 11,
            name = "Home Theater",
            type = AudioDeviceType.OTHER,
            rawType = AndroidAudioDeviceRawTypes.TYPE_HDMI_EARC
        )

        assertEquals(AudioOutputVisualCategory.SOUNDBAR, arcDevice.visualCategory)
        assertEquals(AudioOutputVisualCategory.SOUNDBAR, eArcDevice.visualCategory)
    }

    @Test
    fun `priority 1 rawType classifies BLE Speaker as SPEAKER`() {
        val bleSpeaker = AudioOutputDevice(
            id = 12,
            name = "PartyBox BLE",
            type = AudioDeviceType.OTHER,
            rawType = AndroidAudioDeviceRawTypes.TYPE_BLE_SPEAKER
        )

        assertEquals(AudioOutputVisualCategory.SPEAKER, bleSpeaker.visualCategory)
    }

    @Test
    fun `priority 1 rawType classifies wired and USB headsets as WIRED_EARPHONES`() {
        val wiredHeadset = AudioOutputDevice(
            id = 3,
            name = "Headset",
            type = AudioDeviceType.WIRED_HEADPHONES,
            rawType = AndroidAudioDeviceRawTypes.TYPE_WIRED_HEADSET
        )
        val wiredHeadphones = AudioOutputDevice(
            id = 4,
            name = "Wired Headphones",
            type = AudioDeviceType.WIRED_HEADPHONES,
            rawType = AndroidAudioDeviceRawTypes.TYPE_WIRED_HEADPHONES
        )
        val usbHeadset = AudioOutputDevice(
            id = 22,
            name = "USB-C Audio Adapter",
            type = AudioDeviceType.USB_AUDIO,
            rawType = AndroidAudioDeviceRawTypes.TYPE_USB_HEADSET
        )

        assertEquals(AudioOutputVisualCategory.WIRED_EARPHONES, wiredHeadset.visualCategory)
        assertEquals(AudioOutputVisualCategory.WIRED_EARPHONES, wiredHeadphones.visualCategory)
        assertEquals(AudioOutputVisualCategory.WIRED_EARPHONES, usbHeadset.visualCategory)
    }

    @Test
    fun `priority 2 name heuristics classify soundbars correctly`() {
        val soundbars = listOf(
            "Samsung HW-Q990C",
            "Samsung HW-S800B",
            "Sony HT-A7000",
            "Sony HT-S400",
            "Sonos Beam",
            "Sonos Arc",
            "Sonos Ray",
            "Bose Smart Soundbar 900",
            "Bose TV Speaker",
            "JBL Bar 5.1",
            "Yamaha YAS-209",
            "LG GX Soundbar"
        )

        for (name in soundbars) {
            val device = AudioOutputDevice(
                id = 100,
                name = name,
                type = AudioDeviceType.BLUETOOTH_SPEAKER,
                rawType = AndroidAudioDeviceRawTypes.TYPE_BLUETOOTH_A2DP
            )
            assertEquals("Failed for soundbar: $name", AudioOutputVisualCategory.SOUNDBAR, device.visualCategory)
        }
    }

    @Test
    fun `priority 2 name heuristics classify standalone speakers correctly`() {
        val speakers = listOf(
            "JBL Flip 6",
            "JBL Charge 5",
            "JBL Boombox 3",
            "JBL PartyBox 110",
            "UE MEGABOOM 3",
            "UE WONDERBOOM 3",
            "Bose SoundLink Revolve+",
            "Marshall Stanmore II",
            "Marshall Emberton",
            "Amazon Echo Dot",
            "Google Nest Audio",
            "Apple HomePod",
            "Soundcore Motion+",
            "Beats Pill+",
            "Sonos Roam",
            "Sony SRS-XB43"
        )

        for (name in speakers) {
            val device = AudioOutputDevice(
                id = 200,
                name = name,
                type = AudioDeviceType.BLUETOOTH_SPEAKER,
                rawType = AndroidAudioDeviceRawTypes.TYPE_BLUETOOTH_A2DP
            )
            assertEquals("Failed for speaker: $name", AudioOutputVisualCategory.SPEAKER, device.visualCategory)
        }
    }

    @Test
    fun `priority 2 name heuristics classify over-ear headphones correctly`() {
        val headphones = listOf(
            "Sony WH-1000XM4",
            "Sony WH-1000XM5",
            "Sony WH-CH720N",
            "Bose QuietComfort 45",
            "Bose QC35 II",
            "Bose Noise Cancelling Headphones 700",
            "AirPods Max",
            "Sennheiser Momentum 4 Wireless",
            "Sennheiser HD 450BT",
            "Beats Studio Pro",
            "Beats Solo3 Wireless",
            "Marshall Major IV",
            "Audio-Technica ATH-M50xBT"
        )

        for (name in headphones) {
            val device = AudioOutputDevice(
                id = 300,
                name = name,
                type = AudioDeviceType.BLUETOOTH_HEADPHONES,
                rawType = AndroidAudioDeviceRawTypes.TYPE_BLUETOOTH_A2DP
            )
            assertEquals("Failed for headphone: $name", AudioOutputVisualCategory.HEADPHONES, device.visualCategory)
        }
    }

    @Test
    fun `priority 2 name heuristics classify TWS earbuds correctly`() {
        val earbuds = listOf(
            "Pixel Buds Pro",
            "Pixel Buds A-Series",
            "Samsung Galaxy Buds2 Pro",
            "Galaxy Buds FE",
            "Apple AirPods Pro",
            "AirPods (3rd generation)",
            "Sony WF-1000XM5",
            "Sony WF-C700N",
            "Sony LinkBuds S",
            "Bose QuietComfort Earbuds II",
            "Jabra Elite 7 Pro",
            "Nothing Ear (2)",
            "Soundcore Liberty 4"
        )

        for (name in earbuds) {
            val device = AudioOutputDevice(
                id = 400,
                name = name,
                type = AudioDeviceType.BLUETOOTH_TWS,
                rawType = AndroidAudioDeviceRawTypes.TYPE_BLUETOOTH_A2DP
            )
            assertEquals("Failed for earbud: $name", AudioOutputVisualCategory.EARBUDS, device.visualCategory)
        }
    }

    @Test
    fun `phone speaker is classified as PHONE_SPEAKER`() {
        val defaultSpeaker = AudioOutputDevice(
            id = 0,
            name = "Speakers",
            type = AudioDeviceType.PHONE_SPEAKER,
            rawType = AndroidAudioDeviceRawTypes.TYPE_BUILTIN_SPEAKER,
            isCurrent = true
        )
        val thisPhoneSpeaker = AudioOutputDevice(
            id = 1,
            name = "This Phone",
            type = AudioDeviceType.PHONE_SPEAKER,
            rawType = AndroidAudioDeviceRawTypes.TYPE_BUILTIN_SPEAKER,
            isCurrent = true
        )

        assertEquals(AudioOutputVisualCategory.PHONE_SPEAKER, defaultSpeaker.visualCategory)
        assertEquals(AudioOutputVisualCategory.PHONE_SPEAKER, thisPhoneSpeaker.visualCategory)
    }

    @Test
    fun `priority 3 fallback classifies unknown or unclassified devices as GENERIC`() {
        val unknownBt = AudioOutputDevice(
            id = 500,
            name = "Unknown Bluetooth Receiver",
            type = AudioDeviceType.OTHER,
            rawType = AndroidAudioDeviceRawTypes.TYPE_BLUETOOTH_A2DP
        )
        val genericAccessory = AudioOutputDevice(
            id = 501,
            name = "Auxiliary Device",
            type = AudioDeviceType.OTHER,
            rawType = 0
        )

        assertEquals(AudioOutputVisualCategory.GENERIC, unknownBt.visualCategory)
        assertEquals(AudioOutputVisualCategory.GENERIC, genericAccessory.visualCategory)
    }
}

class FakeAudioOutputRepository(
    initialDevices: List<AudioOutputDevice> = emptyList()
) : AudioOutputRepository {

    private val _outputState = MutableStateFlow(
        AudioOutputState(
            activeDevice = initialDevices.firstOrNull { it.isCurrent }
                ?: initialDevices.firstOrNull()
                ?: AudioOutputDevice(id = 0, name = "Speakers", type = AudioDeviceType.PHONE_SPEAKER, isCurrent = true),
            availableDevices = if (initialDevices.isEmpty()) {
                listOf(AudioOutputDevice(id = 0, name = "Speakers", type = AudioDeviceType.PHONE_SPEAKER, isCurrent = true))
            } else {
                initialDevices
            }
        )
    )
    override val outputState: StateFlow<AudioOutputState> = _outputState.asStateFlow()

    var selectedDevice: AudioOutputDevice? = null
    var refreshCalled = false

    override fun selectDevice(device: AudioOutputDevice) {
        selectedDevice = device
        _outputState.update { state ->
            val updated = state.availableDevices.map { it.copy(isCurrent = (it.id == device.id)) }
            state.copy(
                activeDevice = device.copy(isCurrent = true),
                availableDevices = updated
            )
        }
    }

    fun updateAvailableDevices(newDevices: List<AudioOutputDevice>) {
        val active = newDevices.find { it.isCurrent }
            ?: newDevices.firstOrNull { it.type != AudioDeviceType.PHONE_SPEAKER }
            ?: newDevices.firstOrNull()
            ?: AudioOutputDevice(id = 0, name = "Speakers", type = AudioDeviceType.PHONE_SPEAKER, isCurrent = true)

        _outputState.update {
            it.copy(
                activeDevice = active.copy(isCurrent = true),
                availableDevices = newDevices.map { dev -> dev.copy(isCurrent = dev.id == active.id) }
            )
        }
    }

    override fun refreshDevices() {
        refreshCalled = true
    }

    override fun release() {}
}
