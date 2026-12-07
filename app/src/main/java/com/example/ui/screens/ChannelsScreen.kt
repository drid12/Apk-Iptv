package com.example.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.data.local.ChannelEntity
import com.example.ui.MainUiState
import com.example.ui.components.BroadcastHeroBanner
import com.example.ui.components.ChannelCard
import com.example.ui.components.EmptyChannelsState
import com.example.ui.components.RecentlyWatchedStrip

@Composable
fun ChannelsScreen(
    uiState: MainUiState,
    currentPlayingChannelId: Long?,
    onSearchQueryChange: (String) -> Unit,
    onGroupSelected: (String?) -> Unit,
    onChannelClick: (ChannelEntity) -> Unit,
    onToggleFavorite: (ChannelEntity) -> Unit,
    onAddM3uClick: () -> Unit,
    onImportFileClick: () -> Unit,
    onAddStreamClick: () -> Unit,
    onLoadSamplesClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    BoxWithConstraints(modifier = modifier.fillMaxSize()) {
        val columnCount = when {
            maxWidth >= 840.dp -> 3
            maxWidth >= 560.dp -> 2
            else -> 1
        }

        Column(modifier = Modifier.fillMaxSize()) {
            if (uiState.isImporting) {
                LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
            }

            LazyVerticalGrid(
                columns = GridCells.Fixed(columnCount),
                contentPadding = PaddingValues(horizontal = 16.dp, vertical = 14.dp),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
                modifier = Modifier.fillMaxSize()
            ) {
                item(span = { GridItemSpan(columnCount) }) {
                    BroadcastHeroBanner(
                        onAddM3uClick = onAddM3uClick,
                        onImportFileClick = onImportFileClick,
                        onAddStreamClick = onAddStreamClick
                    )
                }

                if (uiState.allChannels.isEmpty()) {
                    item(span = { GridItemSpan(columnCount) }) {
                        EmptyChannelsState(
                            onAddM3uClick = onAddM3uClick,
                            onImportFileClick = onImportFileClick,
                            onLoadSamplesClick = onLoadSamplesClick
                        )
                    }
                } else {
                    if (uiState.recentlyWatched.isNotEmpty()) {
                        item(span = { GridItemSpan(columnCount) }) {
                            RecentlyWatchedStrip(
                                channels = uiState.recentlyWatched,
                                onChannelClick = onChannelClick
                            )
                        }
                    }

                    item(span = { GridItemSpan(columnCount) }) {
                        OutlinedTextField(
                            value = uiState.searchQuery,
                            onValueChange = onSearchQueryChange,
                            placeholder = { Text(stringResource(R.string.search_channels_hint)) },
                            leadingIcon = {
                                Icon(Icons.Default.Search, contentDescription = null)
                            },
                            trailingIcon = {
                                if (uiState.searchQuery.isNotEmpty()) {
                                    IconButton(onClick = { onSearchQueryChange("") }) {
                                        Icon(
                                            Icons.Default.Close,
                                            contentDescription = stringResource(R.string.action_cancel)
                                        )
                                    }
                                }
                            },
                            singleLine = true,
                            shape = RoundedCornerShape(16.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("channel_search_input")
                        )
                    }

                    if (uiState.groups.isNotEmpty()) {
                        item(span = { GridItemSpan(columnCount) }) {
                            LazyRow(
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                item {
                                    FilterChip(
                                        selected = uiState.selectedGroup == null,
                                        onClick = { onGroupSelected(null) },
                                        label = { Text(stringResource(R.string.all_groups)) }
                                    )
                                }
                                items(uiState.groups, key = { "group_$it" }) { group ->
                                    FilterChip(
                                        selected = uiState.selectedGroup == group,
                                        onClick = {
                                            onGroupSelected(if (uiState.selectedGroup == group) null else group)
                                        },
                                        label = { Text(group) }
                                    )
                                }
                            }
                        }
                    }

                    item(span = { GridItemSpan(columnCount) }) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = stringResource(R.string.nav_channels),
                                style = MaterialTheme.typography.titleLarge
                            )
                            Text(
                                text = stringResource(R.string.channels_count, uiState.filteredChannels.size),
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }

                    items(uiState.filteredChannels, key = { it.id }) { channel ->
                        ChannelCard(
                            channel = channel,
                            isCurrentlyPlaying = channel.id == currentPlayingChannelId,
                            onClick = { onChannelClick(channel) },
                            onToggleFavorite = { onToggleFavorite(channel) }
                        )
                    }
                }
            }
        }
    }
}
