package com.example.services

import android.content.Context
import android.util.Log
import com.example.core.formatFirebaseAiError
import com.example.core.isTransientModelOverloadError
import com.example.data.model.DirectorPlanResult
import com.example.data.model.PlannedSceneSpec
import com.example.data.model.SceneMediaType
import com.example.data.model.StudioLanguage
import com.example.data.model.VideoAspectRatio
import com.example.data.model.VideoScene
import com.example.data.model.YouTubePackagePlan
import com.google.firebase.Firebase
import com.google.firebase.ai.GenerativeModel
import com.google.firebase.ai.ai
import com.google.firebase.ai.type.Schema
import com.google.firebase.ai.type.generationConfig
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.delay
import kotlinx.coroutines.withTimeout
import org.json.JSONObject

interface ScriptService {
    suspend fun generateDirectorPlan(
        topic: String,
        language: StudioLanguage,
        aspectRatio: VideoAspectRatio,
        targetDurationSec: Long
    ): DirectorPlanResult

    suspend fun regenerateYouTubePackage(
        topic: String,
        scriptText: String,
        language: StudioLanguage,
        aspectRatio: VideoAspectRatio,
        scenes: List<VideoScene>
    ): YouTubePackagePlan
}

class GeminiScriptService(
    context: Context? = null
) : ScriptService {
    private val appContext: Context? = context?.applicationContext

    private val directorSchema = Schema.obj(
        properties = mapOf(
            "projectTitle" to Schema.string(description = "Catchy concise video title under 90 chars"),
            "researchSummary" to Schema.string(description = "Brief topic research summary, target audience hook, and narrative arc"),
            "fullScript" to Schema.string(description = "Complete continuous narration script matching the target language"),
            "scenes" to Schema.array(
                items = Schema.obj(
                    properties = mapOf(
                        "title" to Schema.string(description = "Short 2-5 word scene title"),
                        "narrationText" to Schema.string(description = "Spoken voiceover lines for this scene in the target language"),
                        "visualPrompt" to Schema.string(description = "Detailed English visual prompt describing camera angle, lighting, subject, and style"),
                        "mediaType" to Schema.enumeration(
                            values = listOf("IMAGE", "VIDEO_CLIP"),
                            description = "Choose VIDEO_CLIP for dynamic motion/action/camera flythroughs and IMAGE for portraits, diagrams, or scenic establishing shots"
                        ),
                        "aiReason" to Schema.string(description = "Short explanation why IMAGE or VIDEO_CLIP was chosen for this scene"),
                        "durationSec" to Schema.integer(description = "Recommended scene duration in seconds between 4 and 15")
                    )
                ),
                description = "Ordered list of 4 to 8 planned scenes summing close to targetDurationSec"
            ),
            "youtubeTitle" to Schema.string(description = "High-CTR YouTube title under 95 chars"),
            "youtubeDescription" to Schema.string(description = "SEO-optimized YouTube description with summary and call to action"),
            "youtubeTags" to Schema.array(
                items = Schema.string(),
                description = "10 to 15 relevant YouTube SEO tags"
            ),
            "youtubeHashtags" to Schema.array(
                items = Schema.string(),
                description = "4 to 6 YouTube hashtags starting with #"
            )
        )
    )

    private val youtubeSchema = Schema.obj(
        properties = mapOf(
            "youtubeTitle" to Schema.string(),
            "youtubeDescription" to Schema.string(),
            "youtubeTags" to Schema.array(items = Schema.string()),
            "youtubeHashtags" to Schema.array(items = Schema.string())
        )
    )

    private val directorModel by lazy {
        Firebase.ai.generativeModel(
            modelName = PRIMARY_TEXT_MODEL,
            generationConfig = generationConfig {
                responseMimeType = "application/json"
                responseSchema = directorSchema
            }
        )
    }

    private val directorFallbackModel by lazy {
        Firebase.ai.generativeModel(
            modelName = FALLBACK_TEXT_MODEL,
            generationConfig = generationConfig {
                responseMimeType = "application/json"
                responseSchema = directorSchema
            }
        )
    }

    private val youtubeModel by lazy {
        Firebase.ai.generativeModel(
            modelName = PRIMARY_TEXT_MODEL,
            generationConfig = generationConfig {
                responseMimeType = "application/json"
                responseSchema = youtubeSchema
            }
        )
    }

    private val youtubeFallbackModel by lazy {
        Firebase.ai.generativeModel(
            modelName = FALLBACK_TEXT_MODEL,
            generationConfig = generationConfig {
                responseMimeType = "application/json"
                responseSchema = youtubeSchema
            }
        )
    }

    private suspend fun generateTextWithRetryAndFallback(
        primary: GenerativeModel,
        fallback: GenerativeModel,
        prompt: String
    ): String {
        try {
            val primaryResponse = withTimeout(PRIMARY_TIMEOUT_MS) {
                primary.generateContent(prompt)
            }
            return primaryResponse.text
                ?: throw IllegalStateException("AI Director returned an empty response.")
        } catch (e: CancellationException) {
            if (e !is TimeoutCancellationException) throw e
            Log.w(TAG, "Primary model $PRIMARY_TEXT_MODEL timed out; falling back to $FALLBACK_TEXT_MODEL", e)
        } catch (e: Exception) {
            if (!isTransientModelOverloadError(e)) throw e
            Log.w(TAG, "Primary model $PRIMARY_TEXT_MODEL overloaded; falling back to $FALLBACK_TEXT_MODEL", e)
        }

        // Try fast high-volume fallback model, with one short backoff retry if both pools spike briefly
        return try {
            val fallbackResponse = withTimeout(FALLBACK_TIMEOUT_MS) {
                fallback.generateContent(prompt)
            }
            fallbackResponse.text
                ?: throw IllegalStateException("AI Director returned an empty response.")
        } catch (e: Exception) {
            if (e is CancellationException && e !is TimeoutCancellationException) throw e
            if (e !is TimeoutCancellationException && !isTransientModelOverloadError(e)) throw e
            Log.w(TAG, "Fallback model $FALLBACK_TEXT_MODEL hit transient issue; retrying once", e)
            delay(1_200L)
            val retryResponse = withTimeout(FALLBACK_TIMEOUT_MS) {
                fallback.generateContent(prompt)
            }
            retryResponse.text
                ?: throw IllegalStateException("AI Director returned an empty response.")
        }
    }

    override suspend fun generateDirectorPlan(
        topic: String,
        language: StudioLanguage,
        aspectRatio: VideoAspectRatio,
        targetDurationSec: Long
    ): DirectorPlanResult {
        val sceneCount = when {
            targetDurationSec <= 30 -> 4
            targetDurationSec <= 60 -> 5
            targetDurationSec <= 120 -> 6
            else -> 8
        }
        val langInstruction = if (language == StudioLanguage.HI) {
            "Write fullScript, scene narrationText, and youtubeTitle/youtubeDescription in natural conversational Hindi using Devanagari script (हिन्दी). Keep visualPrompt and aiReason in clear English for image/video generation models."
        } else {
            "Write fullScript, scene narrationText, visualPrompt, aiReason, and YouTube metadata in crisp, engaging English."
        }
        val formatInstruction = if (aspectRatio == VideoAspectRatio.SHORTS_9_16) {
            "Format is vertical YouTube Shorts (9:16). Start with an immediate 3-second hook, keep pacing punchy and vertical-composition friendly."
        } else {
            "Format is widescreen YouTube video (16:9). Structure with an engaging hook, clear informational flow, and strong closing CTA."
        }

        val prompt = """
            You are the AI Director for Maker Video AI Studio.
            Create a complete, production-ready video blueprint for the following topic:
            Topic: "$topic"
            Target Duration: $targetDurationSec seconds
            Scene Count: $sceneCount scenes
            $langInstruction
            $formatInstruction

            Hybrid Visual Selection Rule:
            - Automatically decide for EACH scene whether it should be "IMAGE" (best for detailed scenes, infographics, portraits, moody stills) or "VIDEO_CLIP" (best for kinetic motion, flying cameras, fast action, dynamic transitions).
            - Ensure a thoughtful hybrid mix of both IMAGE and VIDEO_CLIP across the $sceneCount scenes.
            - Make sure the sum of durationSec across all scenes is close to $targetDurationSec seconds.
        """.trimIndent()

        return try {
            val rawJson = generateTextWithRetryAndFallback(
                primary = directorModel,
                fallback = directorFallbackModel,
                prompt = prompt
            )
            val json = JSONObject(rawJson)

            val projectTitle = json.optString("projectTitle", topic.take(70)).ifBlank { topic.take(70) }
            val researchSummary = json.optString("researchSummary", "")
            val fullScript = json.optString("fullScript", "")
            val scenesArr = json.getJSONArray("scenes")
            val plannedScenes = (0 until scenesArr.length()).map { idx ->
                val obj = scenesArr.getJSONObject(idx)
                val mediaType = if (obj.optString("mediaType") == "VIDEO_CLIP") {
                    SceneMediaType.VIDEO_CLIP
                } else {
                    SceneMediaType.IMAGE
                }
                PlannedSceneSpec(
                    title = obj.optString("title", "Scene ${idx + 1}"),
                    narrationText = obj.optString("narrationText", ""),
                    visualPrompt = obj.optString("visualPrompt", topic),
                    mediaType = mediaType,
                    aiReason = obj.optString("aiReason", ""),
                    durationSec = obj.optLong("durationSec", (targetDurationSec / sceneCount).coerceIn(4L, 15L))
                        .coerceIn(3L, 25L)
                )
            }
            if (plannedScenes.isEmpty()) {
                throw IllegalStateException("AI Director returned 0 scenes. Please try again.")
            }

            val tagsArr = json.optJSONArray("youtubeTags")
            val tags = if (tagsArr != null) {
                (0 until tagsArr.length()).map { tagsArr.getString(it) }.filter { it.isNotBlank() }
            } else emptyList()

            val hashArr = json.optJSONArray("youtubeHashtags")
            val hashtags = if (hashArr != null) {
                (0 until hashArr.length()).map { hashArr.getString(it) }.filter { it.isNotBlank() }
            } else emptyList()

            var elapsed = 0L
            val chapters = plannedScenes.joinToString("\n") { s ->
                val line = String.format("%02d:%02d %s", elapsed / 60, elapsed % 60, s.title)
                elapsed += s.durationSec
                line
            }

            DirectorPlanResult(
                projectTitle = projectTitle,
                researchSummary = researchSummary,
                fullScript = fullScript,
                plannedScenes = plannedScenes,
                youtubePackage = YouTubePackagePlan(
                    title = json.optString("youtubeTitle", projectTitle),
                    description = json.optString("youtubeDescription", ""),
                    tags = tags,
                    hashtags = hashtags,
                    chapters = chapters
                )
            )
        } catch (e: TimeoutCancellationException) {
            Log.e(TAG, "AI Director timed out across primary and fallback models", e)
            throw IllegalStateException("AI Director timed out waiting for Gemini servers. Please tap Retry in a moment.", e)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.e(TAG, "AI Director failed", e)
            throw IllegalStateException(formatFirebaseAiError(appContext, e), e)
        }
    }

    override suspend fun regenerateYouTubePackage(
        topic: String,
        scriptText: String,
        language: StudioLanguage,
        aspectRatio: VideoAspectRatio,
        scenes: List<VideoScene>
    ): YouTubePackagePlan {
        val langNote = if (language == StudioLanguage.HI) "Write in Hindi (Devanagari) with natural Hinglish SEO terms." else "Write in English."
        val formatNote = if (aspectRatio == VideoAspectRatio.SHORTS_9_16) "Optimize for YouTube Shorts (#Shorts)." else "Optimize for standard YouTube search."
        val prompt = """
            Generate an SEO-optimized YouTube packaging bundle for this video:
            Topic: $topic
            Script excerpt: ${scriptText.take(1500)}
            $langNote
            $formatNote
        """.trimIndent()

        return try {
            val rawJson = generateTextWithRetryAndFallback(
                primary = youtubeModel,
                fallback = youtubeFallbackModel,
                prompt = prompt
            )
            val json = JSONObject(rawJson)
            val tagsArr = json.optJSONArray("youtubeTags")
            val tags = if (tagsArr != null) (0 until tagsArr.length()).map { tagsArr.getString(it) } else emptyList()
            val hashArr = json.optJSONArray("youtubeHashtags")
            val hashtags = if (hashArr != null) (0 until hashArr.length()).map { hashArr.getString(it) } else emptyList()

            var elapsed = 0L
            val chapters = scenes.joinToString("\n") { s ->
                val line = String.format("%02d:%02d %s", elapsed / 60, elapsed % 60, s.title)
                elapsed += s.durationSec
                line
            }

            YouTubePackagePlan(
                title = json.optString("youtubeTitle", topic.take(90)),
                description = json.optString("youtubeDescription", ""),
                tags = tags,
                hashtags = hashtags,
                chapters = chapters
            )
        } catch (e: TimeoutCancellationException) {
            Log.e(TAG, "YouTube package generation timed out", e)
            throw IllegalStateException("YouTube SEO refresh timed out waiting for Gemini servers. Please retry.", e)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.e(TAG, "YouTube package generation failed", e)
            throw IllegalStateException(formatFirebaseAiError(appContext, e), e)
        }
    }

    private companion object {
        const val TAG = "GeminiScriptService"
        const val PRIMARY_TEXT_MODEL = "gemini-3.8-flash"
        const val FALLBACK_TEXT_MODEL = "gemini-3.5-flash-lite"
        const val PRIMARY_TIMEOUT_MS = 20_000L
        const val FALLBACK_TIMEOUT_MS = 30_000L
    }
}
