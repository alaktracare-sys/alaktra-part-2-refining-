package com.example.ui.screens.player

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.findRootCoordinates
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.zIndex
import com.example.audio.AudioController
import com.example.audio.PlaybackState
import com.example.ui.components.BottomBlackGradientScrim
import com.example.ui.theme.AlaktraSurface
import com.example.ui.theme.AlaktraTextPrimary
import com.example.ui.theme.AlaktraTextSecondary
import kotlin.math.roundToInt

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun LayeredQueueBottomSheet(
    playbackState: PlaybackState,
    audioController: AudioController,
    onDismiss: () -> Unit
) {
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        containerColor = AlaktraSurface,
        contentColor = AlaktraTextPrimary,
        contentWindowInsets = { WindowInsets(0, 0, 0, 0) },
        shape = RoundedCornerShape(topStart = 24.dp, topEnd = 24.dp),
        dragHandle = {
            Box(
                modifier = Modifier
                    .padding(top = 12.dp, bottom = 6.dp)
                    .width(42.dp)
                    .height(4.dp)
                    .clip(RoundedCornerShape(2.dp))
                    .background(AlaktraTextSecondary.copy(alpha = 0.45f))
            )
        }
    ) {
        var visibleBottomInBoxPx by remember { mutableFloatStateOf(Float.NaN) }
        var scrimHeightPx by remember { mutableIntStateOf(0) }
        val isScrimReady = !visibleBottomInBoxPx.isNaN() && scrimHeightPx > 0

        Box(
            modifier = Modifier
                .fillMaxWidth()
                .fillMaxHeight(0.92f)
                .clipToBounds()
                .onGloballyPositioned { coords ->
                    val rootHeightPx = coords.findRootCoordinates().size.height.toFloat()
                    val boxTopY = coords.positionInRoot().y
                    val boxHeightPx = coords.size.height.toFloat()
                    visibleBottomInBoxPx = (rootHeightPx - boxTopY).coerceIn(0f, boxHeightPx)
                }
        ) {
            QueuePanel(
                playbackState = playbackState,
                audioController = audioController,
                onClose = onDismiss
            )

            // Pin the Home-screen bottom gradient to the visible bottom edge of the sheet viewport
            // so it sits cleanly on top of the queue list whether partially expanded or full height.
            BottomBlackGradientScrim(
                extraHeight = 84.dp,
                minHeight = 108.dp,
                modifier = Modifier
                    .align(Alignment.TopCenter)
                    .zIndex(10f)
                    .onSizeChanged { scrimHeightPx = it.height }
                    .graphicsLayer { alpha = if (isScrimReady) 1f else 0f }
                    .offset {
                        val yOffset = if (isScrimReady) {
                            (visibleBottomInBoxPx - scrimHeightPx).coerceAtLeast(0f).roundToInt()
                        } else {
                            0
                        }
                        IntOffset(0, yOffset)
                    }
            )
        }
    }
}
