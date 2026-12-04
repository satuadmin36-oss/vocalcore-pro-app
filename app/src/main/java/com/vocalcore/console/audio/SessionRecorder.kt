package com.vocalcore.console.audio

import android.content.Context
import android.media.MediaCodec
import android.media.MediaCodecInfo
import android.media.MediaFormat
import android.media.MediaMuxer
import android.os.Environment
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import java.io.BufferedOutputStream
import java.io.File
import java.io.FileOutputStream
import java.io.RandomAccessFile
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

enum class RecordingFormat(val ext: String, val label: String) {
    WAV_24BIT("wav", "24-bit WAV"),
    M4A_AAC("m4a", "AAC M4A")
}

data class RecordedSessionFile(
    val name: String,
    val path: String,
    val sizeBytes: Long,
    val formatLabel: String,
    val dateLabel: String
)

data class RecorderUiState(
    val isRecording: Boolean = false,
    val elapsedSeconds: Long = 0L,
    val selectedFormat: RecordingFormat = RecordingFormat.WAV_24BIT,
    val recordings: List<RecordedSessionFile> = emptyList(),
    val playingPath: String? = null
)

class SessionRecorder(
    private val context: Context,
    private val scope: CoroutineScope
) {
    private val _state = MutableStateFlow(RecorderUiState())
    val state: StateFlow<RecorderUiState> = _state.asStateFlow()

    private var writerJob: Job? = null
    private var timerJob: Job? = null

    init {
        refreshRecordings()
    }

    private fun recordingsDir(): File {
        val base = context.getExternalFilesDir(Environment.DIRECTORY_MUSIC) ?: context.filesDir
        return File(base, "VocalCoreRecordings").apply { mkdirs() }
    }

    fun setFormat(format: RecordingFormat) {
        if (_state.value.isRecording) return
        _state.value = _state.value.copy(selectedFormat = format)
    }

    fun toggleRecording() {
        if (_state.value.isRecording) {
            stopRecording()
        } else {
            startRecording()
        }
    }

    fun startRecording() {
        if (_state.value.isRecording) return
        val fmt = _state.value.selectedFormat
        val stamp = SimpleDateFormat("yyyyMMdd_HHmmss", Locale.US).format(Date())
        val outFile = File(recordingsDir(), "VocalCore_$stamp.${fmt.ext}")

        _state.value = _state.value.copy(isRecording = true, elapsedSeconds = 0L)
        NativeDspBridge.safeSetRecording(true)

        timerJob = scope.launch(Dispatchers.Default) {
            val startMs = System.currentTimeMillis()
            while (isActive && _state.value.isRecording) {
                delay(250L)
                val elapsed = (System.currentTimeMillis() - startMs) / 1000L
                _state.value = _state.value.copy(elapsedSeconds = elapsed)
            }
        }

        writerJob = scope.launch(Dispatchers.IO) {
            runCatching {
                if (fmt == RecordingFormat.WAV_24BIT) {
                    recordWav24Bit(outFile)
                } else {
                    recordM4aAac(outFile)
                }
            }
            refreshRecordings()
        }
    }

    fun stopRecording() {
        if (!_state.value.isRecording) return
        NativeDspBridge.safeSetRecording(false)
        _state.value = _state.value.copy(isRecording = false)
        timerJob?.cancel()
        timerJob = null
    }

    fun deleteRecording(path: String) {
        runCatching { File(path).takeIf { it.exists() }?.delete() }
        refreshRecordings()
    }

    fun refreshRecordings() {
        runCatching {
            val fmtDate = SimpleDateFormat("MMM dd, HH:mm", Locale.US)
            val files = recordingsDir().listFiles()
                ?.filter { it.isFile && (it.extension == "wav" || it.extension == "m4a") }
                ?.sortedByDescending { it.lastModified() }
                ?.map {
                    RecordedSessionFile(
                        name = it.name,
                        path = it.absolutePath,
                        sizeBytes = it.length(),
                        formatLabel = if (it.extension == "wav") "24-bit / 48kHz WAV" else "AAC 256kbps M4A",
                        dateLabel = fmtDate.format(Date(it.lastModified()))
                    )
                } ?: emptyList()
            _state.value = _state.value.copy(recordings = files)
        }
    }

    private suspend fun recordWav24Bit(file: File) {
        val floatBuf = FloatArray(8192)
        val byteBuf = ByteArray(8192 * 3)
        var totalDataBytes = 0L

        BufferedOutputStream(FileOutputStream(file), 65536).use { out ->
            // Write placeholder 44-byte WAV header
            out.write(ByteArray(44))

            while (_state.value.isRecording) {
                val count = NativeDspBridge.safeDrainRecordedAudio(floatBuf)
                if (count > 0) {
                    var bIdx = 0
                    for (i in 0 until count) {
                        val s = floatBuf[i].coerceIn(-1f, 1f)
                        val pcm24 = (s * 8388607f).toInt()
                        byteBuf[bIdx++] = (pcm24 and 0xFF).toByte()
                        byteBuf[bIdx++] = ((pcm24 ushr 8) and 0xFF).toByte()
                        byteBuf[bIdx++] = ((pcm24 ushr 16) and 0xFF).toByte()
                    }
                    out.write(byteBuf, 0, bIdx)
                    totalDataBytes += bIdx
                } else {
                    delay(8L)
                }
            }
            // Final drain
            while (true) {
                val count = NativeDspBridge.safeDrainRecordedAudio(floatBuf)
                if (count <= 0) break
                var bIdx = 0
                for (i in 0 until count) {
                    val s = floatBuf[i].coerceIn(-1f, 1f)
                    val pcm24 = (s * 8388607f).toInt()
                    byteBuf[bIdx++] = (pcm24 and 0xFF).toByte()
                    byteBuf[bIdx++] = ((pcm24 ushr 8) and 0xFF).toByte()
                    byteBuf[bIdx++] = ((pcm24 ushr 16) and 0xFF).toByte()
                }
                out.write(byteBuf, 0, bIdx)
                totalDataBytes += bIdx
            }
            out.flush()
        }

        // Patch 24-bit 48kHz Stereo WAV header
        RandomAccessFile(file, "rw").use { raf ->
            val header = ByteBuffer.allocate(44).order(ByteOrder.LITTLE_ENDIAN)
            val sampleRate = 48000
            val channels = 2
            val bitsPerSample = 24
            val byteRate = sampleRate * channels * (bitsPerSample / 8)
            val blockAlign = channels * (bitsPerSample / 8)

            header.put("RIFF".toByteArray(Charsets.US_ASCII))
            header.putInt((36L + totalDataBytes).toInt())
            header.put("WAVE".toByteArray(Charsets.US_ASCII))
            header.put("fmt ".toByteArray(Charsets.US_ASCII))
            header.putInt(16)
            header.putShort(1.toShort()) // PCM
            header.putShort(channels.toShort())
            header.putInt(sampleRate)
            header.putInt(byteRate)
            header.putShort(blockAlign.toShort())
            header.putShort(bitsPerSample.toShort())
            header.put("data".toByteArray(Charsets.US_ASCII))
            header.putInt(totalDataBytes.toInt())

            raf.seek(0)
            raf.write(header.array())
        }
    }

    private suspend fun recordM4aAac(file: File) {
        val sampleRate = 48000
        val channels = 2
        val format = MediaFormat.createAudioFormat(MediaFormat.MIMETYPE_AUDIO_AAC, sampleRate, channels).apply {
            setInteger(MediaFormat.KEY_AAC_PROFILE, MediaCodecInfo.CodecProfileLevel.AACObjectLC)
            setInteger(MediaFormat.KEY_BIT_RATE, 256_000)
            setInteger(MediaFormat.KEY_MAX_INPUT_SIZE, 32768)
        }

        val codec = MediaCodec.createEncoderByType(MediaFormat.MIMETYPE_AUDIO_AAC)
        codec.configure(format, null, null, MediaCodec.CONFIGURE_FLAG_ENCODE)
        codec.start()

        val muxer = MediaMuxer(file.absolutePath, MediaMuxer.OutputFormat.MUXER_OUTPUT_MPEG_4)
        var trackIndex = -1
        var muxerStarted = false
        val bufferInfo = MediaCodec.BufferInfo()
        val floatBuf = FloatArray(4096)
        var totalFramesWritten = 0L

        fun drainEncoder(endOfStream: Boolean) {
            if (endOfStream) {
                val inIdx = codec.dequeueInputBuffer(10_000)
                if (inIdx >= 0) {
                    codec.queueInputBuffer(inIdx, 0, 0, (totalFramesWritten * 1_000_000L) / sampleRate, MediaCodec.BUFFER_FLAG_END_OF_STREAM)
                }
            }
            while (true) {
                val outIdx = codec.dequeueOutputBuffer(bufferInfo, if (endOfStream) 10_000 else 0)
                if (outIdx == MediaCodec.INFO_OUTPUT_FORMAT_CHANGED) {
                    trackIndex = muxer.addTrack(codec.outputFormat)
                    muxer.start()
                    muxerStarted = true
                } else if (outIdx >= 0) {
                    val outBuf = codec.getOutputBuffer(outIdx)
                    if (outBuf != null && bufferInfo.size > 0 && (bufferInfo.flags and MediaCodec.BUFFER_FLAG_CODEC_CONFIG) == 0 && muxerStarted) {
                        outBuf.position(bufferInfo.offset)
                        outBuf.limit(bufferInfo.offset + bufferInfo.size)
                        muxer.writeSampleData(trackIndex, outBuf, bufferInfo)
                    }
                    codec.releaseOutputBuffer(outIdx, false)
                    if ((bufferInfo.flags and MediaCodec.BUFFER_FLAG_END_OF_STREAM) != 0) break
                } else {
                    break
                }
            }
        }

        while (_state.value.isRecording) {
            val count = NativeDspBridge.safeDrainRecordedAudio(floatBuf)
            if (count > 0) {
                val inIdx = codec.dequeueInputBuffer(10_000)
                if (inIdx >= 0) {
                    val inBuf = codec.getInputBuffer(inIdx)!!
                    inBuf.clear()
                    inBuf.order(ByteOrder.LITTLE_ENDIAN)
                    val maxShorts = minOf(count, inBuf.remaining() / 2)
                    for (i in 0 until maxShorts) {
                        val s = (floatBuf[i].coerceIn(-1f, 1f) * 32767f).toInt().toShort()
                        inBuf.putShort(s)
                    }
                    val ptsUs = (totalFramesWritten * 1_000_000L) / sampleRate
                    totalFramesWritten += (maxShorts / channels)
                    codec.queueInputBuffer(inIdx, 0, maxShorts * 2, ptsUs, 0)
                }
                drainEncoder(false)
            } else {
                drainEncoder(false)
                delay(8L)
            }
        }
        drainEncoder(true)

        codec.stop()
        codec.release()
        if (muxerStarted) {
            muxer.stop()
        }
        muxer.release()
    }
}
