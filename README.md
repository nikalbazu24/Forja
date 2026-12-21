# Forja

App Android de entrenamiento: rutinas a medida según tu objetivo, ejercicios explicados desde cero con silueta muscular, rachas de entrenamiento y de alimentación sana (con escudos, estilo Duolingo), chequeo diario de bienestar, registro de deportes y widgets personalizables.

## Descargar
Cada cambio en `main` se compila solo y se publica en **Releases** como APK.

## Arquitectura
- Kotlin + Jetpack Compose (Material 3, tema propio "Latido de brasa")
- Room (días, sesiones, rutinas) + DataStore (perfil, coach, widgets)
- WorkManager (cierre diario de rachas y recordatorio 20:00)
- Glance (widgets de pantalla de inicio)
- Reporte de errores: al cerrarse inesperadamente, la app ofrece abrir un *issue* en este repo con el error.

### Dónde se conecta la IA
- `domain/RoutineEngine.kt` → interfaz `RoutineEngine` (hoy `LocalRoutineEngine`, con reglas).
- `domain/Wellbeing.kt` → interfaz `CoachEngine` (hoy `LocalCoach`).
- Se inyectan en `data/Repository.kt` (`ForjaRepository(routineEngine = …, coach = …)`).
- En la rama experimental `feature/forja-ai-offline`, Forja AI integra un clasificador de intención nativo mediante llama.cpp. Los pesos oficiales se descargan o importan opcionalmente y se verifican mediante SHA-256. Forja Lite mantiene las reglas locales. No necesita claves API.
- `domain/CoachContract.kt` define el contrato JSON v1 y la validación previa al almacenamiento de propuestas.
- `domain/SafetyEngine.kt` aplica un filtro conservador de salud y síntomas; no reemplaza evaluación profesional.
- `domain/ProgressionEngine.kt` evalúa registros comparables por ejercicio, aún no recogidos por la interfaz de sesiones.
- `assets/ai/coach_system_v1.txt` prepara la integración futura con un modelo local.

Consulta [la documentación del coach offline](docs/forja-ai-offline.md).

## Forja AI experimental

Android ARM64: `./gradlew -PforjaNativeAi=true assembleDebug`. Variante Lite, sin NDK: `./gradlew -PforjaNativeAi=false assembleDebug`. El flujo de pruebas no publica releases.
