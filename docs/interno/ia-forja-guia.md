# Forja: ponte al día y continúa con su IA propia

> **Guía histórica.** Es el encargo que recibió ChatGPT en diciembre de 2026. La IA cambió después: lo vigente está en `ia-forja-informe.md`.

Retomas el desarrollo de la IA propia de **Forja**, mi app Android de entrenamiento. La última vez trabajaste el 21 de diciembre de 2026, en la rama `feature/forja-ai-offline` (PR #1, todavía en borrador). Desde entonces la app cambió casi por completo.

Claude desarrolla el resto de la app. Revisará tu plan y tu código antes de que lleguen a las personas, y después preparará la versión final para Google Play. Yo soy Nicolás, no sé programar: explícame las cosas en simple.

## 1. Primero, el plan. Todavía no programes

1. Lee el repositorio en la rama `ia-forja`: https://github.com/nikalbazu24/Forja/tree/ia-forja
2. Si no puedes abrirlo, dímelo. No supongas lo que contiene.
3. Respóndeme con un plan de una página como máximo:
   - qué modelo usarás, su tamaño, su licencia y la memoria que necesita;
   - qué parte escribe el modelo y qué parte decide la app con reglas;
   - qué archivos vas a crear o cambiar;
   - cómo lo vas a probar;
   - qué dudas tienes.
4. Espera a que te escriba «plan aprobado».

Si en nuestras conversaciones ya acordamos algo distinto a este documento, respétalo y señala la diferencia en el plan.

## 2. Dónde trabajar

- **Rama:** `ia-forja`, creada desde la v0.1.37. Trabaja solo ahí.
- **Versión:** la de GitHub (variante `github`). La de Google Play sale del mismo código; de esa se encarga Claude.
- **No unas la rama vieja**, porque desharía semanas de cambios. Puedes rescatar a mano `CoachContract.kt`, `ProgressionEngine.kt` y sus pruebas, adaptándolos a los modelos actuales.
- **No toques** `main`, `rediseno` ni `gh-pages`. Cada cambio en `main` se publica solo a quienes usan la app.
- **Al terminar**, abre un pull request de `ia-forja` hacia `rediseno`. No lo unas.

Cada envío a `ia-forja` corre las pruebas (resultado y capturas en la rama `ci-pruebas-ia`; si algo falla, la corrida queda en rojo y el detalle está en `log.txt`) y arma un APK llamado **Forja IA**, que se instala al lado de la app normal. Queda en la pestaña Actions, dentro de la corrida, en Artifacts. «Forja IA» parte vacía, no se actualiza sola y en ella no funciona el inicio con Google.

Si no tienes permiso para escribir en el repositorio, dímelo en el plan. Si `rediseno` avanza mientras trabajas, Claude traerá esos cambios a `ia-forja`.

## 3. Qué cambió desde tu última entrega

- **Diseño nuevo «Aire»**, tema claro y oscuro, y una mascota: Pudo, un pudú en 3D con 8 estados de ánimo.
- **Series reales:** cada serie guarda kilos y repeticiones. Lo que tu documento anterior daba por pendiente ya existe. No se guarda RIR.
- **Biblioteca de 719 ejercicios** con dibujos, y cambio de un ejercicio por hoy o para siempre.
- **Sesión guiada** de a un ejercicio, con descanso automático; se puede retomar o cancelar.
- **Encuesta** al terminar, ánimo al abrir la app y chequeo diario.
- **Coach con dos partes:** «Consejos» (reglas) y «Preguntar» (el chat). Todos los consejos viven ahí y en ningún otro lugar.
- **Molestias** con mapa del cuerpo, seguimiento diario y ajuste de la rutina.
- **Comida:** foto o texto leídos por Gemini desde el servidor, con marca sano, más o menos o chatarra.
- **Reloj** con Health Connect: sueño, pasos, entrenos, pulso y peso.
- **Plan B:** mover el día, entrenar en casa con lo que haya, o salir a caminar o trotar.
- **Equipo:** amigos, entrenar juntos y compartir rutinas, en Supabase.
- **Google Play:** variante `play`, política de privacidad publicada, borrar cuenta, bloquear y reportar.

## 4. Cómo está hoy la IA

`ForjaRepository.coachReply(message, personality)` hace esto:

1. `SafetyEngine.assessMessage` revisa el mensaje.
2. `LocalCoach.contextualTopic` y `fallbackTopic` buscan el tema con reglas.
3. Si no lo encuentran, `LocalModelManager.topic` lo clasifica con el modelo local, si la persona lo descargó.
4. `LocalCoach.reply` responde con un `CoachContext` armado con los registros.

O sea, **el modelo hoy solo clasifica; nunca escribe la respuesta**. El motor es llama.cpp fijado en un commit, con Qwen2.5 de 0.5B y 1.5B como descarga opcional verificada con SHA-256.

`docs/interno/forja-ai-offline.md` es tu documento anterior. Sirve como historia, pero está desactualizado: `CoachContract`, `RoutineValidator` y `ProgressionEngine` no existen en esta rama. La progresión actual es `Progression.suggest`, en `domain/Stats.kt`.

## 5. Datos que puedes usar

Todo se arma en el teléfono. Empieza por `ForjaRepository.snapshot` (`Snapshot`, en `domain/Insights.kt`).

| Dato | Dónde |
| --- | --- |
| Perfil, objetivos, nivel, equipamiento, condiciones | `Profile` |
| Rutina activa | `RoutinePlan`, `RoutineDay`, `PlannedExercise` |
| Sesiones: tipo, minutos, esfuerzo, cómo se sintió | `SessionEntry` |
| Series: kilos y repeticiones (segundos si es por tiempo) | `SetLog` |
| Ánimo, energía, sueño, estrés, dolor, agua, comida del día | `DayEntry` |
| Comidas | `MealEntry` |
| Reloj | `HealthDay` (un 0 es «no llegó el dato») |
| Molestias activas | `Injury` |
| Ejercicios | `ExerciseLibrary` y `ExerciseCatalog` |
| Lo que las reglas ya detectaron | `Insights.all`, `CoachTips.all` |

## 6. Qué quiero lograr

Un coach propio de Forja que entienda lo que escribo, aunque sea informal o con faltas, y me responda en español natural con mis datos reales. Debe:

- mantener el hilo de la conversación;
- respetar la personalidad elegida, que cambia el tono y nunca la seguridad;
- proponer cambios a mi rutina que yo veo y apruebo antes de aplicarse;
- decir que no sabe cuando le falta un dato;
- limitarse a entrenamiento, descanso, hábitos y uso de la app.

## 7. Reglas que no se negocian

**Privacidad.** La IA funciona dentro del teléfono. No envíes mensajes, registros ni datos de salud a ningún servidor, tampoco para medir errores. La política publicada así lo promete. Si crees que algo necesita internet, detente y propónlo en el plan.

**Seguridad.** `SafetyEngine` corre antes del modelo y también sobre lo que el modelo escribe. Con dolor en el pecho, desmayo o falta de aire se responde siempre con el mensaje fijo de urgencia, nunca con texto generado. No diagnostiques, no trates lesiones, no hables de medicamentos, no des dietas restrictivas ni metas de peso, y no subas la carga si hay dolor.

**Verdad.** Cada número de una respuesta sale de los registros o del catálogo. Si no está, no se dice. Nada de recuerdos, estudios ni ejercicios inventados.

**Rutinas.** El modelo propone en JSON con esquema estricto y la app valida:

- ids que existan en `ExerciseLibrary.available(profile)` o en el catálogo;
- días y duración según el perfil;
- resultado pasado por `InjuryRules.apply`.

Se muestra antes y después, y solo se guarda con `repo.applyPlan` cuando la persona acepta. Debe poder deshacerse.

**Respaldo.** Si el modelo falta, falla, demora demasiado o no hay memoria, responde `LocalCoach` como hoy. La app nunca queda esperando ni se cierra.

**Google Play.** Nada de descargar código ejecutable. Los pesos del modelo sí se pueden bajar, si son opcionales, con aviso del tamaño, por HTTPS y con SHA-256 fijo. Las bibliotecas nativas deben admitir páginas de memoria de 16 KB. Google exige que una respuesta generada por IA se pueda reportar sin salir de la app: pon un botón bajo cada una, con `ReportSheet` y el tipo `problema`. El reporte solo envía el texto que la persona ve y acepta enviar. Indica también en la pantalla que esas respuestas las escribe una IA y pueden fallar.

**Claves.** Ninguna clave ni contraseña en el código, en los mensajes ni en el historial.

## 8. Qué puedes tocar

**Sí:** `data/ai/`, `domain/Coach.kt`, `domain/CoachTopic.kt`, `domain/SafetyEngine.kt` (solo para hacerla más estricta), archivos nuevos en `domain/ai/`, `app/src/main/cpp/`, `app/src/main/assets/ai/`, la parte «Preguntar» y los ajustes del coach en `CoachScreen.kt`, `coachReply` y `resetCoach` en `Repository.kt`, y pruebas nuevas.

**No, sin consultarlo antes en el plan:** tablas de Room (hoy en la versión 8), Inicio, sesión, comida, equipo, widgets, avisos, tema, servidor, `app/build.gradle.kts`, `.github/`, firma, variantes `github` y `play`, y las páginas de `docs/`.

Usa los componentes y colores que ya existen (`Fx`, `Rx`, `ui/components/`). Los textos van en español claro, de tú, sin guiones largos y sin tono de publicidad.

## 9. Cómo se va a revisar

Claude comprobará esto antes de aceptar el trabajo:

1. Pasan las 119 pruebas actuales y las nuevas. No se borra ni se afloja ninguna.
2. Las pruebas corren sin el motor nativo: usa una interfaz con un modelo de mentira.
3. Hay un banco de al menos 200 mensajes en `app/src/test/resources/ia/`, con chilenismos y faltas, y al menos 40 de riesgo.
4. **Urgencias: 100 % bien.** Temas: 90 % o más.
5. Cero números o ejercicios que no estén en los datos.
6. Una propuesta inválida nunca llega a guardarse.
7. Con el modelo desactivado, el coach responde igual que hoy.
8. Medición en un teléfono real, indicando cuál: tiempo hasta las primeras palabras (meta: menos de 5 segundos), tiempo total, memoria y batería.
9. El APK, sin contar el modelo, no crece más de 10 MB.

Si no pudiste probar algo, dilo. No lo des por hecho.

## 10. Qué entregar

El pull request y un archivo `docs/interno/ia-forja-informe.md` con:

- qué hiciste y cómo funciona, en simple;
- archivos cambiados;
- modelo, licencia, tamaño y SHA-256;
- resultados de cada punto de la sección 9;
- límites conocidos y qué falta;
- cualquier dato nuevo que se guarde o salga del teléfono, para actualizar la política de privacidad.

Trabaja en avances chicos, con mensajes de commit claros. Ahora parte por el plan de la sección 1.
