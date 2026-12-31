package com.forja.app.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.blur
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.LifecycleResumeEffect
import com.forja.app.LocalRepo
import com.forja.app.domain.Adaptation
import com.forja.app.domain.MoodRules
import com.forja.app.domain.PudoMood
import com.forja.app.domain.PudoRules
import com.forja.app.ui.components.PrimaryButton
import com.forja.app.ui.components.Pudo
import com.forja.app.ui.components.pressable
import com.forja.app.ui.theme.Fx
import com.forja.app.ui.theme.Rx
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch

/** Al abrir la app, una vez al día: ¿cómo te sientes? La ventana flota sobre el fondo desenfocado. */
@Composable
fun MoodHost(content: @Composable () -> Unit) {
    val repo = LocalRepo.current
    var ask by remember { mutableStateOf(false) }
    var resumed by remember { mutableIntStateOf(0) }
    LifecycleResumeEffect(Unit) { resumed++; onPauseOrDispose { } }
    LaunchedEffect(resumed) {
        val today = repo.today().toEpochDay()
        val entry = repo.dayFlow(repo.today()).first()
        // No interrumpe el recorrido inicial ni una sesión a medias.
        if (repo.settings.tourDone.first() && repo.settings.moodAsked.first() != today && (entry?.mood ?: 0) == 0 && repo.workout.first() == null) ask = true
    }
    val survey by repo.survey.collectAsState()
    val party by repo.party.collectAsState()
    val show = ask && survey == null && party == null
    Box(Modifier.fillMaxSize()) {
        Box(if (show) Modifier.fillMaxSize().blur(18.dp) else Modifier.fillMaxSize()) { content() }
        if (show) MoodWindow { ask = false }
    }
}

@Composable
private fun MoodWindow(onClose: () -> Unit) {
    val repo = LocalRepo.current
    val app = androidx.compose.ui.platform.LocalContext.current.applicationContext as com.forja.app.ForjaApp
    val scope = rememberCoroutineScope()
    val met by repo.settings.pudoMet.collectAsState(initial = true)
    val hello = remember(met) { !met }
    var rec by remember { mutableStateOf<Adaptation?>(null) }
    var mood by remember { mutableIntStateOf(0) }
    fun done(a: Adaptation?) {
        onClose()
        app.appScope.launch {
            repo.settings.setMoodAsked(repo.today().toEpochDay()); repo.settings.setPudoMet()
            if (a != null) repo.setAdaptation(a)
        }
    }
    BackHandler { done(null) }
    Box(Modifier.fillMaxSize().background(Color(0x66000000)).clickable(remember { MutableInteractionSource() }, null) {}.systemBarsPadding().padding(14.dp), contentAlignment = Alignment.Center) {
        Column(
            Modifier.widthIn(max = 460.dp).fillMaxWidth().shadow(24.dp, Rx.Card).clip(Rx.Card).background(Fx.Surface).verticalScroll(rememberScrollState()).padding(18.dp),
            horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            val r = rec
            Pudo(if (r == null) PudoMood.READY else PudoRules.of(r), Modifier.size(196.dp), moving = true)
            if (r == null) {
                Text("¿Cómo te sientes hoy?", style = MaterialTheme.typography.headlineMedium, textAlign = TextAlign.Center)
                Text(if (hello) "Soy Pudo, y desde hoy entreno contigo. Con tu respuesta ajusto lo que toca." else "Con esto ajusto lo de hoy.", style = MaterialTheme.typography.bodyMedium, color = Fx.Sub, textAlign = TextAlign.Center)
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(5.dp)) {
                    (1..5).forEach { m ->
                        val color = moodDayColors[m - 1]
                        Column(
                            Modifier.weight(1f).heightIn(min = 84.dp).semantics(mergeDescendants = true) { contentDescription = "Me siento: ${MoodRules.labels[m - 1]}" }.pressable({
                                scope.launch {
                                    repo.setMood(m); mood = m
                                    val day = repo.resolvedToday().day
                                    val entry = repo.dayFlow(repo.today()).first()
                                    if (day != null && day.sport == null && entry?.trained != true) rec = MoodRules.recommend(m, entry) else done(null)
                                }
                            }).clip(Rx.Control).background(Fx.Surface2).padding(vertical = 10.dp),
                            horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(6.dp, Alignment.CenterVertically),
                        ) {
                            Icon(moodIcons[m - 1], null, tint = color, modifier = Modifier.size(34.dp))
                            Text(MoodRules.labels[m - 1], style = MaterialTheme.typography.labelSmall, color = color, textAlign = TextAlign.Center)
                        }
                    }
                }
                TextButton({ done(null) }, Modifier.align(Alignment.CenterHorizontally)) { Text("Ahora no", color = Fx.Sub) }
            } else {
                Text(r.label, style = MaterialTheme.typography.headlineMedium, textAlign = TextAlign.Center)
                Text(r.sub, style = MaterialTheme.typography.bodyMedium, color = Fx.Soft, textAlign = TextAlign.Center)
                PrimaryButton("Usar esta", Modifier.fillMaxWidth()) { done(r) }
                if (r != Adaptation.NORMAL) TextButton({ done(Adaptation.NORMAL) }, Modifier.align(Alignment.CenterHorizontally)) { Text("Dejar la completa", color = Fx.Sub) }
            }
        }
    }
}
