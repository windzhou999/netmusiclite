package com.netmusiclite.data

import androidx.media3.common.C
import androidx.media3.common.audio.AudioProcessor
import androidx.media3.common.audio.BaseAudioProcessor
import androidx.media3.common.util.UnstableApi
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.util.concurrent.atomic.AtomicBoolean
import kotlin.math.abs
import kotlin.math.exp
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sqrt

@UnstableApi
class LoudnessAudioProcessor : BaseAudioProcessor() {
    private val enabled = AtomicBoolean(false)
    private val resetRequested = AtomicBoolean(false)

    private var sampleRate = 0
    private var channelCount = 0
    private var frameSamples = FloatArray(0)

    // ---- 探针（本曲整体响度分析）----
    private var probeFrames = 0
    private var probeSquareSum = 0.0
    private var probePeak = 0f
    private var probeDone = false
    private var probeMinFrames = 1
    private var probeMaxFrames = 1

    // ---- 增益 ----
     
    private var lockedGain = 1f
     
    private var peakCap = 1f
    private var smoothedGain = 1f
    private var attackBlend = 0f
    private var releaseBlend = 0f

    private var framePeak = 0f

    fun setEnabled(value: Boolean) {
        enabled.set(value)
    }

     
    fun resetForNewTrack() {
        resetRequested.set(true)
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
        return inputAudioFormat
    }

    override fun queueInput(inputBuffer: ByteBuffer) {
        if (!inputBuffer.hasRemaining()) {
            replaceOutputBuffer(0).flip()
            return
        }

        if (resetRequested.getAndSet(false)) applyTrackReset()

        val format = inputAudioFormat
        val bytesPerFrame = format.bytesPerFrame
        val byteCount = inputBuffer.remaining()
        val output = replaceOutputBuffer(byteCount).order(ByteOrder.nativeOrder())
        val rawInput = inputBuffer.duplicate().order(ByteOrder.nativeOrder())

        // PCM buffers should be frame-aligned. Preserve unusual trailing bytes unchanged.
        if (bytesPerFrame <= 0 || byteCount % bytesPerFrame != 0) {
            output.put(rawInput)
            output.flip()
            inputBuffer.position(inputBuffer.limit())
            return
        }

        val sampleInput = inputBuffer.duplicate().order(ByteOrder.nativeOrder())
        val frameCount = byteCount / bytesPerFrame
        
        // drain 到 1f 再切纯直通；切歌/开关切换也不硬置增益——波形连续即无 pop。
        val nowEnabled = enabled.get()
        if (!nowEnabled) lockedGain = 1f
        val shouldApplyGain = nowEnabled || abs(smoothedGain - 1f) > DRAIN_EPS

        if (shouldApplyGain) {
            repeat(frameCount) {
                val frameSquareSum = readFrame(sampleInput)
                probe(frameSquareSum)
                val gain = smoothGainOneFrame(nowEnabled)
                for (channel in 0 until channelCount) {
                    val limited = (frameSamples[channel] * gain).coerceIn(-CEILING, CEILING)
                    writeSample(output, limited, format.encoding)
                }
            }
            output.flip()
        } else {
            // Bit-for-bit transparent while still probing the current track's level,
            // so enabling normalization does not need to scan/download the track.
            repeat(frameCount) {
                val frameSquareSum = readFrame(sampleInput)
                probe(frameSquareSum)
            }
            output.put(rawInput)
            output.flip()
        }
        inputBuffer.position(inputBuffer.limit())
    }

    private fun readFrame(input: ByteBuffer): Double {
        var squareSum = 0.0
        for (channel in 0 until channelCount) {
            val sample = when (inputAudioFormat.encoding) {
                C.ENCODING_PCM_16BIT -> input.short / 32768f
                C.ENCODING_PCM_FLOAT -> input.float
                else -> 0f
            }
            val finite = if (sample.isFinite()) sample else 0f
            frameSamples[channel] = finite
            val a = if (finite < 0f) -finite else finite
            if (a > framePeak) framePeak = a
            squareSum += finite.toDouble() * finite.toDouble()
        }
        return squareSum
    }

    

    private fun probe(frameSquareSum: Double) {
        if (framePeak > probePeak) probePeak = framePeak
        framePeak = 0f
        if (probeDone) return

        probeSquareSum += frameSquareSum
        probeFrames++
        if (probeFrames < probeMinFrames) return

        val rms = sqrt(probeSquareSum / (probeFrames.toDouble() * channelCount)).toFloat()
        // 静音（或只有底噪）时不下结论：等真正有素材再锁
        if (rms < SILENCE_FLOOR && probeFrames < probeMaxFrames) return

        lockedGain = if (rms < SILENCE_FLOOR) 1f else {
            val rmsGain = (TARGET_RMS / rms).coerceIn(MIN_GAIN, MAX_GAIN)
            val peakGain = if (probePeak > 0.0005f) CEILING / probePeak else MAX_GAIN
            min(rmsGain, peakGain)
        }
        probeDone = true
    }

    

    private fun smoothGainOneFrame(nowEnabled: Boolean): Float {
        if (!nowEnabled) {
            val blend = if (1f < smoothedGain) attackBlend else releaseBlend
            smoothedGain += (1f - smoothedGain) * blend
            return smoothedGain
        }
        if (probePeak > 0.0005f) {
            val cap = CEILING / probePeak
            if (cap < peakCap) peakCap = cap
        }
        val target = min(lockedGain, peakCap).coerceIn(MIN_GAIN, MAX_GAIN)
        val blend = if (target < smoothedGain) attackBlend else releaseBlend
        smoothedGain += (target - smoothedGain) * blend
        return smoothedGain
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

     
    private fun applyTrackReset() {
        probeFrames = 0
        probeSquareSum = 0.0
        probePeak = 0f
        probeDone = false
        framePeak = 0f
        peakCap = MAX_GAIN
    }

    override fun onFlush() {
        sampleRate = inputAudioFormat.sampleRate
        channelCount = inputAudioFormat.channelCount
        probeMinFrames = max(1, (sampleRate * PROBE_MIN_SECONDS).toInt())
        probeMaxFrames = max(probeMinFrames, (sampleRate * PROBE_MAX_SECONDS).toInt())
        attackBlend = (1.0 - exp(-1.0 / (ATTACK_SECONDS * sampleRate))).toFloat()
        releaseBlend = (1.0 - exp(-1.0 / (RELEASE_SECONDS * sampleRate))).toFloat()
        frameSamples = FloatArray(channelCount.coerceAtLeast(0))
        resetRequested.set(false)
        applyTrackReset()
    }

    override fun onReset() {
        sampleRate = 0
        channelCount = 0
        probeMinFrames = 1
        probeMaxFrames = 1
        attackBlend = 0f
        releaseBlend = 0f
        frameSamples = FloatArray(0)
        applyTrackReset()
    }

    private companion object {
         
        const val PROBE_MIN_SECONDS = 3.0
         
        const val PROBE_MAX_SECONDS = 12.0
        const val TARGET_RMS = 0.12589254f // -18 dBFS
        const val SILENCE_FLOOR = 0.001f // -60 dBFS
        const val MIN_GAIN = 0.25f
        const val MAX_GAIN = 1.5f // 原为 2f：+6dB 放大直接把无损瞬态顶进削波（失真来源），收紧到 +3.5dB
        const val CEILING = 0.89125094f // -1 dBFS
        const val DRAIN_EPS = 0.01f // 增益平滑收敛阈值：偏离 1f 小于此值即切纯直通（波形无感）
         
        const val ATTACK_SECONDS = 0.6
        const val RELEASE_SECONDS = 0.9
    }
}
