package de.kalipocket.app.onboarding

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.ViewModel

class OnboardingViewModel : ViewModel() {
    val steps = OnboardingSteps.ALL
    var index by mutableIntStateOf(0)
        private set
    val step: OnboardingStep get() = steps[index]
    val isLast: Boolean get() = index == steps.lastIndex

    /** Gibt true zurück, wenn die Einführung damit fertig ist. */
    fun next(): Boolean {
        if (isLast) return true
        index++
        return false
    }

    fun back() {
        if (index > 0) index--
    }
}
