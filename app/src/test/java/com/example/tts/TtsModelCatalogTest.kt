package com.example.tts

import com.example.model.TtsVoicePersona
import com.example.util.VoiceLocale
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

class TtsModelCatalogTest {

    @Test
    fun persianCatalog_contains16UniqueVerifiedModels() {
        val persianModels = TtsModelCatalog.modelsForLocale(VoiceLocale.PERSIAN)
        assertEquals(16, persianModels.size)

        val uniqueIds = persianModels.map { it.id }.toSet()
        assertEquals(persianModels.size, uniqueIds.size)

        val femaleCount = persianModels.count { it.gender == TtsVoiceGender.FEMALE }
        val maleCount = persianModels.count { it.gender == TtsVoiceGender.MALE }
        assertTrue("Expected at least 5 female Persian voices", femaleCount >= 5)
        assertTrue("Expected at least 9 male Persian voices", maleCount >= 9)

        persianModels.forEach { spec ->
            assertTrue("Expected valid HTTPS URL for ${spec.id}", spec.downloadUrl.startsWith("https://"))
            assertTrue("Expected .tar.bz2 archive for ${spec.id}", spec.downloadUrl.endsWith(".tar.bz2"))
            assertTrue("Expected Persian display name for ${spec.id}", spec.nameFa.isNotBlank())
        }
    }

    @Test
    fun resolveAcousticProfile_appliesVoiceOverrideAndBlendsPersona() {
        val navid = TtsModelCatalog.findById("vits-piper-fa-navid-news-male")
        assertNotNull(navid)
        val override = navid!!.baseAcousticProfile
        assertNotNull(override)

        val baseResult = SherpaNeuralTtsEngine.resolveAcousticProfile(override, TtsVoicePersona.CONVERSATIONAL)
        assertEquals(override, baseResult)

        val calmResult = SherpaNeuralTtsEngine.resolveAcousticProfile(override, TtsVoicePersona.CALM)
        assertTrue(calmResult.lengthScale > baseResult.lengthScale)
        assertTrue(calmResult.speedMultiplier < baseResult.speedMultiplier)
    }
}
