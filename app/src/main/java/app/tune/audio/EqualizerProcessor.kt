package app.tune.audio

import androidx.annotation.OptIn
import androidx.media3.common.C
import androidx.media3.common.audio.AudioProcessor
import androidx.media3.common.audio.AudioProcessor.UnhandledAudioFormatException
import androidx.media3.common.audio.BaseAudioProcessor
import androidx.media3.common.util.UnstableApi
import kotlinx.coroutines.flow.StateFlow
import java.nio.ByteBuffer
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.pow
import kotlin.math.sin

private const val BAND_Q = 1.1f
private const val MAX_BAND_FREQUENCY_SHARE = 0.45f
private const val HEADROOM_SHARE = 0.6f
private const val PCM_SCALE = 32_768f

/**
 * Five-band equalizer inside ExoPlayer's audio pipeline. Our own DSP rather than
 * android.media.audiofx, so it sounds the same on every phone and survives
 * vendor sound effects that grab the audio session.
 */
@OptIn(UnstableApi::class)
class EqualizerProcessor(private val equalizer: StateFlow<EqualizerState>) : BaseAudioProcessor() {

    private var filters: List<PeakingFilter> = emptyList()
    private var tunedGains: List<Float>? = null
    private var preamp = 1f

    override fun onConfigure(inputAudioFormat: AudioProcessor.AudioFormat): AudioProcessor.AudioFormat {
        if (inputAudioFormat.encoding != C.ENCODING_PCM_16BIT) throw UnhandledAudioFormatException(inputAudioFormat)
        return inputAudioFormat
    }

    override fun onFlush() {
        filters = EqualizerBands.frequencies.map { PeakingFilter(inputAudioFormat.channelCount) }
        tunedGains = null
    }

    override fun onReset() {
        filters = emptyList()
        tunedGains = null
    }

    override fun queueInput(inputBuffer: ByteBuffer) {
        val size = inputBuffer.remaining()
        if (size == 0) return
        val output = replaceOutputBuffer(size)
        val state = equalizer.value
        if (!state.enabled || state.isFlat || filters.isEmpty()) {
            output.put(inputBuffer)
        } else {
            if (state.gains != tunedGains) tune(state.gains)
            filter(inputBuffer, output)
        }
        output.flip()
    }

    private fun tune(gains: List<Float>) {
        val sampleRate = inputAudioFormat.sampleRate.toFloat()
        filters.forEachIndexed { band, filter ->
            val frequency = EqualizerBands.frequencies[band]
            val gain = if (frequency < sampleRate * MAX_BAND_FREQUENCY_SHARE) gains[band] else 0f
            filter.tune(frequency, gain, sampleRate)
        }
        // Lower everything a bit before boosting, or loud songs clip.
        val maxBoost = gains.max().coerceAtLeast(0f)
        preamp = decibelsToGain(-maxBoost * HEADROOM_SHARE)
        tunedGains = gains
    }

    private fun filter(input: ByteBuffer, output: ByteBuffer) {
        val channels = inputAudioFormat.channelCount
        val frames = input.remaining() / (2 * channels)
        repeat(frames) {
            for (channel in 0 until channels) {
                var sample = input.getShort() / PCM_SCALE * preamp
                for (filter in filters) sample = filter.process(sample, channel)
                output.putShort((sample * PCM_SCALE).coerceIn(-PCM_SCALE, PCM_SCALE - 1).toInt().toShort())
            }
        }
    }
}

/** RBJ cookbook peaking biquad in transposed direct form II, with state per channel. */
private class PeakingFilter(channels: Int) {

    private var b0 = 1f
    private var b1 = 0f
    private var b2 = 0f
    private var a1 = 0f
    private var a2 = 0f
    private val z1 = FloatArray(channels)
    private val z2 = FloatArray(channels)

    fun tune(frequency: Float, gainDb: Float, sampleRate: Float) {
        val amplitude = 10f.pow(gainDb / 40f)
        val omega = 2f * PI.toFloat() * frequency / sampleRate
        val alpha = sin(omega) / (2f * BAND_Q)
        val cosine = cos(omega)
        val a0 = 1f + alpha / amplitude
        b0 = (1f + alpha * amplitude) / a0
        b1 = -2f * cosine / a0
        b2 = (1f - alpha * amplitude) / a0
        a1 = -2f * cosine / a0
        a2 = (1f - alpha / amplitude) / a0
    }

    fun process(x: Float, channel: Int): Float {
        val y = b0 * x + z1[channel]
        z1[channel] = b1 * x - a1 * y + z2[channel]
        z2[channel] = b2 * x - a2 * y
        return y
    }
}

private fun decibelsToGain(db: Float): Float = 10f.pow(db / 20f)
