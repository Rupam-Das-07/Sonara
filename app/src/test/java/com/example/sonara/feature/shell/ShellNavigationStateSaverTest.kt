package com.example.sonara.feature.shell

import androidx.compose.runtime.saveable.SaverScope
import org.junit.Assert.*
import org.junit.Test

class ShellNavigationStateSaverTest {

    private val dummySaverScope = object : SaverScope {
        override fun canBeSaved(value: Any): Boolean = true
    }

    @Test
    fun fromRouteMapsKnownDestinationsCorrectly() {
        assertEquals(NavigationDestination.Home, NavigationDestination.fromRoute("home"))
        assertEquals(NavigationDestination.Search, NavigationDestination.fromRoute("search"))
        assertEquals(NavigationDestination.Library, NavigationDestination.fromRoute("library"))
        assertEquals(NavigationDestination.Playlists, NavigationDestination.fromRoute("playlists"))
        assertEquals(NavigationDestination.Settings, NavigationDestination.fromRoute("settings"))
        assertEquals(NavigationDestination.Profile, NavigationDestination.fromRoute("profile"))
    }

    @Test
    fun fromRouteFallsBackSafelyToHomeForUnknownOrNullRoutes() {
        assertEquals(NavigationDestination.Home, NavigationDestination.fromRoute(null))
        assertEquals(NavigationDestination.Home, NavigationDestination.fromRoute(""))
        assertEquals(NavigationDestination.Home, NavigationDestination.fromRoute("non_existent_destination"))
    }

    @Test
    fun saverPreservesDefaultInitialState() {
        val initial = ShellNavigationState()
        val saved = with(ShellNavigationState.Saver) { dummySaverScope.save(initial) }
        assertNotNull(saved)

        val restored = ShellNavigationState.Saver.restore(saved!!)
        assertEquals(initial, restored)
        assertEquals(NavigationDestination.Home, restored?.current)
        assertEquals(NavigationDestination.Home, restored?.settingsReturn)
        assertEquals(NavigationDestination.Home, restored?.profileReturn)
    }

    @Test
    fun saverPreservesNavigatedDestinationsAcrossActivityRecreation() {
        val destinations = listOf(
            NavigationDestination.Home,
            NavigationDestination.Search,
            NavigationDestination.Library,
            NavigationDestination.Playlists
        )

        for (dest in destinations) {
            val state = ShellNavigationState().navigate(dest)
            val saved = with(ShellNavigationState.Saver) { dummySaverScope.save(state) }
            val restored = ShellNavigationState.Saver.restore(saved!!)

            assertEquals("Destination $dest must be preserved across recreation", dest, restored?.current)
        }
    }

    @Test
    fun saverPreservesContextualBackStackForProfile() {
        val original = ShellNavigationState()
            .navigate(NavigationDestination.Library)
            .openProfile()

        assertEquals(NavigationDestination.Profile, original.current)
        assertEquals(NavigationDestination.Library, original.profileReturn)

        val saved = with(ShellNavigationState.Saver) { dummySaverScope.save(original) }
        val restored = ShellNavigationState.Saver.restore(saved!!)

        assertNotNull(restored)
        assertEquals(NavigationDestination.Profile, restored?.current)
        assertEquals(NavigationDestination.Library, restored?.profileReturn)
        // Back navigation must return to the original opening peer (Library)
        assertEquals(NavigationDestination.Library, restored?.back()?.current)
    }

    @Test
    fun saverPreservesContextualBackStackForSettings() {
        val original = ShellNavigationState()
            .navigate(NavigationDestination.Search)
            .openSettings()

        assertEquals(NavigationDestination.Settings, original.current)
        assertEquals(NavigationDestination.Search, original.settingsReturn)

        val saved = with(ShellNavigationState.Saver) { dummySaverScope.save(original) }
        val restored = ShellNavigationState.Saver.restore(saved!!)

        assertNotNull(restored)
        assertEquals(NavigationDestination.Settings, restored?.current)
        assertEquals(NavigationDestination.Search, restored?.settingsReturn)
        // Back navigation must return to the original opening peer (Search)
        assertEquals(NavigationDestination.Search, restored?.back()?.current)
    }

    @Test
    fun saverHandlesEmptyOrTruncatedListGracefully() {
        val restoredFromEmpty = ShellNavigationState.Saver.restore(emptyList<Any>())
        assertNotNull(restoredFromEmpty)
        assertEquals(NavigationDestination.Home, restoredFromEmpty?.current)
        assertEquals(NavigationDestination.Home, restoredFromEmpty?.settingsReturn)
        assertEquals(NavigationDestination.Home, restoredFromEmpty?.profileReturn)
    }
}
