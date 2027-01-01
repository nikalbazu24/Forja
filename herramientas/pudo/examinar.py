"""Examina el modelo con frases que no vio:  python3 examinar.py archivo   (mismo formato que frases.txt)."""
import sys
import numpy as np
import entrenar as e
seeds = e.load(e.HERE / 'frases.txt'); known = {e.squash(e.fill(p)) for _ in range(30) for _, p in seeds}
e.rnd.seed(7); m, _ = e.train(seeds)
for path in sys.argv[1:]:
    ex = e.load(path); new = [(k, p) for k, p in ex if e.squash(p) not in known]
    P = m.predict_proba(e.matrix([p for _, p in new])); o = np.argsort(-P, 1); ok = top3 = said = right = 0; bad = []
    for i, (k, p) in enumerate(new):
        a, b = P[i, o[i, 0]], P[i, o[i, 1]]; g = str(m.classes_[o[i, 0]]); sure = a >= .45 or (a >= .3 and a >= 2 * b)
        ok += g == k; top3 += k in m.classes_[o[i, :3]]; said += sure; right += sure and g == k
        if g != k: bad.append(f'{k}->{g} {a:.2f}{"" if sure else " (pregunta)"}: {p}')
    n = len(new); print(f'{path}: {len(ex)} frases, {n} nuevas; acierto {ok / n:.3f}, entre 3 {top3 / n:.3f}; responde {said / n:.3f}, ahí acierta {right / max(1, said):.3f}'); print('\n'.join(bad))
