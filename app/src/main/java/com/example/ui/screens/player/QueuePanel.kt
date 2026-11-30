package com.example.ui.screens.player

import android.widget.Toast
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode as AnimRepeatMode
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.ChevronRight
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.DragHandle
import androidx.compose.material.icons.filled.GraphicEq
import androidx.compose.material.icons.filled.QueueMusic
import androidx.compose.material.icons.filled.Repeat
import androidx.compose.material.icons.filled.RepeatOne
import androidx.compose.material.icons.filled.Shuffle
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.audio.AudioController
import com.example.audio.PlaybackState
import com.example.audio.RepeatMode
import com.example.model.Song
import com.example.ui.components.SongCover
import com.example.ui.theme.AlaktraBorder
import com.example.ui.theme.AlaktraCard
import com.example.ui.theme.AlaktraCardElevated
import com.example.ui.theme.AlaktraCoral
import com.example.ui.theme.AlaktraMint
import com.example.ui.theme.AlaktraSurface
import com.example.ui.theme.AlaktraTextPrimary
import com.example.ui.theme.AlaktraTextSecondary
import kotlinx.coroutines.launch
import java.util.Locale

private val CardCornerRadius = 18.dp

/**
 * Redesigned Queue Drawer matching user's pill-header + rounded section-cards wireframe,
 * styled in Alaktra's dark mint palette with unified scrolling and swipe/drag actions.
 */
@Composable
fun QueuePanel(
    playbackState: PlaybackState,
    audioController: AudioController,
    modifier: Modifier = Modifier,
    onClose: (() -> Unit)? = null,
    onNavigateToSource: (() -> Unit)? = null
) {
    val context = LocalContext.current

    LaunchedEffect(playbackState.repeat, playbackState.shuffle, playbackState.contextIndex) {
        if (playbackState.repeat == RepeatMode.CONTEXT) {
            audioController.ensureBuffer()
        }
    }

    val upcomingContextTracks = remember(
        playbackState.contextOrder,
        playbackState.contextIndex,
        playbackState.repeat,
        playbackState.shuffle
    ) {
        val start = playbackState.contextIndex + 1
        if (start in 0 until playbackState.contextOrder.size) {
            val end = minOf(start + 30, playbackState.contextOrder.size)
            playbackState.contextOrder.subList(start, end)
        } else {
            emptyList()
        }
    }

    val contextName = playbackState.context?.name ?: playbackState.playbackSource
    val navBarBottom = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(AlaktraSurface)
    ) {
        // ==========================================
        // FIXED HEADER: [Repeat Circle] [ QUEUE ] [Shuffle Circle]
        // ==========================================
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            // Left Circular Repeat Button (48.dp touch target wrapping 40.dp circle)
            val isRepeatActive = playbackState.repeat != RepeatMode.OFF
            val repeatBg by animateColorAsState(
                targetValue = if (isRepeatActive) AlaktraMint.copy(alpha = 0.18f) else AlaktraCard,
                animationSpec = tween(150),
                label = "repeat_bg"
            )
            val repeatBorder by animateColorAsState(
                targetValue = if (isRepeatActive) AlaktraMint else AlaktraBorder,
                animationSpec = tween(150),
                label = "repeat_border"
            )
            val repeatIcon = if (playbackState.repeat == RepeatMode.TRACK) {
                Icons.Default.RepeatOne
            } else {
                Icons.Default.Repeat
            }

            Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier
                    .size(48.dp)
                    .clip(CircleShape)
                    .clickable {
                        val nextMode = audioController.cycleRepeatMode()
                        val msg = when (nextMode) {
                            RepeatMode.OFF -> "Repeat off"
                            RepeatMode.CONTEXT -> "Repeating context"
                            RepeatMode.TRACK -> "Repeating track"
                        }
                        Toast.makeText(context, msg, Toast.LENGTH_SHORT).show()
                    }
                    .testTag("queue_repeat_button")
            ) {
                Box(
                    contentAlignment = Alignment.Center,
                    modifier = Modifier
                        .size(40.dp)
                        .clip(CircleShape)
                        .background(repeatBg)
                        .border(if (isRepeatActive) 1.5.dp else 1.dp, repeatBorder, CircleShape)
                ) {
                    Icon(
                        imageVector = repeatIcon,
                        contentDescription = "Repeat Mode",
                        tint = if (isRepeatActive) AlaktraMint else AlaktraTextPrimary,
                        modifier = Modifier.size(20.dp)
                    )
                }
            }

            // Center QUEUE Pill
            Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier
                    .weight(1f)
                    .height(40.dp)
                    .clip(RoundedCornerShape(50))
                    .background(AlaktraCard)
                    .border(1.dp, AlaktraBorder, RoundedCornerShape(50))
                    .testTag("queue_header_pill")
            ) {
                Text(
                    text = "QUEUE",
                    color = AlaktraTextPrimary,
                    fontSize = 16.sp,
                    fontWeight = FontWeight.ExtraBold,
                    letterSpacing = 1.2.sp,
                    maxLines = 1
                )
            }

            // Right Circular Shuffle Button (48.dp touch target wrapping 40.dp circle)
            val shuffleBg by animateColorAsState(
                targetValue = if (playbackState.shuffle) AlaktraMint.copy(alpha = 0.18f) else AlaktraCard,
                animationSpec = tween(150),
                label = "shuffle_bg"
            )
            val shuffleBorder by animateColorAsState(
                targetValue = if (playbackState.shuffle) AlaktraMint else AlaktraBorder,
                animationSpec = tween(150),
                label = "shuffle_border"
            )

            Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier
                    .size(48.dp)
                    .clip(CircleShape)
                    .clickable {
                        audioController.toggleShuffle()
                        val msg = if (!playbackState.shuffle) "Shuffle enabled" else "Shuffle disabled"
                        Toast.makeText(context, msg, Toast.LENGTH_SHORT).show()
                    }
                    .testTag("queue_shuffle_button")
            ) {
                Box(
                    contentAlignment = Alignment.Center,
                    modifier = Modifier
                        .size(40.dp)
                        .clip(CircleShape)
                        .background(shuffleBg)
                        .border(if (playbackState.shuffle) 1.5.dp else 1.dp, shuffleBorder, CircleShape)
                ) {
                    Icon(
                        imageVector = Icons.Default.Shuffle,
                        contentDescription = "Shuffle Queue",
                        tint = if (playbackState.shuffle) AlaktraMint else AlaktraTextPrimary,
                        modifier = Modifier.size(20.dp)
                    )
                }
            }
        }

        // ==========================================
        // UNIFIED SCROLLABLE SECTIONS
        // ==========================================
        LazyColumn(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
                .padding(horizontal = 16.dp),
            contentPadding = PaddingValues(top = 4.dp, bottom = navBarBottom + 88.dp),
            verticalArrangement = Arrangement.spacedBy(0.dp)
        ) {
            // 1. NOW PLAYING SECTION
            item(key = "header_now_playing") {
                Text(
                    text = "Now Playing",
                    color = AlaktraTextPrimary,
                    fontSize = 15.sp,
                    fontWeight = FontWeight.SemiBold,
                    modifier = Modifier.padding(top = 6.dp, bottom = 8.dp, start = 2.dp)
                )
            }

            item(key = "card_now_playing") {
                val currentSong = playbackState.currentSong
                if (currentSong != null) {
                    NowPlayingCard(
                        song = currentSong,
                        isPlaying = playbackState.isPlaying
                    )
                } else {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(CardCornerRadius))
                            .background(AlaktraCard)
                            .border(1.dp, AlaktraBorder, RoundedCornerShape(CardCornerRadius))
                            .padding(horizontal = 16.dp, vertical = 16.dp)
                    ) {
                        Text(
                            text = "No track currently playing",
                            color = AlaktraTextSecondary,
                            fontSize = 13.5.sp
                        )
                    }
                }
            }

            // 2. NEXT IN QUEUE SECTION (Hidden when empty)
            if (playbackState.userQueue.isNotEmpty()) {
                item(key = "header_next_in_queue") {
                    Spacer(modifier = Modifier.height(16.dp))
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(bottom = 8.dp, start = 2.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "NEXT IN QUEUE",
                            color = AlaktraTextPrimary,
                            fontSize = 13.sp,
                            fontWeight = FontWeight.Bold,
                            letterSpacing = 0.7.sp
                        )

                        Box(
                            contentAlignment = Alignment.Center,
                            modifier = Modifier
                                .clip(RoundedCornerShape(50))
                                .background(AlaktraCard)
                                .border(1.dp, AlaktraBorder, RoundedCornerShape(50))
                                .clickable {
                                    audioController.clearUserQueue()
                                    Toast.makeText(context, "User queue cleared", Toast.LENGTH_SHORT).show()
                                }
                                .padding(horizontal = 12.dp, vertical = 5.dp)
                                .testTag("queue_clear_button")
                        ) {
                            Text(
                                text = "Clear",
                                color = AlaktraTextSecondary,
                                fontSize = 12.sp,
                                fontWeight = FontWeight.SemiBold
                            )
                        }
                    }
                }

                itemsIndexed(
                    items = playbackState.userQueue,
                    key = { idx, s -> "user_q_${s.id}_$idx" },
                    contentType = { _, _ -> "queue_track" }
                ) { index, song ->
                    val isFirst = index == 0
                    val isLast = index == playbackState.userQueue.lastIndex
                    GroupedQueueTrackRow(
                        song = song,
                        isFirst = isFirst,
                        isLast = isLast,
                        isUserQueue = true,
                        onPlayNow = { audioController.playUserQueueItem(index) },
                        onRemove = {
                            audioController.removeFromUserQueue(index)
                            Toast.makeText(context, "Removed from queue", Toast.LENGTH_SHORT).show()
                        },
                        onPromote = {
                            audioController.promoteToUserQueue(song)
                            Toast.makeText(context, "Added to queue", Toast.LENGTH_SHORT).show()
                        },
                        onReorder = { from, to ->
                            audioController.reorderUserQueue(from, to)
                        },
                        totalUserQueueCount = playbackState.userQueue.size,
                        currentIndexInUserQueue = index
                    )
                }
            }

            // 3. NEXT FROM {SOURCE} SECTION
            item(key = "header_next_from") {
                Spacer(modifier = Modifier.height(16.dp))
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(bottom = 8.dp, start = 2.dp)
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier
                            .weight(1f, fill = false)
                            .clickable(enabled = onNavigateToSource != null) {
                                onNavigateToSource?.invoke()
                            }
                    ) {
                        Text(
                            text = "NEXT FROM ${contextName.uppercase(Locale.getDefault())}",
                            color = if (onNavigateToSource != null) AlaktraMint else AlaktraTextPrimary,
                            fontSize = 13.sp,
                            fontWeight = FontWeight.Bold,
                            letterSpacing = 0.7.sp,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        if (onNavigateToSource != null) {
                            Spacer(modifier = Modifier.width(4.dp))
                            Icon(
                                imageVector = Icons.Default.ChevronRight,
                                contentDescription = "Go to source",
                                tint = AlaktraMint,
                                modifier = Modifier.size(16.dp)
                            )
                        }
                    }

                    if (playbackState.repeat == RepeatMode.CONTEXT) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(4.dp),
                            modifier = Modifier
                                .padding(start = 8.dp)
                                .clip(RoundedCornerShape(50))
                                .background(AlaktraMint.copy(alpha = 0.14f))
                                .border(1.dp, AlaktraMint.copy(alpha = 0.4f), RoundedCornerShape(50))
                                .padding(horizontal = 8.dp, vertical = 3.dp)
                        ) {
                            Icon(
                                imageVector = if (playbackState.shuffle) Icons.Default.Shuffle else Icons.Default.Repeat,
                                contentDescription = null,
                                tint = AlaktraMint,
                                modifier = Modifier.size(12.dp)
                            )
                            Text(
                                text = if (playbackState.shuffle) "Infinite" else "Looping",
                                fontSize = 10.5.sp,
                                color = AlaktraMint,
                                fontWeight = FontWeight.Bold
                            )
                        }
                    }
                }
            }

            if (upcomingContextTracks.isEmpty()) {
                item(key = "card_next_from_empty") {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(CardCornerRadius))
                            .background(AlaktraCard)
                            .border(1.dp, AlaktraBorder, RoundedCornerShape(CardCornerRadius))
                            .padding(horizontal = 16.dp, vertical = 18.dp)
                    ) {
                        Text(
                            text = if (playbackState.repeat == RepeatMode.TRACK) {
                                "Currently looping this track"
                            } else {
                                "End of queue reached"
                            },
                            color = AlaktraTextSecondary,
                            fontSize = 13.5.sp
                        )
                    }
                }
            } else {
                itemsIndexed(
                    items = upcomingContextTracks,
                    key = { idx, s -> "ctx_q_${s.id}_${playbackState.contextIndex + 1 + idx}" },
                    contentType = { _, _ -> "queue_track" }
                ) { relIndex, song ->
                    val actualContextIndex = playbackState.contextIndex + 1 + relIndex
                    val isFirst = relIndex == 0
                    val isLast = relIndex == upcomingContextTracks.lastIndex
                    GroupedQueueTrackRow(
                        song = song,
                        isFirst = isFirst,
                        isLast = isLast,
                        isUserQueue = false,
                        onPlayNow = { audioController.playContextQueueItem(actualContextIndex) },
                        onRemove = {
                            audioController.removeFromQueue(actualContextIndex)
                            Toast.makeText(context, "Removed from queue", Toast.LENGTH_SHORT).show()
                        },
                        onPromote = {
                            audioController.promoteToUserQueue(song)
                            Toast.makeText(context, "Added to queue", Toast.LENGTH_SHORT).show()
                        }
                    )
                }
            }

            // 4. AUTOPLAY (Conditional dimmed card)
            if (playbackState.autoplayTracks.isNotEmpty()) {
                item(key = "header_autoplay") {
                    Spacer(modifier = Modifier.height(16.dp))
                    Text(
                        text = "AUTOPLAY",
                        color = AlaktraTextSecondary,
                        fontSize = 13.sp,
                        fontWeight = FontWeight.Bold,
                        letterSpacing = 0.7.sp,
                        modifier = Modifier.padding(bottom = 8.dp, start = 2.dp)
                    )
                }

                itemsIndexed(
                    items = playbackState.autoplayTracks,
                    key = { idx, s -> "autoplay_${s.id}_$idx" },
                    contentType = { _, _ -> "autoplay_track" }
                ) { idx, song ->
                    val isFirst = idx == 0
                    val isLast = idx == playbackState.autoplayTracks.lastIndex
                    GroupedAutoplayRow(
                        song = song,
                        isFirst = isFirst,
                        isLast = isLast
                    )
                }
            }
        }
    }
}

@Composable
private fun NowPlayingCard(
    song: Song,
    isPlaying: Boolean
) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(CardCornerRadius))
            .background(AlaktraCardElevated)
            .border(1.dp, AlaktraMint.copy(alpha = 0.45f), RoundedCornerShape(CardCornerRadius))
            .padding(horizontal = 12.dp, vertical = 10.dp)
            .testTag("queue_now_playing_card")
    ) {
        SongCover(
            imageUrl = song.coverUrl,
            size = 46.dp,
            cornerRadius = 10.dp
        )

        Spacer(modifier = Modifier.width(12.dp))

        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = song.title,
                style = MaterialTheme.typography.bodyMedium.copy(
                    fontWeight = FontWeight.Bold,
                    fontSize = 15.sp
                ),
                color = AlaktraMint,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Spacer(modifier = Modifier.height(2.dp))
            Text(
                text = song.artist,
                style = MaterialTheme.typography.bodySmall.copy(fontSize = 13.sp),
                color = AlaktraTextSecondary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }

        Spacer(modifier = Modifier.width(8.dp))

        if (isPlaying) {
            AnimatedEqualizerBars(tint = AlaktraMint)
        } else {
            Icon(
                imageVector = Icons.Default.GraphicEq,
                contentDescription = "Paused",
                tint = AlaktraMint.copy(alpha = 0.65f),
                modifier = Modifier.size(22.dp)
            )
        }
    }
}

@Composable
private fun AnimatedEqualizerBars(tint: Color = AlaktraMint) {
    val infiniteTransition = rememberInfiniteTransition(label = "equalizer")

    val bar1Height by infiniteTransition.animateFloat(
        initialValue = 6f,
        targetValue = 20f,
        animationSpec = infiniteRepeatable(
            animation = tween(400, easing = LinearEasing),
            repeatMode = AnimRepeatMode.Reverse
        ),
        label = "b1"
    )
    val bar2Height by infiniteTransition.animateFloat(
        initialValue = 18f,
        targetValue = 6f,
        animationSpec = infiniteRepeatable(
            animation = tween(350, easing = LinearEasing),
            repeatMode = AnimRepeatMode.Reverse
        ),
        label = "b2"
    )
    val bar3Height by infiniteTransition.animateFloat(
        initialValue = 8f,
        targetValue = 22f,
        animationSpec = infiniteRepeatable(
            animation = tween(450, easing = LinearEasing),
            repeatMode = AnimRepeatMode.Reverse
        ),
        label = "b3"
    )

    Row(
        verticalAlignment = Alignment.Bottom,
        horizontalArrangement = Arrangement.spacedBy(2.5.dp),
        modifier = Modifier
            .height(24.dp)
            .padding(horizontal = 4.dp)
    ) {
        listOf(bar1Height, bar2Height, bar3Height).forEach { h ->
            Box(
                modifier = Modifier
                    .width(3.dp)
                    .height(h.dp)
                    .clip(RoundedCornerShape(1.5.dp))
                    .background(tint)
            )
        }
    }
}

private fun groupedSegmentShape(isFirst: Boolean, isLast: Boolean, radius: Dp = CardCornerRadius): Shape {
    return RoundedCornerShape(
        topStart = if (isFirst) radius else 0.dp,
        topEnd = if (isFirst) radius else 0.dp,
        bottomStart = if (isLast) radius else 0.dp,
        bottomEnd = if (isLast) radius else 0.dp
    )
}

/**
 * Draws the continuous outer 1.dp AlaktraBorder around a virtualized group of LazyColumn items
 * so multiple rows visually live inside one seamless rounded rectangle card.
 */
private fun Modifier.groupedCardBorder(
    isFirst: Boolean,
    isLast: Boolean,
    borderColor: Color = AlaktraBorder,
    radius: Dp = CardCornerRadius
): Modifier = this.drawBehind {
    val strokePx = 1.dp.toPx()
    val halfStroke = strokePx / 2f
    val r = radius.toPx()
    val d = r * 2f
    val w = size.width
    val h = size.height

    val path = Path().apply {
        when {
            isFirst && isLast -> {
                addRoundRect(
                    androidx.compose.ui.geometry.RoundRect(
                        left = halfStroke,
                        top = halfStroke,
                        right = w - halfStroke,
                        bottom = h - halfStroke,
                        cornerRadius = androidx.compose.ui.geometry.CornerRadius(r, r)
                    )
                )
            }
            isFirst -> {
                moveTo(halfStroke, h)
                lineTo(halfStroke, halfStroke + r)
                arcTo(
                    rect = Rect(halfStroke, halfStroke, halfStroke + d, halfStroke + d),
                    startAngleDegrees = 180f,
                    sweepAngleDegrees = 90f,
                    forceMoveTo = false
                )
                lineTo(w - halfStroke - r, halfStroke)
                arcTo(
                    rect = Rect(w - halfStroke - d, halfStroke, w - halfStroke, halfStroke + d),
                    startAngleDegrees = 270f,
                    sweepAngleDegrees = 90f,
                    forceMoveTo = false
                )
                lineTo(w - halfStroke, h)
            }
            isLast -> {
                moveTo(halfStroke, 0f)
                lineTo(halfStroke, h - halfStroke - r)
                arcTo(
                    rect = Rect(halfStroke, h - halfStroke - d, halfStroke + d, h - halfStroke),
                    startAngleDegrees = 180f,
                    sweepAngleDegrees = -90f,
                    forceMoveTo = false
                )
                lineTo(w - halfStroke - r, h - halfStroke)
                arcTo(
                    rect = Rect(w - halfStroke - d, h - halfStroke - d, w - halfStroke, h - halfStroke),
                    startAngleDegrees = 90f,
                    sweepAngleDegrees = -90f,
                    forceMoveTo = false
                )
                lineTo(w - halfStroke, 0f)
            }
            else -> {
                moveTo(halfStroke, 0f)
                lineTo(halfStroke, h)
                moveTo(w - halfStroke, 0f)
                lineTo(w - halfStroke, h)
            }
        }
    }
    drawPath(path = path, color = borderColor, style = Stroke(width = strokePx))
}

@Composable
private fun GroupedQueueTrackRow(
    song: Song,
    isFirst: Boolean,
    isLast: Boolean,
    isUserQueue: Boolean,
    onPlayNow: () -> Unit,
    onRemove: (() -> Unit)?,
    onPromote: (() -> Unit)?,
    onReorder: ((from: Int, to: Int) -> Unit)? = null,
    totalUserQueueCount: Int = 0,
    currentIndexInUserQueue: Int = 0
) {
    val coroutineScope = rememberCoroutineScope()
    val density = LocalDensity.current
    val swipeOffset = remember { Animatable(0f) }
    val swipeThresholdPx = with(density) { 60.dp.toPx() }
    val maxSwipePx = with(density) { 112.dp.toPx() }
    var dragOffsetY by remember { mutableFloatStateOf(0f) }

    val segmentShape = remember(isFirst, isLast) { groupedSegmentShape(isFirst, isLast) }

    Box(
        modifier = Modifier
            .fillMaxWidth()
            .clip(segmentShape)
            .background(AlaktraCard)
    ) {
        // BACKGROUND SWIPE REVEALS
        val currentOffset = swipeOffset.value
        if (currentOffset < -8f) {
            Box(
                modifier = Modifier
                    .matchParentSize()
                    .background(AlaktraMint.copy(alpha = 0.90f))
                    .padding(end = 16.dp),
                contentAlignment = Alignment.CenterEnd
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Text(
                        text = "Add to queue",
                        style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
                        color = Color(0xFF051B11)
                    )
                    Icon(
                        imageVector = Icons.Default.QueueMusic,
                        contentDescription = "Add to queue",
                        tint = Color(0xFF051B11),
                        modifier = Modifier.size(20.dp)
                    )
                }
            }
        } else if (currentOffset > 8f) {
            Box(
                modifier = Modifier
                    .matchParentSize()
                    .background(AlaktraCoral.copy(alpha = 0.92f))
                    .padding(start = 16.dp),
                contentAlignment = Alignment.CenterStart
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Icon(
                        imageVector = Icons.Default.DeleteOutline,
                        contentDescription = "Remove from queue",
                        tint = Color.White,
                        modifier = Modifier.size(20.dp)
                    )
                    Text(
                        text = "Remove",
                        style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
                        color = Color.White
                    )
                }
            }
        }

        // FOREGROUND TRACK ROW
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .graphicsLayer { translationX = swipeOffset.value }
                .background(AlaktraCard)
                .pointerInput(song.id) {
                    detectHorizontalDragGestures(
                        onHorizontalDrag = { change, dragAmount ->
                            change.consume()
                            coroutineScope.launch {
                                val next = (swipeOffset.value + dragAmount).coerceIn(-maxSwipePx, maxSwipePx)
                                swipeOffset.snapTo(next)
                            }
                        },
                        onDragEnd = {
                            coroutineScope.launch {
                                val finalOffset = swipeOffset.value
                                if (finalOffset <= -swipeThresholdPx) {
                                    onPromote?.invoke()
                                } else if (finalOffset >= swipeThresholdPx) {
                                    onRemove?.invoke()
                                }
                                swipeOffset.animateTo(0f, spring(stiffness = Spring.StiffnessMediumLow))
                            }
                        },
                        onDragCancel = {
                            coroutineScope.launch {
                                swipeOffset.animateTo(0f, spring(stiffness = Spring.StiffnessMediumLow))
                            }
                        }
                    )
                }
                .clickable { onPlayNow() }
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 60.dp)
                    .padding(horizontal = 12.dp, vertical = 8.dp)
            ) {
                SongCover(
                    imageUrl = song.coverUrl,
                    size = 44.dp,
                    cornerRadius = 8.dp
                )

                Spacer(modifier = Modifier.width(12.dp))

                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = song.title,
                        style = MaterialTheme.typography.bodyMedium.copy(
                            fontWeight = FontWeight.Medium,
                            fontSize = 14.5.sp
                        ),
                        color = AlaktraTextPrimary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Spacer(modifier = Modifier.height(2.dp))
                    Text(
                        text = song.artist,
                        style = MaterialTheme.typography.bodySmall.copy(fontSize = 12.5.sp),
                        color = AlaktraTextSecondary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }

                if (isUserQueue && onReorder != null) {
                    Box(
                        contentAlignment = Alignment.Center,
                        modifier = Modifier
                            .size(48.dp)
                            .pointerInput(currentIndexInUserQueue) {
                                detectDragGestures(
                                    onDragStart = { dragOffsetY = 0f },
                                    onDrag = { change, dragAmount ->
                                        change.consume()
                                        dragOffsetY += dragAmount.y
                                    },
                                    onDragEnd = {
                                        val rowHeight = 60.dp.toPx()
                                        val steps = (dragOffsetY / rowHeight).toInt()
                                        if (steps != 0) {
                                            val target = (currentIndexInUserQueue + steps)
                                                .coerceIn(0, totalUserQueueCount - 1)
                                            onReorder(currentIndexInUserQueue, target)
                                        }
                                        dragOffsetY = 0f
                                    },
                                    onDragCancel = { dragOffsetY = 0f }
                                )
                            }
                    ) {
                        Icon(
                            imageVector = Icons.Default.DragHandle,
                            contentDescription = "Reorder track",
                            tint = AlaktraTextSecondary.copy(alpha = 0.7f),
                            modifier = Modifier.size(20.dp)
                        )
                    }
                }
            }

            if (!isLast) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 14.dp)
                        .height(1.dp)
                        .background(AlaktraBorder.copy(alpha = 0.6f))
                )
            }
        }

        // Outer segmented border overlay so the card perimeter stays sharp over swipe reveals
        Box(
            modifier = Modifier
                .matchParentSize()
                .groupedCardBorder(isFirst = isFirst, isLast = isLast)
        )
    }
}

@Composable
private fun GroupedAutoplayRow(
    song: Song,
    isFirst: Boolean,
    isLast: Boolean
) {
    val segmentShape = remember(isFirst, isLast) { groupedSegmentShape(isFirst, isLast) }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(segmentShape)
            .background(AlaktraCard)
            .groupedCardBorder(isFirst = isFirst, isLast = isLast)
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier
                .fillMaxWidth()
                .graphicsLayer(alpha = 0.55f)
                .padding(horizontal = 12.dp, vertical = 8.dp)
        ) {
            SongCover(
                imageUrl = song.coverUrl,
                size = 44.dp,
                cornerRadius = 8.dp
            )

            Spacer(modifier = Modifier.width(12.dp))

            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = song.title,
                    style = MaterialTheme.typography.bodyMedium.copy(
                        fontWeight = FontWeight.Medium,
                        fontSize = 14.5.sp
                    ),
                    color = AlaktraTextPrimary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Spacer(modifier = Modifier.height(2.dp))
                Text(
                    text = song.artist,
                    style = MaterialTheme.typography.bodySmall.copy(fontSize = 12.5.sp),
                    color = AlaktraTextSecondary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }

            Icon(
                imageVector = Icons.Default.AutoAwesome,
                contentDescription = "Autoplay recommendation",
                tint = AlaktraTextSecondary,
                modifier = Modifier.size(18.dp)
            )
        }

        if (!isLast) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 14.dp)
                    .height(1.dp)
                    .background(AlaktraBorder.copy(alpha = 0.6f))
            )
        }
    }
}
