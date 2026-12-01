package com.coremax.core.database

import com.coremax.core.model.ChangeStatus
import com.coremax.core.model.PerformanceProfile
import com.coremax.core.model.Reversibility
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class ChangeRecordMappingTest {

    private fun entity(status: String, reversibility: String, profile: String?) = ChangeRecordEntity(
        id = 7,
        sessionId = "s1",
        optimizationId = "animation.scale",
        profile = profile,
        target = "settings:global:window_animation_scale",
        originalValue = null,
        originalExisted = false,
        desiredValue = "0.5",
        observedValue = "0.5",
        status = status,
        reversibility = reversibility,
        errorMessage = null,
        createdAt = 1L,
        updatedAt = 2L,
    )

    @Test
    fun mapsKnownValues() {
        val model = entity("VERIFIED", "FULL", "GAMING").toModel()
        assertEquals(ChangeStatus.VERIFIED, model.status)
        assertEquals(Reversibility.FULL, model.reversibility)
        assertEquals(PerformanceProfile.GAMING, model.profile)
        assertEquals(false, model.originalExisted)
    }

    @Test
    fun unknownValuesFallBackToSafeDefaults() {
        val model = entity("SOMETHING_NEW", "???", "UNKNOWN").toModel()
        // Status desconhecido nunca vira "sucesso"; reversibilidade desconhecida nunca vira "restaurável".
        assertEquals(ChangeStatus.FAILED, model.status)
        assertEquals(Reversibility.NONE, model.reversibility)
        assertNull(model.profile)
    }
}
