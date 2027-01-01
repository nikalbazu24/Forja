"""Entrena el clasificador propio de Pudo y deja el modelo en app/src/main/assets/ai/pudo.bin.

Uso:  python3 entrenar.py            (necesita numpy y scikit-learn)
Regresión logística sobre palabras, pares de palabras y trozos de palabra. Sin datos de personas.
La app repite el mismo cálculo en domain/ai/PudoModel.kt; las pruebas comprueban que den lo mismo.
"""
import random, re, struct, sys, unicodedata, pathlib
import numpy as np
from sklearn.linear_model import LogisticRegression

HERE = pathlib.Path(__file__).parent
OUT = HERE.parents[1] / 'app/src/main/assets/ai/pudo.bin'
BUCKETS = 1 << 14
rnd = random.Random(7)
SLOTS = {
    'ej': 'sentadilla|sentadillas|press de banca|press banca|peso muerto|plancha|flexiones|lagartijas|dominadas|remo|remo con barra|curl de bíceps|curl|hip thrust|zancadas|estocadas|press militar|press de hombro|abdominales|burpees|jalón al pecho|prensa|prensa de piernas|elevaciones laterales|fondos|puente de glúteos|sentadilla goblet|búlgaras|sentadilla búlgara|extensión de tríceps|crunch|face pull|pantorrillas|aperturas|pullover|curl femoral|extensión de piernas|saltos|escaladores|mountain climbers|subida al cajón|remo en polea|patada de glúteo|plancha lateral|press inclinado|trotadora|bicicleta'.split('|'),
    'mus': 'pecho|espalda|piernas|pierna|glúteos|brazos|hombros|abdomen|bíceps|tríceps|pantorrillas|core|poto|abdominales|cuádriceps|femorales'.split('|'),
    'dep': 'fútbol|básquetbol|básquet|tenis|pádel|vóleibol|natación|running|bicicleta|boxeo|karate|baile|yoga|pilates|futbolito|handball|rugby|escalada'.split('|'),
    'dia': 'lunes|martes|miércoles|jueves|viernes|sábado|domingo'.split('|'),
    'n': '2|3|4|5|6|10|12|15|20|25|30|40'.split('|'),
    'cu': 'hoy|ayer|esta semana|este mes|la semana pasada'.split('|'),
    'parte': 'rodilla|espalda|hombro|muñeca|tobillo|codo|cadera|cintura|cuello|pierna|brazo|zona lumbar|pantorrilla|pie|mano|ingle|rodilla derecha|hombro izquierdo'.split('|'),
}
PRE = ['', '', '', '', '', 'oye ', 'pudo ', 'hola ', 'oye pudo ', 'una pregunta, ', 'mira, ', 'hola pudo, ', 'porfa ', 'hno ', 'quiero saber ', 'amigo ', 'necesito saber ', 'bueno, ']
POST = ['', '', '', '', '', '', ' po', ' porfa', ' hno', ' pudo', ' por favor', ' plis', ' cachai', ' jaja', ' gracias', ' wn', ' ?', ' o no?']
ABBR = [('que ', 'q '), ('que ', 'ke '), ('por que', 'xq'), ('porque', 'pq'), ('para ', 'pa '), ('quiero', 'kiero'), ('hoy', 'oy'), ('hago', 'ago'), ('gym', 'gimnasio'), ('estoy', 'toy'), ('estoy', 'stoy'), ('tambien', 'tb'), ('entreno', 'entrno'), ('ejercicio', 'ejersicio'), ('rutina', 'rutna'), ('cuanto', 'cuanto'), ('tengo', 'tngo'), ('cuesta', 'cuesta'), ('racha', 'raxa'), ('mucho', 'muxo'), ('serie', 'seriee')]


def plain(s):
    s = unicodedata.normalize('NFD', s.lower())
    s = ''.join(c for c in s if unicodedata.category(c) != 'Mn')
    return re.sub(r'[^a-z0-9]+', ' ', s).strip()


def squash(s):
    """Letras repetidas de más («holaaaa») y abreviaturas comunes, igual que en la app."""
    s = re.sub(r'(.)\1{2,}', r'\1', plain(s))
    return ' '.join(FIX.get(w, w) for w in s.split())


FIX = dict(q='que', k='que', ke='que', qe='que', xq='por que', pq='por que', x='por', pa='para', kiero='quiero', qiero='quiero', oy='hoy', toy='estoy', stoy='estoy', tb='tambien',
           gimnasio='gym', gimnacio='gym', gim='gym', raxa='racha', muxo='mucho', toka='toca', d='de', cmo='como', kmo='como', aser='hacer', ago='hago', wena='buena', wenas='buenas')


def h(s):
    """FNV-1a de 32 bits sobre ASCII."""
    v = 0x811c9dc5
    for b in s.encode('ascii'):
        v = ((v ^ b) * 0x01000193) & 0xffffffff
    return v % BUCKETS


def concepts(path=None):
    exact, start = {}, []
    for line in (path or HERE / 'conceptos.txt').read_text(encoding='utf-8').splitlines():
        if not line.strip() or line.startswith('#'):
            continue
        k, v = line.split(':', 1)
        for w in v.split():
            w = w.rstrip('_')
            if w.endswith('*'):
                start.append((w[:-1], k))
            else:
                exact.setdefault(w, []).append(k)
    return exact, start


EXACT, START = concepts()


def meanings(w):
    return sorted(set(EXACT.get(w, [])) | {k for p, k in START if w.startswith(p)})


def features(s):
    words = squash(s).split()
    out = set()
    seen = []
    for w in words:
        m = meanings(w)
        seen += [x for x in m if x not in seen]
    seen.sort()
    for i, a in enumerate(seen):
        out.add('m' + a)
        for b in seen[i + 1:]:
            out.add('p' + a + ' ' + b)
    first = [(meanings(w) or [w])[0] for w in words]
    for a, b in zip(first, first[1:]):
        out.add('o' + a + ' ' + b)
    for w in words:
        out.add('w' + w)
        t = '<' + w + '>'
        for n in (3, 4, 5):
            for i in range(len(t) - n + 1):
                out.add('c' + t[i:i + n])
    seq = ['<'] + words + ['>']
    for a, b in zip(seq, seq[1:]):
        out.add('b' + a + ' ' + b)
    for a, b, c in zip(seq, seq[1:], seq[2:]):
        out.add('t' + a + ' ' + b + ' ' + c)
    return sorted({h(x) for x in out})


def load(path):
    data = []
    for line in pathlib.Path(path).read_text(encoding='utf-8').splitlines():
        if not line.strip() or line.startswith('#'):
            continue
        k, v = line.split(':', 1)
        data += [(k.strip(), p.strip()) for p in v.strip().split('|') if p.strip()]
    return data


def fill(t):
    return re.sub(r'\{(\w+)\}', lambda m: rnd.choice(SLOTS[m.group(1)]), t)


def noisy(s):
    r = rnd.random()
    if r < .35:
        return s
    s = plain(s)
    if rnd.random() < .35:
        a, b = rnd.choice(ABBR)
        s = s.replace(a, b, 1)
    if rnd.random() < .3 and len(s) > 6:
        i = rnd.randrange(1, len(s) - 1)
        k = rnd.random()
        s = s[:i] + s[i + 1:] if k < .4 else s[:i] + s[i] + s[i:] if k < .7 else s[:i] + s[i + 1] + s[i] + s[i + 2:]
    return s


def matrix(rows):
    from scipy.sparse import csr_matrix
    ind, ptr = [], [0]
    val = []
    for s in rows:
        f = features(s)
        ind += f
        val += [1 / max(1, len(f)) ** .5] * len(f)
        ptr.append(len(ind))
    return csr_matrix((val, ind, ptr), shape=(len(rows), BUCKETS), dtype=np.float32)


def build(seeds, per=170):
    by = {}
    for k, p in seeds:
        by.setdefault(k, []).append(p)
    X, y = [], []
    for k, ps in by.items():
        n = max(per, len(ps) * 7)
        pool = [fill(p) for p in ps] + [None] * 0
        while len(pool) < n:
            p = fill(rnd.choice(ps))
            pool.append(noisy(rnd.choice(PRE) + p + rnd.choice(POST)) if k not in ('GREETING', 'THANKS') else noisy(p))
        X += pool
        y += [k] * len(pool)
    return X, y


def train(seeds, c=30.0):
    X, y = build(seeds)
    m = LogisticRegression(C=c, max_iter=400, class_weight='balanced')
    m.fit(matrix(X), y)
    return m, len(X)


def export(m, path):
    """Pesos en enteros de 8 bits: una escala por tema. Formato: 'PUDO', versión, temas, casilleros."""
    W = m.coef_.astype(np.float32)
    path.parent.mkdir(parents=True, exist_ok=True)
    with open(path, 'wb') as f:
        f.write(b'PUDO' + struct.pack('>iii', 1, len(m.classes_), BUCKETS))
        for i, k in enumerate(m.classes_):
            scale = float(np.abs(W[i]).max() / 127)
            name = k.encode()
            f.write(struct.pack('>B', len(name)) + name + struct.pack('>ff', float(m.intercept_[i]), scale))
            f.write(np.clip(np.round(W[i] / scale), -127, 127).astype(np.int8).tobytes())


if __name__ == '__main__':
    seeds = load(HERE / 'frases.txt')
    model, n = train(seeds)
    export(model, OUT)
    print(f'{len(seeds)} frases base, {n} con variaciones, {len(model.classes_)} temas, {OUT.stat().st_size / 1024:.0f} KB')
