package com.ghostcapture.app.capture

import android.Manifest
import android.annotation.SuppressLint
import android.content.Context
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.graphics.PixelFormat
import android.hardware.display.DisplayManager
import android.hardware.display.VirtualDisplay
import android.media.AudioAttributes
import android.media.AudioFormat
import android.media.AudioPlaybackCaptureConfiguration
import android.media.AudioRecord
import android.media.ImageReader
import android.media.MediaCodec
import android.media.MediaCodecInfo
import android.media.MediaFormat
import android.media.MediaMuxer
import android.media.projection.MediaProjection
import android.os.Handler
import android.os.HandlerThread
import android.os.Looper
import android.view.Surface
import androidx.core.content.ContextCompat
import com.ghostcapture.app.data.GhostSettings
import com.ghostcapture.app.data.MediaRepository
import com.ghostcapture.app.data.PendingRecordingTarget
import com.ghostcapture.app.data.RecordingResolution
import com.ghostcapture.app.util.CaptureMath
import com.ghostcapture.app.util.DisplayCompat
import com.ghostcapture.app.util.runSafely
import java.nio.ByteBuffer
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicBoolean

/**
 * Native H.264 + AAC MediaCodec + AudioPlaybackCapture + MediaMuxer recording engine.
 *
 * Key Android 10–16 safeguards:
 * 1. Registers [MediaProjection.Callback] BEFORE calling createVirtualDisplay() (mandatory on API 34+).
 * 2. Rebases both video (Surface/CLOCK_MONOTONIC) and audio (AudioRecord) timestamps onto a unified
 *    zero-based monotonic timeline so MP4 duration and A/V sync are always valid.
 * 3. Drains both encoders cleanly until BUFFER_FLAG_END_OF_STREAM (with safety timeout) before stopping MediaMuxer.
 * 4. Falls back to safe 720p @ 30fps / 6 Mbps if a device's hardware H.264 encoder rejects higher settings.
 */
class MediaProjectionRecorder(
    private val context: Context,
    private val mediaProjection: MediaProjection,
    private val settings: GhostSettings,
    private val onStoppedExternally: (saved: Boolean, message: String) -> Unit
) {
    private val isRunning = AtomicBoolean(false)
    private val isStopping = AtomicBoolean(false)
    private val muxerLock = Any()

    private var pendingTarget: PendingRecordingTarget? = null
    private var virtualDisplay: VirtualDisplay? = null
    private var videoEncoder: MediaCodec? = null
    private var videoSurface: Surface? = null
    private var audioEncoder: MediaCodec? = null
    private var audioRecord: AudioRecord? = null
    private var mediaMuxer: MediaMuxer? = null

    private var videoTrackIndex = -1
    private var audioTrackIndex = -1
    private var muxerStarted = false
    private var audioEnabled = false
    private var wroteAnyVideoFrame = false

    private var videoThread: Thread? = null
    private var audioReadThread: Thread? = null
    private var audioDrainThread: Thread? = null

    private var firstVideoPtsUs = -1L
    private var lastVideoPtsUs = -1L
    private var firstAudioPtsUs = -1L
    private var lastAudioPtsUs = -1L
    private var startTimeNs = 0L
    private var currentDensityDpi = 0

    private val projectionCallback = object : MediaProjection.Callback() {
        override fun onStop() {
            // Triggered when user locks screen or taps Android 15+ status bar recording chip
            if (isRunning.get() && !isStopping.get()) {
                val (saved, msg) = stopAndFinalize()
                onStoppedExternally(saved, msg)
            }
        }

        override fun onCapturedContentResize(width: Int, height: Int) {
            if (!isRunning.get() || isStopping.get()) return
            if (width <= 0 || height <= 0) return
            val (scaledW, scaledH) = CaptureMath.computeRecordingSize(
                width,
                height,
                settings.recordingResolution
            )
            val density = currentDensityDpi.takeIf { it > 0 }
                ?: DisplayCompat.getDisplaySpec(context).densityDpi
            runSafely {
                virtualDisplay?.resize(scaledW, scaledH, density)
            }
        }

        override fun onCapturedContentVisibilityChanged(isVisible: Boolean) {
            // Keep muxer alive while captured app temporarily changes visibility;
            // encoder pauses frames naturally and resumes cleanly when visible again.
        }
    }

    fun start(): Result<String> {
        if (!isRunning.compareAndSet(false, true)) {
            return Result.failure(IllegalStateException("Recording already in progress"))
        }

        return try {
            val (rawW, rawH, densityDpi) = readDisplaySpec(context)
            currentDensityDpi = densityDpi

            val target = MediaRepository.createPendingRecording(context)
                ?: throw IllegalStateException("Failed to create MediaStore MP4 entry")
            pendingTarget = target

            // 1. Register MediaProjection.Callback BEFORE creating VirtualDisplay (mandatory on Android 14+)
            mediaProjection.registerCallback(projectionCallback, Handler(Looper.getMainLooper()))

            // 2. Configure MediaMuxer directly on MediaStore ParcelFileDescriptor
            mediaMuxer = MediaMuxer(
                target.pfd.fileDescriptor,
                MediaMuxer.OutputFormat.MUXER_OUTPUT_MPEG_4
            )

            // 3. Configure H.264 Video Encoder (with safe 720p@30fps fallback for strict hardware codecs)
            val (width, height, vCodec, surface) = configureVideoEncoderWithFallback(rawW, rawH)
            videoEncoder = vCodec
            videoSurface = surface

            // 4. Configure Internal Audio Playback Capture + AAC Encoder (if enabled & permitted)
            audioEnabled = setupInternalAudioIfPermitted()

            // 5. Create VirtualDisplay feeding H.264 Surface
            virtualDisplay = mediaProjection.createVirtualDisplay(
                "GhostCaptureDisplay",
                width,
                height,
                densityDpi,
                DisplayManager.VIRTUAL_DISPLAY_FLAG_AUTO_MIRROR,
                surface,
                null,
                null
            )

            startTimeNs = System.nanoTime()

            // 6. Start real-time encoder drain loops
            videoThread = Thread(::drainVideoLoop, "GhostVideoDrain").apply { start() }
            if (audioEnabled) {
                audioReadThread = Thread(::feedAudioLoop, "GhostAudioFeed").apply { start() }
                audioDrainThread = Thread(::drainAudioLoop, "GhostAudioDrain").apply { start() }
            }

            Result.success(target.displayName)
        } catch (e: Exception) {
            stopAndFinalize()
            Result.failure(e)
        }
    }

    private data class ConfiguredVideoEncoder(
        val width: Int,
        val height: Int,
        val codec: MediaCodec,
        val surface: Surface
    )

    private fun configureVideoEncoderWithFallback(rawW: Int, rawH: Int): ConfiguredVideoEncoder {
        val (primaryW, primaryH) = CaptureMath.computeRecordingSize(
            rawW,
            rawH,
            settings.recordingResolution
        )
        val primaryFps = settings.recordingFps.coerceIn(24, 60)
        val primaryBitrate = settings.videoBitrateMbps.coerceIn(2, 24) * 1_000_000

        return try {
            createAndStartVideoEncoder(primaryW, primaryH, primaryFps, primaryBitrate)
        } catch (_: Exception) {
            val (fallbackW, fallbackH) = CaptureMath.computeRecordingSize(
                rawW,
                rawH,
                RecordingResolution.P720
            )
            createAndStartVideoEncoder(fallbackW, fallbackH, 30, 6_000_000)
        }
    }

    private fun createAndStartVideoEncoder(
        width: Int,
        height: Int,
        fps: Int,
        bitrate: Int
    ): ConfiguredVideoEncoder {
        val videoFormat = MediaFormat.createVideoFormat(
            MediaFormat.MIMETYPE_VIDEO_AVC,
            width,
            height
        ).apply {
            setInteger(
                MediaFormat.KEY_COLOR_FORMAT,
                MediaCodecInfo.CodecCapabilities.COLOR_FormatSurface
            )
            setInteger(MediaFormat.KEY_BIT_RATE, bitrate)
            setInteger(MediaFormat.KEY_FRAME_RATE, fps)
            setInteger(MediaFormat.KEY_I_FRAME_INTERVAL, 1)
        }
        val codec = MediaCodec.createEncoderByType(MediaFormat.MIMETYPE_VIDEO_AVC)
        try {
            codec.configure(videoFormat, null, null, MediaCodec.CONFIGURE_FLAG_ENCODE)
            val surface = codec.createInputSurface()
            codec.start()
            return ConfiguredVideoEncoder(width, height, codec, surface)
        } catch (e: Exception) {
            runSafely { codec.release() }
            throw e
        }
    }

    @SuppressLint("MissingPermission")
    private fun setupInternalAudioIfPermitted(): Boolean {
        if (!settings.captureInternalAudio) return false
        val hasAudioPerm = ContextCompat.checkSelfPermission(
            context,
            Manifest.permission.RECORD_AUDIO
        ) == PackageManager.PERMISSION_GRANTED
        if (!hasAudioPerm) return false

        return try {
            val sampleRate = 48_000
            val channelMask = AudioFormat.CHANNEL_IN_STEREO
            val encoding = AudioFormat.ENCODING_PCM_16BIT
            val minBuf = AudioRecord.getMinBufferSize(sampleRate, channelMask, encoding)
            if (minBuf <= 0) return false

            val playbackConfig = AudioPlaybackCaptureConfiguration.Builder(mediaProjection)
                .addMatchingUsage(AudioAttributes.USAGE_MEDIA)
                .addMatchingUsage(AudioAttributes.USAGE_GAME)
                .addMatchingUsage(AudioAttributes.USAGE_UNKNOWN)
                .build()

            val audioFormat = AudioFormat.Builder()
                .setEncoding(encoding)
                .setSampleRate(sampleRate)
                .setChannelMask(channelMask)
                .build()

            val recorder = AudioRecord.Builder()
                .setAudioFormat(audioFormat)
                .setBufferSizeInBytes(minBuf * 2)
                .setAudioPlaybackCaptureConfig(playbackConfig)
                .build()

            if (recorder.state != AudioRecord.STATE_INITIALIZED) {
                recorder.release()
                return false
            }

            val aacFormat = MediaFormat.createAudioFormat(
                MediaFormat.MIMETYPE_AUDIO_AAC,
                sampleRate,
                2
            ).apply {
                setInteger(
                    MediaFormat.KEY_AAC_PROFILE,
                    MediaCodecInfo.CodecProfileLevel.AACObjectLC
                )
                setInteger(MediaFormat.KEY_BIT_RATE, 128_000)
                setInteger(MediaFormat.KEY_MAX_INPUT_SIZE, minBuf * 2)
            }

            val aCodec = MediaCodec.createEncoderByType(MediaFormat.MIMETYPE_AUDIO_AAC)
            aCodec.configure(aacFormat, null, null, MediaCodec.CONFIGURE_FLAG_ENCODE)
            aCodec.start()
            recorder.startRecording()

            audioRecord = recorder
            audioEncoder = aCodec
            true
        } catch (_: Exception) {
            runSafely { audioRecord?.release() }
            runSafely { audioEncoder?.release() }
            audioRecord = null
            audioEncoder = null
            false
        }
    }

    private fun drainVideoLoop() {
        val codec = videoEncoder ?: return
        val bufferInfo = MediaCodec.BufferInfo()
        val formatWaitDeadlineNs = System.nanoTime() + TimeUnit.MILLISECONDS.toNanos(1200)
        var eosWaitDeadlineNs = Long.MAX_VALUE

        while (true) {
            if (!isRunning.get()) {
                if (eosWaitDeadlineNs == Long.MAX_VALUE) {
                    eosWaitDeadlineNs = System.nanoTime() + TimeUnit.MILLISECONDS.toNanos(2000)
                } else if (System.nanoTime() > eosWaitDeadlineNs) {
                    break
                }
            }

            val outIndex = try {
                codec.dequeueOutputBuffer(bufferInfo, 15_000L)
            } catch (_: Exception) {
                break
            }

            when {
                outIndex == MediaCodec.INFO_OUTPUT_FORMAT_CHANGED -> {
                    synchronized(muxerLock) {
                        if (videoTrackIndex == -1) {
                            videoTrackIndex = mediaMuxer?.addTrack(codec.outputFormat) ?: -1
                            tryStartMuxerLocked()
                        }
                    }
                }
                outIndex >= 0 -> {
                    val encodedData = codec.getOutputBuffer(outIndex)
                    if (encodedData != null) {
                        val isConfig = (bufferInfo.flags and MediaCodec.BUFFER_FLAG_CODEC_CONFIG) != 0
                        if (!isConfig && bufferInfo.size > 0) {
                            synchronized(muxerLock) {
                                // If audio hasn't emitted its format after 1.2s (e.g., opt-out app),
                                // start muxer with video track so recording never stalls.
                                if (!muxerStarted && videoTrackIndex != -1 &&
                                    (System.nanoTime() > formatWaitDeadlineNs || !isRunning.get())
                                ) {
                                    audioEnabled = false
                                    tryStartMuxerLocked(forceVideoOnly = true)
                                }
                                if (muxerStarted && videoTrackIndex != -1) {
                                    encodedData.position(bufferInfo.offset)
                                    encodedData.limit(bufferInfo.offset + bufferInfo.size)
                                    if (firstVideoPtsUs < 0L) {
                                        firstVideoPtsUs = bufferInfo.presentationTimeUs
                                    }
                                    val pts = CaptureMath.rebaseMonotonicPtsUs(
                                        rawPtsUs = bufferInfo.presentationTimeUs,
                                        basePtsUs = firstVideoPtsUs,
                                        lastPtsUs = lastVideoPtsUs
                                    )
                                    lastVideoPtsUs = pts
                                    bufferInfo.presentationTimeUs = pts
                                    runSafely {
                                        mediaMuxer?.writeSampleData(videoTrackIndex, encodedData, bufferInfo)
                                        wroteAnyVideoFrame = true
                                    }
                                }
                            }
                        }
                    }
                    runSafely { codec.releaseOutputBuffer(outIndex, false) }
                    if ((bufferInfo.flags and MediaCodec.BUFFER_FLAG_END_OF_STREAM) != 0) {
                        break
                    }
                }
                outIndex == MediaCodec.INFO_TRY_AGAIN_LATER -> {
                    // Continue waiting for EOS until eosWaitDeadlineNs when stopping
                }
            }
        }
    }

    private fun feedAudioLoop() {
        val recorder = audioRecord ?: return
        val codec = audioEncoder ?: return
        val readBuf = ByteArray(4096)

        while (isRunning.get()) {
            val bytesRead = try {
                recorder.read(readBuf, 0, readBuf.size)
            } catch (_: Exception) {
                break
            }
            if (bytesRead <= 0) continue

            val inIndex = try {
                codec.dequeueInputBuffer(10_000L)
            } catch (_: Exception) {
                break
            }
            if (inIndex >= 0) {
                val inputBuf = codec.getInputBuffer(inIndex) ?: continue
                inputBuf.clear()
                val toWrite = minOf(bytesRead, inputBuf.remaining())
                inputBuf.put(readBuf, 0, toWrite)
                val ptsUs = (System.nanoTime() - startTimeNs) / 1000L
                runSafely {
                    codec.queueInputBuffer(inIndex, 0, toWrite, ptsUs, 0)
                }
            }
        }

        // Signal End-Of-Stream to AAC encoder so drainAudioLoop finishes cleanly
        runSafely {
            val eosIndex = codec.dequeueInputBuffer(15_000L)
            if (eosIndex >= 0) {
                val ptsUs = (System.nanoTime() - startTimeNs) / 1000L
                codec.queueInputBuffer(
                    eosIndex,
                    0,
                    0,
                    ptsUs,
                    MediaCodec.BUFFER_FLAG_END_OF_STREAM
                )
            }
        }
    }

    private fun drainAudioLoop() {
        val codec = audioEncoder ?: return
        val bufferInfo = MediaCodec.BufferInfo()
        var eosWaitDeadlineNs = Long.MAX_VALUE

        while (true) {
            if (!isRunning.get()) {
                if (eosWaitDeadlineNs == Long.MAX_VALUE) {
                    eosWaitDeadlineNs = System.nanoTime() + TimeUnit.MILLISECONDS.toNanos(1500)
                } else if (System.nanoTime() > eosWaitDeadlineNs) {
                    break
                }
            }

            val outIndex = try {
                codec.dequeueOutputBuffer(bufferInfo, 15_000L)
            } catch (_: Exception) {
                break
            }

            when {
                outIndex == MediaCodec.INFO_OUTPUT_FORMAT_CHANGED -> {
                    synchronized(muxerLock) {
                        if (audioTrackIndex == -1 && !muxerStarted) {
                            audioTrackIndex = mediaMuxer?.addTrack(codec.outputFormat) ?: -1
                            tryStartMuxerLocked()
                        }
                    }
                }
                outIndex >= 0 -> {
                    val encodedData = codec.getOutputBuffer(outIndex)
                    if (encodedData != null) {
                        val isConfig = (bufferInfo.flags and MediaCodec.BUFFER_FLAG_CODEC_CONFIG) != 0
                        if (!isConfig && bufferInfo.size > 0) {
                            synchronized(muxerLock) {
                                if (muxerStarted && audioTrackIndex != -1) {
                                    encodedData.position(bufferInfo.offset)
                                    encodedData.limit(bufferInfo.offset + bufferInfo.size)
                                    if (firstAudioPtsUs < 0L) {
                                        firstAudioPtsUs = bufferInfo.presentationTimeUs
                                    }
                                    val pts = CaptureMath.rebaseMonotonicPtsUs(
                                        rawPtsUs = bufferInfo.presentationTimeUs,
                                        basePtsUs = firstAudioPtsUs,
                                        lastPtsUs = lastAudioPtsUs
                                    )
                                    lastAudioPtsUs = pts
                                    bufferInfo.presentationTimeUs = pts
                                    runSafely {
                                        mediaMuxer?.writeSampleData(audioTrackIndex, encodedData, bufferInfo)
                                    }
                                }
                            }
                        }
                    }
                    runSafely { codec.releaseOutputBuffer(outIndex, false) }
                    if ((bufferInfo.flags and MediaCodec.BUFFER_FLAG_END_OF_STREAM) != 0) {
                        break
                    }
                }
                outIndex == MediaCodec.INFO_TRY_AGAIN_LATER -> {
                    // Continue waiting for EOS until eosWaitDeadlineNs when stopping
                }
            }
        }
    }

    private fun tryStartMuxerLocked(forceVideoOnly: Boolean = false) {
        if (muxerStarted) return
        val videoReady = videoTrackIndex != -1
        val audioReady = !audioEnabled || forceVideoOnly || audioTrackIndex != -1
        if (videoReady && audioReady) {
            runSafely {
                mediaMuxer?.start()
                muxerStarted = true
            }
        }
    }

    fun stopAndFinalize(): Pair<Boolean, String> {
        if (!isStopping.compareAndSet(false, true)) {
            return false to "Recording already finalizing."
        }
        isRunning.set(false)

        // Signal EOS to encoders BEFORE joining drain threads so final frames flush into MP4
        runSafely { videoEncoder?.signalEndOfInputStream() }
        runSafely { audioRecord?.stop() }

        runSafely { videoThread?.join(2500) }
        runSafely { audioReadThread?.join(1500) }
        runSafely { audioDrainThread?.join(1500) }

        runSafely { virtualDisplay?.release() }
        virtualDisplay = null

        runSafely { videoSurface?.release() }
        videoSurface = null

        runSafely {
            videoEncoder?.stop()
            videoEncoder?.release()
        }
        videoEncoder = null

        runSafely {
            audioRecord?.release()
        }
        audioRecord = null

        runSafely {
            audioEncoder?.stop()
            audioEncoder?.release()
        }
        audioEncoder = null

        var savedOk = false
        synchronized(muxerLock) {
            if (muxerStarted && wroteAnyVideoFrame) {
                savedOk = runCatching {
                    mediaMuxer?.stop()
                    true
                }.getOrDefault(false)
            }
            runSafely { mediaMuxer?.release() }
            mediaMuxer = null
        }

        runSafely { mediaProjection.unregisterCallback(projectionCallback) }
        runSafely { mediaProjection.stop() }

        val target = pendingTarget
        pendingTarget = null
        runSafely { target?.pfd?.close() }

        val durationMs = if (lastVideoPtsUs > 0L) lastVideoPtsUs / 1000L else 0L

        return if (target != null && savedOk && MediaRepository.finalizeRecording(context, target.uri, durationMs)) {
            true to "Recording saved to Movies/Recordings/${target.displayName}"
        } else {
            if (target != null) {
                MediaRepository.discardRecording(context, target.uri)
            }
            false to "Recording ended without capturable frames."
        }
    }

    companion object {
        fun readDisplaySpec(context: Context): Triple<Int, Int, Int> {
            val spec = DisplayCompat.getDisplaySpec(context)
            return Triple(spec.width, spec.height, spec.densityDpi)
        }

        /**
         * MediaProjection + ImageReader single-frame capture utility (kept safe with timeout & bounds checks).
         */
        fun captureSingleFrameScreenshot(
            context: Context,
            mediaProjection: MediaProjection,
            onDone: (success: Boolean, message: String) -> Unit
        ) {
            val (width, height, density) = readDisplaySpec(context)
            val handlerThread = HandlerThread("GhostFallbackShot").apply { start() }
            val handler = Handler(handlerThread.looper)
            val captured = AtomicBoolean(false)

            val imageReader = ImageReader.newInstance(width, height, PixelFormat.RGBA_8888, 2)
            var vDisplay: VirtualDisplay? = null

            val cleanup = {
                runSafely { vDisplay?.release() }
                runSafely { imageReader.close() }
                runSafely { mediaProjection.stop() }
                runSafely { handlerThread.quitSafely() }
            }

            val callback = object : MediaProjection.Callback() {
                override fun onStop() {
                    if (captured.compareAndSet(false, true)) {
                        cleanup()
                        onDone(false, "Screenshot interrupted by system.")
                    }
                }
            }

            // Safety timeout in case GPU never delivers a frame on a static screen
            handler.postDelayed({
                if (captured.compareAndSet(false, true)) {
                    runSafely { mediaProjection.unregisterCallback(callback) }
                    cleanup()
                    onDone(false, "Screenshot timed out waiting for screen frame.")
                }
            }, 5000L)

            // Mandatory on Android 14+ before createVirtualDisplay()
            mediaProjection.registerCallback(callback, handler)

            imageReader.setOnImageAvailableListener({ reader ->
                if (!captured.compareAndSet(false, true)) return@setOnImageAvailableListener
                val image = runCatching { reader.acquireLatestImage() }.getOrNull()
                if (image == null) {
                    runSafely { mediaProjection.unregisterCallback(callback) }
                    cleanup()
                    onDone(false, "No frame available.")
                    return@setOnImageAvailableListener
                }
                var rawBitmap: Bitmap? = null
                var croppedBitmap: Bitmap? = null
                try {
                    val imgW = image.width.coerceAtLeast(1)
                    val imgH = image.height.coerceAtLeast(1)
                    val plane = image.planes[0]
                    val buffer: ByteBuffer = plane.buffer
                    val pixelStride = plane.pixelStride.coerceAtLeast(1)
                    val rowStride = plane.rowStride
                    val rowPadding = (rowStride - pixelStride * imgW).coerceAtLeast(0)
                    rawBitmap = Bitmap.createBitmap(
                        imgW + rowPadding / pixelStride,
                        imgH,
                        Bitmap.Config.ARGB_8888
                    )
                    rawBitmap.copyPixelsFromBuffer(buffer)
                    croppedBitmap = Bitmap.createBitmap(rawBitmap, 0, 0, imgW, imgH)
                    val uri = MediaRepository.saveScreenshotBitmap(context, croppedBitmap)
                    if (uri != null) {
                        onDone(true, "Screenshot saved to Pictures/Screenshots")
                    } else {
                        onDone(false, "Could not write screenshot to Gallery.")
                    }
                } catch (e: Exception) {
                    onDone(false, "Screenshot failed: ${e.message ?: "unknown"}")
                } finally {
                    croppedBitmap?.recycle()
                    rawBitmap?.recycle()
                    image.close()
                    runSafely { mediaProjection.unregisterCallback(callback) }
                    cleanup()
                }
            }, handler)

            vDisplay = mediaProjection.createVirtualDisplay(
                "GhostSingleShot",
                width,
                height,
                density,
                DisplayManager.VIRTUAL_DISPLAY_FLAG_AUTO_MIRROR,
                imageReader.surface,
                null,
                handler
            )
        }
    }
}
