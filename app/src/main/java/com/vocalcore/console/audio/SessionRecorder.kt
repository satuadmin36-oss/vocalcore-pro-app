package com.vocalcore.console.audio

import android.content.ContentValues
import android.content.Context
import android.content.Intent
import android.media.AudioAttributes
import android.media.AudioFormat
import android.media.AudioTrack
import android.media.MediaCodec
import android.media.MediaCodecInfo
import android.media.MediaFormat
import android.media.MediaMuxer
import android.media.MediaPlayer
import android.media.MediaScannerConnection
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import androidx.core.content.FileProvider
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import java.io.BufferedInputStream
import java.io.BufferedOutputStream
import java.io.File
import java.io.FileInputStream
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
    val dateLabel: String,
    val exportedToPublicMusic: Boolean = false
)

data class RecorderUiState(
    val isRecording: Boolean = false,
    val elapsedSeconds: Long = 0L,
    val selectedFormat: RecordingFormat = RecordingFormat.WAV_24BIT,
    val recordings: List<RecordedSessionFile> = emptyList(),
    val playingPath: String? = null,
    val playbackProgress: Float = 0f,
    val lastExportStatus: String? = null
)

class SessionRecorder(
    private val context: Context,
    private val scope: CoroutineScope
) {
    private val _state = MutableStateFlow(RecorderUiState())
    val state: StateFlow<RecorderUiState> = _state.asStateFlow()

    private var writerJob: Job? = null
    private var timerJob: Job? = null
    private var playbackJob: Job? = null
    private var activeMediaPlayer: MediaPlayer? = null
    private var activeAudioTrack: AudioTrack? = null
    private var activeMuteCallback: ((Boolean) -> Unit)? = null
    private val exportedPaths = HashSet<String>()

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

    fun toggleRecording(onFinishedCallback: ((String) -> Unit)? = null) {
        if (_state.value.isRecording) {
            stopRecording()
        } else {
            startRecording(onFinishedCallback)
        }
    }

    fun startRecording(onExportedCallback: ((String) -> Unit)? = null) {
        if (_state.value.isRecording) return
        stopPlayback()
        val fmt = _state.value.selectedFormat
        val stamp = SimpleDateFormat("yyyyMMdd_HHmmss", Locale.US).format(Date())
        val outFile = File(recordingsDir(), "VocalCore_IisNdu_$stamp.${fmt.ext}")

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
                    val exported = exportWavToMediaStore(outFile)
                    if (exported) {
                        exportedPaths.add(outFile.absolutePath)
                        val msg = "Exported ${outFile.name} → Music/VocalCore/"
                        _state.value = _state.value.copy(lastExportStatus = msg)
                        onExportedCallback?.invoke(msg)
                    }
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

    fun togglePlayback(
        path: String,
        onMuteMicForPlayback: (Boolean) -> Unit
    ) {
        if (_state.value.playingPath == path) {
            stopPlayback()
            return
        }
        stopPlayback()
        if (_state.value.isRecording) return

        val file = File(path)
        if (!file.exists() || file.length() < 44L) return

        activeMuteCallback = onMuteMicForPlayback
        onMuteMicForPlayback(true)
        _state.value = _state.value.copy(playingPath = path, playbackProgress = 0f)

        playbackJob = scope.launch(Dispatchers.IO) {
            try {
                if (file.extension.equals("wav", ignoreCase = true)) {
                    playWavFile(file)
                } else {
                    playMediaPlayerFile(file)
                }
            } catch (_: Throwable) {
            } finally {
                releasePlaybackResources()
                _state.value = _state.value.copy(playingPath = null, playbackProgress = 0f)
                activeMuteCallback?.invoke(false)
                activeMuteCallback = null
            }
        }
    }

    fun stopPlayback() {
        playbackJob?.cancel()
        playbackJob = null
        releasePlaybackResources()
        if (_state.value.playingPath != null) {
            _state.value = _state.value.copy(playingPath = null, playbackProgress = 0f)
        }
        activeMuteCallback?.invoke(false)
        activeMuteCallback = null
    }

    private fun releasePlaybackResources() {
        runCatching {
            activeMediaPlayer?.let { mp ->
                if (mp.isPlaying) mp.stop()
                mp.release()
            }
        }
        activeMediaPlayer = null

        runCatching {
            activeAudioTrack?.let { at ->
                at.pause()
                at.flush()
                at.release()
            }
        }
        activeAudioTrack = null
    }

    private suspend fun playMediaPlayerFile(file: File) {
        val player = MediaPlayer()
        activeMediaPlayer = player
        player.setAudioAttributes(
            AudioAttributes.Builder()
                .setUsage(AudioAttributes.USAGE_MEDIA)
                .setContentType(AudioAttributes.CONTENT_TYPE_MUSIC)
                .build()
        )
        player.setDataSource(file.absolutePath)
        player.prepare()
        val duration = player.duration.coerceAtLeast(1)
        player.start()
        while (scope.isActive && player.isPlaying && _state.value.playingPath == file.absolutePath) {
            val pos = player.currentPosition
            _state.value = _state.value.copy(
                playbackProgress = (pos.toFloat() / duration.toFloat()).coerceIn(0f, 1f)
            )
            delay(60L)
        }
    }

    private suspend fun playWavFile(file: File) {
        RandomAccessFile(file, "r").use { raf ->
            if (raf.length() < 44L) return
            val riffHdr = ByteArray(12)
            raf.readFully(riffHdr)
            val riffTag = String(riffHdr, 0, 4, Charsets.US_ASCII)
            val waveTag = String(riffHdr, 8, 4, Charsets.US_ASCII)
            if (riffTag != "RIFF" || waveTag != "WAVE") return

            var sampleRate = 48000
            var channels = 2
            var bitsPerSample = 24
            var dataOffset = -1L
            var dataSize = 0L

            val chunkHdr = ByteArray(8)
            while (raf.filePointer + 8 <= raf.length()) {
                raf.readFully(chunkHdr)
                val chunkId = String(chunkHdr, 0, 4, Charsets.US_ASCII)
                val chunkSize = ByteBuffer.wrap(chunkHdr, 4, 4)
                    .order(ByteOrder.LITTLE_ENDIAN)
                    .int.toLong() and 0xFFFFFFFFL

                if (chunkId == "fmt ") {
                    val fmtBytes = ByteArray(minOf(chunkSize, 40L).toInt())
                    raf.readFully(fmtBytes)
                    if (fmtBytes.size >= 16) {
                        val bb = ByteBuffer.wrap(fmtBytes).order(ByteOrder.LITTLE_ENDIAN)
                        bb.short // audioFormat
                        channels = bb.short.toInt().coerceIn(1, 2)
                        sampleRate = bb.int.coerceIn(8000, 192000)
                        bb.int // byteRate
                        bb.short // blockAlign
                        bitsPerSample = bb.short.toInt()
                    }
                    val remaining = chunkSize - fmtBytes.size
                    if (remaining > 0) raf.seek(raf.filePointer + remaining)
                } else if (chunkId == "data") {
                    dataOffset = raf.filePointer
                    dataSize = minOf(chunkSize, raf.length() - dataOffset)
                    break
                } else {
                    val skip = chunkSize + (chunkSize and 1L)
                    raf.seek((raf.filePointer + skip).coerceAtMost(raf.length()))
                }
            }

            if (dataOffset < 0 || dataSize <= 0) return

            val channelMask = if (channels == 1) {
                AudioFormat.CHANNEL_OUT_MONO
            } else {
                AudioFormat.CHANNEL_OUT_STEREO
            }
            val minBufBytes = AudioTrack.getMinBufferSize(
                sampleRate,
                channelMask,
                AudioFormat.ENCODING_PCM_FLOAT
            ).coerceAtLeast(8192)

            val track = AudioTrack.Builder()
                .setAudioAttributes(
                    AudioAttributes.Builder()
                        .setUsage(AudioAttributes.USAGE_MEDIA)
                        .setContentType(AudioAttributes.CONTENT_TYPE_MUSIC)
                        .build()
                )
                .setAudioFormat(
                    AudioFormat.Builder()
                        .setEncoding(AudioFormat.ENCODING_PCM_FLOAT)
                        .setSampleRate(sampleRate)
                        .setChannelMask(channelMask)
                        .build()
                )
                .setBufferSizeInBytes(minBufBytes * 2)
                .setTransferMode(AudioTrack.MODE_STREAM)
                .build()

            activeAudioTrack = track
            track.play()

            val bytesPerSample = (bitsPerSample / 8).coerceIn(2, 4)
            val framesPerChunk = 1024
            val rawChunk = ByteArray(framesPerChunk * channels * bytesPerSample)
            val floatChunk = FloatArray(framesPerChunk * channels)

            BufferedInputStream(FileInputStream(file), 65536).use { bis ->
                var skipped = 0L
                while (skipped < dataOffset) {
                    val s = bis.skip(dataOffset - skipped)
                    if (s <= 0) break
                    skipped += s
                }

                var bytesReadTotal = 0L
                while (scope.isActive &&
                    _state.value.playingPath == file.absolutePath &&
                    bytesReadTotal < dataSize
                ) {
                    val toRead = minOf(rawChunk.size.toLong(), dataSize - bytesReadTotal).toInt()
                    val read = bis.read(rawChunk, 0, toRead)
                    if (read <= 0) break
                    bytesReadTotal += read

                    val usableBytes = read - (read % (channels * bytesPerSample))
                    val sampleCount = usableBytes / bytesPerSample
                    var idx = 0
                    for (s in 0 until sampleCount) {
                        val sampleFloat = when (bitsPerSample) {
                            16 -> {
                                val lo = rawChunk[idx].toInt() and 0xFF
                                val hi = rawChunk[idx + 1].toInt()
                                idx += 2
                                ((hi shl 8) or lo) / 32768f
                            }
                            24 -> {
                                val b0 = rawChunk[idx].toInt() and 0xFF
                                val b1 = rawChunk[idx + 1].toInt() and 0xFF
                                val b2 = rawChunk[idx + 2].toInt() // signed high byte
                                idx += 3
                                ((b2 shl 16) or (b1 shl 8) or b0) / 8388608f
                            }
                            else -> {
                                val b0 = rawChunk[idx].toInt() and 0xFF
                                val b1 = rawChunk[idx + 1].toInt() and 0xFF
                                val b2 = rawChunk[idx + 2].toInt() and 0xFF
                                val b3 = rawChunk[idx + 3].toInt()
                                idx += 4
                                ((b3 shl 24) or (b2 shl 16) or (b1 shl 8) or b0) / 2147483648f
                            }
                        }
                        floatChunk[s] = sampleFloat.coerceIn(-1f, 1f)
                    }
                    if (sampleCount > 0) {
                        track.write(floatChunk, 0, sampleCount, AudioTrack.WRITE_BLOCKING)
                    }
                    _state.value = _state.value.copy(
                        playbackProgress = (bytesReadTotal.toFloat() / dataSize.toFloat()).coerceIn(0f, 1f)
                    )
                }
            }
        }
    }

    fun shareRecording(uiContext: Context, path: String) {
        val file = File(path)
        if (!file.exists()) return
        runCatching {
            val authority = "${context.packageName}.fileprovider"
            val uri = FileProvider.getUriForFile(uiContext, authority, file)
            val mime = if (file.extension.equals("wav", ignoreCase = true)) "audio/wav" else "audio/mp4"
            val sendIntent = Intent(Intent.ACTION_SEND).apply {
                type = mime
                putExtra(Intent.EXTRA_STREAM, uri)
                putExtra(Intent.EXTRA_SUBJECT, "VocalCore Pro (Iis Ndu) - ${file.name}")
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            }
            val chooser = Intent.createChooser(sendIntent, "Share ${file.name}").apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            uiContext.startActivity(chooser)
        }
    }

    private fun exportWavToMediaStore(sourceFile: File): Boolean {
        if (!sourceFile.exists() || sourceFile.length() <= 44L) return false
        return runCatching {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                val resolver = context.contentResolver
                val values = ContentValues().apply {
                    put(MediaStore.Audio.Media.DISPLAY_NAME, sourceFile.name)
                    put(MediaStore.Audio.Media.MIME_TYPE, "audio/wav")
                    put(MediaStore.Audio.Media.RELATIVE_PATH, "${Environment.DIRECTORY_MUSIC}/VocalCore")
                    put(MediaStore.Audio.Media.IS_MUSIC, 1)
                    put(MediaStore.Audio.Media.IS_PENDING, 1)
                }
                val collection = MediaStore.Audio.Media.getContentUri(MediaStore.VOLUME_EXTERNAL_PRIMARY)
                val uri = resolver.insert(collection, values) ?: return false
                resolver.openOutputStream(uri)?.use { out ->
                    FileInputStream(sourceFile).use { input ->
                        input.copyTo(out, 65536)
                    }
                } ?: return false
                values.clear()
                values.put(MediaStore.Audio.Media.IS_PENDING, 0)
                resolver.update(uri, values, null, null)
                true
            } else {
                @Suppress("DEPRECATION")
                val pubDir = File(
                    Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_MUSIC),
                    "VocalCore"
                ).apply { mkdirs() }
                val dest = File(pubDir, sourceFile.name)
                FileInputStream(sourceFile).use { input ->
                    FileOutputStream(dest).use { output ->
                        input.copyTo(output, 65536)
                    }
                }
                MediaScannerConnection.scanFile(
                    context,
                    arrayOf(dest.absolutePath),
                    arrayOf("audio/wav"),
                    null
                )
                true
            }
        }.getOrDefault(false)
    }

    fun deleteRecording(path: String) {
        if (_state.value.playingPath == path) {
            stopPlayback()
        }
        runCatching { File(path).takeIf { it.exists() }?.delete() }
        exportedPaths.remove(path)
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
                        dateLabel = fmtDate.format(Date(it.lastModified())),
                        exportedToPublicMusic = exportedPaths.contains(it.absolutePath)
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

        // Prefer C++ native RIFF/data WAV header finalizer, with Kotlin RandomAccessFile fallback
        val finalizedNative = NativeDspBridge.safeFinalizeWavFile(file.absolutePath)
        if (!finalizedNative) {
            RandomAccessFile(file, "rw").use { raf ->
                val actualDataBytes = (raf.length() - 44L).coerceAtLeast(0L)
                val header = ByteBuffer.allocate(44).order(ByteOrder.LITTLE_ENDIAN)
                val sampleRate = 48000
                val channels = 2
                val bitsPerSample = 24
                val byteRate = sampleRate * channels * (bitsPerSample / 8)
                val blockAlign = channels * (bitsPerSample / 8)

                header.put("RIFF".toByteArray(Charsets.US_ASCII))
                header.putInt((36L + actualDataBytes).toInt())
                header.put("WAVE".toByteArray(Charsets.US_ASCII))
                header.put("fmt ".toByteArray(Charsets.US_ASCII))
                header.putInt(16)
                header.putShort(1.toShort())
                header.putShort(channels.toShort())
                header.putInt(sampleRate)
                header.putInt(byteRate)
                header.putShort(blockAlign.toShort())
                header.putShort(bitsPerSample.toShort())
                header.put("data".toByteArray(Charsets.US_ASCII))
                header.putInt(actualDataBytes.toInt())

                raf.seek(0)
                raf.write(header.array())
            }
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
                    codec.queueInputBuffer(
                        inIdx,
                        0,
                        0,
                        (totalFramesWritten * 1_000_000L) / sampleRate,
                        MediaCodec.BUFFER_FLAG_END_OF_STREAM
                    )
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
                    if (outBuf != null && bufferInfo.size > 0 &&
                        (bufferInfo.flags and MediaCodec.BUFFER_FLAG_CODEC_CONFIG) == 0 &&
                        muxerStarted
                    ) {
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
