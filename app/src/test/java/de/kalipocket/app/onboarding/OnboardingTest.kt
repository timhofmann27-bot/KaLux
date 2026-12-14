package de.kalipocket.app.onboarding

import org.junit.Assert.assertTrue
import org.junit.Test

class OnboardingTest {
    @Test fun `Einführung bleibt schlank`() {
        assertTrue(OnboardingSteps.ALL.size in 2..5)
        assertTrue(OnboardingSteps.ALL.all { it.text.length < 200 })
    }
}
