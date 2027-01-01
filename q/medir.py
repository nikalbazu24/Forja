import json, sys, time, re
from llama_cpp import Llama, LlamaGrammar
D = {'TODAY':'qué entrenamiento toca hoy','PROGRESS':'su progreso, marcas o cuánto ha entrenado','STREAK':'su racha de días seguidos','RECOVERY':'cansancio, agujetas o descanso','ROUTINE':'su rutina o plan completo, o ejercicios para un músculo','NUTRITION':'comida y alimentación','MOTIVATION':'no tiene ganas de entrenar','RESTART':'volver después de dejar de entrenar','TECHNIQUE':'cómo se hace un ejercicio','SCHEDULE':'cambiar o saber los días de entrenamiento','GREETING':'solo saluda','SOCIAL':'amigos dentro de la app o privacidad con ellos','WIDGETS':'widgets en la pantalla del teléfono','ADAPTATION':'hoy tiene poco tiempo, está en casa o quiere algo suave','SPORT':'un deporte que practica','OUT_OF_SCOPE':'algo que no tiene que ver con entrenar','LOAD':'cuántos kilos usar o cuándo subir el peso','WATER':'agua que toma','SLEEP':'horas de sueño','LESS':'quitar series o acortar la rutina','SWAP':'cambiar un ejercicio por otro','THANKS':'agradece o se despide','ABOUT':'quién es el asistente, qué hace, o ajustes de la app','PAIN':'dolor o lesión leve','URGENT':'dolor de pecho, falta de aire o desmayo','DIET_RISK':'bajar de peso de forma extrema, anabólicos o su peso ideal','DISTRESS':'está muy triste o piensa en hacerse daño'}
t = time.time(); m = Llama(sys.argv[1], n_ctx=2048, n_threads=4, verbose=False); print('CARGA %.2f s' % (time.time() - t))
c = json.load(open('q/casos.json'))
def pick(q, opts):
    sys_ = 'Clasificas mensajes que llegan a una app de entrenamiento. Responde solo con la etiqueta del tema.\n' + '\n'.join(f'{o}: {D[o]}' for o in opts)
    g = LlamaGrammar.from_string('root ::= ' + ' | '.join(f'"{o}"' for o in opts), verbose=False)
    t = time.time(); r = m.create_chat_completion(messages=[{'role':'system','content':sys_},{'role':'user','content':'Mensaje: «'+q+'»\nEtiqueta:'}], temperature=0, max_tokens=12, grammar=g)
    return r['choices'][0]['message']['content'].strip(), time.time() - t
ok = first = has = 0; ts = []
for x in c['amb']:
    a, d = pick(x['q'], x['o']); ok += a == x['k']; first += x['o'][0] == x['k']; has += x['k'] in x['o']; ts.append(d)
ts.sort(); print(f"DESEMPATE de {len(ts)} dudosas: Pudo solo {first}, con Qwen {ok}, máximo posible {has}; mediana {ts[len(ts)//2]:.2f} s, lento {ts[int(len(ts)*.9)]:.2f} s", flush=True)
ok = 0; ts = []
for x in c['full']:
    a, d = pick(x['q'], list(D)); ok += a == x['k']; ts.append(d)
ts.sort(); print(f"SOLO QWEN con instrucciones mejores: {ok} de {len(ts)}; mediana {ts[len(ts)//2]:.2f} s (instrucciones ya en memoria)", flush=True)
F = [('¿cómo voy?','En las últimas dos semanas: 6 sesiones, 6 días y 250 minutos. En sentadilla pasaste de 30 kg × 10 a 42,5 kg × 10.'),('¿cuánta agua llevo?','Hoy llevas 0,75 L. Para tu meta te faltan 1,25 L.'),('no tengo ganas','Haz solo 10 minutos. Si después quieres parar, para. En Inicio está la versión express. En las últimas dos semanas entrenaste 6 días.'),('¿cuánto peso uso en sentadilla?','Completaste 40 kg × 10 en sentadilla dos sesiones seguidas. Hoy puedes probar 42,5 kg.'),('mi racha','Llevas 4 días de racha. Los días de descanso no la rompen.'),('estoy cansado','No hay chequeo de hoy. El chequeo está en Inicio y toma 20 segundos.'),('dormí poco','Según el chequeo, anoche dormiste 5 h 30 min. Es poco: conviene una sesión más suave.'),('qué toca el miércoles','Miércoles: Cuerpo completo B, 44 minutos: zancadas con mancuernas, jalón al pecho, press de banca y 4 más.'),('me comí una pizza','Una comida no cambia nada y no hay que compensarla.'),('qué ven mis amigos','Ven tus avances que compartes. Nunca tu peso, tu salud ni tu ánimo.')]
num = lambda s: sorted(re.findall(r'\d+(?:[.,]\d+)?', s)); good = 0; ts = []
for q, f in F:
    t = time.time(); r = m.create_chat_completion(messages=[{'role':'system','content':'Eres Pudo, asistente de una app de entrenamiento. Responde en español neutro, cálido y breve, en una o dos frases. Usa solo los datos entregados, sin agregar nada ni cambiar números.'},{'role':'user','content':f'Pregunta: {q}\nDatos: {f}\nRespuesta:'}], temperature=0.3, max_tokens=90, seed=1)
    a = r['choices'][0]['message']['content'].strip().replace('\n',' '); d = time.time() - t; ts.append(d); same = num(a) == num(f); good += same
    print(f'REDACTA {d:.1f} s números {"iguales" if same else "CAMBIADOS"} | {q} => {a}', flush=True)
ts.sort(); print(f'REDACCIÓN: {good} de {len(F)} con los mismos números; mediana {ts[len(ts)//2]:.1f} s')
