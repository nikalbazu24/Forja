# Pudo en el chat de Forja

Rama `ia-forja`. Base `c7193b4`. Variante GitHub, con la aplicación de prueba `com.forja.app.ia`. Sin fusión de la rama antigua. Revisión pendiente antes de publicar.

## Lo que cambia

En Coach → Preguntar, Pudo aparece con su personalidad. Con el modelo activo puede elegir cómo abrir y cerrar una respuesta en español y qué cambio proponer. Las opciones de redacción son acotadas. La parte que describe hechos se compone con datos del teléfono y reglas. Esto limita la variedad, pero impide que el modelo escriba cifras o nombres arbitrarios. El modelo sigue clasificando consultas cuando las reglas no reconocen el tema. No hubo entrenamiento de pesos.

Prueba «¿Cuánta agua tomé?» y luego «¿Y ayer?». También entiende seguimientos sobre sueño y minutos. Usa los últimos cuatro mensajes como contexto breve y recuerda el tema anterior. No hay memoria permanente. Si faltan datos lo indica. Un cero en sueño del reloj se trata como dato ausente.

Con una rutina compatible prueba «Quiero una serie menos» o «Cambia la sentadilla el lunes». Pudo muestra el día y el antes y después. El cambio es semanal. Solo se permite reducir una serie o sustituir un ejercicio por otro disponible, sin carga externa, sin impacto, del mismo patrón, tipo y modalidad, con musculatura principal en común y dificultad igual o menor. Pudo no cambia kilos ni decide aumentos. Las preguntas de carga con ejercicio reconocido usan la última serie con peso registrada. La progresión de la app sigue a cargo de sus reglas.

La app prepara opciones y limita la generación mediante una gramática de llama.cpp. Solo acepta una coincidencia exacta con una de las salidas JSON previstas. Vuelve a calcular las opciones al confirmar. Comprueba el perfil, días, duración, catálogo, molestias y `InjuryRules.apply`. Ante dolor, lesión activa, sesión en curso o un plan distinto, bloquea la aplicación. Un plan de partida con días que superan el límite del perfil también queda bloqueado. En la prueba inicial Forja produjo días de 42 y 54 minutos para un perfil de 40. No se modificó el generador de rutinas.

Puedes elegir «Aplicar cambio», «Dejar como está» o «Deshacer cambio» en el chat. También reconoce esas frases escritas literalmente. Solo hay una propuesta pendiente en el último mensaje. Al aceptar, la app llama a `applyPlan` y comprueba lo guardado. Puedes deshacer el último cambio mientras se conserva la conversación y la rutina sigue vigente. Al borrar el chat o perder el estado de pantalla se pierde esa opción. No hay historial persistente de deshacer.

## Seguridad y privacidad

- `SafetyEngine` revisa la pregunta antes de llamar al modelo y el texto compuesto antes de mostrarlo. Las urgencias detectadas usan la respuesta fija. El tono nunca decide la seguridad.
- Se conservan el respaldo de `LocalCoach`, los controles de memoria, la verificación de pesos y la desactivación tras una inferencia interrumpida. Cada llamada nativa tiene un plazo cooperativo de 6,5 segundos. Una pregunta puede requerir clasificación y generación. No se muestran fragmentos sin validar. La verificación inicial, la carga del modelo y el trabajo nativo pueden alargar el tiempo real.
- No se añadieron tablas, telemetría, llamadas a IA remota ni almacenamiento del chat. Al aprobar un cambio se guarda la rutina por el mecanismo existente. No se modificó la sincronización general de la app. La descarga opcional de pesos usa HTTPS y SHA-256 fijo. No se descarga código.
- Al pulsar «IA · Reportar respuesta», se muestra la respuesta y, si corresponde, la propuesta. Solo al enviar se transmite ese contenido con el motivo y los detalles elegidos, mediante el tipo `problema` del servicio existente. Se excluyen el resto de la conversación y la ficha del dispositivo. El servicio existente puede autenticar la cuenta conectada. La respuesta podría contener información personal visible. Revisar esta excepción voluntaria en la política antes de publicar.

## Modelos locales

Pesos oficiales Qwen2.5 Instruct GGUF Q4_K_M, licencia Apache 2.0. Tamaños anunciados por la app, fuera del APK. Los umbrales de memoria son filtros existentes, no mediciones.

| Modelo | Descarga | RAM total / libre mínima | SHA-256 fijo |
| --- | --- | --- | --- |
| [0,5B](https://huggingface.co/Qwen/Qwen2.5-0.5B-Instruct-GGUF) | 491 MB | 3 GB / 750 MB | `74a4da8c9fdbcd15bd1f6d01d621410d31c6fc00986f5eb687824e7b93d7a9db` |
| [1,5B](https://huggingface.co/Qwen/Qwen2.5-1.5B-Instruct-GGUF) | 1,12 GB | 5 GB / 1,6 GB | `6a1a2eb6d15622bf3c96857206351ba97e1af16c30d7a74ee38970e434e9407e` |

## Verificación de la entrega

El [commit 6a678d9](https://github.com/nikalbazu24/Forja/commit/6a678d9072a9765cfbd9fdbc9a93dbdfc7ca7023) compiló en local y en [GitHub Actions, ejecución 89](https://github.com/nikalbazu24/Forja/actions/runs/53058197629). En ambos entornos pasaron las 119 pruebas originales y las 7 nuevas de Pudo, sin omisiones. Se verificaron expresamente settingsNeverMissed y shareDoneRoutine. Ambas pasaron sin modificaciones. No se cambió ningún test previo. Una corrida satisfactoria no descarta fallos intermitentes futuros.

Nicolás autorizó actualizar Kotlin y KSP. En el archivo Gradle raíz se alinearon Kotlin Android, Compose y serialización en 2.1.21, con KSP 2.1.21-2.0.2. Para el módulo app se seleccionó el procesador clásico porque KSP2 falló al procesar Room 2.6.1 con el error “unexpected jvm signature V”. Evaluar volver a KSP2 cuando se actualice Room. Se mantuvieron DataStore 1.3.0, Room 2.6.1 y el esquema 8. El archivo generado del esquema coincide byte a byte con el original.

| Comprobación | Resultado |
| --- | --- |
| Pruebas locales y remotas | 126 de 126 en cada entorno, sin motor nativo |
| GitHub Release con motor local | Forja-IA-89.apk, 45.539.144 bytes, firma y alineación ZIP de 16 KB verificadas |
| Compilación adicional del flujo de GitHub | Kotlin Play Debug y manifiesto Play Release correctos. Sin publicación |
| Comparación de APK GitHub Debug con motor ARM64, sin pesos | Base c7193b4 con el mismo Gradle raíz, 61.622.088 bytes. Pudo, 61.654.915 bytes. Creció 32.827 bytes |
| Bibliotecas en Debug | Segmentos LOAD alineados a 0x4000 y verificación ZIP de 16 KB correcta |

SHA-256 del APK 89 de GitHub: FE7F7346C5EEEA35390A6DB9A24113EB4509A7668B2DFA7AF268EB93328378A1.

## Antecedentes de las pruebas y alcance

- En el commit `5412168`, con DataStore 1.2.1 temporal, pasaron 126 de 126 pruebas en una corrida aislada local sin motor nativo. Son 119 originales y 7 nuevas, sin omisiones. Se ejecutó `gradlew.bat testGithubDebugUnitTest -PforjaNativeAi=false -PforjaIa=true`. Un intento concurrente anterior sufrió errores de clases al interferir dos compilaciones. Se repitió por separado.
- En [la ejecución 86](https://github.com/nikalbazu24/Forja/actions/runs/53047207641) del mismo commit, GitHub aprobó las 7 pruebas nuevas y 117 de las 119 originales. settingsNeverMissed perdió tres avisos. shareDoneRoutine no encontró la confirmación de envío en la pantalla de Equipo. No se ha determinado la causa de este segundo fallo. No se tocó Equipo ni se relajaron pruebas.
- 40 de 40 urgencias con respuesta fija, 30 de 30 casos adicionales de riesgo con nivel esperado y 180 de 180 temas correctos en el banco local. La prueba de interfaz comprobó que la vista previa no guarda, que aceptar cambia el plan y que tanto deshacer como rechazar dejan el original.

- La batería de 250 mensajes en `app/src/test/resources/ia/pudo.tsv` incluye modismos y faltas. Las cifras corresponden al banco local etiquetado y a las reglas. No son una evaluación independiente de Qwen.
- Se probaron respuestas fuera del esquema, números y ejercicios falsos, ausencia de datos, sustitución, rechazo de cambios inválidos y planes obsoletos. No se detectaron invenciones en los casos probados. El texto preexistente de LocalCoach se mantiene como respaldo. No se certifica cada respuesta posible.
- El ensayo de interfaz usa un modelo simulado con la base de datos de pruebas. La captura `pudo_propuesta.png` muestra una propuesta simulada. No se enviaron reportes reales.
- Sin teléfono físico conectado por ADB. Pendientes tiempo hasta la primera respuesta visible (meta inferior a 5 segundos), tiempo total, RAM, batería, funcionamiento real de ambos GGUF y degradación en equipos con pocos recursos. La compilación del motor no sustituye esa prueba. No se probaron una actualización sobre datos de producción ni la publicación en Play.

## Archivos

En `app/src/main/java/com/forja/app/` se modificaron `data/Repository.kt` en coachReply, `data/ai/LocalModelManager.kt`, `data/ai/NativeLocalAi.kt`, `domain/Coach.kt` (comentario), `domain/SafetyEngine.kt`, `ui/screens/CoachScreen.kt` y `ui/screens/CareUi.kt`. Se añadieron `domain/ai/CoachContract.kt`, `domain/ai/CoachContextBuilder.kt` y `domain/ai/RoutineValidator.kt`. La validación de respuestas está dentro de CoachContract y la lectura del historial de carga en CoachContextBuilder.

También cambiaron `app/src/main/cpp/{llm_core.cpp,llm_core.h,forja_jni.cpp}`. Las pruebas nuevas son `PudoTest.kt`, `PudoChatTest.kt` y el banco TSV. No se modificaron pruebas previas.

En CareUi, con autorización de Nicolás, solo Pudo excluye el dispositivo del reporte. Se ensayó DataStore 1.2.1 por la incompatibilidad de metadatos de 1.3.0 con Kotlin 2.0.21. En [la ejecución 84](https://github.com/nikalbazu24/Forja/actions/runs/53046509703) falló settingsNeverMissed con cuatro avisos perdidos de 300, aunque la prueba había pasado localmente. Se descartó ese APK y se restauró DataStore 1.3.0. No se modificaron el archivo de preferencias, las claves ni el esquema. No usar los APK de las ejecuciones 84 y 86 para distribución.

## Estado para revisión

La compilación quedó resuelta. El PR permanece en borrador y sin fusionar para revisión de Claude. Antes de distribuir, falta probar los pesos reales y medir el rendimiento en un teléfono físico.
