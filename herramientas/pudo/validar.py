"""Validación cruzada sobre frases.txt: cada frase se examina con un modelo que no la vio. No mira examen.txt."""
import collections, random, sys
import numpy as np
import entrenar as e


def run(show=0):
    s = e.load(e.HERE / 'frases.txt'); random.Random(1).shuffle(s)
    ok = top3 = n = said = right = 0; bad = []
    for f in range(5):
        te = s[f::5]; tr = [x for i, x in enumerate(s) if i % 5 != f]
        e.rnd.seed(7); m, _ = e.train(tr)
        X = [e.fill(p) for _, p in te]; P = m.predict_proba(e.matrix(X)); o = np.argsort(-P, 1)
        for i, (k, _) in enumerate(te):
            a, b = P[i, o[i, 0]], P[i, o[i, 1]]; g = str(m.classes_[o[i, 0]]); n += 1; ok += g == k; top3 += k in m.classes_[o[i, :3]]
            if a >= .45 or (a >= .3 and a >= 2 * b): said += 1; right += g == k
            if g != k: bad.append((round(float(a), 2), k, g, X[i]))
    print(f'{n} frases: acierto {ok / n:.3f}, entre los 3 primeros {top3 / n:.3f}; responde {said / n:.3f} y ahí acierta {right / said:.3f}')
    for b in sorted(bad, reverse=True)[:show]: print(*b)


if __name__ == '__main__':
    run(int(sys.argv[1]) if len(sys.argv) > 1 else 0)
