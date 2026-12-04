package injecsia.pro.navigation

import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.NavigationRailItemDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.navigation.NavDestination.Companion.hierarchy
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.NavHostController
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.navigation
import androidx.navigation.compose.rememberNavController
import android.app.Application
import android.net.Uri
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.NavType
import androidx.navigation.navArgument
import injecsia.pro.core.model.AudioCategoryTab
import injecsia.pro.core.ui.WindowWidthClass
import injecsia.pro.core.ui.calculateWindowWidthClass
import injecsia.pro.feature.audio.AudioAllSongsScreen
import injecsia.pro.feature.audio.AudioCategoryGroupsScreen
import injecsia.pro.feature.audio.AudioGroupTracksScreen
import injecsia.pro.feature.audio.AudioHomeScreen
import injecsia.pro.feature.audio.AudioSearchScreen
import injecsia.pro.feature.audio.AudioTrackCollectionScreen
import injecsia.pro.feature.audio.AudioViewModel
import injecsia.pro.feature.audio.NowPlayingScreen
import injecsia.pro.feature.audio.NowPlayingViewModel
import injecsia.pro.feature.audio.PlaybackHistoryScreen
import injecsia.pro.feature.audio.PlaylistDetailScreen
import injecsia.pro.feature.audio.PlaylistViewModel
import injecsia.pro.feature.audio.PlaylistsScreen
import injecsia.pro.feature.audio.QueueScreen
import injecsia.pro.feature.audio.SmartPlaylistDetailScreen
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import injecsia.pro.feature.audio.audiobook.AudiobookViewModel
import injecsia.pro.feature.audio.audiobook.AudiobooksScreen
import injecsia.pro.feature.audio.audiophile.AudioPathInspectorScreen
import injecsia.pro.feature.audio.audiophile.AudiophileOutputScreen
import injecsia.pro.feature.audio.audiophile.AudiophileViewModel
import injecsia.pro.feature.audio.components.SleepTimerBottomSheet
import injecsia.pro.feature.audio.cue.CueManagerScreen
import injecsia.pro.feature.audio.cue.CueManagerViewModel
import injecsia.pro.feature.audio.dsp.DspSettingsViewModel
import injecsia.pro.feature.audio.dsp.DspStudioScreen
import injecsia.pro.feature.audio.files.FileManagerScreen
import injecsia.pro.feature.audio.files.FileManagerViewModel
import injecsia.pro.feature.audio.lyrics.LyricsAndKaraokeScreen
import injecsia.pro.feature.audio.lyrics.LyricsViewModel
import injecsia.pro.feature.audio.podcast.PodcastViewModel
import injecsia.pro.feature.audio.podcast.PodcastsScreen
import injecsia.pro.feature.audio.radio.InternetRadioScreen
import injecsia.pro.feature.audio.radio.RadioViewModel
import injecsia.pro.feature.audio.tag.AudioFileInfoScreen
import injecsia.pro.feature.audio.tag.BatchTagEditorScreen
import injecsia.pro.feature.audio.tag.TagAuditHistoryScreen
import injecsia.pro.feature.audio.tag.TagEditorScreen
import injecsia.pro.feature.audio.tag.TagEditorViewModel
import injecsia.pro.feature.audio.visualizer.VisualizerScreen
import injecsia.pro.feature.audio.visualizer.VisualizerViewModel
import injecsia.pro.feature.editor.EditorHomeScreen
import injecsia.pro.feature.settings.SettingsAboutScreen
import injecsia.pro.feature.settings.SettingsAudioScreen
import injecsia.pro.feature.settings.SettingsAuthorScreen
import injecsia.pro.feature.settings.SettingsEditorScreen
import injecsia.pro.feature.settings.SettingsGeneralScreen
import injecsia.pro.feature.settings.SettingsHomeScreen
import injecsia.pro.feature.settings.SettingsLicenseScreen
import injecsia.pro.feature.settings.SettingsVideoScreen
import injecsia.pro.feature.video.VideoHomeScreen

@Composable
fun InjecsiaAppShell(
    modifier: Modifier = Modifier,
    navController: NavHostController = rememberNavController(),
) {
    val navBackStackEntry by navController.currentBackStackEntryAsState()
    val currentDestination = navBackStackEntry?.destination

    val onSelectTab: (TopLevelDestination) -> Unit = { destination ->
        val isSelected = currentDestination?.hierarchy?.any { it.route == destination.route } == true
        if (isSelected && destination == TopLevelDestination.SETTINGS) {
            navController.popBackStack(SETTINGS_HOME_ROUTE, inclusive = false)
        } else if (isSelected && destination == TopLevelDestination.AUDIO) {
            navController.popBackStack(AUDIO_LIBRARY_ROUTE, inclusive = false)
        } else if (!isSelected) {
            navController.navigate(destination.route) {
                popUpTo(navController.graph.findStartDestination().id) {
                    saveState = true
                }
                launchSingleTop = true
                restoreState = true
            }
        }
    }

    BoxWithConstraints(modifier = modifier.fillMaxSize()) {
        val widthClass = calculateWindowWidthClass(maxWidth)
        val useNavRail = widthClass != WindowWidthClass.Compact

        Scaffold(
            modifier = Modifier.fillMaxSize(),
            contentWindowInsets = WindowInsets.safeDrawing,
            containerColor = MaterialTheme.colorScheme.background,
            bottomBar = {
                if (!useNavRail) {
                    InjecsiaBottomBar(
                        currentHierarchyContains = { route ->
                            currentDestination?.hierarchy?.any { it.route == route } == true
                        },
                        onSelectTab = onSelectTab,
                    )
                }
            },
        ) { innerPadding ->
            Row(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding),
            ) {
                if (useNavRail) {
                    InjecsiaNavigationRail(
                        currentHierarchyContains = { route ->
                            currentDestination?.hierarchy?.any { it.route == route } == true
                        },
                        onSelectTab = onSelectTab,
                    )
                }

                Box(modifier = Modifier.weight(1f).fillMaxHeight()) {
                    InjecsiaNavHost(navController = navController)
                }
            }
        }
    }
}

@Composable
private fun InjecsiaBottomBar(
    currentHierarchyContains: (String) -> Boolean,
    onSelectTab: (TopLevelDestination) -> Unit,
) {
    NavigationBar(
        modifier = Modifier.testTag("bottom_navigation_bar"),
        containerColor = MaterialTheme.colorScheme.surface,
        contentColor = MaterialTheme.colorScheme.onSurface,
        tonalElevation = 2.dp,
        windowInsets = WindowInsets.navigationBars,
    ) {
        TopLevelDestination.entries.forEach { destination ->
            val selected = currentHierarchyContains(destination.route)
            val label = stringResource(destination.labelRes)
            NavigationBarItem(
                selected = selected,
                onClick = { onSelectTab(destination) },
                modifier = Modifier.testTag(destination.testTag),
                icon = {
                    Icon(
                        imageVector = if (selected) destination.selectedIcon else destination.unselectedIcon,
                        contentDescription = label,
                    )
                },
                label = {
                    Text(
                        text = label,
                        style = MaterialTheme.typography.labelMedium,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                },
                colors = NavigationBarItemDefaults.colors(
                    selectedIconColor = MaterialTheme.colorScheme.primary,
                    selectedTextColor = MaterialTheme.colorScheme.primary,
                    indicatorColor = MaterialTheme.colorScheme.primaryContainer,
                    unselectedIconColor = MaterialTheme.colorScheme.onSurfaceVariant,
                    unselectedTextColor = MaterialTheme.colorScheme.onSurfaceVariant,
                ),
            )
        }
    }
}

@Composable
private fun InjecsiaNavigationRail(
    currentHierarchyContains: (String) -> Boolean,
    onSelectTab: (TopLevelDestination) -> Unit,
) {
    NavigationRail(
        modifier = Modifier
            .fillMaxHeight()
            .testTag("navigation_rail"),
        containerColor = MaterialTheme.colorScheme.surface,
        contentColor = MaterialTheme.colorScheme.onSurface,
    ) {
        TopLevelDestination.entries.forEach { destination ->
            val selected = currentHierarchyContains(destination.route)
            val label = stringResource(destination.labelRes)
            NavigationRailItem(
                selected = selected,
                onClick = { onSelectTab(destination) },
                modifier = Modifier.testTag(destination.testTag),
                icon = {
                    Icon(
                        imageVector = if (selected) destination.selectedIcon else destination.unselectedIcon,
                        contentDescription = label,
                    )
                },
                label = {
                    Text(
                        text = label,
                        style = MaterialTheme.typography.labelMedium,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                },
                colors = NavigationRailItemDefaults.colors(
                    selectedIconColor = MaterialTheme.colorScheme.primary,
                    selectedTextColor = MaterialTheme.colorScheme.primary,
                    indicatorColor = MaterialTheme.colorScheme.primaryContainer,
                    unselectedIconColor = MaterialTheme.colorScheme.onSurfaceVariant,
                    unselectedTextColor = MaterialTheme.colorScheme.onSurfaceVariant,
                ),
            )
        }
    }
}

@Composable
fun InjecsiaNavHost(
    navController: NavHostController,
    modifier: Modifier = Modifier,
) {
    val application = LocalContext.current.applicationContext as Application
    val audioViewModel: AudioViewModel = viewModel(
        factory = AudioViewModel.factory(application),
    )
    val nowPlayingViewModel: NowPlayingViewModel = viewModel(
        factory = NowPlayingViewModel.factory(application),
    )
    val playlistViewModel: PlaylistViewModel = viewModel(
        factory = PlaylistViewModel.factory(application),
    )
    val tagEditorViewModel: TagEditorViewModel = viewModel(
        factory = TagEditorViewModel.factory(application),
    )
    val fileManagerViewModel: FileManagerViewModel = viewModel(
        factory = FileManagerViewModel.factory(application),
    )
    val dspSettingsViewModel: DspSettingsViewModel = viewModel(
        factory = DspSettingsViewModel.factory(application),
    )
    val audiophileViewModel: AudiophileViewModel = viewModel(
        factory = AudiophileViewModel.factory(application),
    )
    val lyricsViewModel: LyricsViewModel = viewModel(
        factory = LyricsViewModel.factory(application),
    )
    val cueManagerViewModel: CueManagerViewModel = viewModel(
        factory = CueManagerViewModel.factory(application),
    )
    val audiobookViewModel: AudiobookViewModel = viewModel(
        factory = AudiobookViewModel.factory(application),
    )
    val podcastViewModel: PodcastViewModel = viewModel(
        factory = PodcastViewModel.factory(application),
    )
    val radioViewModel: RadioViewModel = viewModel(
        factory = RadioViewModel.factory(application),
    )
    val visualizerViewModel: VisualizerViewModel = viewModel(
        factory = VisualizerViewModel.factory(application),
    )
    var showSharedSleepTimerSheet by remember { mutableStateOf(false) }
    val sharedSleepTimerState by nowPlayingViewModel.sleepTimerState.collectAsStateWithLifecycle()

    NavHost(
        navController = navController,
        startDestination = TopLevelDestination.AUDIO.route,
        modifier = modifier.fillMaxSize(),
        enterTransition = { fadeIn(animationSpec = tween(160)) },
        exitTransition = { fadeOut(animationSpec = tween(160)) },
        popEnterTransition = { fadeIn(animationSpec = tween(160)) },
        popExitTransition = { fadeOut(animationSpec = tween(160)) },
    ) {
        navigation(
            startDestination = AUDIO_LIBRARY_ROUTE,
            route = TopLevelDestination.AUDIO.route,
        ) {
            composable(AUDIO_LIBRARY_ROUTE) {
                AudioHomeScreen(
                    viewModel = audioViewModel,
                    onOpenCategory = { category ->
                        navController.navigate(category.route) {
                            launchSingleTop = true
                        }
                    },
                    onOpenSearch = {
                        navController.navigate(AUDIO_SEARCH_ROUTE) {
                            launchSingleTop = true
                        }
                    },
                    onOpenPlaylists = {
                        navController.navigate(AUDIO_PLAYLISTS_ROUTE) {
                            launchSingleTop = true
                        }
                    },
                    onOpenQueue = {
                        navController.navigate(AUDIO_QUEUE_ROUTE) {
                            launchSingleTop = true
                        }
                    },
                    onOpenNowPlaying = {
                        navController.navigate(AUDIO_NOW_PLAYING_ROUTE) {
                            launchSingleTop = true
                        }
                    },
                    onEditTags = { uri ->
                        navController.navigate(audioTagEditorRoute(uri)) { launchSingleTop = true }
                    },
                    onBatchEditTags = { uris ->
                        navController.navigate(audioBatchTagEditorRoute(uris)) { launchSingleTop = true }
                    },
                    onOpenFileManager = { uri ->
                        navController.navigate(audioFileManagerRoute(uri)) { launchSingleTop = true }
                    },
                    onOpenTechnicalInfo = { uri ->
                        navController.navigate(audioFileInfoRoute(uri)) { launchSingleTop = true }
                    },
                    onOpenTagAuditHistory = {
                        navController.navigate(AUDIO_TAG_AUDIT_ROUTE) { launchSingleTop = true }
                    },
                    onOpenDspStudio = {
                        navController.navigate(AUDIO_DSP_ROUTE) { launchSingleTop = true }
                    },
                    onOpenAudiophileOutput = {
                        navController.navigate(AUDIO_AUDIOPHILE_ROUTE) { launchSingleTop = true }
                    },
                    onOpenPathInspector = {
                        navController.navigate(AUDIO_PATH_INSPECTOR_ROUTE) { launchSingleTop = true }
                    },
                    onOpenLyrics = {
                        navController.navigate(AUDIO_LYRICS_ROUTE) { launchSingleTop = true }
                    },
                    onOpenCueManager = {
                        navController.navigate(AUDIO_CUE_ROUTE) { launchSingleTop = true }
                    },
                    onOpenAudiobooks = {
                        navController.navigate(AUDIO_AUDIOBOOKS_ROUTE) { launchSingleTop = true }
                    },
                    onOpenPodcasts = {
                        navController.navigate(AUDIO_PODCASTS_ROUTE) { launchSingleTop = true }
                    },
                    onOpenRadio = {
                        navController.navigate(AUDIO_RADIO_ROUTE) { launchSingleTop = true }
                    },
                    onOpenVisualizer = {
                        navController.navigate(AUDIO_VISUALIZER_ROUTE) { launchSingleTop = true }
                    },
                )
            }

            composable(AudioCategoryTab.ALL_SONGS.route) {
                AudioAllSongsScreen(
                    viewModel = audioViewModel,
                    onBack = { navController.popBackStack() },
                    onOpenNowPlaying = {
                        navController.navigate(AUDIO_NOW_PLAYING_ROUTE) {
                            launchSingleTop = true
                        }
                    },
                    onEditTags = { uri ->
                        navController.navigate(audioTagEditorRoute(uri)) { launchSingleTop = true }
                    },
                    onBatchEditTags = { uris ->
                        navController.navigate(audioBatchTagEditorRoute(uris)) { launchSingleTop = true }
                    },
                    onOpenFileManager = { uri ->
                        navController.navigate(audioFileManagerRoute(uri)) { launchSingleTop = true }
                    },
                    onOpenTechnicalInfo = { uri ->
                        navController.navigate(audioFileInfoRoute(uri)) { launchSingleTop = true }
                    },
                )
            }

            val groupCategories = listOf(
                AudioCategoryTab.FOLDERS,
                AudioCategoryTab.ARTISTS,
                AudioCategoryTab.ALBUMS,
                AudioCategoryTab.ALBUM_ARTISTS,
                AudioCategoryTab.GENRES,
            )
            groupCategories.forEach { category ->
                composable(category.route) {
                    AudioCategoryGroupsScreen(
                        category = category,
                        viewModel = audioViewModel,
                        onBack = { navController.popBackStack() },
                        onOpenGroup = { groupKey ->
                            navController.navigate(
                                audioGroupDetailRoute(
                                    categoryKey = category.name.lowercase(),
                                    groupKey = groupKey,
                                ),
                            ) {
                                launchSingleTop = true
                            }
                        },
                        onOpenNowPlaying = {
                            navController.navigate(AUDIO_NOW_PLAYING_ROUTE) {
                                launchSingleTop = true
                            }
                        },
                    )
                }
            }

            composable(
                route = AUDIO_GROUP_DETAIL_ROUTE,
                arguments = listOf(
                    navArgument(AUDIO_GROUP_CATEGORY_ARG) { type = NavType.StringType },
                    navArgument(AUDIO_GROUP_KEY_ARG) {
                        type = NavType.StringType
                        defaultValue = ""
                    },
                ),
            ) { backStackEntry ->
                val categoryKey = Uri.decode(
                    backStackEntry.arguments?.getString(AUDIO_GROUP_CATEGORY_ARG).orEmpty(),
                )
                val groupKey = Uri.decode(
                    backStackEntry.arguments?.getString(AUDIO_GROUP_KEY_ARG).orEmpty(),
                )
                AudioGroupTracksScreen(
                    categoryKey = categoryKey,
                    groupKey = groupKey,
                    viewModel = audioViewModel,
                    onBack = { navController.popBackStack() },
                    onOpenNowPlaying = {
                        navController.navigate(AUDIO_NOW_PLAYING_ROUTE) {
                            launchSingleTop = true
                        }
                    },
                    onEditTags = { uri ->
                        navController.navigate(audioTagEditorRoute(uri)) { launchSingleTop = true }
                    },
                    onOpenFileManager = { uri ->
                        navController.navigate(audioFileManagerRoute(uri)) { launchSingleTop = true }
                    },
                    onOpenTechnicalInfo = { uri ->
                        navController.navigate(audioFileInfoRoute(uri)) { launchSingleTop = true }
                    },
                )
            }

            composable(AUDIO_QUEUE_ROUTE) {
                QueueScreen(
                    viewModel = audioViewModel,
                    onBack = { navController.popBackStack() },
                    onOpenNowPlaying = {
                        navController.navigate(AUDIO_NOW_PLAYING_ROUTE) {
                            launchSingleTop = true
                        }
                    },
                )
            }

            composable(AUDIO_NOW_PLAYING_ROUTE) {
                NowPlayingScreen(
                    viewModel = nowPlayingViewModel,
                    onBack = { navController.popBackStack() },
                    onOpenQueue = {
                        navController.navigate(AUDIO_QUEUE_ROUTE) {
                            launchSingleTop = true
                        }
                    },
                    onEditTags = { uri ->
                        navController.navigate(audioTagEditorRoute(uri)) { launchSingleTop = true }
                    },
                    onOpenTechnicalInfo = { uri ->
                        navController.navigate(audioFileInfoRoute(uri)) { launchSingleTop = true }
                    },
                    onOpenDspStudio = {
                        navController.navigate(AUDIO_DSP_ROUTE) { launchSingleTop = true }
                    },
                    onOpenAudiophileOutput = {
                        navController.navigate(AUDIO_AUDIOPHILE_ROUTE) { launchSingleTop = true }
                    },
                    onOpenPathInspector = {
                        navController.navigate(AUDIO_PATH_INSPECTOR_ROUTE) { launchSingleTop = true }
                    },
                    onOpenLyrics = {
                        navController.navigate(AUDIO_LYRICS_ROUTE) { launchSingleTop = true }
                    },
                    onOpenKaraoke = {
                        navController.navigate(AUDIO_KARAOKE_ROUTE) { launchSingleTop = true }
                    },
                    onOpenVisualizer = {
                        navController.navigate(AUDIO_VISUALIZER_ROUTE) { launchSingleTop = true }
                    },
                )
            }

            val collectionCategories = listOf(
                AudioCategoryTab.FAVORITES,
                AudioCategoryTab.RECENTLY_PLAYED,
                AudioCategoryTab.MOST_PLAYED,
                AudioCategoryTab.LEAST_PLAYED,
                AudioCategoryTab.NEVER_PLAYED,
                AudioCategoryTab.RECENTLY_ADDED,
            )
            collectionCategories.forEach { category ->
                composable(category.route) {
                    AudioTrackCollectionScreen(
                        category = category,
                        viewModel = audioViewModel,
                        onBack = { navController.popBackStack() },
                        onOpenNowPlaying = {
                            navController.navigate(AUDIO_NOW_PLAYING_ROUTE) {
                                launchSingleTop = true
                            }
                        },
                        onEditTags = { uri ->
                            navController.navigate(audioTagEditorRoute(uri)) { launchSingleTop = true }
                        },
                        onBatchEditTags = { uris ->
                            navController.navigate(audioBatchTagEditorRoute(uris)) { launchSingleTop = true }
                        },
                        onOpenFileManager = { uri ->
                            navController.navigate(audioFileManagerRoute(uri)) { launchSingleTop = true }
                        },
                        onOpenTechnicalInfo = { uri ->
                            navController.navigate(audioFileInfoRoute(uri)) { launchSingleTop = true }
                        },
                    )
                }
            }

            composable(AudioCategoryTab.PLAYBACK_HISTORY.route) {
                PlaybackHistoryScreen(
                    viewModel = audioViewModel,
                    onBack = { navController.popBackStack() },
                    onOpenNowPlaying = {
                        navController.navigate(AUDIO_NOW_PLAYING_ROUTE) {
                            launchSingleTop = true
                        }
                    },
                )
            }

            composable(AUDIO_SEARCH_ROUTE) {
                AudioSearchScreen(
                    viewModel = audioViewModel,
                    onBack = { navController.popBackStack() },
                    onOpenNowPlaying = {
                        navController.navigate(AUDIO_NOW_PLAYING_ROUTE) {
                            launchSingleTop = true
                        }
                    },
                    onEditTags = { uri ->
                        navController.navigate(audioTagEditorRoute(uri)) { launchSingleTop = true }
                    },
                    onOpenFileManager = { uri ->
                        navController.navigate(audioFileManagerRoute(uri)) { launchSingleTop = true }
                    },
                    onOpenTechnicalInfo = { uri ->
                        navController.navigate(audioFileInfoRoute(uri)) { launchSingleTop = true }
                    },
                )
            }

            composable(AUDIO_PLAYLISTS_ROUTE) {
                PlaylistsScreen(
                    viewModel = playlistViewModel,
                    onBack = { navController.popBackStack() },
                    onOpenPlaylist = { playlistId ->
                        navController.navigate(audioPlaylistDetailRoute(playlistId)) {
                            launchSingleTop = true
                        }
                    },
                    onOpenSmartPlaylist = { smartId ->
                        navController.navigate(audioSmartPlaylistDetailRoute(smartId)) {
                            launchSingleTop = true
                        }
                    },
                    onOpenNowPlaying = {
                        navController.navigate(AUDIO_NOW_PLAYING_ROUTE) {
                            launchSingleTop = true
                        }
                    },
                )
            }

            composable(
                route = AUDIO_PLAYLIST_DETAIL_ROUTE,
                arguments = listOf(
                    navArgument(AUDIO_PLAYLIST_ID_ARG) { type = NavType.LongType },
                ),
            ) { backStackEntry ->
                val playlistId = backStackEntry.arguments?.getLong(AUDIO_PLAYLIST_ID_ARG) ?: 0L
                PlaylistDetailScreen(
                    playlistId = playlistId,
                    viewModel = playlistViewModel,
                    onBack = { navController.popBackStack() },
                    onOpenNowPlaying = {
                        navController.navigate(AUDIO_NOW_PLAYING_ROUTE) {
                            launchSingleTop = true
                        }
                    },
                )
            }

            composable(
                route = AUDIO_SMART_PLAYLIST_DETAIL_ROUTE,
                arguments = listOf(
                    navArgument(AUDIO_SMART_PLAYLIST_ID_ARG) { type = NavType.LongType },
                ),
            ) { backStackEntry ->
                val smartId = backStackEntry.arguments?.getLong(AUDIO_SMART_PLAYLIST_ID_ARG) ?: 0L
                SmartPlaylistDetailScreen(
                    smartPlaylistId = smartId,
                    viewModel = playlistViewModel,
                    onBack = { navController.popBackStack() },
                    onOpenNowPlaying = {
                        navController.navigate(AUDIO_NOW_PLAYING_ROUTE) {
                            launchSingleTop = true
                        }
                    },
                )
            }

            composable(
                route = AUDIO_TAG_EDITOR_ROUTE,
                arguments = listOf(
                    navArgument(AUDIO_TRACK_URI_ARG) {
                        type = NavType.StringType
                        defaultValue = ""
                    },
                ),
            ) { backStackEntry ->
                val uri = Uri.decode(backStackEntry.arguments?.getString(AUDIO_TRACK_URI_ARG).orEmpty())
                TagEditorScreen(
                    trackUri = uri,
                    viewModel = tagEditorViewModel,
                    onBack = { navController.popBackStack() },
                    onOpenTechnicalInfo = { target ->
                        navController.navigate(audioFileInfoRoute(target)) { launchSingleTop = true }
                    },
                    onOpenFileManager = { target ->
                        navController.navigate(audioFileManagerRoute(target)) { launchSingleTop = true }
                    },
                    onOpenAuditHistory = {
                        navController.navigate(AUDIO_TAG_AUDIT_ROUTE) { launchSingleTop = true }
                    },
                )
            }

            composable(
                route = AUDIO_BATCH_TAG_EDITOR_ROUTE,
                arguments = listOf(
                    navArgument(AUDIO_BATCH_URIS_ARG) {
                        type = NavType.StringType
                        defaultValue = ""
                    },
                ),
            ) { backStackEntry ->
                val rawJoined = Uri.decode(backStackEntry.arguments?.getString(AUDIO_BATCH_URIS_ARG).orEmpty())
                val uris = rawJoined.split('\n').filter { it.isNotBlank() }
                BatchTagEditorScreen(
                    trackUris = uris,
                    viewModel = tagEditorViewModel,
                    onBack = { navController.popBackStack() },
                )
            }

            composable(
                route = AUDIO_FILE_INFO_ROUTE,
                arguments = listOf(
                    navArgument(AUDIO_TRACK_URI_ARG) {
                        type = NavType.StringType
                        defaultValue = ""
                    },
                ),
            ) { backStackEntry ->
                val uri = Uri.decode(backStackEntry.arguments?.getString(AUDIO_TRACK_URI_ARG).orEmpty())
                AudioFileInfoScreen(
                    trackUri = uri,
                    viewModel = tagEditorViewModel,
                    onBack = { navController.popBackStack() },
                    onOpenTagEditor = { target ->
                        navController.navigate(audioTagEditorRoute(target)) { launchSingleTop = true }
                    },
                    onOpenFileManager = { target ->
                        navController.navigate(audioFileManagerRoute(target)) { launchSingleTop = true }
                    },
                )
            }

            composable(
                route = AUDIO_FILE_MANAGER_ROUTE,
                arguments = listOf(
                    navArgument(AUDIO_TRACK_URI_ARG) {
                        type = NavType.StringType
                        defaultValue = ""
                    },
                ),
            ) { backStackEntry ->
                val uri = Uri.decode(backStackEntry.arguments?.getString(AUDIO_TRACK_URI_ARG).orEmpty())
                    .takeIf { it.isNotBlank() }
                FileManagerScreen(
                    focusTrackUri = uri,
                    viewModel = fileManagerViewModel,
                    onBack = { navController.popBackStack() },
                )
            }

            composable(AUDIO_TAG_AUDIT_ROUTE) {
                TagAuditHistoryScreen(
                    viewModel = tagEditorViewModel,
                    onBack = { navController.popBackStack() },
                )
            }

            composable(AUDIO_DSP_ROUTE) {
                DspStudioScreen(
                    viewModel = dspSettingsViewModel,
                    onBack = { navController.popBackStack() },
                )
            }

            composable(AUDIO_AUDIOPHILE_ROUTE) {
                AudiophileOutputScreen(
                    viewModel = audiophileViewModel,
                    onBack = { navController.popBackStack() },
                    onOpenPathInspector = {
                        navController.navigate(AUDIO_PATH_INSPECTOR_ROUTE) { launchSingleTop = true }
                    },
                )
            }

            composable(AUDIO_PATH_INSPECTOR_ROUTE) {
                AudioPathInspectorScreen(
                    viewModel = audiophileViewModel,
                    onBack = { navController.popBackStack() },
                    onOpenAudiophileSettings = {
                        navController.navigate(AUDIO_AUDIOPHILE_ROUTE) { launchSingleTop = true }
                    },
                )
            }

            composable(AUDIO_LYRICS_ROUTE) {
                LyricsAndKaraokeScreen(
                    viewModel = lyricsViewModel,
                    onBack = { navController.popBackStack() },
                    initialKaraokeMode = false,
                )
            }

            composable(AUDIO_KARAOKE_ROUTE) {
                LyricsAndKaraokeScreen(
                    viewModel = lyricsViewModel,
                    onBack = { navController.popBackStack() },
                    initialKaraokeMode = true,
                )
            }

            composable(AUDIO_CUE_ROUTE) {
                CueManagerScreen(
                    viewModel = cueManagerViewModel,
                    onBack = { navController.popBackStack() },
                    onOpenNowPlaying = {
                        navController.navigate(AUDIO_NOW_PLAYING_ROUTE) { launchSingleTop = true }
                    },
                )
            }

            composable(AUDIO_AUDIOBOOKS_ROUTE) {
                AudiobooksScreen(
                    viewModel = audiobookViewModel,
                    onBack = { navController.popBackStack() },
                    onOpenNowPlaying = {
                        navController.navigate(AUDIO_NOW_PLAYING_ROUTE) { launchSingleTop = true }
                    },
                    onOpenSleepTimer = { showSharedSleepTimerSheet = true },
                )
            }

            composable(AUDIO_PODCASTS_ROUTE) {
                PodcastsScreen(
                    viewModel = podcastViewModel,
                    onBack = { navController.popBackStack() },
                    onOpenNowPlaying = {
                        navController.navigate(AUDIO_NOW_PLAYING_ROUTE) { launchSingleTop = true }
                    },
                    onOpenSleepTimer = { showSharedSleepTimerSheet = true },
                )
            }

            composable(AUDIO_RADIO_ROUTE) {
                InternetRadioScreen(
                    viewModel = radioViewModel,
                    onBack = { navController.popBackStack() },
                    onOpenSleepTimer = { showSharedSleepTimerSheet = true },
                )
            }

            composable(AUDIO_VISUALIZER_ROUTE) {
                VisualizerScreen(
                    viewModel = visualizerViewModel,
                    onBack = { navController.popBackStack() },
                )
            }
        }

        composable(TopLevelDestination.VIDEO.route) {
            VideoHomeScreen()
        }

        composable(TopLevelDestination.EDITOR.route) {
            EditorHomeScreen()
        }

        navigation(
            startDestination = SETTINGS_HOME_ROUTE,
            route = TopLevelDestination.SETTINGS.route,
        ) {
            composable(SETTINGS_HOME_ROUTE) {
                SettingsHomeScreen(
                    onOpenSection = { destination ->
                        navController.navigate(destination.route) {
                            launchSingleTop = true
                        }
                    },
                )
            }

            composable(SettingsDestination.GENERAL.route) {
                SettingsGeneralScreen(onBack = { navController.popBackStack() })
            }

            composable(SettingsDestination.AUDIO.route) {
                SettingsAudioScreen(
                    onBack = { navController.popBackStack() },
                    onOpenDspStudio = {
                        navController.navigate(AUDIO_DSP_ROUTE) { launchSingleTop = true }
                    },
                    onOpenAudiophileOutput = {
                        navController.navigate(AUDIO_AUDIOPHILE_ROUTE) { launchSingleTop = true }
                    },
                    onOpenPathInspector = {
                        navController.navigate(AUDIO_PATH_INSPECTOR_ROUTE) { launchSingleTop = true }
                    },
                )
            }

            composable(SettingsDestination.VIDEO.route) {
                SettingsVideoScreen(onBack = { navController.popBackStack() })
            }

            composable(SettingsDestination.EDITOR.route) {
                SettingsEditorScreen(onBack = { navController.popBackStack() })
            }

            composable(SettingsDestination.ABOUT.route) {
                SettingsAboutScreen(onBack = { navController.popBackStack() })
            }

            composable(SettingsDestination.AUTHOR.route) {
                SettingsAuthorScreen(onBack = { navController.popBackStack() })
            }

            composable(SettingsDestination.LICENSE.route) {
                SettingsLicenseScreen(onBack = { navController.popBackStack() })
            }
        }
    }

    if (showSharedSleepTimerSheet) {
        SleepTimerBottomSheet(
            timerState = sharedSleepTimerState,
            onStartMinutes = nowPlayingViewModel::startSleepMinutes,
            onStartEndOfTrack = nowPlayingViewModel::startSleepEndOfTrack,
            onStartEndOfChapter = nowPlayingViewModel::startSleepEndOfChapter,
            onAddMinutes = nowPlayingViewModel::addSleepMinutes,
            onToggleFadeOut = nowPlayingViewModel::toggleSleepFade,
            onCancelTimer = nowPlayingViewModel::cancelSleepTimer,
            onDismiss = { showSharedSleepTimerSheet = false },
        )
    }
}
