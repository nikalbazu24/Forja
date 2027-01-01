package com.forja.app.widget

import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.glance.GlanceId
import androidx.glance.GlanceModifier
import androidx.glance.Image
import androidx.glance.ImageProvider
import androidx.glance.LocalContext
import androidx.glance.LocalSize
import androidx.glance.ColorFilter
import androidx.glance.action.Action
import androidx.glance.appwidget.SizeMode
import androidx.glance.appwidget.action.actionStartActivity as startIntent
import androidx.glance.color.ColorProvider as DayNight
import androidx.glance.text.TextAlign
import androidx.glance.action.ActionParameters
import androidx.glance.action.actionParametersOf
import androidx.glance.action.actionStartActivity
import androidx.glance.action.clickable
import androidx.glance.appwidget.GlanceAppWidget
import androidx.glance.appwidget.GlanceAppWidgetReceiver
import androidx.glance.appwidget.action.ActionCallback
import androidx.glance.appwidget.action.actionRunCallback
import androidx.glance.appwidget.cornerRadius
import androidx.glance.appwidget.provideContent
import androidx.glance.appwidget.updateAll
import androidx.glance.background
import androidx.glance.layout.Alignment
import androidx.glance.layout.Box
import androidx.glance.layout.Column
import androidx.glance.layout.ContentScale
import androidx.glance.layout.Row
import androidx.glance.layout.Spacer
import androidx.glance.layout.fillMaxHeight
import androidx.glance.layout.fillMaxSize
import androidx.glance.layout.fillMaxWidth
import androidx.glance.layout.height
import androidx.glance.layout.padding
import androidx.glance.layout.size
import androidx.glance.layout.width
import androidx.glance.text.FontWeight
import androidx.glance.text.Text
import androidx.glance.text.TextStyle
import androidx.glance.unit.ColorProvider
import com.forja.app.ForjaApp
import com.forja.app.ForjaActivity
import com.forja.app.data.DayEntry
import com.forja.app.data.ForjaRepository
import com.forja.app.data.WidgetStyle
import com.forja.app.data.WidgetThemes
import com.forja.app.domain.MoodRules
import com.forja.app.domain.StreakState
import com.forja.app.domain.Looks
import com.forja.app.domain.PudoMood
import com.forja.app.ui.theme.Fx
import com.forja.app.domain.PudoRules
import com.forja.app.ui.components.PudoArt
import kotlinx.coroutines.flow.first

// ─────────────────────────── Datos y estilo comunes ───────────────────────────

private data class WData(
    val streak: StreakState,
    val style: WidgetStyle,
    val day: DayEntry?,
    val info: ForjaRepository.TodayInfo,
    val name: String,
    val coach: String,
    val water: com.forja.app.domain.WaterPrefs,
    val waterGoal: Int,
    val pudo: PudoMood,
    val epoch: Long,
    val goal: Int,
) {
    val waterMl: Int get() = day?.waterMl ?: 0
    val trained: Boolean get() = day?.trained == true
    val ate: Boolean get() = day?.ateWell == true
    val line: String get() = PudoRules.line(pudo, epoch)
    val active: Int get() = streak.week.count { it.trained }
}

private suspend fun load(context: Context): WData {
    val repo = (context.applicationContext as ForjaApp).repo
    val day = repo.dayFlow().first()
    val profile = repo.profile.first()
    val streak = repo.currentStreaks()
    val personality = repo.settings.personality.first()
    val mood = day?.mood ?: 0
    val coach = if (mood > 0) MoodRules.message(mood, personality, profile.name)
    else repo.coach.dailyTip(personality, profile, streak.train, repo.today().dayOfYear)
    val water = repo.settings.water.first()
    return WData(streak, repo.settings.widgetStyle.first(), day, repo.todayInfo(), profile.name, coach, water, water.goal(profile, repo.waterExtra()),
        repo.pudoNow(), repo.today().toEpochDay(), profile.activeDays.size.coerceIn(1, 7))
}

/** Los mismos colores de la app. En "Automático" cada color lleva su versión de día y de noche, y el teléfono elige. */
private class Pal(ctx: Context, s: WidgetStyle) {
    private val which = s.background
    /** El tema 0 es "Como la app": usa la paleta elegida. */
    private val look = Fx.look
    private fun c(day: Int, night: Int) = c(day.toLong() and 0xFFFFFFFF, night.toLong() and 0xFFFFFFFF)
    private fun c(day: Long, night: Long): ColorProvider = when (which) { 4 -> DayNight(Color(day), Color(night)); 1 -> ColorProvider(Color(day)); else -> ColorProvider(Color(night)) }

    val theme = WidgetThemes[s.theme.coerceIn(0, WidgetThemes.lastIndex)]
    private val brasa = s.theme !in 1..WidgetThemes.lastIndex
    val bg = if (which == 2) ColorProvider(Color(0xB3131315)) else if (brasa) c(look.day.surface, look.night.surface) else c(0xFFFFFFFF, 0xFF212125)
    val bgImage: Bitmap? = if (which == 3) WidgetArt.gradientBg(ctx, if (brasa) look.night.ring else theme.accent.toInt()) else null
    val fg = if (brasa) c(look.day.text, look.night.text) else c(0xFF18181B, 0xFFF6F5F5)
    val sub = if (brasa) c(look.day.sub, look.night.sub) else c(0xFF62626B, 0xFFADADB6)
    val inner = if (brasa) c(look.day.surface2, look.night.surface2) else c(0xFFE9E9ED, 0xFF323238)
    val lime = if (brasa && look.day.food != null) c(look.day.food, look.night.food ?: look.day.food) else c(0xFF27694B, 0xFF8FD0A6)
    val onLime = c(0xFFFFFFFF, 0xFF18181B)
    val limeDeep = c(0xFFE0F0E7, 0xFF1C3D30)
    /** El color de acción: botones y días cumplidos. */
    val act = if (brasa) c(look.day.action, look.night.action) else ColorProvider(Color(theme.accent))
    /** Texto sobre un fondo del color del texto (el día de hoy, el botón de agua). */
    val bgText = c(0xFFFFFFFF, 0xFF18181B)
    val onAct = if (brasa) c(look.day.onAction, look.night.onAction) else ColorProvider(Color(0xFF18181B))
    val num = if (brasa) c(look.day.accent, look.night.accent) else c(0xFF18181B, theme.accent)
    val numDeep = if (brasa) c(look.day.accentDeep, look.night.accentDeep) else inner

    /** Fondo de Pudo y tu racha: cálido si está viva, frío si se apagó. */
    fun warm(mood: PudoMood): Bitmap = when {
        mood == PudoMood.MISS -> WidgetArt.blend(0xFFCDD3DE.toInt(), 0xFF9EA7B8.toInt())
        brasa -> Looks.party(look).let { WidgetArt.blend(it[0], it[1]) }
        else -> WidgetArt.blend(WidgetArt.lighten(theme.gradient[0].toInt(), 0.55f), WidgetArt.lighten(theme.gradient[1].toInt(), 0.2f))
    }
}

private val ink = ColorProvider(Color(0xFF18181B))

private fun GlanceModifier.card(p: Pal, radius: Int = 26): GlanceModifier {
    val m = if (p.bgImage != null) this.background(ImageProvider(p.bgImage), ContentScale.FillBounds) else this.background(p.bg)
    return m.cornerRadius(radius.dp)
}

private val openApp get() = actionStartActivity<ForjaActivity>()
private fun openAt(ctx: Context, route: String) = startIntent(
    Intent(ctx, ForjaActivity::class.java).setAction("forja.widget.$route").putExtra(com.forja.app.work.DeepLink.EXTRA, route).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP),
)

@Composable
private fun Num(text: String, sizeDp: Float, color: ColorProvider, modifier: GlanceModifier = GlanceModifier) {
    val ctx = LocalContext.current
    val (bmp, wh) = WidgetArt.text(ctx, text, sizeDp, android.graphics.Color.WHITE)
    Image(ImageProvider(bmp), contentDescription = text, modifier = modifier.size(wh.first.dp, wh.second.dp), colorFilter = ColorFilter.tint(color))
}

@Composable
private fun Label(text: String, color: ColorProvider, size: Int = 12, bold: Boolean = false, maxLines: Int = 1, center: Boolean = false) {
    Text(text, maxLines = maxLines, style = TextStyle(color = color, fontSize = size.sp, fontWeight = if (bold) FontWeight.Bold else FontWeight.Normal, textAlign = if (center) TextAlign.Center else TextAlign.Start))
}

@Composable
private fun PudoImg(m: PudoMood, size: Dp, modifier: GlanceModifier = GlanceModifier) =
    Image(
        (if (Fx.look.flame == null) null else PudoArt.picture(LocalContext.current, PudoArt.small(m), if (size < 70.dp) 160 else 320))?.let { ImageProvider(it) } ?: ImageProvider(PudoArt.small(m)),
        "Pudo ${m.label}", modifier.size(size), contentScale = ContentScale.Fit,
    )

@Composable
private fun Pill(text: String, bg: ColorProvider, fg: ColorProvider, action: Action, modifier: GlanceModifier, height: Dp = 42.dp) {
    Box(modifier.height(height).background(bg).cornerRadius(21.dp).clickable(action), contentAlignment = Alignment.Center) { Label(text, fg, 13, bold = true) }
}

/** Lo principal de hoy: partir la rutina o marcar que te moviste. */
@Composable
private fun MainPill(d: WData, p: Pal, modifier: GlanceModifier) {
    val ctx = LocalContext.current
    val toggle = actionRunCallback<ToggleTrainAction>()
    if (d.trained) Pill("✓ Entrené", p.act, p.onAct, toggle, modifier)
    else when (d.info.kind) {
        "gym" -> Pill("Empezar", p.act, p.onAct, openAt(ctx, "hoy"), modifier)
        "sport" -> Pill("Ya jugué", p.act, p.onAct, toggle, modifier)
        "class" -> Pill("Ya fui", p.act, p.onAct, toggle, modifier)
        else -> Pill("Me moví igual", p.act, p.onAct, toggle, modifier)
    }
}

@Composable
private fun WeekRow(d: WData, p: Pal, dot: Dp = 28.dp) {
    Row(GlanceModifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        d.streak.week.forEachIndexed { i, x ->
            Box(GlanceModifier.defaultWeight(), contentAlignment = Alignment.Center) {
                val done = x.trained || x.shield
                Box(GlanceModifier.size(dot).background(if (done) p.act else if (x.isToday) p.fg else p.inner).cornerRadius(dot / 2), contentAlignment = Alignment.Center) {
                    Label("LMXJVSD"[i % 7].toString(), if (done) p.onAct else if (x.isToday) p.bgText else p.fg, 12, bold = true)
                }
            }
        }
    }
}

private fun title(d: WData) = if (d.trained) "Día cumplido" else d.info.title.substringBefore(" · ")
private fun detail(d: WData) = listOf(d.info.title.substringAfter(" · ", ""), d.info.detail).filter { it.isNotBlank() }.joinToString(". ")

// ─────────────────────────── Widgets ───────────────────────────

/** Racha · 2×2: Pudo con tus días seguidos */
class StreakWidget : GlanceAppWidget() {
    override val sizeMode = SizeMode.Exact
    override suspend fun provideGlance(context: Context, id: GlanceId) {
        val d = load(context)
        provideContent {
            val p = Pal(LocalContext.current, d.style); val s = LocalSize.current; val side = minOf(s.width.value, s.height.value)
            Box(GlanceModifier.fillMaxSize().background(ImageProvider(p.warm(d.pudo)), ContentScale.FillBounds).cornerRadius(26.dp).clickable(openApp), contentAlignment = Alignment.BottomEnd) {
                PudoImg(d.pudo, (side * 0.64f).dp)
                Column(GlanceModifier.fillMaxSize().padding(start = 14.dp, top = 12.dp)) {
                    Num("${d.streak.train}", (side * 0.27f).coerceIn(30f, 56f), ink)
                    Label(if (d.streak.train == 1) "día de racha" else "días de racha", ink, 12, bold = true)
                }
            }
        }
    }
}

/** Hoy · 4×2: lo que toca, con Pudo y dos botones */
class DualWidget : GlanceAppWidget() {
    override val sizeMode = SizeMode.Exact
    override suspend fun provideGlance(context: Context, id: GlanceId) {
        val d = load(context)
        provideContent {
            val p = Pal(LocalContext.current, d.style); val h = LocalSize.current.height.value
            val pudo = (h * 0.76f).coerceIn(84f, 170f)
            Box(GlanceModifier.fillMaxSize().card(p), contentAlignment = Alignment.TopEnd) {
                PudoImg(d.pudo, pudo.dp)
                Column(GlanceModifier.fillMaxSize().padding(14.dp)) {
                    Column(GlanceModifier.fillMaxWidth().defaultWeight().padding(end = (pudo * 0.82f).dp).clickable(openApp)) {
                        Label(title(d), p.fg, 18, bold = true, maxLines = 2)
                        Label(if (d.trained) d.line else detail(d), p.sub, 12, maxLines = 2)
                    }
                    Row(GlanceModifier.fillMaxWidth()) {
                        MainPill(d, p, GlanceModifier.defaultWeight())
                        Spacer(GlanceModifier.width(8.dp))
                        Pill(if (d.ate) "✓ Comí sano" else "Comí sano", if (d.ate) p.lime else p.inner, if (d.ate) p.onLime else p.fg, actionRunCallback<ToggleFoodAction>(), GlanceModifier.defaultWeight())
                    }
                }
            }
        }
    }
}

/** Doble racha · 2×2: se marca tocando cada mitad */
class DoubleWidget : GlanceAppWidget() {
    override suspend fun provideGlance(context: Context, id: GlanceId) {
        val d = load(context)
        provideContent {
            val p = Pal(LocalContext.current, d.style)
            Column(GlanceModifier.fillMaxSize().card(p).padding(12.dp)) {
                Half("${d.streak.train}", "entreno", d.trained, p.act, p.onAct, p, actionRunCallback<ToggleTrainAction>(), GlanceModifier.defaultWeight())
                Spacer(GlanceModifier.height(8.dp))
                Half("${d.streak.food}", "comida sana", d.ate, p.lime, p.onLime, p, actionRunCallback<ToggleFoodAction>(), GlanceModifier.defaultWeight())
            }
        }
    }
}

@Composable
private fun Half(num: String, label: String, done: Boolean, on: ColorProvider, onText: ColorProvider, p: Pal, action: Action, modifier: GlanceModifier) {
    Row(
        modifier.fillMaxWidth().background(if (done) on else p.inner).cornerRadius(22.dp).padding(horizontal = 14.dp).clickable(action),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Num(num, 26f, if (done) onText else p.fg)
        Spacer(GlanceModifier.width(6.dp))
        Label(if (done) "✓ $label" else label, if (done) onText else p.fg, 12, bold = true, maxLines = 2)
    }
}

/** Semana · 4×1 */
class WeekWidget : GlanceAppWidget() {
    override val sizeMode = SizeMode.Exact
    override suspend fun provideGlance(context: Context, id: GlanceId) {
        val d = load(context)
        provideContent {
            val p = Pal(LocalContext.current, d.style); val s = LocalSize.current; val pudo = s.height.value.coerceIn(48f, 84f)
            Row(GlanceModifier.fillMaxSize().card(p, 24).padding(start = 4.dp, end = 10.dp).clickable(openApp), verticalAlignment = Alignment.CenterVertically) {
                PudoImg(d.pudo, pudo.dp)
                Spacer(GlanceModifier.width(4.dp))
                Box(GlanceModifier.defaultWeight()) { WeekRow(d, p, ((s.width.value - pudo - 18f) / 7f - 4f).coerceIn(20f, 34f).dp) }
            }
        }
    }
}

/** Agua · 2×1 */
class WaterWidget : GlanceAppWidget() {
    override suspend fun provideGlance(context: Context, id: GlanceId) {
        val d = load(context)
        provideContent {
            val ctx = LocalContext.current
            val p = Pal(ctx, d.style)
            Row(GlanceModifier.fillMaxSize().card(p, 24).padding(horizontal = 12.dp), verticalAlignment = Alignment.CenterVertically) {
                Image(ImageProvider(WidgetArt.drop(ctx, 26f, d.waterMl / d.waterGoal.toFloat())), null, GlanceModifier.size(26.dp, 30.dp))
                Spacer(GlanceModifier.width(8.dp))
                Column(GlanceModifier.defaultWeight().clickable(openApp)) {
                    Num(d.water.amount(d.waterMl), 18f, p.fg)
                    Label("de ${d.water.amount(d.waterGoal)}", p.sub, 11)
                }
                Box(GlanceModifier.size(40.dp).background(p.fg).cornerRadius(20.dp).clickable(actionRunCallback<AddWaterAction>()), contentAlignment = Alignment.Center) {
                    Label("+", p.bgText, 21, bold = true)
                }
            }
        }
    }
}

/** Mini · 1×1: Pudo y tu racha */
class MiniWidget : GlanceAppWidget() {
    override val sizeMode = SizeMode.Exact
    override suspend fun provideGlance(context: Context, id: GlanceId) {
        val d = load(context)
        provideContent {
            val p = Pal(LocalContext.current, d.style); val s = LocalSize.current
            Box(GlanceModifier.fillMaxSize().background(ImageProvider(p.warm(d.pudo)), ContentScale.FillBounds).cornerRadius(22.dp).clickable(openApp), contentAlignment = Alignment.Center) {
                PudoImg(d.pudo, minOf(s.width.value, s.height.value).coerceIn(44f, 110f).dp)
                Box(GlanceModifier.fillMaxSize().padding(5.dp), contentAlignment = Alignment.BottomEnd) {
                    Box(GlanceModifier.height(20.dp).background(ColorProvider(Color.White)).cornerRadius(10.dp).padding(horizontal = 6.dp), contentAlignment = Alignment.Center) { Label("${d.streak.train}", ink, 12, bold = true) }
                }
            }
        }
    }
}

/** Ánimo · 4×1: eliges sin abrir la app */
class MoodWidget : GlanceAppWidget() {
    override val sizeMode = SizeMode.Exact
    override suspend fun provideGlance(context: Context, id: GlanceId) {
        val d = load(context)
        provideContent {
            val p = Pal(LocalContext.current, d.style); val s = LocalSize.current
            val mood = d.day?.mood ?: 0; val face = minOf(s.width.value / 5f - 6f, s.height.value - 26f).coerceIn(34f, 72f)
            Row(GlanceModifier.fillMaxSize().card(p, 24).padding(horizontal = 6.dp, vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                (1..5).forEach { m ->
                    Column(
                        GlanceModifier.defaultWeight().fillMaxHeight().background(if (m == mood) p.numDeep else ColorProvider(Color.Transparent)).cornerRadius(18.dp).clickable(actionRunCallback<SetMoodAction>(actionParametersOf(MoodKey to m))),
                        horizontalAlignment = Alignment.CenterHorizontally, verticalAlignment = Alignment.CenterVertically,
                    ) {
                        PudoImg(PudoRules.faces[m - 1], face.dp)
                        Label(MoodRules.labels[m - 1], if (m == mood) p.num else p.sub, 10, bold = true)
                    }
                }
            }
        }
    }
}

/** Pudo · 4×2: su frase del día y el consejo del coach */
class CoachWidget : GlanceAppWidget() {
    override val sizeMode = SizeMode.Exact
    override suspend fun provideGlance(context: Context, id: GlanceId) {
        val d = load(context)
        provideContent {
            val p = Pal(LocalContext.current, d.style); val s = LocalSize.current
            Row(GlanceModifier.fillMaxSize().card(p).padding(end = 14.dp).clickable(openApp), verticalAlignment = Alignment.CenterVertically) {
                PudoImg(d.pudo, minOf(s.height.value, s.width.value * 0.44f).coerceIn(90f, 190f).dp)
                Column(GlanceModifier.defaultWeight()) {
                    Label(d.line, p.fg, 16, bold = true, maxLines = 3)
                    Spacer(GlanceModifier.height(4.dp))
                    Label(d.coach, p.sub, 12, maxLines = 4)
                }
            }
        }
    }
}

/** Panel completo · 4×4 */
class PanelWidget : GlanceAppWidget() {
    override val sizeMode = SizeMode.Exact
    override suspend fun provideGlance(context: Context, id: GlanceId) {
        val d = load(context)
        provideContent {
            val p = Pal(LocalContext.current, d.style); val h = LocalSize.current.height.value
            Column(GlanceModifier.fillMaxSize().card(p, 30).padding(14.dp)) {
                Row(GlanceModifier.fillMaxWidth().clickable(openApp), verticalAlignment = Alignment.CenterVertically) {
                    PudoImg(d.pudo, (h * 0.34f).coerceIn(84f, 140f).dp)
                    Spacer(GlanceModifier.width(6.dp))
                    Column(GlanceModifier.defaultWeight()) {
                        Label(if (d.trained) "Día cumplido" else if (d.name.isNotBlank()) "Hola, ${d.name}" else "Hola", p.fg, 19, bold = true)
                        Label(d.line, p.sub, 13, maxLines = 2)
                        if (!d.trained) Label("Hoy: ${title(d).replaceFirstChar { it.lowercase() }}", p.num, 13, bold = true, maxLines = 2)
                    }
                }
                Spacer(GlanceModifier.height(8.dp))
                Row(GlanceModifier.fillMaxWidth().defaultWeight()) {
                    Tile("${d.streak.train}", "de racha", p.numDeep, p.num, p, GlanceModifier.defaultWeight())
                    Spacer(GlanceModifier.width(8.dp))
                    Tile("${d.active}/${d.goal}", "días", p.inner, p.fg, p, GlanceModifier.defaultWeight())
                    Spacer(GlanceModifier.width(8.dp))
                    Tile("${d.streak.food}", if (d.ate) "✓ comida sana" else "comida sana", p.limeDeep, p.lime, p, GlanceModifier.defaultWeight().clickable(actionRunCallback<ToggleFoodAction>()))
                }
                Spacer(GlanceModifier.height(10.dp))
                WeekRow(d, p)
                Spacer(GlanceModifier.height(10.dp))
                Row(GlanceModifier.fillMaxWidth()) {
                    MainPill(d, p, GlanceModifier.defaultWeight())
                    Spacer(GlanceModifier.width(8.dp))
                    Pill("+ Agua, ${d.water.amount(d.waterMl)}", p.inner, p.fg, actionRunCallback<AddWaterAction>(), GlanceModifier.defaultWeight())
                }
            }
        }
    }
}

@Composable
private fun Tile(num: String, caption: String, bg: ColorProvider, fg: ColorProvider, p: Pal, modifier: GlanceModifier) {
    Column(modifier.fillMaxHeight().background(bg).cornerRadius(20.dp).padding(4.dp), horizontalAlignment = Alignment.CenterHorizontally, verticalAlignment = Alignment.CenterVertically) {
        Num(num, 28f, fg)
        Label(caption, p.fg, 11, center = true)
    }
}

// ─────────────────────────── Acciones (sin abrir la app) ───────────────────────────

val MoodKey = ActionParameters.Key<Int>("mood")

class ToggleTrainAction : ActionCallback {
    override suspend fun onAction(context: Context, glanceId: GlanceId, parameters: ActionParameters) {
        (context.applicationContext as ForjaApp).repo.toggleTrainedToday()
    }
}

class ToggleFoodAction : ActionCallback {
    override suspend fun onAction(context: Context, glanceId: GlanceId, parameters: ActionParameters) {
        (context.applicationContext as ForjaApp).repo.toggleAteWellToday()
    }
}

class AddWaterAction : ActionCallback {
    override suspend fun onAction(context: Context, glanceId: GlanceId, parameters: ActionParameters) {
        (context.applicationContext as ForjaApp).repo.let { it.addWater(it.settings.water.first().cups[0]) }
    }
}

class SetMoodAction : ActionCallback {
    override suspend fun onAction(context: Context, glanceId: GlanceId, parameters: ActionParameters) {
        val m = parameters[MoodKey] ?: return
        (context.applicationContext as ForjaApp).repo.setMood(m)
    }
}

// ─────────────────────────── Receptores ───────────────────────────

class StreakWidgetReceiver : GlanceAppWidgetReceiver() { override val glanceAppWidget: GlanceAppWidget = StreakWidget() }
class DualWidgetReceiver : GlanceAppWidgetReceiver() { override val glanceAppWidget: GlanceAppWidget = DualWidget() }
class DoubleWidgetReceiver : GlanceAppWidgetReceiver() { override val glanceAppWidget: GlanceAppWidget = DoubleWidget() }
class WeekWidgetReceiver : GlanceAppWidgetReceiver() { override val glanceAppWidget: GlanceAppWidget = WeekWidget() }
class WaterWidgetReceiver : GlanceAppWidgetReceiver() { override val glanceAppWidget: GlanceAppWidget = WaterWidget() }
class MiniWidgetReceiver : GlanceAppWidgetReceiver() { override val glanceAppWidget: GlanceAppWidget = MiniWidget() }
class MoodWidgetReceiver : GlanceAppWidgetReceiver() { override val glanceAppWidget: GlanceAppWidget = MoodWidget() }
class CoachWidgetReceiver : GlanceAppWidgetReceiver() { override val glanceAppWidget: GlanceAppWidget = CoachWidget() }
class PanelWidgetReceiver : GlanceAppWidgetReceiver() { override val glanceAppWidget: GlanceAppWidget = PanelWidget() }

/** Catálogo para la pantalla de Widgets de la app (agregar con un toque). */
data class WidgetEntry(val name: String, val size: String, val receiver: Class<*>)

val WidgetCatalog = listOf(
    WidgetEntry("Racha", "2×2", StreakWidgetReceiver::class.java),
    WidgetEntry("Doble racha", "2×2", DoubleWidgetReceiver::class.java),
    WidgetEntry("Hoy", "4×2", DualWidgetReceiver::class.java),
    WidgetEntry("Semana", "4×1", WeekWidgetReceiver::class.java),
    WidgetEntry("Agua", "2×1", WaterWidgetReceiver::class.java),
    WidgetEntry("Mini", "1×1", MiniWidgetReceiver::class.java),
    WidgetEntry("Ánimo", "4×1", MoodWidgetReceiver::class.java),
    WidgetEntry("Pudo", "4×2", CoachWidgetReceiver::class.java),
    WidgetEntry("Panel completo", "4×4", PanelWidgetReceiver::class.java),
)

object WidgetUpdater {
    suspend fun updateAll(context: Context) {
        listOf(StreakWidget(), DualWidget(), DoubleWidget(), WeekWidget(), WaterWidget(), MiniWidget(), MoodWidget(), CoachWidget(), PanelWidget())
            .forEach { w -> runCatching { w.updateAll(context) } }
    }
}
