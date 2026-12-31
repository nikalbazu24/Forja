@file:OptIn(androidx.compose.foundation.ExperimentalFoundationApi::class)

package com.forja.app.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.forja.app.LocalRepo
import com.forja.app.data.Exercise
import com.forja.app.data.ExerciseCatalog
import com.forja.app.ui.components.*
import com.forja.app.ui.theme.Fx
import com.forja.app.ui.theme.Rx
import kotlinx.coroutines.launch

/**
 * Elegir por qué ejercicio cambiar. Por defecto se ven las opciones juntas; en Ajustes se puede pasar a deslizar.
 * [canKeep]: se puede dejar siempre en la rutina. [canToday]: se puede cambiar solo por hoy.
 */
@Composable
fun SwapPicker(current: Exercise, used: Set<String>, canKeep: Boolean, canToday: Boolean, onDone: (Exercise, always: Boolean) -> Unit) {
    val repo = LocalRepo.current
    val swipe by repo.settings.swipeSwap.collectAsState(initial = false)
    var alts by remember(current.id) { mutableStateOf<List<Exercise>?>(null) }
    var chosen by remember(current.id) { mutableStateOf<Exercise?>(null) }
    LaunchedEffect(current.id) { alts = repo.alternatives(current.id, used) }
    val list = alts
    val pick = chosen
    Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        when {
            list == null -> Text("Buscando opciones…", color = Fx.Sub)
            list.isEmpty() -> Text("No encontré otro parecido con tu equipamiento.", style = MaterialTheme.typography.bodyMedium, color = Fx.Sub)
            pick != null -> {
                Text(pick.name, style = MaterialTheme.typography.titleLarge)
                ExerciseAnim(pick.id, pick.name, Modifier.fillMaxWidth().height(220.dp).clip(Rx.Card))
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    if (canToday) SecondaryButton("Solo hoy", Modifier.weight(1f)) { onDone(pick, false) }
                    if (canKeep) PrimaryButton("Siempre", Modifier.weight(1f)) { onDone(pick, true) }
                }
                TextButton({ chosen = null }, Modifier.align(Alignment.CenterHorizontally)) { Text("Ver otras opciones", color = Fx.Ember) }
            }
            swipe -> Swipe(list) { chosen = it }
            else -> {
                Text("¿Máquina ocupada? Elige una de estas:", style = MaterialTheme.typography.bodyMedium, color = Fx.Sub)
                list.chunked(3).forEach { row ->
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        row.forEach { ex ->
                            Column(Modifier.weight(1f).pressable({ chosen = ex }).clip(Rx.Control).background(Fx.Surface2).padding(6.dp), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                ExerciseAnim(ex.id, ex.name, Modifier.fillMaxWidth().aspectRatio(1f).clip(Rx.Control), paused = true)
                                Text(ex.name, style = MaterialTheme.typography.labelMedium, textAlign = TextAlign.Center, maxLines = 3, minLines = 3)
                            }
                        }
                        repeat(3 - row.size) { Spacer(Modifier.weight(1f)) }
                    }
                }
            }
        }
    }
}

@Composable
private fun Swipe(list: List<Exercise>, onPick: (Exercise) -> Unit) {
    val state = rememberPagerState { list.size }
    val scope = rememberCoroutineScope()
    val at = state.currentPage.coerceIn(list.indices)
    HorizontalPager(state, Modifier.fillMaxWidth(), pageSpacing = 12.dp) { i ->
        val ex = list[i]
        Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(8.dp)) {
            ExerciseAnim(ex.id, ex.name, Modifier.fillMaxWidth().height(220.dp).clip(Rx.Card))
            Text(ex.name, style = MaterialTheme.typography.titleMedium, textAlign = TextAlign.Center, minLines = 2, maxLines = 2)
            Text(ExerciseCatalog.gear(ex), style = MaterialTheme.typography.bodySmall, color = Fx.Sub)
        }
    }
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween) {
        RoundButton(Icons.Rounded.ChevronLeft, "Anterior", color = Fx.Surface2) { scope.launch { state.animateScrollToPage((at + list.size - 1) % list.size) } }
        Row(horizontalArrangement = Arrangement.spacedBy(5.dp)) {
            list.indices.forEach { i -> Box(Modifier.size(width = if (i == at) 18.dp else 7.dp, height = 7.dp).clip(CircleShape).background(if (i == at) Fx.Ink else Fx.Track)) }
        }
        RoundButton(Icons.Rounded.ChevronRight, "Siguiente", color = Fx.Surface2) { scope.launch { state.animateScrollToPage((at + 1) % list.size) } }
    }
    PrimaryButton("Usar este", Modifier.fillMaxWidth()) { onPick(list[at]) }
}
