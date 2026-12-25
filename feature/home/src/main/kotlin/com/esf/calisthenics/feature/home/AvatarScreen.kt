package com.esf.calisthenics.feature.home

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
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
import com.esf.calisthenics.core.designsystem.avatar.AvatarEditor
import com.esf.calisthenics.core.domain.avatar.AvatarEngine
import com.esf.calisthenics.core.domain.usecase.AcknowledgeLookUseCase
import com.esf.calisthenics.core.domain.usecase.ObserveAthleteUseCase
import com.esf.calisthenics.core.domain.usecase.SavePrefsUseCase
import com.esf.calisthenics.core.model.Athlete
import com.esf.calisthenics.core.model.AvatarPrefs
import com.esf.calisthenics.core.model.BodyProfile
import kotlinx.coroutines.delay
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

    /** Called while choosing, so that nothing is lost when Android closes the app. */
    fun keep(prefs: AvatarPrefs, body: BodyProfile) { viewModelScope.launch { savePrefs(prefs, body, settled = false) } }

    fun save(prefs: AvatarPrefs, body: BodyProfile, then: () -> Unit) {
        viewModelScope.launch {
            savePrefs(prefs, body)
            athlete.value?.let { acknowledgeLook(AvatarEngine.forAthlete(it.copy(prefs = prefs)).signature) }
            then()
        }
    }
}

/** Character creation (onboarding) and editing (from Home). */
@Composable
fun AvatarScreen(
    viewModel: AvatarViewModel, onboarding: Boolean,
    /** The page to use an own photo on the passport and the profile. Not while signing up. */
    onPhoto: () -> Unit = {},
    onDone: () -> Unit,
) {
    val athlete by viewModel.athlete.collectAsStateWithLifecycle()
    val a = athlete ?: return
    val spec = remember(a) { AvatarEngine.forAthlete(a) }
    var prefs by remember(a.id) { mutableStateOf(a.prefs ?: spec.prefs) }
    var body by remember(a.id) { mutableStateOf(a.body ?: BodyProfile()) }
    var touched by remember(a.id) { mutableStateOf(false) }
    // During onboarding a saved look means "done", so there it waits for the button.
    if (touched && !onboarding) LaunchedEffect(prefs, body) { delay(500); viewModel.keep(prefs, body) }
    if (!onboarding) BackHandler { viewModel.save(prefs, body, onDone) }
    Column(Modifier.fillMaxSize().statusBarsPadding().navigationBarsPadding().padding(horizontal = 20.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
                if (onboarding) "Make it yours" else "Edit your athlete", style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Black,
                modifier = Modifier.weight(1f).padding(vertical = 10.dp),
            )
            if (!onboarding) TextButton(onClick = { viewModel.keep(prefs, body); onPhoto() }) { Text("Use my photo") }
        }
        var powerUps by remember { mutableStateOf(0) }
        AvatarEditor(
            spec, prefs, { prefs = it; touched = true }, body, { body = it; touched = true },
            shape = { AvatarEngine.shape(a, it) }, modifier = Modifier.weight(1f),
        ) { shown, stage, closeUp ->
            Box {
                AthleteStage(shown, stage, powerUpKey = powerUps, closeUp = closeUp)
                if (prefs.anime) {
                    androidx.compose.material3.FilledTonalButton(
                        onClick = { powerUps++ },
                        modifier = Modifier.align(Alignment.BottomEnd).padding(10.dp),
                    ) { Text("⚡ Power up") }
                }
            }
        }
        Button(onClick = { viewModel.save(prefs, body, onDone) }, modifier = Modifier.fillMaxWidth().padding(vertical = 10.dp).heightIn(min = 52.dp)) {
            Text(if (onboarding) "Continue" else "Done", fontWeight = FontWeight.Bold)
        }
    }
}
