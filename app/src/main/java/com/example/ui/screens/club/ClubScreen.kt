package com.example.ui.screens.club

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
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
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.zIndex
import com.example.audio.AudioController
import com.example.audio.ContextType
import com.example.audio.PlaybackContext
import com.example.data.repository.MusicRepository
import com.example.model.ClubMember
import com.example.model.ClubPlaylistDetails
import com.example.model.Song
import com.example.ui.components.BottomBlackGradientScrim
import com.example.ui.components.ConfirmPlaylistActionDialog
import com.example.ui.components.PlaylistActionRow
import com.example.ui.components.PlaylistDropdownOptionRow
import com.example.ui.components.PlaylistSearchAndPlayRow
import com.example.ui.components.PlaylistTopHeaderBar
import com.example.ui.components.RenamePlaylistDialog
import com.example.ui.components.SongCover
import com.example.ui.components.SongItemRow
import com.example.ui.components.SongMenuBottomSheet
import com.example.ui.theme.*
import kotlinx.coroutines.launch
import java.util.Locale

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ClubScreen(
    repository: MusicRepository,
    audioController: AudioController,
    initialClubId: Int? = null,
    onBack: () -> Unit,
    onNavigateToPlaylistSelect: (Song) -> Unit = {},
    onSelectArtist: (Int, String) -> Unit = { _, _ -> }
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    var selectedClubId by remember(initialClubId) { mutableStateOf(initialClubId) }
    var playlistDetails by remember { mutableStateOf<ClubPlaylistDetails?>(null) }
    var isLoadingDetails by remember { mutableStateOf(true) }

    // Bottom sheet & dialog states
    var showCollaboratorsSheet by remember { mutableStateOf(false) }
    var showAddSongSheet by remember { mutableStateOf(false) }
    var showRenameCollabDialog by remember { mutableStateOf(false) }
    var showLeaveOrDeleteDialog by remember { mutableStateOf(false) }
    var isSavingCopyToLibrary by remember { mutableStateOf(false) }
    var playlistSearchQuery by remember(selectedClubId) { mutableStateOf("") }
    var selectedSongForMenu by remember { mutableStateOf<Song?>(null) }

    // Catalog search state
    var catalogSongs by remember { mutableStateOf<List<Song>>(emptyList()) }
    var searchQuery by remember { mutableStateOf("") }
    var isLoadingCatalog by remember { mutableStateOf(false) }

    val playbackState by audioController.uiState.collectAsState()
    val currentUser by repository.currentUser.collectAsState()
    var removingUserId by remember { mutableStateOf<Int?>(null) }

    fun loadClubDetails(clubId: Int) {
        scope.launch {
            isLoadingDetails = true
            val res = repository.getClubDetails(clubId)
            isLoadingDetails = false
            if (res.isSuccess) {
                playlistDetails = res.getOrNull()
            } else {
                Toast.makeText(context, "Could not load playlist", Toast.LENGTH_SHORT).show()
                onBack()
            }
        }
    }

    fun loadCatalog() {
        scope.launch {
            isLoadingCatalog = true
            try {
                catalogSongs = repository.getSongs()
            } catch (_: Exception) {}
            isLoadingCatalog = false
        }
    }

    LaunchedEffect(selectedClubId) {
        if (selectedClubId != null) {
            loadClubDetails(selectedClubId!!)
        } else {
            onBack()
        }
    }

    BackHandler {
        onBack()
    }

    val contextUri = "alaktra:club:${selectedClubId ?: 0}"
    val effectiveTitle = playlistDetails?.name ?: "Collaborative Playlist"
    val allClubSongs = remember(playlistDetails) { playlistDetails?.songs ?: emptyList() }
    val displaySongs = remember(allClubSongs) { allClubSongs.map { it.song } }
    val filteredClubSongs = remember(allClubSongs, playlistSearchQuery) {
        if (playlistSearchQuery.isBlank()) allClubSongs else {
            val q = playlistSearchQuery.trim().lowercase(Locale.ROOT)
            allClubSongs.filter {
                it.song.title.lowercase(Locale.ROOT).contains(q) ||
                    it.song.artist.lowercase(Locale.ROOT).contains(q)
            }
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
            // Header Gradient & Top Action Section
            item {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(
                            Brush.verticalGradient(
                                listOf(
                                    AlaktraMint.copy(alpha = 0.35f),
                                    AlaktraSurface,
                                    AlaktraBackground
                                )
                            )
                        )
                        .padding(start = 16.dp, top = 12.dp, end = 16.dp, bottom = 14.dp)
                ) {
                    Column(modifier = Modifier.fillMaxWidth()) {
                        // Row 1: Back button | Rounded Collab Name Box | 3-dot More button
                        PlaylistTopHeaderBar(
                            title = effectiveTitle,
                            onBack = onBack,
                            backContentDescription = "Back",
                            backTestTag = "club_back_button",
                            moreTestTag = "club_more_button",
                            showMoreButton = playlistDetails != null,
                            moreMenuContent = { dismiss ->
                                val details = playlistDetails
                                if (details != null) {
                                    PlaylistDropdownOptionRow(
                                        icon = Icons.Default.People,
                                        label = "Collaborators",
                                        iconTint = AlaktraMint,
                                        testTag = "club_menu_collaborators",
                                        onClick = {
                                            dismiss()
                                            showCollaboratorsSheet = true
                                        }
                                    )
                                    PlaylistDropdownOptionRow(
                                        icon = Icons.Default.Edit,
                                        label = "Rename collab",
                                        iconTint = AlaktraTextPrimary,
                                        testTag = "club_menu_rename",
                                        onClick = {
                                            dismiss()
                                            showRenameCollabDialog = true
                                        }
                                    )
                                    if (details.isOwner) {
                                        PlaylistDropdownOptionRow(
                                            icon = Icons.Default.DeleteForever,
                                            label = "Delete collab",
                                            iconTint = Color(0xFFEF4444),
                                            textColor = Color(0xFFEF4444),
                                            testTag = "club_menu_delete",
                                            onClick = {
                                                dismiss()
                                                showLeaveOrDeleteDialog = true
                                            }
                                        )
                                    } else {
                                        PlaylistDropdownOptionRow(
                                            icon = Icons.AutoMirrored.Filled.ExitToApp,
                                            label = "Leave collab",
                                            iconTint = Color(0xFFEF4444),
                                            textColor = Color(0xFFEF4444),
                                            testTag = "club_menu_leave",
                                            onClick = {
                                                dismiss()
                                                showLeaveOrDeleteDialog = true
                                            }
                                        )
                                    }
                                }
                            }
                        )

                        Spacer(modifier = Modifier.height(14.dp))

                        // Row 2: Add to library | Add to playlist | Shuffle
                        PlaylistActionRow(
                            leftLabel = "Add to library",
                            leftIcon = Icons.Default.LibraryAdd,
                            leftIconTint = AlaktraMint,
                            isLeftLoading = isSavingCopyToLibrary,
                            leftTestTag = "club_add_to_library_button",
                            onLeftClick = {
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
                            },
                            middleLabel = "Add to playlist",
                            middleIcon = Icons.Default.Add,
                            middleIconTint = AlaktraMint,
                            middleTestTag = "club_add_tracks_button",
                            onMiddleClick = {
                                loadCatalog()
                                showAddSongSheet = true
                            },
                            shuffleContentDescription = "Shuffle",
                            shuffleTestTag = "club_shuffle_button",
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
                            searchQuery = playlistSearchQuery,
                            onSearchQueryChange = { playlistSearchQuery = it },
                            placeholder = "Search in $effectiveTitle",
                            playContentDescription = "Play",
                            searchTestTag = "club_search_input",
                            playTestTag = "club_play_all_button",
                            onPlayClick = {
                                val targetList = if (playlistSearchQuery.isNotBlank() && filteredClubSongs.isNotEmpty()) {
                                    filteredClubSongs.map { it.song }
                                } else {
                                    displaySongs
                                }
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

            if (isLoadingDetails && displaySongs.isEmpty()) {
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
                                imageVector = Icons.Default.MusicOff,
                                contentDescription = null,
                                tint = AlaktraTextMuted,
                                modifier = Modifier.size(48.dp)
                            )
                            Spacer(modifier = Modifier.height(12.dp))
                            Text(
                                text = "Playlist is empty",
                                style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                                color = AlaktraTextPrimary
                            )
                            Spacer(modifier = Modifier.height(4.dp))
                            Text(
                                text = "Add tracks from your server library. Anyone in this collaborative playlist can add songs!",
                                style = MaterialTheme.typography.bodySmall,
                                color = AlaktraTextSecondary,
                                textAlign = TextAlign.Center
                            )
                        }
                    }
                }
            } else if (filteredClubSongs.isEmpty()) {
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
                    items = filteredClubSongs,
                    key = { _, clubSong -> clubSong.song.id },
                    contentType = { _, _ -> "song_row" }
                ) { _, clubSong ->
                    val song = clubSong.song
                    val isCurrent = playbackState.currentSong?.id == song.id
                    SongItemRow(
                        song = song,
                        isPlaying = isCurrent && playbackState.isPlaying,
                        showDownloadStatus = true,
                        contributorBadge = {
                            if (clubSong.addedByUsername.isNotBlank()) {
                                Text(
                                    text = "by @${clubSong.addedByUsername}",
                                    color = AlaktraMint,
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.Bold,
                                    modifier = Modifier.padding(end = 6.dp)
                                )
                            }
                        },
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
                                loadClubDetails(selectedClubId!!)
                            }
                        },
                        onMoreClick = { selectedSongForMenu = song }
                    )
                }
            }
        }
    }

    // SONG MENU BOTTOM SHEET
    selectedSongForMenu?.let { song ->
        val editablePlaylistIds by repository.observeEditablePlaylistIdsForSong(song.id)
            .collectAsState(initial = emptySet())
        SongMenuBottomSheet(
            song = song,
            isDownloaded = song.isDownloaded,
            isAddedToPlaylist = editablePlaylistIds.isNotEmpty(),
            allowDownload = true,
            onDismiss = { selectedSongForMenu = null },
            onAddToQueue = {
                audioController.addToQueue(song)
                Toast.makeText(context, "Added to queue: ${song.title}", Toast.LENGTH_SHORT).show()
            },
            onAddToPlaylist = { onNavigateToPlaylistSelect(song) },
            onToggleDownload = {
                scope.launch {
                    if (song.isDownloaded) {
                        repository.downloadManager.removeDownload(song.id)
                    } else {
                        repository.downloadManager.downloadSong(song)
                    }
                    loadClubDetails(selectedClubId!!)
                }
            },
            onSelectArtist = { artistId, artistName ->
                onSelectArtist(artistId, artistName)
            },
            resolveArtistAvatar = { id, name ->
                repository.peekCachedArtists()
                    .firstOrNull { (id > 0 && it.id == id) || it.name.equals(name, ignoreCase = true) }
                    ?.avatarUrl.orEmpty()
            }
        )
    }

    // COLLABORATORS & CODE DRAWER (BOTTOM SHEET)
    if (showCollaboratorsSheet && playlistDetails != null) {
        val details = playlistDetails!!
        val currentUserId = currentUser?.id
        val sortedMembers = remember(details.members, details.ownerUserId, currentUserId) {
            details.members.sortedWith(
                compareBy<ClubMember>(
                    { member ->
                        when {
                            member.userId == details.ownerUserId || member.isOwner -> 0
                            currentUserId != null && member.userId == currentUserId -> 1
                            else -> 2
                        }
                    },
                    { it.username.lowercase(Locale.ROOT) }
                )
            )
        }
        ModalBottomSheet(
            onDismissRequest = { showCollaboratorsSheet = false },
            containerColor = AlaktraCard,
            contentWindowInsets = { WindowInsets(0, 0, 0, 0) }
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp)
                    .navigationBarsPadding()
                    .padding(bottom = 28.dp)
                    .testTag("club_collaborators_drawer")
            ) {
                // Top Row: Rounded Code Pellet (code only, no #) + Copy Button beside it
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = AlaktraSurface,
                        border = BorderStroke(1.dp, AlaktraBorder),
                        modifier = Modifier
                            .heightIn(min = 48.dp)
                            .testTag("club_invite_code_pellet")
                    ) {
                        Box(
                            contentAlignment = Alignment.Center,
                            modifier = Modifier.padding(horizontal = 18.dp, vertical = 10.dp)
                        ) {
                            Text(
                                text = details.code,
                                fontSize = 18.sp,
                                fontWeight = FontWeight.ExtraBold,
                                letterSpacing = 1.6.sp,
                                color = AlaktraMint,
                                maxLines = 1
                            )
                        }
                    }

                    Surface(
                        onClick = {
                            val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                            clipboard.setPrimaryClip(ClipData.newPlainText("Club Invite Code", details.code))
                            Toast.makeText(context, "Invite code ${details.code} copied!", Toast.LENGTH_SHORT).show()
                        },
                        shape = RoundedCornerShape(12.dp),
                        color = AlaktraMint,
                        contentColor = Color(0xFF041C12),
                        modifier = Modifier
                            .size(48.dp)
                            .testTag("club_copy_code_button")
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(
                                imageVector = Icons.Default.ContentCopy,
                                contentDescription = "Copy invite code",
                                modifier = Modifier.size(20.dp)
                            )
                        }
                    }
                }

                Spacer(modifier = Modifier.height(20.dp))

                Text(
                    text = "COLLABORATORS",
                    style = MaterialTheme.typography.titleSmall.copy(
                        fontWeight = FontWeight.ExtraBold,
                        fontSize = 13.sp,
                        letterSpacing = 1.2.sp
                    ),
                    color = Color.White,
                    modifier = Modifier.testTag("club_collaborators_header")
                )

                Spacer(modifier = Modifier.height(10.dp))

                Surface(
                    shape = RoundedCornerShape(16.dp),
                    color = AlaktraSurface,
                    border = BorderStroke(1.dp, AlaktraBorder),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    LazyColumn(
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(max = 260.dp)
                    ) {
                        itemsIndexed(
                            items = sortedMembers,
                            key = { _, member -> member.userId }
                        ) { index, member ->
                            val isMemberAdmin = member.userId == details.ownerUserId || member.isOwner
                            val canRemoveMember = details.isOwner && !isMemberAdmin
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .heightIn(min = 52.dp)
                                    .padding(start = 14.dp, end = if (canRemoveMember) 4.dp else 14.dp, top = 6.dp, bottom = 6.dp)
                                    .testTag("club_collaborator_row_${member.userId}")
                            ) {
                                Box(
                                    contentAlignment = Alignment.Center,
                                    modifier = Modifier
                                        .size(36.dp)
                                        .clip(CircleShape)
                                        .background(
                                            if (isMemberAdmin) AlaktraMint.copy(alpha = 0.22f)
                                            else Color.White.copy(alpha = 0.08f)
                                        )
                                        .border(
                                            width = 1.dp,
                                            color = if (isMemberAdmin) AlaktraMint.copy(alpha = 0.55f) else AlaktraBorder,
                                            shape = CircleShape
                                        )
                                ) {
                                    Text(
                                        text = member.username.take(1).uppercase(Locale.ROOT),
                                        fontWeight = FontWeight.Bold,
                                        color = if (isMemberAdmin) AlaktraMint else Color.White
                                    )
                                }

                                Spacer(modifier = Modifier.width(12.dp))

                                Text(
                                    text = member.username,
                                    fontWeight = FontWeight.SemiBold,
                                    color = Color.White,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.weight(1f)
                                )

                                if (isMemberAdmin) {
                                    Surface(
                                        shape = RoundedCornerShape(6.dp),
                                        color = AlaktraMint.copy(alpha = 0.16f)
                                    ) {
                                        Text(
                                            text = "Admin",
                                            color = AlaktraMint,
                                            fontSize = 11.sp,
                                            fontWeight = FontWeight.Bold,
                                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                                        )
                                    }
                                } else if (canRemoveMember) {
                                    IconButton(
                                        enabled = removingUserId == null,
                                        onClick = {
                                            removingUserId = member.userId
                                            scope.launch {
                                                val res = repository.removeClubMember(details.clubId, member.userId)
                                                removingUserId = null
                                                if (res.isSuccess) {
                                                    playlistDetails = playlistDetails?.let { cur ->
                                                        cur.copy(members = cur.members.filterNot { it.userId == member.userId })
                                                    }
                                                    Toast.makeText(context, "Removed ${member.username}", Toast.LENGTH_SHORT).show()
                                                } else {
                                                    Toast.makeText(context, "Could not remove ${member.username}", Toast.LENGTH_SHORT).show()
                                                }
                                            }
                                        },
                                        modifier = Modifier
                                            .size(48.dp)
                                            .testTag("club_remove_member_${member.userId}")
                                    ) {
                                        Box(
                                            contentAlignment = Alignment.Center,
                                            modifier = Modifier
                                                .size(28.dp)
                                                .clip(CircleShape)
                                                .background(AlaktraCard)
                                                .border(1.dp, AlaktraBorder, CircleShape)
                                        ) {
                                            if (removingUserId == member.userId) {
                                                CircularProgressIndicator(
                                                    color = AlaktraMint,
                                                    strokeWidth = 2.dp,
                                                    modifier = Modifier.size(14.dp)
                                                )
                                            } else {
                                                Icon(
                                                    imageVector = Icons.Default.Close,
                                                    contentDescription = "Remove ${member.username}",
                                                    tint = AlaktraTextSecondary,
                                                    modifier = Modifier.size(15.dp)
                                                )
                                            }
                                        }
                                    }
                                }
                            }
                            if (index < sortedMembers.lastIndex) {
                                HorizontalDivider(
                                    color = AlaktraBorder.copy(alpha = 0.35f),
                                    modifier = Modifier.padding(horizontal = 14.dp)
                                )
                            }
                        }
                    }
                }

                Spacer(modifier = Modifier.height(20.dp))

                if (details.isOwner) {
                    Button(
                        onClick = {
                            showCollaboratorsSheet = false
                            scope.launch {
                                val res = repository.deleteClub(details.clubId)
                                if (res.isSuccess) {
                                    Toast.makeText(context, "Playlist deleted", Toast.LENGTH_SHORT).show()
                                    onBack()
                                } else {
                                    Toast.makeText(context, "Could not delete playlist", Toast.LENGTH_SHORT).show()
                                }
                            }
                        },
                        colors = ButtonDefaults.buttonColors(
                            containerColor = Color(0xFFEF4444),
                            contentColor = Color.White
                        ),
                        shape = RoundedCornerShape(24.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 48.dp)
                            .testTag("club_delete_button")
                    ) {
                        Icon(Icons.Default.DeleteForever, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(8.dp))
                        Text("Delete Collaborative Playlist", fontWeight = FontWeight.Bold)
                    }
                } else {
                    Button(
                        onClick = {
                            showCollaboratorsSheet = false
                            scope.launch {
                                val res = repository.leaveClub(details.clubId)
                                if (res.isSuccess) {
                                    Toast.makeText(context, "Left collaborative playlist", Toast.LENGTH_SHORT).show()
                                    onBack()
                                } else {
                                    Toast.makeText(context, "Could not leave playlist", Toast.LENGTH_SHORT).show()
                                }
                            }
                        },
                        colors = ButtonDefaults.buttonColors(
                            containerColor = Color(0xFFEF4444),
                            contentColor = Color.White
                        ),
                        shape = RoundedCornerShape(24.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 48.dp)
                            .testTag("club_leave_button")
                    ) {
                        Icon(Icons.AutoMirrored.Filled.ExitToApp, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(8.dp))
                        Text("Leave Collaborative Playlist", fontWeight = FontWeight.Bold)
                    }
                }
            }
        }
    }

    // ADD SONGS BOTTOM SHEET
    if (showAddSongSheet && playlistDetails != null) {
        val existingSongIds = remember(playlistDetails) {
            playlistDetails!!.songs.map { it.song.id }.toSet()
        }
        val filteredCatalog = remember(catalogSongs, searchQuery) {
            if (searchQuery.isBlank()) catalogSongs else {
                val q = searchQuery.lowercase(Locale.ROOT)
                catalogSongs.filter {
                    it.title.lowercase(Locale.ROOT).contains(q) ||
                    it.artist.lowercase(Locale.ROOT).contains(q)
                }
            }
        }

        ModalBottomSheet(
            onDismissRequest = { showAddSongSheet = false },
            containerColor = AlaktraSurface,
            contentWindowInsets = { WindowInsets(0, 0, 0, 0) }
        ) {
            Box(modifier = Modifier.fillMaxWidth()) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp)
                    .navigationBarsPadding()
                    .padding(bottom = 64.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text(
                        text = "Add Songs to Club Playlist",
                        fontSize = 18.sp,
                        fontWeight = FontWeight.Bold,
                        color = Color.White
                    )
                    IconButton(onClick = { showAddSongSheet = false }) {
                        Icon(Icons.Default.Close, contentDescription = "Close", tint = AlaktraTextSecondary)
                    }
                }
                Spacer(modifier = Modifier.height(12.dp))
                OutlinedTextField(
                    value = searchQuery,
                    onValueChange = { searchQuery = it },
                    placeholder = { Text("Search songs or artists...") },
                    leadingIcon = { Icon(Icons.Default.Search, contentDescription = null, tint = AlaktraMint) },
                    singleLine = true,
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedTextColor = Color.White,
                        unfocusedTextColor = Color.White,
                        focusedBorderColor = AlaktraMint,
                        unfocusedBorderColor = AlaktraBorder
                    ),
                    modifier = Modifier.fillMaxWidth()
                )
                Spacer(modifier = Modifier.height(16.dp))

                if (isLoadingCatalog) {
                    Box(modifier = Modifier.fillMaxWidth().height(200.dp), contentAlignment = Alignment.Center) {
                        CircularProgressIndicator(color = AlaktraMint)
                    }
                } else if (filteredCatalog.isEmpty()) {
                    Box(modifier = Modifier.fillMaxWidth().height(160.dp), contentAlignment = Alignment.Center) {
                        Text("No songs found", color = AlaktraTextSecondary)
                    }
                } else {
                    LazyColumn(
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(max = 400.dp)
                    ) {
                        items(filteredCatalog) { song ->
                            val alreadyInClub = existingSongIds.contains(song.id)
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(vertical = 6.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                SongCover(
                                    imageUrl = song.coverUrl,
                                    modifier = Modifier.size(46.dp).clip(RoundedCornerShape(8.dp))
                                )
                                Spacer(modifier = Modifier.width(12.dp))
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = song.title,
                                        fontWeight = FontWeight.SemiBold,
                                        color = Color.White,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    Text(
                                        text = song.artist,
                                        fontSize = 12.sp,
                                        color = AlaktraTextSecondary,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                                Spacer(modifier = Modifier.width(8.dp))
                                if (alreadyInClub) {
                                    Text(
                                        text = "Added",
                                        color = AlaktraMint,
                                        fontSize = 12.sp,
                                        fontWeight = FontWeight.Bold,
                                        modifier = Modifier.padding(horizontal = 8.dp)
                                    )
                                } else {
                                    IconButton(
                                        onClick = {
                                            scope.launch {
                                                val res = repository.addSongToClub(playlistDetails!!.clubId, song.id)
                                                if (res.isSuccess) {
                                                    Toast.makeText(context, "Added ${song.title}!", Toast.LENGTH_SHORT).show()
                                                    loadClubDetails(playlistDetails!!.clubId)
                                                }
                                            }
                                        }
                                    ) {
                                        Icon(Icons.Default.AddCircle, contentDescription = "Add", tint = AlaktraMint)
                                    }
                                }
                            }
                        }
                    }
                }
            }
            BottomBlackGradientScrim(
                extraHeight = 56.dp,
                minHeight = 68.dp,
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .zIndex(10f)
            )
            }
        }
    }

    if (showRenameCollabDialog && playlistDetails != null) {
        val details = playlistDetails!!
        RenamePlaylistDialog(
            initialName = details.name,
            title = "Rename Collab",
            onDismiss = { showRenameCollabDialog = false },
            onConfirm = { newName ->
                showRenameCollabDialog = false
                scope.launch {
                    val res = repository.renameClub(details.clubId, newName)
                    res.onSuccess { updatedName ->
                        playlistDetails = playlistDetails?.copy(name = updatedName)
                        Toast.makeText(context, "Renamed to $updatedName", Toast.LENGTH_SHORT).show()
                    }.onFailure { err ->
                        Toast.makeText(context, err.message ?: "Could not rename collab", Toast.LENGTH_SHORT).show()
                    }
                }
            }
        )
    }

    if (showLeaveOrDeleteDialog && playlistDetails != null) {
        val details = playlistDetails!!
        ConfirmPlaylistActionDialog(
            title = if (details.isOwner) "Delete Collab?" else "Leave Collab?",
            message = if (details.isOwner) {
                "Permanently delete \"${details.name}\" for all collaborators?"
            } else {
                "Leave \"${details.name}\"? You can rejoin later with the invite code."
            },
            confirmLabel = if (details.isOwner) "Delete" else "Leave",
            onDismiss = { showLeaveOrDeleteDialog = false },
            onConfirm = {
                showLeaveOrDeleteDialog = false
                scope.launch {
                    val res = if (details.isOwner) {
                        repository.deleteClub(details.clubId)
                    } else {
                        repository.leaveClub(details.clubId)
                    }
                    if (res.isSuccess) {
                        Toast.makeText(
                            context,
                            if (details.isOwner) "Playlist deleted" else "Left collaborative playlist",
                            Toast.LENGTH_SHORT
                        ).show()
                        onBack()
                    } else {
                        Toast.makeText(
                            context,
                            if (details.isOwner) "Could not delete playlist" else "Could not leave playlist",
                            Toast.LENGTH_SHORT
                        ).show()
                    }
                }
            }
        )
    }
}
