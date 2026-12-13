package com.example.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Shuffle
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.DpOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.ui.theme.*

@Composable
fun PlaylistTopHeaderBar(
    title: String,
    onBack: () -> Unit,
    backContentDescription: String = "Back",
    backTestTag: String = "playlist_back_button",
    moreTestTag: String = "playlist_more_button",
    showMoreButton: Boolean = true,
    moreMenuContent: @Composable ColumnScope.(dismiss: () -> Unit) -> Unit = {}
) {
    var menuExpanded by remember { mutableStateOf(false) }

    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp),
        modifier = Modifier.fillMaxWidth()
    ) {
        IconButton(
            onClick = onBack,
            modifier = Modifier
                .size(48.dp)
                .clip(CircleShape)
                .background(AlaktraSurface.copy(alpha = 0.72f))
                .border(1.dp, AlaktraBorder, CircleShape)
                .testTag(backTestTag)
        ) {
            Icon(
                imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                contentDescription = backContentDescription,
                tint = AlaktraTextPrimary
            )
        }

        Surface(
            shape = RoundedCornerShape(14.dp),
            color = AlaktraSurface.copy(alpha = 0.78f),
            border = BorderStroke(1.dp, AlaktraBorder),
            modifier = Modifier
                .weight(1f)
                .heightIn(min = 48.dp)
                .testTag("playlist_title_box")
        ) {
            Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp)
            ) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleMedium.copy(
                        fontWeight = FontWeight.ExtraBold,
                        fontSize = 16.sp
                    ),
                    color = AlaktraTextPrimary,
                    textAlign = TextAlign.Center,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }

        if (showMoreButton) {
            Box {
                IconButton(
                    onClick = { menuExpanded = true },
                    modifier = Modifier
                        .size(48.dp)
                        .clip(CircleShape)
                        .background(AlaktraSurface.copy(alpha = 0.72f))
                        .border(1.dp, AlaktraBorder, CircleShape)
                        .testTag(moreTestTag)
                ) {
                    Icon(
                        imageVector = Icons.Default.MoreVert,
                        contentDescription = "More options",
                        tint = AlaktraTextPrimary
                    )
                }

                DropdownMenu(
                    expanded = menuExpanded,
                    onDismissRequest = { menuExpanded = false },
                    offset = DpOffset(0.dp, 6.dp),
                    shape = RoundedCornerShape(18.dp),
                    containerColor = AlaktraCard,
                    border = BorderStroke(1.dp, AlaktraBorder),
                    shadowElevation = 10.dp,
                    modifier = Modifier
                        .widthIn(min = 200.dp)
                        .testTag("playlist_more_dropdown")
                ) {
                    moreMenuContent { menuExpanded = false }
                }
            }
        } else {
            Spacer(modifier = Modifier.size(48.dp))
        }
    }
}

@Composable
fun PlaylistDropdownOptionRow(
    icon: ImageVector,
    label: String,
    iconTint: Color = AlaktraTextPrimary,
    textColor: Color = AlaktraTextPrimary,
    testTag: String,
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
                .size(32.dp)
                .clip(CircleShape)
                .background(AlaktraSurface)
                .border(1.dp, AlaktraBorder, CircleShape)
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = iconTint,
                modifier = Modifier.size(17.dp)
            )
        }
        Spacer(modifier = Modifier.width(12.dp))
        Text(
            text = label,
            style = MaterialTheme.typography.bodyMedium.copy(
                fontWeight = FontWeight.SemiBold,
                fontSize = 14.sp
            ),
            color = textColor,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}

@Composable
fun PlaylistActionRow(
    leftLabel: String,
    leftIcon: ImageVector,
    leftIconTint: Color = AlaktraMint,
    leftEnabled: Boolean = true,
    isLeftLoading: Boolean = false,
    leftTestTag: String,
    onLeftClick: () -> Unit,
    middleLabel: String? = null,
    middleIcon: ImageVector? = null,
    middleIconTint: Color = AlaktraMint,
    isMiddleHighlighted: Boolean = false,
    middleTestTag: String = "",
    onMiddleClick: () -> Unit = {},
    shuffleContentDescription: String = "Shuffle",
    shuffleTestTag: String = "playlist_shuffle_button",
    onShuffleClick: () -> Unit
) {
    val hasMiddleAction = middleLabel != null && middleIcon != null

    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp),
        modifier = Modifier.fillMaxWidth()
    ) {
        if (hasMiddleAction) {
            Surface(
                onClick = { if (leftEnabled && !isLeftLoading) onLeftClick() },
                enabled = leftEnabled && !isLeftLoading,
                shape = RoundedCornerShape(14.dp),
                color = AlaktraSurface,
                border = BorderStroke(1.dp, AlaktraBorder),
                modifier = Modifier
                    .size(48.dp)
                    .testTag(leftTestTag)
            ) {
                Box(contentAlignment = Alignment.Center) {
                    if (isLeftLoading) {
                        CircularProgressIndicator(
                            color = AlaktraMint,
                            strokeWidth = 2.dp,
                            modifier = Modifier.size(18.dp)
                        )
                    } else {
                        Icon(
                            imageVector = leftIcon,
                            contentDescription = leftLabel,
                            tint = leftIconTint,
                            modifier = Modifier.size(21.dp)
                        )
                    }
                }
            }

            Surface(
                onClick = onMiddleClick,
                shape = RoundedCornerShape(14.dp),
                color = if (isMiddleHighlighted) Color(0xFF0A141A).copy(alpha = 0.78f) else AlaktraSurface,
                border = BorderStroke(
                    width = if (isMiddleHighlighted) 1.2.dp else 1.dp,
                    color = if (isMiddleHighlighted) AlaktraMint.copy(alpha = 0.68f) else AlaktraBorder
                ),
                modifier = Modifier
                    .weight(1f)
                    .heightIn(min = 48.dp)
                    .testTag(middleTestTag)
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.Center,
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 14.dp, vertical = 10.dp)
                ) {
                    Icon(
                        imageVector = middleIcon!!,
                        contentDescription = null,
                        tint = middleIconTint,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = middleLabel!!,
                        style = MaterialTheme.typography.labelLarge.copy(
                            fontWeight = FontWeight.Bold,
                            fontSize = 13.sp
                        ),
                        color = if (isMiddleHighlighted) Color.White else AlaktraTextPrimary,
                        textAlign = TextAlign.Center,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
        } else {
            Surface(
                onClick = { if (leftEnabled && !isLeftLoading) onLeftClick() },
                enabled = leftEnabled && !isLeftLoading,
                shape = RoundedCornerShape(14.dp),
                color = AlaktraSurface,
                border = BorderStroke(1.dp, AlaktraBorder),
                modifier = Modifier
                    .weight(1f)
                    .heightIn(min = 48.dp)
                    .testTag(leftTestTag)
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.Center,
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp)
                ) {
                    if (isLeftLoading) {
                        CircularProgressIndicator(
                            color = AlaktraMint,
                            strokeWidth = 2.dp,
                            modifier = Modifier.size(16.dp)
                        )
                    } else {
                        Icon(
                            imageVector = leftIcon,
                            contentDescription = null,
                            tint = leftIconTint,
                            modifier = Modifier.size(18.dp)
                        )
                    }
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = leftLabel,
                        style = MaterialTheme.typography.labelLarge.copy(
                            fontWeight = FontWeight.Bold,
                            fontSize = 13.sp
                        ),
                        color = AlaktraTextPrimary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
        }

        Surface(
            onClick = onShuffleClick,
            shape = RoundedCornerShape(14.dp),
            color = AlaktraSurface,
            border = BorderStroke(1.dp, AlaktraBorder),
            modifier = Modifier
                .size(48.dp)
                .testTag(shuffleTestTag)
        ) {
            Box(contentAlignment = Alignment.Center) {
                Icon(
                    imageVector = Icons.Default.Shuffle,
                    contentDescription = shuffleContentDescription,
                    tint = AlaktraTextPrimary,
                    modifier = Modifier.size(21.dp)
                )
            }
        }
    }
}

@Composable
fun PlaylistSearchAndPlayRow(
    searchQuery: String,
    onSearchQueryChange: (String) -> Unit,
    placeholder: String = "Search in playlist",
    playContentDescription: String = "Play",
    searchTestTag: String = "playlist_search_input",
    playTestTag: String = "playlist_play_all_button",
    onPlayClick: () -> Unit
) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp),
        modifier = Modifier.fillMaxWidth()
    ) {
        Surface(
            shape = RoundedCornerShape(14.dp),
            color = AlaktraSurface,
            border = BorderStroke(1.dp, AlaktraBorder),
            modifier = Modifier
                .weight(1f)
                .heightIn(min = 48.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(start = 14.dp, end = if (searchQuery.isNotEmpty()) 4.dp else 14.dp)
            ) {
                Icon(
                    imageVector = Icons.Default.Search,
                    contentDescription = "Search",
                    tint = AlaktraTextMuted,
                    modifier = Modifier.size(18.dp)
                )
                Spacer(modifier = Modifier.width(8.dp))
                Box(
                    contentAlignment = Alignment.CenterStart,
                    modifier = Modifier
                        .weight(1f)
                        .padding(vertical = 12.dp)
                ) {
                    if (searchQuery.isEmpty()) {
                        Text(
                            text = placeholder,
                            style = MaterialTheme.typography.bodyMedium.copy(fontSize = 14.sp),
                            color = AlaktraTextMuted,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    BasicTextField(
                        value = searchQuery,
                        onValueChange = onSearchQueryChange,
                        singleLine = true,
                        textStyle = MaterialTheme.typography.bodyMedium.copy(
                            color = AlaktraTextPrimary,
                            fontSize = 14.sp
                        ),
                        cursorBrush = SolidColor(AlaktraMint),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag(searchTestTag)
                    )
                }
                if (searchQuery.isNotEmpty()) {
                    IconButton(
                        onClick = { onSearchQueryChange("") },
                        modifier = Modifier
                            .size(40.dp)
                            .testTag("playlist_search_clear_button")
                    ) {
                        Icon(
                            imageVector = Icons.Default.Close,
                            contentDescription = "Clear search",
                            tint = AlaktraTextSecondary,
                            modifier = Modifier.size(16.dp)
                        )
                    }
                }
            }
        }

        Box(
            contentAlignment = Alignment.Center,
            modifier = Modifier
                .size(48.dp)
                .clip(CircleShape)
                .background(Brush.linearGradient(listOf(AlaktraMint, AlaktraCyan)))
                .clickable(onClick = onPlayClick)
                .testTag(playTestTag)
        ) {
            Icon(
                imageVector = Icons.Default.PlayArrow,
                contentDescription = playContentDescription,
                tint = Color(0xFF041C12),
                modifier = Modifier.size(28.dp)
            )
        }
    }
}

@Composable
fun RenamePlaylistDialog(
    initialName: String,
    title: String = "Rename Playlist",
    onDismiss: () -> Unit,
    onConfirm: (String) -> Unit
) {
    var editName by remember(initialName) { mutableStateOf(initialName) }
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = AlaktraCard,
        title = {
            Text(
                text = title,
                color = AlaktraTextPrimary,
                fontWeight = FontWeight.Bold
            )
        },
        text = {
            OutlinedTextField(
                value = editName,
                onValueChange = { editName = it },
                singleLine = true,
                colors = OutlinedTextFieldDefaults.colors(
                    focusedTextColor = AlaktraTextPrimary,
                    unfocusedTextColor = AlaktraTextPrimary,
                    focusedBorderColor = AlaktraMint,
                    unfocusedBorderColor = AlaktraBorder,
                    cursorColor = AlaktraMint
                ),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("rename_playlist_input")
            )
        },
        confirmButton = {
            Button(
                onClick = {
                    val trimmed = editName.trim()
                    if (trimmed.isNotEmpty()) {
                        onConfirm(trimmed)
                    }
                },
                enabled = editName.trim().isNotEmpty(),
                colors = ButtonDefaults.buttonColors(
                    containerColor = AlaktraMint,
                    contentColor = Color(0xFF041C12)
                ),
                modifier = Modifier.testTag("rename_playlist_confirm")
            ) {
                Text("Save", fontWeight = FontWeight.Bold)
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("Cancel", color = AlaktraTextSecondary)
            }
        }
    )
}

@Composable
fun ConfirmPlaylistActionDialog(
    title: String,
    message: String,
    confirmLabel: String,
    onDismiss: () -> Unit,
    onConfirm: () -> Unit
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = AlaktraCard,
        title = {
            Text(
                text = title,
                color = AlaktraTextPrimary,
                fontWeight = FontWeight.Bold
            )
        },
        text = {
            Text(
                text = message,
                color = AlaktraTextSecondary
            )
        },
        confirmButton = {
            Button(
                onClick = onConfirm,
                colors = ButtonDefaults.buttonColors(
                    containerColor = Color(0xFFEF4444),
                    contentColor = Color.White
                ),
                modifier = Modifier.testTag("confirm_playlist_action_button")
            ) {
                Text(confirmLabel, fontWeight = FontWeight.Bold)
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("Cancel", color = AlaktraTextSecondary)
            }
        }
    )
}
