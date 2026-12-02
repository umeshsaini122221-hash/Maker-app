package com.example.services

import android.content.Context
import android.graphics.Bitmap
import android.util.Log
import com.example.core.formatFirebaseAiError
import com.example.core.isTransientModelOverloadError
import com.example.data.model.VideoAspectRatio
import com.google.firebase.Firebase
import com.google.firebase.ai.GenerativeModel
import com.google.firebase.ai.ai
import com.google.firebase.ai.type.AspectRatio
import com.google.firebase.ai.type.ImageConfig
import com.google.firebase.ai.type.ImagePart
import com.google.firebase.ai.type.ImageSize
import com.google.firebase.ai.type.QuotaExceededException
import com.google.firebase.ai.type.ResponseModality
import com.google.firebase.ai.type.generationConfig
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeout
import java.io.File
import java.io.FileOutputStream

interface ImageService {
    suspend fun generateSceneImage(
        context: Context,
        projectId: String,
        sceneId: String,
        visualPrompt: String,
        aspectRatio: VideoAspectRatio
    ): String

    suspend fun generateThumbnail(
        context: Context,
        projectId: String,
        title: String,
        topic: String
    ): String
}

class GeminiImageService : ImageService {
    private val landscapeModel by lazy {
        buildImageModel(PRIMARY_IMAGE_MODEL, AspectRatio.LANDSCAPE_16x9)
    }

    private val portraitModel by lazy {
        buildImageModel(PRIMARY_IMAGE_MODEL, AspectRatio.PORTRAIT_9x16)
    }

    private val landscapeFallbackModel by lazy {
        buildImageModel(FALLBACK_IMAGE_MODEL, AspectRatio.LANDSCAPE_16x9)
    }

    private val portraitFallbackModel by lazy {
        buildImageModel(FALLBACK_IMAGE_MODEL, AspectRatio.PORTRAIT_9x16)
    }

    private fun buildImageModel(modelName: String, ratio: AspectRatio): GenerativeModel {
        return Firebase.ai.generativeModel(
            modelName = modelName,
            generationConfig = generationConfig {
                responseModalities = listOf(ResponseModality.IMAGE)
                imageConfig = ImageConfig.builder()
                    .setAspectRatio(ratio)
                    .setImageSize(ImageSize.SIZE_1K)
                    .build()
            }
        )
    }

    override suspend fun generateSceneImage(
        context: Context,
        projectId: String,
        sceneId: String,
        visualPrompt: String,
        aspectRatio: VideoAspectRatio
    ): String {
        val isPortrait = aspectRatio == VideoAspectRatio.SHORTS_9_16
        val primary = if (isPortrait) portraitModel else landscapeModel
        val fallback = if (isPortrait) portraitFallbackModel else landscapeFallbackModel
        val enhancedPrompt = "Cinematic high-detail visual frame, no text overlays, no watermarks: $visualPrompt"
        return generateAndSaveBitmap(
            context = context,
            primaryModel = primary,
            fallbackModel = fallback,
            prompt = enhancedPrompt,
            projectId = projectId,
            fileName = "scene_${sceneId}.png"
        )
    }

    override suspend fun generateThumbnail(
        context: Context,
        projectId: String,
        title: String,
        topic: String
    ): String {
        val prompt = "High-contrast eye-catching YouTube video thumbnail artwork, dramatic lighting, vibrant neon sky-blue and cinematic accents, clean composition without tiny clutter, subject: $title ($topic)"
        return generateAndSaveBitmap(
            context = context,
            primaryModel = landscapeModel,
            fallbackModel = landscapeFallbackModel,
            prompt = prompt,
            projectId = projectId,
            fileName = "thumbnail_${projectId}.png"
        )
    }

    private suspend fun generateAndSaveBitmap(
        context: Context,
        primaryModel: GenerativeModel,
        fallbackModel: GenerativeModel,
        prompt: String,
        projectId: String,
        fileName: String
    ): String {
        try {
            val response = try {
                withTimeout(35_000L) {
                    primaryModel.generateContent(prompt)
                }
            } catch (e: Exception) {
                if (e is CancellationException && e !is TimeoutCancellationException) throw e
                if (e !is QuotaExceededException && e !is TimeoutCancellationException && !isTransientModelOverloadError(e)) {
                    throw e
                }
                Log.w(
                    TAG,
                    "Primary image model ($PRIMARY_IMAGE_MODEL) hit quota/timeout/overload; falling back to $FALLBACK_IMAGE_MODEL",
                    e
                )
                delay(1_500L)
                withTimeout(45_000L) {
                    fallbackModel.generateContent(prompt)
                }
            }
            val bitmap = response.candidates.firstOrNull()
                ?.content?.parts?.filterIsInstance<ImagePart>()
                ?.firstOrNull()?.image
                ?: throw IllegalStateException("Image model returned no image bytes.")

            return saveBitmapToProjectDir(context, projectId, fileName, bitmap)
        } catch (e: TimeoutCancellationException) {
            Log.e(TAG, "Image generation timed out", e)
            throw IllegalStateException("Image generation timed out waiting for Gemini servers. Please retry.", e)
        } catch (e: QuotaExceededException) {
            Log.e(TAG, "Image quota/billing limit hit across image models", e)
            throw IllegalStateException(formatImageQuotaError(e), e)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.e(TAG, "Image generation failed", e)
            throw IllegalStateException(formatFirebaseAiError(context.applicationContext, e), e)
        }
    }

    private suspend fun saveBitmapToProjectDir(
        context: Context,
        projectId: String,
        fileName: String,
        bitmap: Bitmap
    ): String = withContext(Dispatchers.IO) {
        val dir = File(context.filesDir, "studio_projects/$projectId")
        if (!dir.exists()) dir.mkdirs()
        val outFile = File(dir, fileName)
        FileOutputStream(outFile).use { stream ->
            bitmap.compress(Bitmap.CompressFormat.PNG, 95, stream)
        }
        outFile.absolutePath
    }

    private companion object {
        const val TAG = "GeminiImageService"
        const val PRIMARY_IMAGE_MODEL = "gemini-nano-banana-2.1"
        const val FALLBACK_IMAGE_MODEL = "gemini-3.1-flash-lite-image"
    }
}

internal fun formatImageQuotaError(throwable: Throwable): String {
    val detail = generateSequence(throwable) { it.cause }
        .mapNotNull { it.message?.takeIf { msg -> msg.isNotBlank() } }
        .lastOrNull()
        ?.trim()
        .orEmpty()
    val base = "Gemini Image generation quota exceeded (requires Firebase Blaze pay-as-you-go billing or rate-limit cooldown). " +
        "You can tap 'Pick Photo' on any scene to attach your own image, or continue to Voice Studio & Export MP4."
    return if (detail.isNotBlank()) "$base (${detail.take(180)})" else base
}
