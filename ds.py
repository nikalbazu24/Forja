import sys,json,time
def vi(n):
    o=b''
    while True:
        b=n&127; n>>=7; o+=bytes([b|(128 if n else 0)])
        if not n: return o
def f(n,w,b): return vi(n<<3|w)+(vi(len(b))+b if w==2 else b)
class L(int): pass
def val(v): return f(4,0,vi(v)) if isinstance(v,L) else f(1,0,vi(int(v))) if isinstance(v,bool) else f(3,0,vi(v)) if isinstance(v,int) else f(5,2,v.encode())
p={'onboarded':True,'intro_on':False,'tour_done':True,'news_seen':9,'pudo_met':True,'theme_mode':'DARK','mood_asked':L(int(time.time()//86400)),'color_pick':'{"id":"turquesa"}',
 'profile':json.dumps({'name':'Prueba','level':'INTERMEDIATE','equipment':['GYM'],'trainingDays':[1,2,3,4,5,6,7],'daysPerWeek':6})}
open(sys.argv[1],'wb').write(b''.join(f(1,2,f(1,2,k.encode())+f(2,2,val(v))) for k,v in p.items()))
