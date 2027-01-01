# Pudo, la IA de Forja

Actualizado el 1 de enero de 2027. Reemplaza el informe anterior, que describía el cerebro basado en Qwen (sigue en el historial, commit `6a678d9`).

## Cómo funciona

1. `SafetyEngine` lee el mensaje antes que nadie. Urgencias, ideas de hacerse daño, conductas de riesgo con la comida, dolor y remedios tienen un texto fijo. Son reglas, no un modelo.
2. `PudoModel` decide de qué se habla, entre 27 temas. Es un modelo propio de 442 KB que va dentro de la app (`assets/ai/pudo.bin`). No hay descarga y funciona sin internet en cualquier teléfono compatible.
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

## Resultados

Frases que el modelo no vio al entrenar:

| Examen | Frases | Acierta a la primera | Está entre sus tres opciones |
| --- | --- | --- | --- |
| Escrito por Qwen-7B (`examen.tsv`) | 188 | 88 % | 98 % |
| Banco de ChatGPT, solo las nuevas (`pudo.tsv`) | 117 | 87 % | 96 % |
| Modismos, escrito aparte | 85 | 79 % | 95 % |

El de modismos se midió una vez, antes de los últimos ajustes, y después pasó a entrenamiento. Del examen de Qwen se quitaron a mano 28 frases sin sentido o mal etiquetadas, sin mirar las respuestas del modelo.

- Validación cruzada sobre las 5.835 frases base: 85 %. Responde sin preguntar el 92 % de las veces, y ahí acierta el 89 %.
- Seguridad: `seguridad.tsv` y los casos de riesgo de `pudo.tsv` pasan completos. Las reglas se ajustaron con esas mismas frases, así que no miden lo que pasará con frases nuevas. Por eso el `*4141` está siempre a la vista en el chat.
- Rutinas: de 630 combinaciones de nivel, objetivo, tiempo y equipo, las 630 ofrecen quitar una serie y cambiar un ejercicio. Con el cerebro anterior, 196 ofrecían algún cambio. La prueba automática repite la mitad con la biblioteca completa.

- Nombres de ejercicios: los 719 de la biblioteca se encuentran por su nombre. Las palabras comunes («máquina», «cambio», «termino muerto») ya no llevan a un ejercicio.

Falta probarlo en un teléfono.

## Cómo mejorarlo

Todo está en `herramientas/pudo/`:

- `frases.txt`, `frases_coloquiales.txt`, `frases_qwen.txt`: el material de estudio. Una línea por tema, frases separadas por `|`.
- `conceptos.txt`: palabras que significan lo mismo.
- `python3 entrenar.py` vuelve a crear `pudo.bin`.
- `python3 validar.py` lo evalúa con frases apartadas.
- `python3 examinar.py archivo` lo examina con frases nuevas.

Las frases de `examen.tsv` no deben entrar al entrenamiento. Si se usan para corregir, hay que escribir un examen nuevo.
