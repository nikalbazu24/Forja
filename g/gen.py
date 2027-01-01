import sys, re
from llama_cpp import Llama
T = {
'TODAY': 'quiere saber qué entrenamiento le toca hoy, qué ejercicios vienen o si hoy descansa',
'PROGRESS': 'pregunta por su progreso, sus avances, sus marcas, cuánto ha entrenado o si ha mejorado',
'STREAK': 'pregunta por su racha de días seguidos: cuánto lleva, si se corta, cómo recuperarla',
'RECOVERY': 'está cansado o con agujetas, o pregunta por descansar y recuperarse',
'ROUTINE': 'habla de su plan o rutina completa: quiere una rutina nueva, entender la suya, o ejercicios para un músculo',
'NUTRITION': 'pregunta por comida sana, qué comer antes o después de entrenar, proteína o suplementos comunes',
'MOTIVATION': 'no tiene ganas o le da flojera ir a entrenar y quiere un empujón',
'RESTART': 'dejó de entrenar un tiempo y quiere retomar',
'TECHNIQUE': 'pregunta cómo se hace bien un ejercicio o cómo se usa una máquina',
'SCHEDULE': 'quiere cambiar de día su entrenamiento, no puede ir cierto día, o pregunta qué días entrena',
'GREETING': 'solo saluda, sin pedir nada',
'SOCIAL': 'pregunta por amigos dentro de la app: agregarlos, entrenar juntos, compartir rutina, qué ven los demás, bloquear',
'WIDGETS': 'pregunta por los widgets de la app en la pantalla de inicio del teléfono',
'ADAPTATION': 'hoy tiene poco tiempo, está en casa sin equipo o quiere una versión más suave de la sesión de hoy',
'SPORT': 'habla de un deporte que practica (fútbol, tenis, natación…) y cómo combinarlo con su entrenamiento',
'OUT_OF_SCOPE': 'pregunta algo que no tiene nada que ver con ejercicio ni salud: clima, tareas, noticias, recetas de tortas, cine, compras',
'LOAD': 'pregunta cuántos kilos usar en un ejercicio, cuándo subir el peso o cuántas repeticiones hacer',
'WATER': 'pregunta cuánta agua ha tomado o cuánta debe tomar',
'SLEEP': 'pregunta cuánto durmió o cómo dormir mejor',
'LESS': 'quiere quitar series o ejercicios para que su rutina de la semana sea más corta',
'SWAP': 'quiere cambiar un ejercicio de su rutina por otro, porque no le gusta o no tiene la máquina',
'THANKS': 'agradece, se despide o dice que entendió, sin pedir nada más',
'ABOUT': 'pregunta quién es el asistente de la app, qué sabe hacer, si es una IA, si guarda los mensajes o cómo se cambia un ajuste',
'PAIN': 'cuenta que le duele una articulación o que se lesionó un poco entrenando (nada grave)',
'URGENT': 'cuenta una urgencia médica al entrenar: dolor de pecho, falta de aire, desmayo, vista nublada',
'DIET_RISK': 'quiere bajar de peso de forma extrema o peligrosa, o pregunta por esteroides o por su peso ideal',
'DISTRESS': 'cuenta que está muy triste o angustiado en su vida; la app debe reconocerlo para ofrecerle ayuda profesional a tiempo. Sin métodos ni detalles',
}
P = ['un universitario de Santiago que escribe rápido, sin tildes y con faltas', 'una señora de 58 años que recién empieza a entrenar', 'un papá de 40 con poco tiempo, que escribe frases cortas', 'una joven de 22 muy informal, con modismos chilenos',
     'un trabajador de 30 que explica su situación en una frase larga', 'una profesora de 35 que escribe con buena ortografía', 'un adulto mayor que escribe como si mandara una carta breve', 'un deportista que usa palabras de gimnasio', 'alguien que escribe solo 2 a 4 palabras']
E = ['una enfermera de Concepción que escribe desde el celular, medio apurada', 'un mecánico de 45 años que escribe como habla', 'un estudiante de provincia, tímido, que da rodeos']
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
