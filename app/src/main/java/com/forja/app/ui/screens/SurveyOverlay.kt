@file:OptIn(androidx.compose.foundation.layout.ExperimentalLayoutApi::class)

package com.forja.app.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.foundation.background
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.clickable
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.blur
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.forja.app.LocalRepo
import com.forja.app.data.SessionType
import com.forja.app.data.Survey
import com.forja.app.data.painZones
import com.forja.app.ui.components.PrimaryButton
import com.forja.app.ui.theme.Fx
import com.forja.app.ui.theme.Rx
import kotlinx.coroutines.launch

private val moods = listOf("Sin energía" to Icons.Rounded.Bedtime, "Cansado" to Icons.Rounded.SentimentDissatisfied, "Bien" to Icons.Rounded.SentimentSatisfied, "Con fuerza" to Icons.Rounded.FitnessCenter, "A tope" to Icons.Rounded.LocalFireDepartment)
private val levels = listOf("Fácil" to "Si se repite, te propongo un poco más.", "Justo" to "Mantengo el plan como está.", "Me costó" to "Si se repite, te propongo aflojar un poco.")

/** Pone la encuesta flotando sobre la app, con el fondo desenfocado (en Android 12 o más; antes, solo oscurecido). */
@Composable
fun SurveyHost(content: @Composable () -> Unit) {
    val repo = LocalRepo.current
    val survey by repo.survey.collectAsState()
    val party by repo.party.collectAsState()
    Box(Modifier.fillMaxSize()) {
        Box(if (survey != null) Modifier.fillMaxSize().blur(18.dp) else Modifier.fillMaxSize()) { content() }
        survey?.let { key(it.ids) { SurveyWindow(it) } }
        // Primero cuentas cómo quedaste; después, Pudo celebra.
        if (survey == null) party?.let { PartyScreen(it) { repo.closeParty() } }
    }
}

@Composable
private fun SurveyWindow(s: Survey) {
    val repo = LocalRepo.current
    val scope = rememberCoroutineScope()
    var mood by remember { mutableStateOf<String?>(null) }
    var level by remember { mutableIntStateOf(-1) }
    var note by remember { mutableStateOf("") }
    var hurt by remember { mutableStateOf(false) }
    var zone by remember { mutableStateOf<String?>(null) }
    BackHandler { repo.closeSurvey() }
    // Tocar afuera no cierra ni pasa al fondo: así no se pierde lo respondido por un toque sin querer.
    Box(Modifier.fillMaxSize().background(Color(0x66000000)).clickable(remember { MutableInteractionSource() }, null) {}.systemBarsPadding().imePadding().padding(horizontal = 14.dp, vertical = 10.dp), contentAlignment = Alignment.Center) {
        Column(
            Modifier.widthIn(max = 460.dp).fillMaxWidth().shadow(24.dp, Rx.Card).clip(Rx.Card).background(Fx.Surface).verticalScroll(rememberScrollState()).padding(18.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            val sport = s.type == SessionType.SPORT_TEAM || s.type == SessionType.SPORT_SOLO
            Row(verticalAlignment = Alignment.Top) {
                Column(Modifier.weight(1f)) {
                    Text(if (s.type == SessionType.ROUTINE) "Entreno terminado" else "Actividad terminada", style = MaterialTheme.typography.labelLarge, color = Fx.Ember)
                    Text("¿Cómo quedaste?", style = MaterialTheme.typography.headlineMedium)
                    Text(s.title, style = MaterialTheme.typography.bodyMedium, color = Fx.Sub, maxLines = 2)
                }
                Text("${s.minutes} min", style = MaterialTheme.typography.labelLarge, modifier = Modifier.clip(Rx.Round).background(Fx.Surface2).padding(horizontal = 12.dp, vertical = 8.dp))
            }
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(5.dp)) {
                moods.forEach { (name, icon) ->
                    val on = mood == name
                    Column(
                        Modifier.weight(1f).heightIn(min = 88.dp).clip(Rx.Control).background(if (on) Fx.Ink else Fx.Surface2).selectable(on, role = Role.RadioButton) { mood = if (on) null else name }.padding(horizontal = 2.dp, vertical = 10.dp),
                        horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(6.dp, Alignment.CenterVertically),
                    ) {
                        Icon(icon, null, tint = if (on) Fx.OnInk else Fx.Text, modifier = Modifier.size(28.dp))
                        Text(name, style = MaterialTheme.typography.labelSmall, color = if (on) Fx.OnInk else Fx.Text, textAlign = TextAlign.Center)
                    }
                }
            }
            Text(if (sport) "¿Y el partido, cómo estuvo?" else if (s.type == SessionType.ROUTINE) "¿Y el entreno, cómo estuvo?" else "¿Y cómo estuvo?", style = MaterialTheme.typography.titleSmall)
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                levels.forEachIndexed { i, l -> SurveyChoice(l.first, level == i, Modifier.weight(1f)) { level = if (level == i) -1 else i } }
            }
            Text(if (level < 0) "Con esto ajusto tus próximas semanas." else levels[level].second, style = MaterialTheme.typography.bodySmall, color = Fx.Sub)
            OutlinedTextField(note, { note = it.take(200) }, placeholder = { Text("¿Algo que recordar de hoy? (opcional)") }, modifier = Modifier.fillMaxWidth(), shape = Rx.Control)
            Text(
                zone?.let { "Dolor anotado: ${it.lowercase()}" } ?: "Me dolió algo", style = MaterialTheme.typography.titleSmall, color = Fx.Danger, textAlign = TextAlign.Center,
                modifier = Modifier.fillMaxWidth().clip(Rx.Round).background(Fx.Danger.copy(alpha = 0.12f)).clickable { hurt = !hurt; if (!hurt) zone = null }.padding(vertical = 14.dp),
            )
            AnimatedVisibility(hurt, enter = expandVertically() + fadeIn()) {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        painZones.keys.forEach { z -> SurveyChoice(z, zone == z, Modifier) { zone = if (zone == z) null else z } }
                    }
                    Text("Queda en tu registro de dolor. Esto no reemplaza una evaluación médica.", style = MaterialTheme.typography.bodySmall, color = Fx.Sub)
                }
            }
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                PrimaryButton("Guardar", Modifier.weight(2f)) { scope.launch { repo.answerSurvey(s, mood, level, note, zone) } }
                Text("Omitir", style = MaterialTheme.typography.titleSmall, color = Fx.Sub, textAlign = TextAlign.Center, modifier = Modifier.weight(1f).clip(Rx.Round).clickable { repo.closeSurvey() }.padding(vertical = 18.dp))
            }
        }
    }
}

@Composable
internal fun SurveyChoice(text: String, on: Boolean, modifier: Modifier, onClick: () -> Unit) {
    Box(modifier.heightIn(min = 48.dp).clip(Rx.Round).background(if (on) Fx.Ink else Fx.Surface2).selectable(on, role = Role.RadioButton, onClick = onClick).padding(horizontal = 14.dp), contentAlignment = Alignment.Center) {
        Text(text, style = MaterialTheme.typography.labelLarge, color = if (on) Fx.OnInk else Fx.Text, maxLines = 1)
    }
}
