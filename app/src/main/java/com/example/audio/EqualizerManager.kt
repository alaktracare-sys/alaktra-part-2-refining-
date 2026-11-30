package com.example.audio

import android.content.Context
import android.content.SharedPreferences
import android.media.audiofx.BassBoost
import android.media.audiofx.DynamicsProcessing
import android.media.audiofx.Equalizer
import android.media.audiofx.Virtualizer
import android.os.Build
import android.util.Log
import androidx.annotation.RequiresApi
import androidx.media3.exoplayer.ExoPlayer
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlin.math.ceil
import kotlin.math.floor
import kotlin.math.roundToInt

data class EqualizerPreset(
    val name: String,
    val bandGainsDb: List<Int>, // 7 band values in dB (-12 to +12)
    val bassBoost: Int = 0,     // 0 to 1000
    val virtualizer: Int = 0    // 0 to 1000
)

class EqualizerManager(
    private val context: Context,
    private val player: ExoPlayer
) {
    private val prefs: SharedPreferences =
        context.getSharedPreferences("alaktra_equalizer_prefs", Context.MODE_PRIVATE)

    companion object {
        const val TAG = "EqualizerManager"
        const val BAND_COUNT = 7

        val DEFAULT_FREQUENCIES_HZ = listOf(63, 160, 400, 1000, 2500, 6300, 16000)
        val DEFAULT_FREQUENCY_LABELS = listOf("63 Hz", "160 Hz", "400 Hz", "1 kHz", "2.5 kHz", "6.3 kHz", "16 kHz")
        private val BAND_CUTOFFS_HZ = floatArrayOf(100f, 250f, 630f, 1600f, 4000f, 10000f, 20000f)

        val PRESETS = listOf(
            EqualizerPreset("Flat", listOf(0, 0, 0, 0, 0, 0, 0), bassBoost = 0, virtualizer = 0),
            EqualizerPreset("Bass Boost", listOf(7, 5, 2, 0, 0, 1, 1), bassBoost = 750, virtualizer = 150),
            EqualizerPreset("Rock", listOf(5, 4, 1, -1, 2, 4, 5), bassBoost = 400, virtualizer = 250),
            EqualizerPreset("Pop", listOf(-1, 1, 3, 4, 3, 1, -1), bassBoost = 300, virtualizer = 200),
            EqualizerPreset("Hip Hop", listOf(6, 5, 2, 0, 1, 3, 3), bassBoost = 600, virtualizer = 200),
            EqualizerPreset("Vocal", listOf(-2, -1, 2, 5, 4, 2, 0), bassBoost = 100, virtualizer = 100)
        )
    }

    private var hwDynamicsProcessing: DynamicsProcessing? = null
    private var hwEqualizer: Equalizer? = null
    private var hwBassBoost: BassBoost? = null
    private var hwVirtualizer: Virtualizer? = null
    private var attachedSessionId: Int = -1

    // Always active so user presets/faders apply directly (Reset to Flat zeroes all bands)
    private val _isEnabled = MutableStateFlow(true)
    val isEnabled: StateFlow<Boolean> = _isEnabled.asStateFlow()

    private val _currentPreset = MutableStateFlow(loadInitialPreset())
    val currentPreset: StateFlow<String> = _currentPreset.asStateFlow()

    // 7 band levels in dB: index 0..6, range -12 dB to +12 dB
    private val _bandGainsDb = MutableStateFlow(loadBandGains())
    val bandGainsDb: StateFlow<List<Int>> = _bandGainsDb.asStateFlow()

    // Bass boost strength: 0 to 1000
    private val _bassBoostStrength = MutableStateFlow(prefs.getInt("eq_bass_boost", 0).coerceIn(0, 1000))
    val bassBoostStrength: StateFlow<Int> = _bassBoostStrength.asStateFlow()

    // Virtualizer strength: 0 to 1000
    private val _virtualizerStrength = MutableStateFlow(prefs.getInt("eq_virtualizer", 0).coerceIn(0, 1000))
    val virtualizerStrength: StateFlow<Int> = _virtualizerStrength.asStateFlow()

    init {
        prefs.edit().putBoolean("eq_enabled", true).apply()
        attachToCurrentSession()
    }

    fun attachToCurrentSession() {
        val sessionId = player.audioSessionId
        if (sessionId <= 0 || sessionId == attachedSessionId) return
        attachedSessionId = sessionId
        releaseEffects()

        val usingDynamics = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            initDynamicsProcessing(sessionId)
        } else {
            false
        }

        if (!usingDynamics) {
            try {
                hwEqualizer = Equalizer(0, sessionId).apply {
                    enabled = _isEnabled.value
                }
                applyBandsToHardwareEqualizer()
            } catch (e: Throwable) {
                Log.w(TAG, "Hardware Equalizer not supported on this device/session", e)
                hwEqualizer = null
            }
        }

        try {
            hwBassBoost = BassBoost(0, sessionId).apply {
                if (strengthSupported) {
                    setStrength(_bassBoostStrength.value.toShort())
                }
                enabled = _isEnabled.value && _bassBoostStrength.value > 0
            }
        } catch (e: Throwable) {
            Log.w(TAG, "Hardware BassBoost not supported", e)
            hwBassBoost = null
        }

        try {
            hwVirtualizer = Virtualizer(0, sessionId).apply {
                if (strengthSupported) {
                    setStrength(_virtualizerStrength.value.toShort())
                }
                enabled = _isEnabled.value && _virtualizerStrength.value > 0
            }
        } catch (e: Throwable) {
            Log.w(TAG, "Hardware Virtualizer not supported", e)
            hwVirtualizer = null
        }
    }

    @RequiresApi(Build.VERSION_CODES.P)
    private fun initDynamicsProcessing(sessionId: Int): Boolean {
        return try {
            val config = DynamicsProcessing.Config.Builder(
                DynamicsProcessing.VARIANT_FAVOR_FREQUENCY_RESOLUTION,
                2,
                true,
                BAND_COUNT,
                false,
                0,
                false,
                0,
                false
            ).build()
            val dp = DynamicsProcessing(0, sessionId, config).apply {
                enabled = _isEnabled.value
            }
            hwDynamicsProcessing = dp
            applyBandsToDynamicsProcessing()
            true
        } catch (e: Throwable) {
            Log.w(TAG, "DynamicsProcessing 7-band EQ unavailable, falling back to Equalizer", e)
            hwDynamicsProcessing = null
            false
        }
    }

    fun setEnabled(enabled: Boolean) {
        _isEnabled.value = enabled
        prefs.edit().putBoolean("eq_enabled", enabled).apply()
        try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                hwDynamicsProcessing?.enabled = enabled
            }
            hwEqualizer?.enabled = enabled
            hwBassBoost?.enabled = enabled && _bassBoostStrength.value > 0
            hwVirtualizer?.enabled = enabled && _virtualizerStrength.value > 0
        } catch (e: Throwable) {
            Log.w(TAG, "Failed to toggle hardware equalizer effects", e)
        }
    }

    fun selectPreset(presetName: String) {
        if (!_isEnabled.value) setEnabled(true)
        val preset = PRESETS.firstOrNull { it.name.equals(presetName, ignoreCase = true) }
        if (preset == null) {
            if (presetName.equals("Custom", ignoreCase = true)) {
                _currentPreset.value = "Custom"
                prefs.edit().putString("eq_preset", "Custom").apply()
            }
            return
        }
        _currentPreset.value = preset.name
        prefs.edit().putString("eq_preset", preset.name).apply()
        setBandGains(preset.bandGainsDb)
        setBassBoost(preset.bassBoost)
        setVirtualizer(preset.virtualizer)
    }

    fun setBandGain(bandIndex: Int, gainDb: Int) {
        if (bandIndex !in 0 until BAND_COUNT) return
        if (!_isEnabled.value) setEnabled(true)
        val clamped = gainDb.coerceIn(-12, 12)
        val updated = _bandGainsDb.value.toMutableList()
        while (updated.size < BAND_COUNT) updated.add(0)
        updated[bandIndex] = clamped
        _bandGainsDb.value = updated
        _currentPreset.value = "Custom"

        saveBandGains(updated)
        prefs.edit().putString("eq_preset", "Custom").apply()
        applyAllBandsToEffects()
    }

    fun setBandGains(gains: List<Int>) {
        val normalized = (0 until BAND_COUNT).map { idx -> gains.getOrElse(idx) { 0 }.coerceIn(-12, 12) }
        _bandGainsDb.value = normalized
        saveBandGains(normalized)
        applyAllBandsToEffects()
    }

    fun setBassBoost(strength: Int) {
        if (!_isEnabled.value) setEnabled(true)
        val clamped = strength.coerceIn(0, 1000)
        _bassBoostStrength.value = clamped
        prefs.edit().putInt("eq_bass_boost", clamped).apply()
        try {
            hwBassBoost?.apply {
                if (strengthSupported) {
                    setStrength(clamped.toShort())
                }
                enabled = _isEnabled.value && clamped > 0
            }
        } catch (e: Throwable) {
            Log.w(TAG, "Error setting bass boost", e)
        }
    }

    fun setVirtualizer(strength: Int) {
        if (!_isEnabled.value) setEnabled(true)
        val clamped = strength.coerceIn(0, 1000)
        _virtualizerStrength.value = clamped
        prefs.edit().putInt("eq_virtualizer", clamped).apply()
        try {
            hwVirtualizer?.apply {
                if (strengthSupported) {
                    setStrength(clamped.toShort())
                }
                enabled = _isEnabled.value && clamped > 0
            }
        } catch (e: Throwable) {
            Log.w(TAG, "Error setting virtualizer", e)
        }
    }

    fun resetToFlat() {
        selectPreset("Flat")
    }

    private fun applyAllBandsToEffects() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P && hwDynamicsProcessing != null) {
            applyBandsToDynamicsProcessing()
        } else {
            applyBandsToHardwareEqualizer()
        }
    }

    @RequiresApi(Build.VERSION_CODES.P)
    private fun applyBandsToDynamicsProcessing() {
        val dp = hwDynamicsProcessing ?: return
        try {
            val eq = DynamicsProcessing.Eq(true, true, BAND_COUNT)
            for (i in 0 until BAND_COUNT) {
                val gainDb = _bandGainsDb.value.getOrElse(i) { 0 }.toFloat()
                eq.setBand(i, DynamicsProcessing.EqBand(true, BAND_CUTOFFS_HZ[i], gainDb))
            }
            dp.setPreEqAllChannelsTo(eq)
        } catch (e: Throwable) {
            Log.w(TAG, "Error applying 7-band gains to DynamicsProcessing", e)
        }
    }

    private fun applyBandsToHardwareEqualizer() {
        val eq = hwEqualizer ?: return
        try {
            val numBands = eq.numberOfBands.toInt().coerceAtLeast(1)
            val minMb = eq.bandLevelRange?.get(0)?.toInt() ?: -1200
            val maxMb = eq.bandLevelRange?.get(1)?.toInt() ?: 1200
            val gains = _bandGainsDb.value

            for (i in 0 until numBands) {
                val pos = if (numBands == 1) 0f else (i.toFloat() / (numBands - 1)) * (BAND_COUNT - 1)
                val lowIdx = floor(pos).toInt().coerceIn(0, BAND_COUNT - 1)
                val highIdx = ceil(pos).toInt().coerceIn(0, BAND_COUNT - 1)
                val fraction = pos - lowIdx
                val lowDb = gains.getOrElse(lowIdx) { 0 }
                val highDb = gains.getOrElse(highIdx) { 0 }
                val interpDb = (lowDb + (highDb - lowDb) * fraction).roundToInt()
                val mb = (interpDb * 100).coerceIn(minMb, maxMb).toShort()
                eq.setBandLevel(i.toShort(), mb)
            }
        } catch (e: Throwable) {
            Log.w(TAG, "Error applying interpolated bands to hardware equalizer", e)
        }
    }

    private fun loadInitialPreset(): String {
        val saved = prefs.getString("eq_preset", "Flat") ?: "Flat"
        return when {
            saved.equals("Custom", ignoreCase = true) -> "Custom"
            PRESETS.any { it.name.equals(saved, ignoreCase = true) } ->
                PRESETS.first { it.name.equals(saved, ignoreCase = true) }.name
            saved.equals("Vocal Boost", ignoreCase = true) -> "Vocal"
            else -> "Flat"
        }
    }

    private fun loadBandGains(): List<Int> {
        val presetName = loadInitialPreset()
        val hasSevenBandSaved = (0 until BAND_COUNT).any { prefs.contains("eq_band7_$it") }
        if (!hasSevenBandSaved) {
            val preset = PRESETS.firstOrNull { it.name.equals(presetName, ignoreCase = true) }
            if (preset != null) return preset.bandGainsDb
        }
        return (0 until BAND_COUNT).map { idx ->
            prefs.getInt("eq_band7_$idx", 0).coerceIn(-12, 12)
        }
    }

    private fun saveBandGains(gains: List<Int>) {
        val editor = prefs.edit()
        gains.take(BAND_COUNT).forEachIndexed { index, gain ->
            editor.putInt("eq_band7_$index", gain)
        }
        editor.apply()
    }

    fun releaseEffects() {
        try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                hwDynamicsProcessing?.release()
            }
        } catch (_: Throwable) {}
        try {
            hwEqualizer?.release()
        } catch (_: Throwable) {}
        try {
            hwBassBoost?.release()
        } catch (_: Throwable) {}
        try {
            hwVirtualizer?.release()
        } catch (_: Throwable) {}
        hwDynamicsProcessing = null
        hwEqualizer = null
        hwBassBoost = null
        hwVirtualizer = null
    }
}
