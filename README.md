# Forja

App Android de entrenamiento: rutinas a medida según tu objetivo, ejercicios explicados desde cero con silueta muscular, rachas de entrenamiento y de alimentación sana (con escudos, estilo Duolingo), chequeo diario de bienestar, registro de deportes y widgets personalizables.

## Descargar
Cada cambio en `main` se compila solo y se publica en **Releases** como APK.

## Arquitectura
- Kotlin + Jetpack Compose (Material 3, sistema visual propio "Aire": ver abajo)
- Room (días, sesiones, rutinas, series del checklist, medidas, lesiones) + DataStore (perfil, coach, widgets, horario del gimnasio, avisos)
- WorkManager (cierre diario de rachas) + AlarmManager (avisos, en `work/Reminders.kt`)
- `domain/DayResolver.kt` decide lo que toca cada día (rutina + clases + lesiones)
- `domain/Injuries.kt` ajusta la rutina por molestias con reglas locales
- Glance (widgets de pantalla de inicio)
- Reportes: al cerrarse inesperadamente, la app ofrece enviar el error. Llegan a quien administra Forja, en Ajustes, Reportes recibidos.

### La IA del coach
Pudo responde con un modelo propio de 987 KB incluido en la app (`domain/ai/`), que reconoce el tema, y con los registros del teléfono. Funciona sin internet y sin descargas. Cómo se entrena y qué resultados tiene: `docs/interno/ia-forja-informe.md`.

### Dos versiones, un mismo código
- `github`: el APK de Releases, que se actualiza solo.
- `play`: el paquete para Google Play (`com.forja.pudo`), sin instalador propio.
Lo que cambia entre ambas está en `Store.kt`, dentro de `app/src/github` y `app/src/play`.

## Sistema visual "Aire"
Todo sale de `ui/theme/Theme.kt` (`Fx` colores con tema claro y oscuro, `Rx` formas) y `ui/components/`.
- **Color:** fondo neutro, tarjetas blancas y un solo color de acción (`Fx.Action`, naranjo). La tinta (`Fx.Ink`) marca lo elegido.
- **Letra:** Saira Stencil solo en el logo y el título de cada pantalla; Figtree en todo lo demás.
- **Firma:** el anillo por tramos (`SegRing`: días de la semana o series) y el cuerpo (`BodyFigure`, `BodyThumb`: músculos que se trabajan).
- **Grupos:** hasta 12 personas con una racha compartida, meta semanal, un comodín por semana, ánimos y reacciones. La racha la calcula el servidor (`supabase/forja_grupos.sql`, con sus pruebas en `supabase/pruebas/grupos.sql`).
- **Calistenia:** 18 escaleras, 14 metas, 22 rutinas listas, 12 guías y una prueba de nivel (`domain/Calisthenics.kt`, `domain/CaliContent.kt`).
- **Navegación:** Inicio, Entrenar, Comida, Progreso, Coach y Amigos (grupo, amigos y rutinas compartidas) en la barra flotante. El perfil se abre tocando tu foto en Inicio; el resto de los apartados, desde Inicio, "Ir a", y desde el perfil. El tema, los avisos, los widgets y las actualizaciones están en Perfil, Ajustes.

## Ramas
- `main`: publica una versión en Releases con cada cambio.
- `rediseno` y `pruebas`: corren las pruebas y dejan capturas en `ci-pruebas`.
- `ia-forja`: la IA del coach. Corre las pruebas (`ci-pruebas-ia`) y arma el APK de prueba «Forja IA».
- `gh-pages`: las páginas públicas (privacidad, condiciones, borrar cuenta, contacto, invitación). Se copian desde `docs/`.
- `estable-0.1.19`: última versión antes del rediseño.
