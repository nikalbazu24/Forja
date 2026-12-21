package com.forja.app.widget

import android.content.Context
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.glance.GlanceId
import androidx.glance.GlanceModifier
import androidx.glance.Image
import androidx.glance.ImageProvider
import androidx.glance.action.ActionParameters
import androidx.glance.action.clickable
import androidx.glance.appwidget.GlanceAppWidget
import androidx.glance.appwidget.GlanceAppWidgetReceiver
import androidx.glance.appwidget.action.ActionCallback
import androidx.glance.appwidget.action.actionRunCallback
import androidx.glance.appwidget.cornerRadius
import androidx.glance.appwidget.provideContent
import androidx.glance.appwidget.updateAll
import androidx.glance.action.actionStartActivity
import androidx.glance.background
import androidx.glance.layout.Alignment
import androidx.glance.layout.Box
import androidx.glance.layout.Column
import androidx.glance.layout.Row
import androidx.glance.layout.Spacer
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
import com.forja.app.R
import com.forja.app.data.WidgetStyle
import com.forja.app.domain.StreakState
import kotlinx.coroutines.flow.first

private data class WidgetData(val streak: StreakState, val style: WidgetStyle, val ateToday: Boolean, val trainedToday: Boolean)

private suspend fun load(context: Context): WidgetData {
    val repo = (context.applicationContext as ForjaApp).repo
    val day = repo.dayFlow().first()
    return WidgetData(repo.currentStreaks(), repo.settings.widgetStyle.first(), day?.ateWell == true, day?.trained == true)
}

private fun palette(s: WidgetStyle) = Triple(
    if (s.light) Color(0xFFF4F1EC) else Color(0xFF121317),
    if (s.light) Color(0xFF0E0F12) else Color(0xFFF4F1EC),
    if (s.light) Color(0xFF5A5650) else Color(0xFFA7A39C),
)

class StreakWidget : GlanceAppWidget() {
    override suspend fun provideGlance(context: Context, id: GlanceId) {
        val data = load(context)
        provideContent { SmallContent(data) }
    }
}

@Composable
private fun SmallContent(d: WidgetData) {
    val (bg, fg, sub) = palette(d.style)
    Column(
        modifier = GlanceModifier.fillMaxSize().background(bg).cornerRadius(24.dp).padding(12.dp)
            .clickable(actionStartActivity<MainActivity>()),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Image(ImageProvider(R.drawable.ic_flame), contentDescription = null, modifier = GlanceModifier.size(34.dp))
        Text(
            text = d.streak.train.toString(),
            style = TextStyle(color = ColorProvider(fg), fontSize = 34.sp, fontWeight = FontWeight.Bold),
        )
        Text(
            text = if (d.trainedToday) "días · hoy listo" else "días de racha",
            style = TextStyle(color = ColorProvider(sub), fontSize = 12.sp),
        )
    }
}

class DualWidget : GlanceAppWidget() {
    override suspend fun provideGlance(context: Context, id: GlanceId) {
        val data = load(context)
        provideContent { DualContent(data) }
    }
}

@Composable
private fun DualContent(d: WidgetData) {
    val (bg, fg, sub) = palette(d.style)
    val accent = Color(d.style.accent)
    val off = if (d.style.light) Color(0xFFD9D4CC) else Color(0xFF2A2D33)
    Column(
        modifier = GlanceModifier.fillMaxSize().background(bg).cornerRadius(24.dp).padding(14.dp)
            .clickable(actionStartActivity<MainActivity>()),
    ) {
        Row(modifier = GlanceModifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Image(ImageProvider(R.drawable.ic_flame), contentDescription = null, modifier = GlanceModifier.size(22.dp))
            Spacer(GlanceModifier.width(6.dp))
            Column(modifier = GlanceModifier.defaultWeight()) {
                Text("Entreno", style = TextStyle(color = ColorProvider(sub), fontSize = 11.sp))
                Text(d.streak.train.toString(), style = TextStyle(color = ColorProvider(fg), fontSize = 26.sp, fontWeight = FontWeight.Bold))
            }
            if (d.style.showFood) {
                Column(
                    modifier = GlanceModifier.clickable(actionRunCallback<ToggleFoodAction>()),
                    horizontalAlignment = Alignment.End,
                ) {
                    Text(if (d.ateToday) "Comida ✓" else "Comí bien ›", style = TextStyle(color = ColorProvider(if (d.ateToday) Color(0xFF9BE15D) else sub), fontSize = 11.sp))
                    Text(d.streak.food.toString(), style = TextStyle(color = ColorProvider(fg), fontSize = 26.sp, fontWeight = FontWeight.Bold))
                }
            }
        }
        Spacer(GlanceModifier.height(10.dp))
        Row(modifier = GlanceModifier.fillMaxWidth()) {
            d.streak.week.forEachIndexed { i, dot ->
                if (i > 0) Spacer(GlanceModifier.width(4.dp))
                Column(modifier = GlanceModifier.defaultWeight(), horizontalAlignment = Alignment.CenterHorizontally) {
                    Box(
                        modifier = GlanceModifier.fillMaxWidth().height(8.dp).cornerRadius(4.dp)
                            .background(if (dot.trained || dot.shield) accent else off),
                    ) {}
                    Text(dot.label, style = TextStyle(color = ColorProvider(if (dot.isToday) fg else sub), fontSize = 10.sp))
                }
            }
        }
    }
}

class ToggleFoodAction : ActionCallback {
    override suspend fun onAction(context: Context, glanceId: GlanceId, parameters: ActionParameters) {
        (context.applicationContext as ForjaApp).repo.toggleAteWellToday()
    }
}

class StreakWidgetReceiver : GlanceAppWidgetReceiver() {
    override val glanceAppWidget: GlanceAppWidget = StreakWidget()
}

class DualWidgetReceiver : GlanceAppWidgetReceiver() {
    override val glanceAppWidget: GlanceAppWidget = DualWidget()
}

object WidgetUpdater {
    suspend fun updateAll(context: Context) {
        runCatching {
            StreakWidget().updateAll(context)
            DualWidget().updateAll(context)
        }
    }
}
