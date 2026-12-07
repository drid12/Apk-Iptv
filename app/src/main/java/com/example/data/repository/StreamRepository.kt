package com.example.data.repository

import android.content.Context
import android.net.Uri
import com.example.data.local.ChannelEntity
import com.example.data.local.PlaylistEntity
import com.example.data.local.StreamDao
import com.example.data.m3u.M3uParser
import com.example.data.m3u.OpenTestStreams
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.IOException
import java.util.concurrent.TimeUnit

class StreamRepository(
    private val context: Context,
    private val streamDao: StreamDao
) {
    private val httpClient: OkHttpClient = OkHttpClient.Builder()
        .connectTimeout(15, TimeUnit.SECONDS)
        .readTimeout(25, TimeUnit.SECONDS)
        .followRedirects(true)
        .followSslRedirects(true)
        .build()

    val playlists: Flow<List<PlaylistEntity>> = streamDao.observePlaylists()
    val allChannels: Flow<List<ChannelEntity>> = streamDao.observeAllChannels()
    val favoriteChannels: Flow<List<ChannelEntity>> = streamDao.observeFavoriteChannels()
    val recentlyWatched: Flow<List<ChannelEntity>> = streamDao.observeRecentlyWatched()

    suspend fun importRemotePlaylist(
        name: String,
        url: String,
        userAgent: String
    ): Result<Int> = withContext(Dispatchers.IO) {
        runCatching {
            val request = Request.Builder()
                .url(url.trim())
                .header("User-Agent", userAgent.ifBlank { "StreamPulse/1.0" })
                .build()

            val bodyText = httpClient.newCall(request).execute().use { response ->
                if (!response.isSuccessful) {
                    throw IOException("HTTP ${response.code}")
                }
                response.body?.string() ?: throw IOException("Empty playlist response")
            }

            val parsed = M3uParser.parse(bodyText, defaultGroup = name.trim())
            if (parsed.isEmpty()) {
                throw IllegalArgumentException("No valid streams found in playlist")
            }

            val now = System.currentTimeMillis()
            val playlistId = streamDao.insertPlaylist(
                PlaylistEntity(
                    name = name.trim(),
                    sourceUri = url.trim(),
                    isLocalFile = false,
                    channelCount = parsed.size,
                    lastRefreshedAt = now
                )
            )
            val entities = parsed.map { item ->
                ChannelEntity(
                    playlistId = playlistId,
                    name = item.name,
                    streamUrl = item.streamUrl,
                    groupTitle = item.groupTitle,
                    logoUrl = item.logoUrl,
                    tvgId = item.tvgId,
                    addedAt = now
                )
            }
            streamDao.insertChannels(entities)
            entities.size
        }
    }

    suspend fun importLocalM3uFile(
        uri: Uri,
        displayName: String
    ): Result<Int> = withContext(Dispatchers.IO) {
        runCatching {
            val content = context.contentResolver.openInputStream(uri)?.use { stream ->
                stream.bufferedReader().readText()
            } ?: throw IOException("Unable to read selected file")

            val parsed = M3uParser.parse(content, defaultGroup = displayName)
            if (parsed.isEmpty()) {
                throw IllegalArgumentException("No valid streams found in file")
            }

            val now = System.currentTimeMillis()
            val playlistId = streamDao.insertPlaylist(
                PlaylistEntity(
                    name = displayName,
                    sourceUri = uri.toString(),
                    isLocalFile = true,
                    channelCount = parsed.size,
                    lastRefreshedAt = now
                )
            )
            val entities = parsed.map { item ->
                ChannelEntity(
                    playlistId = playlistId,
                    name = item.name,
                    streamUrl = item.streamUrl,
                    groupTitle = item.groupTitle,
                    logoUrl = item.logoUrl,
                    tvgId = item.tvgId,
                    addedAt = now
                )
            }
            streamDao.insertChannels(entities)
            entities.size
        }
    }

    suspend fun refreshPlaylist(playlistId: Long, userAgent: String): Result<Int> =
        withContext(Dispatchers.IO) {
            runCatching {
                val playlist = streamDao.getPlaylistById(playlistId)
                    ?: throw IllegalStateException("Playlist not found")
                if (playlist.isLocalFile || playlist.isSample) {
                    return@runCatching playlist.channelCount
                }

                val request = Request.Builder()
                    .url(playlist.sourceUri)
                    .header("User-Agent", userAgent.ifBlank { "StreamPulse/1.0" })
                    .build()

                val bodyText = httpClient.newCall(request).execute().use { response ->
                    if (!response.isSuccessful) {
                        throw IOException("HTTP ${response.code}")
                    }
                    response.body?.string() ?: throw IOException("Empty playlist response")
                }

                val parsed = M3uParser.parse(bodyText, defaultGroup = playlist.name)
                if (parsed.isEmpty()) {
                    throw IllegalArgumentException("Playlist returned zero streams")
                }

                val now = System.currentTimeMillis()
                val entities = parsed.map { item ->
                    ChannelEntity(
                        playlistId = playlistId,
                        name = item.name,
                        streamUrl = item.streamUrl,
                        groupTitle = item.groupTitle,
                        logoUrl = item.logoUrl,
                        tvgId = item.tvgId,
                        addedAt = now
                    )
                }
                streamDao.replacePlaylistChannels(playlistId, entities, now)
                entities.size
            }
        }

    suspend fun addDirectChannel(
        name: String,
        streamUrl: String,
        groupTitle: String,
        directPlaylistTitle: String
    ): Result<Long> = withContext(Dispatchers.IO) {
        runCatching {
            val now = System.currentTimeMillis()
            val existingDirect = streamDao.getCustomDirectPlaylist()
            val playlistId = existingDirect?.id ?: streamDao.insertPlaylist(
                PlaylistEntity(
                    name = directPlaylistTitle,
                    sourceUri = "direct://custom",
                    isLocalFile = true,
                    channelCount = 0,
                    lastRefreshedAt = now
                )
            )
            val channelId = streamDao.insertChannel(
                ChannelEntity(
                    playlistId = playlistId,
                    name = name.trim(),
                    streamUrl = streamUrl.trim(),
                    groupTitle = groupTitle.trim().ifBlank { "Custom" },
                    addedAt = now
                )
            )
            val count = streamDao.getChannelsForPlaylist(playlistId).size
            streamDao.updatePlaylistMeta(playlistId, count, now)
            channelId
        }
    }

    suspend fun loadOpenSampleStreams(samplePlaylistName: String): Result<Int> =
        withContext(Dispatchers.IO) {
            runCatching {
                val existing = streamDao.getSamplePlaylist()
                if (existing != null) {
                    return@runCatching existing.channelCount
                }
                val now = System.currentTimeMillis()
                val samples = OpenTestStreams.channels
                val playlistId = streamDao.insertPlaylist(
                    PlaylistEntity(
                        name = samplePlaylistName,
                        sourceUri = "builtin://open-cc-samples",
                        isLocalFile = true,
                        isSample = true,
                        channelCount = samples.size,
                        lastRefreshedAt = now
                    )
                )
                val entities = samples.map { item ->
                    ChannelEntity(
                        playlistId = playlistId,
                        name = item.name,
                        streamUrl = item.streamUrl,
                        groupTitle = item.groupTitle,
                        logoUrl = item.logoUrl,
                        tvgId = item.tvgId,
                        addedAt = now
                    )
                }
                streamDao.insertChannels(entities)
                entities.size
            }
        }

    suspend fun deletePlaylist(playlistId: Long) = withContext(Dispatchers.IO) {
        streamDao.deletePlaylist(playlistId)
    }

    suspend fun deleteChannel(channelId: Long) = withContext(Dispatchers.IO) {
        val ch = streamDao.getChannelById(channelId)
        streamDao.deleteChannelById(channelId)
        if (ch != null) {
            val remaining = streamDao.getChannelsForPlaylist(ch.playlistId).size
            streamDao.updatePlaylistMeta(ch.playlistId, remaining, System.currentTimeMillis())
        }
    }

    suspend fun toggleFavorite(channelId: Long, current: Boolean) = withContext(Dispatchers.IO) {
        streamDao.setFavorite(channelId, !current)
    }

    suspend fun markWatched(channelId: Long) = withContext(Dispatchers.IO) {
        streamDao.markWatched(channelId, System.currentTimeMillis())
    }

    suspend fun clearWatchHistory() = withContext(Dispatchers.IO) {
        streamDao.clearWatchHistory()
    }

    suspend fun getChannelById(channelId: Long): ChannelEntity? = withContext(Dispatchers.IO) {
        streamDao.getChannelById(channelId)
    }
}
