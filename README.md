# Forja

App Android de entrenamiento: rutinas a medida según tu objetivo, ejercicios explicados desde cero con silueta muscular, rachas de entrenamiento y de alimentación sana (con escudos, estilo Duolingo), chequeo diario de bienestar, registro de deportes y widgets personalizables.

## Descargar
Cada cambio en `main` se compila solo y se publica en **Releases** como APK.

## Arquitectura
- Kotlin + Jetpack Compose (Material 3, tema propio "Latido de brasa")
- Room (días, sesiones, rutinas, series del checklist, medidas, lesiones) + DataStore (perfil, coach, widgets, horario del gimnasio, avisos)
- WorkManager (cierre diario de rachas) + AlarmManager (avisos, en `work/Reminders.kt`)
- `domain/DayResolver.kt` decide lo que toca cada día (rutina + clases + lesiones)
- `domain/Injuries.kt` ajusta la rutina por dolor o lesión con reglas locales: `readNote` y `level` son los puntos donde conectar la IA
- Glance (widgets de pantalla de inicio)
- Reporte de errores: al cerrarse inesperadamente, la app ofrece abrir un *issue* en este repo con el error.

### Dónde se conecta la IA
- `domain/RoutineEngine.kt` → interfaz `RoutineEngine` (hoy `LocalRoutineEngine`, con reglas).
- `domain/Wellbeing.kt` → interfaz `CoachEngine` (hoy `LocalCoach`).
- Se inyectan en `data/Repository.kt` (`ForjaRepository(routineEngine = …, coach = …)`).
- La clave de la API **no** debe ir en la app: usar un proxy (Cloudflare Worker o Supabase Edge Function).
