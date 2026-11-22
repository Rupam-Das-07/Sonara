package com.example.sonara.feature.shell

import androidx.annotation.StringRes
import androidx.compose.ui.graphics.vector.ImageVector
import com.example.sonara.R
import com.example.sonara.core.ui.components.PhosphorIcons

sealed class NavigationDestination(
    val route: String,
    @StringRes val titleResId: Int,
    val icon: ImageVector,
    val selectedIcon: ImageVector = icon
) {
    data object Home : NavigationDestination("home", R.string.nav_home, PhosphorIcons.House, PhosphorIcons.HouseFilled)
    data object Search : NavigationDestination("search", R.string.nav_search, PhosphorIcons.MagnifyingGlass, PhosphorIcons.MagnifyingGlassFilled)
    data object Library : NavigationDestination("library", R.string.nav_library, PhosphorIcons.Books, PhosphorIcons.BooksFilled)
    data object Playlists : NavigationDestination("playlists", R.string.nav_playlists, PhosphorIcons.Playlist, PhosphorIcons.PlaylistFilled)
    data object Settings : NavigationDestination("settings", R.string.nav_settings, PhosphorIcons.SlidersHorizontal)

    data object Profile : NavigationDestination("profile", R.string.profile_title, PhosphorIcons.MusicNote)

    companion object {
        val items by lazy { listOf(Home, Search, Library, Playlists) }

        fun fromRoute(route: String?): NavigationDestination = when (route) {
            Home.route -> Home
            Search.route -> Search
            Library.route -> Library
            Playlists.route -> Playlists
            Settings.route -> Settings
            Profile.route -> Profile
            else -> Home
        }
    }
}
