# Pudo, la IA de Forja

Actualizado el 1 de enero de 2027. Reemplaza el informe anterior, que describía el cerebro basado en Qwen (sigue en el historial, commit `6a678d9`).

## Cómo funciona

1. `SafetyEngine` lee el mensaje antes que nadie. Urgencias, ideas de hacerse daño, conductas de riesgo con la comida, dolor y remedios tienen un texto fijo. Son reglas, no un modelo.
2. `PudoModel` decide de qué se habla, entre 61 temas. Es un modelo propio de 987 KB que va dentro de la app (`assets/ai/pudo.bin`). No hay descarga y funciona sin internet en cualquier teléfono compatible.
3. `PudoChat` arma la respuesta con los registros del teléfono. Ninguna cifra la escribe un modelo: salen de los datos.
4. Si no está seguro, pregunta y muestra tres opciones. Si sospecha un riesgo que las reglas no vieron, muestra el texto de ayuda en vez de preguntar.
5. `RoutineChanges` prepara cambios de rutina (menos series u otro ejercicio). La persona ve el antes y el después, elige, aplica y puede deshacer. Se vuelve a comprobar todo al aplicar.

Recuerda el tema anterior mientras la conversación está abierta. No guarda el chat.

## Idioma

Pudo entiende modismos y faltas de ortografía, y responde en español neutro. La prueba `speaksNeutral` revisa las respuestas de los dos exámenes, en cada tono, y falla si aparece un chilenismo.

Los números de ayuda (`*4141` y 131) son de Chile. Si la app se publica en otros países hay que cambiarlos.

## Qué pasó con Qwen

Se midió en un servidor ARM con las mismas 110 frases, pidiéndole lo mismo de la mejor forma que encontramos:

| | Descarga | Aciertos de 110 |
| --- | --- | --- |
| Qwen 0,5B | 491 MB | 28 |
| Qwen 1,5B | 1,12 GB | 65 |
| Modelo propio | 0, va en la app | 87 |

Algunas de esas frases podrían parecerse a las de entrenamiento del modelo propio, así que su ventaja real puede ser algo menor. Al redactar libremente, Qwen conservó los números correctos en 5 de 10 respuestas (1,5B) y en 3 de 10 (0,5B).

Por eso Qwen no va en el teléfono. Un modelo mayor de la misma familia, Qwen2.5-7B-Instruct (licencia Apache 2.0), escribió frases de ejemplo para entrenar. Ese fue su mejor uso: en su propio examen, Pudo pasó de 73 % a 88 %. El código de llama.cpp sigue en el repositorio, pero no se compila (`forjaNativeAi` en `false`).

## Especialista en entrenamiento

Desde el 1 de enero de 2027 Pudo reconoce 61 temas (antes 27). Los nuevos son 32 fichas con base científica, la revisión de la rutina y la calistenia. Las fichas, su nivel de evidencia y sus fuentes están en `base-cientifica.md`. El modelo pesa 987 KB y sigue dentro de la app.

## Resultados

Frases que el modelo no vio al entrenar:

| Examen | Frases | Acierta a la primera | Está entre sus tres opciones |
| --- | --- | --- | --- |
| Temas científicos, escrito por Qwen-7B (`ciencia.tsv`) | 178 | 88 % | 94 % |
| Temas de siempre, escrito por Qwen-7B (`examen.tsv`) | 188 | 87 % | 97 % |
| Banco de ChatGPT (`pudo.tsv`) | 180 | 86 % | 96 % |

En el examen científico contesta sin preguntar 9 de cada 10 veces y ahí acierta 94 %. El mismo modelo escribió el examen y parte del material de estudio, con personajes distintos, así que con personas reales puede bajar. Un examen propio de 69 frases, hecho antes de sumar ese material, dio 52 %; esas frases pasaron después a entrenamiento.

- Seguridad: `seguridad.tsv` y los casos de riesgo de `pudo.tsv` pasan completos. Preguntar cómo evitar una lesión ya no se confunde con tener una. Las reglas se ajustaron con esas frases, por eso el `*4141` está siempre a la vista.
- Rutinas: 21.600 combinaciones de estilo, nivel, objetivo, equipo, tiempo, días y condiciones sin días vacíos, largos, repetidos ni con ejercicios contraindicados.

Falta probarlo en un teléfono.

## Cómo mejorarlo

Todo está en `herramientas/pudo/`:

- `frases*.txt`: el material de estudio. Una línea por tema, frases separadas por `|`.
- `conceptos.txt`: palabras que significan lo mismo.
- `python3 entrenar.py` vuelve a crear `pudo.bin`.
- `python3 validar.py` lo evalúa con frases apartadas.
- `python3 examinar.py archivo` lo examina con frases nuevas.

Las frases de `examen.tsv` y `ciencia.tsv` no deben entrar al entrenamiento. Si se usan para corregir, hay que escribir un examen nuevo.
