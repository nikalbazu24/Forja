package com.forja.app.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.ChevronRight
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.forja.app.ui.theme.Fx
import com.forja.app.ui.theme.Rx

/** Varias filas en una sola hoja, separadas por líneas. Evita tarjetas dentro de tarjetas. */
@Composable
fun Group(content: @Composable ColumnScope.() -> Unit) = ForjaCard(padding = PaddingValues(horizontal = 16.dp, vertical = 4.dp), content = content)

@Composable
fun Hair() = HorizontalDivider(color = Fx.Line, thickness = 1.dp)

@Composable
fun LineRow(icon: ImageVector, title: String, sub: String? = null, color: Color = Fx.Blue, value: String? = null, onClick: (() -> Unit)? = null, trailing: (@Composable () -> Unit)? = null) {
    Row((if (onClick != null) Modifier.pressable(onClick) else Modifier).fillMaxWidth().heightIn(min = 60.dp).padding(vertical = 10.dp), verticalAlignment = Alignment.CenterVertically) {
        Icon(icon, null, tint = color, modifier = Modifier.size(26.dp))
        Spacer(Modifier.width(14.dp))
        Column(Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.titleSmall)
            if (sub != null) Text(sub, style = MaterialTheme.typography.bodySmall, color = Fx.Sub)
        }
        if (value != null) Text(value, style = MaterialTheme.typography.titleSmall, color = Fx.Soft, textAlign = TextAlign.End, modifier = Modifier.padding(start = 8.dp))
        if (trailing != null) trailing() else if (onClick != null) Icon(Icons.Rounded.ChevronRight, null, tint = Fx.Sub)
    }
}

/** La voz del coach dentro de las pantallas: siempre habla de algo que está en tus datos. */
@Composable
fun CoachNote(title: String, text: String, action: String? = null, onAction: () -> Unit = {}) {
    Column(Modifier.fillMaxWidth().clip(Rx.Card).background(androidx.compose.ui.graphics.Brush.linearGradient(Fx.Coach)).padding(18.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Pudo(com.forja.app.domain.PudoMood.READY, Modifier.size(56.dp)); Spacer(Modifier.width(8.dp))
            Text(title, style = MaterialTheme.typography.titleMedium, modifier = Modifier.weight(1f))
        }
        Text(text, style = MaterialTheme.typography.bodyMedium, color = Fx.Soft)
        if (action != null) Text(action, style = MaterialTheme.typography.labelMedium, color = Fx.OnInk, modifier = Modifier.padding(top = 4.dp).pressable(onAction).clip(Rx.Round).background(Fx.Ink).padding(horizontal = 18.dp, vertical = 14.dp))
    }
}

/** Acceso directo a un apartado. */
@Composable
fun ShortcutTile(title: String, icon: ImageVector, modifier: Modifier, onClick: () -> Unit) {
    Column(modifier.pressable(onClick), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Box(Modifier.size(58.dp).clip(CircleShape).background(Fx.Surface2), contentAlignment = Alignment.Center) { Icon(icon, null, tint = Fx.Text, modifier = Modifier.size(25.dp)) }
        Text(title, style = MaterialTheme.typography.labelMedium.copy(fontSize = androidx.compose.ui.unit.TextUnit(13.5f, androidx.compose.ui.unit.TextUnitType.Sp)), textAlign = TextAlign.Center, maxLines = 1, softWrap = false)
    }
}

/** Avance de una meta, en pasos que se pueden contar. */
@Composable
fun StepBar(done: Int, total: Int, modifier: Modifier = Modifier, color: Color = Fx.Ring) {
    Row(modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(if (total > 12) 0.dp else 4.dp)) {
        if (total > 12) Box(Modifier.weight(1f).height(8.dp).clip(CircleShape).background(Fx.Surface2)) { Box(Modifier.fillMaxWidth(done / total.toFloat()).height(8.dp).clip(CircleShape).background(color)) }
        else repeat(total) { i -> Box(Modifier.weight(1f).height(8.dp).clip(CircleShape).background(if (i < done) color else Fx.Surface2)) }
    }
}
