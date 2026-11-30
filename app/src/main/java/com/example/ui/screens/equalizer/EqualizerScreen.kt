package com.example.ui.screens.equalizer

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.RestartAlt
import androidx.compose.material3.Icon
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.audio.AudioController
import com.example.audio.EqualizerManager
import com.example.ui.theme.AlaktraBackground
import com.example.ui.theme.AlaktraBorder
import com.example.ui.theme.AlaktraCard
import com.example.ui.theme.AlaktraCardElevated
import com.example.ui.theme.AlaktraCyan
import com.example.ui.theme.AlaktraMint
import com.example.ui.theme.AlaktraSurface
import com.example.ui.theme.AlaktraTextMuted
import com.example.ui.theme.AlaktraTextPrimary
import com.example.ui.theme.AlaktraTextSecondary
import kotlin.math.roundToInt

@Composable
fun EqualizerScreen(
    audioController: AudioController,
    onBack: () -> Unit
) {
    val eq = audioController.equalizerManager
    val currentPreset by eq.currentPreset.collectAsState()
    val bandGains by eq.bandGainsDb.collectAsState()
    val bassBoost by eq.bassBoostStrength.collectAsState()
    val virtualizer by eq.virtualizerStrength.collectAsState()

    // Smoothly animate the 7 band nodes on preset changes and reset
    val animGain0 by animateFloatAsState(targetValue = bandGains.getOrElse(0) { 0 }.toFloat(), animationSpec = tween(130), label = "g0")
    val animGain1 by animateFloatAsState(targetValue = bandGains.getOrElse(1) { 0 }.toFloat(), animationSpec = tween(130), label = "g1")
    val animGain2 by animateFloatAsState(targetValue = bandGains.getOrElse(2) { 0 }.toFloat(), animationSpec = tween(130), label = "g2")
    val animGain3 by animateFloatAsState(targetValue = bandGains.getOrElse(3) { 0 }.toFloat(), animationSpec = tween(130), label = "g3")
    val animGain4 by animateFloatAsState(targetValue = bandGains.getOrElse(4) { 0 }.toFloat(), animationSpec = tween(130), label = "g4")
    val animGain5 by animateFloatAsState(targetValue = bandGains.getOrElse(5) { 0 }.toFloat(), animationSpec = tween(130), label = "g5")
    val animGain6 by animateFloatAsState(targetValue = bandGains.getOrElse(6) { 0 }.toFloat(), animationSpec = tween(130), label = "g6")
    val animatedGains = listOf(animGain0, animGain1, animGain2, animGain3, animGain4, animGain5, animGain6)

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(AlaktraBackground),
        contentAlignment = Alignment.TopCenter
    ) {
        Column(
            modifier = Modifier
                .fillMaxHeight()
                .fillMaxWidth()
                .widthIn(max = 620.dp)
                .statusBarsPadding()
                .padding(horizontal = 16.dp)
                .verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Spacer(modifier = Modifier.height(4.dp))

            // 1. Header Row: Back Circle + EQUALIZER Pill + Reset Circle
            EqualizerHeaderRow(
                onBack = onBack,
                onReset = { eq.resetToFlat() }
            )

            // 2. Angular 7-Node Frequency Response Graph
            FrequencyResponseGraphCard(animatedGains = animatedGains)

            // 3. PRESETS Section (2x3 Grid)
            Text(
                text = "PRESETS",
                color = AlaktraTextSecondary,
                fontSize = 12.sp,
                fontWeight = FontWeight.Bold,
                letterSpacing = 1.2.sp,
                modifier = Modifier.padding(start = 4.dp)
            )
            PresetsGridCard(
                currentPreset = currentPreset,
                onSelectPreset = { eq.selectPreset(it) }
            )

            // 4. CUSTOM Section (7-Band Vertical Faders)
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 4.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "CUSTOM",
                    color = AlaktraTextSecondary,
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Bold,
                    letterSpacing = 1.2.sp
                )
                Text(
                    text = if (currentPreset.equals("Custom", ignoreCase = true)) "Custom" else currentPreset,
                    color = if (currentPreset.equals("Custom", ignoreCase = true)) AlaktraMint else AlaktraTextSecondary,
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Bold
                )
            }
            CustomSevenBandCard(
                bandGains = bandGains,
                onBandGainChange = { idx, gain -> eq.setBandGain(idx, gain) }
            )

            // 5. Bottom Effects Row: Bass & Surround
            BottomAcousticEffectsRow(
                bassBoost = bassBoost,
                virtualizer = virtualizer,
                onBassChange = { eq.setBassBoost(it) },
                onSurroundChange = { eq.setVirtualizer(it) }
            )

            // Clearance for floating mini-player & bottom navigation dock
            Spacer(
                modifier = Modifier
                    .navigationBarsPadding()
                    .height(148.dp)
            )
        }
    }
}

@Composable
private fun EqualizerHeaderRow(
    onBack: () -> Unit,
    onReset: () -> Unit
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Surface(
            onClick = onBack,
            shape = CircleShape,
            color = AlaktraCard,
            border = BorderStroke(1.dp, AlaktraBorder),
            modifier = Modifier
                .size(48.dp)
                .testTag("eq_back_button")
        ) {
            Box(contentAlignment = Alignment.Center, modifier = Modifier.fillMaxSize()) {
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
            color = AlaktraCard,
            border = BorderStroke(1.dp, AlaktraBorder),
            modifier = Modifier
                .weight(1f)
                .height(48.dp)
        ) {
            Box(contentAlignment = Alignment.Center, modifier = Modifier.fillMaxSize()) {
                Text(
                    text = "EQUALIZER",
                    color = AlaktraTextPrimary,
                    fontSize = 16.sp,
                    fontWeight = FontWeight.ExtraBold,
                    letterSpacing = 1.2.sp,
                    maxLines = 1
                )
            }
        }

        Surface(
            onClick = onReset,
            shape = CircleShape,
            color = AlaktraCard,
            border = BorderStroke(1.dp, AlaktraBorder),
            modifier = Modifier
                .size(48.dp)
                .testTag("eq_reset_button")
        ) {
            Box(contentAlignment = Alignment.Center, modifier = Modifier.fillMaxSize()) {
                Icon(
                    imageVector = Icons.Default.RestartAlt,
                    contentDescription = "Reset to Flat",
                    tint = AlaktraMint,
                    modifier = Modifier.size(22.dp)
                )
            }
        }
    }
}

@Composable
private fun FrequencyResponseGraphCard(animatedGains: List<Float>) {
    Surface(
        shape = RoundedCornerShape(20.dp),
        color = AlaktraCard,
        border = BorderStroke(1.dp, AlaktraBorder),
        modifier = Modifier
            .fillMaxWidth()
            .height(164.dp)
    ) {
        Row(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = 14.dp, vertical = 14.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            // dB Scale Labels
            Column(
                modifier = Modifier.fillMaxHeight(),
                verticalArrangement = Arrangement.SpaceBetween,
                horizontalAlignment = Alignment.End
            ) {
                Text(
                    text = "+12dB",
                    color = AlaktraTextMuted,
                    fontSize = 10.sp,
                    fontWeight = FontWeight.Medium
                )
                Text(
                    text = "0dB",
                    color = AlaktraTextSecondary,
                    fontSize = 10.sp,
                    fontWeight = FontWeight.SemiBold
                )
                Text(
                    text = "-12dB",
                    color = AlaktraTextMuted,
                    fontSize = 10.sp,
                    fontWeight = FontWeight.Medium
                )
            }

            Spacer(modifier = Modifier.width(10.dp))

            val strokePath = remember { Path() }
            val fillPath = remember { Path() }
            val points = remember { ArrayList<Offset>(EqualizerManager.BAND_COUNT) }

            Canvas(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxHeight()
            ) {
                val w = size.width
                val h = size.height
                val padX = 8.dp.toPx()
                val padY = 8.dp.toPx()
                val usableW = (w - padX * 2f).coerceAtLeast(1f)
                val usableH = (h - padY * 2f).coerceAtLeast(1f)
                val midY = padY + usableH / 2f
                val topY = padY
                val bottomY = padY + usableH
                val maxDbRange = 12f

                // Reference horizontal grid lines (+12dB, +6dB, 0dB, -6dB, -12dB)
                val gridStroke = 1.dp.toPx()
                drawLine(
                    color = Color.White.copy(alpha = 0.08f),
                    start = Offset(0f, topY),
                    end = Offset(w, topY),
                    strokeWidth = gridStroke
                )
                drawLine(
                    color = Color.White.copy(alpha = 0.04f),
                    start = Offset(0f, (topY + midY) / 2f),
                    end = Offset(w, (topY + midY) / 2f),
                    strokeWidth = gridStroke
                )
                drawLine(
                    color = Color.White.copy(alpha = 0.16f),
                    start = Offset(0f, midY),
                    end = Offset(w, midY),
                    strokeWidth = gridStroke
                )
                drawLine(
                    color = Color.White.copy(alpha = 0.04f),
                    start = Offset(0f, (midY + bottomY) / 2f),
                    end = Offset(w, (midY + bottomY) / 2f),
                    strokeWidth = gridStroke
                )
                drawLine(
                    color = Color.White.copy(alpha = 0.08f),
                    start = Offset(0f, bottomY),
                    end = Offset(w, bottomY),
                    strokeWidth = gridStroke
                )

                points.clear()
                val count = animatedGains.size.coerceAtLeast(1)
                val divisor = (count - 1).coerceAtLeast(1)
                for (i in 0 until count) {
                    val gainDb = animatedGains[i]
                    val x = padX + (i.toFloat() / divisor) * usableW
                    val normalized = (gainDb / maxDbRange).coerceIn(-1f, 1f)
                    val y = midY - (normalized * (usableH / 2f))
                    points.add(Offset(x, y))
                }

                if (points.isNotEmpty()) {
                    // Angular straight-line polyline connecting the 7 band nodes
                    strokePath.reset()
                    strokePath.moveTo(points[0].x, points[0].y)
                    for (i in 1 until points.size) {
                        strokePath.lineTo(points[i].x, points[i].y)
                    }

                    fillPath.reset()
                    fillPath.addPath(strokePath)
                    fillPath.lineTo(points.last().x, bottomY)
                    fillPath.lineTo(points.first().x, bottomY)
                    fillPath.close()

                    drawPath(
                        path = fillPath,
                        brush = Brush.verticalGradient(
                            colors = listOf(
                                AlaktraMint.copy(alpha = 0.28f),
                                AlaktraCyan.copy(alpha = 0.07f),
                                Color.Transparent
                            ),
                            startY = topY,
                            endY = bottomY
                        )
                    )

                    drawPath(
                        path = strokePath,
                        brush = Brush.horizontalGradient(listOf(AlaktraMint, AlaktraCyan)),
                        style = Stroke(
                            width = 2.5.dp.toPx(),
                            cap = StrokeCap.Round,
                            join = StrokeJoin.Round
                        )
                    )

                    for (i in 0 until points.size) {
                        val pt = points[i]
                        drawCircle(
                            color = AlaktraMint.copy(alpha = 0.24f),
                            radius = 8.dp.toPx(),
                            center = pt
                        )
                        drawCircle(
                            color = Color(0xFF041C12),
                            radius = 5.dp.toPx(),
                            center = pt
                        )
                        drawCircle(
                            color = AlaktraMint,
                            radius = 3.5.dp.toPx(),
                            center = pt
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun PresetsGridCard(
    currentPreset: String,
    onSelectPreset: (String) -> Unit
) {
    val rows = remember { EqualizerManager.PRESETS.chunked(3) }

    Surface(
        shape = RoundedCornerShape(20.dp),
        color = AlaktraCard,
        border = BorderStroke(1.dp, AlaktraBorder),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            rows.forEach { rowPresets ->
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    rowPresets.forEach { preset ->
                        val isSelected = currentPreset.equals(preset.name, ignoreCase = true)
                        Surface(
                            onClick = { onSelectPreset(preset.name) },
                            shape = RoundedCornerShape(50),
                            color = if (isSelected) AlaktraMint else AlaktraCardElevated,
                            border = if (isSelected) null else BorderStroke(1.dp, AlaktraBorder),
                            modifier = Modifier
                                .weight(1f)
                                .minimumInteractiveComponentSize()
                                .heightIn(min = 40.dp)
                                .testTag("eq_preset_${preset.name.lowercase().replace(" ", "_")}")
                        ) {
                            Box(
                                contentAlignment = Alignment.Center,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 8.dp, vertical = 9.dp)
                            ) {
                                Text(
                                    text = preset.name,
                                    color = if (isSelected) Color(0xFF041C12) else AlaktraTextPrimary,
                                    fontSize = 12.sp,
                                    fontWeight = if (isSelected) FontWeight.ExtraBold else FontWeight.Medium,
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

@Composable
private fun CustomSevenBandCard(
    bandGains: List<Int>,
    onBandGainChange: (bandIndex: Int, gainDb: Int) -> Unit
) {
    Surface(
        shape = RoundedCornerShape(20.dp),
        color = AlaktraCard,
        border = BorderStroke(1.dp, AlaktraBorder),
        modifier = Modifier.fillMaxWidth()
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 8.dp, vertical = 14.dp),
            horizontalArrangement = Arrangement.spacedBy(2.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            EqualizerManager.DEFAULT_FREQUENCY_LABELS.forEachIndexed { index, freqLabel ->
                val gainDb = bandGains.getOrElse(index) { 0 }.coerceIn(-12, 12)
                VerticalBandFader(
                    bandIndex = index,
                    gainDb = gainDb,
                    freqLabel = freqLabel,
                    onGainChange = { newGain -> onBandGainChange(index, newGain) },
                    modifier = Modifier.weight(1f)
                )
            }
        }
    }
}

@Composable
private fun VerticalBandFader(
    bandIndex: Int,
    gainDb: Int,
    freqLabel: String,
    onGainChange: (Int) -> Unit,
    modifier: Modifier = Modifier
) {
    val density = LocalDensity.current
    var trackHeightPx by remember { mutableIntStateOf(0) }
    val currentOnGainChange by rememberUpdatedState(onGainChange)
    val currentGain by rememberUpdatedState(gainDb)
    val padYPx = with(density) { 10.dp.toPx() }

    fun yToGain(y: Float): Int {
        val h = trackHeightPx.toFloat()
        if (h <= padYPx * 2f) return currentGain
        val usable = (h - padYPx * 2f).coerceAtLeast(1f)
        val fraction = (1f - ((y - padYPx) / usable)).coerceIn(0f, 1f)
        return (-12f + fraction * 24f).roundToInt().coerceIn(-12, 12)
    }

    val gainText = when {
        gainDb > 0 -> "+$gainDb"
        else -> "$gainDb"
    }

    Column(
        modifier = modifier,
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Text(
            text = gainText,
            color = if (gainDb != 0) AlaktraMint else AlaktraTextSecondary,
            fontSize = 11.sp,
            fontWeight = FontWeight.Bold,
            maxLines = 1
        )

        Spacer(modifier = Modifier.height(6.dp))

        Canvas(
            modifier = Modifier
                .fillMaxWidth()
                .height(148.dp)
                .onSizeChanged { trackHeightPx = it.height }
                .pointerInput(bandIndex) {
                    detectTapGestures { offset ->
                        val next = yToGain(offset.y)
                        if (next != currentGain) {
                            currentOnGainChange(next)
                        }
                    }
                }
                .pointerInput(bandIndex) {
                    detectVerticalDragGestures(
                        onDragStart = { offset ->
                            val next = yToGain(offset.y)
                            if (next != currentGain) {
                                currentOnGainChange(next)
                            }
                        },
                        onVerticalDrag = { change, _ ->
                            change.consume()
                            val next = yToGain(change.position.y)
                            if (next != currentGain) {
                                currentOnGainChange(next)
                            }
                        }
                    )
                }
                .testTag("eq_band_slider_$bandIndex")
        ) {
            val centerX = size.width / 2f
            val topY = padYPx
            val bottomY = (size.height - padYPx).coerceAtLeast(topY + 1f)
            val usableH = bottomY - topY
            val midY = topY + usableH / 2f
            val fraction = ((gainDb + 12f) / 24f).coerceIn(0f, 1f)
            val thumbY = bottomY - (fraction * usableH)

            // Inactive background track
            drawLine(
                color = AlaktraSurface,
                start = Offset(centerX, topY),
                end = Offset(centerX, bottomY),
                strokeWidth = 4.dp.toPx(),
                cap = StrokeCap.Round
            )

            // Center 0dB tick mark
            drawLine(
                color = AlaktraBorder,
                start = Offset(centerX - 7.dp.toPx(), midY),
                end = Offset(centerX + 7.dp.toPx(), midY),
                strokeWidth = 1.5.dp.toPx(),
                cap = StrokeCap.Round
            )

            // Active mint track fill from bottom up to thumb
            drawLine(
                color = AlaktraMint,
                start = Offset(centerX, bottomY),
                end = Offset(centerX, thumbY),
                strokeWidth = 4.dp.toPx(),
                cap = StrokeCap.Round
            )

            // Thumb glow + border + core
            drawCircle(
                color = AlaktraMint.copy(alpha = 0.22f),
                radius = 12.dp.toPx(),
                center = Offset(centerX, thumbY)
            )
            drawCircle(
                color = Color(0xFF041C12),
                radius = 9.dp.toPx(),
                center = Offset(centerX, thumbY)
            )
            drawCircle(
                color = AlaktraMint,
                radius = 7.5.dp.toPx(),
                center = Offset(centerX, thumbY)
            )
        }

        Spacer(modifier = Modifier.height(6.dp))

        Text(
            text = freqLabel,
            color = AlaktraTextSecondary,
            fontSize = 10.sp,
            fontWeight = FontWeight.Medium,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}

@Composable
private fun BottomAcousticEffectsRow(
    bassBoost: Int,
    virtualizer: Int,
    onBassChange: (Int) -> Unit,
    onSurroundChange: (Int) -> Unit
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        // Bass Card
        Surface(
            shape = RoundedCornerShape(20.dp),
            color = AlaktraCard,
            border = BorderStroke(1.dp, AlaktraBorder),
            modifier = Modifier.weight(1f)
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 14.dp, vertical = 12.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "Bass",
                        color = AlaktraTextPrimary,
                        fontSize = 14.sp,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        text = "${(bassBoost / 10f).toInt()}%",
                        color = AlaktraMint,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Bold
                    )
                }
                Spacer(modifier = Modifier.height(4.dp))
                Slider(
                    value = bassBoost.toFloat(),
                    onValueChange = { onBassChange(it.toInt()) },
                    valueRange = 0f..1000f,
                    colors = SliderDefaults.colors(
                        thumbColor = AlaktraMint,
                        activeTrackColor = AlaktraMint,
                        inactiveTrackColor = AlaktraSurface
                    ),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("eq_bass_slider")
                )
            }
        }

        // Surround Card
        Surface(
            shape = RoundedCornerShape(20.dp),
            color = AlaktraCard,
            border = BorderStroke(1.dp, AlaktraBorder),
            modifier = Modifier.weight(1f)
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 14.dp, vertical = 12.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "Surround",
                        color = AlaktraTextPrimary,
                        fontSize = 14.sp,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        text = "${(virtualizer / 10f).toInt()}%",
                        color = AlaktraCyan,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Bold
                    )
                }
                Spacer(modifier = Modifier.height(4.dp))
                Slider(
                    value = virtualizer.toFloat(),
                    onValueChange = { onSurroundChange(it.toInt()) },
                    valueRange = 0f..1000f,
                    colors = SliderDefaults.colors(
                        thumbColor = AlaktraCyan,
                        activeTrackColor = AlaktraCyan,
                        inactiveTrackColor = AlaktraSurface
                    ),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("eq_surround_slider")
                )
            }
        }
    }
}
