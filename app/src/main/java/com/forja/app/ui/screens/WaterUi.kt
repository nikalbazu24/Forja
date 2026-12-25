@file:OptIn(androidx.compose.material3.ExperimentalMaterial3Api::class)

package com.forja.app.ui.screens

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Remove
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.forja.app.LocalRepo
import com.forja.app.data.Profile
import com.forja.app.domain.WaterPrefs
import com.forja.app.domain.WaterUnit
import com.forja.app.ui.components.*
import com.forja.app.ui.theme.Fx
import com.forja.app.ui.theme.Rx
import kotlinx.coroutines.launch

/** Agua de hoy: una gota que se llena y tres botones con tus medidas. */
@Composable
internal fun WaterCard(ml: Int, profile: Profile, extra: (WaterPrefs) -> Int = { 0 }) {
    val repo = LocalRepo.current
    val scope = rememberCoroutineScope()
    val prefs by repo.settings.water.collectAsState(initial = WaterPrefs())
    var open by remember { mutableStateOf(false) }
    val more = extra(prefs); val goal = prefs.goal(profile, more)
    ForjaCard {
        Row(Modifier.fillMaxWidth().pressable({ open = true }), verticalAlignment = Alignment.CenterVertically) {
            Drop(ml / goal.toFloat()); Spacer(Modifier.width(14.dp))
            Column(Modifier.weight(1f)) {
                Text(prefs.amount(ml), style = MaterialTheme.typography.titleLarge)
                Text("de ${prefs.amount(goal)} de agua" + if (more > 0) ", por tu movimiento" else "", style = MaterialTheme.typography.bodyMedium, color = Fx.Sub)
            }
            Text("Ajustar", style = MaterialTheme.typography.labelLarge, color = Fx.Ember, modifier = Modifier.padding(vertical = 14.dp))
        }
        Row(Modifier.padding(top = 14.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            WaterPrefs.names.forEachIndexed { i, n ->
                Column(Modifier.weight(1f).pressable({ scope.launch { repo.addWater(prefs.cups[i]) } }).semantics(mergeDescendants = true) { }.clip(Rx.Control).background(Fx.Surface2).heightIn(min = 60.dp).padding(vertical = 9.dp), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center) {
                    Text(n, style = MaterialTheme.typography.labelMedium); Text("+ ${WaterPrefs.size(prefs.cups[i])}", style = MaterialTheme.typography.bodySmall, color = Fx.Sub)
                }
            }
        }
    }
    if (open) WaterSheet(prefs, profile, more) { open = false }
}

@Composable
private fun Drop(part: Float) {
    val p by animateFloatAsState(part.coerceIn(0f, 1f), label = "agua")
    val full = Fx.Sky; val empty = Fx.Sky.copy(alpha = 0.18f)
    Canvas(Modifier.size(44.dp, 54.dp)) {
        val u = size.width / 44f
        val d = Path().apply { moveTo(22 * u, 3 * u); cubicTo(32 * u, 17 * u, 39 * u, 25 * u, 39 * u, 34 * u); cubicTo(39 * u, 43.4f * u, 31.4f * u, 51 * u, 22 * u, 51 * u); cubicTo(12.6f * u, 51 * u, 5 * u, 43.4f * u, 5 * u, 34 * u); cubicTo(5 * u, 25 * u, 12 * u, 17 * u, 22 * u, 3 * u); close() }
        drawPath(d, empty)
        clipPath(d) { val top = (51 - 48 * p) * u; drawRect(full, Offset(0f, top), Size(size.width, size.height - top)) }
    }
}

@Composable
internal fun WaterSheet(prefs: WaterPrefs, profile: Profile, extra: Int = 0, onDismiss: () -> Unit) {
    val repo = LocalRepo.current
    val scope = rememberCoroutineScope()
    val log by repo.waterLog.collectAsState(initial = emptyList())
    fun set(p: WaterPrefs) { scope.launch { repo.setWaterPrefs(p) } }
    val goal = prefs.goal(profile, extra)
    ModalBottomSheet(onDismissRequest = onDismiss, sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true), containerColor = Fx.Surface) {
        Column(Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).padding(horizontal = 18.dp).padding(bottom = 24.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) { Text("Tu agua", style = MaterialTheme.typography.headlineSmall, modifier = Modifier.weight(1f)); SoftPill("Listo", true, onDismiss) }
            Text("Meta del día", style = MaterialTheme.typography.titleSmall)
            Row(Modifier.fillMaxWidth().clip(Rx.Round).background(Fx.Surface2).padding(6.dp), verticalAlignment = Alignment.CenterVertically) {
                RoundButton(Icons.Rounded.Remove, "Bajar la meta") { set(prefs.copy(goalMl = (goal - 250).coerceAtLeast(500))) }
                Text(prefs.amount(goal), style = MaterialTheme.typography.headlineSmall, textAlign = TextAlign.Center, modifier = Modifier.weight(1f))
                RoundButton(Icons.Rounded.Add, "Subir la meta") { set(prefs.copy(goalMl = (goal + 250).coerceAtMost(5000))) }
            }
            if (extra > 0) Text("Incluye ${WaterPrefs.size(extra)} por lo que te moviste hoy.", style = MaterialTheme.typography.bodyMedium, color = Fx.Sub)
            if (WaterPrefs.askDoctor(profile)) Text("Si tu médico te limitó los líquidos, usa la cantidad que te indicó.", style = MaterialTheme.typography.bodyMedium, color = Fx.Gold)
            else if (prefs.goalMl != 0 && prefs.goalMl != WaterPrefs.suggested(profile)) Text("Usar la sugerida${if (profile.weightKg != null) " para tu peso" else ""}: ${prefs.amount(WaterPrefs.suggested(profile))}", style = MaterialTheme.typography.labelLarge, color = Fx.Ember, modifier = Modifier.pressable({ set(prefs.copy(goalMl = 0)) }).padding(vertical = 10.dp))
            Text("Cómo la mides", style = MaterialTheme.typography.titleSmall)
            Box(Modifier.clip(Rx.Round).background(Fx.Surface2)) { SheetTabs(WaterUnit.entries.map { it.label }, prefs.unit.ordinal) { set(prefs.copy(unit = WaterUnit.entries[it])) } }
            Text("Tus botones rápidos", style = MaterialTheme.typography.titleSmall)
            Column {
                WaterPrefs.names.forEachIndexed { i, n ->
                    if (i > 0) Hair()
                    Row(Modifier.heightIn(min = 60.dp), verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.weight(1f)) { Text(n, style = MaterialTheme.typography.titleSmall); Text("${WaterPrefs.thousands(prefs.cups[i])} ml", style = MaterialTheme.typography.bodyMedium, color = Fx.Sub) }
                        RoundButton(Icons.Rounded.Remove, "Menos en $n", color = Fx.Surface2) { set(prefs.withCup(i, prefs.cups[i] - 50)) }; Spacer(Modifier.width(8.dp))
                        RoundButton(Icons.Rounded.Add, "Más en $n", color = Fx.Surface2) { set(prefs.withCup(i, prefs.cups[i] + 50)) }
                    }
                }
            }
            log.lastOrNull()?.let { last ->
                Box(Modifier.fillMaxWidth().pressable({ scope.launch { repo.undoWater() } }).clip(Rx.Round).background(Fx.Surface2).heightIn(min = 52.dp), contentAlignment = Alignment.Center) { Text("Deshacer lo último: ${WaterPrefs.size(last)}", style = MaterialTheme.typography.titleSmall) }
            }
        }
    }
}
