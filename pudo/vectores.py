import re, sys, numpy as np, unicodedata, random
sys.path.insert(0, 'pudo'); import entrenar as e
from sentence_transformers import SentenceTransformer
from wordfreq import top_n_list
from sklearn.linear_model import LogisticRegression
from sklearn.decomposition import PCA
seeds = e.load('pudo/frases.txt'); e.rnd.seed(3); X = [e.fill(p) for _, p in seeds]; y = np.array([k for k, _ in seeds])
words = {}
for w in top_n_list('es', 60000):
    p = e.plain(w)
    if p and ' ' not in p and p.isalpha() and p not in words: words[p] = w
for s in X + [x for v in e.SLOTS.values() for x in v]:
    for w in re.findall(r'\w+', s.lower()):
        p = e.plain(w)
        if p and ' ' not in p: words[p] = w if p not in words else words[p]
keys = list(words)[:45000]; print('palabras', len(keys))
best = None
for name in ('sentence-transformers/paraphrase-multilingual-MiniLM-L12-v2', 'sentence-transformers/distiluse-base-multilingual-cased-v2'):
    m = SentenceTransformer(name)
    S = m.encode(X, normalize_embeddings=True, batch_size=128); W = m.encode([words[k] for k in keys], normalize_embeddings=True, batch_size=256)
    idx = list(range(len(X))); random.Random(1).shuffle(idx); pos = {k: i for i, k in enumerate(keys)}
    bag = np.zeros((len(X), W.shape[1]), np.float32)
    for i, s in enumerate(X):
        v = [W[pos[w]] for w in e.squash(s).split() if w in pos]
        if v: bag[i] = np.mean(v, 0); bag[i] /= np.linalg.norm(bag[i]) + 1e-9
    for lab, F in (('frase completa', S), ('promedio de palabras', bag)):
        ok = top3 = 0
        for f in range(5):
            te = idx[f::5]; tr = [i for j, i in enumerate(idx) if j % 5 != f]
            lr = LogisticRegression(C=20, max_iter=2000, class_weight='balanced').fit(F[tr], y[tr]); P = lr.predict_proba(F[te]); o = np.argsort(-P, 1)
            ok += (lr.classes_[o[:, 0]] == y[te]).sum(); top3 += sum(y[t] in lr.classes_[o[j, :3]] for j, t in enumerate(te))
        print(name, lab, round(ok / len(X), 3), round(top3 / len(X), 3), flush=True)
    short = 'minilm' if 'MiniLM' in name else 'distiluse'
    p = PCA(128).fit(W); R = p.transform(W); R /= np.abs(R).max(0); print('varianza', p.explained_variance_ratio_.sum())
    np.savez_compressed(f'pudo/palabras_{short}.npz', keys=np.array(keys), v=np.round(R * 127).astype(np.int8), var=p.explained_variance_ratio_.astype(np.float32), esc=np.abs(p.transform(W)).max(0).astype(np.float32))
