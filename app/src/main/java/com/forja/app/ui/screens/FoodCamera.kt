@file:OptIn(androidx.compose.material3.ExperimentalMaterial3Api::class)

package com.forja.app.ui.screens

import android.Manifest
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.net.Uri
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.camera.core.CameraSelector
import androidx.camera.core.ImageCapture
import androidx.camera.core.ImageCaptureException
import androidx.camera.core.ImageProxy
import androidx.camera.view.CameraController
import androidx.camera.view.LifecycleCameraController
import androidx.camera.view.PreviewView
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.scaleIn
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.PhotoLibrary
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.layout
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.forja.app.LocalRepo
import com.forja.app.data.FoodAi
import com.forja.app.data.FoodException
import com.forja.app.data.FoodShot
import com.forja.app.data.FoodSpot
import com.forja.app.domain.FoodPrefs
import com.forja.app.domain.MealRules
import com.forja.app.domain.Steady
import com.forja.app.ui.components.*
import com.forja.app.ui.theme.Fx
import com.forja.app.ui.theme.Rx
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import java.util.concurrent.Executors
import kotlin.coroutines.resume

/** Lo que la cámara le deja a Comida cuando vuelve. */
object FoodFlow {
    var draft by mutableStateOf<Draft?>(null)
    var write by mutableStateOf(-1)
}

/** La cámara del teléfono. En las pruebas se reemplaza por una imagen fija. */
interface Lens {
    @Composable fun View(modifier: Modifier, onFrame: (IntArray, Long) -> Unit)
    suspend fun shoot(): Bitmap?
}
object Lenses { var make: (Context) -> Lens = { PhoneLens(it) }; var needsPermission = true }

private class PhoneLens(context: Context) : Lens {
    private val app = context.applicationContext
    private val control = LifecycleCameraController(context).apply {
        setEnabledUseCases(CameraController.IMAGE_CAPTURE or CameraController.IMAGE_ANALYSIS)
        cameraSelector = CameraSelector.DEFAULT_BACK_CAMERA; imageCaptureMode = ImageCapture.CAPTURE_MODE_MINIMIZE_LATENCY; imageCaptureFlashMode = ImageCapture.FLASH_MODE_OFF
    }
    @Composable override fun View(modifier: Modifier, onFrame: (IntArray, Long) -> Unit) {
        val owner = LocalLifecycleOwner.current
        DisposableEffect(owner) {
            val worker = Executors.newSingleThreadExecutor()
            control.setImageAnalysisAnalyzer(worker) { p -> p.use { onFrame(tiny(it), it.imageInfo.timestamp / 1_000_000) } }
            runCatching { control.bindToLifecycle(owner) }
            onDispose { control.clearImageAnalysisAnalyzer(); control.unbind(); worker.shutdown() }
        }
        AndroidView({ c -> PreviewView(c).apply { implementationMode = PreviewView.ImplementationMode.COMPATIBLE; scaleType = PreviewView.ScaleType.FILL_CENTER; controller = control } }, modifier)
    }
    /** 24 por 18 puntos de brillo: basta para saber si la imagen se mueve. */
    private fun tiny(p: ImageProxy): IntArray {
        val y = p.planes[0]; val b = y.buffer; val w = 24; val h = 18
        return IntArray(w * h) { i -> val cx = (i % w * 2 + 1) * p.width / (w * 2); val cy = (i / w * 2 + 1) * p.height / (h * 2); val at = cy * y.rowStride + cx * y.pixelStride; if (at < b.limit()) b.get(at).toInt() and 0xFF else 0 }
    }
    override suspend fun shoot(): Bitmap? = kotlinx.coroutines.suspendCancellableCoroutine { c ->
        runCatching {
            control.takePicture(ContextCompat.getMainExecutor(app), object : ImageCapture.OnImageCapturedCallback() {
                override fun onCaptureSuccess(image: ImageProxy) { val b = runCatching { image.use { FoodAi.upright(it.toBitmap(), it.imageInfo.rotationDegrees) } }.getOrNull(); if (c.isActive) c.resume(b) }
                override fun onError(e: ImageCaptureException) { if (c.isActive) c.resume(null) }
            })
        }.onFailure { if (c.isActive) c.resume(null) }
    }
}

private enum class CamPhase { AIM, READING, DONE, FAILED }

/** Cámara de Comida: la foto sale sola al quedar quieta y cada alimento aparece encima apenas se reconoce. */
@Composable
fun FoodCameraScreen(day: Long, slot: Int, onClose: () -> Unit) {
    val repo = LocalRepo.current
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val profile by repo.profile.collectAsState(initial = null)
    val prefs by repo.settings.foodPrefs.collectAsState(initial = null)
    val p = profile ?: return; val f: FoodPrefs = prefs ?: return
    val ai = FoodAi.enabled && p.currentAge() >= 18
    val auto = f.autoShot && ai
    var granted by remember { mutableStateOf(!Lenses.needsPermission || ContextCompat.checkSelfPermission(context, Manifest.permission.CAMERA) == PackageManager.PERMISSION_GRANTED) }
    var asked by remember { mutableStateOf(false) }
    val lens = remember { Lenses.make(context) }
    val steady = remember { Steady() }
    var hold by remember { mutableFloatStateOf(0f) }
    var phase by remember { mutableStateOf(CamPhase.AIM) }
    var still by remember { mutableStateOf<Bitmap?>(null) }
    var shot by remember { mutableStateOf<FoodShot?>(null) }
    var spots by remember { mutableStateOf<List<FoodSpot>>(emptyList()) }
    var name by remember { mutableStateOf("") }
    var error by remember { mutableStateOf("") }
    var cut by remember { mutableStateOf(false) }
    var level by remember { mutableIntStateOf(0) }
    var job by remember { mutableStateOf<Job?>(null) }
    val permission = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { ok -> granted = ok; asked = true }
    LaunchedEffect(Unit) { if (!granted) permission.launch(Manifest.permission.CAMERA) }
    // La pantalla no se apaga mientras apuntas.
    val view = LocalView.current
    DisposableEffect(Unit) { view.keepScreenOn = true; onDispose { view.keepScreenOn = false } }

    val items = spots.map { it.item }
    val mark = if (level > 0) level else MealRules.autoLevel(items)
    fun draft() = Draft(slot = slot, name = name, photo = shot?.thumb.orEmpty(), level = mark, items = items, auto = level == 0, read = ai && items.isNotEmpty())
    fun fail(m: String) { error = m; phase = CamPhase.FAILED }
    fun read(b: Bitmap?) {
        if (b == null) return fail("No se pudo sacar la foto. Prueba de nuevo.")
        still = b; spots = emptyList(); name = ""; level = 0; cut = false; phase = CamPhase.READING
        job = scope.launch {
            try {
                val s = FoodAi.shot(b); shot = s
                if (!ai) { FoodFlow.draft = draft(); onClose(); return@launch }
                val end = FoodAi.live(repo.settings.foodWho(), s) { spots = spots + it }
                name = end.name.ifBlank { spots.take(2).joinToString(" con ") { it.item.name } }; cut = end.cut; phase = CamPhase.DONE
            } catch (e: CancellationException) { throw e } catch (e: FoodException) { fail(e.message.orEmpty()) } catch (_: Exception) { fail("No se pudo leer la comida. Prueba de nuevo o anótala a mano.") }
        }
    }
    fun snap() { if (phase != CamPhase.AIM || job?.isActive == true) return; hold = 1f; job = scope.launch { val b = lens.shoot(); job = null; read(b) } }
    fun again() { job?.cancel(); job = null; still = null; shot = null; spots = emptyList(); hold = 0f; steady.reset(); phase = CamPhase.AIM }
    val gallery = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri -> if (uri != null) { job?.cancel(); job = scope.launch { val b = FoodAi.open(context, uri); job = null; if (b == null) fail("No pude abrir esa foto. Prueba con otra.") else read(b) } } }
    LaunchedEffect(hold >= 1f, auto) { if (hold >= 1f && auto) snap() }
    DisposableEffect(Unit) { onDispose { job?.cancel() } }

    BoxWithConstraints(Modifier.fillMaxSize().background(Color.Black)) {
        val w = constraints.maxWidth.toFloat(); val h = constraints.maxHeight.toFloat()
        val photo = still
        if (photo != null) Image(remember(photo) { photo.asImageBitmap() }, "Tu foto", Modifier.fillMaxSize(), contentScale = ContentScale.Crop)
        else if (granted) {
            val live = rememberUpdatedState(auto && phase == CamPhase.AIM && job?.isActive != true)
            lens.View(Modifier.fillMaxSize()) { frame, t -> if (live.value) { val s = steady.feed(frame, t); scope.launch { if (live.value) hold = s } } else steady.reset() }
        }
        Box(Modifier.fillMaxWidth().height(160.dp).background(Brush.verticalGradient(listOf(Color(0xAA000000), Color.Transparent))))
        Box(Modifier.align(Alignment.BottomCenter).fillMaxWidth().height(300.dp).background(Brush.verticalGradient(listOf(Color.Transparent, Color(0xDD000000)))))
        val frame = when (phase) { CamPhase.DONE -> Color(0xFF8FD0A6); CamPhase.READING -> Color(Fx.look.night.ring); else -> Color.White }
        if (granted || photo != null) Canvas(Modifier.fillMaxSize()) {
            val m = 34.dp.toPx(); val r = 24.dp.toPx(); val len = 30.dp.toPx(); val side = minOf(size.width - 2 * m, size.height * 0.5f); val x0 = (size.width - side) / 2; val y0 = size.height * 0.43f - side / 2; val x1 = x0 + side; val y1 = y0 + side
            fun corner(x: Float, y: Float, dx: Float, dy: Float) { val q = Path().apply { moveTo(x, y + dy * (r + len)); lineTo(x, y + dy * r); quadraticTo(x, y, x + dx * r, y); lineTo(x + dx * (r + len), y) }; drawPath(q, frame, style = Stroke(6.dp.toPx(), cap = StrokeCap.Round)) }
            corner(x0, y0, 1f, 1f); corner(x1, y0, -1f, 1f); corner(x0, y1, 1f, -1f); corner(x1, y1, -1f, -1f)
        }
        // Cada etiqueta va sobre su alimento; las que chocan se corren hacia abajo.
        if (photo != null && phase != CamPhase.FAILED) {
            val k = maxOf(w / photo.width, h / photo.height); val dx = (w - photo.width * k) / 2; val dy = (h - photo.height * k) / 2
            val lh = with(androidx.compose.ui.platform.LocalDensity.current) { 60.dp.toPx() }; val top = h * 0.13f; val low = h * if (phase == CamPhase.DONE) 0.60f else 0.72f
            val taken = mutableListOf<Offset>()
            spots.forEachIndexed { i, s ->
                val want = Offset((dx + (s.x ?: 0.5f) * photo.width * k).coerceIn(w * 0.24f, w * 0.76f), (dy + (s.y ?: (0.25f + 0.1f * (i % 6))) * photo.height * k).coerceIn(top, low))
                fun free(o: Offset) = taken.none { kotlin.math.abs(it.y - o.y) < lh && kotlin.math.abs(it.x - o.x) < w * 0.46f }
                val at = generateSequence(0) { it + 1 }.take(16).flatMap { n -> sequenceOf(want.copy(y = want.y + n * lh / 2), want.copy(y = want.y - n * lh / 2)) }.firstOrNull { it.y in top..low && free(it) }
                if (at != null) { taken += at; key(i) { Tag(s.item.name, s.item.amount, at) } }
            }
        }

        RoundCam(Icons.Rounded.Close, "Cerrar la cámara", Modifier.align(Alignment.TopStart).statusBarsPadding().padding(18.dp), 50.dp) { onClose() }
        if (ai && phase == CamPhase.AIM) Box(
            Modifier.align(Alignment.TopEnd).statusBarsPadding().padding(18.dp).pressable({ scope.launch { repo.settings.setFoodPrefs(f.copy(autoShot = !f.autoShot)) }; hold = 0f; steady.reset() }).semantics { selected = auto }
                .clip(Rx.Round).background(if (auto) Color.White else Color(0xAA000000)).heightIn(min = 50.dp).padding(horizontal = 18.dp), contentAlignment = Alignment.Center,
        ) { Text(if (auto) "Automática: sí" else "Automática: no", style = MaterialTheme.typography.labelMedium, color = if (auto) Color(0xFF18181B) else Color.White) }

        if (!granted && photo == null && asked) Column(Modifier.align(Alignment.Center).padding(32.dp), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(14.dp)) {
            Text("Forja necesita la cámara para esto", style = MaterialTheme.typography.titleLarge, color = Color.White, textAlign = TextAlign.Center)
            Text("También puedes elegir una foto de tu galería o escribir qué comiste.", style = MaterialTheme.typography.bodyLarge, color = Color.White, textAlign = TextAlign.Center)
            Box(Modifier.pressable({ runCatching { context.startActivity(Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.parse("package:${context.packageName}"))) } }).clip(Rx.Round).background(Color.White).padding(horizontal = 22.dp, vertical = 15.dp)) { Text("Abrir los permisos", style = MaterialTheme.typography.titleSmall, color = Color(0xFF18181B)) }
        }

        if (phase == CamPhase.AIM || phase == CamPhase.READING) Column(Modifier.align(Alignment.BottomCenter).navigationBarsPadding().padding(bottom = 28.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            val kcal = MealRules.total(items).kcal
            val (a, b) = when {
                phase == CamPhase.READING -> (if (spots.isEmpty()) "Leyendo tu plato…" else if (f.showKcal(p) && kcal > 0) "${MealRules.kcal(kcal)} kcal hasta ahora" else "Reconociendo…") to ""
                !granted -> "" to ""
                auto -> (if (hold > 0f) "Quédate así…" else "Apunta a tu plato") to "La foto sale sola cuando está quieta"
                else -> "Toca el botón para sacarla" to "Que se vea el plato completo"
            }
            Column(Modifier.semantics { liveRegion = LiveRegionMode.Polite }.padding(horizontal = 18.dp), horizontalAlignment = Alignment.CenterHorizontally) { Text(a, style = MaterialTheme.typography.titleLarge, color = Color.White); Text(b, style = MaterialTheme.typography.bodyMedium, color = Color.White) }
            Row(Modifier.fillMaxWidth().padding(horizontal = 30.dp).padding(top = 18.dp), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                RoundCam(Icons.Rounded.PhotoLibrary, "Elegir de mi galería", Modifier, 58.dp) { if (phase == CamPhase.AIM) gallery.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)) }
                val ring by animateFloatAsState(if (phase == CamPhase.READING) 1f else hold, label = "quieta")
                Box(Modifier.size(90.dp).pressable({ snap() }, granted && phase == CamPhase.AIM).semantics { contentDescription = "Sacar la foto" }, contentAlignment = Alignment.Center) {
                    Canvas(Modifier.fillMaxSize().padding(4.dp)) { val st = Stroke(6.dp.toPx(), cap = StrokeCap.Round); drawCircle(Color(0x66FFFFFF), style = st, radius = size.minDimension / 2 - 3.dp.toPx()); val i = 3.dp.toPx(); if (ring > 0f) drawArc(Color(0xFFFF7241), -90f, 360f * ring, false, Offset(i, i), Size(size.width - 2 * i, size.height - 2 * i), style = st) }
                    Box(Modifier.size(64.dp).clip(CircleShape).background(if (granted) Color.White else Color(0x66FFFFFF)))
                }
                RoundCam(Icons.Rounded.Edit, if (ai) "Escribir qué comí" else "Anotar a mano", Modifier, 58.dp) { job?.cancel(); if (ai) FoodFlow.write = slot else FoodFlow.draft = Draft(slot = slot); onClose() }
            }
        }

        if (phase == CamPhase.DONE || phase == CamPhase.FAILED) Column(
            Modifier.align(Alignment.BottomCenter).fillMaxWidth().clip(RoundedCornerShape(topStart = 36.dp, topEnd = 36.dp)).background(Fx.Surface).navigationBarsPadding().verticalScroll(rememberScrollState()).padding(horizontal = 18.dp).padding(top = 20.dp, bottom = 20.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            if (phase == CamPhase.FAILED) {
                Text(error, style = MaterialTheme.typography.titleMedium)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    SheetButton("Otra foto", false, Modifier.weight(1f)) { again() }
                    SheetButton("Anotar a mano", true, Modifier.weight(1f)) { FoodFlow.draft = draft(); onClose() }
                }
            } else {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text(name, style = MaterialTheme.typography.titleLarge, maxLines = 2)
                        Text((if (f.showKcal(p)) "Unas ${MealRules.kcal(MealRules.total(items).kcal)} kcal, " else "") + MealRules.slots[slot].let { if (f.showKcal(p)) it.lowercase() else it }, style = MaterialTheme.typography.bodyLarge, color = Fx.Sub)
                    }
                    SheetButton("Otra foto", false, Modifier.padding(start = 10.dp)) { again() }
                }
                LevelRow(mark) { level = it }
                Text(if (cut) "La lectura se cortó: revisa si falta algo" else if (level > 0) "La elegiste tú" else if (mark > 0) "Marcada sola, por lo que hay en el plato" else "Elige cómo la marcas", style = MaterialTheme.typography.bodyMedium, color = Fx.Sub)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    SheetButton("Corregir", false, Modifier.weight(1f)) { FoodFlow.draft = draft(); onClose() }
                    SheetButton("Guardar", mark > 0, Modifier.weight(1f)) { if (mark > 0) scope.launch { repo.saveMeal(draft().entry(day)); onClose() } }
                }
            }
        }
    }
}

@Composable
private fun RoundCam(icon: androidx.compose.ui.graphics.vector.ImageVector, label: String, modifier: Modifier, size: androidx.compose.ui.unit.Dp, onClick: () -> Unit) =
    Box(modifier.size(size).pressable(onClick).clip(CircleShape).background(Color(0xAA000000)), contentAlignment = Alignment.Center) { Icon(icon, label, tint = Color.White, modifier = Modifier.size(26.dp)) }

@Composable
private fun SheetButton(text: String, main: Boolean, modifier: Modifier, onClick: () -> Unit) = Box(modifier.pressable(onClick).clip(Rx.Round).background(if (main) Fx.Action else Fx.Surface2).heightIn(min = 54.dp).padding(horizontal = 18.dp), contentAlignment = Alignment.Center) { Text(text, style = MaterialTheme.typography.titleSmall, color = if (main) Fx.OnAction else Fx.Text, maxLines = 1) }

@Composable
private fun Tag(name: String, amount: String, at: Offset) {
    var on by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) { on = true }
    val s by animateFloatAsState(if (on) 1f else 0.6f, label = "etiqueta")
    Column(
        Modifier.layout { m, c -> val q = m.measure(c.copy(minWidth = 0, minHeight = 0)); layout(c.maxWidth, c.maxHeight) { q.placeWithLayer((at.x - q.width / 2f).toInt().coerceIn(12, (c.maxWidth - q.width - 12).coerceAtLeast(12)), (at.y - q.height / 2f).toInt()) { scaleX = s; scaleY = s } } }
            .semantics(mergeDescendants = true) { }.shadow(6.dp, RoundedCornerShape(20.dp)).background(Color.White, RoundedCornerShape(20.dp)).widthIn(max = 220.dp).padding(horizontal = 14.dp, vertical = 8.dp),
    ) { Text(name, style = MaterialTheme.typography.titleSmall, color = Color(0xFF18181B), maxLines = 1, overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis); Text(amount, style = MaterialTheme.typography.bodySmall, color = Color(0xFF5A5B64), maxLines = 1) }
}
