package com.example.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowDownward
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.PlaylistAdd
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.zIndex
import coil.compose.AsyncImage
import coil.request.ImageRequest
import com.example.model.Song
import com.example.model.SongArtistCredit
import com.example.ui.theme.*

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SongMenuBottomSheet(
    song: Song,
    isDownloaded: Boolean,
    isAddedToPlaylist: Boolean = false,
    allowDownload: Boolean = true,
    onDismiss: () -> Unit,
    onAddToQueue: () -> Unit,
    onAddToPlaylist: () -> Unit,
    onToggleDownload: () -> Unit,
    onSelectArtist: ((artistId: Int, artistName: String) -> Unit)? = null,
    resolveArtistAvatar: (artistId: Int, artistName: String) -> String = { _, _ -> "" }
) {
    val artistCredits = remember(song) {
        val raw = if (song.artists.isNotEmpty()) {
            song.artists.sortedWith(
                compareBy<SongArtistCredit> { if (it.role.equals("primary", ignoreCase = true)) 0 else 1 }
                    .thenBy { it.position }
            )
        } else {
            listOf(
                SongArtistCredit(
                    id = song.primaryArtistId ?: 0,
                    name = song.primaryArtistName,
                    role = "primary",
                    position = 0
                )
            )
        }
        raw.filter { it.name.isNotBlank() }.distinctBy { "${it.id}_${it.name.lowercase()}" }
    }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        containerColor = AlaktraCard,
        contentColor = AlaktraTextPrimary,
        contentWindowInsets = { WindowInsets(0, 0, 0, 0) },
        shape = RoundedCornerShape(topStart = 24.dp, topEnd = 24.dp),
        dragHandle = {
            Box(
                modifier = Modifier
                    .padding(vertical = 12.dp)
                    .width(36.dp)
                    .height(4.dp)
                    .clip(RoundedCornerShape(2.dp))
                    .background(AlaktraTextMuted.copy(alpha = 0.5f))
            )
        }
    ) {
        Box(
            modifier = Modifier.fillMaxWidth(),
            contentAlignment = Alignment.Center
        ) {
            Column(
                modifier = Modifier
                    .widthIn(max = 560.dp)
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp, vertical = 6.dp)
            ) {
                // 1. Top Header: Song Art + Song Title only + Custom Add-to-Queue Button
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(bottom = 16.dp)
                ) {
                    SongCover(imageUrl = song.coverUrl, size = 56.dp, cornerRadius = 12.dp)
                    Spacer(modifier = Modifier.width(14.dp))
                    Text(
                        text = song.title,
                        style = MaterialTheme.typography.titleMedium.copy(
                            fontWeight = FontWeight.Bold,
                            fontSize = 17.sp
                        ),
                        color = AlaktraTextPrimary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f)
                    )
                    Spacer(modifier = Modifier.width(12.dp))
                    Surface(
                        onClick = {
                            onAddToQueue()
                            onDismiss()
                        },
                        shape = RoundedCornerShape(14.dp),
                        color = AlaktraCardElevated,
                        border = BorderStroke(1.dp, AlaktraBorder),
                        modifier = Modifier
                            .size(48.dp)
                            .testTag("song_menu_add_queue")
                            .semantics { contentDescription = "Add to queue" }
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            CustomAddToQueueIcon(
                                tint = AlaktraMint,
                                modifier = Modifier.size(22.dp)
                            )
                        }
                    }
                }

                // 2. Action Pills Row: Download (left) + Add to playlist / Added (right)
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(bottom = 16.dp),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    if (allowDownload) {
                        Surface(
                            onClick = {
                                onToggleDownload()
                                onDismiss()
                            },
                            shape = RoundedCornerShape(50),
                            color = if (isDownloaded) AlaktraMint.copy(alpha = 0.14f) else AlaktraCardElevated,
                            border = BorderStroke(
                                1.dp,
                                if (isDownloaded) AlaktraMint.copy(alpha = 0.45f) else AlaktraBorder
                            ),
                            modifier = Modifier
                                .weight(1f)
                                .heightIn(min = 48.dp)
                                .testTag("song_menu_download")
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.Center,
                                modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp)
                            ) {
                                Icon(
                                    imageVector = if (isDownloaded) Icons.Default.CheckCircle else Icons.Default.ArrowDownward,
                                    contentDescription = null,
                                    tint = if (isDownloaded) AlaktraMint else AlaktraTextPrimary,
                                    modifier = Modifier.size(18.dp)
                                )
                                Spacer(modifier = Modifier.width(8.dp))
                                Text(
                                    text = if (isDownloaded) "Downloaded" else "Download",
                                    style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.SemiBold),
                                    color = if (isDownloaded) AlaktraMint else AlaktraTextPrimary,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }
                    }

                    Surface(
                        onClick = {
                            onAddToPlaylist()
                            onDismiss()
                        },
                        shape = RoundedCornerShape(50),
                        color = if (isAddedToPlaylist) AlaktraMint.copy(alpha = 0.14f) else AlaktraCardElevated,
                        border = BorderStroke(
                            1.dp,
                            if (isAddedToPlaylist) AlaktraMint.copy(alpha = 0.45f) else AlaktraBorder
                        ),
                        modifier = Modifier
                            .weight(1f)
                            .heightIn(min = 48.dp)
                            .testTag("song_menu_add_playlist")
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.Center,
                            modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp)
                        ) {
                            Icon(
                                imageVector = if (isAddedToPlaylist) Icons.Default.Check else Icons.Default.PlaylistAdd,
                                contentDescription = null,
                                tint = if (isAddedToPlaylist) AlaktraMint else AlaktraTextPrimary,
                                modifier = Modifier.size(19.dp)
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(
                                text = if (isAddedToPlaylist) "Added" else "Add to playlist",
                                style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.SemiBold),
                                color = if (isAddedToPlaylist) AlaktraMint else AlaktraTextPrimary,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                }

                // 3. Bottom Artists Container (Profile Pic + Artist Name only)
                if (artistCredits.isNotEmpty()) {
                    Surface(
                        shape = RoundedCornerShape(18.dp),
                        color = AlaktraSurface,
                        border = BorderStroke(1.dp, AlaktraBorder),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("song_menu_artists_card")
                    ) {
                        LazyColumn(
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(max = 240.dp)
                        ) {
                            itemsIndexed(
                                items = artistCredits,
                                key = { index, credit -> "${credit.id}_${credit.name}_$index" }
                            ) { index, credit ->
                                val avatarUrl = remember(credit.id, credit.name, credit.avatarUrl, song.coverUrl) {
                                    credit.avatarUrl
                                        .ifBlank { resolveArtistAvatar(credit.id, credit.name) }
                                        .ifBlank { song.coverUrl }
                                }
                                SongMenuArtistRow(
                                    name = credit.name,
                                    avatarUrl = avatarUrl,
                                    enabled = onSelectArtist != null,
                                    testTag = "song_menu_artist_${credit.id}",
                                    onClick = {
                                        onDismiss()
                                        onSelectArtist?.invoke(credit.id, credit.name)
                                    }
                                )
                                if (index < artistCredits.lastIndex) {
                                    HorizontalDivider(
                                        color = AlaktraBorder.copy(alpha = 0.45f),
                                        modifier = Modifier.padding(horizontal = 14.dp)
                                    )
                                }
                            }
                        }
                    }
                }

                Spacer(modifier = Modifier.navigationBarsPadding().height(64.dp))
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

@Composable
private fun SongMenuArtistRow(
    name: String,
    avatarUrl: String,
    enabled: Boolean,
    testTag: String,
    onClick: () -> Unit
) {
    val context = LocalContext.current
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 54.dp)
            .clickable(enabled = enabled, onClick = onClick)
            .padding(horizontal = 14.dp, vertical = 10.dp)
            .testTag(testTag)
    ) {
        Box(
            contentAlignment = Alignment.Center,
            modifier = Modifier
                .size(38.dp)
                .clip(CircleShape)
                .background(AlaktraCardElevated)
        ) {
            if (avatarUrl.isNotBlank()) {
                AsyncImage(
                    model = remember(avatarUrl) {
                        ImageRequest.Builder(context)
                            .data(avatarUrl)
                            .crossfade(true)
                            .build()
                    },
                    contentDescription = name,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize()
                )
            } else {
                Icon(
                    imageVector = Icons.Default.Person,
                    contentDescription = name,
                    tint = AlaktraTextSecondary,
                    modifier = Modifier.size(20.dp)
                )
            }
        }

        Spacer(modifier = Modifier.width(12.dp))

        Text(
            text = name,
            style = MaterialTheme.typography.bodyLarge.copy(fontWeight = FontWeight.SemiBold),
            color = AlaktraTextPrimary,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f)
        )
    }
}

@Composable
private fun CustomAddToQueueIcon(
    tint: Color,
    modifier: Modifier = Modifier
) {
    Canvas(modifier = modifier) {
        val w = size.width
        val h = size.height
        val strokeWidth = 0.11f * h

        // Top rounded pill ring
        val pillLeft = 0.08f * w + strokeWidth / 2f
        val pillTop = 0.14f * h + strokeWidth / 2f
        val pillWidth = 0.84f * w - strokeWidth
        val pillHeight = 0.27f * h - strokeWidth
        val pillRadius = pillHeight / 2f
        drawRoundRect(
            color = tint,
            topLeft = Offset(pillLeft, pillTop),
            size = Size(pillWidth, pillHeight),
            cornerRadius = CornerRadius(pillRadius, pillRadius),
            style = Stroke(width = strokeWidth)
        )

        // Bottom-left two stacked rounded bars
        val barStart = 0.08f * w + strokeWidth / 2f
        val barEnd = 0.45f * w - strokeWidth / 2f
        val bar1Y = 0.59f * h
        val bar2Y = 0.80f * h
        drawLine(
            color = tint,
            start = Offset(barStart, bar1Y),
            end = Offset(barEnd, bar1Y),
            strokeWidth = strokeWidth,
            cap = StrokeCap.Round
        )
        drawLine(
            color = tint,
            start = Offset(barStart, bar2Y),
            end = Offset(barEnd, bar2Y),
            strokeWidth = strokeWidth,
            cap = StrokeCap.Round
        )

        // Bottom-right '+' cross
        val cx = 0.74f * w
        val cy = 0.695f * h
        val arm = 0.145f * w
        drawLine(
            color = tint,
            start = Offset(cx - arm, cy),
            end = Offset(cx + arm, cy),
            strokeWidth = strokeWidth,
            cap = StrokeCap.Round
        )
        drawLine(
            color = tint,
            start = Offset(cx, cy - arm),
            end = Offset(cx, cy + arm),
            strokeWidth = strokeWidth,
            cap = StrokeCap.Round
        )
    }
}
