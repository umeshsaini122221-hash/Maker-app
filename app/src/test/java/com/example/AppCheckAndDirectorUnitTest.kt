package com.example

import com.example.core.formatFirebaseAiError
import com.example.core.isAppCheckError
import com.example.core.isTransientModelOverloadError
import com.example.services.formatImageQuotaError
import com.example.services.formatImageQuotaError
import com.example.data.model.DirectorPlanResult
import com.example.data.model.PlannedSceneSpec
import com.example.data.model.ProjectStatus
import com.example.data.model.SceneMediaType
import com.example.data.model.StudioLanguage
import com.example.data.model.VideoAspectRatio
import com.example.data.model.YouTubePackagePlan
import com.example.data.repository.LocalStudioRepository
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

class AppCheckAndDirectorUnitTest {

    @Test
    fun buildConfig_exposesAppCheckDebugTokenField() {
        // In this container without .env, BuildConfig.APPCHECK_DEBUG_TOKEN defaults cleanly to empty string.
        assertEquals("", BuildConfig.APPCHECK_DEBUG_TOKEN)
    }

    @Test
    fun isAppCheckError_detectsDirectAndNestedAppCheckErrors() {
        val direct = IllegalStateException("Firebase App Check token is invalid.")
        assertTrue(isAppCheckError(direct))

        val nested = RuntimeException(
            "Request failed",
            IllegalStateException("403 PERMISSION_DENIED: To access this model, you must enforce Firebase App Check.")
        )
        assertTrue(isAppCheckError(nested))

        val attestation = Exception("App attestation failed for token")
        assertTrue(isAppCheckError(attestation))
    }

    @Test
    fun isAppCheckError_ignoresUnrelatedErrors() {
        val networkTimeout = IllegalStateException("Socket timeout after 60000ms")
        assertFalse(isAppCheckError(networkTimeout))

        val jsonError = IllegalArgumentException("Missing scenes field in JSON response")
        assertFalse(isAppCheckError(jsonError))
    }

    @Test
    fun isTransientModelOverloadError_detectsHighDemandWithoutMaskingAppCheck() {
        val overload = IllegalStateException(
            "This model is currently experiencing high demand. Spikes in demand are usually temporary. Please try again later."
        )
        assertTrue(isTransientModelOverloadError(overload))

        val deadlineExceeded = IllegalStateException("503 Service Unavailable: deadline exceeded")
        assertTrue(isTransientModelOverloadError(deadlineExceeded))

        val appCheck = IllegalStateException("Firebase App Check token is invalid. Please try again later.")
        assertFalse(isTransientModelOverloadError(appCheck))
    }

    @Test
    fun formatFirebaseAiError_surfacesActionableConfigMessages() {
        val appCheckErr = IllegalStateException("Firebase App Check token is invalid.")
        val formattedAppCheck = formatFirebaseAiError(null, appCheckErr)
        assertTrue(formattedAppCheck.contains("Firebase App Check token is invalid"))
        assertTrue(formattedAppCheck.contains("Manage debug tokens"))

        val overloadErr = IllegalStateException(
            "This model is currently experiencing high demand. Spikes in demand are usually temporary. Please try again later."
        )
        val formattedOverload = formatFirebaseAiError(null, overloadErr)
        assertTrue(formattedOverload.contains("high traffic"))
        assertTrue(formattedOverload.contains("App Check connection is working"))

        val missingConfigErr = IllegalStateException("404 Firebase AI Logic genai config not found")
        val formattedConfig = formatFirebaseAiError(null, missingConfigErr)
        assertTrue(formattedConfig.contains("Firebase AI Logic is not enabled"))
    }

    @Test
    fun localStudioRepository_createsProjectsAndSavesDirectorPlan() = runTest {
        val repo = LocalStudioRepository(storageDir = null)
        val createdId = repo.createProjectFromTopic(
            topic = "Chandrayaan 3 Mission Explained",
            language = StudioLanguage.HI,
            aspectRatio = VideoAspectRatio.LANDSCAPE_16_9,
            targetDurationSec = 60L
        ).getOrThrow()

        val plan = DirectorPlanResult(
            projectTitle = "Chandrayaan 3 Full Story",
            researchSummary = "Space mission overview",
            fullScript = "Namaskar dosto...",
            plannedScenes = listOf(
                PlannedSceneSpec(
                    title = "Launch Hook",
                    narrationText = "Launch sequence",
                    visualPrompt = "Rocket liftoff in night sky",
                    mediaType = SceneMediaType.VIDEO_CLIP,
                    aiReason = "Kinetic motion",
                    durationSec = 8L
                )
            ),
            youtubePackage = YouTubePackagePlan(
                title = "Chandrayaan 3 in 60s",
                description = "Full breakdown",
                tags = listOf("isro", "chandrayaan"),
                hashtags = listOf("#ISRO"),
                chapters = "00:00 Launch Hook"
            )
        )
        repo.saveDirectorPlan(createdId, plan).getOrThrow()

        val project = repo.observeProject(LocalStudioRepository.LOCAL_GUEST_UID, createdId).first()
        val scenes = repo.observeScenes(LocalStudioRepository.LOCAL_GUEST_UID, createdId).first()

        assertNotNull(project)
        assertEquals("Chandrayaan 3 Full Story", project?.title)
        assertEquals(ProjectStatus.PLANNED.code, project?.status)
        assertEquals(1, scenes.size)
        assertEquals(SceneMediaType.VIDEO_CLIP.code, scenes.first().mediaType)
    }

    @Test
    fun formatImageQuotaError_guidesUserToBlazeOrPhotoPicker() {
        val err = IllegalStateException("Quota exceeded for metric: generate_requests_per_model_per_day, limit: 0")
        val formatted = formatImageQuotaError(err)
        assertTrue(formatted.contains("Blaze"))
        assertTrue(formatted.contains("Pick Photo"))
        assertTrue(formatted.contains("limit: 0"))
    }
}
