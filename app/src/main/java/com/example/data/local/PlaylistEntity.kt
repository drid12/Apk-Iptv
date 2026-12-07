package com.example.data.local

import androidx.room.Entity
import androidx.room.PrimaryKey

@Entity(tableName = "playlists")
data class PlaylistEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0L,
    val name: String,
    val sourceUri: String,
    val isLocalFile: Boolean = false,
    val isSample: Boolean = false,
    val channelCount: Int = 0,
    val lastRefreshedAt: Long = System.currentTimeMillis()
)
