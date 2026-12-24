@file:OptIn(androidx.compose.foundation.layout.ExperimentalLayoutApi::class)

package com.forja.app.ui.components

import androidx.compose.animation.animateColorAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import com.forja.app.ui.theme.Fx

val JunkPink = Color(0xFFFF5C8A)
val SkyBlue = Color(0xFF5DA9FF)

/** Pantalla con barra superior y contenido que se desliza. */
@Composable
fun ScreenScaffold(title: String, onBack: () -> Unit, content: @Composable ColumnScope.() -> Unit) {
    Column(Modifier.fillMaxSize().background(Fx.Bg).statusBarsPadding().navigationBarsPadding().imePadding()) {
        TopBar(title, onBack)
        Column(
            Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 20.dp).padding(bottom = 28.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp), content = content,
        )
    }
}

/** Selector de dos o tres vistas. */
@Composable
fun Segmented(options: List<String>, selected: Int, modifier: Modifier = Modifier, onSelect: (Int) -> Unit) {
    Row(modifier.fillMaxWidth().clip(RoundedCornerShape(999.dp)).background(Fx.Surface).padding(4.dp), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
        options.forEachIndexed { i, t ->
            val bg by animateColorAsState(if (i == selected) Fx.Ember else Color.Transparent, label = "seg")
            Box(
                Modifier.weight(1f).heightIn(min = 44.dp).clip(RoundedCornerShape(999.dp)).background(bg).pressable({ onSelect(i) }).padding(horizontal = 6.dp),
                contentAlignment = Alignment.Center,
            ) { Text(t, style = MaterialTheme.typography.labelMedium, color = if (i == selected) Fx.Bg else Fx.Sub, maxLines = 1) }
        }
    }
}

/** Etiqueta que se marca o desmarca. */
@Composable
fun Chip(text: String, on: Boolean, color: Color = Fx.Ember, onClick: () -> Unit) {
    Box(
        Modifier.heightIn(min = 44.dp).pressable(onClick).clip(RoundedCornerShape(999.dp)).background(if (on) color.copy(alpha = 0.16f) else Fx.Surface2)
            .border(1.5.dp, if (on) color else Fx.Line, RoundedCornerShape(999.dp)).padding(horizontal = 14.dp),
        contentAlignment = Alignment.Center,
    ) { Text(text, style = MaterialTheme.typography.labelMedium, color = Fx.Text) }
}

@Composable
fun Chips(options: List<String>, selected: Collection<String>, color: Color = Fx.Ember, onToggle: (String) -> Unit) {
    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        options.forEach { o -> Chip(o, o in selected, color) { onToggle(o) } }
    }
}

@Composable
fun SwitchRow(text: String, on: Boolean, sub: String? = null, onChange: (Boolean) -> Unit) {
    Row(Modifier.fillMaxWidth().heightIn(min = 48.dp), verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f)) {
            Text(text, style = MaterialTheme.typography.bodyLarge)
            if (sub != null) Text(sub, style = MaterialTheme.typography.bodySmall, color = Fx.Sub)
        }
        Switch(on, onChange, colors = SwitchDefaults.colors(checkedTrackColor = Fx.Ember))
    }
}

/** Cómo comiste: sano, más o menos o chatarra, con detalles opcionales. */
@Composable
fun FoodPicker(level: Int, what: Set<String>, why: Set<String>, onLevel: (Int) -> Unit, onWhat: (String) -> Unit, onWhy: (String) -> Unit) {
    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            listOf(Triple(1, "Sano", Fx.Lime), Triple(2, "Más o menos", Fx.Gold), Triple(3, "Chatarra", JunkPink)).forEach { (l, t, c) ->
                Box(
                    Modifier.weight(1f).heightIn(min = 62.dp).pressable({ onLevel(l) }).clip(RoundedCornerShape(18.dp))
                        .background(if (level == l) c.copy(alpha = 0.16f) else Fx.Surface2).border(1.5.dp, if (level == l) c else Fx.Line, RoundedCornerShape(18.dp)),
                    contentAlignment = Alignment.Center,
                ) { Text(t, style = MaterialTheme.typography.titleSmall, color = c, maxLines = 1) }
            }
        }
        if (level >= 2) {
            Text("¿Qué fue? (opcional)", style = MaterialTheme.typography.labelMedium, color = Fx.Sub)
            Chips(com.forja.app.domain.FoodRules.what, what, JunkPink, onWhat)
            Text("¿Qué pasó? (opcional)", style = MaterialTheme.typography.labelMedium, color = Fx.Sub)
            Chips(com.forja.app.domain.FoodRules.why, why, Fx.Gold, onWhy)
        }
    }
}
