# Forja AI — núcleo offline experimental (fase 1)

Esta rama no depende de OpenAI, Claude, Gemini ni servicios externos para el
coach. Tampoco incluye todavía un LLM ni pesos: el coach actual es una
implementación determinista que usa el perfil, chequeo diario, rutina activa
y recuento de sesiones de Room/DataStore. La personalidad afecta el estilo.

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
3. Integrar y medir inferencia local (por ejemplo, llama.cpp/Android NDK),
   selección de modelos cuantizados y comprobación de licencia de distribución.
4. Incorporar memoria conversacional local optativa, borrado, exportación y
   límites; excluir datos sanitarios de diagnósticos técnicos y copias externas.
5. Revisar pautas, accesibilidad y seguridad con profesionales; realizar
   pruebas clínicas y de dispositivo pertinentes antes de uso público.
6. Rotar la firma de distribución expuesta en el historial público, revisar
   backups y eliminar secretos del repositorio sin comprometer instalaciones.

Los tests de esta rama comprueban la lógica local; no acreditan eficacia médica
ni rendimiento de un modelo de lenguaje y no publican APK.
