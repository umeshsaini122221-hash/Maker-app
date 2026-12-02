package com.example.services

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.LinearGradient
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.Shader
import android.media.MediaCodec
import android.media.MediaCodecInfo
import android.media.MediaFormat
import android.media.MediaMuxer
import android.text.Layout
import android.text.StaticLayout
import android.text.TextPaint
import android.util.Log
import com.example.data.model.MusicPreset
import com.example.data.model.RenderMode
import com.example.data.model.SceneMediaType
import com.example.data.model.StudioSettings
import com.example.data.model.SubtitleStyle
import com.example.data.model.TransitionStyle
import com.example.data.model.VideoProject
import com.example.data.model.VideoScene
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONArray
import org.json.JSONObject
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.FileOutputStream
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.util.concurrent.TimeUnit
import kotlin.coroutines.coroutineContext
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin

data class RenderProgress(
    val progress: Float,
    val stageLabel: String
)

data class RenderResult(
    val filePath: String,
    val durationSec: Long,
    val fileSizeBytes: Long,
    val renderMode: RenderMode,
    val warnings: List<String> = emptyList()
)

interface RenderService {
    suspend fun renderProjectToMp4(
        context: Context,
        project: VideoProject,
        scenes: List<VideoScene>,
        voiceService: VoiceService,
        settings: StudioSettings,
        useCloudRender: Boolean,
        onProgress: (RenderProgress) -> Unit
    ): RenderResult
}

class OnDeviceMp4RenderService(
    private val httpClient: OkHttpClient = OkHttpClient.Builder()
        .connectTimeout(20, TimeUnit.SECONDS)
        .readTimeout(120, TimeUnit.SECONDS)
        .build()
) : RenderService {

    override suspend fun renderProjectToMp4(
        context: Context,
        project: VideoProject,
        scenes: List<VideoScene>,
        voiceService: VoiceService,
        settings: StudioSettings,
        useCloudRender: Boolean,
        onProgress: (RenderProgress) -> Unit
    ): RenderResult = withContext(Dispatchers.Default) {
        if (scenes.isEmpty()) {
            throw IllegalArgumentException("Project has no scenes to render.")
        }

        if (useCloudRender) {
            val endpoint = settings.cloudRenderEndpoint.trim()
            if (endpoint.isBlank() || !endpoint.startsWith("https://")) {
                throw IllegalStateException(
                    "Cloud rendering requires a secure HTTPS render backend URL (with FFmpeg/storage & paid server credits). Configure it in Settings or use On-Device MP4 Rendering."
                )
            }
            return@withContext callCloudRenderServer(context, endpoint, project, scenes, onProgress)
        }

        val warnings = mutableListOf<String>()
        val aspect = project.aspectRatioEnum
        val width = aspect.widthPx
        val height = aspect.heightPx
        val fps = 24
        val outDir = File(context.filesDir, "studio_exports").apply { mkdirs() }
        val outFile = File(outDir, "maker_video_${project.id}_${System.currentTimeMillis()}.mp4")
        if (outFile.exists()) outFile.delete()

        // 1. Synthesize Voiceover WAVs per scene and assemble PCM timeline
        val totalDurationSec = scenes.sumOf { it.durationSec.coerceAtLeast(2L) }
        val sampleRate = 44100
        val totalAudioSamples = (totalDurationSec * sampleRate).toInt()
        val mixedPcm = FloatArray(totalAudioSamples)

        onProgress(RenderProgress(0.05f, "Synthesizing scene narration audio..."))
        var sampleCursor = 0
        scenes.forEachIndexed { index, scene ->
            coroutineContext.ensureActive()
            val sceneSamplesCount = (scene.durationSec.coerceAtLeast(2L) * sampleRate).toInt()
            val narration = scene.narrationText.trim()
            if (narration.isNotEmpty()) {
                try {
                    val wavPath = voiceService.synthesizeToWavFile(
                        context = context,
                        projectId = project.id,
                        sceneId = scene.id.ifBlank { "s_$index" },
                        text = narration,
                        language = project.languageEnum,
                        voiceId = project.voiceId,
                        speed = project.voiceSpeed.toFloat()
                    )
                    if (wavPath.isNotBlank()) {
                        val pcm = readWavAsMono44100(File(wavPath))
                        val vol = project.voiceVolume.toFloat().coerceIn(0f, 1f)
                        val copyLen = min(pcm.size, min(sceneSamplesCount, totalAudioSamples - sampleCursor))
                        for (i in 0 until copyLen) {
                            mixedPcm[sampleCursor + i] += pcm[i] * vol
                        }
                    }
                } catch (e: CancellationException) {
                    throw e
                } catch (e: Exception) {
                    Log.w(TAG, "TTS synthesis warning on scene ${index + 1}: ${e.message}")
                    warnings.add("Scene ${index + 1} voiceover skipped (${e.message ?: "TTS unavailable"}). Rendered without narration on this scene.")
                }
            }
            sampleCursor += sceneSamplesCount
            val pct = 0.05f + 0.20f * ((index + 1).toFloat() / scenes.size.toFloat())
            onProgress(RenderProgress(pct, "Prepared audio for scene ${index + 1}/${scenes.size}"))
        }

        // 2. Mix optional background music
        val musicPreset = project.musicPresetEnum
        if (musicPreset != MusicPreset.NONE && project.musicVolume > 0.01) {
            onProgress(RenderProgress(0.28f, "Mixing ${musicPreset.label} soundtrack..."))
            mixBackgroundMusic(mixedPcm, sampleRate, musicPreset, project.musicVolume.toFloat())
        }

        // Convert float PCM to 16-bit PCM byte array
        val pcmBytes = ByteArray(mixedPcm.size * 2)
        val bb = ByteBuffer.wrap(pcmBytes).order(ByteOrder.LITTLE_ENDIAN)
        for (sample in mixedPcm) {
            val clamped = (sample.coerceIn(-0.98f, 0.98f) * 32767f).toInt().toShort()
            bb.putShort(clamped)
        }

        // 3. Load scene bitmaps
        onProgress(RenderProgress(0.32f, "Loading scene visuals..."))
        val sceneBitmaps = scenes.map { scene ->
            loadScaledBitmap(scene.localAssetPath, width, height)
        }

        // 4. Configure MediaCodec Video (H.264), Audio (AAC), and MediaMuxer
        onProgress(RenderProgress(0.36f, "Initializing H.264 & AAC MP4 encoders..."))
        var videoEncoder: MediaCodec? = null
        var audioEncoder: MediaCodec? = null
        var muxer: MediaMuxer? = null

        try {
            val videoFormat = MediaFormat.createVideoFormat(MediaFormat.MIMETYPE_VIDEO_AVC, width, height).apply {
                setInteger(MediaFormat.KEY_COLOR_FORMAT, MediaCodecInfo.CodecCapabilities.COLOR_FormatSurface)
                setInteger(MediaFormat.KEY_BIT_RATE, 3_000_000)
                setInteger(MediaFormat.KEY_FRAME_RATE, fps)
                setInteger(MediaFormat.KEY_I_FRAME_INTERVAL, 1)
            }
            videoEncoder = MediaCodec.createEncoderByType(MediaFormat.MIMETYPE_VIDEO_AVC)
            videoEncoder.configure(videoFormat, null, null, MediaCodec.CONFIGURE_FLAG_ENCODE)
            val inputSurface = videoEncoder.createInputSurface()
            videoEncoder.start()

            val audioFormat = MediaFormat.createAudioFormat(MediaFormat.MIMETYPE_AUDIO_AAC, sampleRate, 1).apply {
                setInteger(MediaFormat.KEY_AAC_PROFILE, MediaCodecInfo.CodecProfileLevel.AACObjectLC)
                setInteger(MediaFormat.KEY_BIT_RATE, 96_000)
                setInteger(MediaFormat.KEY_MAX_INPUT_SIZE, 16384)
            }
            audioEncoder = MediaCodec.createEncoderByType(MediaFormat.MIMETYPE_AUDIO_AAC)
            audioEncoder.configure(audioFormat, null, null, MediaCodec.CONFIGURE_FLAG_ENCODE)
            audioEncoder.start()

            muxer = MediaMuxer(outFile.absolutePath, MediaMuxer.OutputFormat.MUXER_OUTPUT_MPEG_4)
            var videoTrackIndex = -1
            var audioTrackIndex = -1
            var muxerStarted = false

            // Wait for initial output formats or drain incrementally
            val videoInfo = MediaCodec.BufferInfo()
            val audioInfo = MediaCodec.BufferInfo()
            var encodedVideoFrames = 0L
            val frameDurationUs = 1_000_000L / fps

            // Helper to drain video encoder safely
            fun drainVideo(endOfStream: Boolean) {
                if (endOfStream) {
                    videoEncoder.signalEndOfInputStream()
                }
                while (true) {
                    val outIndex = videoEncoder.dequeueOutputBuffer(videoInfo, if (endOfStream) 10_000L else 0L)
                    when {
                        outIndex == MediaCodec.INFO_TRY_AGAIN_LATER -> {
                            if (!endOfStream) break
                        }
                        outIndex == MediaCodec.INFO_OUTPUT_FORMAT_CHANGED -> {
                            if (!muxerStarted) {
                                videoTrackIndex = muxer.addTrack(videoEncoder.outputFormat)
                                if (videoTrackIndex >= 0 && audioTrackIndex >= 0) {
                                    muxer.start()
                                    muxerStarted = true
                                }
                            }
                        }
                        outIndex >= 0 -> {
                            val encodedData = videoEncoder.getOutputBuffer(outIndex)
                            if (encodedData != null && (videoInfo.flags and MediaCodec.BUFFER_FLAG_CODEC_CONFIG) == 0 && videoInfo.size > 0) {
                                if (muxerStarted) {
                                    encodedData.position(videoInfo.offset)
                                    encodedData.limit(videoInfo.offset + videoInfo.size)
                                    videoInfo.presentationTimeUs = encodedVideoFrames * frameDurationUs
                                    encodedVideoFrames++
                                    muxer.writeSampleData(videoTrackIndex, encodedData, videoInfo)
                                }
                            }
                            videoEncoder.releaseOutputBuffer(outIndex, false)
                            if ((videoInfo.flags and MediaCodec.BUFFER_FLAG_END_OF_STREAM) != 0) break
                        }
                    }
                }
            }

            // Encode audio first up to format changed so muxer starts cleanly, or encode in chunks
            var audioByteOffset = 0
            var audioSamplesWritten = 0L
            var audioEosSent = false
            var audioEosDone = false

            fun pumpAudio(waitForAll: Boolean) {
                while (!audioEosDone) {
                    if (!audioEosSent) {
                        val inIdx = audioEncoder.dequeueInputBuffer(if (waitForAll) 10_000L else 0L)
                        if (inIdx >= 0) {
                            val inBuf = audioEncoder.getInputBuffer(inIdx)!!
                            inBuf.clear()
                            if (audioByteOffset < pcmBytes.size) {
                                val chunk = min(inBuf.remaining(), pcmBytes.size - audioByteOffset)
                                inBuf.put(pcmBytes, audioByteOffset, chunk)
                                val ptsUs = (audioSamplesWritten * 1_000_000L) / sampleRate
                                audioEncoder.queueInputBuffer(inIdx, 0, chunk, ptsUs, 0)
                                audioByteOffset += chunk
                                audioSamplesWritten += (chunk / 2)
                            } else {
                                val ptsUs = (audioSamplesWritten * 1_000_000L) / sampleRate
                                audioEncoder.queueInputBuffer(inIdx, 0, 0, ptsUs, MediaCodec.BUFFER_FLAG_END_OF_STREAM)
                                audioEosSent = true
                            }
                        }
                    }

                    val outIdx = audioEncoder.dequeueOutputBuffer(audioInfo, if (waitForAll) 10_000L else 0L)
                    when {
                        outIdx == MediaCodec.INFO_TRY_AGAIN_LATER -> {
                            if (!waitForAll || audioByteOffset < pcmBytes.size) break
                        }
                        outIdx == MediaCodec.INFO_OUTPUT_FORMAT_CHANGED -> {
                            if (!muxerStarted) {
                                audioTrackIndex = muxer.addTrack(audioEncoder.outputFormat)
                                if (videoTrackIndex >= 0 && audioTrackIndex >= 0) {
                                    muxer.start()
                                    muxerStarted = true
                                }
                            }
                        }
                        outIdx >= 0 -> {
                            val outBuf = audioEncoder.getOutputBuffer(outIdx)
                            if (outBuf != null && (audioInfo.flags and MediaCodec.BUFFER_FLAG_CODEC_CONFIG) == 0 && audioInfo.size > 0) {
                                if (muxerStarted) {
                                    outBuf.position(audioInfo.offset)
                                    outBuf.limit(audioInfo.offset + audioInfo.size)
                                    muxer.writeSampleData(audioTrackIndex, outBuf, audioInfo)
                                }
                            }
                            audioEncoder.releaseOutputBuffer(outIdx, false)
                            if ((audioInfo.flags and MediaCodec.BUFFER_FLAG_END_OF_STREAM) != 0) {
                                audioEosDone = true
                                break
                            }
                        }
                    }
                    if (!waitForAll && audioTrackIndex >= 0) break
                }
            }

            // Prime audio format track
            val pendingAudioSamples = mutableListOf<Pair<ByteArray, MediaCodec.BufferInfo>>()
            // Wait until audio format is registered by feeding initial audio frames
            while (audioTrackIndex < 0 && !audioEosDone) {
                val inIdx = audioEncoder.dequeueInputBuffer(10_000L)
                if (inIdx >= 0) {
                    val inBuf = audioEncoder.getInputBuffer(inIdx)!!
                    inBuf.clear()
                    if (audioByteOffset < pcmBytes.size) {
                        val chunk = min(inBuf.remaining(), pcmBytes.size - audioByteOffset)
                        inBuf.put(pcmBytes, audioByteOffset, chunk)
                        val ptsUs = (audioSamplesWritten * 1_000_000L) / sampleRate
                        audioEncoder.queueInputBuffer(inIdx, 0, chunk, ptsUs, 0)
                        audioByteOffset += chunk
                        audioSamplesWritten += (chunk / 2)
                    } else {
                        val ptsUs = (audioSamplesWritten * 1_000_000L) / sampleRate
                        audioEncoder.queueInputBuffer(inIdx, 0, 0, ptsUs, MediaCodec.BUFFER_FLAG_END_OF_STREAM)
                        audioEosSent = true
                    }
                }
                val outIdx = audioEncoder.dequeueOutputBuffer(audioInfo, 10_000L)
                if (outIdx == MediaCodec.INFO_OUTPUT_FORMAT_CHANGED) {
                    audioTrackIndex = muxer.addTrack(audioEncoder.outputFormat)
                } else if (outIdx >= 0) {
                    val outBuf = audioEncoder.getOutputBuffer(outIdx)
                    if (outBuf != null && (audioInfo.flags and MediaCodec.BUFFER_FLAG_CODEC_CONFIG) == 0 && audioInfo.size > 0) {
                        val copy = ByteArray(audioInfo.size)
                        outBuf.position(audioInfo.offset)
                        outBuf.get(copy)
                        val cloneInfo = MediaCodec.BufferInfo().apply {
                            set(0, copy.size, audioInfo.presentationTimeUs, audioInfo.flags)
                        }
                        pendingAudioSamples.add(copy to cloneInfo)
                    }
                    audioEncoder.releaseOutputBuffer(outIdx, false)
                    if ((audioInfo.flags and MediaCodec.BUFFER_FLAG_END_OF_STREAM) != 0) audioEosDone = true
                }
            }

            // Render every video frame onto inputSurface
            val totalFrames = (totalDurationSec * fps).toInt()
            var renderedFrames = 0
            val transitionFrames = 10

            for (sceneIndex in scenes.indices) {
                val scene = scenes[sceneIndex]
                val sceneFrames = (scene.durationSec.coerceAtLeast(2L) * fps).toInt()
                val currentBmp = sceneBitmaps[sceneIndex]
                val prevBmp = if (sceneIndex > 0) sceneBitmaps[sceneIndex - 1] else null

                for (frameInScene in 0 until sceneFrames) {
                    coroutineContext.ensureActive()
                    val canvas = inputSurface.lockCanvas(null)
                    try {
                        drawSceneFrame(
                            canvas = canvas,
                            width = width,
                            height = height,
                            scene = scene,
                            bitmap = currentBmp,
                            prevBitmap = prevBmp,
                            frameInScene = frameInScene,
                            sceneFrames = sceneFrames,
                            transitionStyle = project.transitionStyleEnum,
                            transitionFrames = transitionFrames,
                            subtitlesEnabled = project.subtitlesEnabled,
                            subtitleStyle = project.subtitleStyleEnum
                        )
                    } finally {
                        inputSurface.unlockCanvasAndPost(canvas)
                    }

                    // Drain video encoder (wait on first frames until muxer starts)
                    var attempts = 0
                    while (!muxerStarted && attempts < 20) {
                        drainVideo(false)
                        if (muxerStarted) {
                            // Flush buffered initial audio packets
                            for ((bytes, info) in pendingAudioSamples) {
                                muxer.writeSampleData(audioTrackIndex, ByteBuffer.wrap(bytes), info)
                            }
                            pendingAudioSamples.clear()
                        } else {
                            attempts++
                            Thread.sleep(5)
                        }
                    }
                    drainVideo(false)
                    if (muxerStarted) {
                        pumpAudio(false)
                    }

                    renderedFrames++
                    if (renderedFrames % 6 == 0 || renderedFrames == totalFrames) {
                        val progress = 0.38f + 0.56f * (renderedFrames.toFloat() / totalFrames.toFloat())
                        onProgress(
                            RenderProgress(
                                progress.coerceIn(0.38f, 0.94f),
                                "Rendering Scene ${sceneIndex + 1}/${scenes.size} (${(renderedFrames * 100 / totalFrames)}%)"
                            )
                        )
                    }
                }
            }

            onProgress(RenderProgress(0.95f, "Finalizing MP4 container..."))
            drainVideo(true)
            pumpAudio(true)
            if (muxerStarted) {
                muxer.stop()
            }
            inputSurface.release()

            onProgress(RenderProgress(1.0f, "MP4 render complete!"))
            RenderResult(
                filePath = outFile.absolutePath,
                durationSec = totalDurationSec,
                fileSizeBytes = outFile.length(),
                renderMode = RenderMode.ON_DEVICE_MP4,
                warnings = warnings
            )
        } catch (e: CancellationException) {
            if (outFile.exists()) outFile.delete()
            throw e
        } catch (e: Exception) {
            Log.e(TAG, "MP4 rendering failed", e)
            if (outFile.exists()) outFile.delete()
            throw IllegalStateException("MP4 render failed: ${e.localizedMessage ?: "Codec error"}", e)
        } finally {
            sceneBitmaps.forEach { it?.recycle() }
            try { videoEncoder?.stop() } catch (_: Exception) {}
            try { videoEncoder?.release() } catch (_: Exception) {}
            try { audioEncoder?.stop() } catch (_: Exception) {}
            try { audioEncoder?.release() } catch (_: Exception) {}
            try { muxer?.release() } catch (_: Exception) {}
        }
    }

    private suspend fun callCloudRenderServer(
        context: Context,
        endpoint: String,
        project: VideoProject,
        scenes: List<VideoScene>,
        onProgress: (RenderProgress) -> Unit
    ): RenderResult = withContext(Dispatchers.IO) {
        onProgress(RenderProgress(0.15f, "Submitting project to Cloud Render Server..."))
        val payload = JSONObject().apply {
            put("projectId", project.id)
            put("title", project.title)
            put("aspectRatio", project.aspectRatio)
            put("language", project.language)
            put("transitionStyle", project.transitionStyle)
            put("subtitlesEnabled", project.subtitlesEnabled)
            put("scenes", JSONArray().apply {
                scenes.forEach { s ->
                    put(JSONObject().apply {
                        put("title", s.title)
                        put("narrationText", s.narrationText)
                        put("visualPrompt", s.visualPrompt)
                        put("mediaType", s.mediaType)
                        put("durationSec", s.durationSec)
                    })
                }
            })
        }.toString()

        val req = Request.Builder()
            .url(endpoint)
            .post(payload.toRequestBody("application/json; charset=utf-8".toMediaType()))
            .build()

        httpClient.newCall(req).execute().use { resp ->
            if (!resp.isSuccessful) {
                throw IllegalStateException("Cloud render server returned HTTP ${resp.code}.")
            }
            val json = JSONObject(resp.body?.string().orEmpty())
            val mp4Url = json.optString("mp4Url")
            if (mp4Url.isBlank()) {
                throw IllegalStateException("Cloud render server did not return an mp4Url.")
            }
            onProgress(RenderProgress(0.70f, "Downloading rendered MP4 from cloud..."))
            val outDir = File(context.filesDir, "studio_exports").apply { mkdirs() }
            val outFile = File(outDir, "cloud_video_${project.id}_${System.currentTimeMillis()}.mp4")
            httpClient.newCall(Request.Builder().url(mp4Url).build()).execute().use { dl ->
                if (!dl.isSuccessful) throw IllegalStateException("Cloud MP4 download failed (${dl.code})")
                dl.body?.byteStream()?.use { input ->
                    FileOutputStream(outFile).use { output -> input.copyTo(output) }
                }
            }
            onProgress(RenderProgress(1.0f, "Cloud MP4 downloaded!"))
            RenderResult(
                filePath = outFile.absolutePath,
                durationSec = scenes.sumOf { it.durationSec },
                fileSizeBytes = outFile.length(),
                renderMode = RenderMode.CLOUD_SERVER
            )
        }
    }

    private fun drawSceneFrame(
        canvas: Canvas,
        width: Int,
        height: Int,
        scene: VideoScene,
        bitmap: Bitmap?,
        prevBitmap: Bitmap?,
        frameInScene: Int,
        sceneFrames: Int,
        transitionStyle: TransitionStyle,
        transitionFrames: Int,
        subtitlesEnabled: Boolean,
        subtitleStyle: SubtitleStyle
    ) {
        canvas.drawColor(Color.rgb(7, 11, 18))
        val progress = frameInScene.toFloat() / max(1, sceneFrames - 1).toFloat()
        val isMotionClip = scene.mediaTypeEnum == SceneMediaType.VIDEO_CLIP

        // Base visual draw with Ken Burns or kinetic motion
        if (bitmap != null) {
            val scale = if (isMotionClip) {
                1.04f + 0.14f * progress
            } else {
                1.00f + 0.06f * progress
            }
            val panX = if (isMotionClip) {
                (sin(progress * PI).toFloat() * width * 0.035f)
            } else 0f
            val panY = if (isMotionClip) {
                (-progress * height * 0.02f)
            } else 0f

            drawTransformedBitmap(canvas, bitmap, width, height, scale, panX, panY, 255)

            if (isMotionClip) {
                // Subtle kinetic neon sky-blue lens sweep on moving clips
                val sweepX = width * progress
                val sweepPaint = Paint().apply {
                    shader = LinearGradient(
                        sweepX - width * 0.25f, 0f,
                        sweepX + width * 0.25f, height.toFloat(),
                        intArrayOf(
                            Color.TRANSPARENT,
                            Color.argb(36, 56, 189, 248),
                            Color.TRANSPARENT
                        ),
                        null,
                        Shader.TileMode.CLAMP
                    )
                }
                canvas.drawRect(0f, 0f, width.toFloat(), height.toFloat(), sweepPaint)
            }
        } else {
            drawFallbackStudioCard(canvas, width, height, scene, progress)
        }

        // Apply scene transition over first transitionFrames
        if (prevBitmap != null && frameInScene < transitionFrames && transitionStyle != TransitionStyle.NONE) {
            val t = 1f - (frameInScene.toFloat() / transitionFrames.toFloat())
            when (transitionStyle) {
                TransitionStyle.FADE -> {
                    drawTransformedBitmap(canvas, prevBitmap, width, height, 1.05f, 0f, 0f, (t * 255).toInt())
                }
                TransitionStyle.SLIDE -> {
                    drawTransformedBitmap(canvas, prevBitmap, width, height, 1.02f, -width * (1f - t), 0f, (t * 255).toInt())
                }
                TransitionStyle.ZOOM_CUT -> {
                    val zoom = 1.05f + (1f - t) * 0.25f
                    drawTransformedBitmap(canvas, prevBitmap, width, height, zoom, 0f, 0f, (t * 220).toInt())
                }
                TransitionStyle.NONE -> Unit
            }
        }

        // Subtle top-left badge for moving clip vs image during render? No—keep final YouTube video clean and broadcast-ready!
        // Burned-in subtitles
        if (subtitlesEnabled && scene.narrationText.isNotBlank()) {
            drawSubtitles(canvas, width, height, scene.narrationText, subtitleStyle)
        }
    }

    private fun drawTransformedBitmap(
        canvas: Canvas,
        bmp: Bitmap,
        width: Int,
        height: Int,
        scale: Float,
        offsetX: Float,
        offsetY: Float,
        alpha: Int
    ) {
        val paint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG).apply {
            this.alpha = alpha.coerceIn(0, 255)
        }
        val matrix = Matrix()
        val cx = width / 2f
        val cy = height / 2f
        matrix.postScale(scale, scale, cx, cy)
        matrix.postTranslate(offsetX, offsetY)
        canvas.drawBitmap(bmp, matrix, paint)
    }

    private fun drawFallbackStudioCard(
        canvas: Canvas,
        width: Int,
        height: Int,
        scene: VideoScene,
        progress: Float
    ) {
        val gradPaint = Paint().apply {
            shader = LinearGradient(
                0f, 0f, width.toFloat(), height.toFloat(),
                intArrayOf(
                    Color.rgb(7, 15, 30),
                    Color.rgb(16, 36, 66),
                    Color.rgb(9, 20, 38)
                ),
                null,
                Shader.TileMode.CLAMP
            )
        }
        canvas.drawRect(0f, 0f, width.toFloat(), height.toFloat(), gradPaint)

        val ringPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.argb(65, 56, 189, 248)
            style = Paint.Style.STROKE
            strokeWidth = 4f
        }
        val radius = min(width, height) * (0.22f + 0.06f * sin(progress * PI * 2).toFloat())
        canvas.drawCircle(width / 2f, height * 0.42f, radius, ringPaint)

        val titlePaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.rgb(241, 245, 249)
            textSize = (min(width, height) * 0.055f)
            isFakeBoldText = true
        }
        val layout = StaticLayout.Builder.obtain(
            scene.title,
            0,
            scene.title.length,
            titlePaint,
            (width * 0.8f).toInt()
        ).setAlignment(Layout.Alignment.ALIGN_CENTER).build()

        canvas.save()
        canvas.translate(width * 0.1f, height * 0.38f)
        layout.draw(canvas)
        canvas.restore()
    }

    @Suppress("DEPRECATION")
    private fun drawSubtitles(
        canvas: Canvas,
        width: Int,
        height: Int,
        text: String,
        style: SubtitleStyle
    ) {
        val maxTextWidth = (width * 0.84f).toInt()
        val fontSize = min(width, height) * 0.044f
        val textPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            color = when (style) {
                SubtitleStyle.BOLD_NEON -> Color.rgb(241, 245, 249)
                SubtitleStyle.CLASSIC -> Color.WHITE
                SubtitleStyle.MINIMAL -> Color.rgb(248, 250, 252)
            }
            textSize = fontSize
            isFakeBoldText = style == SubtitleStyle.BOLD_NEON
            setShadowLayer(6f, 0f, 2f, Color.argb(200, 0, 0, 0))
        }

        val snippet = text.trim().take(180)
        val layout = StaticLayout.Builder.obtain(snippet, 0, snippet.length, textPaint, maxTextWidth)
            .setAlignment(Layout.Alignment.ALIGN_CENTER)
            .setMaxLines(3)
            .build()

        val bottomMargin = height * 0.08f
        val padH = 26f
        val padV = 16f
        val boxTop = height - bottomMargin - layout.height - padV * 2
        val boxRect = RectF(
            (width - maxTextWidth) / 2f - padH,
            boxTop,
            (width + maxTextWidth) / 2f + padH,
            boxTop + layout.height + padV * 2
        )

        if (style != SubtitleStyle.MINIMAL) {
            val bgPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = if (style == SubtitleStyle.BOLD_NEON) {
                    Color.argb(215, 9, 15, 28)
                } else {
                    Color.argb(185, 0, 0, 0)
                }
            }
            canvas.drawRoundRect(boxRect, 20f, 20f, bgPaint)

            if (style == SubtitleStyle.BOLD_NEON) {
                val borderPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    color = Color.argb(190, 56, 189, 248)
                    this.style = Paint.Style.STROKE
                    strokeWidth = 3f
                }
                canvas.drawRoundRect(boxRect, 20f, 20f, borderPaint)
            }
        }

        canvas.save()
        canvas.translate((width - maxTextWidth) / 2f, boxTop + padV)
        layout.draw(canvas)
        canvas.restore()
    }

    private fun loadScaledBitmap(path: String, targetW: Int, targetH: Int): Bitmap? {
        if (path.isBlank()) return null
        val file = File(path)
        if (!file.exists()) return null
        val raw = BitmapFactory.decodeFile(path) ?: return null
        val scale = max(targetW.toFloat() / raw.width, targetH.toFloat() / raw.height)
        val scaledW = (raw.width * scale).toInt().coerceAtLeast(targetW)
        val scaledH = (raw.height * scale).toInt().coerceAtLeast(targetH)
        val scaled = Bitmap.createScaledBitmap(raw, scaledW, scaledH, true)
        val x = ((scaledW - targetW) / 2).coerceAtLeast(0)
        val y = ((scaledH - targetH) / 2).coerceAtLeast(0)
        val cropped = Bitmap.createBitmap(scaled, x, y, targetW, targetH)
        if (scaled !== raw) scaled.recycle()
        raw.recycle()
        return cropped
    }

    private fun readWavAsMono44100(file: File): FloatArray {
        val bytes = file.readBytes()
        if (bytes.size < 44) return FloatArray(0)
        val bb = ByteBuffer.wrap(bytes).order(ByteOrder.LITTLE_ENDIAN)
        var channels = 1
        var srcRate = 22050
        var bitsPerSample = 16
        var dataOffset = 44
        var dataSize = bytes.size - 44

        var pos = 12
        while (pos + 8 <= bytes.size) {
            val chunkId = String(bytes, pos, 4)
            val chunkSize = bb.getInt(pos + 4)
            if (chunkId == "fmt " && pos + 24 <= bytes.size) {
                channels = bb.getShort(pos + 10).toInt().coerceAtLeast(1)
                srcRate = bb.getInt(pos + 12).coerceAtLeast(8000)
                bitsPerSample = bb.getShort(pos + 22).toInt().coerceAtLeast(8)
            } else if (chunkId == "data") {
                dataOffset = pos + 8
                dataSize = min(chunkSize, bytes.size - dataOffset)
                break
            }
            pos += 8 + chunkSize + (chunkSize and 1)
        }

        val bytesPerFrame = channels * (bitsPerSample / 8)
        if (bytesPerFrame <= 0 || dataSize <= 0) return FloatArray(0)
        val frameCount = dataSize / bytesPerFrame
        val monoSrc = FloatArray(frameCount)
        for (i in 0 until frameCount) {
            val framePos = dataOffset + i * bytesPerFrame
            var sum = 0f
            for (c in 0 until channels) {
                val samplePos = framePos + c * (bitsPerSample / 8)
                val v = if (bitsPerSample == 16 && samplePos + 1 < bytes.size) {
                    bb.getShort(samplePos).toFloat() / 32768f
                } else {
                    ((bytes[samplePos].toInt() and 0xFF) - 128) / 128f
                }
                sum += v
            }
            monoSrc[i] = sum / channels
        }

        if (srcRate == 44100) return monoSrc
        val outLen = ((frameCount.toLong() * 44100L) / srcRate).toInt().coerceAtLeast(1)
        val resampled = FloatArray(outLen)
        val ratio = srcRate.toFloat() / 44100f
        for (i in 0 until outLen) {
            val srcIdx = i * ratio
            val i0 = srcIdx.toInt().coerceIn(0, frameCount - 1)
            val i1 = (i0 + 1).coerceIn(0, frameCount - 1)
            val frac = srcIdx - i0
            resampled[i] = monoSrc[i0] * (1f - frac) + monoSrc[i1] * frac
        }
        return resampled
    }

    private fun mixBackgroundMusic(
        buffer: FloatArray,
        sampleRate: Int,
        preset: MusicPreset,
        volume: Float
    ) {
        val baseFreqs = when (preset) {
            MusicPreset.CINEMATIC_PULSE -> doubleArrayOf(110.0, 164.81, 220.0, 261.63)
            MusicPreset.LOFI_AMBIENT -> doubleArrayOf(130.81, 196.0, 246.94, 293.66)
            MusicPreset.TECH_SYNTH -> doubleArrayOf(146.83, 220.0, 293.66, 349.23)
            MusicPreset.NONE -> return
        }
        val gain = volume.coerceIn(0f, 0.35f) * 0.45f
        for (i in buffer.indices) {
            val t = i.toDouble() / sampleRate
            val chordIdx = ((t / 4.0).toInt()) % baseFreqs.size
            val f = baseFreqs[chordIdx]
            val pulse = 0.75 + 0.25 * sin(2.0 * PI * 1.5 * t)
            val wave = (sin(2.0 * PI * f * t) * 0.55 + sin(2.0 * PI * f * 1.5 * t) * 0.25 + cos(2.0 * PI * f * 2.0 * t) * 0.20)
            buffer[i] += (wave * pulse * gain).toFloat()
        }
    }

    private companion object {
        const val TAG = "OnDeviceMp4Render"
    }
}
