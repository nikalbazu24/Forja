package com.forja.app.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import com.forja.app.data.ExerciseLibrary
import com.forja.app.data.RoutineDay
import com.forja.app.ui.components.ExerciseAnim
import com.forja.app.ui.components.PrimaryButton
import com.forja.app.ui.components.pressable
import com.forja.app.ui.theme.Fx

/** Ver la rutina de hoy sin abrir la sesión: el reloj no parte. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun RoutinePeek(day: RoutineDay, onExercise: (String) -> Unit, onStart: () -> Unit, start: String? = "Empezar", sub: String? = null, more: @Composable ColumnScope.() -> Unit = {}, onDismiss: () -> Unit) {
    ModalBottomSheet(onDismissRequest = onDismiss, sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true), containerColor = Fx.Surface) {
        Column(Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).padding(horizontal = 20.dp).padding(bottom = 28.dp)) {
            Text(day.title, style = MaterialTheme.typography.headlineMedium)
            Text(sub ?: "${day.estimatedMinutes} min. Solo para mirar: el reloj no parte.", style = MaterialTheme.typography.bodySmall, color = Fx.Sub)
            listOf("Calentar" to day.warmup, "Principal" to day.main, "Calma" to day.cooldown).forEach { (block, list) ->
                if (list.isNotEmpty()) Text(block, style = MaterialTheme.typography.titleMedium, color = Fx.Soft, modifier = Modifier.padding(top = 14.dp, bottom = 4.dp))
                list.forEach { pe ->
                    ExerciseLibrary.get(pe.exerciseId)?.let { ex ->
                        Row(Modifier.fillMaxWidth().pressable({ onExercise(ex.id) }).padding(vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                            Box(Modifier.size(56.dp).clip(CircleShape).background(Color.White)) { ExerciseAnim(ex.id, ex.name, Modifier.fillMaxSize(), paused = true, inset = 3.dp) }
                            Text(ex.name, style = MaterialTheme.typography.titleSmall, modifier = Modifier.weight(1f).padding(horizontal = 12.dp))
                            Text(dose(pe), style = MaterialTheme.typography.bodyMedium, color = Fx.Sub)
                        }
                    }
                }
            }
            start?.let { PrimaryButton(it, Modifier.fillMaxWidth().padding(top = 14.dp), onClick = onStart) }
            more()
        }
    }
}
