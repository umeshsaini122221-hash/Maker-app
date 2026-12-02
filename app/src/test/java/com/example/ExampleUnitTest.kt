package com.example

import com.example.data.model.AssetStatus
import com.example.data.model.ProjectStatus
import com.example.data.model.SceneMediaType
import com.example.data.model.StudioLanguage
import com.example.data.model.VideoAspectRatio
import org.junit.Assert.assertEquals
import org.junit.Test

class ExampleUnitTest {
    @Test
    fun enumDeserialization_fallsBackSafelyOnUnknownValues() {
        assertEquals(StudioLanguage.HI, StudioLanguage.fromRaw("UNKNOWN"))
        assertEquals(VideoAspectRatio.LANDSCAPE_16_9, VideoAspectRatio.fromRaw(null))
        assertEquals(ProjectStatus.DRAFT, ProjectStatus.fromRaw("BAD_STATUS"))
        assertEquals(SceneMediaType.IMAGE, SceneMediaType.fromRaw("LEGACY"))
        assertEquals(AssetStatus.PENDING, AssetStatus.fromRaw(""))
    }

    @Test
    fun aspectRatioDimensions_areValidH264MultiplesOf16() {
        VideoAspectRatio.entries.forEach { ratio ->
            assertEquals(0, ratio.widthPx % 16)
            assertEquals(0, ratio.heightPx % 16)
        }
    }
}
