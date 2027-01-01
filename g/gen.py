import sys, re
from llama_cpp import Llama
T = {'K_VOLUME': 'pregunta cuántas series por semana conviene hacer para un músculo, o si más volumen hace crecer más',
'K_FREQUENCY': 'pregunta cuántas veces por semana conviene entrenar cada músculo, o si es mejor cuerpo completo o rutina dividida',
'K_REPS': 'pregunta cuántas repeticiones conviene hacer para fuerza o para músculo, o si es mejor mucho peso o muchas repeticiones',
'K_FAILURE': 'pregunta si hay que llegar al fallo muscular o dejar repeticiones en reserva',
'K_REST': 'pregunta cuánto tiempo conviene descansar entre series según lo que busca',
'K_PROGRESS': 'pregunta cómo seguir progresando, qué es la sobrecarga progresiva, o qué hacer porque está estancado con el mismo peso',
'K_RANGE': 'pregunta si hay que hacer el recorrido completo del ejercicio o si sirven las repeticiones a medias',
'K_MACHINES': 'pregunta si son mejores las máquinas o los pesos libres',
'K_BODYWEIGHT': 'pregunta si la calistenia o el peso corporal sirven para ganar músculo o fuerza igual que las pesas',
'K_HOME': 'pregunta si entrenar en casa o con bandas elásticas da resultados como el gimnasio',
'K_CARDIO_MUSCLE': 'pregunta si el cardio hace perder músculo, o si va antes o después de las pesas',
'K_CARDIO_DOSE': 'pregunta cuánto cardio o cuántos minutos de actividad se recomiendan a la semana para la salud',
'K_HIIT': 'pregunta si es mejor el cardio de intervalos (HIIT) o el cardio continuo',
'K_PROTEIN': 'pregunta cuántos gramos de proteína al día conviene comer si entrena',
'K_CREATINE': 'pregunta si la creatina funciona o si hace mal',
'K_CAFFEINE': 'pregunta si tomar café o cafeína antes de entrenar ayuda a rendir',
'K_SLEEP': 'pregunta si dormir poco afecta el entrenamiento, la fuerza o el músculo',
'K_SORENESS': 'pregunta si las agujetas son señal de haber entrenado bien, o si no sentir dolor significa que no sirvió',
'K_STRETCH': 'pregunta si hay que estirar o elongar antes o después de entrenar y si eso evita lesiones',
'K_INJURY': 'pregunta cómo prevenir lesiones al entrenar o hacer deporte (no está lesionado)',
'K_WARMUP': 'pregunta si hace falta calentar antes de entrenar y cómo hacerlo',
'K_SPOT': 'pregunta si los abdominales queman la grasa del abdomen o cómo bajar grasa de una zona del cuerpo',
'K_DETRAIN': 'pregunta cuánto músculo o fuerza se pierde si deja de entrenar unas semanas, o cómo mantenerse entrenando menos',
'K_DELOAD': 'pregunta si conviene hacer una semana de descarga, más suave, cada cierto tiempo',
'K_PERIOD': 'pregunta cada cuánto hay que cambiar la rutina, si el músculo se acostumbra o si sirve periodizar',
'K_TEMPO': 'pregunta a qué velocidad hacer las repeticiones o si bajar lento hace crecer más',
'K_POWER': 'pregunta cómo saltar más alto, ser más explosivo o más rápido para su deporte',
'K_TIME': 'pregunta cuál es lo mínimo que hay que entrenar para tener resultados, o si sirven los entrenamientos muy cortos',
'K_HOUR': 'pregunta a qué hora del día es mejor entrenar',
'K_ORDER': 'pregunta en qué orden hacer los ejercicios o cuál va primero',
'K_AGE': 'pregunta si se puede empezar a hacer pesas siendo mayor, o si alguien mayor de su familia puede',
'K_CYCLE': 'pregunta si se puede entrenar con la menstruación o si hay que adaptar el entrenamiento al ciclo menstrual',
'REVIEW': 'pide que la app revise su rutina actual y le diga si está bien hecha, si le falta algún músculo o si entrena suficiente',
'LADDER': 'quiere aprender calistenia o lograr un movimiento: la primera dominada, el muscle-up, pararse de manos, la sentadilla a una pierna, o saber qué versión más difícil sigue'}
P = ['un universitario de Santiago que escribe rápido, sin tildes y con faltas', 'una señora de 58 años que recién empieza a entrenar', 'una joven de 22 muy informal, con modismos chilenos', 'un trabajador de 30 que explica su situación', 'un deportista que usa palabras de gimnasio', 'alguien que escribe solo 3 a 6 palabras', 'una profesora de 35 que escribe con buena ortografía']
E = ['un mecánico de 45 años que escribe como habla', 'una enfermera que escribe desde el celular, apurada', 'un estudiante tímido que da rodeos']
part, total = int(sys.argv[1]), int(sys.argv[2])
m = Llama(sys.argv[3], n_ctx=2048, n_threads=4, verbose=False)
for i, (k, d) in enumerate(T.items()):
    if i % total != part: continue
    for split, people in (('E', E), ('T', P)):
        for j, who in enumerate(people):
            r = m.create_chat_completion(messages=[{'role': 'system', 'content': 'Escribes mensajes de ejemplo, realistas y variados, en español de Chile, para probar el chat de una app de entrenamiento. Solo la lista, sin explicaciones.'},
                {'role': 'user', 'content': f'Escribe 8 mensajes distintos que mandaría {who}. En cada mensaje la persona {d}. Que no empiecen igual ni repitan las mismas palabras. Un mensaje por línea, numerados.'}],
                temperature=.95, top_p=.95, max_tokens=420, seed=100 * i + j + (5000 if split == 'E' else 0))
            for line in r['choices'][0]['message']['content'].split('\n'):
                x = re.sub(r'^\s*\d+[.)-]+\s*', '', line).strip().strip('"«»“”*')
                if re.match(r'\s*\d', line) and 2 < len(x) < 160: print(f'GEN|{split}|{k}|{x}', flush=True)
