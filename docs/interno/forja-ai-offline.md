# Forja AI — núcleo offline experimental (fase 1)

Esta rama no depende de OpenAI, Claude, Gemini ni servicios externos para el coach. Incluye el runtime de inferencia local llama.cpp y permite instalar opcionalmente pesos Qwen verificados. El LLM clasifica intenciones en una lista cerrada; el contenido de respuesta sigue siendo determinista, utiliza datos locales y no permite prescripciones libres. La personalidad afecta el estilo. No se distribuyen pesos dentro del APK.

## Integración real existente

- El punto de entrada sigue siendo `ForjaRepository`; no se modifica la
  navegación ni se migra el proyecto a Hilt.
- `CoachEngine.replyWithContext` recibe una instantánea de datos locales.
  No persiste chats ni envía datos a terceros.
- `SafetyEngine` es un filtro conservador, no un clasificador clínico; puede
  producir falsos positivos. No sustituye revisión profesional.
- La generación e inicio de rutinas quedan pendientes si el perfil es incompleto,
  corresponde a un menor o declara condiciones/restricciones/medicación relevante.
  Los usuarios existentes deben reconfirmar el apartado Salud. No hay gesto
  automático de autorización médica.
- La aplicación conserva `RoutinePlan`, `RoutineDay` y `PlannedExercise`.
  No se requiere migración de Room. Las preferencias nuevas tienen defaults
  conservadores. Un plan bloqueado tiene días vacíos y una explicación.
- El registro actual almacena una sesión global; por ello `evolve` nunca aumenta
  la exigencia con esa información. `ProgressionEngine.evaluate` implementa
  una política aislada para el futuro registro real por serie.

## Contrato de salida v1

`CoachEnvelope`: `schemaVersion: 1`, `status` (`MESSAGE`,
`NEEDS_INFORMATION`, `SAFETY_ALERT`, `ROUTINE_PROPOSAL`), `message`,
`missingFields` (lista) y `routine` (objeto o null).

Para una propuesta, `routine` debe respetar los modelos serializables actuales:
`RoutinePlan(name, goal, days, notes, week)`, `RoutineDay(title, focus,
weekday, warmup, main, cooldown, estimatedMinutes)`, y
`PlannedExercise(exerciseId, sets, reps, seconds, restSeconds, note)`.
Cada dosis usa repeticiones **o** segundos. Los IDs corresponden al catálogo,
las variantes se consultan en él, no se inventan. El validador comprueba
versiones, horarios, volumen, equipamiento, ejercicios y presupuesto de tiempo.

Ejemplo de solicitud incompleta:

```json
{
  "schemaVersion": 1,
  "status": "NEEDS_INFORMATION",
  "message": "¿Tienes alguna restricción para entrenar?",
  "missingFields": ["professionalRestrictions"],
  "routine": null
}
```

El validador no certifica la corrección médica de texto libre. No mostrar ni
persistir automáticamente propuestas del futuro LLM: aislarlas, validar los
datos, derivar la técnica del catálogo, aplicar filtros y requerir confirmación.

## Próximos hitos antes de integrar un modelo

1. Agregar captura real de repeticiones, carga, RIR, técnica y recuperación
   por serie; asociar cada exposición a sesión y versión de prescripción.
2. Mostrar propuestas de cambios con motivo y aceptación explícita.
3. Medir latencia, RAM, batería y comprensión en Android real. Ampliar el corpus de evaluación y desarrollar generación de respuestas estructuradas bajo supervisión, sin mostrar texto de salud no validado.
4. Incorporar memoria conversacional local optativa, borrado, exportación y
   límites; excluir datos sanitarios de diagnósticos técnicos y copias externas.
5. Revisar pautas, accesibilidad y seguridad con profesionales; realizar
   pruebas clínicas y de dispositivo pertinentes antes de uso público.
6. Rotar la firma de distribución expuesta en el historial público, revisar
   backups y eliminar secretos del repositorio sin comprometer instalaciones.

Los tests de esta rama comprueban la lógica local; no acreditan eficacia médica
ni rendimiento de un modelo de lenguaje y no publican APK.

## Fase 2: inferencia real, limitada y verificable

- Motor nativo llama.cpp v1.2.0, commit 7b923e60af99239b876f33c192b736623ab573cf.
  Código upstream MIT: https://github.com/ggml-org/llama.cpp/blob/v1.2.0/LICENSE . El aviso de licencia MIT se incorpora al APK, junto con las atribuciones de los pesos opcionales.
  Compilación CPU, contexto capped, timeout y gramática cerrada; JNI directo, sin HTTP.
- Pesos de Qwen publicados con Apache-2.0, español/multilingüe:
  [ligero 0.5B Q4_K_M (491 MB)](https://huggingface.co/Qwen/Qwen2.5-0.5B-Instruct-GGUF)
  y [estándar 1.5B Q4_K_M (1.12 GB)](https://huggingface.co/Qwen/Qwen2.5-1.5B-Instruct-GGUF).
  Las huellas SHA-256 publicadas en las fichas oficiales están fijadas en ForjaModel.
  Se descarga únicamente el archivo solicitado, o se importa por SAF desde el teléfono.
- El usuario puede alternar Lite / AI, seleccionar peso, eliminarlo o cancelar una
  instalación. Los pesos están en noBackupFilesDir. Se verifican al importar y
  antes del primer uso por proceso. Los archivos arbitrarios no se entregan al
  parser GGUF. No se suben conversaciones ni datos de perfil para inferencia.
- Routing: mensaje -> filtro de seguridad -> modelo local opcional ->
  CoachTopic exacto -> respuesta curada de LocalCoach. La gramática del modelo
  admite 14 etiquetas y no puede emitir texto arbitrario, recetas, diagnósticos,
  datos inventados ni operaciones de escritura. Un fallo vuelve a Forja Lite. Si el proceso se interrumpe durante una llamada JNI, el siguiente inicio desactiva el modelo para evitar repetir un posible bloqueo.
- Esta fase **no es todavía un LLM conversacional de texto libre**: la IA
  aporta interpretación semántica; la app produce las respuestas con su
  contexto real. El historial conversacional no se persiste.
- El APK nativo experimental por defecto admite arm64-v8a. Se puede elegir
  `-PforjaAiAbis=arm64-v8a,x86_64` o compilar Lite sin NDK con
  `-PforjaNativeAi=false`. No se garantiza rendimiento en todo dispositivo.
- Verificar: instalar el APK experimental, ir a Coach, descargar o importar
  un archivo oficial, activar modo avión y enviar consultas. Confirmar estado
  de inferencia local, respuesta contextual, retorno a Lite y eliminación
  de pesos. Probar seguridad, cancelación y casos de memoria insuficiente.
- CI separa tests Kotlin/Lite, compilación ARM64 y prueba de inferencia real
  en Linux con el **mismo núcleo C++** y el peso ligero verificado. El APK
  experimental se conserva como artifact temporal, nunca como release.


## Evolución: integración con main (21 diciembre 2026)

- Se conservan las funcionalidades de planificación deportiva, nuevas fichas de ejercicios, perfil con cumpleaños, cambio de día, ánimo y adaptaciones, widgets y Amigos/Supabase de la rama principal.
- El contexto del coach se construye localmente con el plan, el día real (incluidas sesiones movidas), el chequeo y los totales de los últimos 14 días. Las nuevas consultas explícitas se resuelven localmente y el motor nativo sigue clasificando las demás. No se envían datos del coach a Supabase ni a proveedores de IA.
- La conversación conserva únicamente la categoría anterior en RAM para preguntas cortas de seguimiento. Nueva conversación la borra; no hay memoria persistente ni entrenamiento autónomo.
- Validador deportivo: verifica que cada sesión de deporte coincida exactamente con el perfil y que no se añadan días de gimnasio ficticios. Valida también las rutinas adaptadas antes del entrenamiento.
- El modo a tope no aumenta la carga por ánimo. Express reduce el volumen sin recortar descansos; se retira la etiqueta de superserie automática del generador porque la pantalla guiada todavía realiza las series secuencialmente.
- Perfiles previos pueden requerir confirmar el nuevo chequeo de salud. El registro histórico permanece disponible.
- Los widgets usan contexto y reglas locales, sin inferencia en segundo plano ni detalles de alertas médicas en el launcher. El actualizador de releases se desactiva en esta rama de pruebas para evitar reemplazarla por el APK oficial.
- La interfaz social y su configuración provienen de main; no se ha auditado ni modificado su servidor.
- Sigue pendiente el registro real de series/repeticiones/carga por ejercicio y la validación del APK en un dispositivo físico.
