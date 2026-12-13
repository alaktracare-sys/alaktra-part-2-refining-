package com.example.ui.screens.playlist

import android.widget.Toast
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.ExitToApp
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R
import com.example.audio.AudioCache
import com.example.audio.AudioController
import com.example.audio.ContextType
import com.example.audio.PlaybackContext
import com.example.data.fuse.FuseCodeCodec
import com.example.data.repository.MusicRepository
import com.example.model.DailyPlaylist
import com.example.model.Playlist
import com.example.model.Song
import com.example.ui.components.CacheCapSettingsDialog
import com.example.ui.components.ConfirmPlaylistActionDialog
import com.example.ui.components.FuseBlendStoryDialog
import com.example.ui.components.FuseContributorBadge
import com.example.ui.components.PlaylistActionRow
import com.example.ui.components.PlaylistDropdownOptionRow
import com.example.ui.components.PlaylistSearchAndPlayRow
import com.example.ui.components.PlaylistTopHeaderBar
import com.example.ui.components.RenamePlaylistDialog
import com.example.ui.components.SongItemRow
import com.example.ui.components.SongMenuBottomSheet
import com.example.ui.components.parseDailyAccentColor
import com.example.ui.theme.*
import kotlinx.coroutines.launch
import java.util.Locale

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PlaylistScreen(
    playlistId: Int,
    playlistName: String,
    repository: MusicRepository,
    audioController: AudioController,
    onBack: () -> Unit,
    onNavigateToAddSongs: () -> Unit,
    onNavigateToPlaylistSelect: (Song) -> Unit = {},
    onSelectArtist: (Int, String) -> Unit = { _, _ -> }
) {
    val context = LocalContext.current
    var songs by remember(playlistId) { mutableStateOf<List<Song>>(emptyList()) }
    var fusePlaylistMeta by remember(playlistId) { mutableStateOf<Playlist?>(null) }
    var dailyPlaylistMeta by remember(playlistId) { mutableStateOf<DailyPlaylist?>(null) }
    var isLoading by remember(playlistId) { mutableStateOf(true) }
    var selectedSongForMenu by remember { mutableStateOf<Song?>(null) }
    var showCacheCapDialog by remember { mutableStateOf(false) }
    var showBlendStoryDialog by remember { mutableStateOf(false) }
    var showRenameDialog by remember { mutableStateOf(false) }
    var showDeleteConfirmDialog by remember { mutableStateOf(false) }
    var showLeaveFuseConfirmDialog by remember { mutableStateOf(false) }
    var isSavingCopyToLibrary by remember { mutableStateOf(false) }
    var renamedTitle by remember(playlistId) { mutableStateOf<String?>(null) }
    var searchQuery by remember(playlistId) { mutableStateOf("") }
    var cacheCapMb by remember { mutableIntStateOf(AudioCache.getCacheCapMb(context)) }
    val scope = rememberCoroutineScope()

    val isDownloadedPlaylist = playlistId == Playlist.ID_DOWNLOADED || playlistId == -2 || playlistName.contains("Download", ignoreCase = true)
    val isLikedPlaylist = playlistId == Playlist.ID_LIKED || playlistId == -1 || playlistName.contains("Liked", ignoreCase = true)
    val isOfflineBackup = playlistId == Playlist.ID_OFFLINE_BACKUP || playlistId == -3 || playlistName.contains("Offline Backup", ignoreCase = true)
    val isDailyPlaylist = !isDownloadedPlaylist && !isLikedPlaylist && !isOfflineBackup && Playlist.isDailyPlaylistId(playlistId)
    val isFusePlaylist = !isDownloadedPlaylist && !isLikedPlaylist && !isOfflineBackup && !isDailyPlaylist &&
        (fusePlaylistMeta?.isFuse == true || FuseCodeCodec.isFusePlaylistName(playlistName))
    val isEditableNormalPlaylist = !isDownloadedPlaylist && !isLikedPlaylist && !isOfflineBackup && !isDailyPlaylist && !isFusePlaylist

    val effectiveTitle = renamedTitle?.takeIf { it.isNotBlank() }
        ?: dailyPlaylistMeta?.name?.takeIf { it.isNotBlank() }
        ?: fusePlaylistMeta?.name?.takeIf { it.isNotBlank() }
        ?: playlistName
    val dailyAccentColor = remember(dailyPlaylistMeta?.accentColorHex) {
        parseDailyAccentColor(dailyPlaylistMeta?.accentColorHex, AlaktraMint)
    }
    val fallbackNames = remember(effectiveTitle) { FuseCodeCodec.parseFuseNamesFromTitle(effectiveTitle) }
    val fuseUser1Name = fusePlaylistMeta?.fuseUser1Name?.takeIf { it.isNotBlank() } ?: fallbackNames.first
    val fuseUser2Name = fusePlaylistMeta?.fuseUser2Name?.takeIf { it.isNotBlank() } ?: fallbackNames.second
    val fuseMatchScore = (fusePlaylistMeta?.fuseMatchScore ?: 0).let { if (it > 0) it else 84 }

    val playbackState by audioController.uiState.collectAsState()
    val downloadProgress by repository.downloadManager.downloadProgress.collectAsState()
    val liveDownloadedSongs by repository.downloadedSongsFlow.collectAsState(initial = emptyList())
    val membershipVersion by repository.playlistMembershipVersion.collectAsState(initial = 0L)

    LaunchedEffect(playlistId, membershipVersion) {
        if (membershipVersion > 0L &&
            !isDownloadedPlaylist &&
            !isLikedPlaylist &&
            !isOfflineBackup &&
            !isFusePlaylist &&
            !isDailyPlaylist
        ) {
            songs = repository.getCachedPlaylistSongs(playlistId)
        }
    }

    val displaySongs = if (isDownloadedPlaylist) liveDownloadedSongs else songs
    val filteredSongs = remember(displaySongs, searchQuery) {
        if (searchQuery.isBlank()) displaySongs else {
            val q = searchQuery.trim().lowercase(Locale.ROOT)
            displaySongs.filter {
                it.title.lowercase(Locale.ROOT).contains(q) ||
                    it.artist.lowercase(Locale.ROOT).contains(q)
            }
        }
    }
    val allSongsDownloaded = remember(displaySongs) {
        displaySongs.isNotEmpty() && displaySongs.all { it.isDownloaded || it.localPath != null }
    }
    val contextUri = when {
        isFusePlaylist -> "alaktra:fuse:$playlistId"
        isDailyPlaylist -> "alaktra:daily:$playlistId"
        else -> "alaktra:playlist:$playlistId"
    }

    LaunchedEffect(playlistId, playlistName) {
        isLoading = true
        val detectedFuse = !isDownloadedPlaylist && !isLikedPlaylist && !isOfflineBackup && !isDailyPlaylist &&
            (FuseCodeCodec.isFusePlaylistName(playlistName) || repository.isFusePlaylist(playlistId))

        if (isDailyPlaylist) {
            val cachedMeta = repository.getCachedDailyPlaylists().find { it.id == playlistId }
            if (cachedMeta != null) {
                dailyPlaylistMeta = cachedMeta
                if (cachedMeta.songs.isNotEmpty()) {
                    songs = cachedMeta.songs
                    isLoading = false
                }
            }
            val freshMeta = repository.getDailyPlaylistMeta(playlistId)
            if (freshMeta != null) {
                dailyPlaylistMeta = freshMeta
                songs = freshMeta.songs
            } else {
                songs = repository.getPlaylistSongs(playlistId)
            }
            isLoading = false
        } else if (detectedFuse) {
            val cachedBundle = repository.getFusePlaylistBundle(playlistId, forceRefresh = false)
            if (cachedBundle != null) {
                fusePlaylistMeta = cachedBundle.playlist
                if (cachedBundle.songs.isNotEmpty()) {
                    songs = cachedBundle.songs
                    isLoading = false
                }
            }
            val freshBundle = repository.getFusePlaylistBundle(playlistId, forceRefresh = true)
            if (freshBundle != null) {
                fusePlaylistMeta = freshBundle.playlist
                songs = freshBundle.songs
            }
            isLoading = false
        } else {
            val cached = when {
                isOfflineBackup -> repository.getOfflineBackupSongs()
                isLikedPlaylist -> repository.getCachedLikedSongs()
                isDownloadedPlaylist -> repository.getDownloadedSongs()
                else -> repository.getCachedPlaylistSongs(playlistId)
            }
            if (cached.isNotEmpty()) {
                songs = cached
                isLoading = false
            }

            val fresh = when {
                isOfflineBackup -> repository.getOfflineBackupSongs()
                isLikedPlaylist -> repository.getLikedSongs()
                isDownloadedPlaylist -> repository.getDownloadedSongs()
                else -> repository.getPlaylistSongs(playlistId)
            }
            songs = fresh
            isLoading = false
        }
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(AlaktraBackground),
        contentAlignment = Alignment.TopCenter
    ) {
        LazyColumn(
            modifier = Modifier
                .fillMaxHeight()
                .fillMaxWidth()
                .widthIn(max = 840.dp),
            contentPadding = PaddingValues(bottom = 160.dp)
        ) {
            // Gradient Header + Action Bar
            item {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(
                            Brush.verticalGradient(
                                when {
                                    isDailyPlaylist -> listOf(
                                        dailyAccentColor.copy(alpha = 0.42f),
                                        AlaktraSurface,
                                        AlaktraBackground
                                    )
                                    isFusePlaylist -> listOf(
                                        AlaktraViolet.copy(alpha = 0.56f),
                                        AlaktraCyan.copy(alpha = 0.26f),
                                        AlaktraSurface.copy(alpha = 0.92f),
                                        AlaktraBackground
                                    )
                                    isOfflineBackup -> listOf(Color(0xFF0284C7).copy(alpha = 0.5f), AlaktraSurface, AlaktraBackground)
                                    isLikedPlaylist -> listOf(Color(0xFF6366F1).copy(alpha = 0.5f), AlaktraSurface, AlaktraBackground)
                                    isDownloadedPlaylist -> listOf(Color(0xFF0D9488).copy(alpha = 0.5f), AlaktraSurface, AlaktraBackground)
                                    else -> listOf(AlaktraMint.copy(alpha = 0.35f), AlaktraSurface, AlaktraBackground)
                                }
                            )
                        )
                        .padding(start = 16.dp, top = 12.dp, end = 16.dp, bottom = 14.dp)
                ) {
                    Column(modifier = Modifier.fillMaxWidth()) {
                        // Row 1: Back button | Rounded Playlist Name Box | 3-dot More button
                        PlaylistTopHeaderBar(
                            title = effectiveTitle,
                            onBack = onBack,
                            backContentDescription = stringResource(R.string.playlist_back),
                            backTestTag = "playlist_back_button",
                            moreTestTag = "playlist_more_button",
                            showMoreButton = isEditableNormalPlaylist || isFusePlaylist || isOfflineBackup,
                            moreMenuContent = { dismiss ->
                                when {
                                    isEditableNormalPlaylist -> {
                                        PlaylistDropdownOptionRow(
                                            icon = Icons.Default.Edit,
                                            label = "Rename playlist",
                                            iconTint = AlaktraMint,
                                            testTag = "playlist_menu_rename",
                                            onClick = {
                                                dismiss()
                                                showRenameDialog = true
                                            }
                                        )
                                        PlaylistDropdownOptionRow(
                                            icon = Icons.Default.Delete,
                                            label = "Delete playlist",
                                            iconTint = Color(0xFFEF4444),
                                            textColor = Color(0xFFEF4444),
                                            testTag = "playlist_menu_delete",
                                            onClick = {
                                                dismiss()
                                                showDeleteConfirmDialog = true
                                            }
                                        )
                                    }
                                    isFusePlaylist -> {
                                        PlaylistDropdownOptionRow(
                                            icon = Icons.AutoMirrored.Filled.ExitToApp,
                                            label = "Leave fuse",
                                            iconTint = Color(0xFFEF4444),
                                            textColor = Color(0xFFEF4444),
                                            testTag = "playlist_menu_leave_fuse",
                                            onClick = {
                                                dismiss()
                                                showLeaveFuseConfirmDialog = true
                                            }
                                        )
                                    }
                                    isOfflineBackup -> {
                                        PlaylistDropdownOptionRow(
                                            icon = Icons.Default.Tune,
                                            label = "Cache cap (${AudioCache.formatCapMb(cacheCapMb)})",
                                            iconTint = AlaktraCyan,
                                            testTag = "playlist_menu_cache_cap",
                                            onClick = {
                                                dismiss()
                                                showCacheCapDialog = true
                                            }
                                        )
                                    }
                                }
                            }
                        )

                        Spacer(modifier = Modifier.height(14.dp))

                        // Row 2: Left (Download / Add to library) | Middle (Add to playlist / x% TASTE MATCH) | Right (Shuffle)
                        PlaylistActionRow(
                            leftLabel = when {
                                isFusePlaylist -> "Add to library"
                                isOfflineBackup -> "Cap: ${AudioCache.formatCapMb(cacheCapMb)}"
                                isDownloadedPlaylist -> "Offline Ready"
                                allSongsDownloaded -> "Downloaded"
                                else -> "Download"
                            },
                            leftIcon = when {
                                isFusePlaylist -> Icons.Default.LibraryAdd
                                isOfflineBackup -> Icons.Default.Tune
                                isDownloadedPlaylist || allSongsDownloaded -> Icons.Default.DownloadDone
                                else -> Icons.Default.DownloadForOffline
                            },
                            leftIconTint = if (isOfflineBackup) AlaktraCyan else AlaktraMint,
                            leftEnabled = !isDownloadedPlaylist,
                            isLeftLoading = isSavingCopyToLibrary,
                            leftTestTag = if (isFusePlaylist) "fuse_add_to_library_button" else "playlist_download_all_button",
                            onLeftClick = {
                                when {
                                    isFusePlaylist -> {
                                        if (displaySongs.isEmpty()) {
                                            Toast.makeText(context, "No tracks to save yet", Toast.LENGTH_SHORT).show()
                                        } else {
                                            isSavingCopyToLibrary = true
                                            scope.launch {
                                                val res = repository.savePlaylistCopyToLibrary(effectiveTitle, displaySongs)
                                                isSavingCopyToLibrary = false
                                                res.onSuccess { saved ->
                                                    Toast.makeText(context, "Added \"${saved.name}\" to library", Toast.LENGTH_SHORT).show()
                                                }.onFailure {
                                                    Toast.makeText(context, "Could not save playlist copy", Toast.LENGTH_SHORT).show()
                                                }
                                            }
                                        }
                                    }
                                    isOfflineBackup -> showCacheCapDialog = true
                                    else -> {
                                        if (displaySongs.isEmpty()) {
                                            Toast.makeText(context, "No songs to download", Toast.LENGTH_SHORT).show()
                                        } else {
                                            Toast.makeText(context, "Downloading playlist...", Toast.LENGTH_SHORT).show()
                                            scope.launch {
                                                displaySongs.forEach { song ->
                                                    if (!song.isDownloaded) {
                                                        repository.downloadManager.downloadSong(song)
                                                    }
                                                }
                                            }
                                        }
                                    }
                                }
                            },
                            middleLabel = when {
                                isFusePlaylist -> "$fuseMatchScore% TASTE MATCH"
                                isEditableNormalPlaylist -> "Add to playlist"
                                else -> null
                            },
                            middleIcon = when {
                                isFusePlaylist -> Icons.Default.AutoAwesome
                                isEditableNormalPlaylist -> Icons.Default.Add
                                else -> null
                            },
                            middleIconTint = AlaktraMint,
                            isMiddleHighlighted = isFusePlaylist,
                            middleTestTag = if (isFusePlaylist) "fuse_blend_story_button" else "playlist_add_tracks_button",
                            onMiddleClick = {
                                if (isFusePlaylist) {
                                    showBlendStoryDialog = true
                                } else if (isEditableNormalPlaylist) {
                                    onNavigateToAddSongs()
                                }
                            },
                            shuffleContentDescription = stringResource(R.string.playlist_shuffle),
                            shuffleTestTag = "playlist_shuffle_button",
                            onShuffleClick = {
                                if (displaySongs.isNotEmpty()) {
                                    val ctx = PlaybackContext(
                                        uri = contextUri,
                                        type = ContextType.PLAYLIST,
                                        name = effectiveTitle,
                                        trackIds = displaySongs.map { it.id },
                                        tracks = displaySongs
                                    )
                                    audioController.playContext(ctx, startIndex = 0, autoShuffle = true)
                                }
                            }
                        )

                        Spacer(modifier = Modifier.height(12.dp))

                        // Row 3: Search bar on left | Play button on right
                        PlaylistSearchAndPlayRow(
                            searchQuery = searchQuery,
                            onSearchQueryChange = { searchQuery = it },
                            placeholder = "Search in $effectiveTitle",
                            playContentDescription = stringResource(R.string.playlist_play_all),
                            searchTestTag = "playlist_search_input",
                            playTestTag = "playlist_play_all_button",
                            onPlayClick = {
                                val targetList = if (searchQuery.isNotBlank() && filteredSongs.isNotEmpty()) filteredSongs else displaySongs
                                if (targetList.isNotEmpty()) {
                                    val ctx = PlaybackContext(
                                        uri = contextUri,
                                        type = ContextType.PLAYLIST,
                                        name = effectiveTitle,
                                        trackIds = targetList.map { it.id },
                                        tracks = targetList
                                    )
                                    audioController.playContext(ctx, startIndex = 0, autoShuffle = false)
                                }
                            }
                        )
                    }
                }
            }

            if (isLoading && displaySongs.isEmpty()) {
                item {
                    Box(
                        contentAlignment = Alignment.Center,
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(150.dp)
                    ) {
                        CircularProgressIndicator(color = AlaktraMint)
                    }
                }
            } else if (displaySongs.isEmpty()) {
                item {
                    Box(
                        contentAlignment = Alignment.Center,
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 48.dp, horizontal = 24.dp)
                    ) {
                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            Icon(
                                imageVector = when {
                                    isFusePlaylist -> Icons.Default.AutoAwesome
                                    isDownloadedPlaylist -> Icons.Default.CloudDownload
                                    isLikedPlaylist -> Icons.Default.FavoriteBorder
                                    else -> Icons.Default.MusicOff
                                },
                                contentDescription = null,
                                tint = AlaktraTextMuted,
                                modifier = Modifier.size(48.dp)
                            )
                            Spacer(modifier = Modifier.height(12.dp))
                            Text(
                                text = when {
                                    isFusePlaylist -> "Curating your Fuse Blend"
                                    isDownloadedPlaylist -> "No downloaded songs yet"
                                    isLikedPlaylist -> "No liked songs yet"
                                    else -> "Playlist is empty"
                                },
                                style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                                color = AlaktraTextPrimary
                            )
                            Spacer(modifier = Modifier.height(4.dp))
                            Text(
                                text = when {
                                    isFusePlaylist -> "Once either listener likes or plays songs on the server, your 30-song Blend updates automatically."
                                    isDownloadedPlaylist -> "Download any track from any playlist or search to listen offline without internet."
                                    isLikedPlaylist -> "Tap the heart icon on any song to add it here."
                                    else -> "Add tracks from your server library."
                                },
                                style = MaterialTheme.typography.bodySmall,
                                color = AlaktraTextSecondary,
                                textAlign = androidx.compose.ui.text.style.TextAlign.Center
                            )
                        }
                    }
                }
            } else if (filteredSongs.isEmpty()) {
                item {
                    Box(
                        contentAlignment = Alignment.Center,
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 40.dp, horizontal = 24.dp)
                    ) {
                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            Icon(
                                imageVector = Icons.Default.SearchOff,
                                contentDescription = null,
                                tint = AlaktraTextMuted,
                                modifier = Modifier.size(42.dp)
                            )
                            Spacer(modifier = Modifier.height(10.dp))
                            Text(
                                text = "No matching tracks",
                                style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                                color = AlaktraTextPrimary
                            )
                            Spacer(modifier = Modifier.height(4.dp))
                            Text(
                                text = "Try another song title or artist name.",
                                style = MaterialTheme.typography.bodySmall,
                                color = AlaktraTextSecondary
                            )
                        }
                    }
                }
            } else {
                itemsIndexed(
                    items = filteredSongs,
                    key = { _, song -> song.id },
                    contentType = { _, _ -> "song_row" }
                ) { _, song ->
                    val isCurrent = playbackState.currentSong?.id == song.id
                    SongItemRow(
                        song = song,
                        isPlaying = isCurrent && playbackState.isPlaying,
                        downloadProgress = if (isFusePlaylist) null else downloadProgress[song.id],
                        showDownloadStatus = !isFusePlaylist,
                        contributorBadge = if (isFusePlaylist) {
                            {
                                FuseContributorBadge(
                                    contributor = song.fuseContributor,
                                    user1Name = fuseUser1Name,
                                    user2Name = fuseUser2Name
                                )
                            }
                        } else null,
                        onSongClick = {
                            val realIndex = displaySongs.indexOfFirst { it.id == song.id }.coerceAtLeast(0)
                            val ctx = PlaybackContext(
                                uri = contextUri,
                                type = ContextType.PLAYLIST,
                                name = effectiveTitle,
                                trackIds = displaySongs.map { it.id },
                                tracks = displaySongs
                            )
                            audioController.playContext(ctx, startIndex = realIndex, autoShuffle = false)
                        },
                        onLikeToggle = {
                            scope.launch {
                                val isLiked = repository.toggleLike(song)
                                audioController.updateSongLiked(song.id, isLiked)
                                songs = songs.map { if (it.id == song.id) it.copy(isLiked = isLiked) else it }
                            }
                        },
                        onMoreClick = { selectedSongForMenu = song }
                    )
                }
            }
        }
    }

    selectedSongForMenu?.let { song ->
        val isDownloaded = !isFusePlaylist && (song.isDownloaded || (downloadProgress[song.id] == null && song.localPath != null))
        val editablePlaylistIds by repository.observeEditablePlaylistIdsForSong(song.id)
            .collectAsState(initial = emptySet())
        SongMenuBottomSheet(
            song = song,
            isDownloaded = isDownloaded,
            isAddedToPlaylist = editablePlaylistIds.isNotEmpty(),
            allowDownload = !isFusePlaylist,
            onDismiss = { selectedSongForMenu = null },
            onAddToQueue = {
                audioController.addToQueue(song)
                Toast.makeText(context, "Added to queue: ${song.title}", Toast.LENGTH_SHORT).show()
            },
            onAddToPlaylist = {
                onNavigateToPlaylistSelect(song)
            },
            onSelectArtist = { artistId, artistName ->
                onSelectArtist(artistId, artistName)
            },
            resolveArtistAvatar = { id, name ->
                repository.peekCachedArtists()
                    .firstOrNull { (id > 0 && it.id == id) || it.name.equals(name, ignoreCase = true) }
                    ?.avatarUrl.orEmpty()
            },
            onToggleDownload = {
                if (!isFusePlaylist) {
                    scope.launch {
                        if (isDownloaded) {
                            repository.downloadManager.removeDownload(song.id)
                            songs = songs.map { if (it.id == song.id) it.copy(isDownloaded = false, localPath = null) else it }
                        } else {
                            repository.downloadManager.downloadSong(song)
                            val path = repository.downloadManager.getLocalPath(song.id)
                            songs = songs.map { if (it.id == song.id) it.copy(isDownloaded = true, localPath = path) else it }
                        }
                    }
                }
            }
        )
    }

    if (showBlendStoryDialog && isFusePlaylist) {
        FuseBlendStoryDialog(
            playlistName = effectiveTitle,
            user1Name = fuseUser1Name,
            user2Name = fuseUser2Name,
            matchScore = fuseMatchScore,
            songs = displaySongs,
            onDismiss = { showBlendStoryDialog = false },
            onPlayFuse = {
                if (displaySongs.isNotEmpty()) {
                    val ctx = PlaybackContext(
                        uri = contextUri,
                        type = ContextType.PLAYLIST,
                        name = effectiveTitle,
                        trackIds = displaySongs.map { it.id },
                        tracks = displaySongs
                    )
                    audioController.playContext(ctx, startIndex = 0, autoShuffle = false)
                }
            }
        )
    }

    if (showCacheCapDialog) {
        CacheCapSettingsDialog(
            currentCapMb = cacheCapMb,
            currentUsageBytes = AudioCache.getCacheSizeBytes(context),
            onDismissRequest = { showCacheCapDialog = false },
            onApplyCap = { newCapMb ->
                val applied = AudioCache.setCacheCapMb(context, newCapMb)
                cacheCapMb = applied
                showCacheCapDialog = false
                scope.launch {
                    if (isOfflineBackup) {
                        songs = repository.getOfflineBackupSongs()
                    }
                }
                Toast.makeText(
                    context,
                    "Song cache limit set to ${AudioCache.formatCapMb(applied)}",
                    Toast.LENGTH_SHORT
                ).show()
            }
        )
    }

    if (showRenameDialog && isEditableNormalPlaylist) {
        RenamePlaylistDialog(
            initialName = effectiveTitle,
            title = "Rename Playlist",
            onDismiss = { showRenameDialog = false },
            onConfirm = { newName ->
                showRenameDialog = false
                scope.launch {
                    val updated = repository.renamePlaylist(playlistId, newName)
                    renamedTitle = updated.name.ifBlank { newName }
                    Toast.makeText(context, "Renamed to ${renamedTitle}", Toast.LENGTH_SHORT).show()
                }
            }
        )
    }

    if (showDeleteConfirmDialog && isEditableNormalPlaylist) {
        ConfirmPlaylistActionDialog(
            title = "Delete Playlist?",
            message = "Are you sure you want to delete \"$effectiveTitle\"?",
            confirmLabel = "Delete",
            onDismiss = { showDeleteConfirmDialog = false },
            onConfirm = {
                showDeleteConfirmDialog = false
                scope.launch {
                    repository.deletePlaylist(playlistId)
                    Toast.makeText(context, "Deleted \"$effectiveTitle\"", Toast.LENGTH_SHORT).show()
                    onBack()
                }
            }
        )
    }

    if (showLeaveFuseConfirmDialog && isFusePlaylist) {
        ConfirmPlaylistActionDialog(
            title = "Leave Fuse?",
            message = "Leave \"$effectiveTitle\"? It will be removed from your library.",
            confirmLabel = "Leave Fuse",
            onDismiss = { showLeaveFuseConfirmDialog = false },
            onConfirm = {
                showLeaveFuseConfirmDialog = false
                scope.launch {
                    val res = repository.leaveFusePlaylist(playlistId)
                    if (res.isSuccess) {
                        Toast.makeText(context, "Left Fuse playlist", Toast.LENGTH_SHORT).show()
                        onBack()
                    } else {
                        Toast.makeText(context, "Could not leave Fuse playlist", Toast.LENGTH_SHORT).show()
                    }
                }
            }
        )
    }
}
