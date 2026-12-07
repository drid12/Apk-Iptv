package com.example

import android.net.Uri
import android.os.Bundle
import android.provider.OpenableColumns
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.QueueMusic
import androidx.compose.material.icons.automirrored.outlined.QueueMusic
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.LiveTv
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.outlined.FavoriteBorder
import androidx.compose.material.icons.outlined.LiveTv
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material3.CenterAlignedTopAppBar
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.NavDestination.Companion.hasRoute
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import androidx.navigation.toRoute
import com.example.ui.StreamPulseViewModel
import com.example.ui.components.AddDirectStreamDialog
import com.example.ui.components.AddM3uPlaylistDialog
import com.example.ui.components.MiniNowPlayingBar
import com.example.ui.navigation.ChannelsRoute
import com.example.ui.navigation.FavoritesRoute
import com.example.ui.navigation.PlayerRoute
import com.example.ui.navigation.PlaylistsRoute
import com.example.ui.navigation.SettingsRoute
import com.example.ui.screens.ChannelsScreen
import com.example.ui.screens.FavoritesScreen
import com.example.ui.screens.PlayerScreen
import com.example.ui.screens.PlaylistsScreen
import com.example.ui.screens.SettingsScreen
import com.example.ui.theme.StreamPulseTheme

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            StreamPulseApp()
        }
    }
}

private data class NavTabItem(
    val route: Any,
    val labelRes: Int,
    val selectedIcon: ImageVector,
    val unselectedIcon: ImageVector,
    val testTag: String
)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun StreamPulseApp(
    viewModel: StreamPulseViewModel = viewModel()
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val playbackState by viewModel.playbackState.collectAsStateWithLifecycle()
    val navController = rememberNavController()
    val snackbarHostState = remember { SnackbarHostState() }
    val context = LocalContext.current

    var showAddM3uDialog by remember { mutableStateOf(false) }
    var showAddStreamDialog by remember { mutableStateOf(false) }

    val filePickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri: Uri? ->
        if (uri != null) {
            val fileName = resolveDisplayName(context, uri)
            viewModel.importLocalFile(uri, fileName)
        }
    }

    val openLocalFilePicker = {
        filePickerLauncher.launch(
            arrayOf(
                "audio/x-mpegurl",
                "application/vnd.apple.mpegurl",
                "application/x-mpegurl",
                "text/plain",
                "*/*"
            )
        )
    }

    LaunchedEffect(uiState.snackbarMessage) {
        val message = uiState.snackbarMessage
        if (message != null) {
            snackbarHostState.showSnackbar(message)
            viewModel.consumeSnackbar()
        }
    }

    val tabs = remember {
        listOf(
            NavTabItem(
                route = ChannelsRoute,
                labelRes = R.string.nav_channels,
                selectedIcon = Icons.Filled.LiveTv,
                unselectedIcon = Icons.Outlined.LiveTv,
                testTag = "nav_channels_tab"
            ),
            NavTabItem(
                route = FavoritesRoute,
                labelRes = R.string.nav_favorites,
                selectedIcon = Icons.Filled.Favorite,
                unselectedIcon = Icons.Outlined.FavoriteBorder,
                testTag = "nav_favorites_tab"
            ),
            NavTabItem(
                route = PlaylistsRoute,
                labelRes = R.string.nav_playlists,
                selectedIcon = Icons.AutoMirrored.Filled.QueueMusic,
                unselectedIcon = Icons.AutoMirrored.Outlined.QueueMusic,
                testTag = "nav_playlists_tab"
            ),
            NavTabItem(
                route = SettingsRoute,
                labelRes = R.string.nav_settings,
                selectedIcon = Icons.Filled.Settings,
                unselectedIcon = Icons.Outlined.Settings,
                testTag = "nav_settings_tab"
            )
        )
    }

    val navBackStackEntry by navController.currentBackStackEntryAsState()
    val currentDestination = navBackStackEntry?.destination
    val isPlayerDestination = currentDestination?.hasRoute<PlayerRoute>() == true

    StreamPulseTheme(darkTheme = uiState.preferences.isDarkMode) {
        BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
            val useNavigationRail = maxWidth >= 600.dp

            Scaffold(
                contentWindowInsets = WindowInsets.safeDrawing,
                snackbarHost = { SnackbarHost(hostState = snackbarHostState) },
                topBar = {
                    if (!isPlayerDestination) {
                        CenterAlignedTopAppBar(
                            title = {
                                Text(
                                    text = stringResource(R.string.app_name),
                                    style = MaterialTheme.typography.titleLarge.copy(
                                        fontWeight = FontWeight.Bold
                                    )
                                )
                            },
                            colors = TopAppBarDefaults.centerAlignedTopAppBarColors(
                                containerColor = MaterialTheme.colorScheme.background
                            )
                        )
                    }
                },
                bottomBar = {
                    if (!isPlayerDestination && !useNavigationRail) {
                        Column {
                            MiniNowPlayingBar(
                                playbackState = playbackState,
                                onOpenPlayer = { id ->
                                    navController.navigate(PlayerRoute(id))
                                },
                                onTogglePlayPause = { viewModel.playerController.togglePlayPause() },
                                onClose = { viewModel.playerController.pause() }
                            )
                            NavigationBar(
                                windowInsets = WindowInsets.navigationBars,
                                containerColor = MaterialTheme.colorScheme.surfaceContainerLow
                            ) {
                                tabs.forEach { tab ->
                                    val selected = currentDestination?.hasRoute(tab.route::class) == true
                                    NavigationBarItem(
                                        selected = selected,
                                        onClick = {
                                            navController.navigate(tab.route) {
                                                popUpTo(navController.graph.findStartDestination().id) {
                                                    saveState = true
                                                }
                                                launchSingleTop = true
                                                restoreState = true
                                            }
                                        },
                                        icon = {
                                            Icon(
                                                imageVector = if (selected) tab.selectedIcon else tab.unselectedIcon,
                                                contentDescription = stringResource(tab.labelRes)
                                            )
                                        },
                                        label = { Text(stringResource(tab.labelRes)) },
                                        modifier = Modifier.testTag(tab.testTag)
                                    )
                                }
                            }
                        }
                    }
                }
            ) { innerPadding ->
                Row(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(innerPadding)
                ) {
                    if (!isPlayerDestination && useNavigationRail) {
                        NavigationRail(
                            containerColor = MaterialTheme.colorScheme.surfaceContainerLow
                        ) {
                            tabs.forEach { tab ->
                                val selected = currentDestination?.hasRoute(tab.route::class) == true
                                NavigationRailItem(
                                    selected = selected,
                                    onClick = {
                                        navController.navigate(tab.route) {
                                            popUpTo(navController.graph.findStartDestination().id) {
                                                saveState = true
                                            }
                                            launchSingleTop = true
                                            restoreState = true
                                        }
                                    },
                                    icon = {
                                        Icon(
                                            imageVector = if (selected) tab.selectedIcon else tab.unselectedIcon,
                                            contentDescription = stringResource(tab.labelRes)
                                        )
                                    },
                                    label = { Text(stringResource(tab.labelRes)) },
                                    modifier = Modifier.testTag(tab.testTag)
                                )
                            }
                        }
                    }

                    Box(modifier = Modifier.weight(1f).fillMaxSize()) {
                        NavHost(
                            navController = navController,
                            startDestination = ChannelsRoute,
                            modifier = Modifier.fillMaxSize()
                        ) {
                            composable<ChannelsRoute> {
                                ChannelsScreen(
                                    uiState = uiState,
                                    currentPlayingChannelId = playbackState.currentChannel?.id,
                                    onSearchQueryChange = viewModel::onSearchQueryChange,
                                    onGroupSelected = viewModel::onGroupSelected,
                                    onChannelClick = { channel ->
                                        viewModel.playChannel(channel)
                                        navController.navigate(PlayerRoute(channel.id))
                                    },
                                    onToggleFavorite = viewModel::toggleFavorite,
                                    onAddM3uClick = { showAddM3uDialog = true },
                                    onImportFileClick = openLocalFilePicker,
                                    onAddStreamClick = { showAddStreamDialog = true },
                                    onLoadSamplesClick = viewModel::loadOpenSampleStreams
                                )
                            }

                            composable<FavoritesRoute> {
                                FavoritesScreen(
                                    favorites = uiState.favoriteChannels,
                                    currentPlayingChannelId = playbackState.currentChannel?.id,
                                    onChannelClick = { channel ->
                                        viewModel.playChannel(channel)
                                        navController.navigate(PlayerRoute(channel.id))
                                    },
                                    onToggleFavorite = viewModel::toggleFavorite
                                )
                            }

                            composable<PlaylistsRoute> {
                                PlaylistsScreen(
                                    playlists = uiState.playlists,
                                    refreshingPlaylistId = uiState.refreshingPlaylistId,
                                    onAddM3uClick = { showAddM3uDialog = true },
                                    onImportFileClick = openLocalFilePicker,
                                    onAddStreamClick = { showAddStreamDialog = true },
                                    onRefreshPlaylist = viewModel::refreshPlaylist,
                                    onDeletePlaylist = viewModel::deletePlaylist
                                )
                            }

                            composable<SettingsRoute> {
                                SettingsScreen(
                                    preferences = uiState.preferences,
                                    onDarkModeChange = viewModel::setDarkMode,
                                    onAutoPlayChange = viewModel::setAutoPlay,
                                    onSaveUserAgent = viewModel::setUserAgent,
                                    onClearHistory = viewModel::clearWatchHistory
                                )
                            }

                            composable<PlayerRoute> { backStackEntry ->
                                val route: PlayerRoute = backStackEntry.toRoute()
                                PlayerScreen(
                                    channelId = route.channelId,
                                    allChannels = uiState.allChannels,
                                    playbackState = playbackState,
                                    playerController = viewModel.playerController,
                                    onLoadChannelById = viewModel::playChannelById,
                                    onSwitchChannel = { nextChannel ->
                                        viewModel.playChannel(nextChannel)
                                    },
                                    onToggleFavorite = viewModel::toggleFavorite,
                                    onNavigateBack = { navController.popBackStack() }
                                )
                            }
                        }
                    }
                }
            }

            if (showAddM3uDialog) {
                AddM3uPlaylistDialog(
                    onDismiss = { showAddM3uDialog = false },
                    onConfirm = { name, url ->
                        viewModel.importRemotePlaylist(name, url)
                        showAddM3uDialog = false
                    }
                )
            }

            if (showAddStreamDialog) {
                AddDirectStreamDialog(
                    onDismiss = { showAddStreamDialog = false },
                    onConfirm = { name, url, group ->
                        viewModel.addDirectStream(name, url, group)
                        showAddStreamDialog = false
                    }
                )
            }
        }
    }
}

private fun resolveDisplayName(context: android.content.Context, uri: Uri): String {
    var result: String? = null
    context.contentResolver.query(uri, null, null, null, null)?.use { cursor ->
        if (cursor.moveToFirst()) {
            val idx = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
            if (idx >= 0) {
                result = cursor.getString(idx)
            }
        }
    }
    val raw = result ?: uri.lastPathSegment ?: "Playlist"
    return raw.substringBeforeLast('.').ifBlank { "Local Playlist" }
}
