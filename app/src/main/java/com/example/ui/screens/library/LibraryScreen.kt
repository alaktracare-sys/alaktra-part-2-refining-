package com.example.ui.screens.library

import android.widget.Toast
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ExitToApp
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.material3.pulltorefresh.PullToRefreshDefaults
import androidx.compose.material3.pulltorefresh.rememberPullToRefreshState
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
import androidx.compose.ui.unit.DpOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R
import com.example.data.fuse.FuseCodeCodec
import com.example.data.repository.MusicRepository
import com.example.model.ClubPlaylistSummary
import com.example.model.Playlist
import com.example.model.Song
import com.example.ui.components.ConfirmPlaylistActionDialog
import com.example.ui.components.FuseDualAvatarCover
import com.example.ui.components.PlaylistDropdownOptionRow
import com.example.ui.theme.*
import kotlinx.coroutines.async
import kotlinx.coroutines.launch

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun LibraryScreen(
    repository: MusicRepository,
    listState: LazyListState = rememberLazyListState(),
    onNavigateToPlaylist: (Int, String) -> Unit,
    onNavigateToLikedSongs: () -> Unit,
    onNavigateToDownloadedSongs: () -> Unit,
    onNavigateToFuse: () -> Unit = {},
    onNavigateToClub: (Int?) -> Unit = {},
    onNavigateToSoundCapsule: () -> Unit = {}
) {
    var playlists by remember { mutableStateOf(repository.peekCachedPlaylists()) }
    var myClubs by remember { mutableStateOf(repository.getCachedMyClubs()) }
    val downloadedSongs by repository.downloadedSongsFlow.collectAsState(initial = emptyList())
    var likedSongsCount by remember { mutableIntStateOf(repository.authPreferences.getLikedSongIds().size) }
    var plusMenuExpanded by remember { mutableStateOf(false) }
    var isRefreshing by remember { mutableStateOf(false) }

    // Dialog states
    var showCreateDialog by remember { mutableStateOf(false) }
    var showCreateClubDialog by remember { mutableStateOf(false) }
    var showJoinClubDialog by remember { mutableStateOf(false) }
    var createClubNameInput by remember { mutableStateOf("") }
    var joinClubCodeInput by remember { mutableStateOf("") }
    var isSubmittingClub by remember { mutableStateOf(false) }
    var clubErrorMessage by remember { mutableStateOf<String?>(null) }

    var playlistToEdit by remember { mutableStateOf<Playlist?>(null) }
    var playlistToDelete by remember { mutableStateOf<Playlist?>(null) }
    var fuseToLeave by remember { mutableStateOf<Playlist?>(null) }
    var clubToLeaveOrDelete by remember { mutableStateOf<ClubPlaylistSummary?>(null) }
    var isActionBusy by remember { mutableStateOf(false) }
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    suspend fun syncLibraryFromServer(force: Boolean) {
        if (!force && !repository.authPreferences.isSyncStale("library_tab", 35_000L)) {
            return
        }
        val syncAnchor = repository.lastOnlineSyncSucceededAtMs
        kotlinx.coroutines.coroutineScope {
            val freshPlaylistsDeferred = async { repository.getPlaylists(forceRefresh = true) }
            val freshClubsDeferred = async { repository.getMyClubs() }

            playlists = freshPlaylistsDeferred.await()
            val clubRes = freshClubsDeferred.await()
            if (clubRes.isSuccess) {
                myClubs = clubRes.getOrNull() ?: emptyList()
            }
            likedSongsCount = repository.authPreferences.getLikedSongIds().size
            if (repository.lastOnlineSyncSucceededAtMs > syncAnchor) {
                repository.authPreferences.markSynced("library_tab")
            }
        }
    }

    LaunchedEffect(Unit) {
        if (playlists.isEmpty()) {
            val cached = repository.getCachedPlaylists()
            if (cached.isNotEmpty()) {
                playlists = cached
            }
        }
        if (myClubs.isEmpty()) {
            val cachedClubs = repository.getCachedMyClubs()
            if (cachedClubs.isNotEmpty()) {
                myClubs = cachedClubs
            }
        }
        likedSongsCount = repository.authPreferences.getLikedSongIds().size

        syncLibraryFromServer(force = false)
    }

    val pullRefreshState = rememberPullToRefreshState()

    Scaffold(
        containerColor = AlaktraBackground,
        contentWindowInsets = WindowInsets(0, 0, 0, 0)
    ) { _ ->
        PullToRefreshBox(
            isRefreshing = isRefreshing,
            onRefresh = {
                if (!isRefreshing) {
                    scope.launch {
                        isRefreshing = true
                        try {
                            syncLibraryFromServer(force = true)
                        } finally {
                            isRefreshing = false
                        }
                    }
                }
            },
            state = pullRefreshState,
            indicator = {
                PullToRefreshDefaults.Indicator(
                    state = pullRefreshState,
                    isRefreshing = isRefreshing,
                    containerColor = AlaktraCard,
                    color = AlaktraMint,
                    modifier = Modifier.align(Alignment.TopCenter)
                )
            },
            modifier = Modifier.fillMaxSize()
        ) {
            Box(
                modifier = Modifier.fillMaxSize(),
                contentAlignment = Alignment.TopCenter
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .widthIn(max = 840.dp)
                ) {
            // Header
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(start = 20.dp, top = 12.dp, end = 20.dp, bottom = 10.dp)
            ) {
                Text(
                    text = "Your Library",
                    style = MaterialTheme.typography.headlineMedium.copy(
                        fontWeight = FontWeight.ExtraBold,
                        fontSize = 28.sp
                    ),
                    color = AlaktraTextPrimary
                )

                Box {
                    IconButton(
                        onClick = { plusMenuExpanded = true },
                        modifier = Modifier
                            .size(48.dp)
                            .clip(CircleShape)
                            .background(AlaktraSurface)
                            .border(1.dp, AlaktraBorder, CircleShape)
                            .testTag("library_plus_button")
                    ) {
                        Icon(
                            imageVector = Icons.Default.Add,
                            contentDescription = stringResource(R.string.library_add_options),
                            tint = AlaktraMint,
                            modifier = Modifier.size(24.dp)
                        )
                    }

                    DropdownMenu(
                        expanded = plusMenuExpanded,
                        onDismissRequest = { plusMenuExpanded = false },
                        modifier = Modifier
                            .background(AlaktraCard)
                            .border(1.dp, AlaktraBorder, RoundedCornerShape(14.dp))
                    ) {
                        DropdownMenuItem(
                            text = {
                                Text(
                                    text = stringResource(R.string.menu_create_playlist),
                                    color = AlaktraTextPrimary,
                                    fontWeight = FontWeight.Medium
                                )
                            },
                            leadingIcon = {
                                Icon(
                                    imageVector = Icons.Default.PlaylistAdd,
                                    contentDescription = null,
                                    tint = AlaktraMint
                                )
                            },
                            onClick = {
                                plusMenuExpanded = false
                                showCreateDialog = true
                            },
                            modifier = Modifier.testTag("menu_create_playlist")
                        )
                        DropdownMenuItem(
                            text = {
                                Text(
                                    text = "Create Club Playlist",
                                    color = AlaktraTextPrimary,
                                    fontWeight = FontWeight.Medium
                                )
                            },
                            leadingIcon = {
                                Icon(
                                    imageVector = Icons.Default.Groups,
                                    contentDescription = null,
                                    tint = AlaktraMint
                                )
                            },
                            onClick = {
                                plusMenuExpanded = false
                                createClubNameInput = ""
                                clubErrorMessage = null
                                showCreateClubDialog = true
                            },
                            modifier = Modifier.testTag("menu_create_club")
                        )
                        DropdownMenuItem(
                            text = {
                                Text(
                                    text = "Join Club Playlist",
                                    color = AlaktraTextPrimary,
                                    fontWeight = FontWeight.Medium
                                )
                            },
                            leadingIcon = {
                                Icon(
                                    imageVector = Icons.Default.Key,
                                    contentDescription = null,
                                    tint = AlaktraMint
                                )
                            },
                            onClick = {
                                plusMenuExpanded = false
                                joinClubCodeInput = ""
                                clubErrorMessage = null
                                showJoinClubDialog = true
                            },
                            modifier = Modifier.testTag("menu_join_club")
                        )
                        DropdownMenuItem(
                            text = {
                                Text(
                                    text = stringResource(R.string.menu_create_fuse),
                                    color = AlaktraTextPrimary,
                                    fontWeight = FontWeight.Medium
                                )
                            },
                            leadingIcon = {
                                Icon(
                                    imageVector = Icons.Default.MergeType,
                                    contentDescription = null,
                                    tint = AlaktraCyan
                                )
                            },
                            onClick = {
                                plusMenuExpanded = false
                                onNavigateToFuse()
                            },
                            modifier = Modifier.testTag("menu_create_fuse")
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.height(6.dp))

            LazyColumn(
                state = listState,
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(bottom = 150.dp)
            ) {
                // Liked Songs card
                item {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable(onClick = onNavigateToLikedSongs)
                            .padding(horizontal = 20.dp, vertical = 8.dp)
                    ) {
                        Box(
                            contentAlignment = Alignment.Center,
                            modifier = Modifier
                                .size(64.dp)
                                .clip(RoundedCornerShape(12.dp))
                                .background(
                                    Brush.linearGradient(
                                        listOf(Color(0xFF4F46E5), Color(0xFF06B6D4), AlaktraMint)
                                    )
                                )
                        ) {
                            Icon(
                                imageVector = Icons.Default.Favorite,
                                contentDescription = null,
                                tint = Color.White,
                                modifier = Modifier.size(32.dp)
                            )
                        }

                        Spacer(modifier = Modifier.width(16.dp))

                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "Liked Songs",
                                style = MaterialTheme.typography.titleMedium.copy(
                                    fontWeight = FontWeight.Bold,
                                    fontSize = 16.sp
                                ),
                                color = AlaktraTextPrimary
                            )
                            Spacer(modifier = Modifier.height(3.dp))
                            Text(
                                text = "$likedSongsCount tracks",
                                style = MaterialTheme.typography.bodySmall,
                                color = AlaktraTextSecondary
                            )
                        }

                        Icon(
                            imageVector = Icons.Default.PushPin,
                            contentDescription = "Pinned",
                            tint = AlaktraMint,
                            modifier = Modifier.size(18.dp)
                        )
                    }
                }

                // Permanent Downloaded Songs / Offline Music Card
                item {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable(onClick = onNavigateToDownloadedSongs)
                            .padding(horizontal = 20.dp, vertical = 8.dp)
                    ) {
                        Box(
                            contentAlignment = Alignment.Center,
                            modifier = Modifier
                                .size(64.dp)
                                .clip(RoundedCornerShape(12.dp))
                                .background(
                                    Brush.linearGradient(
                                        listOf(Color(0xFF0F766E), Color(0xFF14B8A6), AlaktraMint)
                                    )
                                )
                        ) {
                            Icon(
                                imageVector = Icons.Default.DownloadDone,
                                contentDescription = null,
                                tint = Color.White,
                                modifier = Modifier.size(32.dp)
                            )
                        }

                        Spacer(modifier = Modifier.width(16.dp))

                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "Downloaded Songs",
                                style = MaterialTheme.typography.titleMedium.copy(
                                    fontWeight = FontWeight.Bold,
                                    fontSize = 16.sp
                                ),
                                color = AlaktraTextPrimary
                            )
                            Spacer(modifier = Modifier.height(3.dp))
                            Text(
                                text = "${downloadedSongs.size} tracks",
                                style = MaterialTheme.typography.bodySmall,
                                color = AlaktraTextSecondary
                            )
                        }

                        Icon(
                            imageVector = Icons.Default.OfflinePin,
                            contentDescription = "Offline ready",
                            tint = AlaktraMint,
                            modifier = Modifier.size(18.dp)
                        )
                    }
                }

                // Collaborative Club Playlists Items
                if (myClubs.isNotEmpty()) {
                    items(
                        items = myClubs,
                        key = { "club_${it.clubId}" },
                        contentType = { "library_club_row" }
                    ) { club ->
                        var clubMenuExpanded by remember { mutableStateOf(false) }
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable { onNavigateToClub(club.clubId) }
                                .padding(start = 20.dp, end = 8.dp, top = 8.dp, bottom = 8.dp)
                                .testTag("library_club_item_${club.clubId}")
                        ) {
                            Box(
                                contentAlignment = Alignment.Center,
                                modifier = Modifier
                                    .size(64.dp)
                                    .clip(RoundedCornerShape(12.dp))
                                    .background(
                                        Brush.linearGradient(
                                            listOf(Color(0xFF7C3AED), Color(0xFF8B5CF6), AlaktraMint)
                                        )
                                    )
                            ) {
                                Icon(
                                    imageVector = Icons.Default.Groups,
                                    contentDescription = null,
                                    tint = Color.White,
                                    modifier = Modifier.size(32.dp)
                                )
                            }

                            Spacer(modifier = Modifier.width(16.dp))

                            Column(modifier = Modifier.weight(1f)) {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Text(
                                        text = club.name,
                                        style = MaterialTheme.typography.titleMedium.copy(
                                            fontWeight = FontWeight.Bold,
                                            fontSize = 16.sp
                                        ),
                                        color = AlaktraTextPrimary,
                                        maxLines = 1,
                                        overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis,
                                        modifier = Modifier.weight(1f, fill = false)
                                    )
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Box(
                                        modifier = Modifier
                                            .clip(RoundedCornerShape(4.dp))
                                            .background(AlaktraMint.copy(alpha = 0.15f))
                                            .padding(horizontal = 5.dp, vertical = 1.dp)
                                    ) {
                                        Text(
                                            text = "#${club.code}",
                                            fontSize = 11.sp,
                                            fontWeight = FontWeight.Bold,
                                            color = AlaktraMint
                                        )
                                    }
                                }
                                Spacer(modifier = Modifier.height(3.dp))
                                Text(
                                    text = "${club.memberCount} members • ${club.songCount} tracks",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = AlaktraTextSecondary
                                )
                            }

                            Box {
                                IconButton(
                                    onClick = { clubMenuExpanded = true },
                                    modifier = Modifier.testTag("library_club_more_${club.clubId}")
                                ) {
                                    Icon(
                                        imageVector = Icons.Default.MoreVert,
                                        contentDescription = "Collaborative playlist options",
                                        tint = AlaktraTextSecondary
                                    )
                                }
                                DropdownMenu(
                                    expanded = clubMenuExpanded,
                                    onDismissRequest = { clubMenuExpanded = false },
                                    offset = DpOffset(0.dp, 4.dp),
                                    shape = RoundedCornerShape(16.dp),
                                    containerColor = AlaktraCard,
                                    border = BorderStroke(1.dp, AlaktraBorder),
                                    shadowElevation = 10.dp
                                ) {
                                    PlaylistDropdownOptionRow(
                                        icon = Icons.Default.LibraryAdd,
                                        label = "Add to library",
                                        iconTint = AlaktraMint,
                                        testTag = "library_club_add_to_library_${club.clubId}",
                                        onClick = {
                                            clubMenuExpanded = false
                                            if (isActionBusy) return@PlaylistDropdownOptionRow
                                            isActionBusy = true
                                            scope.launch {
                                                val detailsRes = repository.getClubDetails(club.clubId)
                                                if (detailsRes.isFailure) {
                                                    isActionBusy = false
                                                    Toast.makeText(
                                                        context,
                                                        detailsRes.exceptionOrNull()?.message ?: "Could not load playlist tracks",
                                                        Toast.LENGTH_SHORT
                                                    ).show()
                                                } else {
                                                    val songs = detailsRes.getOrNull()?.songs?.map { it.song }.orEmpty()
                                                    val copyRes = repository.savePlaylistCopyToLibrary(club.name, songs)
                                                    isActionBusy = false
                                                    copyRes.onSuccess { saved ->
                                                        playlists = (playlists + saved).distinctBy { it.id }
                                                        Toast.makeText(
                                                            context,
                                                            "Added \"${saved.name}\" to library",
                                                            Toast.LENGTH_SHORT
                                                        ).show()
                                                    }.onFailure {
                                                        Toast.makeText(
                                                            context,
                                                            "Could not save playlist copy",
                                                            Toast.LENGTH_SHORT
                                                        ).show()
                                                    }
                                                }
                                            }
                                        }
                                    )
                                    PlaylistDropdownOptionRow(
                                        icon = if (club.isOwner) Icons.Default.Delete else Icons.AutoMirrored.Filled.ExitToApp,
                                        label = if (club.isOwner) "Delete collab" else "Leave collab",
                                        iconTint = Color(0xFFEF4444),
                                        textColor = Color(0xFFEF4444),
                                        testTag = "library_club_leave_or_delete_${club.clubId}",
                                        onClick = {
                                            clubMenuExpanded = false
                                            clubToLeaveOrDelete = club
                                        }
                                    )
                                }
                            }
                        }
                    }
                }

                // Playlists List
                if (playlists.isEmpty()) {
                    item {
                        Box(
                            contentAlignment = Alignment.Center,
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(vertical = 32.dp, horizontal = 24.dp)
                        ) {
                            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                Text(
                                    text = "No custom playlists yet",
                                    style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                                    color = AlaktraTextPrimary
                                )
                                Spacer(modifier = Modifier.height(4.dp))
                                Text(
                                    text = "Tap '+' to create your first music collection.",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = AlaktraTextSecondary
                                )
                            }
                        }
                    }
                } else {
                    items(
                        items = playlists,
                        key = { it.id },
                        contentType = { "library_playlist_row" }
                    ) { playlist ->
                            var menuExpanded by remember { mutableStateOf(false) }
                            val isFusePlaylist = remember(playlist.id, playlist.name, playlist.isFuse) {
                                playlist.isFuse || FuseCodeCodec.isFusePlaylistName(playlist.name)
                            }
                            val fallbackNames = remember(playlist.name, isFusePlaylist) {
                                if (isFusePlaylist) FuseCodeCodec.parseFuseNamesFromTitle(playlist.name) else ("" to "")
                            }
                            val fuseU1 = playlist.fuseUser1Name.ifBlank { fallbackNames.first }
                            val fuseU2 = playlist.fuseUser2Name.ifBlank { fallbackNames.second }

                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable { onNavigateToPlaylist(playlist.id, playlist.name) }
                                    .padding(start = 20.dp, end = 8.dp, top = 8.dp, bottom = 8.dp)
                            ) {
                                if (isFusePlaylist) {
                                    FuseDualAvatarCover(
                                        user1Name = fuseU1,
                                        user2Name = fuseU2,
                                        size = 64.dp,
                                        cornerRadius = 12.dp
                                    )
                                } else {
                                    Box(
                                        contentAlignment = Alignment.Center,
                                        modifier = Modifier
                                            .size(64.dp)
                                            .clip(RoundedCornerShape(12.dp))
                                            .background(AlaktraSurface)
                                            .border(1.dp, AlaktraBorder, RoundedCornerShape(12.dp))
                                    ) {
                                        Icon(
                                            imageVector = Icons.Default.QueueMusic,
                                            contentDescription = null,
                                            tint = AlaktraMint,
                                            modifier = Modifier.size(32.dp)
                                        )
                                    }
                                }

                                Spacer(modifier = Modifier.width(16.dp))

                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = playlist.name,
                                        style = MaterialTheme.typography.titleMedium.copy(
                                            fontWeight = FontWeight.SemiBold,
                                            fontSize = 15.sp
                                        ),
                                        color = AlaktraTextPrimary
                                    )
                                    Spacer(modifier = Modifier.height(3.dp))
                                    Text(
                                        text = if (isFusePlaylist) {
                                            val scorePart = if (playlist.fuseMatchScore > 0) "${playlist.fuseMatchScore}% match • " else ""
                                            "$scorePart${playlist.songCount} tracks"
                                        } else {
                                            "${playlist.songCount} tracks"
                                        },
                                        style = MaterialTheme.typography.bodySmall,
                                        color = if (isFusePlaylist) AlaktraCyan else AlaktraTextSecondary
                                    )
                                }

                                Box {
                                    IconButton(
                                        onClick = { menuExpanded = true },
                                        modifier = Modifier.testTag(
                                            if (isFusePlaylist) "library_fuse_more_${playlist.id}" else "library_playlist_more_${playlist.id}"
                                        )
                                    ) {
                                        Icon(
                                            imageVector = Icons.Default.MoreVert,
                                            contentDescription = "Options",
                                            tint = AlaktraTextSecondary
                                        )
                                    }
                                    DropdownMenu(
                                        expanded = menuExpanded,
                                        onDismissRequest = { menuExpanded = false },
                                        offset = DpOffset(0.dp, 4.dp),
                                        shape = RoundedCornerShape(16.dp),
                                        containerColor = AlaktraCard,
                                        border = BorderStroke(1.dp, AlaktraBorder),
                                        shadowElevation = 10.dp
                                    ) {
                                        if (isFusePlaylist) {
                                            PlaylistDropdownOptionRow(
                                                icon = Icons.Default.LibraryAdd,
                                                label = "Add to library",
                                                iconTint = AlaktraMint,
                                                testTag = "library_fuse_add_to_library_${playlist.id}",
                                                onClick = {
                                                    menuExpanded = false
                                                    if (isActionBusy) return@PlaylistDropdownOptionRow
                                                    isActionBusy = true
                                                    scope.launch {
                                                        val bundle = repository.getFusePlaylistBundle(playlist.id, forceRefresh = false)
                                                        val songs = bundle?.songs?.takeIf { it.isNotEmpty() }
                                                            ?: repository.getPlaylistSongs(playlist.id)
                                                        val copyRes = repository.savePlaylistCopyToLibrary(playlist.name, songs)
                                                        isActionBusy = false
                                                        copyRes.onSuccess { saved ->
                                                            playlists = (playlists + saved).distinctBy { it.id }
                                                            Toast.makeText(
                                                                context,
                                                                "Added \"${saved.name}\" to library",
                                                                Toast.LENGTH_SHORT
                                                            ).show()
                                                        }.onFailure {
                                                            Toast.makeText(
                                                                context,
                                                                "Could not save playlist copy",
                                                                Toast.LENGTH_SHORT
                                                            ).show()
                                                        }
                                                    }
                                                }
                                            )
                                            PlaylistDropdownOptionRow(
                                                icon = Icons.AutoMirrored.Filled.ExitToApp,
                                                label = "Leave fuse",
                                                iconTint = Color(0xFFEF4444),
                                                textColor = Color(0xFFEF4444),
                                                testTag = "library_fuse_leave_${playlist.id}",
                                                onClick = {
                                                    menuExpanded = false
                                                    fuseToLeave = playlist
                                                }
                                            )
                                        } else {
                                            PlaylistDropdownOptionRow(
                                                icon = Icons.Default.Edit,
                                                label = "Rename",
                                                iconTint = AlaktraMint,
                                                testTag = "library_playlist_rename_${playlist.id}",
                                                onClick = {
                                                    menuExpanded = false
                                                    playlistToEdit = playlist
                                                }
                                            )
                                            PlaylistDropdownOptionRow(
                                                icon = Icons.Default.Delete,
                                                label = "Delete",
                                                iconTint = Color(0xFFEF4444),
                                                textColor = Color(0xFFEF4444),
                                                testTag = "library_playlist_delete_${playlist.id}",
                                                onClick = {
                                                    menuExpanded = false
                                                    playlistToDelete = playlist
                                                }
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
        }
    }

    // Create Playlist Dialog
    if (showCreateDialog) {
        var newPlaylistName by remember { mutableStateOf("") }
        AlertDialog(
            onDismissRequest = { showCreateDialog = false },
            containerColor = AlaktraCard,
            title = { Text("Give your playlist a name", color = AlaktraTextPrimary, fontWeight = FontWeight.Bold) },
            text = {
                OutlinedTextField(
                    value = newPlaylistName,
                    onValueChange = { newPlaylistName = it },
                    placeholder = { Text("My Playlist #1", color = AlaktraTextMuted) },
                    singleLine = true,
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedTextColor = AlaktraTextPrimary,
                        unfocusedTextColor = AlaktraTextPrimary,
                        focusedBorderColor = AlaktraMint,
                        unfocusedBorderColor = AlaktraBorder
                    )
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        val name = newPlaylistName.trim().ifEmpty { "New Playlist" }
                        scope.launch {
                            val created = repository.createPlaylist(name)
                            playlists = playlists + created
                            showCreateDialog = false
                        }
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = AlaktraMint, contentColor = Color(0xFF041C12))
                ) {
                    Text("Create", fontWeight = FontWeight.Bold)
                }
            },
            dismissButton = {
                TextButton(onClick = { showCreateDialog = false }) {
                    Text("Cancel", color = AlaktraTextSecondary)
                }
            }
        )
    }

    // Create Club Playlist Dialog (Simple dialog asking ONLY for Club Name + Create button)
    if (showCreateClubDialog) {
        AlertDialog(
            onDismissRequest = { if (!isSubmittingClub) showCreateClubDialog = false },
            containerColor = AlaktraCard,
            title = { Text("New Club Playlist", color = AlaktraTextPrimary, fontWeight = FontWeight.Bold) },
            text = {
                Column {
                    OutlinedTextField(
                        value = createClubNameInput,
                        onValueChange = { createClubNameInput = it },
                        placeholder = { Text("e.g. Chill Beats, Roadtrip", color = AlaktraTextMuted) },
                        singleLine = true,
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedTextColor = AlaktraTextPrimary,
                            unfocusedTextColor = AlaktraTextPrimary,
                            focusedBorderColor = AlaktraMint,
                            unfocusedBorderColor = AlaktraBorder
                        ),
                        modifier = Modifier.fillMaxWidth().testTag("library_club_name_input")
                    )
                    if (clubErrorMessage != null) {
                        Spacer(modifier = Modifier.height(6.dp))
                        Text(text = clubErrorMessage!!, color = Color(0xFFEF4444), fontSize = 12.sp)
                    }
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        val name = createClubNameInput.trim().ifEmpty { "Collaborative Playlist" }
                        isSubmittingClub = true
                        clubErrorMessage = null
                        scope.launch {
                            val res = repository.createClub(name)
                            isSubmittingClub = false
                            if (res.isSuccess) {
                                showCreateClubDialog = false
                                val created = res.getOrNull()!!
                                onNavigateToClub(created.clubId)
                            } else {
                                clubErrorMessage = res.exceptionOrNull()?.message ?: "Could not create club playlist"
                            }
                        }
                    },
                    enabled = !isSubmittingClub,
                    colors = ButtonDefaults.buttonColors(containerColor = AlaktraMint, contentColor = Color(0xFF041C12)),
                    modifier = Modifier.testTag("library_club_create_confirm")
                ) {
                    if (isSubmittingClub) {
                        CircularProgressIndicator(color = Color(0xFF041C12), modifier = Modifier.size(16.dp), strokeWidth = 2.dp)
                    } else {
                        Text("Create", fontWeight = FontWeight.Bold)
                    }
                }
            },
            dismissButton = {
                TextButton(
                    onClick = { showCreateClubDialog = false },
                    enabled = !isSubmittingClub
                ) {
                    Text("Cancel", color = AlaktraTextSecondary)
                }
            }
        )
    }

    // Join Club Playlist Dialog
    if (showJoinClubDialog) {
        AlertDialog(
            onDismissRequest = { if (!isSubmittingClub) showJoinClubDialog = false },
            containerColor = AlaktraCard,
            title = { Text("Join Club Playlist", color = AlaktraTextPrimary, fontWeight = FontWeight.Bold) },
            text = {
                Column {
                    Text(
                        text = "Enter the 6-character invite code shared by your friend:",
                        style = MaterialTheme.typography.bodySmall,
                        color = AlaktraTextSecondary
                    )
                    Spacer(modifier = Modifier.height(8.dp))
                    OutlinedTextField(
                        value = joinClubCodeInput,
                        onValueChange = { joinClubCodeInput = it.uppercase() },
                        placeholder = { Text("e.g. AK89Z2", color = AlaktraTextMuted) },
                        singleLine = true,
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedTextColor = AlaktraTextPrimary,
                            unfocusedTextColor = AlaktraTextPrimary,
                            focusedBorderColor = AlaktraMint,
                            unfocusedBorderColor = AlaktraBorder
                        ),
                        modifier = Modifier.fillMaxWidth().testTag("library_club_code_input")
                    )
                    if (clubErrorMessage != null) {
                        Spacer(modifier = Modifier.height(6.dp))
                        Text(text = clubErrorMessage!!, color = Color(0xFFEF4444), fontSize = 12.sp)
                    }
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        val code = joinClubCodeInput.trim().uppercase()
                        if (code.isBlank()) return@Button
                        isSubmittingClub = true
                        clubErrorMessage = null
                        scope.launch {
                            val res = repository.joinClub(code)
                            isSubmittingClub = false
                            if (res.isSuccess) {
                                showJoinClubDialog = false
                                val joined = res.getOrNull()!!
                                onNavigateToClub(joined.clubId)
                            } else {
                                clubErrorMessage = res.exceptionOrNull()?.message ?: "Club playlist not found"
                            }
                        }
                    },
                    enabled = !isSubmittingClub,
                    colors = ButtonDefaults.buttonColors(containerColor = AlaktraMint, contentColor = Color(0xFF041C12)),
                    modifier = Modifier.testTag("library_club_join_confirm")
                ) {
                    if (isSubmittingClub) {
                        CircularProgressIndicator(color = Color(0xFF041C12), modifier = Modifier.size(16.dp), strokeWidth = 2.dp)
                    } else {
                        Text("Join", fontWeight = FontWeight.Bold)
                    }
                }
            },
            dismissButton = {
                TextButton(
                    onClick = { showJoinClubDialog = false },
                    enabled = !isSubmittingClub
                ) {
                    Text("Cancel", color = AlaktraTextSecondary)
                }
            }
        )
    }

    // Rename Playlist Dialog
    playlistToEdit?.let { playlist ->
        var editName by remember { mutableStateOf(playlist.name) }
        AlertDialog(
            onDismissRequest = { playlistToEdit = null },
            containerColor = AlaktraCard,
            title = { Text("Rename Playlist", color = AlaktraTextPrimary, fontWeight = FontWeight.Bold) },
            text = {
                OutlinedTextField(
                    value = editName,
                    onValueChange = { editName = it },
                    singleLine = true,
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedTextColor = AlaktraTextPrimary,
                        unfocusedTextColor = AlaktraTextPrimary,
                        focusedBorderColor = AlaktraMint,
                        unfocusedBorderColor = AlaktraBorder
                    )
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        val name = editName.trim().ifEmpty { playlist.name }
                        scope.launch {
                            val updated = repository.renamePlaylist(playlist.id, name)
                            playlists = playlists.map { if (it.id == playlist.id) updated else it }
                            playlistToEdit = null
                        }
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = AlaktraMint, contentColor = Color(0xFF041C12))
                ) {
                    Text("Save", fontWeight = FontWeight.Bold)
                }
            },
            dismissButton = {
                TextButton(onClick = { playlistToEdit = null }) {
                    Text("Cancel", color = AlaktraTextSecondary)
                }
            }
        )
    }

    // Delete Confirmation Dialog
    playlistToDelete?.let { playlist ->
        AlertDialog(
            onDismissRequest = { playlistToDelete = null },
            containerColor = AlaktraCard,
            title = { Text("Delete Playlist?", color = AlaktraTextPrimary, fontWeight = FontWeight.Bold) },
            text = { Text("Are you sure you want to delete \"${playlist.name}\"?", color = AlaktraTextSecondary) },
            confirmButton = {
                Button(
                    onClick = {
                        scope.launch {
                            repository.deletePlaylist(playlist.id)
                            playlists = playlists.filter { it.id != playlist.id }
                            playlistToDelete = null
                        }
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = Color(0xFFEF4444), contentColor = Color.White)
                ) {
                    Text("Delete", fontWeight = FontWeight.Bold)
                }
            },
            dismissButton = {
                TextButton(onClick = { playlistToDelete = null }) {
                    Text("Cancel", color = AlaktraTextSecondary)
                }
            }
        )
    }

    // Leave Fuse Confirmation Dialog
    fuseToLeave?.let { fusePlaylist ->
        ConfirmPlaylistActionDialog(
            title = "Leave Fuse?",
            message = "Remove \"${fusePlaylist.name}\" from your library? You can create a new Fuse blend anytime.",
            confirmLabel = "Leave fuse",
            onDismiss = { fuseToLeave = null },
            onConfirm = {
                val target = fusePlaylist
                fuseToLeave = null
                scope.launch {
                    val res = repository.leaveFusePlaylist(target.id)
                    res.onSuccess {
                        playlists = playlists.filterNot { it.id == target.id }
                        Toast.makeText(context, "Left Fuse playlist", Toast.LENGTH_SHORT).show()
                    }.onFailure { err ->
                        Toast.makeText(context, err.message ?: "Could not leave Fuse", Toast.LENGTH_SHORT).show()
                    }
                }
            }
        )
    }

    // Leave or Delete Collaborative Playlist Dialog
    clubToLeaveOrDelete?.let { club ->
        val isOwner = club.isOwner
        ConfirmPlaylistActionDialog(
            title = if (isOwner) "Delete Collaborative Playlist?" else "Leave Collaborative Playlist?",
            message = if (isOwner) {
                "Deleting \"${club.name}\" will permanently remove it for all collaborators."
            } else {
                "You will leave \"${club.name}\" and can rejoin later using invite code ${club.code}."
            },
            confirmLabel = if (isOwner) "Delete collab" else "Leave collab",
            onDismiss = { clubToLeaveOrDelete = null },
            onConfirm = {
                val target = club
                clubToLeaveOrDelete = null
                scope.launch {
                    val res = if (target.isOwner) {
                        repository.deleteClub(target.clubId)
                    } else {
                        repository.leaveClub(target.clubId)
                    }
                    res.onSuccess {
                        myClubs = myClubs.filterNot { it.clubId == target.clubId }
                        Toast.makeText(
                            context,
                            if (target.isOwner) "Deleted collaborative playlist" else "Left collaborative playlist",
                            Toast.LENGTH_SHORT
                        ).show()
                    }.onFailure { err ->
                        Toast.makeText(
                            context,
                            err.message ?: "Action failed",
                            Toast.LENGTH_SHORT
                        ).show()
                    }
                }
            }
        )
    }
}

