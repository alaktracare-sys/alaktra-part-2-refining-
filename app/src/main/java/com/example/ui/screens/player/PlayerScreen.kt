package com.example.ui.screens.player

import android.content.Intent
import android.widget.Toast
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.ui.input.pointer.changedToUp
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.testTag
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.blur
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.DpOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.min
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import coil.compose.AsyncImage
import coil.request.ImageRequest
import com.example.audio.AudioController
import com.example.audio.PlaybackState
import com.example.audio.RepeatMode
import com.example.model.Song
import com.example.model.SongArtistCredit
import com.example.ui.components.BottomBlackGradientScrim
import com.example.ui.components.SongCover
import com.example.ui.theme.*
import java.util.Locale

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun PlayerScreen(
    audioController: AudioController,
    playbackState: PlaybackState,
    isDownloaded: Boolean = false,
    allowDownload: Boolean = true,
    downloadProgress: Float? = null,
    onNavigateToEqualizer: () -> Unit = {},
    onToggleDownload: () -> Unit = {},
    onAddToPlaylist: () -> Unit = {},
    onOpenArtist: (Song) -> Unit = {},
    onSelectArtistCredit: (Int, String) -> Unit = { _, _ -> },
    resolveArtistAvatar: (Int, String) -> String = { _, _ -> "" },
    onClose: () -> Unit,
    onLikeToggle: () -> Unit
) {
    val song = playbackState.currentSong ?: run {
        onClose()
        return
    }

    val effectiveDurationMs = if (playbackState.durationMs > 0L) {
        playbackState.durationMs
    } else if (song.duration > 0.0) {
        (song.duration * 1000).toLong()
    } else {
        0L
    }

    val context = LocalContext.current
    var showQueueSheet by remember { mutableStateOf(false) }
    var showMenu by remember { mutableStateOf(false) }
    var showSleepTimerDialog by remember { mutableStateOf(false) }
    var showCreditsDialog by remember { mutableStateOf(false) }
    val sleepTimerSeconds by audioController.sleepTimerRemainingSeconds.collectAsState()
    val isSleepTimerActive by audioController.isSleepTimerActive.collectAsState()
    val isSleepTimerPaused by audioController.isSleepTimerPaused.collectAsState()
    val stopAtEndOfTrack by audioController.stopAtEndOfTrack.collectAsState()

    // Dynamic atmospheric gradient extracted from song picture (matching screenshot):
    // Pure pitch black at top (behind header and upper artwork),
    // blooming into the rich song-dependent dominant color across the middle (track info, seekbar, controls),
    // then smoothly deepening into a dark shade at the bottom.
    LaunchedEffect(playbackState.currentSong?.id) {
        audioController.ensureCurrentSongPalette()
    }

    val hasDominant = playbackState.dominantColor != Color.Unspecified &&
        playbackState.dominantColor != Color.Transparent
    val dominant = if (hasDominant) {
        playbackState.dominantColor
    } else {
        Color(0xFF161822)
    }
    val shapePalette = remember(playbackState.dominantColor) {
        buildShapePalette(playbackState.dominantColor)
    }
    val backgroundBrush = remember(dominant) {
        val midTone = Color(
            red = (dominant.red * 0.92f).coerceIn(0f, 1f),
            green = (dominant.green * 0.92f).coerceIn(0f, 1f),
            blue = (dominant.blue * 0.92f).coerceIn(0f, 1f),
            alpha = 1f
        )
        val bottomTone = Color(
            red = (dominant.red * 0.30f).coerceIn(0f, 1f),
            green = (dominant.green * 0.30f).coerceIn(0f, 1f),
            blue = (dominant.blue * 0.30f).coerceIn(0f, 1f),
            alpha = 1f
        )
        Brush.verticalGradient(
            0.0f to Color.Black.copy(alpha = 0.68f),
            0.32f to Color.Black.copy(alpha = 0.55f),
            0.50f to midTone.copy(alpha = 0.58f),
            0.68f to midTone.copy(alpha = 0.72f),
            0.88f to bottomTone.copy(alpha = 0.76f),
            1.0f to Color.Black.copy(alpha = 0.86f)
        )
    }

    BoxWithConstraints(
        modifier = Modifier
            .fillMaxSize()
            .background(Color.Black)
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
                onClick = {} // Absorb all taps to guarantee zero ghost clicks to background views
            )
    ) {
        val screenWidth = maxWidth
        val screenHeight = maxHeight
        val isLandscape = screenWidth > screenHeight

        // Fully variable fluid scales based on actual phone height and width:
        // Reference baseline: 390dp x 800dp. We normalize scale factors between small phones (e.g. 560dp) and tall devices.
        val heightScale = (screenHeight.value / 800f).coerceIn(0.72f, 1.25f)
        val widthScale = (screenWidth.value / 390f).coerceIn(0.75f, 1.25f)

        // Dynamic, variable artwork size directly calculated from screen dimensions:
        // In portrait, the artwork is the prominent hero element that fills the width between margins,
        // scaled dynamically to fit all controls on shorter and taller screens alike.
        // In landscape, height is the constraining dimension.
        val horizontalPadding = (20.dp * widthScale).coerceIn(16.dp, 28.dp)

        val portraitArtMaxWidth = (screenWidth - (horizontalPadding * 2) - 8.dp).coerceAtLeast(140.dp)
        val portraitArtMaxHeight = (screenHeight - 296.dp).coerceAtLeast(140.dp)
        val portraitArtworkSize = min(portraitArtMaxWidth, portraitArtMaxHeight).coerceIn(160.dp, 400.dp)

        val landscapeArtMaxHeight = (screenHeight - 32.dp).coerceAtLeast(160.dp)
        val landscapeArtMaxWidth = (screenWidth * 0.46f).coerceAtLeast(160.dp)
        val landscapeArtworkSize = min(landscapeArtMaxWidth, landscapeArtMaxHeight).coerceIn(160.dp, 390.dp)

        val artworkSize = if (isLandscape) landscapeArtworkSize else portraitArtworkSize

        // Proportional control sizing - enlarged playback controls below artwork
        val playButtonSize = if (isLandscape) 68.dp else (76.dp * heightScale).coerceIn(64.dp, 88.dp)
        val playIconSize = if (isLandscape) 36.dp else (44.dp * heightScale).coerceIn(36.dp, 52.dp)
        val skipButtonSize = if (isLandscape) 48.dp else (56.dp * heightScale).coerceIn(46.dp, 64.dp)
        val skipIconSize = if (isLandscape) 34.dp else (42.dp * heightScale).coerceIn(34.dp, 48.dp)
        val sideControlSize = if (isLandscape) 44.dp else (48.dp * heightScale).coerceIn(40.dp, 56.dp)
        val sideIconSize = if (isLandscape) 24.dp else (28.dp * heightScale).coerceIn(24.dp, 34.dp)
        val topActionSize = (38.dp * heightScale).coerceIn(32.dp, 42.dp)
        val topDownArrowSize = (30.dp * heightScale).coerceIn(24.dp, 34.dp)
        val topMoreIconSize = (23.dp * heightScale).coerceIn(18.dp, 26.dp)

        // Variable paddings and vertical spacing
        val topBarVerticalPadding = (6.dp * heightScale).coerceIn(2.dp, 10.dp)
        val pelletVerticalPadding = (6.dp * heightScale).coerceIn(4.dp, 8.dp)
        val pelletOuterVerticalPadding = (3.dp * heightScale).coerceIn(1.dp, 5.dp)
        val artworkVerticalPadding = (4.dp * heightScale).coerceIn(2.dp, 8.dp)
        val controlsVerticalPadding = (4.dp * heightScale).coerceIn(2.dp, 8.dp)
        val bottomRowVerticalPadding = (4.dp * heightScale).coerceIn(2.dp, 8.dp)
        val titleSectionBottomSpacing = (8.dp * heightScale).coerceIn(4.dp, 14.dp)
        val sliderBottomSpacing = (6.dp * heightScale).coerceIn(3.dp, 10.dp)
        val bottomExtraSpacing = (6.dp * heightScale).coerceIn(4.dp, 12.dp)

        // Variable typography scaled to device size
        val titleFontSize = (24.sp * heightScale.coerceIn(0.85f, 1.15f))
        val artistFontSize = (17.sp * heightScale.coerceIn(0.85f, 1.15f))
        val topSubheaderFontSize = (11.sp * heightScale.coerceIn(0.85f, 1.15f))
        val topHeaderFontSize = (13.sp * heightScale.coerceIn(0.85f, 1.15f))
        val pelletHeaderFontSize = (11.sp * heightScale.coerceIn(0.85f, 1.15f))
        val pelletSubFontSize = (10.sp * heightScale.coerceIn(0.85f, 1.15f))
        val likeBadgeSize = (40.dp * heightScale).coerceIn(34.dp, 46.dp)
        val likeIconContainerSize = (28.dp * heightScale).coerceIn(24.dp, 32.dp)
        val likeIconSize = (16.dp * heightScale).coerceIn(14.dp, 19.dp)

        // 1. Random shapes layer at the back (above base black)
        RandomShapesBackground(
            seedKey = "${song.id}_${song.title}",
            palette = shapePalette,
            isLandscape = isLandscape,
            minCount = 24,
            maxCount = 44,
            minSizeFraction = 0.09f,
            maxSizeFraction = 0.25f,
            minAlpha = 0.52f,
            maxAlpha = 0.88f,
            modifier = Modifier.fillMaxSize()
        )

        // 2. Existing dynamic song color gradient layered above the random shapes
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(backgroundBrush)
                .testTag("player_gradient_overlay")
        )

        // 3. Bottom black gradient fade across every screen orientation
        BottomBlackGradientScrim(
            extraHeight = 64.dp,
            minHeight = 76.dp,
            modifier = Modifier.align(Alignment.BottomCenter)
        )

        Box(
            contentAlignment = Alignment.Center,
            modifier = Modifier.fillMaxSize()
        ) {
            if (isLandscape) {
                // Landscape: Full-screen two-pane centered layout with floating corner controls
                Box(
                    modifier = Modifier.fillMaxSize()
                ) {
                    // Main 2-Pane Content: Both Left & Right Panes are vertically centered on the device screen
                    Row(
                        modifier = Modifier
                            .fillMaxSize()
                            .align(Alignment.Center)
                            .padding(horizontal = 20.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(28.dp)
                    ) {
                        // Left Pane: Artwork (strictly 1:1 square centered within actual available pane bounds)
                        BoxWithConstraints(
                            modifier = Modifier
                                .weight(1f)
                                .fillMaxHeight()
                                .padding(vertical = 16.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            val landscapeSquareSize = min(maxWidth, maxHeight).coerceIn(120.dp, 390.dp)
                            Box(
                                contentAlignment = Alignment.Center,
                                modifier = Modifier
                                    .size(landscapeSquareSize)
                                    .aspectRatio(1f)
                                    .shadow(16.dp, RoundedCornerShape(24.dp))
                                    .clip(RoundedCornerShape(24.dp))
                                    .border(0.5.dp, Color.White.copy(alpha = 0.12f), RoundedCornerShape(24.dp))
                                    .background(AlaktraCard)
                            ) {
                                SongCover(
                                    imageUrl = song.coverUrl,
                                    size = landscapeSquareSize,
                                    cornerRadius = 24.dp,
                                    modifier = Modifier
                                        .size(landscapeSquareSize)
                                        .aspectRatio(1f),
                                    onArtworkLoaded = { drawable ->
                                        audioController.onCurrentSongArtworkLoaded(song.id, song.coverUrl, drawable)
                                    }
                                )
                            }
                        }

                        // Right Pane: Info, Seeker, Controls, Actions (strictly centered vertically, equal distance from top and bottom)
                        Column(
                            modifier = Modifier
                                .weight(1.3f)
                                .fillMaxHeight()
                                .padding(horizontal = 4.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.Center
                        ) {
                            // Title, Artist, and Like Checkmark/Heart
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 4.dp)
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = song.title,
                                        style = MaterialTheme.typography.titleLarge.copy(
                                            fontWeight = FontWeight.Bold,
                                            fontSize = titleFontSize
                                        ),
                                        color = Color.White,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    Spacer(modifier = Modifier.height(3.dp))
                                    Text(
                                        text = song.artist,
                                        style = MaterialTheme.typography.bodyMedium.copy(
                                            fontSize = artistFontSize,
                                            fontWeight = FontWeight.Normal
                                        ),
                                        color = Color.White.copy(alpha = 0.78f),
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                        modifier = Modifier
                                            .clip(RoundedCornerShape(6.dp))
                                            .clickable { onOpenArtist(song) }
                                            .padding(vertical = 1.dp)
                                            .testTag("player_artist_name_landscape")
                                    )
                                }

                                IconButton(
                                    onClick = onLikeToggle,
                                    modifier = Modifier.size(likeBadgeSize)
                                ) {
                                    Box(
                                        contentAlignment = Alignment.Center,
                                        modifier = Modifier
                                            .size(likeIconContainerSize)
                                            .clip(CircleShape)
                                            .background(if (song.isLiked) Color(0xFF1DB954) else Color.White.copy(alpha = 0.12f))
                                    ) {
                                        Icon(
                                            imageVector = if (song.isLiked) Icons.Default.Check else Icons.Default.FavoriteBorder,
                                            contentDescription = if (song.isLiked) "Liked" else "Like",
                                            tint = if (song.isLiked) Color.Black else Color.White,
                                            modifier = Modifier.size(likeIconSize)
                                        )
                                    }
                                }
                            }

                            // Gap between song name & seek slider
                            Spacer(modifier = Modifier.height(18.dp))

                            LiveDurationBar(
                                audioController = audioController,
                                fallbackPositionMs = playbackState.currentPositionMs,
                                durationMs = effectiveDurationMs,
                                modifier = Modifier.padding(horizontal = 4.dp)
                            )

                            // Gap between seek slider & playback controls
                            Spacer(modifier = Modifier.height(22.dp))

                            // Controls (Shuffle, Previous, Play/Pause, Next, Repeat)
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 4.dp)
                            ) {
                                IconButton(
                                    onClick = { audioController.toggleShuffle() },
                                    modifier = Modifier.size(sideControlSize)
                                ) {
                                    Column(
                                        horizontalAlignment = Alignment.CenterHorizontally,
                                        verticalArrangement = Arrangement.Center
                                    ) {
                                        Icon(
                                            imageVector = Icons.Default.Shuffle,
                                            contentDescription = "Shuffle",
                                            tint = if (playbackState.shuffle) Color(0xFF1DB954) else Color.White.copy(alpha = 0.7f),
                                            modifier = Modifier.size(sideIconSize)
                                        )
                                        if (playbackState.shuffle) {
                                            Box(
                                                modifier = Modifier
                                                    .padding(top = 2.dp)
                                                    .size(4.dp)
                                                    .clip(CircleShape)
                                                    .background(Color(0xFF1DB954))
                                            )
                                        }
                                    }
                                }

                                IconButton(
                                    onClick = { audioController.previous() },
                                    modifier = Modifier.size(skipButtonSize)
                                ) {
                                    Icon(
                                        imageVector = Icons.Default.SkipPrevious,
                                        contentDescription = "Previous Track",
                                        tint = Color.White,
                                        modifier = Modifier.size(skipIconSize)
                                    )
                                }

                                Box(
                                    contentAlignment = Alignment.Center,
                                    modifier = Modifier
                                        .size(playButtonSize)
                                        .clip(CircleShape)
                                        .background(Color.White)
                                        .clickable { audioController.togglePlayPause() }
                                ) {
                                    Icon(
                                        imageVector = if (playbackState.isPlaying) Icons.Default.Pause else Icons.Default.PlayArrow,
                                        contentDescription = if (playbackState.isPlaying) "Pause" else "Play",
                                        tint = Color.Black,
                                        modifier = Modifier.size(playIconSize)
                                    )
                                }

                                IconButton(
                                    onClick = { audioController.next() },
                                    modifier = Modifier.size(skipButtonSize)
                                ) {
                                    Icon(
                                        imageVector = Icons.Default.SkipNext,
                                        contentDescription = "Next Track",
                                        tint = Color.White,
                                        modifier = Modifier.size(skipIconSize)
                                    )
                                }

                                IconButton(
                                    onClick = { audioController.cycleRepeatMode() },
                                    modifier = Modifier.size(sideControlSize)
                                ) {
                                    val isRepeatActive = playbackState.repeat != RepeatMode.OFF
                                    val loopIcon = if (playbackState.repeat == RepeatMode.TRACK) {
                                        Icons.Default.RepeatOne
                                    } else {
                                        Icons.Default.Repeat
                                    }
                                    Column(
                                        horizontalAlignment = Alignment.CenterHorizontally,
                                        verticalArrangement = Arrangement.Center
                                    ) {
                                        Icon(
                                            imageVector = loopIcon,
                                            contentDescription = "Repeat Mode",
                                            tint = if (isRepeatActive) Color(0xFF1DB954) else Color.White.copy(alpha = 0.7f),
                                            modifier = Modifier.size(sideIconSize)
                                        )
                                        if (isRepeatActive) {
                                            Box(
                                                modifier = Modifier
                                                    .padding(top = 2.dp)
                                                    .size(4.dp)
                                                    .clip(CircleShape)
                                                    .background(Color(0xFF1DB954))
                                            )
                                        }
                                    }
                                }
                            }

                            // Gap between playback controls & bottom actions (credits, timer, queue)
                            Spacer(modifier = Modifier.height(20.dp))

                            // Bottom Actions
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 4.dp)
                            ) {
                                IconButton(
                                    onClick = { showSleepTimerDialog = true },
                                    modifier = Modifier.size(sideControlSize)
                                ) {
                                    Box(contentAlignment = Alignment.Center) {
                                        Icon(
                                            imageVector = Icons.Default.Timer,
                                            contentDescription = "Sleep Timer",
                                            tint = when {
                                                isSleepTimerActive -> AlaktraMint
                                                isSleepTimerPaused -> AlaktraMint.copy(alpha = 0.65f)
                                                else -> Color.White.copy(alpha = 0.85f)
                                            },
                                            modifier = Modifier.size(sideIconSize)
                                        )
                                        if (isSleepTimerActive || isSleepTimerPaused) {
                                            Box(
                                                modifier = Modifier
                                                    .size(5.dp)
                                                    .align(Alignment.TopEnd)
                                                    .clip(CircleShape)
                                                    .background(if (isSleepTimerActive) AlaktraMint else AlaktraCyan)
                                            )
                                        }
                                    }
                                }

                                Box(
                                    contentAlignment = Alignment.Center,
                                    modifier = Modifier
                                        .clip(CircleShape)
                                        .background(Color.White.copy(alpha = 0.12f))
                                        .border(0.5.dp, Color.White.copy(alpha = 0.20f), CircleShape)
                                        .clickable { showCreditsDialog = true }
                                        .padding(horizontal = 14.dp, vertical = 6.dp)
                                ) {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.Center
                                    ) {
                                        Icon(
                                            imageVector = Icons.Default.Person,
                                            contentDescription = "Credits",
                                            tint = Color.White.copy(alpha = 0.85f),
                                            modifier = Modifier.size(sideIconSize * 0.60f)
                                        )
                                        Spacer(modifier = Modifier.width(6.dp))
                                        Text(
                                            text = "Credits",
                                            style = MaterialTheme.typography.labelMedium.copy(
                                                fontSize = 12.sp,
                                                fontWeight = FontWeight.SemiBold
                                            ),
                                            color = Color.White.copy(alpha = 0.95f),
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }
                                }

                                IconButton(
                                    onClick = { showQueueSheet = true },
                                    modifier = Modifier.size(sideControlSize)
                                ) {
                                    Icon(
                                        imageVector = Icons.Default.QueueMusic,
                                        contentDescription = "View Queue",
                                        tint = Color.White.copy(alpha = 0.85f),
                                        modifier = Modifier.size(sideIconSize)
                                    )
                                }
                            }
                        }
                    }

                    // Floating Overlay Top Bar: Down-arrow top-left & 3-dot top-right (Zero layout height impact)
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .align(Alignment.TopCenter)
                            .padding(horizontal = 5.dp, vertical = 5.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        IconButton(
                            onClick = onClose,
                            modifier = Modifier.size(topActionSize)
                        ) {
                            Icon(
                                imageVector = Icons.Default.KeyboardArrowDown,
                                contentDescription = "Minimize Player",
                                tint = Color.White,
                                modifier = Modifier.size(topDownArrowSize)
                            )
                        }

                        Box {
                            Box(
                                contentAlignment = Alignment.Center,
                                modifier = Modifier
                                    .size(48.dp)
                                    .clip(CircleShape)
                                    .clickable { showMenu = true }
                                    .testTag("player_more_button")
                            ) {
                                Box(
                                    contentAlignment = Alignment.Center,
                                    modifier = Modifier
                                        .size(topActionSize.coerceAtLeast(38.dp))
                                        .clip(CircleShape)
                                        .background(AlaktraCard.copy(alpha = 0.78f))
                                        .border(1.dp, Color.White.copy(alpha = 0.18f), CircleShape)
                                ) {
                                    Icon(
                                        imageVector = Icons.Default.MoreVert,
                                        contentDescription = "More Options",
                                        tint = Color.White,
                                        modifier = Modifier.size(topMoreIconSize)
                                    )
                                }
                            }

                            PlayerOptionsMenu(
                                expanded = showMenu,
                                onDismissRequest = { showMenu = false },
                                allowDownload = allowDownload,
                                isDownloaded = isDownloaded,
                                downloadProgress = downloadProgress,
                                onToggleDownload = onToggleDownload,
                                onAddToPlaylist = onAddToPlaylist,
                                song = song,
                                onNavigateToEqualizer = onNavigateToEqualizer
                            )
                        }
                    }
                }
            } else {
                // Portrait Layout
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    modifier = Modifier
                        .fillMaxSize()
                        .widthIn(max = 600.dp)
                        .statusBarsPadding()
                        .navigationBarsPadding()
                        .padding(horizontal = horizontalPadding)
                ) {
                    // Top Bar (Portrait)
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(top = topBarVerticalPadding + 6.dp, bottom = topBarVerticalPadding)
                    ) {
                        IconButton(
                            onClick = onClose,
                            modifier = Modifier.size(topActionSize)
                        ) {
                            Icon(
                                imageVector = Icons.Default.KeyboardArrowDown,
                                contentDescription = "Minimize Player",
                                tint = Color.White,
                                modifier = Modifier.size(topDownArrowSize)
                            )
                        }

                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            Text(
                                text = if (!allowDownload) "Playing from Fuse Blend" else "Playing from Playlist",
                                style = MaterialTheme.typography.labelSmall.copy(
                                    fontSize = topSubheaderFontSize,
                                    fontWeight = FontWeight.Medium
                                ),
                                color = if (!allowDownload) AlaktraCyan else Color.White.copy(alpha = 0.7f)
                            )
                            Text(
                                text = playbackState.playbackSource.ifBlank { if (song.isLiked) "Liked Songs" else "Alaktra Stream" },
                                style = MaterialTheme.typography.bodyMedium.copy(
                                    fontWeight = FontWeight.Bold,
                                    fontSize = topHeaderFontSize
                                ),
                                color = Color.White,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }

                        // Circular 3-dot menu button at top right
                        Box {
                            Box(
                                contentAlignment = Alignment.Center,
                                modifier = Modifier
                                    .size(48.dp)
                                    .clip(CircleShape)
                                    .clickable { showMenu = true }
                                    .testTag("player_more_button")
                            ) {
                                Box(
                                    contentAlignment = Alignment.Center,
                                    modifier = Modifier
                                        .size(topActionSize.coerceAtLeast(38.dp))
                                        .clip(CircleShape)
                                        .background(AlaktraCard.copy(alpha = 0.78f))
                                        .border(1.dp, Color.White.copy(alpha = 0.18f), CircleShape)
                                ) {
                                    Icon(
                                        imageVector = Icons.Default.MoreVert,
                                        contentDescription = "More Options",
                                        tint = Color.White,
                                        modifier = Modifier.size(topMoreIconSize)
                                    )
                                }
                            }

                            PlayerOptionsMenu(
                                expanded = showMenu,
                                onDismissRequest = { showMenu = false },
                                allowDownload = allowDownload,
                                isDownloaded = isDownloaded,
                                downloadProgress = downloadProgress,
                                onToggleDownload = onToggleDownload,
                                onAddToPlaylist = onAddToPlaylist,
                                song = song,
                                onNavigateToEqualizer = onNavigateToEqualizer
                            )
                        }
                    }
                Spacer(modifier = Modifier.weight(1f))

                // Artwork with definite auto-adjusted 1:1 proportion
                Box(
                    contentAlignment = Alignment.Center,
                    modifier = Modifier
                        .padding(vertical = artworkVerticalPadding)
                        .size(artworkSize)
                        .aspectRatio(1f)
                ) {
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .shadow(16.dp, RoundedCornerShape(10.dp))
                            .clip(RoundedCornerShape(10.dp))
                            .border(0.5.dp, Color.White.copy(alpha = 0.12f), RoundedCornerShape(10.dp))
                            .background(AlaktraCard)
                    ) {
                        SongCover(
                            imageUrl = song.coverUrl,
                            size = artworkSize,
                            cornerRadius = 10.dp,
                            modifier = Modifier.fillMaxSize(),
                            onArtworkLoaded = { drawable ->
                                audioController.onCurrentSongArtworkLoaded(song.id, song.coverUrl, drawable)
                            }
                        )
                    }
                }

                Spacer(modifier = Modifier.weight(1.2f))

                // Title, Artist, and Green Like Checkmark
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 8.dp)
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = song.title,
                            style = MaterialTheme.typography.titleLarge.copy(
                                fontWeight = FontWeight.Bold,
                                fontSize = titleFontSize
                            ),
                            color = Color.White,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Spacer(modifier = Modifier.height(3.dp))
                        Text(
                            text = song.artist,
                            style = MaterialTheme.typography.bodyMedium.copy(
                                fontSize = artistFontSize,
                                fontWeight = FontWeight.Normal
                            ),
                            color = Color.White.copy(alpha = 0.78f),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier
                                .clip(RoundedCornerShape(6.dp))
                                .clickable { onOpenArtist(song) }
                                .padding(vertical = 2.dp)
                                .testTag("player_artist_name")
                        )
                    }

                    // Compact circular like badge (smaller checkmark button)
                    IconButton(
                        onClick = onLikeToggle,
                        modifier = Modifier.size(likeBadgeSize)
                    ) {
                        Box(
                            contentAlignment = Alignment.Center,
                            modifier = Modifier
                                .size(likeIconContainerSize)
                                .clip(CircleShape)
                                .background(if (song.isLiked) Color(0xFF1DB954) else Color.White.copy(alpha = 0.15f))
                        ) {
                            Icon(
                                imageVector = if (song.isLiked) Icons.Default.Check else Icons.Default.FavoriteBorder,
                                contentDescription = if (song.isLiked) "Liked" else "Like",
                                tint = if (song.isLiked) Color.Black else Color.White,
                                modifier = Modifier.size(likeIconSize)
                            )
                        }
                    }
                }

                Spacer(modifier = Modifier.height(titleSectionBottomSpacing))

                // Custom Duration Bar (matching uploaded screenshot)
                LiveDurationBar(
                    audioController = audioController,
                    fallbackPositionMs = playbackState.currentPositionMs,
                    durationMs = effectiveDurationMs,
                    modifier = Modifier.padding(horizontal = 8.dp)
                )

                Spacer(modifier = Modifier.height(sliderBottomSpacing))

                // Playback Controls Row: Shuffle, Prev, Play/Pause, Next, Loop
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 8.dp, vertical = controlsVerticalPadding)
                ) {
                    // Shuffle
                    IconButton(
                        onClick = { audioController.toggleShuffle() },
                        modifier = Modifier.size(sideControlSize)
                    ) {
                        Column(
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.Center
                        ) {
                            Icon(
                                imageVector = Icons.Default.Shuffle,
                                contentDescription = "Shuffle",
                                tint = if (playbackState.shuffle) Color(0xFF1DB954) else Color.White.copy(alpha = 0.7f),
                                modifier = Modifier.size(sideIconSize)
                            )
                            if (playbackState.shuffle) {
                                Box(
                                    modifier = Modifier
                                        .padding(top = 2.dp)
                                        .size(4.dp)
                                        .clip(CircleShape)
                                        .background(Color(0xFF1DB954))
                                )
                            }
                        }
                    }

                    // Previous
                    IconButton(
                        onClick = { audioController.previous() },
                        modifier = Modifier.size(skipButtonSize)
                    ) {
                        Icon(
                            imageVector = Icons.Default.SkipPrevious,
                            contentDescription = "Previous Track",
                            tint = Color.White,
                            modifier = Modifier.size(skipIconSize)
                        )
                    }

                    // Play / Pause: Solid White Circle with Solid Black Icon (matching screenshot)
                    Box(
                        contentAlignment = Alignment.Center,
                        modifier = Modifier
                            .size(playButtonSize)
                            .clip(CircleShape)
                            .background(Color.White)
                            .clickable { audioController.togglePlayPause() }
                    ) {
                        Icon(
                            imageVector = if (playbackState.isPlaying) Icons.Default.Pause else Icons.Default.PlayArrow,
                            contentDescription = if (playbackState.isPlaying) "Pause" else "Play",
                            tint = Color.Black,
                            modifier = Modifier.size(playIconSize)
                        )
                    }

                    // Next
                    IconButton(
                        onClick = { audioController.next() },
                        modifier = Modifier.size(skipButtonSize)
                    ) {
                        Icon(
                            imageVector = Icons.Default.SkipNext,
                            contentDescription = "Next Track",
                            tint = Color.White,
                            modifier = Modifier.size(skipIconSize)
                        )
                    }

                    // Loop / Repeat button
                    IconButton(
                        onClick = { audioController.cycleRepeatMode() },
                        modifier = Modifier.size(sideControlSize)
                    ) {
                        val isRepeatActive = playbackState.repeat != RepeatMode.OFF
                        val loopIcon = if (playbackState.repeat == RepeatMode.TRACK) {
                            Icons.Default.RepeatOne
                        } else {
                            Icons.Default.Repeat
                        }
                        Column(
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.Center
                        ) {
                            Icon(
                                imageVector = loopIcon,
                                contentDescription = "Repeat Mode",
                                tint = if (isRepeatActive) Color(0xFF1DB954) else Color.White.copy(alpha = 0.7f),
                                modifier = Modifier.size(sideIconSize)
                            )
                            if (isRepeatActive) {
                                Box(
                                    modifier = Modifier
                                        .padding(top = 2.dp)
                                        .size(4.dp)
                                        .clip(CircleShape)
                                        .background(Color(0xFF1DB954))
                                )
                            }
                        }
                    }
                }

                Spacer(modifier = Modifier.weight(1f))

                // Bottom row: Sleep Timer in left corner, Credits pellet in center, Queue in right corner
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 4.dp, vertical = bottomRowVerticalPadding)
                ) {
                    // Sleep Timer button in left corner (replaces Share)
                    IconButton(
                        onClick = { showSleepTimerDialog = true },
                        modifier = Modifier.size(sideControlSize)
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(
                                imageVector = Icons.Default.Timer,
                                contentDescription = "Sleep Timer",
                                tint = when {
                                    isSleepTimerActive -> AlaktraMint
                                    isSleepTimerPaused -> AlaktraMint.copy(alpha = 0.65f)
                                    else -> Color.White.copy(alpha = 0.85f)
                                },
                                modifier = Modifier.size(sideIconSize)
                            )
                            if (isSleepTimerActive || isSleepTimerPaused) {
                                Box(
                                    modifier = Modifier
                                        .size(5.dp)
                                        .align(Alignment.TopEnd)
                                        .clip(CircleShape)
                                        .background(if (isSleepTimerActive) AlaktraMint else AlaktraCyan)
                                )
                            }
                        }
                    }

                    // Credits pellet shifted to the center of the bottom row, level with sleep timer and queue
                    Box(
                        contentAlignment = Alignment.Center,
                        modifier = Modifier
                            .clip(CircleShape)
                            .background(Color.White.copy(alpha = 0.12f))
                            .border(0.5.dp, Color.White.copy(alpha = 0.20f), CircleShape)
                            .clickable { showCreditsDialog = true }
                            .padding(horizontal = 14.dp, vertical = (pelletVerticalPadding + 2.dp))
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.Center
                        ) {
                            Icon(
                                imageVector = Icons.Default.Person,
                                contentDescription = "Credits",
                                tint = Color.White.copy(alpha = 0.85f),
                                modifier = Modifier.size(sideIconSize * 0.60f)
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(
                                text = "Credits",
                                style = MaterialTheme.typography.labelMedium.copy(
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.SemiBold
                                ),
                                color = Color.White.copy(alpha = 0.95f),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }

                    // Queue button in right bottom corner
                    IconButton(
                        onClick = { showQueueSheet = true },
                        modifier = Modifier.size(sideControlSize)
                    ) {
                        Icon(
                            imageVector = Icons.Default.QueueMusic,
                            contentDescription = "View Queue",
                            tint = Color.White.copy(alpha = 0.85f),
                            modifier = Modifier.size(sideIconSize)
                        )
                    }
                }

                Spacer(modifier = Modifier.height(bottomExtraSpacing))
            }
        }
    }

        // Redesigned Sleep Timer Dialog
        if (showSleepTimerDialog) {
            val trackRemainingSec = ((effectiveDurationMs - playbackState.currentPositionMs).coerceAtLeast(0L) / 1000L).toInt()
            SleepTimerDialog(
                audioController = audioController,
                isSleepTimerActive = isSleepTimerActive,
                isSleepTimerPaused = isSleepTimerPaused,
                sleepTimerSeconds = sleepTimerSeconds,
                stopAtEndOfTrack = stopAtEndOfTrack,
                currentTrackRemainingSec = trackRemainingSec,
                onDismiss = { showSleepTimerDialog = false }
            )
        }

        // Song Credits Dialog
        if (showCreditsDialog) {
            val creditEntries = remember(song) {
                if (song.artists.isNotEmpty()) {
                    song.artists.sortedWith(
                        compareBy<SongArtistCredit> { if (it.role.equals("primary", ignoreCase = true)) 0 else 1 }
                            .thenBy { it.position }
                    )
                } else {
                    val splitNames = song.artist
                        .split(Regex("\\s*(?:,|\\bfeat\\.?\\b|\\bft\\.?)\\s*", RegexOption.IGNORE_CASE))
                        .map { it.trim() }
                        .filter { it.isNotBlank() }
                        .ifEmpty { listOf(song.primaryArtistName) }
                    splitNames.mapIndexed { idx, artistName ->
                        SongArtistCredit(
                            id = if (idx == 0) (song.primaryArtistId ?: 0) else 0,
                            name = artistName,
                            role = if (idx == 0) "primary" else "featured",
                            position = idx
                        )
                    }
                }
            }
            val artistRows = remember(creditEntries) { creditEntries.chunked(2) }

            Dialog(
                onDismissRequest = { showCreditsDialog = false },
                properties = DialogProperties(usePlatformDefaultWidth = false)
            ) {
                Surface(
                    shape = RoundedCornerShape(24.dp),
                    color = AlaktraCard,
                    border = BorderStroke(1.dp, AlaktraBorder),
                    tonalElevation = 8.dp,
                    modifier = Modifier
                        .fillMaxWidth(0.90f)
                        .widthIn(max = 420.dp)
                        .testTag("credits_dialog")
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 18.dp, vertical = 18.dp)
                    ) {
                        // 1 & 2. Top-left circular back button + center-aligned CREDITS pellet
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Surface(
                                onClick = { showCreditsDialog = false },
                                shape = CircleShape,
                                color = AlaktraSurface,
                                border = BorderStroke(1.dp, AlaktraBorder),
                                modifier = Modifier
                                    .size(48.dp)
                                    .testTag("credits_back_button")
                            ) {
                                Box(
                                    contentAlignment = Alignment.Center,
                                    modifier = Modifier.fillMaxSize()
                                ) {
                                    Icon(
                                        imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                                        contentDescription = "Back",
                                        tint = AlaktraTextPrimary,
                                        modifier = Modifier.size(20.dp)
                                    )
                                }
                            }

                            Surface(
                                shape = RoundedCornerShape(50),
                                color = AlaktraSurface,
                                border = BorderStroke(1.dp, AlaktraBorder),
                                modifier = Modifier
                                    .weight(1f)
                                    .height(48.dp)
                            ) {
                                Box(
                                    contentAlignment = Alignment.Center,
                                    modifier = Modifier
                                        .fillMaxSize()
                                        .padding(horizontal = 16.dp)
                                ) {
                                    Text(
                                        text = "CREDITS",
                                        color = AlaktraTextPrimary,
                                        fontSize = 15.sp,
                                        fontWeight = FontWeight.ExtraBold,
                                        letterSpacing = 1.4.sp,
                                        maxLines = 1
                                    )
                                }
                            }
                        }

                        Spacer(modifier = Modifier.height(18.dp))

                        // 3. Bold all-caps TITLE label
                        Text(
                            text = "TITLE",
                            style = MaterialTheme.typography.labelMedium.copy(
                                fontWeight = FontWeight.ExtraBold,
                                letterSpacing = 1.sp
                            ),
                            color = AlaktraTextSecondary
                        )

                        Spacer(modifier = Modifier.height(4.dp))

                        // 4. Real song title
                        Text(
                            text = song.title,
                            style = MaterialTheme.typography.titleMedium.copy(
                                fontWeight = FontWeight.Bold,
                                fontSize = 16.sp
                            ),
                            color = AlaktraTextPrimary,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis
                        )

                        Spacer(modifier = Modifier.height(16.dp))

                        // 5. Bold all-caps ARTISTS label
                        Text(
                            text = "ARTISTS",
                            style = MaterialTheme.typography.labelMedium.copy(
                                fontWeight = FontWeight.ExtraBold,
                                letterSpacing = 1.sp
                            ),
                            color = AlaktraTextSecondary
                        )

                        Spacer(modifier = Modifier.height(10.dp))

                        // 6. Pressable artist profile pellets (2 in 1 row)
                        Column(
                            verticalArrangement = Arrangement.spacedBy(10.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(max = 260.dp)
                                .verticalScroll(rememberScrollState())
                        ) {
                            artistRows.forEachIndexed { rowIdx, rowCredits ->
                                Row(
                                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    rowCredits.forEachIndexed { colIdx, credit ->
                                        val idx = rowIdx * 2 + colIdx
                                        val isPrimary = credit.role.equals("primary", ignoreCase = true)
                                        val avatarUrl = credit.avatarUrl.ifBlank {
                                            resolveArtistAvatar(credit.id, credit.name)
                                        }
                                        Surface(
                                            onClick = {
                                                showCreditsDialog = false
                                                onSelectArtistCredit(credit.id, credit.name)
                                            },
                                            shape = RoundedCornerShape(50),
                                            color = AlaktraSurface,
                                            border = BorderStroke(
                                                width = 1.dp,
                                                color = if (isPrimary) AlaktraMint.copy(alpha = 0.45f) else AlaktraBorder
                                            ),
                                            modifier = Modifier
                                                .weight(1f)
                                                .heightIn(min = 48.dp)
                                                .testTag("credits_artist_pellet_${credit.id}_$idx")
                                        ) {
                                            Row(
                                                verticalAlignment = Alignment.CenterVertically,
                                                modifier = Modifier
                                                    .fillMaxWidth()
                                                    .padding(start = 7.dp, end = 10.dp, top = 7.dp, bottom = 7.dp)
                                            ) {
                                                Box(
                                                    contentAlignment = Alignment.Center,
                                                    modifier = Modifier
                                                        .size(34.dp)
                                                        .clip(CircleShape)
                                                        .background(
                                                            Brush.linearGradient(
                                                                if (isPrimary) {
                                                                    listOf(AlaktraMint.copy(alpha = 0.35f), AlaktraCyan.copy(alpha = 0.25f))
                                                                } else {
                                                                    listOf(AlaktraViolet.copy(alpha = 0.35f), AlaktraCyan.copy(alpha = 0.2f))
                                                                }
                                                            )
                                                        )
                                                ) {
                                                    if (avatarUrl.isNotBlank()) {
                                                        AsyncImage(
                                                            model = remember(avatarUrl) {
                                                                ImageRequest.Builder(context)
                                                                    .data(avatarUrl)
                                                                    .crossfade(true)
                                                                    .build()
                                                            },
                                                            contentDescription = credit.name,
                                                            contentScale = ContentScale.Crop,
                                                            modifier = Modifier.fillMaxSize()
                                                        )
                                                    } else {
                                                        Text(
                                                            text = credit.name.take(1).uppercase(Locale.getDefault()),
                                                            fontWeight = FontWeight.ExtraBold,
                                                            fontSize = 14.sp,
                                                            color = AlaktraTextPrimary
                                                        )
                                                    }
                                                }
                                                Spacer(modifier = Modifier.width(8.dp))
                                                Text(
                                                    text = credit.name,
                                                    style = MaterialTheme.typography.bodyMedium.copy(
                                                        fontWeight = FontWeight.SemiBold,
                                                        fontSize = 13.5.sp
                                                    ),
                                                    color = AlaktraTextPrimary,
                                                    maxLines = 1,
                                                    overflow = TextOverflow.Ellipsis,
                                                    modifier = Modifier.weight(1f)
                                                )
                                                if (credit.isVerified) {
                                                    Spacer(modifier = Modifier.width(4.dp))
                                                    Icon(
                                                        imageVector = Icons.Default.Verified,
                                                        contentDescription = "Verified",
                                                        tint = AlaktraCyan,
                                                        modifier = Modifier.size(13.dp)
                                                    )
                                                }
                                            }
                                        }
                                    }
                                    if (rowCredits.size == 1) {
                                        Spacer(modifier = Modifier.weight(1f))
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }

        // Layered Queue Modal Bottom Sheet (Spotify & Apple Music style)
        if (showQueueSheet) {
            LayeredQueueBottomSheet(
                playbackState = playbackState,
                audioController = audioController,
                onDismiss = { showQueueSheet = false }
            )
        }
    }
}

@Composable
private fun PlayerOptionsMenu(
    expanded: Boolean,
    onDismissRequest: () -> Unit,
    allowDownload: Boolean,
    isDownloaded: Boolean,
    downloadProgress: Float?,
    onToggleDownload: () -> Unit,
    onAddToPlaylist: () -> Unit,
    song: Song,
    onNavigateToEqualizer: () -> Unit
) {
    val context = LocalContext.current
    DropdownMenu(
        expanded = expanded,
        onDismissRequest = onDismissRequest,
        offset = DpOffset(0.dp, 6.dp),
        shape = RoundedCornerShape(22.dp),
        containerColor = AlaktraCard,
        border = BorderStroke(1.dp, AlaktraBorder),
        shadowElevation = 12.dp,
        modifier = Modifier
            .widthIn(min = 216.dp)
            .testTag("player_options_dropdown")
    ) {
        if (allowDownload) {
            PlayerMenuOptionRow(
                icon = if (isDownloaded) Icons.Default.CheckCircle else Icons.Default.Download,
                label = if (isDownloaded) "Remove download" else "Download",
                iconTint = if (isDownloaded) AlaktraMint else AlaktraTextPrimary,
                isActive = isDownloaded,
                progress = downloadProgress,
                testTag = "player_menu_download",
                onClick = {
                    onDismissRequest()
                    onToggleDownload()
                }
            )
        }

        PlayerMenuOptionRow(
            icon = Icons.Default.PlaylistAdd,
            label = "Add to playlist",
            iconTint = AlaktraTextPrimary,
            testTag = "player_menu_add_playlist",
            onClick = {
                onDismissRequest()
                onAddToPlaylist()
            }
        )

        PlayerMenuOptionRow(
            icon = Icons.Default.GraphicEq,
            label = "Equalizer",
            iconTint = AlaktraMint,
            testTag = "player_menu_equalizer",
            onClick = {
                onDismissRequest()
                onNavigateToEqualizer()
            }
        )

        PlayerMenuOptionRow(
            icon = Icons.Default.Share,
            label = "Share",
            iconTint = AlaktraTextPrimary,
            testTag = "player_menu_share",
            onClick = {
                onDismissRequest()
                val shareIntent = Intent(Intent.ACTION_SEND).apply {
                    type = "text/plain"
                    putExtra(
                        Intent.EXTRA_TEXT,
                        "Listening to ${song.title} by ${song.artist} on Alaktra Stream"
                    )
                }
                context.startActivity(Intent.createChooser(shareIntent, "Share song via"))
            }
        )
    }
}

@Composable
private fun PlayerMenuOptionRow(
    icon: ImageVector,
    label: String,
    iconTint: Color,
    testTag: String,
    isActive: Boolean = false,
    progress: Float? = null,
    onClick: () -> Unit
) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 48.dp)
            .clickable(onClick = onClick)
            .padding(horizontal = 14.dp, vertical = 7.dp)
            .testTag(testTag)
    ) {
        Box(
            contentAlignment = Alignment.Center,
            modifier = Modifier
                .size(34.dp)
                .clip(CircleShape)
                .background(if (isActive) AlaktraMint.copy(alpha = 0.16f) else AlaktraSurface)
                .border(
                    width = 1.dp,
                    color = if (isActive) AlaktraMint.copy(alpha = 0.45f) else AlaktraBorder,
                    shape = CircleShape
                )
        ) {
            if (progress != null) {
                CircularProgressIndicator(
                    progress = { progress },
                    color = AlaktraMint,
                    strokeWidth = 2.dp,
                    modifier = Modifier.size(18.dp)
                )
            } else {
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    tint = iconTint,
                    modifier = Modifier.size(18.dp)
                )
            }
        }
        Spacer(modifier = Modifier.width(12.dp))
        Text(
            text = label,
            style = MaterialTheme.typography.bodyMedium.copy(
                fontWeight = FontWeight.SemiBold,
                fontSize = 14.5.sp
            ),
            color = if (isActive) AlaktraMint else AlaktraTextPrimary,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}

/**
 * Custom duration seek bar exactly matching the uploaded screenshot:
 * - Thin 3.5dp rounded bar
 * - Inactive: translucent white
 * - Active: crisp solid white
 * - Thumb: small white circle dot at current position
 * - Direct tap & scrub gestures
 * - Timestamps directly below in clean 12sp typography
 */
@Composable
private fun LiveDurationBar(
    audioController: AudioController,
    fallbackPositionMs: Long,
    durationMs: Long,
    modifier: Modifier = Modifier
) {
    val livePosMs by audioController.positionMs.collectAsState()
    val positionMs = if (livePosMs > 0L || durationMs > 0L) livePosMs else fallbackPositionMs
    CustomDurationBar(
        positionMs = positionMs,
        durationMs = durationMs,
        onSeek = { targetMs -> audioController.seekTo(targetMs) },
        modifier = modifier
    )
}

@Composable
private fun CustomDurationBar(
    positionMs: Long,
    durationMs: Long,
    onSeek: (Long) -> Unit,
    modifier: Modifier = Modifier
) {
    var isDragging by remember { mutableStateOf(false) }
    var dragFraction by remember { mutableFloatStateOf(0f) }

    // When track/duration changes, cleanly reset dragging state
    LaunchedEffect(durationMs) {
        isDragging = false
    }

    val currentFraction = if (isDragging) {
        dragFraction
    } else {
        if (durationMs > 0) (positionMs.toFloat() / durationMs).coerceIn(0f, 1f) else 0f
    }

    val displayPositionMs = if (isDragging) {
        (dragFraction * durationMs).toLong()
    } else {
        positionMs
    }

    val density = LocalDensity.current

    Column(modifier = modifier.fillMaxWidth()) {
        var barWidthPx by remember { mutableFloatStateOf(1f) }

        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(34.dp)
                .testTag("player_seek_bar")
                .onSizeChanged { barWidthPx = it.width.toFloat().coerceAtLeast(1f) }
                .pointerInput(durationMs) {
                    detectTapGestures { offset ->
                        if (durationMs > 0L && barWidthPx > 0f) {
                            val frac = (offset.x / barWidthPx).coerceIn(0f, 1f)
                            dragFraction = frac
                            onSeek((frac * durationMs).toLong())
                        }
                    }
                }
                .pointerInput(durationMs) {
                    detectHorizontalDragGestures(
                        onDragStart = { offset ->
                            if (durationMs > 0L && barWidthPx > 0f) {
                                isDragging = true
                                dragFraction = (offset.x / barWidthPx).coerceIn(0f, 1f)
                            }
                        },
                        onDragEnd = {
                            if (durationMs > 0L) {
                                onSeek((dragFraction * durationMs).toLong())
                            }
                            isDragging = false
                        },
                        onDragCancel = {
                            isDragging = false
                        },
                        onHorizontalDrag = { change, _ ->
                            change.consume()
                            if (durationMs > 0L && barWidthPx > 0f) {
                                dragFraction = (change.position.x / barWidthPx).coerceIn(0f, 1f)
                            }
                        }
                    )
                },
            contentAlignment = Alignment.CenterStart
        ) {
            val totalWidthPx = barWidthPx
            val activeWidthPx = totalWidthPx * currentFraction

            // Inactive track line (centered vertically)
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(3.5.dp)
                    .clip(RoundedCornerShape(2.dp))
                    .background(Color.White.copy(alpha = 0.25f))
            )

            // Active track line (centered vertically)
            Box(
                modifier = Modifier
                    .fillMaxWidth(currentFraction)
                    .height(3.5.dp)
                    .clip(RoundedCornerShape(2.dp))
                    .background(Color.White)
            )

            // Small white thumb circle dot
            val thumbRadiusDp = 5.dp
            val thumbRadiusPx = with(density) { thumbRadiusDp.toPx() }
            val thumbOffsetDp = with(density) {
                ((activeWidthPx - thumbRadiusPx).coerceIn(0f, (totalWidthPx - thumbRadiusPx * 2f).coerceAtLeast(0f))).toDp()
            }

            Box(
                modifier = Modifier
                    .offset(x = thumbOffsetDp)
                    .size(11.dp)
                    .clip(CircleShape)
                    .background(Color.White)
            )
        }

        Spacer(modifier = Modifier.height(2.dp))

        // Timestamps below
        Row(
            horizontalArrangement = Arrangement.SpaceBetween,
            modifier = Modifier.fillMaxWidth()
        ) {
            Text(
                text = formatTime(displayPositionMs),
                style = MaterialTheme.typography.bodySmall.copy(
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Normal
                ),
                color = Color.White.copy(alpha = 0.7f)
            )
            Text(
                text = formatTime(durationMs),
                style = MaterialTheme.typography.bodySmall.copy(
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Normal
                ),
                color = Color.White.copy(alpha = 0.7f)
            )
        }
    }
}

private fun formatTime(millis: Long): String {
    val totalSeconds = (millis / 1000).coerceAtLeast(0)
    val minutes = totalSeconds / 60
    val seconds = totalSeconds % 60
    return String.format(Locale.US, "%d:%02d", minutes, seconds)
}
