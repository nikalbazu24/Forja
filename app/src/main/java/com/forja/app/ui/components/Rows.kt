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
    Column(Modifier.fillMaxWidth().clip(Rx.Card).background(Fx.Surface2).padding(16.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            LogoMark(26.dp); Spacer(Modifier.width(10.dp))
            Text(title, style = MaterialTheme.typography.titleMedium, modifier = Modifier.weight(1f))
        }
        Text(text, style = MaterialTheme.typography.bodyMedium, color = Fx.Soft)
        if (action != null) Text(action, style = MaterialTheme.typography.labelLarge, color = Fx.Ember, modifier = Modifier.pressable(onAction).heightIn(min = 44.dp).wrapContentHeight())
    }
}

/** Acceso directo a un apartado. */
@Composable
fun ShortcutTile(title: String, icon: ImageVector, color: Color, modifier: Modifier, onClick: () -> Unit) {
    Column(modifier.pressable(onClick).sheet(Fx.Surface, Rx.Control, 2.dp).heightIn(min = 88.dp).padding(8.dp), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center) {
        Icon(icon, null, tint = color, modifier = Modifier.size(28.dp)); Spacer(Modifier.height(7.dp))
        Text(title, style = MaterialTheme.typography.labelMedium, textAlign = TextAlign.Center, maxLines = 1)
    }
}

/** Avance de una meta, en pasos que se pueden contar. */
@Composable
fun StepBar(done: Int, total: Int, modifier: Modifier = Modifier, color: Color = Fx.Lime) {
    Row(modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(if (total > 12) 0.dp else 4.dp)) {
        if (total > 12) Box(Modifier.weight(1f).height(8.dp).clip(CircleShape).background(Fx.Surface2)) { Box(Modifier.fillMaxWidth(done / total.toFloat()).height(8.dp).clip(CircleShape).background(color)) }
        else repeat(total) { i -> Box(Modifier.weight(1f).height(8.dp).clip(CircleShape).background(if (i < done) color else Fx.Surface2)) }
    }
}
