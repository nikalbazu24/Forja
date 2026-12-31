@file:OptIn(androidx.compose.material3.ExperimentalMaterial3Api::class, androidx.compose.foundation.layout.ExperimentalLayoutApi::class)

package com.forja.app.ui.screens

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.unit.dp
import androidx.navigation.NavController
import com.forja.app.LocalRepo
import com.forja.app.data.*
import com.forja.app.domain.InjuryRules
import com.forja.app.domain.LocalCoach
import com.forja.app.domain.Stats
import com.forja.app.ui.components.*
import com.forja.app.ui.theme.Fx
import com.forja.app.ui.theme.Rx
import kotlinx.coroutines.launch

/** Grupos con nombres de todos los días, no de anatomía. */
private val zones: List<Pair<String, Set<Muscle>>> = listOf(
    "Piernas" to setOf(Muscle.QUADS, Muscle.HAMSTRINGS, Muscle.ADDUCTORS, Muscle.CALVES), "Glúteos" to setOf(Muscle.GLUTES),
    "Pecho" to setOf(Muscle.CHEST), "Espalda" to setOf(Muscle.BACK, Muscle.TRAPS, Muscle.LOWER_BACK), "Hombros" to setOf(Muscle.SHOULDERS),
    "Brazos" to setOf(Muscle.BICEPS, Muscle.TRICEPS, Muscle.FOREARMS), "Abdomen" to setOf(Muscle.ABS, Muscle.OBLIQUES), "Cardio" to setOf(Muscle.HEART),
)
val difficultyNames = listOf("Fácil", "Intermedio", "Exigente")
fun gearName(e: Equipment) = if (e == Equipment.NONE) "Sin equipo" else e.label

private data class Filters(val zone: Int = -1, val gear: String? = null, val level: Int = 0, val kind: ExKind? = null, val fav: Boolean = false, val mine: Boolean = false) {
    val extra get() = listOf(gear != null, level > 0, kind != null).count { it }
}

private fun search(q: String, f: Filters, favs: Set<String>, usable: Set<String>): List<Exercise> {
    val words = LocalCoach.plain(q).split(" ").filter { it.isNotBlank() }
    return ExerciseLibrary.everything.filter { ex ->
        (f.zone < 0 || ex.primary.any { it in zones[f.zone].second }) && (f.gear == null || ExerciseCatalog.gear(ex) == f.gear) && (f.level == 0 || ex.difficulty == f.level) &&
            (f.kind == null || ex.kind == f.kind) && (!f.fav || ex.id in favs) && (!f.mine || ex.id in usable) &&
            words.all { w -> w in LocalCoach.plain(ex.name) || (ex.primary + ex.secondary).any { m -> w in LocalCoach.plain(m.label) } }
    }
}

@Composable
private fun Library(favs: Set<String>, usable: Set<String>, exclude: Set<String>, onlyUsable: Boolean, onOpen: (Exercise) -> Unit) {
    var q by rememberSaveable { mutableStateOf("") }
    var f by remember { mutableStateOf(Filters(mine = onlyUsable)) }
    var more by remember { mutableStateOf(false) }
    var cat by rememberSaveable { mutableStateOf<String?>(null) }
    val all = remember(q, f, favs, usable) { search(q, f, favs, usable).filter { it.id !in exclude } }
    // Sin buscar ni filtrar se parte por las familias; dentro de una, solo sus variantes.
    val grid = cat == null && q.isBlank() && !f.fav && f.zone < 0 && f.gear == null && f.level == 0 && f.kind == null
    val list = remember(all, cat) { if (cat == null) all else all.filter { ExerciseCatalog.category(it.id) == cat } }
    val families = remember(all) { val by = all.groupBy { ExerciseCatalog.category(it.id) }; ExerciseCatalog.categories.mapNotNull { c -> by[c]?.let { c to it } } }
    androidx.activity.compose.BackHandler(cat != null) { cat = null }
    LazyColumn(Modifier.fillMaxWidth(), contentPadding = PaddingValues(start = 20.dp, end = 20.dp, top = 4.dp, bottom = 28.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        item {
            OutlinedTextField(q, { q = it }, modifier = Modifier.fillMaxWidth(), singleLine = true, shape = Rx.Control,
                leadingIcon = { Icon(Icons.Rounded.Search, null, tint = Fx.Sub) },
                trailingIcon = if (q.isNotEmpty()) ({ IconButton({ q = "" }) { Icon(Icons.Rounded.Close, "Borrar búsqueda", tint = Fx.Sub) } }) else null,
                placeholder = { Text("Nombre o músculo") },
                colors = OutlinedTextFieldDefaults.colors(focusedBorderColor = Fx.Ember, unfocusedBorderColor = Fx.Line, focusedContainerColor = Fx.Surface, unfocusedContainerColor = Fx.Surface))
        }
        cat?.let { c -> item {
            Column {
                Text("‹ Categorías", style = MaterialTheme.typography.labelLarge, color = Fx.Ember, modifier = Modifier.pressable({ cat = null }).padding(vertical = 10.dp))
                Text(c, style = MaterialTheme.typography.headlineSmall)
            }
        } }
        item {
            Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Chip("Favoritos", f.fav, Fx.Pink) { f = f.copy(fav = !f.fav) }
                zones.forEachIndexed { i, z -> Chip(z.first, f.zone == i) { f = f.copy(zone = if (f.zone == i) -1 else i) } }
            }
        }
        item {
            Column {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(if (list.size == 1) "1 ejercicio" else "${list.size} ejercicios", style = MaterialTheme.typography.bodyMedium, color = Fx.Sub, modifier = Modifier.weight(1f))
                    Text(if (more) "Menos filtros" else if (f.extra > 0) "Más filtros (${f.extra})" else "Más filtros", style = MaterialTheme.typography.labelLarge, color = Fx.Ember, modifier = Modifier.pressable({ more = !more }).padding(vertical = 10.dp))
                }
                AnimatedVisibility(more) {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        SwitchRow("Solo los que puedo hacer", f.mine, "Según tu equipamiento y tu salud") { f = f.copy(mine = it) }
                        Text("Equipamiento", style = MaterialTheme.typography.labelMedium, color = Fx.Sub)
                        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) { listOf("Máquina", "Smith", "Polea", "Barra", "Mancuernas", "Pesa rusa", "Banda", "Sin nada", "Otros").forEach { e -> Chip(e, f.gear == e) { f = f.copy(gear = if (f.gear == e) null else e) } } }
                        Text("Dificultad", style = MaterialTheme.typography.labelMedium, color = Fx.Sub)
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) { difficultyNames.forEachIndexed { i, n -> Chip(n, f.level == i + 1) { f = f.copy(level = if (f.level == i + 1) 0 else i + 1) } } }
                        Text("Tipo", style = MaterialTheme.typography.labelMedium, color = Fx.Sub)
                        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) { ExKind.entries.forEach { k -> Chip(k.label, f.kind == k) { f = f.copy(kind = if (f.kind == k) null else k) } } }
                    }
                }
            }
        }
        if (grid) items(families.chunked(2), key = { "f" + it.first().first }) { row ->
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                row.forEach { (c, l) ->
                    Box(Modifier.weight(1f)) {
                        ForjaCard(onClick = { cat = c }, padding = PaddingValues(8.dp)) {
                            val cover = l.firstOrNull { ExerciseCatalog.gear(it) in listOf("Barra", "Máquina") } ?: l.first()
                            ExerciseAnim(cover.id, c, Modifier.fillMaxWidth().height(110.dp).clip(Rx.Control), paused = true)
                            Text(c, style = MaterialTheme.typography.titleSmall, minLines = 2, maxLines = 2, modifier = Modifier.padding(top = 8.dp, start = 4.dp))
                            Text(if (l.size == 1) "1 variante" else "${l.size} variantes", style = MaterialTheme.typography.bodySmall, color = Fx.Sub, modifier = Modifier.padding(start = 4.dp))
                        }
                    }
                }
                if (row.size == 1) Spacer(Modifier.weight(1f))
            }
        }
        if (list.isEmpty()) item {
            if (f.fav && favs.isEmpty()) Empty(Icons.Rounded.FavoriteBorder, "Aún no tienes favoritos", "Abre un ejercicio y toca el corazón para guardarlo aquí.")
            else Empty(Icons.Rounded.SearchOff, "Nada con esos filtros", "Prueba con otra palabra o quita algún filtro.", "Quitar filtros") { q = ""; f = Filters() }
        }
        if (!grid) items(list, key = { it.id }) { ex -> ExerciseRow(ex, ex.id in favs) { onOpen(ex) } }
    }
}

@Composable
fun ExercisesScreen(nav: NavController, onBack: () -> Unit) {
    val repo = LocalRepo.current
    val favs by repo.settings.favorites.collectAsState(initial = emptySet())
    val profile by repo.profile.collectAsState(initial = Profile())
    val usable = remember(profile) { ExerciseLibrary.available(profile, ExerciseLibrary.everything).map { it.id }.toSet() }
    TopBar("Ejercicios", onBack)
    Library(favs, usable, emptySet(), false) { nav.navigate("exercise/${it.id}") }
}

/** Elegir un ejercicio para sumarlo a una sesión o a la rutina. */
@Composable
fun ExercisePicker(title: String, exclude: Set<String>, onDismiss: () -> Unit, onPick: (Exercise) -> Unit) {
    val repo = LocalRepo.current
    val favs by repo.settings.favorites.collectAsState(initial = emptySet())
    val profile by repo.profile.collectAsState(initial = Profile())
    val hurt by repo.activeInjuries.collectAsState(initial = emptyList())
    val usable = remember(profile, hurt) { ExerciseLibrary.available(profile, ExerciseLibrary.everything).filter { InjuryRules.conflicts(it, hurt) == null }.map { it.id }.toSet() }
    ModalBottomSheet(onDismissRequest = onDismiss, sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true), containerColor = Fx.Bg) {
        Column(Modifier.fillMaxHeight(0.92f)) {
            Text(title, style = MaterialTheme.typography.headlineSmall, modifier = Modifier.padding(horizontal = 20.dp).padding(bottom = 10.dp))
            Library(favs, usable, exclude, true, onPick)
        }
    }
}

@Composable
private fun ExerciseRow(ex: Exercise, fav: Boolean, onClick: () -> Unit) {
    ForjaCard(onClick = onClick, padding = PaddingValues(8.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            ExerciseAnim(ex.id, ex.name, Modifier.size(80.dp).clip(Rx.Control), paused = true)
            Spacer(Modifier.width(14.dp))
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(ex.name, style = MaterialTheme.typography.titleMedium)
                Text(ex.primary.joinToString(" y ") { it.label.lowercase() }.replaceFirstChar { it.uppercase() }, style = MaterialTheme.typography.bodyMedium, color = Fx.Soft)
                Text("${difficultyNames[ex.difficulty - 1]}, ${ExerciseCatalog.gear(ex).lowercase()}", style = MaterialTheme.typography.bodySmall, color = Fx.Sub)
            }
            if (fav) Icon(Icons.Rounded.Favorite, "Favorito", tint = Fx.Pink, modifier = Modifier.size(20.dp))
        }
    }
}

@Composable
fun ExerciseDetailScreen(id: String, onOther: (String) -> Unit = {}, onBack: () -> Unit) {
    val repo = LocalRepo.current
    val scope = rememberCoroutineScope()
    val uri = androidx.compose.ui.platform.LocalUriHandler.current
    val ex = ExerciseLibrary.get(id)
    val profile by repo.profile.collectAsState(initial = Profile())
    val favs by repo.settings.favorites.collectAsState(initial = emptySet())
    val hurt by repo.activeInjuries.collectAsState(initial = emptyList())
    val logs by repo.allSets.collectAsState(initial = emptyList())
    var alts by remember { mutableStateOf<List<Exercise>>(emptyList()) }
    LaunchedEffect(id) { alts = repo.alternatives(id, emptySet()).take(4) }
    Column(Modifier.fillMaxSize().background(Fx.Bg).statusBarsPadding().navigationBarsPadding()) {
        TopBar(ex?.name ?: "Ejercicio", onBack) {
            if (ex != null) IconButton({ scope.launch { repo.settings.toggleFavorite(ex.id) } }) { Icon(if (ex.id in favs) Icons.Rounded.Favorite else Icons.Rounded.FavoriteBorder, if (ex.id in favs) "Quitar de favoritos" else "Guardar en favoritos", tint = Fx.Pink) }
        }
        if (ex == null) { Empty(Icons.Rounded.SearchOff, "Ese ejercicio ya no está", "Vuelve a la lista para elegir otro."); return@Column }
        Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 20.dp).padding(bottom = 32.dp), verticalArrangement = Arrangement.spacedBy(16.dp)) {
            var paused by remember(ex.id) { mutableStateOf(false) }
            var slow by remember(ex.id) { mutableStateOf(false) }
            com.forja.app.ui.components.ExerciseAnim(ex.id, ex.name, Modifier.fillMaxWidth().aspectRatio(1f).clip(Rx.Card), paused, slow)
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                SecondaryButton(if (paused) "Seguir" else "Pausar", Modifier.weight(1f)) { paused = !paused }
                SecondaryButton(if (slow) "Velocidad normal" else "Más lento", Modifier.weight(1f)) { slow = !slow }
            }
            Text(ex.description, style = MaterialTheme.typography.bodyLarge, color = Fx.Soft)
            FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Tag(difficultyNames[ex.difficulty - 1], Fx.Ember); Tag(ExerciseCatalog.gear(ex), Fx.Blue); Tag(ex.kind.label, Fx.Gold)
                if (ex.impact) Tag("Con impacto", Fx.Danger)
            }
            val risky = ex.avoidIf.filter { it in profile.conditions }
            InjuryRules.conflicts(ex, hurt)?.let { InfoBox("Exige ${InjuryRules.label(it)}, que estás cuidando. Mejor elige otro por ahora.", color = Fx.Danger, title = "Espera un poco") }
            if (risky.isNotEmpty()) InfoBox("No te conviene por: ${risky.joinToString { it.label.lowercase() }}. Usa la versión más fácil u otro ejercicio.", color = Fx.Danger, title = "Atención")
            ForjaCard { Text("Qué trabaja", style = MaterialTheme.typography.titleMedium); BodyMap(ex.primary, ex.secondary, Modifier.fillMaxWidth().padding(horizontal = 24.dp).padding(top = 8.dp)) }
            Text("Paso a paso", style = MaterialTheme.typography.titleLarge)
            ForjaCard {
                ex.steps.forEachIndexed { i, s ->
                    Row(Modifier.padding(vertical = 7.dp)) {
                        Box(Modifier.size(30.dp).clip(CircleShape).background(Fx.EmberDeep), contentAlignment = Alignment.Center) { Text("${i + 1}", style = MaterialTheme.typography.labelLarge, color = Fx.Ember) }
                        Spacer(Modifier.width(12.dp)); Text(s, style = MaterialTheme.typography.bodyLarge, modifier = Modifier.weight(1f))
                    }
                }
                Hair()
                Text("Respiración: ${ex.breathing.replaceFirstChar { it.lowercase() }}", style = MaterialTheme.typography.bodyLarge, color = Fx.Soft, modifier = Modifier.padding(top = 12.dp))
            }
            InfoBox(ex.safety, color = Fx.Gold, title = "Cuidado")
            Text("Errores comunes", style = MaterialTheme.typography.titleLarge)
            Group { ex.mistakes.forEachIndexed { i, m -> if (i > 0) Hair(); Text(m, style = MaterialTheme.typography.bodyLarge, color = Fx.Soft, modifier = Modifier.padding(vertical = 12.dp)) } }
            if (ex.easier.isNotBlank()) {
                Text("Ajusta la dificultad", style = MaterialTheme.typography.titleLarge)
                Group {
                    Column(Modifier.padding(vertical = 12.dp)) { Text("Más fácil", style = MaterialTheme.typography.titleSmall, color = Fx.Lime); Text(ex.easier, style = MaterialTheme.typography.bodyLarge, color = Fx.Soft) }; Hair()
                    Column(Modifier.padding(vertical = 12.dp)) { Text("Más difícil", style = MaterialTheme.typography.titleSmall, color = Fx.Ember); Text(ex.harder, style = MaterialTheme.typography.bodyLarge, color = Fx.Soft) }
                }
            }
            val mine = remember(logs) { logs.filter { it.exerciseId == ex.id }.groupBy { it.epochDay }.toSortedMap(compareByDescending { it }).entries.take(5) }
            Text("Dibujos: Exercise data by RepDB (repdb.co)", style = MaterialTheme.typography.bodySmall, color = Fx.Sub, modifier = Modifier.pressable({ runCatching { uri.openUri("https://repdb.co") } }).padding(vertical = 8.dp))
            Text("Tu historial", style = MaterialTheme.typography.titleLarge)
            if (mine.isEmpty()) Text("Aún no lo registras. Cuando lo hagas en una sesión, tus marcas quedan aquí.", style = MaterialTheme.typography.bodyLarge, color = Fx.Sub)
            else Group { mine.forEachIndexed { i, (d, s) -> if (i > 0) Hair(); Row(Modifier.padding(vertical = 13.dp)) { Text(java.time.LocalDate.ofEpochDay(d).format(java.time.format.DateTimeFormatter.ofPattern("d 'de' MMMM", java.util.Locale("es", "CL"))), style = MaterialTheme.typography.bodyLarge, modifier = Modifier.weight(1f)); Text("${s.size} ${if (s.size == 1) "serie" else "series"}, ${Stats.mark(ex, s.maxWith(Stats.order))}", style = MaterialTheme.typography.titleSmall) } } }
            if (alts.isNotEmpty()) {
                Text("Parecidos que puedes hacer", style = MaterialTheme.typography.titleLarge)
                Group { alts.forEachIndexed { i, a -> if (i > 0) Hair(); LineRow(Icons.Rounded.SwapHoriz, a.name, ExerciseCatalog.gear(a), Fx.Blue, onClick = { onOther(a.id) }) } }
            }
        }
    }
}
