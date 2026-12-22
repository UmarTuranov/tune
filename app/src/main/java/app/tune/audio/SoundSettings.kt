package app.tune.audio

import android.content.Context
import androidx.compose.runtime.Immutable
import app.tune.analytics.Analytics
import kotlin.math.roundToInt
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update

/**------------------------------------------------------------------------------------------------
 * Bands & presets
 *-----------------------------------------------------------------------------------------------*/

object EqualizerBands {
    val frequencies = listOf(60f, 230f, 910f, 3_600f, 14_000f)
    val labels = listOf("60 Гц", "230 Гц", "910 Гц", "3,6 кГц", "14 кГц")
    const val MAX_GAIN_DB = 12f
    const val STEP_DB = 0.5f
    val flat: List<Float> = List(frequencies.size) { 0f }
}

enum class EqualizerPreset(val title: String, val gains: List<Float>) {
    FLAT("Без изменений", EqualizerBands.flat),
    BASS("Больше баса", listOf(6f, 4f, 0f, 0f, 1f)),
    VOCAL("Вокал", listOf(-2f, -1f, 3f, 4f, 1f)),
    ROCK("Рок", listOf(4f, 2f, -1f, 2f, 4f)),
    ELECTRONIC("Электроника", listOf(5f, 3f, 0f, 2f, 4f)),
    ACOUSTIC("Акустика", listOf(3f, 1f, 1f, 2f, 2f)),
    QUIET_BASS("Меньше баса", listOf(-5f, -3f, 0f, 0f, 0f))
}

@Immutable
data class EqualizerState(
    val enabled: Boolean = false,
    val gains: List<Float> = EqualizerBands.flat
) {
    val isFlat: Boolean
        get() = gains.all { it == 0f }

    /** The preset these gains match exactly, so the chip lights up again after manual tweaks back. */
    val preset: EqualizerPreset?
        get() = EqualizerPreset.entries.firstOrNull { it.gains == gains }
}

/**------------------------------------------------------------------------------------------------
 * Settings
 *-----------------------------------------------------------------------------------------------*/

/**
 * Equalizer and crossfade, shared by the UI and [app.tune.player.PlaybackService].
 * Both run in one process, so the service reads these flows directly.
 */
class SoundSettings(context: Context) {

    private val prefs = context.getSharedPreferences("sound", Context.MODE_PRIVATE)

    private val _equalizer = MutableStateFlow(
        EqualizerState(
            enabled = prefs.getBoolean(KEY_ENABLED, false),
            gains = prefs.getString(KEY_GAINS, null)?.parseGains() ?: EqualizerBands.flat
        )
    )
    val equalizer: StateFlow<EqualizerState> = _equalizer.asStateFlow()

    private val _crossfadeSeconds = MutableStateFlow(prefs.getInt(KEY_CROSSFADE, 0))
    val crossfadeSeconds: StateFlow<Int> = _crossfadeSeconds.asStateFlow()

    fun setEqualizerEnabled(enabled: Boolean) = updateEqualizer { copy(enabled = enabled) }

    /** Moving a band turns the equalizer on: that is clearly what the user wants. */
    fun setGain(band: Int, gainDb: Float) = updateEqualizer {
        val stepped = ((gainDb / EqualizerBands.STEP_DB).roundToInt() * EqualizerBands.STEP_DB)
            .coerceIn(-EqualizerBands.MAX_GAIN_DB, EqualizerBands.MAX_GAIN_DB)
        copy(enabled = true, gains = gains.toMutableList().also { it[band] = stepped })
    }

    fun applyPreset(preset: EqualizerPreset) {
        Analytics.equalizerPreset(preset.name.lowercase())
        updateEqualizer { copy(enabled = true, gains = preset.gains) }
    }

    fun setCrossfadeSeconds(seconds: Int) {
        _crossfadeSeconds.value = seconds
        prefs.edit().putInt(KEY_CROSSFADE, seconds).apply()
        reportSettings()
    }

    private fun updateEqualizer(transform: EqualizerState.() -> EqualizerState) {
        _equalizer.update(transform)
        val state = _equalizer.value
        prefs.edit()
            .putBoolean(KEY_ENABLED, state.enabled)
            .putString(KEY_GAINS, state.gains.joinToString(","))
            .apply()
        reportSettings()
    }

    private fun reportSettings() {
        Analytics.soundSettings(_equalizer.value.enabled, _crossfadeSeconds.value)
    }

    private fun String.parseGains(): List<Float>? =
        split(",").mapNotNull { it.toFloatOrNull() }.takeIf { it.size == EqualizerBands.frequencies.size }

    private companion object {
        const val KEY_ENABLED = "eq_enabled"
        const val KEY_GAINS = "eq_gains"
        const val KEY_CROSSFADE = "crossfade_seconds"
    }
}
