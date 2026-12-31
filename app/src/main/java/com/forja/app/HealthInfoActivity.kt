package com.forja.app

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import com.forja.app.ui.components.ScreenScaffold
import com.forja.app.ui.theme.ForjaTheme
import com.forja.app.ui.theme.ThemeMode

/** Lo que Android muestra cuando preguntas por qué Forja lee tus datos de salud. */
class HealthInfoActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            ForjaTheme(ThemeMode.SYSTEM) {
                ScreenScaffold("Tus datos de salud", { finish() }) {
                    listOf(
                        "Para qué los usa" to "Tu sueño, tus pasos, tu pulso, tus entrenos y tu peso ordenan tu día y ajustan tu rutina, tu agua y tu referencia de comida.",
                        "Dónde quedan" to "En tu teléfono. Si activas el respaldo con Google, una copia va también en tu respaldo. Tus amigos no los ven y no se venden ni se usan para publicidad.",
                        "Qué no hace" to "Forja solo lee: no escribe ni borra nada en Health Connect. Tampoco hace diagnósticos ni reemplaza a un profesional de salud.",
                        "Cómo quitarlos" to "En Forja, entra a Tu cuerpo, toca Ajustes de la conexión y luego Desconectar. Ahí eliges si también borras lo importado.",
                    ).forEach { (t, x) -> Text(t, style = MaterialTheme.typography.titleLarge); Text(x, style = MaterialTheme.typography.bodyLarge) }
                    com.forja.app.ui.components.SecondaryButton("Leer la política de privacidad", androidx.compose.ui.Modifier) { com.forja.app.ui.screens.Pages.open(this@HealthInfoActivity, com.forja.app.ui.screens.Pages.PRIVACY) }
                }
            }
        }
    }
}
