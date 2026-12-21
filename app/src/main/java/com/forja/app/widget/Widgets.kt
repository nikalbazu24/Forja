package com.forja.app.widget

import android.content.Context
import android.graphics.Bitmap
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.glance.GlanceId
import androidx.glance.GlanceModifier
import androidx.glance.Image
import androidx.glance.ImageProvider
import androidx.glance.LocalContext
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
import com.forja.app.MainActivity
import com.forja.app.data.DayEntry
import com.forja.app.data.FlameLevel
import com.forja.app.data.ForjaRepository
import com.forja.app.data.WidgetStyle
import com.forja.app.data.WidgetThemes
import com.forja.app.domain.MoodRules
import com.forja.app.domain.StreakState
import com.forja.app.domain.WellbeingRules
import kotlinx.coroutines.flow.first

// ─────────────────────────── Datos y estilo comunes ───────────────────────────

private data class WData(
    val streak: StreakState,
    val style: WidgetStyle,
    val day: DayEntry?,
    val info: ForjaRepository.TodayInfo,
    val name: String,
    val coach: String,
    val waterGoal: Int,
)

private suspend fun load(context: Context): WData {
    val repo = (context.applicationContext as ForjaApp).repo
    val day = repo.dayFlow().first()
    val profile = repo.profile.first()
    val streak = repo.currentStreaks()
    val personality = repo.settings.personality.first()
    val mood = day?.mood ?: 0
    val health = com.forja.app.domain.SafetyEngine.assessProfile(profile)
    val risk = com.forja.app.domain.SafetyEngine.assessCheckin(day)
    val coach = if (risk.level != com.forja.app.domain.SafetyLevel.NONE) "Pausa: revisa tu chequeo en Forja."
    else if (health.level != com.forja.app.domain.SafetyLevel.NONE) "Revisa tu perfil en Forja."
    else if (mood > 0) MoodRules.message(mood, personality, profile.name, day)
    else repo.coach.dailyTip(personality, profile, streak.train, repo.today().dayOfYear)
    return WData(streak, repo.settings.widgetStyle.first(), day, repo.todayInfo(), profile.name, coach, WellbeingRules.waterGoal(profile))
}

private class Pal(ctx: Context, s: WidgetStyle) {
    val theme = WidgetThemes[s.theme.coerceIn(0, WidgetThemes.lastIndex)]
    val accent = Color(theme.accent)
    val light = s.background == 1
    val bg = when (s.background) { 1 -> Color(0xFFF4F1EC); 2 -> Color(0x99121317); else -> Color(0xFF121317) }
    val bgImage: Bitmap? = if (s.background == 3) WidgetArt.gradientBg(ctx, accent.toArgb()) else null
    val fg = if (light) Color(0xFF0E0F12) else Color(0xFFF4F1EC)
    val sub = if (light) Color(0xFF5A5650) else Color(0xFFA7A39C)
    val line = if (light) Color(0xFFD9D4CC) else Color(0xFF2A2D33)
    val inner = if (light) Color(0xFFE8E3DA) else Color(0x14FFFFFF)
    val lime = Color(0xFF9BE15D)
}

private fun GlanceModifier.card(p: Pal, radius: Int = 26): GlanceModifier {
    val m = if (p.bgImage != null) this.background(ImageProvider(p.bgImage), ContentScale.FillBounds) else this.background(p.bg)
    return m.cornerRadius(radius.dp)
}

private val openApp get() = actionStartActivity<MainActivity>()

@Composable
private fun Num(text: String, sizeDp: Float, color: Color, modifier: GlanceModifier = GlanceModifier) {
    val ctx = LocalContext.current
    val (bmp, wh) = WidgetArt.text(ctx, text, sizeDp, color.toArgb())
    Image(ImageProvider(bmp), contentDescription = text, modifier = modifier.size(wh.first.dp, wh.second.dp))
}

@Composable
private fun Label(text: String, color: Color, size: Int = 11, bold: Boolean = false, maxLines: Int = 1) {
    Text(text, maxLines = maxLines, style = TextStyle(color = ColorProvider(color), fontSize = size.sp, fontWeight = if (bold) FontWeight.Bold else FontWeight.Normal))
}

@Composable
private fun FlameImg(streak: Int, sizeDp: Float) {
    val ctx = LocalContext.current
    Image(ImageProvider(WidgetArt.flame(ctx, sizeDp, FlameLevel.of(streak))), contentDescription = null,
        modifier = GlanceModifier.size(sizeDp.dp, (sizeDp * 28f / 24f).dp))
}

@Composable
private fun Pill(text: String, done: Boolean, color: Color, p: Pal, action: androidx.glance.action.Action, modifier: GlanceModifier) {
    Box(
        modifier.height(40.dp).background(if (done) color else color.copy(alpha = 0.18f)).cornerRadius(20.dp).clickable(action),
        contentAlignment = Alignment.Center,
    ) { Label(text, if (done) Color(0xFF0E0F12) else if (p.light) Color(0xFF0E0F12) else color, 13, bold = true) }
}

@Composable
private fun WeekRow(d: WData, p: Pal, height: Int = 30, labels: Boolean = true) {
    Row(GlanceModifier.fillMaxWidth()) {
        d.streak.week.forEachIndexed { i, dot ->
            if (i > 0) Spacer(GlanceModifier.width(4.dp))
            Column(GlanceModifier.defaultWeight(), horizontalAlignment = Alignment.CenterHorizontally) {
                val bg = when {
                    dot.trained || dot.shield -> p.accent
                    dot.rest -> p.inner
                    else -> p.line
                }
                Box(GlanceModifier.fillMaxWidth().height(height.dp).background(bg).cornerRadius(9.dp), contentAlignment = Alignment.Center) {
                    if (height >= 24) Label(if (dot.trained) "✓" else if (dot.rest) "·" else "", if (dot.trained) Color(0xFF0E0F12) else p.sub, 11, bold = true)
                }
                if (labels) Label(dot.label, if (dot.isToday) p.fg else p.sub, 10, bold = dot.isToday)
            }
        }
    }
}

// ─────────────────────────── Widgets ───────────────────────────

/** Llama · 2×2 */
class StreakWidget : GlanceAppWidget() {
    override suspend fun provideGlance(context: Context, id: GlanceId) {
        val d = load(context)
        provideContent {
            val p = Pal(LocalContext.current, d.style)
            Column(
                GlanceModifier.fillMaxSize().card(p).padding(10.dp).clickable(openApp),
                horizontalAlignment = Alignment.CenterHorizontally, verticalAlignment = Alignment.CenterVertically,
            ) {
                FlameImg(d.streak.train, 44f)
                Num("${d.streak.train}", 38f, p.fg)
                Label(FlameLevel.of(d.streak.train).label, p.sub, 11, bold = true)
            }
        }
    }
}

/** Hoy · 4×2: rutina del día y botones rápidos */
class DualWidget : GlanceAppWidget() {
    override suspend fun provideGlance(context: Context, id: GlanceId) {
        val d = load(context)
        provideContent {
            val p = Pal(LocalContext.current, d.style)
            val trained = d.day?.trained == true; val ate = d.day?.ateWell == true
            Column(GlanceModifier.fillMaxSize().card(p).padding(14.dp)) {
                Row(GlanceModifier.fillMaxWidth().clickable(openApp), verticalAlignment = Alignment.Top) {
                    Column(GlanceModifier.defaultWeight()) {
                        Label(if (d.info.kind == "sport") "HOY JUEGAS" else "HOY TOCA", p.accent, 11, bold = true)
                        Label(d.info.title, p.fg, 16, bold = true)
                        Label(d.info.detail, p.sub, 12)
                    }
                    Num("${d.streak.train}", 28f, p.accent)
                }
                Spacer(GlanceModifier.defaultWeight())
                if (trained && ate) {
                    Box(GlanceModifier.fillMaxWidth().height(40.dp).background(p.accent.copy(alpha = 0.22f)).cornerRadius(14.dp), contentAlignment = Alignment.Center) {
                        Label("Día perfecto. ¡Eso es forjar!", p.fg, 14, bold = true)
                    }
                } else {
                    Row(GlanceModifier.fillMaxWidth()) {
                        Pill(if (trained) "✓ Entrené" else "Entrené", trained, p.accent, p, actionRunCallback<ToggleTrainAction>(), GlanceModifier.defaultWeight())
                        Spacer(GlanceModifier.width(8.dp))
                        Pill(if (ate) "✓ Comí sano" else "Comí sano", ate, p.lime, p, actionRunCallback<ToggleFoodAction>(), GlanceModifier.defaultWeight())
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
            val trained = d.day?.trained == true; val ate = d.day?.ateWell == true
            Column(GlanceModifier.fillMaxSize().card(p)) {
                HalfRow("${d.streak.train}", "entreno", trained, p.accent, p, actionRunCallback<ToggleTrainAction>(), GlanceModifier.defaultWeight())
                Box(GlanceModifier.fillMaxWidth().height(1.dp).background(p.line)) {}
                HalfRow("${d.streak.food}", "sin chatarra", ate, p.lime, p, actionRunCallback<ToggleFoodAction>(), GlanceModifier.defaultWeight())
            }
        }
    }
}

@Composable
private fun HalfRow(num: String, label: String, done: Boolean, color: Color, p: Pal, action: androidx.glance.action.Action, modifier: GlanceModifier) {
    Row(
        modifier.fillMaxWidth().background(if (done) color.copy(alpha = 0.18f) else Color.Transparent).padding(horizontal = 14.dp).clickable(action),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(GlanceModifier.size(32.dp).background(if (done) color else p.line).cornerRadius(16.dp), contentAlignment = Alignment.Center) {
            if (done) Label("✓", Color(0xFF0E0F12), 15, bold = true)
        }
        Spacer(GlanceModifier.width(10.dp))
        Column {
            Num(num, 26f, p.fg)
            Label(label, p.sub, 11)
        }
    }
}

/** Semana · 4×1 */
class WeekWidget : GlanceAppWidget() {
    override suspend fun provideGlance(context: Context, id: GlanceId) {
        val d = load(context)
        provideContent {
            val p = Pal(LocalContext.current, d.style)
            Row(GlanceModifier.fillMaxSize().card(p, 22).padding(horizontal = 14.dp, vertical = 8.dp).clickable(openApp), verticalAlignment = Alignment.CenterVertically) {
                Num("${d.streak.train}", 28f, p.accent)
                Spacer(GlanceModifier.width(10.dp))
                Box(GlanceModifier.defaultWeight()) { WeekRow(d, p, 26) }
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
            val glasses = d.day?.waterGlasses ?: 0
            Row(GlanceModifier.fillMaxSize().card(p, 22).padding(horizontal = 12.dp), verticalAlignment = Alignment.CenterVertically) {
                Image(ImageProvider(WidgetArt.drop(ctx, 26f, glasses / d.waterGoal.toFloat())), null, GlanceModifier.size(26.dp, 30.dp))
                Spacer(GlanceModifier.width(8.dp))
                Column(GlanceModifier.defaultWeight().clickable(openApp)) {
                    Num("$glasses/${d.waterGoal}", 20f, p.fg)
                    Label("vasos", p.sub, 11)
                }
                Box(GlanceModifier.size(38.dp).background(Color(0xFF5DA9FF)).cornerRadius(19.dp).clickable(actionRunCallback<AddWaterAction>()), contentAlignment = Alignment.Center) {
                    Label("+", Color(0xFF0E0F12), 20, bold = true)
                }
            }
        }
    }
}

/** Mini · 1×1: logo con tu racha */
class MiniWidget : GlanceAppWidget() {
    override suspend fun provideGlance(context: Context, id: GlanceId) {
        val d = load(context)
        provideContent {
            val ctx = LocalContext.current
            val p = Pal(ctx, d.style)
            val done = listOf(d.day?.trained == true, d.day?.ateWell == true, (d.day?.waterGlasses ?: 0) >= d.waterGoal).count { it }
            Box(GlanceModifier.fillMaxSize().card(p, 22).clickable(openApp), contentAlignment = Alignment.Center) {
                Image(ImageProvider(WidgetArt.ring(ctx, 58f, done / 3f, p.accent.toArgb(), p.line.toArgb())), null, GlanceModifier.size(58.dp))
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Num("${d.streak.train}", 20f, p.fg)
                    Label("$done/3", p.sub, 9, bold = true)
                }
            }
        }
    }
}

/** Ánimo · 4×1: eliges sin abrir la app */
class MoodWidget : GlanceAppWidget() {
    override suspend fun provideGlance(context: Context, id: GlanceId) {
        val d = load(context)
        provideContent {
            val ctx = LocalContext.current
            val p = Pal(ctx, d.style)
            val colors = listOf(0xFF5DA9FF, 0xFFB78CFF, 0xFFFFB23F, 0xFF9BE15D, 0xFFFF6A2B)
            val mood = d.day?.mood ?: 0
            Row(GlanceModifier.fillMaxSize().card(p, 22).padding(horizontal = 10.dp), verticalAlignment = Alignment.CenterVertically) {
                (1..5).forEach { m ->
                    val c = Color(colors[m - 1])
                    Box(GlanceModifier.defaultWeight().fillMaxHeight().clickable(actionRunCallback<SetMoodAction>(actionParametersOf(MoodKey to m))), contentAlignment = Alignment.Center) {
                        Box(GlanceModifier.size(50.dp).background(if (m == mood) c.copy(alpha = 0.25f) else p.inner).cornerRadius(25.dp), contentAlignment = Alignment.Center) {
                            Image(ImageProvider(WidgetArt.face(ctx, 32f, m, (if (m == mood) c else p.sub).toArgb())), MoodRules.labels[m - 1], GlanceModifier.size(32.dp))
                        }
                    }
                }
            }
        }
    }
}

/** Coach · 4×2: frase del día según tu ánimo */
class CoachWidget : GlanceAppWidget() {
    override suspend fun provideGlance(context: Context, id: GlanceId) {
        val d = load(context)
        provideContent {
            val ctx = LocalContext.current
            val p = Pal(ctx, d.style)
            val mood = d.day?.mood ?: 0
            Row(GlanceModifier.fillMaxSize().card(p).padding(16.dp).clickable(openApp), verticalAlignment = Alignment.CenterVertically) {
                Image(ImageProvider(WidgetArt.logo(ctx, 56f, p.theme.gradient)), null, GlanceModifier.size(56.dp))
                Spacer(GlanceModifier.width(14.dp))
                Column(GlanceModifier.defaultWeight()) {
                    Label("TU COACH" + if (mood > 0) " · ${MoodRules.labels[mood - 1].uppercase()}" else "", p.accent, 11, bold = true)
                    Label(d.coach, p.fg, 15, bold = true, maxLines = 4)
                }
            }
        }
    }
}

/** Panel completo · 4×4 */
class PanelWidget : GlanceAppWidget() {
    override suspend fun provideGlance(context: Context, id: GlanceId) {
        val d = load(context)
        provideContent {
            val ctx = LocalContext.current
            val p = Pal(ctx, d.style)
            val trained = d.day?.trained == true; val ate = d.day?.ateWell == true
            Column(GlanceModifier.fillMaxSize().card(p, 30).padding(16.dp)) {
                Row(GlanceModifier.fillMaxWidth().clickable(openApp), verticalAlignment = Alignment.CenterVertically) {
                    Column(GlanceModifier.defaultWeight()) {
                        Label(if (d.name.isNotBlank()) "Hola, ${d.name}" else "Hola", p.fg, 18, bold = true)
                        Label(if (trained && ate) "Día perfecto" else "Lo más importante de hoy", p.sub, 12)
                    }
                    Image(ImageProvider(WidgetArt.logo(ctx, 38f, p.theme.gradient)), null, GlanceModifier.size(38.dp))
                }
                Spacer(GlanceModifier.height(10.dp))
                Row(GlanceModifier.fillMaxWidth().defaultWeight()) {
                    BigTile("${d.streak.train}", "días entrenando", if (trained) "✓ ENTRENÉ" else "MARCAR: ENTRENÉ", trained, p.accent, p,
                        actionRunCallback<ToggleTrainAction>(), GlanceModifier.defaultWeight())
                    Spacer(GlanceModifier.width(8.dp))
                    BigTile("${d.streak.food}", "días sin chatarra", if (ate) "✓ COMÍ SANO" else "MARCAR: COMÍ SANO", ate, p.lime, p,
                        actionRunCallback<ToggleFoodAction>(), GlanceModifier.defaultWeight())
                }
                Spacer(GlanceModifier.height(10.dp))
                Row(GlanceModifier.fillMaxWidth().background(p.inner).cornerRadius(16.dp).padding(10.dp).clickable(openApp), verticalAlignment = Alignment.CenterVertically) {
                    Column(GlanceModifier.defaultWeight()) {
                        Label(if (d.info.kind == "sport") "HOY JUEGAS" else "HOY TOCA", p.accent, 10, bold = true)
                        Label(d.info.title, p.fg, 13, bold = true)
                    }
                    Label("Agua ${d.day?.waterGlasses ?: 0}/${d.waterGoal}", p.sub, 12)
                }
                Spacer(GlanceModifier.height(10.dp))
                WeekRow(d, p, 10, labels = false)
            }
        }
    }
}

@Composable
private fun BigTile(num: String, caption: String, cta: String, done: Boolean, color: Color, p: Pal, action: androidx.glance.action.Action, modifier: GlanceModifier) {
    Column(
        modifier.fillMaxHeight().background(if (done) color.copy(alpha = 0.2f) else p.inner).cornerRadius(20.dp).padding(12.dp).clickable(action),
    ) {
        Label(cta, color, 10, bold = true)
        Spacer(GlanceModifier.defaultWeight())
        Num(num, 34f, p.fg)
        Label(caption, p.sub, 11)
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
        (context.applicationContext as ForjaApp).repo.addWater(1)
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
    WidgetEntry("Llama", "2×2", StreakWidgetReceiver::class.java),
    WidgetEntry("Doble racha", "2×2", DoubleWidgetReceiver::class.java),
    WidgetEntry("Hoy", "4×2", DualWidgetReceiver::class.java),
    WidgetEntry("Semana", "4×1", WeekWidgetReceiver::class.java),
    WidgetEntry("Agua", "2×1", WaterWidgetReceiver::class.java),
    WidgetEntry("Mini", "1×1", MiniWidgetReceiver::class.java),
    WidgetEntry("Ánimo", "4×1", MoodWidgetReceiver::class.java),
    WidgetEntry("Coach", "4×2", CoachWidgetReceiver::class.java),
    WidgetEntry("Panel completo", "4×4", PanelWidgetReceiver::class.java),
)

object WidgetUpdater {
    suspend fun updateAll(context: Context) {
        listOf(StreakWidget(), DualWidget(), DoubleWidget(), WeekWidget(), WaterWidget(), MiniWidget(), MoodWidget(), CoachWidget(), PanelWidget())
            .forEach { w -> runCatching { w.updateAll(context) } }
    }
}
