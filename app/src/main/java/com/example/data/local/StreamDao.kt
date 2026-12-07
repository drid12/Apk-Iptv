package com.example.data.local

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Transaction
import kotlinx.coroutines.flow.Flow

@Dao
interface StreamDao {

    @Query("SELECT * FROM playlists ORDER BY lastRefreshedAt DESC")
    fun observePlaylists(): Flow<List<PlaylistEntity>>

    @Query("SELECT * FROM playlists WHERE id = :playlistId LIMIT 1")
    suspend fun getPlaylistById(playlistId: Long): PlaylistEntity?

    @Query("SELECT * FROM playlists WHERE isSample = 1 LIMIT 1")
    suspend fun getSamplePlaylist(): PlaylistEntity?

    @Query("SELECT * FROM playlists WHERE sourceUri = 'direct://custom' LIMIT 1")
    suspend fun getCustomDirectPlaylist(): PlaylistEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertPlaylist(playlist: PlaylistEntity): Long

    @Query("UPDATE playlists SET channelCount = :count, lastRefreshedAt = :timestamp WHERE id = :playlistId")
    suspend fun updatePlaylistMeta(playlistId: Long, count: Int, timestamp: Long)

    @Query("DELETE FROM playlists WHERE id = :playlistId")
    suspend fun deletePlaylist(playlistId: Long)

    @Query("SELECT * FROM channels ORDER BY name ASC")
    fun observeAllChannels(): Flow<List<ChannelEntity>>

    @Query("SELECT * FROM channels WHERE isFavorite = 1 ORDER BY name ASC")
    fun observeFavoriteChannels(): Flow<List<ChannelEntity>>

    @Query("SELECT * FROM channels WHERE lastWatchedAt IS NOT NULL ORDER BY lastWatchedAt DESC LIMIT 12")
    fun observeRecentlyWatched(): Flow<List<ChannelEntity>>

    @Query("SELECT * FROM channels WHERE id = :channelId LIMIT 1")
    suspend fun getChannelById(channelId: Long): ChannelEntity?

    @Query("SELECT * FROM channels WHERE playlistId = :playlistId")
    suspend fun getChannelsForPlaylist(playlistId: Long): List<ChannelEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertChannels(channels: List<ChannelEntity>)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertChannel(channel: ChannelEntity): Long

    @Query("DELETE FROM channels WHERE playlistId = :playlistId")
    suspend fun deleteChannelsForPlaylist(playlistId: Long)

    @Query("DELETE FROM channels WHERE id = :channelId")
    suspend fun deleteChannelById(channelId: Long)

    @Query("UPDATE channels SET isFavorite = :isFavorite WHERE id = :channelId")
    suspend fun setFavorite(channelId: Long, isFavorite: Boolean)

    @Query("UPDATE channels SET lastWatchedAt = :timestamp WHERE id = :channelId")
    suspend fun markWatched(channelId: Long, timestamp: Long)

    @Query("UPDATE channels SET lastWatchedAt = NULL")
    suspend fun clearWatchHistory()

    @Transaction
    suspend fun replacePlaylistChannels(
        playlistId: Long,
        newChannels: List<ChannelEntity>,
        timestamp: Long
    ) {
        val existingFavorites = getChannelsForPlaylist(playlistId)
            .filter { it.isFavorite }
            .map { it.streamUrl }
            .toSet()

        deleteChannelsForPlaylist(playlistId)
        val merged = newChannels.map { ch ->
            if (ch.streamUrl in existingFavorites) ch.copy(isFavorite = true) else ch
        }
        insertChannels(merged)
        updatePlaylistMeta(playlistId, merged.size, timestamp)
    }
}
