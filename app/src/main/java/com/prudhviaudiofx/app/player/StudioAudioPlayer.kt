package com.prudhviaudiofx.app.player

import android.content.Context
import android.media.AudioAttributes
import android.media.AudioFormat
import android.media.AudioTrack
import android.media.MediaCodec
import android.media.MediaExtractor
import android.media.MediaFormat
import android.net.Uri
import android.provider.OpenableColumns
import android.util.Log
import com.prudhviaudiofx.app.ai.AiStemSeparator
import com.prudhviaudiofx.app.ai.SeparatedStems
import com.prudhviaudiofx.app.dsp.UniversalDspManager
import com.prudhviaudiofx.app.model.AudioFocus
import com.prudhviaudiofx.app.model.OmniFxState
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import java.nio.ByteOrder
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicInteger
import kotlin.math.PI
import kotlin.math.exp
import kotlin.math.min
import kotlin.math.sin

data class StudioPlayerUiState(
    val trackTitle: String = "",
    val hasTrack: Boolean = false,
    val isPlaying: Boolean = false,
    val isLoading: Boolean = false,
    val positionSec: Float = 0f,
    val durationSec: Float = 0f,
    val sampleRate: Int = 44100,
    val aiReady: Boolean = false,
    val aiRunning: Boolean = false,
    val aiProgress: Int = 0,
    val aiStatus: String = "",
    val modelDownloaded: Boolean = false,
    val isExporting: Boolean = false,
    val exportProgress: Int = 0,
    val statusMessage: String? = null,
)

/**
 * Built-in zero-echo Studio Audio Player for PrudhviAudioFx Android v1.3.
 *
 * - Plays local audio files (MP3, WAV, FLAC, M4A, OGG, OPUS) via SAF + MediaCodec PCM decode.
 * - Includes an instant Demo Synth loop so users can test Audio Focus, Slowed+Reverb, 8D & Export immediately.
 * - Applies the exact same 2048-pt Hann STFT Focus + Pitch/Reverb + 3D/8D chain with zero echo.
 * - Supports one-click offline UVR-MDX-NET AI separation with instant 0 ms stem switching.
 * - Memory-bounded (max ~8 min stereo float32 decoded PCM) to prevent OOM on low-RAM phones.
 */
class StudioAudioPlayer(
    private val context: Context,
    private val scope: CoroutineScope,
    private val stateProvider: () -> OmniFxState,
) {
    private val pcmLock = Any()
    private var pcm: FloatArray? = null
    private var pcmSr: Int = 44100
    private var stems: SeparatedStems? = null
    private val playFrame = AtomicInteger(0)
    private val playingFlag = AtomicBoolean(false)
    private val aiCancelFlag = AtomicBoolean(false)

    private var playJob: Job? = null
    private var loadJob: Job? = null
    private var aiJob: Job? = null
    private var exportJob: Job? = null

    private val _uiState = MutableStateFlow(
        StudioPlayerUiState(modelDownloaded = AiStemSeparator.isModelReady(context)),
    )
    val uiState: StateFlow<StudioPlayerUiState> = _uiState.asStateFlow()

    fun refreshModelStatus() {
        _uiState.value = _uiState.value.copy(modelDownloaded = AiStemSeparator.isModelReady(context))
    }

    fun loadDemoSynth() {
        cancelActiveJobs(keepExport = true)
        loadJob = scope.launch(Dispatchers.Default) {
            _uiState.value = _uiState.value.copy(isLoading = true, statusMessage = "Generating studio demo loop...")
            val sr = 44100
            val demo = generateDemoSynth(sr, durationSec = 10)
            synchronized(pcmLock) {
                pcm = demo
                pcmSr = sr
                stems = null
                playFrame.set(0)
            }
            if (!isActive) return@launch
            _uiState.value = _uiState.value.copy(
                trackTitle = "Studio Demo Loop (Synth + Vocal Sim)",
                hasTrack = true,
                isLoading = false,
                isPlaying = false,
                positionSec = 0f,
                durationSec = 10f,
                sampleRate = sr,
                aiReady = false,
                aiStatus = "",
                statusMessage = "Demo loaded — try Play, Audio Focus, AI Separate, or Export WAV",
            )
            play()
        }
    }

    fun loadUri(uri: Uri) {
        cancelActiveJobs(keepExport = true)
        loadJob = scope.launch(Dispatchers.IO) {
            val title = queryDisplayName(uri) ?: "Selected Audio"
            _uiState.value = _uiState.value.copy(
                isLoading = true,
                trackTitle = title,
                statusMessage = "Decoding '$title'...",
            )
            runCatching {
                val (decoded, sr) = decodeUriToStereoFloat(uri) { isActive }
                if (!isActive) return@launch
                val frames = decoded.size / 2
                synchronized(pcmLock) {
                    pcm = decoded
                    pcmSr = sr
                    stems = null
                    playFrame.set(0)
                }
                _uiState.value = _uiState.value.copy(
                    trackTitle = title,
                    hasTrack = frames > 0,
                    isLoading = false,
                    isPlaying = false,
                    positionSec = 0f,
                    durationSec = frames.toFloat() / sr.toFloat(),
                    sampleRate = sr,
                    aiReady = false,
                    aiStatus = "",
                    statusMessage = "Ready — tap Play or AI Separate",
                )
            }.onFailure { err ->
                Log.e(TAG, "Failed decoding audio uri=$uri", err)
                _uiState.value = _uiState.value.copy(
                    isLoading = false,
                    statusMessage = "Could not load file: ${err.message ?: "unsupported format"}",
                )
            }
        }
    }

    fun play() {
        val hasAudio = synchronized(pcmLock) { (pcm != null) && ((pcm?.size ?: 0) >= 2) }
        if (!hasAudio) return
        if (playingFlag.get()) return

        playingFlag.set(true)
        _uiState.value = _uiState.value.copy(isPlaying = true)

        playJob = scope.launch(Dispatchers.IO) {
            val sr = synchronized(pcmLock) { pcmSr }.coerceIn(8000, 192000)
            val minBuf = AudioTrack.getMinBufferSize(
                sr,
                AudioFormat.CHANNEL_OUT_STEREO,
                AudioFormat.ENCODING_PCM_16BIT,
            ).coerceAtLeast(4096)
            val chunkFrames = 1024
            var track: AudioTrack? = null

            try {
                track = AudioTrack.Builder()
                    .setAudioAttributes(
                        AudioAttributes.Builder()
                            .setUsage(AudioAttributes.USAGE_MEDIA)
                            .setContentType(AudioAttributes.CONTENT_TYPE_MUSIC)
                            .build(),
                    )
                    .setAudioFormat(
                        AudioFormat.Builder()
                            .setEncoding(AudioFormat.ENCODING_PCM_16BIT)
                            .setSampleRate(sr)
                            .setChannelMask(AudioFormat.CHANNEL_OUT_STEREO)
                            .build(),
                    )
                    .setBufferSizeInBytes(maxOf(minBuf, chunkFrames * 4 * 2))
                    .setTransferMode(AudioTrack.MODE_STREAM)
                    .build()

                if (track.state != AudioTrack.STATE_INITIALIZED) {
                    _uiState.value = _uiState.value.copy(statusMessage = "Audio output failed to initialize")
                    return@launch
                }
                track.play()

                val processor = UniversalDspManager.CaptureFxProcessor(sr)
                val shortBuf = ShortArray(chunkFrames * 2)
                var phase = 0.0
                var lastUiUpdateMs = 0L

                while (isActive && playingFlag.get()) {
                    val snapshot = stateProvider()
                    val (activePcm, effectiveFocus) = synchronized(pcmLock) {
                        selectActivePcmLocked(snapshot)
                    }
                    val totalFrames = activePcm.size / 2
                    val startFrame = playFrame.get().coerceIn(0, totalFrames)
                    if (startFrame >= totalFrames) {
                        playFrame.set(0)
                        break
                    }
                    val frames = min(chunkFrames, totalFrames - startFrame)
                    val srcOff = startFrame * 2
                    for (i in 0 until frames * 2) {
                        val s = activePcm[srcOff + i] * 32767f
                        shortBuf[i] = if (s.isFinite()) {
                            s.toInt().coerceIn(Short.MIN_VALUE.toInt(), Short.MAX_VALUE.toInt()).toShort()
                        } else {
                            0
                        }
                    }

                    val applyStft = effectiveFocus != AudioFocus.FULL
                    processor.processInPlace(
                        samples = shortBuf,
                        length = frames * 2,
                        state = snapshot.copy(focusMode = effectiveFocus),
                        applyFocusStft = applyStft,
                    )
                    phase = UniversalDspManager.applySpatialMathInPlace(
                        samples = shortBuf,
                        length = frames * 2,
                        sampleRate = sr,
                        phase = phase,
                        state = snapshot,
                    )

                    val written = track.write(shortBuf, 0, frames * 2)
                    if (written < 0) break
                    val nextFrame = startFrame + frames
                    playFrame.set(nextFrame)

                    val now = System.currentTimeMillis()
                    if (now - lastUiUpdateMs >= 80L) {
                        lastUiUpdateMs = now
                        _uiState.value = _uiState.value.copy(
                            positionSec = nextFrame.toFloat() / sr.toFloat(),
                        )
                    }
                }
            } catch (ce: CancellationException) {
                throw ce
            } catch (t: Throwable) {
                Log.e(TAG, "Studio player loop error", t)
                _uiState.value = _uiState.value.copy(statusMessage = "Playback stopped: ${t.message}")
            } finally {
                playingFlag.set(false)
                runCatching { track?.stop() }
                runCatching { track?.release() }
                val pos = playFrame.get()
                _uiState.value = _uiState.value.copy(
                    isPlaying = false,
                    positionSec = pos.toFloat() / sr.toFloat(),
                )
            }
        }
    }

    fun pause() {
        playingFlag.set(false)
        playJob?.cancel()
        playJob = null
        _uiState.value = _uiState.value.copy(isPlaying = false)
    }

    fun togglePlayPause() {
        if (playingFlag.get()) pause() else play()
    }

    fun stop() {
        pause()
        playFrame.set(0)
        _uiState.value = _uiState.value.copy(positionSec = 0f)
    }

    fun seekTo(seconds: Float) {
        val (totalFrames, sr) = synchronized(pcmLock) {
            (pcm?.size ?: 0) / 2 to pcmSr
        }
        if (totalFrames <= 0) return
        val target = (seconds * sr).toInt().coerceIn(0, (totalFrames - 1).coerceAtLeast(0))
        playFrame.set(target)
        _uiState.value = _uiState.value.copy(positionSec = target.toFloat() / sr.toFloat())
    }

    fun separateWithAi() {
        if (_uiState.value.aiRunning) return
        val (mixCopy, sr) = try {
            synchronized(pcmLock) {
                val p = pcm ?: return
                p.copyOf() to pcmSr
            }
        } catch (oom: OutOfMemoryError) {
            Log.w(TAG, "Low memory for AI separation", oom)
            _uiState.value = _uiState.value.copy(
                aiStatus = "Low memory — close background apps before AI separation",
                statusMessage = "Low memory for AI separation",
            )
            return
        }
        aiCancelFlag.set(false)
        _uiState.value = _uiState.value.copy(
            aiRunning = true,
            aiProgress = 0,
            aiStatus = "Preparing AI stem separation...",
        )

        aiJob = scope.launch(Dispatchers.IO) {
            try {
                val result = AiStemSeparator.separateTrack(
                    context = context,
                    interleavedStereo = mixCopy,
                    sampleRate = sr,
                    cancelled = aiCancelFlag,
                ) { pct, status ->
                    _uiState.value = _uiState.value.copy(aiProgress = pct, aiStatus = status)
                }
                var attached = false
                synchronized(pcmLock) {
                    // Only attach if the same track is still loaded
                    if (pcm != null && pcm?.size == mixCopy.size) {
                        stems = result
                        attached = true
                    }
                }
                _uiState.value = _uiState.value.copy(
                    aiRunning = false,
                    aiReady = attached,
                    aiProgress = if (attached) 100 else 0,
                    modelDownloaded = AiStemSeparator.isModelReady(context),
                    aiStatus = if (attached) {
                        "AI stems ready — switch Music / Instr. / Voice instantly!"
                    } else {
                        "Track changed during AI separation — run again for this track"
                    },
                    statusMessage = if (attached) "AI stems separated cleanly" else null,
                )
            } catch (t: Throwable) {
                val msg = if (aiCancelFlag.get()) "AI separation cancelled" else "AI error: ${t.message}"
                Log.w(TAG, msg, if (aiCancelFlag.get()) null else t)
                _uiState.value = _uiState.value.copy(
                    aiRunning = false,
                    aiProgress = 0,
                    modelDownloaded = AiStemSeparator.isModelReady(context),
                    aiStatus = msg,
                )
            }
        }
    }

    fun cancelAiSeparation() {
        aiCancelFlag.set(true)
        aiJob?.cancel()
        aiJob = null
        _uiState.value = _uiState.value.copy(
            aiRunning = false,
            aiProgress = 0,
            aiStatus = "Cancelled",
        )
    }

    fun exportWav() {
        if (_uiState.value.isExporting) return
        val stateSnap = stateProvider()
        val (activePcm, effectiveFocus, sr, title) = try {
            synchronized(pcmLock) {
                val (arr, focus) = selectActivePcmLocked(stateSnap)
                if (arr.isEmpty()) return
                Quad(arr.copyOf(), focus, pcmSr, _uiState.value.trackTitle.ifBlank { "PrudhviAudioFx" })
            }
        } catch (oom: OutOfMemoryError) {
            Log.w(TAG, "Low memory for WAV export", oom)
            _uiState.value = _uiState.value.copy(
                statusMessage = "Low memory — close background apps before exporting WAV",
            )
            return
        }

        _uiState.value = _uiState.value.copy(
            isExporting = true,
            exportProgress = 0,
            statusMessage = "Exporting WAV...",
        )
        exportJob = scope.launch(Dispatchers.IO) {
            val result = WavExporter.exportProcessedWav(
                context = context,
                pcmStereo = activePcm,
                sampleRate = sr,
                state = stateSnap.copy(focusMode = effectiveFocus),
                baseTitle = title,
            ) { pct ->
                _uiState.value = _uiState.value.copy(exportProgress = pct)
            }
            result.onSuccess { location ->
                _uiState.value = _uiState.value.copy(
                    isExporting = false,
                    exportProgress = 100,
                    statusMessage = "Saved WAV: $location",
                )
            }.onFailure { err ->
                _uiState.value = _uiState.value.copy(
                    isExporting = false,
                    exportProgress = 0,
                    statusMessage = "Export failed: ${err.message}",
                )
            }
        }
    }

    private fun selectActivePcmLocked(state: OmniFxState): Pair<FloatArray, AudioFocus> {
        val mix = pcm ?: return FloatArray(0) to AudioFocus.FULL
        if (!state.enabled || state.focusMode == AudioFocus.FULL) {
            return mix to state.focusMode
        }
        val (instrumental, vocal, music) = stems ?: return mix to state.focusMode
        return when (state.focusMode) {
            AudioFocus.VOICE_ONLY -> vocal to AudioFocus.FULL
            AudioFocus.INSTRUMENTS_ONLY -> instrumental to AudioFocus.FULL
            AudioFocus.MUSIC_ONLY -> music to AudioFocus.FULL
            else -> mix to AudioFocus.FULL
        }
    }

    private fun cancelActiveJobs(keepExport: Boolean) {
        pause()
        aiCancelFlag.set(true)
        aiJob?.cancel()
        aiJob = null
        loadJob?.cancel()
        loadJob = null
        if (!keepExport) {
            exportJob?.cancel()
            exportJob = null
        }
    }

    fun releaseStemsIfIdle() {
        if (playingFlag.get() || _uiState.value.aiRunning || _uiState.value.isExporting) return
        var dropped = false
        synchronized(pcmLock) {
            if (stems != null) {
                stems = null
                dropped = true
            }
        }
        if (dropped) {
            _uiState.value = _uiState.value.copy(aiReady = false, aiStatus = "Stems cleared to free memory")
        }
    }

    fun release() {
        cancelActiveJobs(keepExport = false)
        synchronized(pcmLock) {
            pcm = null
            stems = null
        }
    }

    private fun queryDisplayName(uri: Uri): String? = runCatching {
        context.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { c ->
            if (c.moveToFirst()) c.getString(0) else null
        }
    }.getOrNull()

    private fun decodeUriToStereoFloat(
        uri: Uri,
        isStillActive: () -> Boolean = { true },
    ): Pair<FloatArray, Int> {
        val extractor = MediaExtractor()
        var codec: MediaCodec? = null
        try {
            extractor.setDataSource(context, uri, null)
            var audioTrack = -1
            var format: MediaFormat? = null
            for (i in 0 until extractor.trackCount) {
                val fmt = extractor.getTrackFormat(i)
                val mime = fmt.getString(MediaFormat.KEY_MIME) ?: continue
                if (mime.startsWith("audio/")) {
                    audioTrack = i
                    format = fmt
                    break
                }
            }
            require(audioTrack >= 0 && format != null) { "No audio track found in file" }
            val mime = format.getString(MediaFormat.KEY_MIME)
                ?: throw IllegalArgumentException("Audio track missing MIME type")
            val sampleRate = format.getInteger(MediaFormat.KEY_SAMPLE_RATE).coerceIn(8000, 192000)
            var channels = format.getInteger(MediaFormat.KEY_CHANNEL_COUNT).coerceIn(1, 8)
            var pcmEncoding = if (format.containsKey(MediaFormat.KEY_PCM_ENCODING)) {
                format.getInteger(MediaFormat.KEY_PCM_ENCODING)
            } else {
                AudioFormat.ENCODING_PCM_16BIT
            }

            extractor.selectTrack(audioTrack)
            codec = MediaCodec.createDecoderByType(mime)
            codec.configure(format, null, null, 0)
            codec.start()

            // Bound decoded size to ~16M float samples (~64 MB, ~3 min @ 44.1 kHz stereo or longer at lower rates;
            // safely prevents OutOfMemoryError on Android devices while keeping room for AI stem arrays).
            val maxSamples = MAX_DECODED_STEREO_SAMPLES
            val chunks = ArrayList<FloatArray>()
            var totalSamples = 0
            val info = MediaCodec.BufferInfo()
            var inputDone = false
            var outputDone = false
            var stallCount = 0

            while (!outputDone && totalSamples < maxSamples && isStillActive()) {
                var madeProgress = false
                if (!inputDone) {
                    val inIdx = codec.dequeueInputBuffer(10_000L)
                    if (inIdx >= 0) {
                        val inBuf = codec.getInputBuffer(inIdx)
                        if (inBuf != null) {
                            val read = extractor.readSampleData(inBuf, 0)
                            if (read < 0) {
                                codec.queueInputBuffer(inIdx, 0, 0, 0L, MediaCodec.BUFFER_FLAG_END_OF_STREAM)
                                inputDone = true
                            } else {
                                codec.queueInputBuffer(inIdx, 0, read, extractor.sampleTime, 0)
                                extractor.advance()
                            }
                            madeProgress = true
                        } else {
                            codec.queueInputBuffer(inIdx, 0, 0, 0L, 0)
                        }
                    }
                }

                val outIdx = codec.dequeueOutputBuffer(info, 10_000L)
                when {
                    outIdx == MediaCodec.INFO_OUTPUT_FORMAT_CHANGED -> {
                        val outFmt = codec.outputFormat
                        if (outFmt.containsKey(MediaFormat.KEY_CHANNEL_COUNT)) {
                            channels = outFmt.getInteger(MediaFormat.KEY_CHANNEL_COUNT).coerceIn(1, 8)
                        }
                        if (outFmt.containsKey(MediaFormat.KEY_PCM_ENCODING)) {
                            pcmEncoding = outFmt.getInteger(MediaFormat.KEY_PCM_ENCODING)
                        }
                        madeProgress = true
                    }
                    outIdx >= 0 -> {
                        madeProgress = true
                        val outBuf = codec.getOutputBuffer(outIdx)
                        if (outBuf != null && info.size > 0 && info.offset >= 0 &&
                            (info.offset + info.size) <= outBuf.capacity()
                        ) {
                            outBuf.position(info.offset)
                            outBuf.limit(info.offset + info.size)
                            outBuf.order(ByteOrder.LITTLE_ENDIAN)
                            val ch = channels.coerceAtLeast(1)
                            if (pcmEncoding == AudioFormat.ENCODING_PCM_FLOAT) {
                                val floatBuf = outBuf.asFloatBuffer()
                                val frames = floatBuf.remaining() / ch
                                val allowFrames = min(frames, (maxSamples - totalSamples) / 2)
                                if (allowFrames > 0) {
                                    val stereo = FloatArray(allowFrames * 2)
                                    for (f in 0 until allowFrames) {
                                        val base = f * ch
                                        val l = floatBuf[base]
                                        val r = if (ch == 1) l else floatBuf[base + 1]
                                        stereo[f * 2] = if (l.isFinite()) l.coerceIn(-1f, 1f) else 0f
                                        stereo[f * 2 + 1] = if (r.isFinite()) r.coerceIn(-1f, 1f) else 0f
                                    }
                                    chunks.add(stereo)
                                    totalSamples += stereo.size
                                }
                            } else {
                                val shortBuf = outBuf.asShortBuffer()
                                val frames = shortBuf.remaining() / ch
                                val allowFrames = min(frames, (maxSamples - totalSamples) / 2)
                                if (allowFrames > 0) {
                                    val stereo = FloatArray(allowFrames * 2)
                                    for (f in 0 until allowFrames) {
                                        val base = f * ch
                                        if (ch == 1) {
                                            val v = shortBuf[base].toFloat() / 32768f
                                            stereo[f * 2] = v
                                            stereo[f * 2 + 1] = v
                                        } else {
                                            stereo[f * 2] = shortBuf[base].toFloat() / 32768f
                                            stereo[f * 2 + 1] = shortBuf[base + 1].toFloat() / 32768f
                                        }
                                    }
                                    chunks.add(stereo)
                                    totalSamples += stereo.size
                                }
                            }
                        }
                        codec.releaseOutputBuffer(outIdx, false)
                        if ((info.flags and MediaCodec.BUFFER_FLAG_END_OF_STREAM) != 0) {
                            outputDone = true
                        }
                    }
                }

                if (madeProgress) {
                    stallCount = 0
                } else {
                    stallCount++
                    if (stallCount >= MAX_DECODE_STALLS) {
                        Log.w(TAG, "MediaCodec decode stalled on uri=$uri; finishing with $totalSamples samples")
                        break
                    }
                }
            }

            if (!isStillActive()) {
                chunks.clear()
                return FloatArray(0) to sampleRate
            }

            return try {
                val merged = FloatArray(totalSamples)
                var off = 0
                for (c in chunks) {
                    System.arraycopy(c, 0, merged, off, c.size)
                    off += c.size
                }
                chunks.clear()
                merged to sampleRate
            } catch (oom: OutOfMemoryError) {
                chunks.clear()
                throw IllegalStateException("Low memory while decoding audio file — try a shorter track", oom)
            }
        } finally {
            runCatching { codec?.stop() }
            runCatching { codec?.release() }
            runCatching { extractor.release() }
        }
    }

    private data class Quad<A, B, C, D>(val first: A, val second: B, val third: C, val fourth: D)

    companion object {
        private const val TAG = "PrudhviAudioFx"
        // ~64 MB max raw float32 stereo (~3 min @ 44.1 kHz); keeps peak RAM safe during AI separation
        private const val MAX_DECODED_STEREO_SAMPLES = 44100 * 2 * 180
        private const val MAX_DECODE_STALLS = 500

        /** Generate a lush stereo ambient synth + centered vocal-like lead for instant testing. */
        fun generateDemoSynth(sampleRate: Int, durationSec: Int = 10): FloatArray {
            val frames = sampleRate * durationSec.coerceIn(2, 20)
            val out = FloatArray(frames * 2)
            val chords = arrayOf(
                floatArrayOf(220.0f, 261.63f, 329.63f), // Am
                floatArrayOf(174.61f, 220.0f, 261.63f), // F
                floatArrayOf(261.63f, 329.63f, 392.0f), // C
                floatArrayOf(196.0f, 246.94f, 293.66f), // G
            )
            var vocPhase = 0.0
            for (i in 0 until frames) {
                val t = i.toDouble() / sampleRate.toDouble()
                val chordIdx = ((t / 2.5).toInt()) % chords.size
                val chord = chords[chordIdx]
                val beatPos = t % 0.625
                val kick = 0.24 * exp(-beatPos * 14.0) * sin(2.0 * PI * (55.0 + 70.0 * exp(-beatPos * 20.0)) * beatPos)

                var padL = 0.0
                var padR = 0.0
                for (n in chord.indices) {
                    val f = chord[n].toDouble()
                    padL += 0.085 * sin(2.0 * PI * f * t + n * 0.4)
                    padR += 0.085 * sin(2.0 * PI * (f * 1.003) * t + n * 1.1)
                }

                // Centered vocal-range vibrato lead so Only Voice / Only Instruments is immediately audible
                val fVoc = 523.25 + 22.0 * sin(2.0 * PI * 5.2 * t)
                vocPhase += 2.0 * PI * fVoc / sampleRate.toDouble()
                val vocEnv = 0.5 + 0.5 * sin(2.0 * PI * 0.8 * t)
                val voc = 0.14 * vocEnv * (sin(vocPhase) + 0.35 * sin(2.0 * vocPhase))

                out[i * 2] = (padL + kick + voc).toFloat().coerceIn(-1f, 1f)
                out[i * 2 + 1] = (padR + kick + voc).toFloat().coerceIn(-1f, 1f)
            }
            return out
        }
    }
}
