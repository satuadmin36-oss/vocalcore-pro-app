package com.vocalcore.console.audio

import android.content.Context
import android.media.MediaCodec
import android.media.MediaExtractor
import android.media.MediaFormat
import android.net.Uri
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.nio.ByteOrder
import kotlin.math.PI
import kotlin.math.exp
import kotlin.math.sin
import kotlin.random.Random

object AudioDecoderHelper {
    private const val TARGET_SR = 48000
    private const val MAX_DECODE_SECONDS = 90

    suspend fun decodeUriToStereo48k(context: Context, uri: Uri): Pair<FloatArray, Int> =
        withContext(Dispatchers.IO) {
            val extractor = MediaExtractor()
            extractor.setDataSource(context, uri, null)

            var audioTrackIndex = -1
            var format: MediaFormat? = null
            for (i in 0 until extractor.trackCount) {
                val f = extractor.getTrackFormat(i)
                val mime = f.getString(MediaFormat.KEY_MIME) ?: ""
                if (mime.startsWith("audio/")) {
                    audioTrackIndex = i
                    format = f
                    break
                }
            }
            require(audioTrackIndex >= 0 && format != null) { "No audio track found in selected file" }

            extractor.selectTrack(audioTrackIndex)
            val mime = format.getString(MediaFormat.KEY_MIME)!!
            val srcRate = format.getInteger(MediaFormat.KEY_SAMPLE_RATE)
            val srcChannels = format.getInteger(MediaFormat.KEY_CHANNEL_COUNT).coerceAtLeast(1)

            val codec = MediaCodec.createDecoderByType(mime)
            codec.configure(format, null, null, 0)
            codec.start()

            val maxSourceSamples = srcRate * MAX_DECODE_SECONDS * srcChannels
            val pcmCollector = ArrayList<Float>(srcRate * 4 * srcChannels)
            val bufferInfo = MediaCodec.BufferInfo()
            var inputDone = false
            var outputDone = false

            while (!outputDone && pcmCollector.size < maxSourceSamples) {
                if (!inputDone) {
                    val inIdx = codec.dequeueInputBuffer(10_000)
                    if (inIdx >= 0) {
                        val inBuf = codec.getInputBuffer(inIdx)!!
                        val sampleSize = extractor.readSampleData(inBuf, 0)
                        if (sampleSize < 0) {
                            codec.queueInputBuffer(inIdx, 0, 0, 0L, MediaCodec.BUFFER_FLAG_END_OF_STREAM)
                            inputDone = true
                        } else {
                            codec.queueInputBuffer(inIdx, 0, sampleSize, extractor.sampleTime, 0)
                            extractor.advance()
                        }
                    }
                }

                val outIdx = codec.dequeueOutputBuffer(bufferInfo, 10_000)
                if (outIdx >= 0) {
                    val outBuf = codec.getOutputBuffer(outIdx)
                    if (outBuf != null && bufferInfo.size > 0) {
                        outBuf.position(bufferInfo.offset)
                        outBuf.limit(bufferInfo.offset + bufferInfo.size)
                        val shortBuf = outBuf.order(ByteOrder.LITTLE_ENDIAN).asShortBuffer()
                        while (shortBuf.hasRemaining()) {
                            pcmCollector.add(shortBuf.get() / 32768f)
                        }
                    }
                    codec.releaseOutputBuffer(outIdx, false)
                    if ((bufferInfo.flags and MediaCodec.BUFFER_FLAG_END_OF_STREAM) != 0) {
                        outputDone = true
                    }
                }
            }

            codec.stop()
            codec.release()
            extractor.release()

            val srcFrames = pcmCollector.size / srcChannels
            val dstFrames = ((srcFrames.toDouble() * TARGET_SR) / srcRate).toInt().coerceAtLeast(1)
            val outStereo = FloatArray(dstFrames * 2)

            for (i in 0 until dstFrames) {
                val srcPos = (i.toDouble() * srcRate) / TARGET_SR
                val i0 = srcPos.toInt().coerceIn(0, (srcFrames - 1).coerceAtLeast(0))
                val i1 = (i0 + 1).coerceIn(0, (srcFrames - 1).coerceAtLeast(0))
                val frac = (srcPos - i0).toFloat()

                val l0 = pcmCollector[i0 * srcChannels]
                val l1 = pcmCollector[i1 * srcChannels]
                val r0 = if (srcChannels > 1) pcmCollector[i0 * srcChannels + 1] else l0
                val r1 = if (srcChannels > 1) pcmCollector[i1 * srcChannels + 1] else l1

                outStereo[i * 2] = l0 + (l1 - l0) * frac
                outStereo[i * 2 + 1] = r0 + (r1 - r0) * frac
            }

            Pair(outStereo, dstFrames)
        }

    /**
     * Synthesizes built-in studio stingers & warm BGM talk loop at 48kHz stereo so every pad
     * is immediately functional prior to custom MP3/WAV imports.
     */
    fun generateDefaultPadAudio(padIndex: Int): Pair<FloatArray, Int> {
        val sr = TARGET_SR
        return when (padIndex) {
            0 -> { // Airhorn / Broadcast Hype Chord
                val frames = (sr * 0.9f).toInt()
                val buf = FloatArray(frames * 2)
                for (i in 0 until frames) {
                    val t = i.toFloat() / sr
                    val env = if (t < 0.02f) t / 0.02f else exp(-(t - 0.02f) * 3.2f)
                    val s = (sin(2 * PI * 370 * t) + 0.8 * sin(2 * PI * 466.16 * t) + 0.6 * sin(2 * PI * 554.37 * t)).toFloat() * 0.22f * env
                    buf[i * 2] = s
                    buf[i * 2 + 1] = s
                }
                buf to frames
            }
            1 -> { // Applause / Crowd Shimmer
                val frames = (sr * 1.8f).toInt()
                val buf = FloatArray(frames * 2)
                val rng = Random(101)
                var lpL = 0f
                var lpR = 0f
                for (i in 0 until frames) {
                    val t = i.toFloat() / sr
                    val env = sin(PI * (t / 1.8f)).toFloat()
                    val nL = (rng.nextFloat() * 2f - 1f) * 0.35f
                    val nR = (rng.nextFloat() * 2f - 1f) * 0.35f
                    lpL += 0.18f * (nL - lpL)
                    lpR += 0.18f * (nR - lpR)
                    buf[i * 2] = lpL * env
                    buf[i * 2 + 1] = lpR * env
                }
                buf to frames
            }
            2 -> { // Crisp Rimshot / Joke Punch
                val frames = (sr * 0.65f).toInt()
                val buf = FloatArray(frames * 2)
                val rng = Random(202)
                for (i in 0 until frames) {
                    val t = i.toFloat() / sr
                    val hit1 = if (t < 0.18f) exp(-t * 32f) * (sin(2 * PI * 420 * t).toFloat() + (rng.nextFloat() * 2f - 1f) * 0.4f) else 0f
                    val hit2 = if (t > 0.22f) exp(-(t - 0.22f) * 28f) * sin(2 * PI * 680 * (t - 0.22f)).toFloat() else 0f
                    val s = (hit1 + hit2) * 0.42f
                    buf[i * 2] = s
                    buf[i * 2 + 1] = s
                }
                buf to frames
            }
            3 -> { // Chime / Donation Alert
                val frames = (sr * 1.2f).toInt()
                val buf = FloatArray(frames * 2)
                for (i in 0 until frames) {
                    val t = i.toFloat() / sr
                    val note1 = exp(-t * 4.5f) * sin(2 * PI * 880 * t).toFloat()
                    val note2 = if (t > 0.16f) exp(-(t - 0.16f) * 4.0f) * sin(2 * PI * 1318.51 * (t - 0.16f)).toFloat() else 0f
                    buf[i * 2] = (note1 + note2 * 0.8f) * 0.28f
                    buf[i * 2 + 1] = (note1 * 0.8f + note2) * 0.28f
                }
                buf to frames
            }
            4 -> { // Sub Drop / Beat Impact
                val frames = (sr * 1.1f).toInt()
                val buf = FloatArray(frames * 2)
                var phase = 0.0
                for (i in 0 until frames) {
                    val t = i.toFloat() / sr
                    val freq = 140.0 * exp(-t * 2.8) + 38.0
                    phase += 2.0 * PI * freq / sr
                    val env = exp(-t * 2.4f)
                    val s = sin(phase).toFloat() * env * 0.48f
                    buf[i * 2] = s
                    buf[i * 2 + 1] = s
                }
                buf to frames
            }
            5 -> { // Warm Lo-Fi Talk BGM Loop (4.0s seamless loop)
                val frames = sr * 4
                val buf = FloatArray(frames * 2)
                val chords = arrayOf(261.63f, 329.63f, 392.0f, 493.88f)
                for (i in 0 until frames) {
                    val t = i.toFloat() / sr
                    val loopEnv = (0.5f - 0.5f * kotlin.math.cos(2.0 * PI * t / 4.0).toFloat()).coerceIn(0.35f, 1.0f)
                    var sumL = 0f
                    var sumR = 0f
                    for (c in chords.indices) {
                        val f = chords[c]
                        sumL += sin(2 * PI * f * t).toFloat()
                        sumR += sin(2 * PI * (f * 1.003f) * t).toFloat()
                    }
                    buf[i * 2] = sumL * 0.055f * loopEnv
                    buf[i * 2 + 1] = sumR * 0.055f * loopEnv
                }
                buf to frames
            }
            6 -> { // Karaoke Countdown Beep
                val frames = (sr * 0.9f).toInt()
                val buf = FloatArray(frames * 2)
                for (i in 0 until frames) {
                    val t = i.toFloat() / sr
                    val gate = if ((t % 0.30f) < 0.12f) 1f else 0f
                    val freq = if (t > 0.60f) 1046.5f else 523.25f
                    val s = sin(2 * PI * freq * t).toFloat() * gate * 0.25f
                    buf[i * 2] = s
                    buf[i * 2 + 1] = s
                }
                buf to frames
            }
            else -> { // Outro Swell Pad
                val frames = (sr * 2.0f).toInt()
                val buf = FloatArray(frames * 2)
                for (i in 0 until frames) {
                    val t = i.toFloat() / sr
                    val env = sin(PI * (t / 2.0f)).toFloat()
                    val sL = (sin(2 * PI * 220 * t) + 0.7 * sin(2 * PI * 329.63 * t) + 0.5 * sin(2 * PI * 440 * t)).toFloat() * 0.14f * env
                    val sR = (sin(2 * PI * 220.6 * t) + 0.7 * sin(2 * PI * 330.2 * t) + 0.5 * sin(2 * PI * 441.0 * t)).toFloat() * 0.14f * env
                    buf[i * 2] = sL
                    buf[i * 2 + 1] = sR
                }
                buf to frames
            }
        }
    }
}
