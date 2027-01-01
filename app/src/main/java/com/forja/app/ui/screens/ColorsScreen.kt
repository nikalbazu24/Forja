package com.forja.app.ui.screens

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.semantics.ProgressBarRangeInfo
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.progressBarRangeInfo
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.setProgress
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.forja.app.AppColors
import com.forja.app.LocalRepo
import com.forja.app.domain.ColorPick
import com.forja.app.domain.Look
import com.forja.app.domain.Looks
import com.forja.app.domain.PudoMood
import com.forja.app.domain.Tone
import com.forja.app.ui.components.ForjaCard
import com.forja.app.ui.components.LogoMark
import com.forja.app.ui.components.Pill
import com.forja.app.ui.components.Pudo
import com.forja.app.ui.components.ScreenScaffold
import com.forja.app.ui.components.Segmented
import com.forja.app.ui.components.StreakFlame
import com.forja.app.ui.components.SwitchRow
import com.forja.app.ui.components.pressable
import com.forja.app.ui.theme.Fx
import com.forja.app.ui.theme.Rx
import com.forja.app.ui.theme.ThemeMode
import kotlinx.coroutines.launch

/** Colores: elegir una paleta, armar la propia y decidir si el ícono del teléfono la acompaña. Todo se ve al instante en la app entera. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun ColorsScreen(onBack: () -> Unit) {
    val repo = LocalRepo.current
    val scope = rememberCoroutineScope()
    val theme by repo.settings.theme.collectAsState(initial = "SYSTEM")
    var pick by remember { mutableStateOf(AppColors.pick) }
    fun show(p: ColorPick) { pick = p; AppColors.show(p) }
    fun save(p: ColorPick) { show(p); scope.launch { repo.settings.setColors(p) } }
    val look = Fx.look
    ScreenScaffold("Colores", onBack) {
        Segmented(ThemeMode.entries.map { it.label }, ThemeMode.entries.indexOfFirst { it.name == theme }.coerceAtLeast(0)) { i -> scope.launch { repo.settings.setTheme(ThemeMode.entries[i].name) } }
        Box(Modifier.fillMaxWidth().clip(Rx.Card).background(Brush.linearGradient(Fx.Coach)).padding(start = 18.dp, top = 14.dp, bottom = 14.dp, end = 10.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text(look.name, style = MaterialTheme.typography.headlineSmall)
                    Text(look.note, style = MaterialTheme.typography.bodyMedium, color = Fx.Soft)
                    Row(Modifier.padding(top = 6.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        IconPlate(Looks.all.first { it.id == Looks.icon(pick) }, 54.dp)
                        StreakFlame(true, height = 40.dp, still = true)
                    }
                }
                Pudo(PudoMood.READY, Modifier.size(136.dp), moving = true)
            }
        }
        Looks.all.chunked(4).forEach { row ->
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) { row.forEach { l -> Swatch(l, pick.id == l.id, Modifier.weight(1f)) { save(pick.copy(id = l.id)) } } }
        }
        val mine = pick.id == Looks.MINE
        Row(
            Modifier.fillMaxWidth().pressable({ if (!mine) save(pick.copy(id = Looks.MINE)) }).semantics { selected = mine }.clip(Rx.Control)
                .background(Fx.Surface).then(if (mine) Modifier.border(3.dp, Fx.Text, Rx.Control) else Modifier).heightIn(min = 68.dp).padding(horizontal = 16.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            Box(Modifier.size(44.dp).clip(CircleShape).background(Brush.sweepGradient(Rainbow)), contentAlignment = Alignment.Center) { Box(Modifier.size(28.dp).clip(CircleShape).background(Fx.Surface), contentAlignment = Alignment.Center) { Icon(Icons.Rounded.Tune, null, tint = Fx.Text, modifier = Modifier.size(18.dp)) } }
            Column(Modifier.weight(1f)) {
                Text("Hacer la mía", style = MaterialTheme.typography.titleSmall)
                Text("Elige tu color y el del fuego", style = MaterialTheme.typography.bodySmall, color = Fx.Sub)
            }
        }
        if (mine) ForjaCard {
            Text("Color principal", style = MaterialTheme.typography.titleSmall)
            HueSlider(pick.hue, "Color principal", { show(pick.copy(hue = it)) }) { save(pick.copy(hue = it)) }
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Pill("Vivo", !pick.soft) { save(pick.copy(soft = false)) }
                Pill("Suave", pick.soft) { save(pick.copy(soft = true)) }
            }
            Text("Color del fuego", style = MaterialTheme.typography.titleSmall, modifier = Modifier.padding(top = 14.dp))
            Text("La racha, los músculos de hoy y la llama de Pudo", style = MaterialTheme.typography.bodySmall, color = Fx.Sub, modifier = Modifier.padding(bottom = 8.dp))
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Pill("Naranjo", pick.fire == -1) { save(pick.copy(fire = -1)) }
                Pill("El mismo", pick.fire == -2) { save(pick.copy(fire = -2)) }
                Pill("Otro", pick.fire >= 0) { if (pick.fire < 0) save(pick.copy(fire = (pick.hue + 150) % 360)) }
            }
            if (pick.fire >= 0) HueSlider(pick.fire, "Color del fuego", { show(pick.copy(fire = it)) }) { save(pick.copy(fire = it)) }
            Text("Fondo en modo oscuro", style = MaterialTheme.typography.titleSmall, modifier = Modifier.padding(top = 14.dp, bottom = 8.dp))
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Pill("Negro puro", pick.black) { save(pick.copy(black = true)) }
                Pill("Con color", !pick.black) { save(pick.copy(black = false)) }
            }
        }
        ForjaCard {
            SwitchRow("Cambiar también el ícono", pick.icon, if (mine && pick.icon) "Usa el más parecido a tu color: ${Looks.all.first { it.id == Looks.icon(pick) }.name}" else null) { save(pick.copy(icon = it)) }
            Text("El ícono cambia cuando sales de Forja. En algunos teléfonos se sale de la pantalla de inicio: búscalo en tus apps y ponlo de nuevo.", style = MaterialTheme.typography.bodySmall, color = Fx.Sub)
        }
    }
}

private val Rainbow by lazy { (0..24).map { Color(Tone.vivid(it * 15.0 % 360)) } }

/** El ícono como se ve en el teléfono. */
@Composable
private fun IconPlate(l: Look, size: Dp) = Box(Modifier.size(size).clip(RoundedCornerShape(size * 0.28f)).background(Color(Looks.plate(l, isSystemInDarkTheme()))), contentAlignment = Alignment.Center) { LogoMark(size * 0.76f, look = l) }

/** Una paleta en chico: su fondo, su tarjeta, su botón y su fuego, en el modo que estás viendo. */
@Composable
private fun Swatch(l: Look, on: Boolean, modifier: Modifier, onClick: () -> Unit) {
    val s = l.shade(Fx.dark)
    Column(modifier.pressable(onClick).semantics { selected = on }, horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Box(Modifier.fillMaxWidth().height(74.dp).clip(Rx.Small).background(Color(s.bg)).border(if (on) 3.dp else 1.dp, if (on) Fx.Text else Fx.Line, Rx.Small), contentAlignment = Alignment.Center) {
            Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Row(Modifier.clip(Rx.Round).background(Color(s.surface)).padding(horizontal = 7.dp, vertical = 5.dp), horizontalArrangement = Arrangement.spacedBy(5.dp)) {
                    Box(Modifier.size(15.dp).clip(CircleShape).background(Color(s.ring))); Box(Modifier.size(15.dp).clip(CircleShape).background(Color(s.fire)))
                }
                Box(Modifier.size(48.dp, 22.dp).clip(Rx.Round).background(Color(s.action)), contentAlignment = Alignment.Center) { if (on) Icon(Icons.Rounded.Check, null, tint = Color(s.onAction), modifier = Modifier.size(17.dp)) }
            }
        }
        Text(l.name, style = MaterialTheme.typography.labelSmall, textAlign = TextAlign.Center, maxLines = 2, minLines = 2)
    }
}

/** Barra con todos los tonos: se toca o se arrastra. [onMove] muestra el cambio y [onEnd] lo guarda. */
@Composable
private fun HueSlider(hue: Int, label: String, onMove: (Int) -> Unit, onEnd: (Int) -> Unit) {
    val move by rememberUpdatedState(onMove); val end by rememberUpdatedState(onEnd)
    Canvas(
        Modifier.fillMaxWidth().padding(vertical = 8.dp).height(52.dp)
            .semantics { contentDescription = label; progressBarRangeInfo = ProgressBarRangeInfo(hue.toFloat(), 0f..359f); setProgress { v -> end(v.toInt().coerceIn(0, 359)); true } }
            .pointerInput(Unit) { detectTapGestures { o -> end(at(o.x, size.width, size.height)) } }
            .pointerInput(Unit) {
                var last = 0
                detectHorizontalDragGestures(onDragEnd = { end(last) }, onDragCancel = { end(last) }, onDragStart = { last = at(it.x, size.width, size.height) }) { c, _ -> c.consume(); val n = at(c.position.x, size.width, size.height); if (n != last) { last = n; move(n) } }
            },
    ) {
        val r = size.height / 2; val bar = 30.dp.toPx()
        drawRoundRect(Brush.horizontalGradient(Rainbow, startX = r, endX = size.width - r), Offset(r - bar / 2, r - bar / 2), Size(size.width - 2 * r + bar, bar), CornerRadius(bar / 2))
        val x = r + (size.width - 2 * r) * hue / 359f
        drawCircle(Fx.Text, r, Offset(x, r)); drawCircle(Fx.Surface, r - 3.dp.toPx(), Offset(x, r)); drawCircle(Color(Tone.vivid(hue.toDouble())), r - 7.dp.toPx(), Offset(x, r))
    }
}

private fun at(x: Float, w: Int, h: Int): Int = ((x - h / 2f) / (w - h).coerceAtLeast(1) * 359).toInt().coerceIn(0, 359)
