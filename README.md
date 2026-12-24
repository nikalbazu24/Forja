# Forja

App Android de entrenamiento: rutinas a medida según tu objetivo, ejercicios explicados desde cero con silueta muscular, rachas de entrenamiento y de alimentación sana (con escudos, estilo Duolingo), chequeo diario de bienestar, registro de deportes y widgets personalizables.

## Descargar
Cada cambio en `main` se compila solo y se publica en **Releases** como APK.

## Arquitectura
- Kotlin + Jetpack Compose (Material 3, sistema visual propio "Aire": ver abajo)
- Room (días, sesiones, rutinas, series del checklist, medidas, lesiones) + DataStore (perfil, coach, widgets, horario del gimnasio, avisos)
- WorkManager (cierre diario de rachas) + AlarmManager (avisos, en `work/Reminders.kt`)
- `domain/DayResolver.kt` decide lo que toca cada día (rutina + clases + lesiones)
- `domain/Injuries.kt` ajusta la rutina por dolor o lesión con reglas locales: `readNote` y `level` son los puntos donde conectar la IA
- Glance (widgets de pantalla de inicio)
- Reporte de errores: al cerrarse inesperadamente, la app ofrece abrir un *issue* en este repo con el error.

### Dónde se conecta la IA
- `domain/RoutineEngine.kt` → interfaz `RoutineEngine` (hoy `LocalRoutineEngine`, con reglas).
- `domain/Coach.kt` → interfaz `CoachEngine` (hoy `LocalCoach`).
- Se inyectan en `data/Repository.kt` (`ForjaRepository(routineEngine = …, coach = …)`).
- La clave de la API **no** debe ir en la app: usar un proxy (Cloudflare Worker o Supabase Edge Function).


## Sistema visual "Aire"
Todo sale de `ui/theme/Theme.kt` (`Fx` colores con tema claro y oscuro, `Rx` formas) y `ui/components/`.
- **Color:** fondo neutro, tarjetas blancas y un solo color de acción (`Fx.Action`, naranjo). La tinta (`Fx.Ink`) marca lo elegido.
- **Letra:** Saira Stencil solo en el logo y el título de cada pantalla; Figtree en todo lo demás.
- **Firma:** el anillo por tramos (`SegRing`: días de la semana o series) y el cuerpo (`BodyFigure`, `BodyThumb`: músculos que se trabajan).
- **Navegación:** Inicio, Entrenar, Progreso, Coach y Perfil en la barra flotante. Equipo y el resto de los apartados se abren desde Inicio, "Ir a", y desde Perfil. El tema, los avisos, los widgets y las actualizaciones están en Perfil, Ajustes.

## Ramas
- `main`: publica una versión en Releases con cada cambio.
- `rediseno` y `pruebas`: corren las pruebas y dejan capturas en `ci-pruebas`.
- `estable-0.1.19`: última versión antes del rediseño.
