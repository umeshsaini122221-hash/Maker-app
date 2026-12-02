package com.example.services

import android.content.Context
import android.util.Log
import com.example.data.model.StudioSettings
import com.example.data.model.VideoAspectRatio
import com.example.data.model.VideoMode
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONObject
import java.io.File
import java.io.FileOutputStream
import java.util.concurrent.TimeUnit

sealed interface VideoClipGenerationResult {
    data class Ready(
        val localAssetPath: String,
        val sourceDescription: String
    ) : VideoClipGenerationResult

    data class RequiresExternalConfig(val message: String) : VideoClipGenerationResult
}

interface VideoService {
    suspend fun generateMovingClipAsset(
        context: Context,
        projectId: String,
        sceneId: String,
        visualPrompt: String,
        aspectRatio: VideoAspectRatio,
        durationSec: Long,
        settings: StudioSettings
    ): VideoClipGenerationResult
}

class HybridVideoService(
    private val imageService: ImageService,
    private val httpClient: OkHttpClient = OkHttpClient.Builder()
        .connectTimeout(20, TimeUnit.SECONDS)
        .readTimeout(60, TimeUnit.SECONDS)
        .build()
) : VideoService {

    override suspend fun generateMovingClipAsset(
        context: Context,
        projectId: String,
        sceneId: String,
        visualPrompt: String,
        aspectRatio: VideoAspectRatio,
        durationSec: Long,
        settings: StudioSettings
    ): VideoClipGenerationResult {
        if (settings.preferredVideoModeEnum == VideoMode.EXTERNAL_VIDEO_API) {
            val endpoint = settings.externalVideoEndpoint.trim()
            if (endpoint.isBlank() || !endpoint.startsWith("https://")) {
                return VideoClipGenerationResult.RequiresExternalConfig(
                    "External Cloud Video API requires a secure HTTPS backend server URL (keeping your Runway/Kling/Veo API keys & paid credits on the server). Configure it in Settings or switch to AI Keyframe + Motion Clip mode."
                )
            }
            return callExternalVideoServer(
                context = context,
                endpoint = endpoint,
                projectId = projectId,
                sceneId = sceneId,
                visualPrompt = visualPrompt,
                aspectRatio = aspectRatio,
                durationSec = durationSec
            )
        }

        // On-device hybrid motion engine: generates a real AI keyframe via Gemini Image,
        // which RenderService animates with kinetic zoom/pan/parallax motion in the MP4 render.
        val keyframePath = imageService.generateSceneImage(
            context = context,
            projectId = projectId,
            sceneId = sceneId,
            visualPrompt = "Dynamic action camera frame with depth for motion animation: $visualPrompt",
            aspectRatio = aspectRatio
        )
        return VideoClipGenerationResult.Ready(
            localAssetPath = keyframePath,
            sourceDescription = "AI Keyframe ready for kinetic motion clip rendering"
        )
    }

    private suspend fun callExternalVideoServer(
        context: Context,
        endpoint: String,
        projectId: String,
        sceneId: String,
        visualPrompt: String,
        aspectRatio: VideoAspectRatio,
        durationSec: Long
    ): VideoClipGenerationResult = withContext(Dispatchers.IO) {
        try {
            val bodyJson = JSONObject().apply {
                put("projectId", projectId)
                put("sceneId", sceneId)
                put("prompt", visualPrompt)
                put("aspectRatio", aspectRatio.code)
                put("durationSec", durationSec)
            }.toString()

            val request = Request.Builder()
                .url(endpoint)
                .post(bodyJson.toRequestBody("application/json; charset=utf-8".toMediaType()))
                .build()

            httpClient.newCall(request).execute().use { response ->
                if (!response.isSuccessful) {
                    val errText = response.body?.string().orEmpty()
                    if (response.code == 401 || response.code == 402 || response.code == 403) {
                        return@withContext VideoClipGenerationResult.RequiresExternalConfig(
                            "Backend video provider returned HTTP ${response.code}: API key missing or paid credits exhausted on server."
                        )
                    }
                    throw IllegalStateException("External video server error (${response.code}): ${errText.take(180)}")
                }
                val json = JSONObject(response.body?.string().orEmpty())
                val videoUrl = json.optString("videoUrl")
                if (videoUrl.isBlank()) {
                    throw IllegalStateException("External video server did not return a videoUrl.")
                }
                val outDir = File(context.filesDir, "studio_projects/$projectId").apply { mkdirs() }
                val outFile = File(outDir, "clip_${sceneId}.mp4")
                httpClient.newCall(Request.Builder().url(videoUrl).build()).execute().use { dl ->
                    if (!dl.isSuccessful) throw IllegalStateException("Failed downloading clip (${dl.code})")
                    dl.body?.byteStream()?.use { input ->
                        FileOutputStream(outFile).use { output -> input.copyTo(output) }
                    }
                }
                VideoClipGenerationResult.Ready(
                    localAssetPath = outFile.absolutePath,
                    sourceDescription = "External Cloud Video Clip"
                )
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.e(TAG, "External video call failed", e)
            throw e
        }
    }

    private companion object {
        const val TAG = "HybridVideoService"
    }
}
