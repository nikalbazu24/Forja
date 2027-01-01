package com.forja.app

import android.app.Activity
import android.app.ActivityManager
import android.content.ComponentName
import android.content.Context
import android.content.pm.PackageManager
import android.os.PowerManager
import com.forja.app.data.ForjaJson
import com.forja.app.domain.ColorPick
import com.forja.app.domain.Looks
import com.forja.app.ui.theme.Fx
import com.forja.app.widget.WidgetUpdater
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.serialization.encodeToString

/**
 * La paleta elegida, desde que la app parte. Se guarda en Ajustes (y va en el respaldo); además queda una copia
 * que se lee al instante, para que ni la entrada, ni un widget, ni un aviso alcancen a verse con otro color.
 */
object AppColors {
    private fun quick(c: Context) = c.getSharedPreferences("forja_colores", Context.MODE_PRIVATE)
    /** Lo que se está mostrando. */
    var pick = ColorPick()
        private set

    fun boot(app: ForjaApp, scope: CoroutineScope) {
        quick(app).getString("pick", null)?.let { s -> runCatching { ForjaJson.decodeFromString<ColorPick>(s) }.getOrNull() }?.let { pick = it; Fx.use(Looks.of(it)) }
        AppIcon.heal(app)
        scope.launch {
            app.repo.settings.colors.distinctUntilChanged().collect { p ->
                runCatching {
                    withContext(Dispatchers.Main) { show(p) }
                    val now = ForjaJson.encodeToString(p)
                    if ((quick(app).getString("pick", null) ?: ForjaJson.encodeToString(ColorPick())) != now) { quick(app).edit().putString("pick", now).apply(); WidgetUpdater.updateAll(app) }
                }
            }
        }
    }

    /** Cambia los colores en pantalla, sin guardar todavía. */
    fun show(p: ColorPick) { pick = p; Fx.use(Looks.of(p)) }
}

/**
 * El ícono del teléfono. Android solo deja cambiarlo entre íconos que ya vienen en la app: hay una entrada por paleta y queda encendida una sola.
 * La de siempre se llama MainActivity para que quien ya tenía Forja en su pantalla de inicio no la pierda al actualizar. No borrar ni renombrar ninguna.
 */
object AppIcon {
    /** Solo se cambia al salir desde una pantalla tranquila: Android cierra la app de la vista de recientes al hacerlo. */
    var calm = false

    private fun part(c: Context, id: String) = ComponentName(c.packageName, if (id == Looks.DEFAULT) "com.forja.app.MainActivity" else "com.forja.app.icono.$id")

    fun on(c: Context, id: String): Boolean = when (c.packageManager.getComponentEnabledSetting(part(c, id))) {
        PackageManager.COMPONENT_ENABLED_STATE_ENABLED -> true
        PackageManager.COMPONENT_ENABLED_STATE_DEFAULT -> id == Looks.DEFAULT
        else -> false
    }

    fun set(c: Context, id: String) {
        if (Looks.all.none { it.id == id }) return
        fun put(x: String, state: Int) = c.packageManager.setComponentEnabledSetting(part(c, x), state, PackageManager.DONT_KILL_APP)
        // Primero se enciende la nueva: así nunca queda el teléfono sin ninguna.
        if (!on(c, id)) put(id, PackageManager.COMPONENT_ENABLED_STATE_ENABLED)
        Looks.all.forEach { if (it.id != id && on(c, it.id)) put(it.id, PackageManager.COMPONENT_ENABLED_STATE_DISABLED) }
    }

    /** Si por lo que sea no quedara ninguna encendida, vuelve la de siempre. */
    fun heal(c: Context) { runCatching { if (Looks.all.none { on(c, it.id) }) set(c, Looks.DEFAULT) } }

    /** Al salir de Forja. No corre si lo que se abrió encima es la cámara, la galería o el menú de compartir, ni si solo se apagó la pantalla. */
    fun leaving(a: Activity) {
        if (!calm || a.isChangingConfigurations) return
        runCatching {
            val want = Looks.icon(AppColors.pick)
            if (on(a, want) && Looks.all.none { it.id != want && on(a, it.id) }) return
            if (!a.getSystemService(PowerManager::class.java).isInteractive) return
            val top = a.getSystemService(ActivityManager::class.java).appTasks.firstOrNull()?.taskInfo?.topActivity
            if (top != null && top.className != a.javaClass.name) return
            set(a, want)
        }
    }
}
