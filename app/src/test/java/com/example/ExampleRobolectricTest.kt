package com.example

import android.content.Context
import androidx.test.core.app.ApplicationProvider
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
import org.junit.Assert.assertNotNull
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class ExampleRobolectricTest {

  @Test
  fun `read string from context`() {
    val context = ApplicationProvider.getApplicationContext<Context>()
    val appName = context.getString(R.string.app_name)
    assertEquals("Maker Video AI Studio", appName)
  }

  @Test
  fun `local studio repository persists projects and scenes across reloads`() = runTest {
    val context = ApplicationProvider.getApplicationContext<Context>()
    val repo = LocalStudioRepository(context)
    val id = repo.createProjectFromTopic(
      topic = "AI Video Test",
      language = StudioLanguage.HI,
      aspectRatio = VideoAspectRatio.SHORTS_9_16,
      targetDurationSec = 45L
    ).getOrThrow()

    repo.saveDirectorPlan(
      id,
      DirectorPlanResult(
        projectTitle = "AI Video Shorts",
        researchSummary = "Summary",
        fullScript = "Script",
        plannedScenes = listOf(
          PlannedSceneSpec(
            title = "Intro",
            narrationText = "Hello",
            visualPrompt = "Neon studio",
            mediaType = SceneMediaType.IMAGE,
            aiReason = "Static shot",
            durationSec = 5L
          )
        ),
        youtubePackage = YouTubePackagePlan(
          title = "AI Video Shorts",
          description = "Desc",
          tags = listOf("ai"),
          hashtags = listOf("#Shorts"),
          chapters = "00:00 Intro"
        )
      )
    ).getOrThrow()

    val reloaded = LocalStudioRepository(context)
    val project = reloaded.observeProject(LocalStudioRepository.LOCAL_GUEST_UID, id).first()
    val scenes = reloaded.observeScenes(LocalStudioRepository.LOCAL_GUEST_UID, id).first()

    assertNotNull(project)
    assertEquals("AI Video Shorts", project?.title)
    assertEquals(ProjectStatus.PLANNED.code, project?.status)
    assertEquals(1, scenes.size)
  }
}
