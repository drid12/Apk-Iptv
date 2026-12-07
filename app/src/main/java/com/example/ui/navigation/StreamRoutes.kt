package com.example.ui.navigation

import kotlinx.serialization.Serializable

@Serializable
data object ChannelsRoute

@Serializable
data object FavoritesRoute

@Serializable
data object PlaylistsRoute

@Serializable
data object SettingsRoute

@Serializable
data class PlayerRoute(val channelId: Long)
