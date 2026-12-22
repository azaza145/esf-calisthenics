package com.esf.calisthenics.feature.home

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.foundation.layout.Box
import androidx.compose.ui.Alignment
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import com.esf.calisthenics.core.designsystem.EsfColors
import com.esf.calisthenics.core.designsystem.avatar.AvatarEditor
import com.esf.calisthenics.core.domain.avatar.AvatarEngine
import com.esf.calisthenics.core.domain.usecase.AcknowledgeLookUseCase
import com.esf.calisthenics.core.domain.usecase.ObserveAthleteUseCase
import com.esf.calisthenics.core.domain.usecase.SavePrefsUseCase
import com.esf.calisthenics.core.model.Athlete
import com.esf.calisthenics.core.model.AvatarPrefs
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

class AvatarViewModel(
    observeAthlete: ObserveAthleteUseCase,
    private val savePrefs: SavePrefsUseCase,
    private val acknowledgeLook: AcknowledgeLookUseCase,
) : ViewModel() {
    val athlete: StateFlow<Athlete?> = observeAthlete().stateIn(viewModelScope, SharingStarted.Eagerly, null)

    fun save(prefs: AvatarPrefs, then: () -> Unit) {
        viewModelScope.launch {
            savePrefs(prefs)
            athlete.value?.let { acknowledgeLook(AvatarEngine.forAthlete(it.copy(prefs = prefs)).signature) }
            then()
        }
    }
}

/** Character creation (onboarding) and editing (from Home). */
@Composable
fun AvatarScreen(viewModel: AvatarViewModel, onboarding: Boolean, onDone: () -> Unit) {
    val athlete by viewModel.athlete.collectAsStateWithLifecycle()
    val a = athlete ?: return
    val spec = remember(a) { AvatarEngine.forAthlete(a) }
    var prefs by remember(a.id) { mutableStateOf(a.prefs ?: spec.prefs) }
    Column(
        Modifier.fillMaxSize().statusBarsPadding().verticalScroll(rememberScrollState()).padding(20.dp),
    ) {
        Text(if (onboarding) "CREATE YOUR ATHLETE" else "YOUR ATHLETE", style = MaterialTheme.typography.labelSmall, color = EsfColors.Accent)
        Text(if (onboarding) "Make it yours" else "Edit your look", style = MaterialTheme.typography.headlineMedium, fontWeight = FontWeight.Black)
        Spacer(Modifier.height(8.dp))
        var powerUps by remember { mutableStateOf(0) }
        AvatarEditor(spec, prefs, { prefs = it }, preview = {
            Box {
                AthleteStage(it, Modifier.fillMaxWidth().height(320.dp), powerUpKey = powerUps)
                if (prefs.anime) {
                    androidx.compose.material3.FilledTonalButton(
                        onClick = { powerUps++ },
                        modifier = Modifier.align(Alignment.BottomEnd).padding(10.dp),
                    ) { Text("⚡ Power up") }
                }
            }
        })
        Spacer(Modifier.height(20.dp))
        Button(onClick = { viewModel.save(prefs, onDone) }, modifier = Modifier.fillMaxWidth().height(52.dp)) {
            Text(if (onboarding) "Continue" else "Save", fontWeight = FontWeight.Bold)
        }
    }
}
