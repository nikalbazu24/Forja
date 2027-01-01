package com.forja.app.ui.screens

import com.forja.app.ui.components.pressable
import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.BugReport
import androidx.compose.material.icons.rounded.Inbox
import androidx.compose.material.icons.rounded.Notifications
import androidx.compose.material.icons.rounded.Palette
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Shield
import androidx.compose.material.icons.rounded.Widgets
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.navigation.NavController
import com.forja.app.LocalRepo
import com.forja.app.ui.components.Group
import com.forja.app.ui.components.Hair
import com.forja.app.ui.components.ScreenScaffold
import com.forja.app.ui.components.Segmented
import com.forja.app.ui.theme.Fx
import com.forja.app.ui.theme.ThemeMode
import kotlinx.coroutines.launch

/** Ajustes: cómo se ve y se comporta la app, y ayuda. */
@Composable
fun SettingsScreen(nav: NavController, onBack: () -> Unit) {
    val repo = LocalRepo.current
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val reminders by repo.settings.reminders.collectAsState(initial = true)
    val theme by repo.settings.theme.collectAsState(initial = "SYSTEM")
    val intro by repo.settings.intro.collectAsState(initial = true)
    var problem by remember { mutableStateOf(false) }
    var news by remember { mutableStateOf(false) }
    if (news) NewsSheet(remember { com.forja.app.data.News.read(context).take(8) }) { news = false }
    val reports = rememberReportCount()
    ScreenScaffold("Ajustes", onBack) {
        Text("Colores de la app", style = MaterialTheme.typography.titleLarge)
        Group { Entry(Icons.Rounded.Palette, "Paleta e ícono", Fx.look.name, Fx.Ember) { nav.navigate("colors") } }
        Segmented(ThemeMode.entries.map { it.label }, ThemeMode.entries.indexOfFirst { it.name == theme }.coerceAtLeast(0)) { i -> scope.launch { repo.settings.setTheme(ThemeMode.entries[i].name) } }
        Group {
            Entry(Icons.Rounded.Notifications, "Avisos", if (reminders) "Tono, horas y qué recordar" else "Están apagados", Fx.Gold) { nav.navigate("alerts") }; Hair()
            Entry(Icons.Rounded.Widgets, "Widgets", "Tu racha en la pantalla de inicio", Fx.Blue) { nav.navigate("widgets") }
        }
        Text("Animación de entrada", style = MaterialTheme.typography.titleLarge)
        Group {
            Row(Modifier.heightIn(min = 68.dp), verticalAlignment = Alignment.CenterVertically) {
                Badge(Icons.Rounded.AutoAwesome, Fx.Ember); Spacer(Modifier.width(14.dp))
                Text("Mostrarla al abrir Forja", style = MaterialTheme.typography.titleSmall, modifier = Modifier.weight(1f))
                Switch(intro, { on -> scope.launch { repo.settings.setIntro(on) } }, Modifier.padding(start = 8.dp), colors = SwitchDefaults.colors(checkedThumbColor = Fx.OnAction, checkedTrackColor = Fx.Action))
            }
            Hair()
            Entry(Icons.Rounded.PlayArrow, "Verla ahora", "Dura 3 segundos y se salta con un toque", Fx.Ember) { IntroState.replay = true }
        }
        Text("Cambiar ejercicios", style = MaterialTheme.typography.titleLarge)
        val swipe by repo.settings.swipeSwap.collectAsState(initial = false)
        Group { com.forja.app.ui.components.SwitchRow("Deslizar para cambiar", swipe, "Apagado, ves las opciones todas juntas") { v -> scope.launch { repo.settings.setSwipeSwap(v) } } }
        val bubble by repo.settings.duoBubble.collectAsState(initial = false)
        Group { com.forja.app.ui.components.SwitchRow("Entrenar juntos: burbuja", bubble, "Apagado, ves dos carriles bajo el ejercicio") { v -> scope.launch { repo.settings.setDuoBubble(v) } } }
        Text("Versión y ayuda", style = MaterialTheme.typography.titleLarge)
        Group {
            com.forja.app.Store.VersionEntry(); Hair()
            Entry(Icons.Rounded.AutoAwesome, "Novedades", "Qué cambió en las últimas versiones", Fx.Ember) { news = true }; Hair()
            Entry(Icons.Rounded.BugReport, "Reportar un problema", "Se envía con la versión y el modelo de tu teléfono", Fx.Gold) { problem = true }
            if (reports != null) { Hair(); Entry(Icons.Rounded.Inbox, "Reportes recibidos", if (reports == 0) "Nada por revisar" else "$reports por revisar", Fx.Danger) { nav.navigate("reports") } }
        }
        Text("Tus datos", style = MaterialTheme.typography.titleLarge)
        Group { Entry(Icons.Rounded.Shield, "Privacidad y mis datos", "Política, bloqueados y borrar mi cuenta", Fx.Blue) { nav.navigate("privacy") } }
        Text("Dibujos de ejercicios: Exercise data by RepDB (repdb.co)", style = MaterialTheme.typography.bodySmall, color = Fx.Sub,
            modifier = Modifier.pressable({ runCatching { context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse("https://repdb.co"))) } }).padding(vertical = 10.dp))
        if (problem) ReportSheet("problema", "Reportar un problema", "Escribe qué estabas haciendo y qué pasó.", askContact = true) { problem = false }
    }
}
