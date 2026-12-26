package com.prudhviaudiofx.app.player

import android.content.ContentValues
import android.content.Context
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import com.prudhviaudiofx.app.dsp.UniversalDspManager
import com.prudhviaudiofx.app.model.OmniFxState
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.FileOutputStream
import java.io.OutputStream
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.util.concurrent.atomic.AtomicBoolean
import kotlin.math.min

/**
 * Atomic 16-bit stereo PCM WAV exporter for Android 7.0–17 (scoped storage safe).
 * - Android 10+ (API 29+): MediaStore `IS_PENDING = 1` -> write -> `IS_PENDING = 0` (cleans up on failure).
 * - Android 7–9 (API 24–28): temp file -> atomic rename.
 * - Protected against concurrent double-export.
 */
object WavExporter {
    private val exporting = AtomicBoolean(false)

    fun exportProcessedWav(
        context: Context,
        pcmStereo: FloatArray,
        sampleRate: Int,
        state: OmniFxState,
        baseTitle: String,
        onProgress: (Int) -> Unit = {},
    ): Result<String> {
        if (!exporting.compareAndSet(false, true)) {
            return Result.failure(IllegalStateException("An export is already in progress"))
        }
        return try {
            val safeSr = sampleRate.coerceIn(8000, 192000)
            val totalFrames = pcmStereo.size / 2
            require(totalFrames > 0) { "Nothing to export" }

            val cleanTitle = baseTitle
                .replace(Regex("""\.[^.]+$"""), "")
                .replace(Regex("""[^A-Za-z0-9_\- ]"""), "")
                .replace(Regex("""\s+"""), " ")
                .trim()
                .ifBlank { "PrudhviAudioFx" }
                .take(40)
            val suffix = state.focusMode.shortLabel.replace(".", "")
            val preset = state.selectedPreset.replace(Regex("""[^A-Za-z0-9]"""), "")
            val fileName = "${cleanTitle}_${preset}_${suffix}_${System.currentTimeMillis() / 1000}.wav"

            val neededBytes = totalFrames.toLong() * 4L + 4L * 1024L * 1024L
            val checkDir = context.getExternalFilesDir(Environment.DIRECTORY_MUSIC) ?: context.filesDir
            val freeBytes = runCatching { checkDir.usableSpace }.getOrDefault(Long.MAX_VALUE)
            if (freeBytes < neededBytes) {
                val needMb = (neededBytes / (1024L * 1024L)).coerceAtLeast(1L)
                throw IllegalStateException("Low storage space — need at least ~${needMb} MB free to export WAV")
            }

            val rendered = renderPcm16(pcmStereo, safeSr, state, onProgress)
            val location = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                writeMediaStoreWav(context, fileName, safeSr, rendered)
            } else {
                writeLegacyFileWav(context, fileName, safeSr, rendered)
            }
            Result.success(location)
        } catch (t: Throwable) {
            Result.failure(t)
        } finally {
            exporting.set(false)
        }
    }

    /** Pure-JVM render helper (also directly unit-testable). */
    fun renderPcm16(
        pcmStereo: FloatArray,
        sampleRate: Int,
        state: OmniFxState,
        onProgress: (Int) -> Unit = {},
    ): ShortArray {
        val totalFrames = pcmStereo.size / 2
        val processor = UniversalDspManager.CaptureFxProcessor(sampleRate)
        val out = ShortArray(totalFrames * 2)
        val chunkFrames = 2048
        val chunk = ShortArray(chunkFrames * 2)
        var phase = 0.0
        var offset = 0

        while (offset < totalFrames) {
            val n = min(chunkFrames, totalFrames - offset)
            val srcOff = offset * 2
            for (i in 0 until n * 2) {
                val v = pcmStereo[srcOff + i] * 32767f
                chunk[i] = if (v.isFinite()) {
                    v.toInt().coerceIn(Short.MIN_VALUE.toInt(), Short.MAX_VALUE.toInt()).toShort()
                } else {
                    0
                }
            }
            processor.processInPlace(chunk, n * 2, state, applyFocusStft = true)
            phase = UniversalDspManager.applySpatialMathInPlace(
                samples = chunk,
                length = n * 2,
                sampleRate = sampleRate,
                phase = phase,
                state = state,
            )
            System.arraycopy(chunk, 0, out, srcOff, n * 2)
            offset += n
            onProgress(((offset.toFloat() / totalFrames.toFloat()) * 95f).toInt().coerceIn(1, 95))
        }
        return out
    }

    /** Build exact 44-byte RIFF/WAVE PCM16 stereo header. */
    fun buildWavHeader(sampleRate: Int, dataBytes: Int, channels: Int = 2): ByteArray {
        val byteRate = sampleRate * channels * 2
        val blockAlign = (channels * 2).toShort()
        val buf = ByteBuffer.allocate(44).order(ByteOrder.LITTLE_ENDIAN)
        buf.put("RIFF".toByteArray(Charsets.US_ASCII))
        buf.putInt(36 + dataBytes)
        buf.put("WAVE".toByteArray(Charsets.US_ASCII))
        buf.put("fmt ".toByteArray(Charsets.US_ASCII))
        buf.putInt(16) // PCM chunk size
        buf.putShort(1) // PCM format
        buf.putShort(channels.toShort())
        buf.putInt(sampleRate)
        buf.putInt(byteRate)
        buf.putShort(blockAlign)
        buf.putShort(16) // bits per sample
        buf.put("data".toByteArray(Charsets.US_ASCII))
        buf.putInt(dataBytes)
        return buf.array()
    }

    private fun writeShortArrayAsLittleEndian(out: OutputStream, samples: ShortArray) {
        val byteBuf = ByteArray(min(samples.size * 2, 65536))
        var i = 0
        while (i < samples.size) {
            val count = min(byteBuf.size / 2, samples.size - i)
            var b = 0
            for (k in 0 until count) {
                val s = samples[i + k].toInt()
                byteBuf[b++] = (s and 0xFF).toByte()
                byteBuf[b++] = ((s shr 8) and 0xFF).toByte()
            }
            out.write(byteBuf, 0, b)
            i += count
        }
    }

    private fun writeMediaStoreWav(
        context: Context,
        fileName: String,
        sampleRate: Int,
        samples: ShortArray,
    ): String {
        val resolver = context.contentResolver
        val values = ContentValues().apply {
            put(MediaStore.Audio.Media.DISPLAY_NAME, fileName)
            put(MediaStore.Audio.Media.MIME_TYPE, "audio/wav")
            put(MediaStore.Audio.Media.RELATIVE_PATH, "${Environment.DIRECTORY_MUSIC}/PrudhviAudioFx")
            put(MediaStore.Audio.Media.IS_PENDING, 1)
        }
        val uri: Uri = resolver.insert(MediaStore.Audio.Media.EXTERNAL_CONTENT_URI, values)
            ?: throw IllegalStateException("MediaStore refused to create WAV entry")

        try {
            resolver.openOutputStream(uri)?.use { os ->
                os.write(buildWavHeader(sampleRate, samples.size * 2))
                writeShortArrayAsLittleEndian(os, samples)
                os.flush()
            } ?: throw IllegalStateException("Could not open WAV output stream")

            val publish = ContentValues().apply {
                put(MediaStore.Audio.Media.IS_PENDING, 0)
            }
            resolver.update(uri, publish, null, null)
            return "Music/PrudhviAudioFx/$fileName"
        } catch (t: Throwable) {
            runCatching { resolver.delete(uri, null, null) }
            throw t
        }
    }

    private fun writeLegacyFileWav(
        context: Context,
        fileName: String,
        sampleRate: Int,
        samples: ShortArray,
    ): String {
        val dir = File(
            context.getExternalFilesDir(Environment.DIRECTORY_MUSIC) ?: context.filesDir,
            "PrudhviAudioFx",
        )
        dir.mkdirs()
        val tmp = File(dir, "$fileName.tmp")
        val target = File(dir, fileName)
        try {
            FileOutputStream(tmp).use { fos ->
                fos.write(buildWavHeader(sampleRate, samples.size * 2))
                writeShortArrayAsLittleEndian(fos, samples)
                fos.fd.sync()
            }
            if (target.exists()) target.delete()
            if (!tmp.renameTo(target)) {
                tmp.copyTo(target, overwrite = true)
                tmp.delete()
            }
            return target.name
        } catch (t: Throwable) {
            runCatching { if (tmp.exists()) tmp.delete() }
            throw t
        }
    }

    @Suppress("unused")
    fun renderWavBytesForTest(pcmStereo: FloatArray, sampleRate: Int, state: OmniFxState): ByteArray {
        val rendered = renderPcm16(pcmStereo, sampleRate, state)
        val baos = ByteArrayOutputStream(44 + rendered.size * 2)
        baos.write(buildWavHeader(sampleRate, rendered.size * 2))
        writeShortArrayAsLittleEndian(baos, rendered)
        return baos.toByteArray()
    }
}
