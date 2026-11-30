package com.example.ui.screens.player

import android.widget.Toast
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutLinearInEasing
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.snapping.rememberSnapFlingBehavior
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Timer
import androidx.compose.material3.Icon
import androidx.compose.material3.LocalTextStyle
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.layout.layout
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.PlatformTextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.example.audio.AudioController
import com.example.ui.theme.AlaktraBackground
import com.example.ui.theme.AlaktraBorder
import com.example.ui.theme.AlaktraCard
import com.example.ui.theme.AlaktraCardElevated
import com.example.ui.theme.AlaktraMint
import com.example.ui.theme.AlaktraSurface
import com.example.ui.theme.AlaktraTextPrimary
import com.example.ui.theme.AlaktraTextSecondary
import java.util.Locale
import kotlin.math.abs

// App-matched Alaktra theme tokens for Sleep Timer popup
private val PopupCardBg = AlaktraSurface
private val PopupElementBg = AlaktraCard
private val PopupWheelBg = AlaktraCardElevated
private val PopupFlipTopBg = Color(0xFF282B3B)
private val PopupFlipBottomBg = AlaktraCard
private val PopupDisplayBg = AlaktraBackground
private val PopupBorder = AlaktraBorder
private val PopupAccent = AlaktraMint
private val PopupTextPrimary = AlaktraTextPrimary
private val PopupTextSecondary = AlaktraTextSecondary

private data class SleepPresetOption(
    val label: String,
    val minutes: Int,
    val endOfTrack: Boolean = false,
    val tag: String
)

private val SLEEP_PRESET_OPTIONS = listOf(
    SleepPresetOption("End of track", 0, endOfTrack = true, tag = "sleep_timer_preset_end_of_track"),
    SleepPresetOption("10 min", 10, tag = "sleep_timer_preset_10m"),
    SleepPresetOption("30 min", 30, tag = "sleep_timer_preset_30m"),
    SleepPresetOption("1 hr", 60, tag = "sleep_timer_preset_1h")
)

@Composable
fun SleepTimerDialog(
    audioController: AudioController,
    isSleepTimerActive: Boolean,
    isSleepTimerPaused: Boolean,
    sleepTimerSeconds: Int?,
    stopAtEndOfTrack: Boolean,
    currentTrackRemainingSec: Int = 0,
    onDismiss: () -> Unit
) {
    val context = LocalContext.current

    val initialTotalSec = (sleepTimerSeconds ?: 0).coerceIn(0, 24 * 3600)
    var wheelHours by remember { mutableIntStateOf(if (initialTotalSec > 0) initialTotalSec / 3600 else 0) }
    var wheelMinutes by remember { mutableIntStateOf(if (initialTotalSec > 0) (initialTotalSec % 3600) / 60 else 10) }
    var wheelSeconds by remember { mutableIntStateOf(if (initialTotalSec > 0) initialTotalSec % 60 else 0) }

    var selectedPresetTag by remember {
        mutableStateOf(
            when {
                (isSleepTimerActive || isSleepTimerPaused) && stopAtEndOfTrack -> "sleep_timer_preset_end_of_track"
                (isSleepTimerActive || isSleepTimerPaused) && sleepTimerSeconds != null -> {
                    SLEEP_PRESET_OPTIONS.firstOrNull { !it.endOfTrack && it.minutes * 60 == sleepTimerSeconds }?.tag
                }
                else -> null
            }
        )
    }

    val hasTimerConfigured = (isSleepTimerActive || isSleepTimerPaused) &&
        (stopAtEndOfTrack || (sleepTimerSeconds ?: 0) > 0)

    val displaySeconds = when {
        hasTimerConfigured -> (sleepTimerSeconds ?: if (stopAtEndOfTrack) currentTrackRemainingSec else 0).coerceIn(0, 24 * 3600)
        else -> 0
    }
    val dispH = displaySeconds / 3600
    val dispM = (displaySeconds % 3600) / 60
    val dispS = displaySeconds % 60

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        BoxWithConstraints(
            modifier = Modifier
                .fillMaxWidth(0.94f)
                .widthIn(max = 420.dp)
                .padding(vertical = 4.dp),
            contentAlignment = Alignment.Center
        ) {
            val isCompactHeight = maxHeight < 400.dp
            val isNarrowWidth = maxWidth < 350.dp
            val outerPad = if (isCompactHeight) 10.dp else 13.dp
            val sideWidth = when {
                isCompactHeight -> 108.dp
                isNarrowWidth -> 106.dp
                else -> 118.dp
            }
            val presetBtnHeight = if (isCompactHeight) 34.dp else 38.dp
            val presetGap = if (isCompactHeight) 5.dp else 6.dp
            val sideTotalHeight = (presetBtnHeight * SLEEP_PRESET_OPTIONS.size) +
                (presetGap * (SLEEP_PRESET_OPTIONS.size - 1))
            val wheelHeight = if (isCompactHeight) 40.dp else 44.dp

            Surface(
                shape = RoundedCornerShape(24.dp),
                color = PopupCardBg,
                border = BorderStroke(
                    1.dp,
                    if (isSleepTimerActive) PopupAccent.copy(alpha = 0.45f) else PopupBorder
                ),
                shadowElevation = 24.dp,
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(outerPad)
                ) {
                    // Header row: [ (v) Back ]  [ Timer  Sleep timer ]  [ (Play/Pause) ]
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        // Top-left circular Back button
                        Box(
                            contentAlignment = Alignment.Center,
                            modifier = Modifier
                                .size(48.dp)
                                .clip(CircleShape)
                                .clickable(onClick = onDismiss)
                                .testTag("sleep_timer_back_button")
                        ) {
                            Box(
                                contentAlignment = Alignment.Center,
                                modifier = Modifier
                                    .size(40.dp)
                                    .clip(CircleShape)
                                    .background(PopupElementBg)
                                    .border(1.dp, PopupBorder, CircleShape)
                            ) {
                                Icon(
                                    imageVector = Icons.Default.KeyboardArrowDown,
                                    contentDescription = "Back",
                                    tint = PopupTextPrimary,
                                    modifier = Modifier.size(21.dp)
                                )
                            }
                        }

                        // Center "Sleep timer" pill
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.Center,
                            modifier = Modifier
                                .weight(1f)
                                .height(40.dp)
                                .clip(RoundedCornerShape(50))
                                .background(PopupElementBg)
                                .border(1.dp, PopupBorder, RoundedCornerShape(50))
                                .padding(horizontal = 12.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Default.Timer,
                                contentDescription = null,
                                tint = PopupAccent,
                                modifier = Modifier.size(19.dp)
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(
                                text = "Sleep timer",
                                color = PopupTextPrimary,
                                fontSize = if (isNarrowWidth) 15.sp else 17.sp,
                                fontWeight = FontWeight.SemiBold,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }

                        // Top-right circular Play / Pause button (identical silhouette to Back button)
                        val playBtnBg by animateColorAsState(
                            targetValue = if (isSleepTimerActive) {
                                PopupAccent.copy(alpha = 0.20f)
                            } else {
                                PopupElementBg
                            },
                            animationSpec = tween(150),
                            label = "play_pause_bg"
                        )
                        val playBtnBorder by animateColorAsState(
                            targetValue = when {
                                isSleepTimerActive -> PopupAccent
                                hasTimerConfigured -> PopupAccent.copy(alpha = 0.65f)
                                else -> PopupBorder
                            },
                            animationSpec = tween(150),
                            label = "play_pause_border"
                        )
                        val playBtnTint = if (isSleepTimerActive || hasTimerConfigured) {
                            PopupAccent
                        } else {
                            PopupTextPrimary
                        }

                        Box(
                            contentAlignment = Alignment.Center,
                            modifier = Modifier
                                .size(48.dp)
                                .clip(CircleShape)
                                .clickable {
                                    if (isSleepTimerActive) {
                                        audioController.pauseSleepTimer()
                                        Toast.makeText(context, "Sleep timer paused", Toast.LENGTH_SHORT).show()
                                    } else {
                                        val resumed = audioController.resumeOrStartSleepTimer()
                                        if (resumed) {
                                            val msg = if (stopAtEndOfTrack) {
                                                "Stops at end of track"
                                            } else {
                                                val rem = (sleepTimerSeconds ?: 0).coerceAtLeast(0)
                                                "Sleep timer running (%02d:%02d:%02d)".format(
                                                    Locale.US,
                                                    rem / 3600,
                                                    (rem % 3600) / 60,
                                                    rem % 60
                                                )
                                            }
                                            Toast.makeText(context, msg, Toast.LENGTH_SHORT).show()
                                        } else {
                                            Toast.makeText(context, "Tap Set or choose a preset first", Toast.LENGTH_SHORT).show()
                                        }
                                    }
                                }
                                .testTag("sleep_timer_play_pause_button")
                        ) {
                            Box(
                                contentAlignment = Alignment.Center,
                                modifier = Modifier
                                    .size(40.dp)
                                    .clip(CircleShape)
                                    .background(playBtnBg)
                                    .border(
                                        width = if (isSleepTimerActive || hasTimerConfigured) 1.5.dp else 1.dp,
                                        color = playBtnBorder,
                                        shape = CircleShape
                                    )
                            ) {
                                Icon(
                                    imageVector = if (isSleepTimerActive) Icons.Default.Pause else Icons.Default.PlayArrow,
                                    contentDescription = if (isSleepTimerActive) "Pause sleep timer" else "Start sleep timer",
                                    tint = playBtnTint,
                                    modifier = Modifier.size(21.dp)
                                )
                            }
                        }
                    }

                    Spacer(modifier = Modifier.height(if (isCompactHeight) 8.dp else 10.dp))

                    // Body: Left (Shrunk Flip Clock + Wheel Pill + "Set" button) & Right (4 Presets)
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                        verticalAlignment = Alignment.Top
                    ) {
                        Column(
                            modifier = Modifier
                                .weight(1f)
                                .height(sideTotalHeight),
                            verticalArrangement = Arrangement.SpaceBetween
                        ) {
                            // Shrunk Flip Clock Display Box
                            BoxWithConstraints(
                                contentAlignment = Alignment.Center,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .weight(1f)
                                    .clip(RoundedCornerShape(16.dp))
                                    .background(PopupDisplayBg)
                                    .border(
                                        width = if (isSleepTimerActive) 1.5.dp else 1.dp,
                                        color = if (isSleepTimerActive) PopupAccent else PopupBorder,
                                        shape = RoundedCornerShape(16.dp)
                                    )
                                    .padding(horizontal = 8.dp, vertical = 6.dp)
                            ) {
                                val dotWidth = 5.dp
                                val clockGap = 5.dp
                                val maxCardW = ((maxWidth - (dotWidth * 2) - (clockGap * 4)) / 3f)
                                    .coerceIn(38.dp, 64.dp)
                                val maxCardH = (maxHeight - 4.dp).coerceIn(44.dp, 64.dp)
                                val cardWidth = minOf(maxCardW, maxCardH * 0.96f)
                                val cardHeight = (cardWidth * 1.06f).coerceIn(46.dp, maxCardH)
                                val digitSize = (cardHeight.value * 0.48f).coerceIn(20f, 30f).sp

                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(clockGap, Alignment.CenterHorizontally),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    HtmlFlipCard(
                                        value = dispH,
                                        cardWidth = cardWidth,
                                        cardHeight = cardHeight,
                                        fontSize = digitSize
                                    )
                                    FlipAccentDots(width = dotWidth)
                                    HtmlFlipCard(
                                        value = dispM,
                                        cardWidth = cardWidth,
                                        cardHeight = cardHeight,
                                        fontSize = digitSize
                                    )
                                    FlipAccentDots(width = dotWidth)
                                    HtmlFlipCard(
                                        value = dispS,
                                        cardWidth = cardWidth,
                                        cardHeight = cardHeight,
                                        fontSize = digitSize
                                    )
                                }
                            }

                            Spacer(modifier = Modifier.height(if (isCompactHeight) 6.dp else 8.dp))

                            // Bottom-left row: 3-column infinite time wheel pill + "Set" pill button
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(wheelHeight),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Box(
                                    modifier = Modifier
                                        .weight(1f)
                                        .fillMaxHeight()
                                        .clip(RoundedCornerShape(50))
                                        .background(PopupWheelBg)
                                        .border(1.dp, PopupBorder, RoundedCornerShape(50))
                                ) {
                                    Row(modifier = Modifier.fillMaxSize()) {
                                        Box(modifier = Modifier.weight(1f).fillMaxHeight()) {
                                            InfiniteSingleCellWheel(
                                                count = 25, // 00..24
                                                selectedValue = wheelHours,
                                                cellHeight = wheelHeight,
                                                onValueSelected = { hr ->
                                                    wheelHours = hr
                                                    if (hr == 24) {
                                                        wheelMinutes = 0
                                                        wheelSeconds = 0
                                                    }
                                                }
                                            )
                                        }

                                        Box(
                                            modifier = Modifier
                                                .width(1.dp)
                                                .fillMaxHeight()
                                                .background(PopupBorder)
                                        )

                                        Box(modifier = Modifier.weight(1f).fillMaxHeight()) {
                                            InfiniteSingleCellWheel(
                                                count = 60, // 00..59
                                                selectedValue = wheelMinutes,
                                                cellHeight = wheelHeight,
                                                onValueSelected = { min ->
                                                    wheelMinutes = min
                                                    if (wheelHours == 24 && min > 0) {
                                                        wheelHours = 23
                                                    }
                                                }
                                            )
                                        }

                                        Box(
                                            modifier = Modifier
                                                .width(1.dp)
                                                .fillMaxHeight()
                                                .background(PopupBorder)
                                        )

                                        Box(modifier = Modifier.weight(1f).fillMaxHeight()) {
                                            InfiniteSingleCellWheel(
                                                count = 60, // 00..59
                                                selectedValue = wheelSeconds,
                                                cellHeight = wheelHeight,
                                                onValueSelected = { sec ->
                                                    wheelSeconds = sec
                                                    if (wheelHours == 24 && sec > 0) {
                                                        wheelHours = 23
                                                    }
                                                }
                                            )
                                        }
                                    }
                                }

                                // "Set" button: sets the custom wheel time onto the flip clock without starting playback
                                Box(
                                    contentAlignment = Alignment.Center,
                                    modifier = Modifier
                                        .height(wheelHeight)
                                        .widthIn(min = 56.dp)
                                        .clip(RoundedCornerShape(50))
                                        .background(PopupAccent.copy(alpha = 0.16f))
                                        .border(1.5.dp, PopupAccent, RoundedCornerShape(50))
                                        .clickable {
                                            val clampedHours = wheelHours.coerceIn(0, 24)
                                            val effMin = if (clampedHours == 24) 0 else wheelMinutes.coerceIn(0, 59)
                                            val effSec = if (clampedHours == 24) 0 else wheelSeconds.coerceIn(0, 59)
                                            val total = ((clampedHours * 3600) + (effMin * 60) + effSec)
                                                .coerceAtMost(24 * 3600)

                                            if (total <= 0) {
                                                Toast.makeText(
                                                    context,
                                                    "Select a time above 00:00:00",
                                                    Toast.LENGTH_SHORT
                                                ).show()
                                            } else {
                                                selectedPresetTag = null
                                                audioController.setSleepTimerSeconds(
                                                    totalSeconds = total,
                                                    endOfTrack = false,
                                                    autoStart = false
                                                )
                                                Toast.makeText(
                                                    context,
                                                    "Timer set to %02d:%02d:%02d".format(
                                                        Locale.US,
                                                        total / 3600,
                                                        (total % 3600) / 60,
                                                        total % 60
                                                    ),
                                                    Toast.LENGTH_SHORT
                                                ).show()
                                            }
                                        }
                                        .padding(horizontal = 14.dp)
                                        .testTag("sleep_timer_set_button")
                                ) {
                                    Text(
                                        text = "Set",
                                        color = PopupAccent,
                                        fontSize = 14.sp,
                                        fontWeight = FontWeight.Bold,
                                        maxLines = 1
                                    )
                                }
                            }
                        }

                        // RIGHT COLUMN: 4 Preset Pills (2 hr removed)
                        Column(
                            modifier = Modifier.width(sideWidth),
                            verticalArrangement = Arrangement.spacedBy(presetGap)
                        ) {
                            SLEEP_PRESET_OPTIONS.forEach { preset ->
                                val isOn = (hasTimerConfigured && preset.endOfTrack && stopAtEndOfTrack) ||
                                    (hasTimerConfigured && !stopAtEndOfTrack && selectedPresetTag == preset.tag)

                                val bgColor by animateColorAsState(
                                    targetValue = if (isOn) PopupAccent.copy(alpha = 0.18f) else PopupElementBg,
                                    animationSpec = tween(150),
                                    label = "preset_bg"
                                )
                                val borderColor by animateColorAsState(
                                    targetValue = if (isOn) PopupAccent else PopupBorder,
                                    animationSpec = tween(150),
                                    label = "preset_border"
                                )

                                Box(
                                    contentAlignment = Alignment.Center,
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .height(presetBtnHeight)
                                        .clip(RoundedCornerShape(50))
                                        .background(bgColor)
                                        .border(
                                            width = if (isOn) 1.5.dp else 1.dp,
                                            color = borderColor,
                                            shape = RoundedCornerShape(50)
                                        )
                                        .clickable {
                                            selectedPresetTag = preset.tag
                                            if (preset.endOfTrack) {
                                                audioController.setSleepTimerSeconds(
                                                    totalSeconds = 0,
                                                    endOfTrack = true,
                                                    autoStart = false
                                                )
                                            } else {
                                                val total = preset.minutes * 60
                                                wheelHours = (total / 3600).coerceAtMost(24)
                                                wheelMinutes = (total % 3600) / 60
                                                wheelSeconds = total % 60
                                                audioController.setSleepTimerSeconds(
                                                    totalSeconds = total,
                                                    endOfTrack = false,
                                                    autoStart = false
                                                )
                                            }
                                        }
                                        .padding(horizontal = 8.dp)
                                        .testTag(preset.tag)
                                ) {
                                    Text(
                                        text = preset.label,
                                        color = if (isOn) PopupAccent else PopupTextPrimary,
                                        fontSize = if (isNarrowWidth || isCompactHeight) 13.sp else 14.sp,
                                        fontWeight = FontWeight.SemiBold,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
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

@Composable
private fun FlipAccentDots(width: Dp) {
    Column(
        modifier = Modifier.width(width),
        verticalArrangement = Arrangement.spacedBy(6.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Box(
            modifier = Modifier
                .size(4.5.dp)
                .clip(CircleShape)
                .background(PopupAccent)
        )
        Box(
            modifier = Modifier
                .size(4.5.dp)
                .clip(CircleShape)
                .background(PopupAccent)
        )
    }
}

/**
 * True split-flap flip clock card matching `.flip` in Sleep_timer_popup HTML:
 * - Single number is sliced cleanly across the horizontal midpoint into upper & lower halves
 * - Top flap folds down 0 -> -90deg (first 300ms), bottom flap unfolds 90 -> 0deg (next 300ms)
 * - 2dp horizontal split seam across the center
 */
@Composable
private fun HtmlFlipCard(
    value: Int,
    cardWidth: Dp,
    cardHeight: Dp,
    fontSize: TextUnit
) {
    var displayedPrev by remember { mutableIntStateOf(value) }
    var displayedCurr by remember { mutableIntStateOf(value) }
    val flipProgress = remember { Animatable(1f) }

    LaunchedEffect(value) {
        if (value != displayedCurr) {
            displayedPrev = displayedCurr
            displayedCurr = value
            flipProgress.snapTo(0f)
            flipProgress.animateTo(
                targetValue = 1f,
                animationSpec = tween(durationMillis = 600, easing = FastOutSlowInEasing)
            )
            displayedPrev = displayedCurr
        }
    }

    val progress = flipProgress.value
    val prevStr = String.format(Locale.US, "%02d", displayedPrev)
    val currStr = String.format(Locale.US, "%02d", displayedCurr)
    val halfHeight = cardHeight / 2f
    val density = LocalDensity.current.density

    Box(
        modifier = Modifier
            .size(width = cardWidth, height = cardHeight)
            .clip(RoundedCornerShape(10.dp))
            .border(1.dp, PopupBorder, RoundedCornerShape(10.dp))
    ) {
        // Static Top Half -> NEW number upper slice
        HtmlFlipHalf(
            text = currStr,
            isTop = true,
            cardHeight = cardHeight,
            halfHeight = halfHeight,
            backgroundColor = PopupFlipTopBg,
            fontSize = fontSize,
            modifier = Modifier.align(Alignment.TopCenter)
        )

        // Static Bottom Half -> OLD number lower slice until bottom flap lands
        HtmlFlipHalf(
            text = if (progress >= 1f) currStr else prevStr,
            isTop = false,
            cardHeight = cardHeight,
            halfHeight = halfHeight,
            backgroundColor = PopupFlipBottomBg,
            fontSize = fontSize,
            modifier = Modifier.align(Alignment.BottomCenter)
        )

        // Top Flap (0.0 -> 0.5): OLD top slice rotates 0deg -> -90deg around its bottom seam
        if (progress < 0.5f) {
            val t = FastOutLinearInEasing.transform((progress / 0.5f).coerceIn(0f, 1f))
            val angle = -t * 90f
            HtmlFlipHalf(
                text = prevStr,
                isTop = true,
                cardHeight = cardHeight,
                halfHeight = halfHeight,
                backgroundColor = PopupFlipTopBg,
                fontSize = fontSize,
                modifier = Modifier
                    .align(Alignment.TopCenter)
                    .graphicsLayer {
                        rotationX = angle
                        cameraDistance = 12f * density
                        transformOrigin = TransformOrigin(0.5f, 1f)
                    }
            )
        }

        // Bottom Flap (0.5 -> 1.0): NEW bottom slice rotates 90deg -> 0deg around its top seam
        if (progress >= 0.5f && progress < 1f) {
            val t = FastOutSlowInEasing.transform(((progress - 0.5f) / 0.5f).coerceIn(0f, 1f))
            val angle = (1f - t) * 90f
            HtmlFlipHalf(
                text = currStr,
                isTop = false,
                cardHeight = cardHeight,
                halfHeight = halfHeight,
                backgroundColor = PopupFlipBottomBg,
                fontSize = fontSize,
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .graphicsLayer {
                        rotationX = angle
                        cameraDistance = 12f * density
                        transformOrigin = TransformOrigin(0.5f, 0f)
                    }
            )
        }

        // 2dp center split seam
        Box(
            modifier = Modifier
                .align(Alignment.Center)
                .fillMaxWidth()
                .height(2.dp)
                .background(Color.Black.copy(alpha = 0.65f))
        )
    }
}

@Composable
private fun HtmlFlipHalf(
    text: String,
    isTop: Boolean,
    cardHeight: Dp,
    halfHeight: Dp,
    backgroundColor: Color,
    fontSize: TextUnit,
    modifier: Modifier = Modifier
) {
    Box(
        modifier = modifier
            .fillMaxWidth()
            .height(halfHeight)
            .clipToBounds()
            .background(backgroundColor)
    ) {
        Box(
            contentAlignment = Alignment.Center,
            modifier = Modifier
                .fillMaxWidth()
                .layout { measurable, constraints ->
                    val fullHeightPx = cardHeight.roundToPx()
                    val halfHeightPx = halfHeight.roundToPx()
                    val placeable = measurable.measure(
                        constraints.copy(minHeight = fullHeightPx, maxHeight = fullHeightPx)
                    )
                    layout(placeable.width, halfHeightPx) {
                        placeable.place(0, if (isTop) 0 else -halfHeightPx)
                    }
                }
        ) {
            Text(
                text = text,
                color = PopupTextPrimary,
                fontSize = fontSize,
                fontWeight = FontWeight.Bold,
                style = LocalTextStyle.current.copy(
                    platformStyle = PlatformTextStyle(includeFontPadding = false),
                    lineHeight = fontSize
                ),
                textAlign = TextAlign.Center,
                maxLines = 1
            )
        }
    }
}

/**
 * Single-row infinite vertical snap wheel with circular wrapping for 00..24 / 00..59.
 */
@Composable
private fun InfiniteSingleCellWheel(
    count: Int,
    selectedValue: Int,
    cellHeight: Dp,
    onValueSelected: (Int) -> Unit
) {
    val totalItems = Int.MAX_VALUE
    val middleIndex = remember(count) {
        val mid = totalItems / 2
        mid - (mid % count)
    }
    val listState = rememberLazyListState(
        initialFirstVisibleItemIndex = middleIndex + selectedValue.coerceIn(0, count - 1)
    )
    val snapFlingBehavior = rememberSnapFlingBehavior(lazyListState = listState)
    val haptic = LocalHapticFeedback.current

    val centeredIndex by remember {
        derivedStateOf {
            val layoutInfo = listState.layoutInfo
            val visible = layoutInfo.visibleItemsInfo
            if (visible.isEmpty()) {
                listState.firstVisibleItemIndex
            } else {
                val viewportCenter = (layoutInfo.viewportStartOffset + layoutInfo.viewportEndOffset) / 2
                visible.minByOrNull { item ->
                    val itemCenter = item.offset + item.size / 2
                    abs(itemCenter - viewportCenter)
                }?.index ?: listState.firstVisibleItemIndex
            }
        }
    }

    val centeredValue = ((centeredIndex % count) + count) % count
    val currentOnValueSelected by rememberUpdatedState(onValueSelected)
    var lastNotified by remember { mutableIntStateOf(selectedValue) }

    LaunchedEffect(centeredValue) {
        if (centeredValue != lastNotified) {
            lastNotified = centeredValue
            if (listState.isScrollInProgress) {
                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
            }
            currentOnValueSelected(centeredValue)
        }
    }

    LaunchedEffect(selectedValue) {
        if (!listState.isScrollInProgress && selectedValue != centeredValue) {
            lastNotified = selectedValue
            var delta = selectedValue - centeredValue
            if (delta > count / 2) delta -= count
            if (delta < -count / 2) delta += count
            val targetIdx = (centeredIndex + delta).coerceIn(0, totalItems - 1)
            listState.animateScrollToItem(targetIdx)
        }
    }

    LazyColumn(
        state = listState,
        flingBehavior = snapFlingBehavior,
        horizontalAlignment = Alignment.CenterHorizontally,
        modifier = Modifier.fillMaxSize()
    ) {
        items(totalItems) { index ->
            val value = ((index % count) + count) % count
            Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(cellHeight)
            ) {
                Text(
                    text = String.format(Locale.US, "%02d", value),
                    color = PopupTextPrimary,
                    fontSize = 18.sp,
                    fontWeight = FontWeight.Bold,
                    maxLines = 1
                )
            }
        }
    }
}
