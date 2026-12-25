package com.appsonlab.watchmongplayer

import com.appsonlab.watchmongplayer.i18n.localizedStatus
import com.appsonlab.watchmongplayer.R
import com.appsonlab.watchmongplayer.i18n.appText
import androidx.compose.foundation.background
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.windowInsetsPadding
import com.appsonlab.watchmongplayer.ui.theme.liquidSurface
import com.appsonlab.watchmongplayer.ui.screens.PlayerTutorial
import com.appsonlab.watchmongplayer.ui.theme.LocalLiquidGlass
import android.app.UiModeManager
import com.appsonlab.watchmongplayer.domain.model.MomentLink
import com.appsonlab.watchmongplayer.domain.model.PlaybackMoment
import com.appsonlab.watchmongplayer.ui.screens.SharedMomentDialog
import androidx.compose.runtime.rememberCoroutineScope
import kotlinx.coroutines.launch
import android.content.Context
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.size
import com.appsonlab.watchmongplayer.ui.theme.LocalCatalogStyle
import com.appsonlab.watchmongplayer.ui.theme.WmLine
import com.appsonlab.watchmongplayer.ui.theme.WmMuted
import com.appsonlab.watchmongplayer.ui.theme.WmAccent
import com.appsonlab.watchmongplayer.ui.theme.WmSurface
import android.content.res.Configuration
import android.content.Intent
import androidx.core.net.toUri
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import com.appsonlab.watchmongplayer.ui.screens.VideoUrlDialog
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.PlaylistPlay
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Storage
import androidx.compose.material.icons.filled.VideoLibrary
import androidx.compose.material.icons.outlined.Home
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material.icons.outlined.Storage
import androidx.compose.material.icons.outlined.VideoLibrary
import androidx.compose.material.icons.automirrored.outlined.PlaylistPlay
import androidx.compose.material3.Surface
import androidx.compose.material3.Icon
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Modifier
import androidx.compose.ui.Alignment
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextOverflow
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import com.appsonlab.watchmongplayer.data.metadata.WatchmongFeedRefreshJob
import com.appsonlab.watchmongplayer.ui.WatchmongViewModel
import com.appsonlab.watchmongplayer.ui.screens.ContinueWatchingPage
import com.appsonlab.watchmongplayer.ui.screens.DetailScreen
import com.appsonlab.watchmongplayer.ui.screens.DiscoverScreen
import com.appsonlab.watchmongplayer.ui.screens.HomeDashboardScreen
import com.appsonlab.watchmongplayer.ui.screens.LibraryPage
import com.appsonlab.watchmongplayer.ui.screens.MediaPlaybackDialog
import com.appsonlab.watchmongplayer.ui.screens.NasNetworkPage
import com.appsonlab.watchmongplayer.ui.screens.NetworkBrowserScreen
import com.appsonlab.watchmongplayer.ui.screens.PlayerScreen
import com.appsonlab.watchmongplayer.ui.screens.PlaylistScreen
import com.appsonlab.watchmongplayer.ui.screens.SettingsScreen
import com.appsonlab.watchmongplayer.ui.screens.SplashScreen
import com.appsonlab.watchmongplayer.ui.screens.TvHomeScreen
import com.appsonlab.watchmongplayer.ui.screens.ThemeFolderPicker
import com.appsonlab.watchmongplayer.ui.screens.ThemedHomeScreen
import com.appsonlab.watchmongplayer.ui.screens.WatchmongHubPage
import com.appsonlab.watchmongplayer.ui.screens.WatchmongMyInfoScreen
import com.appsonlab.watchmongplayer.ui.theme.WatchmongPlayerTheme
import com.appsonlab.watchmongplayer.ui.theme.WmBg
import com.appsonlab.watchmongplayer.ui.theme.WmBg2

class MainActivity : ComponentActivity() {
    override fun attachBaseContext(base: android.content.Context) {
        super.attachBaseContext(com.appsonlab.watchmongplayer.i18n.AppLanguage.attach(base))
    }

    private var externalRequest by mutableStateOf<Intent?>(null)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        if (savedInstanceState?.getBoolean("pending_external_media") ?: (intent.flags and Intent.FLAG_ACTIVITY_LAUNCHED_FROM_HISTORY == 0)) {
            externalRequest = intent.takeIf { it.isExternalMediaRequest() }
        }
        com.appsonlab.watchmongplayer.data.telemetry.AppDiagnostics.init(applicationContext)
        WatchmongFeedRefreshJob.schedule(this)
        setContent {
            WatchmongRoot(externalRequest, onHandled = { if (externalRequest === it) externalRequest = null })
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        if (intent.isExternalMediaRequest()) externalRequest = intent
    }

    override fun onSaveInstanceState(outState: Bundle) {
        super.onSaveInstanceState(outState)
        outState.putBoolean("pending_external_media", externalRequest != null)
    }
}

@Composable
private fun WatchmongRoot(
    externalRequest: Intent?,
    onHandled: (Intent) -> Unit,
    viewModel: WatchmongViewModel = viewModel()
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    LaunchedEffect(state.playbackLabs.telemetryEnabled) {
        com.appsonlab.watchmongplayer.data.telemetry.AppDiagnostics.setTelemetryEnabled(state.playbackLabs.telemetryEnabled)
    }
    LifecycleEventEffect(Lifecycle.Event.ON_START) { viewModel.refreshWatchmongFeedIfNeeded() }
    WatchmongPlayerTheme(themeMode = state.themeMode, liquidGlass = state.playbackLabs.liquidGlass, artworkEpoch = state.artworkEpoch) {
        WatchmongAppContent(viewModel, state, externalRequest, onHandled)
    }
}

@Composable
private fun WatchmongAppContent(
    viewModel: WatchmongViewModel,
    uiState: com.appsonlab.watchmongplayer.ui.WatchmongUiState,
    externalRequest: Intent?,
    onHandled: (Intent) -> Unit
) {
    val state by rememberUpdatedState(uiState)
    val context = LocalContext.current
    val navController = rememberNavController()
    val backStack by navController.currentBackStackEntryAsState()
    val currentRoute = backStack?.destination?.route ?: "splash"
    val snackbarHostState = remember { SnackbarHostState() }
    var showThemeFolderPicker by rememberSaveable { mutableStateOf(false) }
    var playbackOptionsId by rememberSaveable { mutableStateOf<String?>(null) }
    val openPlaybackOptions: (String) -> Unit = { id -> playbackOptionsId = id }
    val openThemeFolders: () -> Unit = { showThemeFolderPicker = true }

    var sharedMomentUrl by rememberSaveable { mutableStateOf<String?>(null) }
    val scope = rememberCoroutineScope()
    var sharedUrl by rememberSaveable { mutableStateOf<String?>(null) }
    var sharedFile by rememberSaveable { mutableStateOf<String?>(null) }
    val openPlayer = { navController.navigate("player") { launchSingleTop = true } }
    val readyForExternalMedia = currentRoute != "splash" && state.preferencesLoaded
    LaunchedEffect(externalRequest, readyForExternalMedia) {
        val request = externalRequest ?: return@LaunchedEffect
        if (!readyForExternalMedia) return@LaunchedEffect
        showThemeFolderPicker = false
        playbackOptionsId = null
        sharedUrl = null
        sharedMomentUrl = null
        val incoming = withContext(Dispatchers.IO) {
            try {
                val mime = request.type ?: request.data?.takeIf { it.scheme == "content" }?.let(context.contentResolver::getType)
                request.externalMedia(mime)
            } catch (_: RuntimeException) {
                ExternalMedia.Unsupported
            }
        }
        when (incoming) {
            is ExternalMedia.Files -> {
                if (request.flags and Intent.FLAG_GRANT_PERSISTABLE_URI_PERMISSION != 0) {
                    withContext(Dispatchers.IO) {
                        for (uri in incoming.uris) {
                            try {
                                context.contentResolver.takePersistableUriPermission(uri, Intent.FLAG_GRANT_READ_URI_PERMISSION)
                            } catch (_: SecurityException) {
                                // Some senders provide only temporary read access.
                            }
                        }
                    }
                }
                if (viewModel.openPickedMedia(incoming.uris, fromExternalApp = true)) {
                    sharedFile = viewModel.uiState.value.selectedMedia?.uri
                    openPlayer()
                }
            }
            is ExternalMedia.Scene -> {
                if (state.playbackLabs.moments) sharedMomentUrl = incoming.link.url
                else android.widget.Toast.makeText(context, appText(R.string.ui_enable_moments_in_settings_labs_then_open_this), android.widget.Toast.LENGTH_LONG).show()
            }
            is ExternalMedia.Link -> sharedUrl = incoming.url
            ExternalMedia.Unsupported -> android.widget.Toast.makeText(
                context, appText(R.string.ui_share_a_video_an_audio_file_or_a), android.widget.Toast.LENGTH_SHORT
            ).show()
        }
        onHandled(request)
    }

    // A temporary content-URI grant may still be available when Android restores the task.
    LaunchedEffect(currentRoute, state.selectedMediaId, externalRequest) {
        val previous = sharedFile ?: return@LaunchedEffect
        if (externalRequest != null || currentRoute == "splash") return@LaunchedEffect
        if (currentRoute == "player" && state.selectedMediaId == null) {
            if (!viewModel.openPickedMedia(listOf(previous.toUri()), fromExternalApp = true)) {
                sharedFile = null
                navController.navigate("home") { popUpTo("player") { inclusive = true }; launchSingleTop = true }
            }
        } else if (currentRoute != "player" || state.selectedMedia?.uri != previous) {
            sharedFile = null
        }
    }
    val momentFilePicker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        val link = sharedMomentUrl?.let(MomentLink::parse)
        if (uri != null && link != null && state.playbackLabs.moments) {
            scope.launch {
                if (viewModel.openSharedMomentFile(uri, link)) {
                    sharedMomentUrl = null
                    openPlayer()
                } else android.widget.Toast.makeText(context, appText(R.string.ui_check_that_the_file_name_and_size_match), android.widget.Toast.LENGTH_LONG).show()
            }
        }
    }
    if (state.playbackLabs.moments) sharedMomentUrl?.let(MomentLink::parse)?.let { link ->
        SharedMomentDialog(link, state.allLibrary, onPlay = { item ->
            val scene = PlaybackMoment(link.url, item, item.libraryTitle, link.range)
            if (viewModel.playMoment(scene)) { sharedMomentUrl = null; openPlayer() }
        }, onPickFile = { momentFilePicker.launch(arrayOf("video/*")) }, onClose = { sharedMomentUrl = null })
    }
    sharedUrl?.let { url ->
        VideoUrlDialog(onClose = { sharedUrl = null }, initialUrl = url) { address ->
            sharedUrl = null
            viewModel.openDirectVideo(address, openPlayer)
        }
    }

    val folderPicker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocumentTree()) { uri ->
        if (uri != null) viewModel.addLocalVideoFolder(uri)
    }
    val pickLocalFolder: () -> Unit = { folderPicker.launch(null) }

    val videoPickerLauncher = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) {
            runCatching { context.contentResolver.takePersistableUriPermission(uri, Intent.FLAG_GRANT_READ_URI_PERMISSION) }
            viewModel.openPickedVideoUri(uri) { navController.navigate("player") }
        }
    }

    val subtitlePickerLauncher = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) viewModel.importPickedSubtitleUri(uri)
    }

    LaunchedEffect(viewModel) { viewModel.scanDeviceVideos() }

    LaunchedEffect(state.bannerMessage) {
        state.bannerMessage?.let {
            snackbarHostState.showSnackbar(localizedStatus(it))
            viewModel.clearBanner()
        }
    }

    val usesDedicatedHome = currentRoute == "home" && state.themeMode.template != null
    val showBottomBar = !usesDedicatedHome && currentRoute in setOf("home", "library", "library_tools", "playlist", "nas", "settings")
    val goBack: () -> Unit = {
        if (!navController.popBackStack()) {
            navController.navigate("home") { launchSingleTop = true }
        }
    }
    val themedHome: @Composable () -> Unit = {
        ThemedHomeScreen(
            state = state,
            loadThumbnail = viewModel::loadThumbnail,
            onOpenThemeFolders = openThemeFolders,
            onSetSourceFilter = viewModel::setThemeSourceFilter,
            onToggleFavorite = { id -> viewModel.uiState.value.findMedia(id)?.let(viewModel::toggleFavorite) },
            onNavigate = { route -> navController.navigate(route) { launchSingleTop = true } },
            onPlay = { id -> viewModel.selectMedia(id); navController.navigate("player") },
            onDetails = { id -> viewModel.selectMedia(id); navController.navigate("detail") },
            onOpenPlaybackOptions = openPlaybackOptions,
            onPick = { videoPickerLauncher.launch(arrayOf("video/*", "audio/*", "application/ogg", "application/x-flac")) },
            onScan = pickLocalFolder,
            onRemoveLibraryItems = viewModel::removeLibraryItems,
            navigation = {
                ReferenceThemeNavigationBar("home", state.themeMode.isLight) { route ->
                    navController.navigate(route) { launchSingleTop = true }
                }
            }
        )
    }
    val homeDashboard: @Composable () -> Unit = {
        HomeDashboardScreen(
            state = state,
            hasLocalFolders = state.localFolders.isNotEmpty(),
            onPickLocalFolder = pickLocalFolder,
            onPickVideoFile = { videoPickerLauncher.launch(arrayOf("video/*", "audio/*", "application/ogg", "application/x-flac")) },
            loadThumbnail = viewModel::loadThumbnail,
            onOpenThemeFolders = openThemeFolders,
            onSetSourceFilter = viewModel::setThemeSourceFilter,
            onOpenContinuePage = { navController.navigate("continue_watching") },
            onOpenLibraryPage = { navController.navigate("library") { launchSingleTop = true } },
            onOpenNasPage = { navController.navigate("nas") { launchSingleTop = true } },
            onOpenWatchmongPage = { navController.navigate("watchmong") },
            onOpenPlaybackOptions = openPlaybackOptions
        )
    }
    if (currentRoute == "home" && state.tutorialPending && externalRequest == null && sharedUrl == null && sharedMomentUrl == null) {
        PlayerTutorial(state.playbackLabs.moments, onFinish = viewModel::finishTutorial)

    }
    val detailedLibrary: @Composable () -> Unit = {
        LibraryPage(
            state = state,
            loadThumbnail = viewModel::loadThumbnail,
            onBack = goBack,
            onOpenThemeFolders = openThemeFolders,
            onSetSourceFilter = viewModel::setLibrarySourceFilter,
            onSetViewMode = viewModel::setLibraryViewMode,
            onSearchChange = viewModel::updateSearchQuery,
            onOpenDetail = { id -> viewModel.selectMedia(id); navController.navigate("detail") },
            onOpenPlaybackOptions = openPlaybackOptions,
            onRefreshLibrary = viewModel::refreshAllLibraries,
            onLoadGenres = viewModel::loadLibraryGenres,
            onRemoveLibraryItems = viewModel::removeLibraryItems,
            onRestoreHiddenLibraryItems = viewModel::restoreHiddenLibraryItems
        )
    }

    Scaffold(
        containerColor = if (LocalLiquidGlass.current && currentRoute !in setOf("player", "splash")) Color.Transparent else WmBg,
        contentWindowInsets = if (currentRoute == "player") WindowInsets(0, 0, 0, 0) else WindowInsets.safeDrawing,
        snackbarHost = { SnackbarHost(snackbarHostState) },
        bottomBar = {
            if (showBottomBar) {
                ReferenceThemeNavigationBar(currentRoute, state.themeMode.isLight, state.themeMode.template == null) { route ->
                    navController.navigate(route) { launchSingleTop = true }
                }
            }
        }
    ) { innerPadding ->
        NavHost(navController = navController, startDestination = "splash", modifier = Modifier.padding(innerPadding).consumeWindowInsets(innerPadding)) {
            composable("splash") {
                SplashScreen {
                    navController.navigate("home") { popUpTo("splash") { inclusive = true } }
                }
            }
            composable("tv") {
                TvHomeScreen(
                    state = state,
                    loadThumbnail = viewModel::loadThumbnail,
                    onPlayNow = { id -> viewModel.selectMedia(id); navController.navigate("player") },
                    onOpenDetail = { id -> viewModel.selectMedia(id); navController.navigate("detail") },
                    onOpenLibrary = { navController.navigate("library") },
                    onOpenNas = { navController.navigate("nas") },
                    onOpenPlaylist = { navController.navigate("playlist") },
                    onOpenWatchmong = { navController.navigate("watchmong") },
                    onOpenSettings = { navController.navigate("settings") },
                    onExitTvMode = goBack
                )
            }
            composable("home") {
                if (state.themeMode.template != null) themedHome() else homeDashboard()
            }
            composable("continue_watching") {
                ContinueWatchingPage(
                    state = state,
                    loadThumbnail = viewModel::loadThumbnail,
                    onBack = goBack,
                    onOpenPlaybackOptions = openPlaybackOptions,
                    onRemoveRecord = viewModel::removePlaybackRecord
                )
            }
            composable("library") {
                detailedLibrary()
            }
            composable("library_tools") {
                detailedLibrary()
            }
            composable("nas") {
                NasNetworkPage(
                    state = state,
                    loadThumbnail = viewModel::loadThumbnail,
                    onBack = goBack,
                    onOpenDiscover = { navController.navigate("discover") },
                    onBrowseSource = { sid -> navController.navigate("network_browser/$sid") },
                    onSetViewMode = viewModel::setNasViewMode,
                    onNetworkPosters = viewModel::setNetworkAutoPosters,
                    onRescanSource = viewModel::scanNetworkSource,
                    onRetryPosters = viewModel::retryNetworkPosters,
                    onRemoveSource = viewModel::removeNetworkSource,
                    onAddSource = viewModel::addAndScanNetworkSource,
                    onUpdateSource = viewModel::updateNetworkSource,
                    onOpenDetail = { id -> viewModel.selectMedia(id); navController.navigate("detail") },
                    onOpenPlaybackOptions = openPlaybackOptions
                )
            }
            composable("network_browser/{sourceId}") { entry ->
                val sid = entry.arguments?.getString("sourceId").orEmpty()
                NetworkBrowserScreen(
                    onNetworkPosters = viewModel::setNetworkAutoPosters,
                    sourceId = sid,
                    state = state,
                    onBack = goBack,
                    onLoadDir = viewModel::loadRemoteDirectory,
                    onRetryPosters = viewModel::retryNetworkPosters,
                    onRegisterCurrentFolder = viewModel::registerBrowsedSubfolder,
                    onUpdateSource = viewModel::updateNetworkSource,
                    onPlayRemoteEntry = { sourceId, remoteEntry ->
                        viewModel.playRemoteEntry(sourceId, remoteEntry) { navController.navigate("player") }
                    }
                )
            }
            composable("discover") {
                DiscoverScreen(
                    state = state,
                    onBack = goBack,
                    onStartDiscovery = viewModel::startLanDiscovery,
                    onBrowseSource = { sid -> navController.navigate("network_browser/$sid") },
                    onNetworkPosters = viewModel::setNetworkAutoPosters,
                    onIndexSaved = { folders ->
                        folders.forEach(viewModel::scanNetworkSource)
                        navController.popBackStack("nas", inclusive = false)
                    },
                    onAddSource = { n, protocol, host, port, path, user, password, smb, passive, encoding, pin ->
                        viewModel.connectDiscoveredSource(n, protocol, host, port, path, user, password,
                            smb, passive, encoding, pin) {
                                if (navController.currentDestination?.route == "discover") {
                                    navController.popBackStack("nas", inclusive = false)
                                }
                            }
                    }
                )
            }
            composable("watchmong") {
                LaunchedEffect(viewModel) { viewModel.refreshWatchmongFeedIfNeeded() }
                WatchmongHubPage(
                    state = state,
                    onBack = goBack,
                    onRefreshFeed = viewModel::refreshWatchmongFeed,
                    onLoadMore = viewModel::loadMoreWatchmong,
                    onOpenMyInfo = { navController.navigate("watchmong_myinfo") }
                )
            }
            composable("watchmong_myinfo") {
                WatchmongMyInfoScreen(
                    state = state,
                    onBack = goBack,
                    onRefresh = viewModel::refreshWatchmongMyInfo,
                    onLogin = viewModel::loginWatchmongAccount,
                    onLogout = viewModel::logoutWatchmongAccount
                )
            }
            composable("playlist") {
                PlaylistScreen(
                    state = state,
                    onBack = goBack,
                    loadThumbnail = viewModel::loadThumbnail,
                    onOpenPlaybackOptions = openPlaybackOptions,
                    onPlayMoment = { if (viewModel.playMoment(it)) openPlayer() },
                    onDeleteMoment = viewModel::deleteMoment,
                    onClearHistory = viewModel::clearPlaybackHistory,
                    onPlayUrl = { url -> viewModel.openDirectVideo(url) { navController.navigate("player") } },
                    onToggleFavorite = { viewModel.toggleFavorite(it) }
                )
            }
            composable("detail") {
                state.selectedMedia?.let { media ->
                    DetailScreen(
                        media = media,
                        loadThumbnail = viewModel::loadThumbnail,
                        onBack = goBack,
                        onPlay = { navController.navigate("player") },
                        onToggleWatchLater = { viewModel.toggleWatchLater(media.id) },
                        onRefreshMetadata = { viewModel.fetchMetadataFor(media) },
                        onLinkWork = { work -> viewModel.linkWatchmongWork(media, work) },
                        isFavorite = state.favoriteItems.any { it.id == media.id },
                        onToggleFavorite = { viewModel.toggleFavorite(media) }
                    )
                }
            }
            composable("player") {
                PlayerScreen(
                    state = state,
                    viewModel = viewModel,
                    onPickSubtitleFile = { subtitlePickerLauncher.launch(arrayOf("*/*")) },
                    onBack = goBack
                )
            }
            composable("settings") {
                SettingsScreen(
                    state = state,
                    onBack = goBack,
                    onOpenThemeFolders = openThemeFolders,
                    onAddLocalFolder = pickLocalFolder,
                    viewModel = viewModel,
                    onPickSubtitleFile = { subtitlePickerLauncher.launch(arrayOf("*/*")) },
                    onOpenHome = {
                        if (!navController.popBackStack("home", inclusive = false)) {
                            navController.navigate("home") { launchSingleTop = true }
                        }
                    }
                )
            }
        }
    }
    playbackOptionsId?.let(state::findMedia)?.let { media ->
        val openSelected: (String) -> Unit = { route ->
            playbackOptionsId = null
            viewModel.selectMedia(media.id)
            navController.navigate(route) { launchSingleTop = true }
        }
        MediaPlaybackDialog(
            media = media,
            loadThumbnail = viewModel::loadThumbnail,
            isFavorite = state.favoriteItems.any { it.id == media.id },
            onDismiss = { playbackOptionsId = null },
            onPlay = { openSelected("player") },
            onShowSynopsis = { openSelected("detail") },
            onToggleFavorite = { viewModel.toggleFavorite(media) }
        )
    }
    if (showThemeFolderPicker) {
        val theme = state.themeMode
        val fromLibrary = currentRoute == "library" || currentRoute == "library_tools"
        val folders = remember(state.rawLocalVideos, state.disabledLocalFolders, state.networkVideos, state.directVideos) {
            state.themeFolderChoices
        }
        ThemeFolderPicker(
            theme = theme,
            selected = state.configuredThemeFolder,
            folders = folders,
            source = state.effectiveThemeSourceFilter.takeUnless { fromLibrary },
            onSelectSource = { source ->
                viewModel.setThemeSourceFilter(source)
                showThemeFolderPicker = false
            },
            onSelect = { folder ->
                viewModel.setThemeFolder(theme, folder, fromLibrary)
                showThemeFolderPicker = false
            },
            onDismiss = { showThemeFolderPicker = false }
        )
    }

}

private data class ThemeNavigationItem(val route: String, val label: String, val icon: ImageVector)

private fun themeDestinations() = listOf(
    ThemeNavigationItem("home", appText(R.string.ui_home), Icons.Outlined.Home),
    ThemeNavigationItem("library", appText(R.string.ui_library), Icons.Outlined.VideoLibrary),
    ThemeNavigationItem("nas", appText(R.string.ui_network), Icons.Outlined.Storage),
    ThemeNavigationItem("playlist", appText(R.string.ui_playlist), Icons.AutoMirrored.Outlined.PlaylistPlay),
    ThemeNavigationItem("settings", appText(R.string.ui_settings), Icons.Outlined.Settings)
)

@Composable
internal fun ReferenceThemeNavigationBar(
    currentRoute: String?, light: Boolean, classicOrder: Boolean = false, onNavigate: (String) -> Unit
) {
    val route = if (currentRoute == "library_tools") "library" else currentRoute
    val design = LocalCatalogStyle.current
    val holiday = com.appsonlab.watchmongplayer.ui.theme.LocalChristmas.current
    val accent = if (holiday) com.appsonlab.watchmongplayer.ui.theme.WinterGold else WmAccent
    val themedDestinations = themeDestinations()
    val destinations = if (classicOrder) listOf(themedDestinations[0], themedDestinations[1],
        themedDestinations[3], themedDestinations[2], themedDestinations[4]) else themedDestinations
    val surface = if (LocalLiquidGlass.current) Color.Transparent else WmSurface
    val onSelected = design?.onAccent ?: if (holiday) WmBg else Color.White
    Box(Modifier.fillMaxWidth().windowInsetsPadding(
        WindowInsets.safeDrawing.only(WindowInsetsSides.Horizontal + WindowInsetsSides.Bottom)
    ).padding(horizontal = 8.dp, vertical = 8.dp), contentAlignment = Alignment.Center) {
        Row(Modifier.widthIn(max = 560.dp).fillMaxWidth().liquidSurface(surface, CircleShape, WmLine)
            .padding(6.dp).selectableGroup(), horizontalArrangement = Arrangement.spacedBy(2.dp),
            verticalAlignment = Alignment.CenterVertically) {
            destinations.forEach { item ->
                val selected = item.route == route
                val color = if (selected) onSelected else WmMuted
                Column(Modifier.weight(1f).background(if (selected) accent else Color.Transparent, CircleShape)
                    .selectable(selected, role = Role.Tab, onClick = { onNavigate(item.route) })
                    .heightIn(min = 60.dp).padding(vertical = 6.dp),
                    verticalArrangement = Arrangement.spacedBy(3.dp, Alignment.CenterVertically),
                    horizontalAlignment = Alignment.CenterHorizontally) {
                    Icon(item.icon, null, Modifier.size(25.dp), tint = color)
                    Text(item.label, color = color, fontSize = 14.sp, lineHeight = 18.sp, maxLines = 1,
                        overflow = TextOverflow.Ellipsis, fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium)
                }
            }
        }
    }
}
