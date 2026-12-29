package id.local.tubeflow.core

import androidx.media3.common.C
import androidx.media3.common.audio.AudioProcessor.AudioFormat
import androidx.media3.common.audio.AudioProcessor.StreamMetadata
import androidx.media3.common.audio.BaseAudioProcessor
import androidx.media3.common.util.UnstableApi
import java.nio.ByteBuffer
import java.nio.ByteOrder
import kotlin.math.abs
import kotlin.math.exp
import kotlin.math.max
import kotlin.math.roundToInt

@androidx.annotation.OptIn(UnstableApi::class)
class VideoVolumeProcessor(db: Int, private val onSupport: (Boolean) -> Unit = {}) : BaseAudioProcessor() {
    private val gain = VideoVolumePolicy.gain(db)

    override fun onConfigure(inputAudioFormat: AudioFormat): AudioFormat {
        val supported = inputAudioFormat.encoding == C.ENCODING_PCM_16BIT || inputAudioFormat.encoding == C.ENCODING_PCM_FLOAT
        onSupport(supported)
        envelope = 0f
        return if (supported && gain > 1f) inputAudioFormat else AudioFormat.NOT_SET
    }

    /** Puncak sinyal terakhir; turun perlahan supaya penguat pulih tanpa terdengar melompat. */
    private var envelope = 0f

    override fun onFlush(streamMetadata: StreamMetadata) {
        envelope = 0f
    }

    override fun queueInput(inputBuffer: ByteBuffer) {
        val output = replaceOutputBuffer(inputBuffer.remaining())
        inputBuffer.order(ByteOrder.nativeOrder())
        // Konstanta pelepasan sekitar 250 ms; sampel antar-kanal berselang-seling.
        val release = exp(-1.0 / (0.25 * inputAudioFormat.sampleRate * inputAudioFormat.channelCount)).toFloat()
        if (inputAudioFormat.encoding == C.ENCODING_PCM_FLOAT) {
            while (inputBuffer.remaining() >= 4) output.putFloat(process(inputBuffer.float, release))
        } else {
            while (inputBuffer.remaining() >= 2) {
                val sample = inputBuffer.short / 32768f
                val amplified = (process(sample, release) * 32768f).roundToInt().coerceIn(-32768, 32767)
                output.putShort(amplified.toShort())
            }
        }
        output.flip()
    }

    private fun process(sample: Float, release: Float): Float {
        if (!sample.isFinite()) return 0f
        val bounded = sample.coerceIn(-2f, 2f)
        envelope = max(abs(bounded), envelope * release)
        return VideoVolumePolicy.amplify(bounded, VideoVolumePolicy.limitedGain(envelope, gain))
    }
}
