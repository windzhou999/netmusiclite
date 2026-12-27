package com.netmusiclite.data

import androidx.media3.common.C
import androidx.media3.common.audio.AudioProcessor
import androidx.media3.common.audio.BaseAudioProcessor
import androidx.media3.common.util.UnstableApi
import java.nio.ByteBuffer
import java.nio.ByteOrder
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.pow
import kotlin.math.sin

@UnstableApi
class EqualizerAudioProcessor : BaseAudioProcessor() {
    @Volatile
    private var requestedDb = IntArray(BAND_COUNT)

    private val currentDb = FloatArray(BAND_COUNT)
    private val b0 = FloatArray(BAND_COUNT)
    private val b1 = FloatArray(BAND_COUNT)
    private val b2 = FloatArray(BAND_COUNT)
    private val a1 = FloatArray(BAND_COUNT)
    private val a2 = FloatArray(BAND_COUNT)
    private var state1 = FloatArray(0)
    private var state2 = FloatArray(0)

    private var sampleRate = 0
    private var channelCount = 0
    private var preamp = 1f
    private var frameSamples = FloatArray(0)

    internal fun setGains(db: IntArray) {
        val next = IntArray(BAND_COUNT)
        for (i in 0 until BAND_COUNT) {
            next[i] = (db.getOrNull(i) ?: 0).coerceIn(EqualizerPrefs.MIN_DB, EqualizerPrefs.MAX_DB)
        }
        requestedDb = next
    }

    override fun onConfigure(inputAudioFormat: AudioProcessor.AudioFormat): AudioProcessor.AudioFormat {
        val supported = inputAudioFormat.encoding == C.ENCODING_PCM_16BIT ||
            inputAudioFormat.encoding == C.ENCODING_PCM_FLOAT
        if (!supported || inputAudioFormat.sampleRate <= 0 || inputAudioFormat.channelCount <= 0) {
            return AudioProcessor.AudioFormat.NOT_SET
        }
        sampleRate = inputAudioFormat.sampleRate
        channelCount = inputAudioFormat.channelCount
        frameSamples = FloatArray(channelCount)
        state1 = FloatArray(BAND_COUNT * channelCount)
        state2 = FloatArray(BAND_COUNT * channelCount)
        return inputAudioFormat
    }

    override fun queueInput(inputBuffer: ByteBuffer) {
        if (!inputBuffer.hasRemaining()) {
            replaceOutputBuffer(0).flip()
            return
        }

        val format = inputAudioFormat
        val bytesPerFrame = format.bytesPerFrame
        val byteCount = inputBuffer.remaining()
        val rawInput = inputBuffer.duplicate().order(ByteOrder.nativeOrder())

        if (bytesPerFrame <= 0 || byteCount % bytesPerFrame != 0) {
            val output = replaceOutputBuffer(byteCount).order(ByteOrder.nativeOrder())
            output.put(rawInput)
            output.flip()
            inputBuffer.position(inputBuffer.limit())
            return
        }

        updateCoefficientsIfNeeded()
        if (!isProcessing()) {
            val output = replaceOutputBuffer(byteCount).order(ByteOrder.nativeOrder())
            output.put(rawInput)
            output.flip()
            inputBuffer.position(inputBuffer.limit())
            return
        }

        val sampleInput = inputBuffer.duplicate().order(ByteOrder.nativeOrder())
        val output = replaceOutputBuffer(byteCount).order(ByteOrder.nativeOrder())
        val frameCount = byteCount / bytesPerFrame

        repeat(frameCount) {
            for (channel in 0 until channelCount) {
                val sample = when (format.encoding) {
                    C.ENCODING_PCM_16BIT -> sampleInput.short / 32768f
                    C.ENCODING_PCM_FLOAT -> sampleInput.float
                    else -> 0f
                }
                frameSamples[channel] = if (sample.isFinite()) sample else 0f
            }

            for (band in 0 until BAND_COUNT) {
                if (abs(currentDb[band]) <= FLAT_EPSILON) continue
                for (channel in 0 until channelCount) {
                    val index = band * channelCount + channel
                    val x = frameSamples[channel]
                    val y = b0[band] * x + state1[index]
                    state1[index] = b1[band] * x - a1[band] * y + state2[index]
                    state2[index] = b2[band] * x - a2[band] * y
                    frameSamples[channel] = y
                }
            }

            for (channel in 0 until channelCount) {
                val limited = (frameSamples[channel] * preamp)
                    .coerceIn(-OUTPUT_CEILING, OUTPUT_CEILING)
                writeSample(output, limited, format.encoding)
            }
        }
        output.flip()
        inputBuffer.position(inputBuffer.limit())
    }

    private fun isProcessing(): Boolean {
        for (band in 0 until BAND_COUNT) {
            if (abs(currentDb[band]) > FLAT_EPSILON) return true
        }
        return false
    }

    private fun updateCoefficientsIfNeeded() {
        val target = requestedDb
        var changed = false
        for (band in 0 until BAND_COUNT) {
            val wanted = target[band].toFloat()
            val delta = wanted - currentDb[band]
            if (abs(delta) <= STABLE_EPSILON) {
                if (abs(currentDb[band]) <= FLAT_EPSILON) {
                    currentDb[band] = 0f
                    clearBandState(band)
                }
                continue
            }
            if (abs(delta) <= COEFFICIENT_SNAP_DB) {
                currentDb[band] = wanted
            } else {
                currentDb[band] += delta * GAIN_RAMP
            }
            changed = true
        }
        if (!changed) return

        var maxBoost = 0f
        for (band in 0 until BAND_COUNT) {
            if (currentDb[band] > maxBoost) maxBoost = currentDb[band]
            updateBand(band)
        }
        preamp = 10f.pow(-maxBoost / 20f)
        if (!isProcessing()) resetFilterState()
    }

    private fun updateBand(band: Int) {
        if (sampleRate <= 0) return
        val frequency = EqualizerPrefs.BAND_FREQUENCIES[band]
            .coerceAtMost((sampleRate * MAX_FREQUENCY_RATIO).toInt())
            .toDouble()
        val omega = 2.0 * PI * frequency / sampleRate
        val sinOmega = sin(omega)
        val cosOmega = cos(omega)
        val alpha = sinOmega / (2.0 * BAND_Q)
        val a = 10.0.pow(currentDb[band] / 40.0)
        val a0 = 1.0 + alpha / a
        b0[band] = ((1.0 + alpha * a) / a0).toFloat()
        b1[band] = (-2.0 * cosOmega / a0).toFloat()
        b2[band] = ((1.0 - alpha * a) / a0).toFloat()
        a1[band] = (-2.0 * cosOmega / a0).toFloat()
        a2[band] = ((1.0 - alpha / a) / a0).toFloat()
    }

    private fun writeSample(output: ByteBuffer, sample: Float, encoding: Int) {
        when (encoding) {
            C.ENCODING_PCM_16BIT -> {
                val pcm = (sample * 32768f).toInt().coerceIn(Short.MIN_VALUE.toInt(), Short.MAX_VALUE.toInt())
                output.putShort(pcm.toShort())
            }
            C.ENCODING_PCM_FLOAT -> output.putFloat(sample)
        }
    }

    private fun resetFilterState() {
        state1.fill(0f)
        state2.fill(0f)
    }

    private fun clearBandState(band: Int) {
        if (channelCount <= 0 || state1.isEmpty()) return
        val start = band * channelCount
        for (channel in 0 until channelCount) {
            state1[start + channel] = 0f
            state2[start + channel] = 0f
        }
    }

    override fun onFlush() {
        sampleRate = inputAudioFormat.sampleRate
        channelCount = inputAudioFormat.channelCount
        frameSamples = FloatArray(channelCount.coerceAtLeast(0))
        state1 = FloatArray(BAND_COUNT * channelCount.coerceAtLeast(0))
        state2 = FloatArray(BAND_COUNT * channelCount.coerceAtLeast(0))
        val target = requestedDb
        for (band in 0 until BAND_COUNT) currentDb[band] = target[band].toFloat()
        var maxBoost = 0f
        for (band in 0 until BAND_COUNT) {
            if (currentDb[band] > maxBoost) maxBoost = currentDb[band]
            updateBand(band)
        }
        preamp = 10f.pow(-maxBoost / 20f)
    }

    override fun onReset() {
        sampleRate = 0
        channelCount = 0
        frameSamples = FloatArray(0)
        state1 = FloatArray(0)
        state2 = FloatArray(0)
        currentDb.fill(0f)
        preamp = 1f
    }

    private companion object {
        const val BAND_COUNT = EqualizerPrefs.BAND_COUNT

         
        const val BAND_Q = 1.2
        const val GAIN_RAMP = 0.35f
        const val COEFFICIENT_SNAP_DB = 0.05f
        const val STABLE_EPSILON = 0.0001f
        const val FLAT_EPSILON = 0.01f
        const val MAX_FREQUENCY_RATIO = 0.45
        const val OUTPUT_CEILING = 0.98f

        // Preamp headroom is derived from the largest current boost; a flat curve stays bit-perfect.
    }
}
