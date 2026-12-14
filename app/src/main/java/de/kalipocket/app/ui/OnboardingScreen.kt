package de.kalipocket.app.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.viewmodel.compose.viewModel
import de.kalipocket.app.AppViewModel
import de.kalipocket.app.onboarding.OnboardingViewModel

/** Einführung beim ersten Start: wenige Seiten, jederzeit überspringbar. */
@Composable
fun OnboardingScreen(app: AppViewModel) {
    val vm: OnboardingViewModel = viewModel()
    val step = vm.step

    Column(
        Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background).padding(24.dp),
    ) {
        Row(Modifier.fillMaxWidth().padding(top = 8.dp)) {
            Spacer(Modifier.weight(1f))
            if (!vm.isLast) TextButton(onClick = app::finishOnboarding) { Text("Überspringen") }
        }
        Spacer(Modifier.weight(1f))
        Text(step.title, fontSize = 26.sp, fontWeight = FontWeight.Bold)
        Spacer(Modifier.height(12.dp))
        Text(step.text, fontSize = 16.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Spacer(Modifier.weight(1f))
        Row(
            Modifier.fillMaxWidth().padding(bottom = 12.dp),
            horizontalArrangement = Arrangement.Center,
        ) {
            vm.steps.indices.forEach { i ->
                Box(
                    Modifier.padding(4.dp).size(8.dp).clip(CircleShape).background(
                        if (i == vm.index) MaterialTheme.colorScheme.primary
                        else MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.3f)
                    )
                )
            }
        }
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            if (vm.index > 0) TextButton(onClick = vm::back) { Text("Zurück") }
            Spacer(Modifier.weight(1f))
            Button(onClick = { if (vm.next()) app.finishOnboarding() }) { Text(step.button) }
        }
    }
}
