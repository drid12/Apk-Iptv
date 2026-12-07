package com.example.ui

import android.app.Application
import android.net.Uri
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.R
import com.example.data.local.AppDatabase
import com.example.data.local.ChannelEntity
import com.example.data.local.PlaylistEntity
import com.example.data.m3u.M3uParser
import com.example.data.preferences.PlayerPreferences
import com.example.data.preferences.UserPreferencesRepository
import com.example.data.repository.StreamRepository
import com.example.player.PlaybackUiState
import com.example.player.StreamPlayerController
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class MainUiState(
    val playlists: List<PlaylistEntity> = emptyList(),
    val allChannels: List<ChannelEntity> = emptyList(),
    val filteredChannels: List<ChannelEntity> = emptyList(),
    val favoriteChannels: List<ChannelEntity> = emptyList(),
    val recentlyWatched: List<ChannelEntity> = emptyList(),
    val groups: List<String> = emptyList(),
    val selectedGroup: String? = null,
    val searchQuery: String = "",
    val preferences: PlayerPreferences = PlayerPreferences(),
    val isImporting: Boolean = false,
    val refreshingPlaylistId: Long? = null,
    val snackbarMessage: String? = null
)

class StreamPulseViewModel(application: Application) : AndroidViewModel(application) {

    private val database = AppDatabase.getInstance(application)
    private val repository = StreamRepository(application, database.streamDao())
    private val prefsRepository = UserPreferencesRepository(application)
    val playerController = StreamPlayerController(application)

    private val searchQuery = MutableStateFlow("")
    private val selectedGroup = MutableStateFlow<String?>(null)
    private val isImporting = MutableStateFlow(false)
    private val refreshingPlaylistId = MutableStateFlow<Long?>(null)
    private val snackbarMessage = MutableStateFlow<String?>(null)

    val playbackState: StateFlow<PlaybackUiState> = playerController.state

    private val filterFlow = combine(
        searchQuery,
        selectedGroup,
        isImporting,
        refreshingPlaylistId,
        snackbarMessage
    ) { query, group, importing, refreshingId, message ->
        FilterState(query, group, importing, refreshingId, message)
    }

    val uiState: StateFlow<MainUiState> = combine(
        repository.playlists,
        repository.allChannels,
        repository.favoriteChannels,
        repository.recentlyWatched,
        prefsRepository.preferences,
        filterFlow
    ) { values ->
        @Suppress("UNCHECKED_CAST")
        val playlists = values[0] as List<PlaylistEntity>
        @Suppress("UNCHECKED_CAST")
        val allChannels = values[1] as List<ChannelEntity>
        @Suppress("UNCHECKED_CAST")
        val favorites = values[2] as List<ChannelEntity>
        @Suppress("UNCHECKED_CAST")
        val recents = values[3] as List<ChannelEntity>
        val prefs = values[4] as PlayerPreferences
        val filter = values[5] as FilterState

        val distinctGroups = allChannels
            .map { it.groupTitle.trim() }
            .filter { it.isNotEmpty() }
            .distinct()
            .sorted()

        val activeGroup = filter.selectedGroup?.takeIf { it in distinctGroups }
        val normalizedQuery = filter.searchQuery.trim().lowercase()

        val filtered = allChannels.filter { channel ->
            val matchesGroup = activeGroup == null || channel.groupTitle.equals(activeGroup, ignoreCase = true)
            val matchesQuery = normalizedQuery.isEmpty() ||
                channel.name.lowercase().contains(normalizedQuery) ||
                channel.groupTitle.lowercase().contains(normalizedQuery)
            matchesGroup && matchesQuery
        }

        MainUiState(
            playlists = playlists,
            allChannels = allChannels,
            filteredChannels = filtered,
            favoriteChannels = favorites,
            recentlyWatched = recents,
            groups = distinctGroups,
            selectedGroup = activeGroup,
            searchQuery = filter.searchQuery,
            preferences = prefs,
            isImporting = filter.isImporting,
            refreshingPlaylistId = filter.refreshingPlaylistId,
            snackbarMessage = filter.snackbarMessage
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000),
        initialValue = MainUiState()
    )

    fun onSearchQueryChange(query: String) {
        searchQuery.value = query
    }

    fun onGroupSelected(group: String?) {
        selectedGroup.value = group
    }

    fun consumeSnackbar() {
        snackbarMessage.value = null
    }

    fun importRemotePlaylist(name: String, url: String) {
        val ctx = getApplication<Application>()
        if (name.isBlank()) {
            snackbarMessage.value = ctx.getString(R.string.error_empty_name)
            return
        }
        if (!M3uParser.isSupportedStreamUri(url.trim())) {
            snackbarMessage.value = ctx.getString(R.string.error_invalid_url)
            return
        }

        viewModelScope.launch {
            isImporting.value = true
            val result = repository.importRemotePlaylist(
                name = name,
                url = url,
                userAgent = uiState.value.preferences.userAgent
            )
            isImporting.value = false
            result.onSuccess { count ->
                snackbarMessage.value = ctx.getString(R.string.msg_playlist_imported, count)
            }.onFailure { err ->
                snackbarMessage.value = ctx.getString(
                    R.string.error_import_failed,
                    err.localizedMessage ?: "Unknown error"
                )
            }
        }
    }

    fun importLocalFile(uri: Uri, displayName: String) {
        val ctx = getApplication<Application>()
        viewModelScope.launch {
            isImporting.value = true
            val result = repository.importLocalM3uFile(uri, displayName)
            isImporting.value = false
            result.onSuccess { count ->
                snackbarMessage.value = ctx.getString(R.string.msg_playlist_imported, count)
            }.onFailure { err ->
                snackbarMessage.value = ctx.getString(
                    R.string.error_import_failed,
                    err.localizedMessage ?: "Unknown error"
                )
            }
        }
    }

    fun addDirectStream(name: String, url: String, group: String, onChannelAdded: (Long) -> Unit = {}) {
        val ctx = getApplication<Application>()
        if (name.isBlank()) {
            snackbarMessage.value = ctx.getString(R.string.error_empty_name)
            return
        }
        if (!M3uParser.isSupportedStreamUri(url.trim())) {
            snackbarMessage.value = ctx.getString(R.string.error_invalid_url)
            return
        }
        viewModelScope.launch {
            isImporting.value = true
            val directTitle = ctx.getString(R.string.custom_streams_playlist)
            val resolvedGroup = group.ifBlank { ctx.getString(R.string.dialog_channel_group_default) }
            val result = repository.addDirectChannel(name, url, resolvedGroup, directTitle)
            isImporting.value = false
            result.onSuccess { channelId ->
                snackbarMessage.value = ctx.getString(R.string.msg_playlist_imported, 1)
                onChannelAdded(channelId)
            }.onFailure { err ->
                snackbarMessage.value = ctx.getString(
                    R.string.error_import_failed,
                    err.localizedMessage ?: "Unknown error"
                )
            }
        }
    }

    fun loadOpenSampleStreams() {
        val ctx = getApplication<Application>()
        viewModelScope.launch {
            isImporting.value = true
            val title = ctx.getString(R.string.open_samples_playlist)
            repository.loadOpenSampleStreams(title)
                .onSuccess {
                    snackbarMessage.value = ctx.getString(R.string.msg_samples_loaded)
                }
                .onFailure { err ->
                    snackbarMessage.value = ctx.getString(
                        R.string.error_import_failed,
                        err.localizedMessage ?: "Error"
                    )
                }
            isImporting.value = false
        }
    }

    fun refreshPlaylist(playlist: PlaylistEntity) {
        val ctx = getApplication<Application>()
        viewModelScope.launch {
            refreshingPlaylistId.value = playlist.id
            repository.refreshPlaylist(playlist.id, uiState.value.preferences.userAgent)
                .onSuccess { count ->
                    snackbarMessage.value = ctx.getString(
                        R.string.msg_playlist_refreshed,
                        playlist.name,
                        count
                    )
                }
                .onFailure { err ->
                    snackbarMessage.value = ctx.getString(
                        R.string.error_import_failed,
                        err.localizedMessage ?: "Error"
                    )
                }
            refreshingPlaylistId.value = null
        }
    }

    fun deletePlaylist(playlistId: Long) {
        viewModelScope.launch {
            repository.deletePlaylist(playlistId)
        }
    }

    fun deleteChannel(channelId: Long) {
        viewModelScope.launch {
            repository.deleteChannel(channelId)
        }
    }

    fun toggleFavorite(channel: ChannelEntity) {
        viewModelScope.launch {
            val newState = !channel.isFavorite
            repository.toggleFavorite(channel.id, channel.isFavorite)
            if (playbackState.value.currentChannel?.id == channel.id) {
                playerController.updateFavoriteState(newState)
            }
        }
    }

    fun playChannelById(channelId: Long) {
        viewModelScope.launch {
            val channel = repository.getChannelById(channelId) ?: return@launch
            playChannel(channel)
        }
    }

    fun playChannel(channel: ChannelEntity) {
        val prefs = uiState.value.preferences
        playerController.playChannel(
            channel = channel,
            autoPlay = prefs.autoPlay,
            userAgent = prefs.userAgent
        )
        viewModelScope.launch {
            repository.markWatched(channel.id)
        }
    }

    fun setDarkMode(enabled: Boolean) {
        viewModelScope.launch { prefsRepository.setDarkMode(enabled) }
    }

    fun setAutoPlay(enabled: Boolean) {
        viewModelScope.launch { prefsRepository.setAutoPlay(enabled) }
    }

    fun setUserAgent(userAgent: String) {
        viewModelScope.launch { prefsRepository.setUserAgent(userAgent) }
    }

    fun clearWatchHistory() {
        val ctx = getApplication<Application>()
        viewModelScope.launch {
            repository.clearWatchHistory()
            snackbarMessage.value = ctx.getString(R.string.settings_cleared)
        }
    }

    override fun onCleared() {
        super.onCleared()
        playerController.release()
    }

    private data class FilterState(
        val searchQuery: String,
        val selectedGroup: String?,
        val isImporting: Boolean,
        val refreshingPlaylistId: Long?,
        val snackbarMessage: String?
    )
}
