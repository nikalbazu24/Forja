"""Arma el catálogo de comidas de la app y el del servidor desde un solo archivo (tools/foods.txt y la lista base)."""
import re,json,unicodedata
def plain(s): return ''.join(c for c in unicodedata.normalize('NFD',s.lower()) if unicodedata.category(c)!='Mn').strip()
rows=[]; seen={}
def add(name,group,level,u,us,g,k,p,c,f,v,count,al):
    key=plain(name)
    if key in seen: raise SystemExit(f'repetido: {name}')
    seen[key]=1; rows.append([name,group,level,u,us,g,k,p,c,f,v,count,al])
r1=lambda x:round(x,1)
for l in open('tools/foods_base.tsv').read().splitlines():
    n,g,lv,u,us,gr,k,p,c,f,v,ct,al=l.split('\t'); add(n,g,int(lv),u,us,float(gr),float(k),float(p),float(c),float(f),float(v),float(ct),al)
group='';level=1
for l in open('tools/foods.txt').read().splitlines():
    if not l.strip() or l.startswith('#'): continue
    if l.startswith('=='): m=re.match(r'== (.+) (\d)$',l); group,level=m[1],int(m[2]); continue
    lv=level; m=re.search(r'!(\d)$',l)
    if m: lv=int(m[1]); l=l[:m.start()]
    a=[x.strip() for x in l.split('|')]; a=[x for x in a]
    name=a[0]; u,us=[x.strip() for x in a[1].split(',')]; gr=float(a[2]); p,c,f=[float(x)*gr/100 for x in a[3].split(',')]
    rest=a[4:]; v='v' in rest; al=', '.join(x for x in rest if x and x!='v')
    al=', '.join(x for x in (y.strip() for y in al.split(',')) if x and plain(x) not in (plain(name),))
    add(name,group,lv,u,us,gr,round(4*p+4*c+9*f),r1(p),r1(c),r1(f),r1(gr/80) if v else 0,1,al)
names=set(seen); used={}
for r in rows:
    keep=[]
    for x in filter(None,(y.strip() for y in r[12].split(','))):
        k=plain(x)
        if k in names or k in used: continue
        used[k]=1; keep.append(x)
    r[12]=', '.join(keep)
fmt=lambda x:str(int(x)) if isinstance(x,float) and x==int(x) else str(x)
open('app/src/main/resources/foods.tsv','w').write('\n'.join('\t'.join(fmt(x) for x in r) for r in rows)+'\n')
open('supabase/functions/food/catalog.ts','w').write('// Generado por tools/foods.py. No editar a mano.\n// nombre, nivel, unidad, plural, gramos, kcal, proteína, carbohidratos, grasa, verdura, otros nombres\nexport const CATALOG: [string, number, string, string, number, number, number, number, number, number, string][] = '+json.dumps([[r[0],r[2],r[3],r[4],r[5],r[6],r[7],r[8],r[9],r[10],r[12]] for r in rows],ensure_ascii=False,separators=(',',':'))+';\n')
print(len(rows),{i:sum(r[2]==i for r in rows) for i in (1,2,3)}, sum(r[12].count(',')+1 for r in rows if r[12]),'alias')
