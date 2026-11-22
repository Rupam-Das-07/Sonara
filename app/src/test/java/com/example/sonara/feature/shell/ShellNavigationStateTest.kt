package com.example.sonara.feature.shell

import org.junit.Assert.*
import org.junit.Test

class ShellNavigationStateTest {
    @Test fun bottomNavigationRemainsExactlyFourOriginalDestinations() {
        assertEquals(listOf("home", "search", "library", "playlists"), NavigationDestination.items.map { it.route })
        assertFalse(NavigationDestination.items.contains(NavigationDestination.Profile))
    }
    @Test fun profileReturnsToEveryOpeningPeer() {
        NavigationDestination.items.forEach { peer ->
            val state = ShellNavigationState().navigate(peer).openProfile()
            assertEquals(NavigationDestination.Profile, state.current)
            assertEquals(peer, state.back().current)
        }
    }
    @Test fun settingsReturnsToProfileThenOriginalDestination() {
        val state = ShellNavigationState().navigate(NavigationDestination.Search).openProfile().openSettings()
        assertEquals(NavigationDestination.Profile, state.back().current)
        assertEquals(NavigationDestination.Search, state.back().back().current)
    }
    @Test fun repeatedOpenDoesNotCreateSelfReturn() {
        val state = ShellNavigationState().navigate(NavigationDestination.Library).openProfile()
        assertEquals(state, state.openProfile())
        assertEquals(state.openSettings(), state.openSettings().openSettings())
        assertEquals(NavigationDestination.Library, state.openProfile().back().current)
    }
    @Test fun existingPeerAndSettingsBackRulesRemainIntact() {
        val state = ShellNavigationState().navigate(NavigationDestination.Playlists)
        assertEquals(NavigationDestination.Home, state.back().current)
        assertEquals(NavigationDestination.Playlists, state.openSettings().back().current)
    }
    @Test fun usingBottomNavigationLeavesProfileWithoutChangingTheChosenPeer() {
        val state = ShellNavigationState().openProfile().navigate(NavigationDestination.Search)
        assertEquals(NavigationDestination.Search, state.current)
        assertEquals(NavigationDestination.Home, state.back().current)
    }
}
