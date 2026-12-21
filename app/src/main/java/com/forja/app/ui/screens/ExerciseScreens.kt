package com.forja.app.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.PlayCircle
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.unit.dp
import androidx.navigation.NavController
import com.forja.app.LocalRepo
import com.forja.app.data.ExKind
import com.forja.app.data.Exercise
import com.forja.app.data.ExerciseLibrary
import com.forja.app.data.Equipment
import com.forja.app.data.Profile
import com.forja.app.ui.components.BodyMap
import com.forja.app.ui.components.Dot
import com.forja.app.ui.components.ForjaCard
import com.forja.app.ui.components.InfoBox
import com.forja.app.ui.components.Pill
import com.forja.app.ui.components.SectionTitle
import com.forja.app.ui.components.Tag
import com.forja.app.ui.components.TopBar
import com.forja.app.ui.theme.Fx

@Composable
fun ExercisesScreen(nav: NavController) {
    var query by remember { mutableStateOf("") }
    var kind by remember { mutableStateOf<ExKind?>(null) }
    val list = remember(query, kind) {
        ExerciseLibrary.all.filter { ex ->
            (kind == null || ex.kind == kind) &&
                (query.isBlank() || ex.name.contains(query, true) || ex.primary.any { it.label.contains(query, true) } || ex.secondary.any { it.label.contains(query, true) })
        }
    }
    LazyColumn(
        Modifier.fillMaxSize(),
        contentPadding = PaddingValues(start = 20.dp, end = 20.dp, top = 12.dp, bottom = 24.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        item { Text("Ejercicios", style = MaterialTheme.typography.headlineLarge) }
        item {
            Text("Cada uno explicado paso a paso, para que puedas hacerlo aunque nunca hayas entrenado.", style = MaterialTheme.typography.bodyMedium, color = Fx.Sub)
        }
        item {
            OutlinedTextField(
                query, { query = it }, modifier = Modifier.fillMaxWidth(), singleLine = true,
                leadingIcon = { Icon(Icons.Rounded.Search, null, tint = Fx.Sub) },
                placeholder = { Text("Busca por nombre o músculo (ej: glúteos)") },
                shape = RoundedCornerShape(18.dp),
                colors = OutlinedTextFieldDefaults.colors(focusedBorderColor = Fx.Ember, unfocusedBorderColor = Fx.Line),
            )
        }
        item {
            Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Pill("Todos", kind == null) { kind = null }
                ExKind.entries.forEach { k -> Pill(k.label, kind == k) { kind = k } }
            }
        }
        items(list, key = { it.id }) { ex -> ExerciseRow(ex) { nav.navigate("exercise/${ex.id}") } }
    }
}

@Composable
private fun ExerciseRow(ex: Exercise, onClick: () -> Unit) {
    ForjaCard(onClick = onClick, padding = PaddingValues(16.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.width(64.dp)) { BodyMap(ex.primary, ex.secondary, showLegend = false) }
            Spacer(Modifier.width(14.dp))
            Column(Modifier.weight(1f)) {
                Text(ex.name, style = MaterialTheme.typography.titleMedium)
                Text(ex.primary.joinToString { it.label }, style = MaterialTheme.typography.bodySmall, color = Fx.Sub)
                Spacer(Modifier.height(6.dp))
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    repeat(3) { i -> Dot(if (i < ex.difficulty) Fx.Ember else Fx.Surface2, 7.dp) }
                    Spacer(Modifier.width(6.dp))
                    Text(ex.kind.label + if (ex.equipment != Equipment.NONE) " · ${ex.equipment.label}" else " · Sin equipo",
                        style = MaterialTheme.typography.labelSmall, color = Fx.Sub)
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun ExerciseDetailScreen(id: String, onBack: () -> Unit) {
    val ex = ExerciseLibrary.get(id)
    val profile by LocalRepo.current.profile.collectAsState(initial = Profile())
    Column(Modifier.fillMaxSize().background(Fx.Bg).statusBarsPadding()) {
        TopBar(ex?.name ?: "Ejercicio", onBack)
        if (ex == null) return@Column
        Column(
            Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 20.dp).padding(bottom = 32.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Tag(ex.kind.label, Fx.Gold)
                Tag(if (ex.equipment == Equipment.NONE) "Sin equipamiento" else ex.equipment.label, Fx.Blue)
                Tag(listOf("Fácil", "Intermedio", "Exigente")[ex.difficulty - 1], Fx.Ember)
                if (ex.impact) Tag("Con impacto", Fx.Danger)
            }
            val risky = ex.avoidIf.filter { it in profile.conditions }
            if (risky.isNotEmpty()) {
                InfoBox("No es recomendable para ti por: ${risky.joinToString { it.label }}. Usa la versión más fácil o pide otro ejercicio.", color = Fx.Danger, title = "Atención")
            }
            // Video demostrativo (se conectará más adelante)
            Box(
                Modifier.fillMaxWidth().aspectRatio(16f / 9f).clip(RoundedCornerShape(22.dp)).background(Fx.Surface)
                    .border(1.dp, Fx.Line, RoundedCornerShape(22.dp)),
                contentAlignment = Alignment.Center,
            ) {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Icon(Icons.Rounded.PlayCircle, null, tint = Fx.Sub, modifier = Modifier.size(48.dp))
                    Text("Video demostrativo: próximamente", style = MaterialTheme.typography.bodySmall, color = Fx.Sub)
                }
            }
            ForjaCard {
                Text("Músculos que trabaja", style = MaterialTheme.typography.titleLarge)
                Spacer(Modifier.height(8.dp))
                BodyMap(ex.primary, ex.secondary, Modifier.fillMaxWidth().padding(horizontal = 24.dp))
            }
            Text(ex.description, style = MaterialTheme.typography.bodyLarge, color = Fx.Soft)
            SectionTitle("Paso a paso")
            ex.steps.forEachIndexed { i, s ->
                Row(verticalAlignment = Alignment.Top) {
                    Box(Modifier.size(28.dp).clip(CircleShape).background(Fx.EmberDeep), contentAlignment = Alignment.Center) {
                        Text("${i + 1}", style = MaterialTheme.typography.labelMedium, color = Fx.Ember)
                    }
                    Spacer(Modifier.width(12.dp))
                    Text(s, style = MaterialTheme.typography.bodyLarge, color = Fx.Soft, modifier = Modifier.weight(1f))
                }
            }
            InfoBox(ex.breathing, title = "Respiración")
            SectionTitle("Errores comunes")
            ex.mistakes.forEach { m -> Text("• $m", style = MaterialTheme.typography.bodyMedium, color = Fx.Soft) }
            InfoBox(ex.safety, color = Fx.Gold, title = "Seguridad")
            InfoBox(ex.easier, color = Fx.Lime, title = "Versión más fácil")
            InfoBox(ex.harder, color = Fx.Ember, title = "Versión más difícil")
        }
    }
}
