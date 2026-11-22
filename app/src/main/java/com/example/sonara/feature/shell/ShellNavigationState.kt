package com.example.sonara.feature.shell

import androidx.compose.runtime.saveable.Saver
import androidx.compose.runtime.saveable.listSaver

/** The existing shell's two contextual returns; not a second navigation stack. */
data class ShellNavigationState(
    val current: NavigationDestination = NavigationDestination.Home,
    val settingsReturn: NavigationDestination = NavigationDestination.Home,
    val profileReturn: NavigationDestination = NavigationDestination.Home
) {
    fun navigate(destination: NavigationDestination) = copy(current = destination)

    fun openProfile(): ShellNavigationState {
        if (current == NavigationDestination.Profile) return this
        val previous = if (current == NavigationDestination.Settings) settingsReturn else current
        return copy(current = NavigationDestination.Profile,
            profileReturn = previous.takeIf { it in NavigationDestination.items } ?: NavigationDestination.Home)
    }

    fun openSettings(): ShellNavigationState =
        if (current == NavigationDestination.Settings) this
        else copy(current = NavigationDestination.Settings, settingsReturn = current)

    fun back(): ShellNavigationState = copy(current = when (current) {
        NavigationDestination.Profile -> profileReturn
        NavigationDestination.Settings -> settingsReturn
        else -> NavigationDestination.Home
    })

    companion object {
        val Saver: Saver<ShellNavigationState, Any> = listSaver(
            save = { listOf(it.current.route, it.settingsReturn.route, it.profileReturn.route) },
            restore = {
                ShellNavigationState(
                    current = NavigationDestination.fromRoute(it.getOrNull(0)),
                    settingsReturn = NavigationDestination.fromRoute(it.getOrNull(1)),
                    profileReturn = NavigationDestination.fromRoute(it.getOrNull(2))
                )
            }
        )
    }
}
