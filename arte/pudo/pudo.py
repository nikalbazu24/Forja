import sys; from kit import *
FUR,DEEP,RIM,CREAM,HOOF='#DB7A3E','#AE5628','#97451F','#FFEFD3','#3A1A10'
B=dict(eye='abierto',look=(0,.03),lid=0,low=0,lida=0,brow=(8,.02),mouth='abierta',ear=(0,0),lean=0,sit=0,fire=1.1)
hip=[(.26,0,.80,.12),(.47,.0,.64,.105),(.375,-.16,.48,.105)]
POSE={
 'listo':dict(B,head=dict(ry=-8,rz=5,rx=1),low=.09,ear=(2,-8),lean=.05,L=hip,D=[(.26,0,.83,.12),(.52,-.03,.80,.105),(.70,-.12,1.02,.11)]),
 'fuerte':dict(B,head=dict(ry=6,rz=4,rx=3),lid=.12,lida=12,brow=(-15,-.015),mouth='apretada',ear=(10,4),lean=-.05,L=hip,D=[(.27,0,.84,.13),(.66,-.05,.72,.14),(.90,-.18,1.02,.112)],db=(.88,-.20,1.09,-8),nowrist=0,fire=1.6),
 'orgullo':dict(B,head=dict(ry=6,rz=-3,rx=-6),eye='feliz',brow=(8,.035),ear=(-16,-16),lean=0,L=[(.26,0,.84,.12),(.56,-.02,.94,.105),(.78,-.07,1.24,.11)],D=[(.26,0,.84,.12),(.56,-.02,.94,.105),(.80,-.07,1.22,.11)],fire=2.1),
 'ojo':dict(B,head=dict(ry=4,rz=9,rx=8),look=(.14,-.20),low=.05,lid=.06,brow=(4,.03,14,-.01),mouth='lado',ear=(8,-6),lean=.03,L=hip,D=[(.27,0,.82,.12),(.46,-.20,.66,.105),(.10,-.47,.80,.11)],watch=(1,.52),nowrist=1),
 'pena':dict(B,sit=1,nowrist=1,head=dict(ry=7,rz=7,rx=10),look=(.05,.13),lid=.16,lida=-17,brow=(25,.0),mouth='pena',ear=(48,54),L=[(.25,0,.80,.115),(.40,-.08,.60,.10),(.26,-.36,.50,.105)],D=[(.25,0,.80,.115),(.40,-.08,.60,.10),(.10,-.40,.47,.105)],fire=0),
 'sueno':dict(B,sit=1,nowrist=1,head=dict(ry=16,rz=6,rx=10),eye='dormido',brow=(7,-.02),mouth='o',ear=(32,20),L=[(.26,0,.80,.12),(.42,-.10,.60,.105),(.25,-.37,.50,.105)],D=[(.26,0,.80,.12),(.42,-.10,.60,.105),(.15,-.40,.56,.105)],fire=.5),
 'comida':dict(B,head=dict(ry=-5,rz=7,rx=5),look=(.22,-.16),low=.10,brow=(8,.035),mouth='sonrisa',ear=(-4,-10),lean=.03,L=hip,D=[(.27,0,.82,.12),(.55,-.10,.70,.105),(.52,-.40,.94,.11)],apple=(.50,-.50,1.09)),
 'cuidado':dict(B,head=dict(ry=9,rz=3,rx=5),look=(.0,.06),low=.04,lid=.05,lida=-8,brow=(16,.02),mouth='sonrisa',ear=(18,14),lean=-.02,L=[(.26,0,.80,.12),(.47,-.12,.62,.105),(.17,-.44,.62,.105)],D=[(.26,0,.80,.12),(.47,-.12,.62,.105),(.17,-.44,.62,.105)],patch=(-.40,1.77),heart=(0,-.52,.72,1.15)),
}
def mir(s,pts): return [(s*x,y,z,r) for x,y,z,r in pts]
def props(P,M,T,face,bend,off,A):
    if P.get('apple'):
        x,y,z=P['apple']; m=mat('manzana',None,.28,coat=.6,sss=.1)
        def ap(p): q=np.sqrt(p[...,0]**2+p[...,1]**2); d=np.sqrt((q-.075)**2+(p[...,2]*.98)**2)-.125; d=smin(d,ell(p,(0,0,-.03),(.15,.15,.14)),.05); return d
        W=Matrix.Translation(Vector((x,y,z)))@Euler((math.radians(12),math.radians(14),0)).to_matrix().to_4x4()
        def bite(p):
            d=ap(p)
            for c in((.17,-.10,.06),(.20,-.12,-.03),(.13,-.14,.10)): d=smax(d,-(np.linalg.norm(p-np.array(c,F),axis=-1)-.062),.008)
            return d
        inn=lambda v:-(ap(v)+.012)
        mesh(bite,(-.25,-.25,-.2),(.25,.25,.22),.006,'manzana',m,paint('#D8281F',[(lambda v:ap(v)+.010,'#FFF2C9',.004),(lambda v:ell(v,(0,0,.15),(.07,.07,.05)),'#B6C04A',.03)])).matrix_world=W
        mesh(lambda p:tube(p,[(0,0,.07,.014),(.01,0,.15,.012),(.04,0,.20,.015)]),(-.1,-.1,0),(.15,.1,.28),.006,'palo',mat('palo','#5B3A1E',.8)).matrix_world=W
        mesh(lambda p:ell(p,(-.075,0,.17),(.085,.02,.042),R(0,25,0)),(-.25,-.1,.05),(.1,.1,.3),.005,'hoja',mat('hoja','#57A04A',.5,coat=.2)).matrix_world=W
    if P.get('watch'):
        s,t=P['watch']; k,e=[np.array((s*a[0],a[1],a[2]),F) for a in A[s][-2:]]; D=((e-k)/np.linalg.norm(e-k)).astype(F); c=k+(e-k)*t; rr=.118
        up=np.array(P.get('wup',(0,-1,.25)),F); up-=(up@D)*D; up/=np.linalg.norm(up); W=Matrix.Translation(Vector(off.tolist())); g=mat('correa','#26262C',.5); f=c+up*(rr+.018)
        mesh(lambda p:smax(np.linalg.norm((p-c)-((p-c)@D)[...,None]*D,axis=-1)-(rr+.018),np.abs((p-c)@D)-.04,.02),c-.25,c+.25,.008,'correa',g).matrix_world=W
        rad=lambda p:np.linalg.norm((p-f)-((p-f)@up)[...,None]*up,axis=-1)
        mesh(lambda p:smax(rad(p)-.118,np.abs((p-f)@up)-.026,.015),f-.18,f+.18,.006,'caja',mat('caja','#D2D5DC',.22,metal=1)).matrix_world=W
        f2=f+up*.022; zz=np.cross(D,up).astype(F)
        def dial(v): 
            q=v-f2; a=q@D; b=q@zz; h1=np.maximum(np.abs(b)-.010,np.maximum(-a-.005,a-.055)); h2=np.maximum(np.abs(a)-.009,np.maximum(-b-.005,b-.080)); return np.minimum(h1,h2)
        mesh(lambda p:smax(rad(p)-.096,np.abs((p-f2)@up)-.010,.004),f2-.12,f2+.12,.004,'esfera',mat('esfera',None,.3,coat=.8),paint('#FFFFFF',[(dial,'#E0432A',.002)])).matrix_world=W
    def patch(c,W,rz,rx=0,k=1):
        base=mat('parche',None,.75,sheen=.2); R0=R(rx,rz,0)
        o=mesh(lambda p:smax(ell(p,(0,0,0),(.17*k,.5,.06*k)),np.abs(p[...,1])-.014,.012) if 0 else smax(np.maximum(np.sqrt(np.maximum(np.abs(p[...,0])-.085*k,0)**2+p[...,2]**2)-.052*k,-9),np.abs(p[...,1]+.35*p[...,0]**2*-1)-.016,.014),(-.2,-.08,-.1),(.2,.08,.1),.005,'curita',base,paint('#F3CFA2',[(lambda v:np.maximum(np.abs(v[:,0])-.045*k,np.abs(v[:,2])-.040*k),'#FFF0DA',.004)]))
        o.matrix_world=W@Matrix.Translation(Vector(c))@Matrix(R0.tolist()).to_4x4()
    if P.get('patch'):
        x,z=P['patch']; y=front(face)(x,z); patch((x,y-.03,z),M,-28,0,.95)
    if P.get('heart'):
        x,y,z,sc=P['heart']; m=mat('corazon','#E8402E',.3,coat=.6,sss=.15)
        def he(p): return smin(cone(p,(.0,0,-.13),(.072,0,.05),.022,.088),cone(p,(.0,0,-.13),(-.072,0,.05),.022,.088),.035)
        o=mesh(he,(-.25,-.15,-.22),(.25,.15,.22),.006,'corazon',m); o.matrix_world=Matrix.Translation(Vector((x,y,z)))@Euler((0,math.radians(8),0)).to_matrix().to_4x4()@Matrix.Scale(sc,4)
def pudo(P,hair=1,h=.0125,nh=230000):
    dz=-.17 if P['sit'] else 0; off=np.array((0,0,dz),F); hd=dict(P['head']); mv=hd.pop('mv',(0,0,0)); ln=P['lean']
    T=Tr((0,.02,1.02),mv=(mv[0]+ln,mv[1],mv[2]+dz),**hd); M=T.mat(); MC=(0,-.655,1.225); mw,mh=.185,.145
    def bend(p): q=p-off; q=q.copy(); q[...,0]-=ln*(np.clip(q[...,2],0,1.1)/1.1)**1.6; return q
    A={-1:P['L'],1:P['D']}
    skull=lambda p:smin(ell(p,(0,.03,1.60),(.595,.53,.50)),ell(p,(0,.05,1.78),(.47,.45,.39)),.12)
    def face(p):
        d=smin(skull(p),ell(p,(0,-.09,1.36),(.575,.45,.325)),.18); return smin(d,ell(p,(0,-.44,1.305),(.285,.25,.18)),.13)
    def earf(s): e=P['ear'][0 if s<0 else 1]; return R(0,s*(60+e),0)@R(0,0,s*-22),np.array((s*.50,.09,1.75),F)
    def earsd(p,s):
        rot,b=earf(s); d=ell(p,b+rot@np.array((0,0,.31),F),(.195,.085,.37),rot); d=smin(d,cone(p,b+rot@np.array((0,0,.45),F),b+rot@np.array((0,.01,.70),F),.11,.035),.10)
        return smax(d,-ell(p,b+rot@np.array((0,-.095,.33),F),(.13,.078,.30),rot),.05)
    def headf(p):
        d=face(p)
        for s in(-1,1): d=smin(d,earsd(p,s),.09)
        return mouth_cut(d,p,P,MC,mw,mh)
    def hand(s):
        k,e=[np.array((s*a[0],a[1],a[2]),F) for a in A[s][-2:]]; D=(e-k)/np.linalg.norm(e-k); u=np.cross(D,np.array((0,1,0),F)); u/=np.linalg.norm(u); return e,D,u.astype(F),A[s][-1][3]
    def hoofd(q,s):
        e,D,u,r=hand(s); w=q-e; a=w@D; x=w@u; c=np.linalg.norm(w-a[...,None]*D,axis=-1)
        d=smin(np.linalg.norm(w-(D*.035+u*.045).astype(F),axis=-1)-r*.86,np.linalg.norm(w-(D*.035-u*.045).astype(F),axis=-1)-r*.86,.05)
        return smax(d,-smax(np.abs(x)-.010,-(a-.045),.02),.035)
    def bodyf(p):
        q=bend(p); d=ell(q,(0,.03,.62),(.315,.285,.42)); d=smin(d,ell(q,(0,.0,.42),(.365,.335,.28)),.13); d=smin(d,cone(q,(0,.02,.9),(0,.02,1.15),.2,.25),.12)
        d=legs(d,p,P)
        for s in(-1,1): d=smin(d,tube(q,mir(s,A[s])),.07); d=smin(d,hoofd(q,s),.02)
        d=smin(d,tube(q,[(0,.28,.46,.10),(0,.44,.56,.10),(0,.50,.70,.05)]),.06)
        if not P['sit']:
            for s in(-1,1): d=smax(d,-smax(smax(np.abs(p[...,0]-s*.19)-.010,p[...,1]+.13,.02),p[...,2]-.15,.02),.035)
        return smax(d,-p[...,2],.02)
    full=lambda p:smin(headf(T.inv(p)),bodyf(p),.07)
    H=lambda f:(lambda v:f(T.inv(v)))
    def hoofmask(v):
        q=bend(v); d=np.min([np.maximum(-((q-hand(s)[0])@hand(s)[1])-.035,hoofd(q,s)-.012) for s in(-1,1)],0)
        for s in(-1,1): d=np.minimum(d,smax(v[:,1]+.60,ell(v,(s*.24,-.66,.17),(.3,.25,.3)),.01) if P['sit'] else v[:,2]-.115)
        return d
    lay=[(lambda v:np.where(v[:,2]<1.0,v[:,2]-.26,1) if not P['sit'] else np.ones(len(v),F),DEEP,.14),
         (lambda v:ell(bend(v),(0,-.36,.58),(.235,.22,.35)),CREAM,.03),(lambda v:ell(bend(v),(0,.50,.66),(.2,.14,.2)),CREAM,.05),
         (H(lambda v:smin(ell(v,(0,-.60,1.275),(.335,.30,.19)),ell(v,(0,-.40,1.12),(.39,.36,.14)),.1)),CREAM,.028),
         (H(lambda v:ell(v,(0,.0,2.16),(.30,.55,.30))),DEEP,.10)]
    for s in(-1,1):
        rot,b=earf(s); c=b+rot@np.array((0,-.085,.34),F)
        if P['eye']=='abierto': lay.append((H(lambda v,s=s:ell(v,(s*.245,-.45,1.565),(.212,.3,.232))),RIM,.025))
        lay+=[(H(lambda v,c=c,rot=rot:ell(v,c,(.118,.08,.28),rot)),'#F4AA8C',.03),
              (H(lambda v,rot=rot,b=b:ell(v,b+rot@np.array((0,0,.74),F),(.12,.12,.14),rot)),DEEP,.05),(H(lambda v,s=s:ell(v,(s*.425,-.36,1.33),(.105,.16,.07))),'#F07A4C',.08)]
    mask=[(hoofmask,HOOF,.006)]
    if P['mouth']=='abierta': mask.append((H(lambda v:cav(v,MC,mw+.008,mh+.008)),'#5E1517',.005))
    col=paint(FUR,lay+mask); skin=mat('piel',None,.6,sheen=.15,sss=.08)
    o=mesh(full,(-1.35,-1.05,-.02),(1.35,.72,2.4),h,'cuerpo',skin,col)
    ex,ez,er=.24,1.565,.195; yf=front(face); depth=.10; ec=[np.array((s*ex,yf(s*ex,ez)+depth,ez),F) for s in(-1,1)]
    band_sl=lambda p:p[...,2]-1.955+.09*p[...,1]
    if hair:
        me=o.data; n=len(me.polygons); idx=np.empty(n*3,np.int64); me.loops.foreach_get('vertex_index',idx) if len(me.loops)==n*3 else None
        V=np.empty(len(me.vertices)*3,F); me.vertices.foreach_get('co',V); V=V.reshape(-1,3); I=idx.reshape(-1,3)
        a,b,c=V[I[:,0]],V[I[:,1]],V[I[:,2]]; ar=np.linalg.norm(np.cross(b-a,c-a),axis=1); r=np.random.RandomState(1); f=r.choice(n,nh,p=ar/ar.sum()); u,w=r.rand(2,nh).astype(F); m=u+w>1; u[m]=1-u[m]; w[m]=1-w[m]
        X=a[f]+u[:,None]*(b[f]-a[f])+w[:,None]*(c[f]-a[f])
        def grad(fn,X,e=.012): G=np.stack([fn(X+np.eye(3,dtype=F)[i]*e)-fn(X-np.eye(3,dtype=F)[i]*e) for i in range(3)],-1); return G/(np.linalg.norm(G,axis=1,keepdims=True)+1e-6)
        N=grad(full,X); XH=T.inv(X); hdm=headf(XH)<bodyf(X)
        L=np.where(hdm,.040,.044)*r.uniform(.7,1.2,nh)
        # peinado: en la cabeza nace del hocico hacia atrás; en el cuerpo cae
        fl=XH-np.array((0,-.75,1.36),F); fl=fl@T.m.T; fl=np.where(hdm[:,None],fl,np.array((0,.15,-1),F)); fl/=np.linalg.norm(fl,axis=1,keepdims=True)
        fl-=(fl*N).sum(1,keepdims=True)*N; fl/=np.linalg.norm(fl,axis=1,keepdims=True)+.05
        fl+=np.stack([noise3(X,9,i) for i in(1,2,3)],-1)*.55
        mz=np.linalg.norm((XH-np.array((0,-.62,1.28),F))/np.array((.34,.3,.24),F),axis=1); L*=np.clip(.35+(mz-.8)*.9,.35,1)
        for s in(-1,1):
            rot,bb=earf(s); inn=ell(XH,bb+rot@np.array((0,-.085,.34),F),(.12,.09,.29),rot); L*=np.where(inn<0,.5,1)
        ch=ell(bend(X),(0,-.33,.93),(.17,.2,.14)); L*=np.where(ch<0,1.7,1)
        ok=(hoofmask(X)>.004)&((cav(XH,MC,mw+.012,mh+.012)>0) if P['mouth']=='abierta' else True)
        for c0 in ec: ok&=ell(XH,c0,(er*1.0,er*.9,er*1.16))>(-1 if P['eye']!='abierto' else .004)
        ok&=~((np.abs(band_sl(XH))<.075)&(face(XH)<.02)&hdm)
        X,N,fl,L,XC=X[ok],N[ok],fl[ok],L[ok],col(X[ok]); k=len(X); XC*=r.uniform(.84,1.14,(k,1))
        p1=X+(N*.62+fl*.55)*L[:,None]*.5; p2=p1+(N*.18+fl*.95)*L[:,None]*.55; pts=np.stack([X-N*.004,p1,p2],1).reshape(-1,3).astype(F)
        hc=bpy.data.hair_curves.new('pelo'); hc.add_curves([3]*k); hc.attributes['position'].data.foreach_set('vector',pts.ravel())
        ra=hc.attributes.get('radius') or hc.attributes.new('radius','FLOAT','POINT'); ra.data.foreach_set('value',np.tile(np.array([.0034,.0026,.0006],F),k))
        ca=hc.attributes.new('tinte','FLOAT_COLOR','CURVE'); ca.data.foreach_set('color',np.c_[np.clip(XC,0,1),np.ones(k)].astype(F).ravel())
        ho=bpy.data.objects.new('pelo',hc); bpy.context.collection.objects.link(ho)
        hm=mat('pelo','#FFFFFF',.55,sheen=.1); nt=hm.node_tree; at=nt.nodes.new('ShaderNodeAttribute'); at.attribute_name='tinte'; nt.links.new(at.outputs['Color'],nt.nodes['Principled BSDF'].inputs['Base Color']); hc.materials.append(hm)
    blk=mat('n','#1A0B09',.22,coat=1)
    mesh(lambda p:smin(ell(p,(0,-.70,1.395),(.112,.064,.054)),ell(p,(0,-.705,1.355),(.058,.05,.05)),.05),(-.2,-.85,1.25),(.2,-.55,1.5),.006,'nariz',blk).matrix_world=M
    mouth(P,face,M,MC,mw,mh)
    fur=mat('parp',None,.7,sheen=.2); eyes(P,face,M,ex,ez,er,DEEP,'#3E180B',iris=('#2A0F08','#C9692A'),furmat=fur,browz=.255,depth=depth)
    if P['eye']=='abierto':   # línea superior del ojo, da mirada
        lin=mat('linea','#2B120B',.6)
        for s,c0 in zip((-1,1),ec):
            q=[]
            for t,rr in((8,.004),(35,.013),(65,.019),(95,.021),(125,.019),(152,.012),(176,.004)):
                t=math.radians(t if s>0 else 180-t); best=.75
                for f_ in np.linspace(.6,1,21):
                    x=c0[0]+er*f_*math.cos(t); z=c0[2]+er*1.12*f_*math.sin(t)
                    if c0[1]-er*.84*math.sqrt(max(0,1-f_*f_))<yf(x,z): best=f_
                z0=c0[2]+er*1.12*(best+.015)*math.sin(t); 
                if P['lid']: z0=min(z0,c0[2]+er*1.12*(1-2*P['lid'])+.02+math.tan(math.radians(P['lida']))*s*er*best*math.cos(t))
                q.append((c0[0]+er*(best+.015)*math.cos(t),z0,rr))
            on(face,q,'linea',lin,M,.030 if P['lid'] else .012)
    tow=mat('toalla',None,.95,sheen=.5,bump=.9,bs=55); red='#E0432A'
    mesh(lambda p:smax(smax(face(p)-.045,-(face(p)+.03),.02),np.abs(band_sl(p))-.064,.04),(-.75,-.7,1.7),(.75,.75,2.2),.009,'cintillo',tow,paint('#FFFBF3',[(lambda v:np.abs(band_sl(v))-.018,red,.005)])).matrix_world=M
    # muñequera
    s=1; k,e=[np.array((s*a[0],a[1],a[2]),F) for a in A[1][-2:]]; D=((e-k)/np.linalg.norm(e-k)).astype(F); c0=e-D*.105; Rr=A[1][-1][3]
    if not P.get('nowrist'):
        cb=bend(c0[None]+off)[0]; sh=2*c0-cb
        mesh(lambda p:smax(np.linalg.norm((p-sh)-((p-sh)@D)[...,None]*D,axis=-1)-(Rr+.020),np.abs((p-sh)@D)-.045,.035),sh-.25+off*0,sh+.25,.009,'muneq',tow,paint('#FFFBF3',[(lambda v:np.abs((v-sh)@D)-.013,red,.005)])).location=(0,0,dz)
    fire=P['fire']
    for s in(-1,1):
        main=[(s*.165,.05,2.05,.088),(s*.215,.06,2.21,.082),(s*.205,.075,2.37,.056),(s*.15,.08,2.51,.014)]; lick=[(s*.20,.055,2.16,.06),(s*.295,.06,2.27,.045),(s*.315,.065,2.38,.010)]
        def ac(v): t=np.clip((v[:,2:3]-2.12)/.32,0,1); t=t*t*(3-2*t); return np.where(t<.5,srgb('#C81E0A')+(srgb('#FF6A12')-srgb('#C81E0A'))*t*2,srgb('#FF6A12')+(srgb('#FFB21C')-srgb('#FF6A12'))*(t*2-1))
        m=mat('brasa',None if fire else '#5E5552',.35 if fire else .75,coat=.3 if fire else 0,sss=.3 if fire else 0,bump=0 if fire else .5,bs=20)
        ho=mesh(lambda p:smin(tube(p,main,8),tube(p,lick,8),.05),(min(0,s*.5),-.15,1.9),(max(0,s*.5),.25,2.6),.007,'cacho',m,ac); ho.matrix_world=M
        if fire: glow(m,'Col',.36*fire)
    if fire:
        d=bpy.data.lights.new('fuego','POINT'); d.energy=9*fire; d.color=(1,.42,.12); d.shadow_soft_size=.2; lo=bpy.data.objects.new('fuego',d); bpy.context.collection.objects.link(lo); lo.location=T.fwd(np.array((0,-.12,2.62),F)).tolist()
    global CTX
    CTX=dict(P=P,T=T,M=M,off=off,bend=bend,headf=headf,bodyf=bodyf,earsd=earsd,earf=earf,face=face,hoofd=hoofd,A=A,ec=ec,er=er)
    dumbbell(P); props(P,M,T,face,bend,off,A)
    return (ln*.6+.02,0,1.24),3.12
def noise3(v,sc,seed=0):
    r=np.random.RandomState(seed); o=np.zeros(v.shape[:-1],F)
    for i in range(7): k=r.normal(size=3)*sc; o+=np.sin(v@k.astype(F)+r.uniform(0,6.28))
    return o/7
HEAD=('nariz','lengua','ojo','brillo','b2','parpado','ceja','linea','arco','boca','dientes','cintillo','cacho','curita','pest')
ARM=('barra','disco','manzana','palo','hoja','muneq','correa','caja','esfera')
def halo(path):
    """La brasa alumbra: se saca aparte solo la llama y se difumina detrás."""
    from PIL import Image,ImageFilter
    sc=bpy.context.scene; ob=[o for o in sc.objects if o.type in('MESH','CURVES')]
    for o in ob: o.is_holdout=not o.name.startswith('cacho')
    s0=sc.cycles.samples; sc.cycles.samples=2; sc.render.filepath='/tmp/h_%s'%path.split('/')[-1]; bpy.ops.render.render(write_still=True); sc.cycles.samples=s0
    for o in ob: o.is_holdout=False
    im=Image.open(path).convert('RGBA'); a=Image.open(sc.render.filepath).convert('RGBA').split()[3]; k=im.width/600; f=min(1.25,CTX['P']['fire'])
    out=Image.new('RGBA',im.size,(255,120,30,0)); al=Image.new('L',im.size,0)
    from PIL import ImageChops
    for rad,g in((9,.75),(26,.95)): al=ImageChops.add(al,a.filter(ImageFilter.GaussianBlur(rad*k)).point(lambda v:int(min(255,v*g*f*.62))))
    out.putalpha(al.point(lambda v:min(150,v))); out.alpha_composite(im); out.save(path)
def build(p,out,res,samples,**k):
    reset(); t0=time.time(); t,sc=pudo(POSE[p],**k); print('armado',round(time.time()-t0,1)); studio(res,samples,t,9,-9,5,sc); render(out)
    if POSE[p]['fire']: halo(out)
def rotm(axis,deg,c):
    m=Matrix.Rotation(math.radians(deg),4,Vector(axis)); return Matrix.Translation(Vector(c))@m@Matrix.Translation(-Vector(c))
def anim(name,only=None,n=24,res=800,sm=14):
    """Mueve el mismo cuerpo (con su mismo pelo) en vez de rehacerlo: así no parpadea."""
    reset(); t,sc=pudo(POSE[name],h=.0125,nh=230000); studio(res,sm,t,9,-9,5,sc); S=bpy.context.scene; S.render.use_persistent_data=True; C=CTX; P,T,off=C['P'],C['T'],C['off']
    ob={o:o.matrix_world.copy() for o in S.objects if o.type=='MESH' and o.name!='cuerpo'}; body=S.objects['cuerpo']; hair=S.objects['pelo']
    V=np.empty(len(body.data.vertices)*3,F); body.data.vertices.foreach_get('co',V); V=V.reshape(-1,3); X=np.empty(len(hair.data.points)*3,F); hair.data.attributes['position'].data.foreach_get('vector',X); X=X.reshape(-1,3)
    bl=[]   # párpados de pestañeo
    if P['eye']=='abierto':
        for c in C['ec']:
            R3=(C['er']*1.05,C['er']*.90,C['er']*1.17); o=mesh(lambda p:ell(p,(0,0,0),R3),(-.27,)*3,(.27,)*3,.012,'pest',mat('pest',RIM,.8,sheen=.2)); o.matrix_world=C['M']@Matrix.Translation(Vector(c.tolist())); ob[o]=o.matrix_world.copy(); o.hide_render=True; bl.append(o)
            w=C['er']*.80; q=[(x*w,-R3[1]*math.sqrt(max(0,1-(x*w/R3[0])**2-(zz/R3[2])**2)),zz,rr) for x,zz,rr in((-1,-.005,.006),(-.6,-.055,.014),(0,-.082,.017),(.6,-.055,.014),(1,-.005,.006))]
            o=mesh(lambda p:tube(p,q,8),(-.27,)*3,(.27,)*3,.008,'pest',mat('pestl','#24120E',.6)); o.matrix_world=C['M']@Matrix.Translation(Vector(c.tolist())); ob[o]=o.matrix_world.copy(); o.hide_render=True; bl.append(o)
    sg=lambda x:np.clip(x,0,1)**2*(3-2*np.clip(x,0,1))
    def weights(X):
        q=C['bend'](X); xh=T.inv(X); dh,db=C['headf'](xh),C['bodyf'](X); wh=sg(.5+(db-dh)/.16); df=C['face'](xh); we=[wh*sg(.5+(df-C['earsd'](xh,s))/.14) for s in(-1,1)]; wa=[]
        for s in(-1,1):
            a=[np.array((s*u[0],u[1],u[2]),F) for u in C['A'][s]]; k,e=a[-2],a[-1]; D=(e-k)/np.linalg.norm(e-k); d=np.minimum(cone(q,k,e,.12,.12),C['hoofd'](q,s)); wa.append((1-wh)*sg((.05-d)/.05)*sg(((q-k)@D+.03)/.14))
        return wh,we,wa
    WV,WX=weights(V),weights(X); neck=T.fwd(np.array((0,.02,1.02),F)).tolist(); el=[(s*C['A'][s][-2][0]+P['lean']*.35,C['A'][s][-2][1],C['A'][s][-2][2]+off[2]) for s in(-1,1)]; eb=[T.fwd(C['earf'](s)[1]).tolist() for s in(-1,1)]
    ap=lambda m,p:p@np.array(m.to_3x3(),F).T+np.array(m.to_translation(),F)
    for i in ([only] if only is not None else range(n)):
        u=2*math.pi*i/n; s1,c1,s2=math.sin(u),math.cos(u),math.sin(2*u); hd=[0,0,0]; dz=0; ar=[0,0]; er=[0,0]; br=1+.010*s1; gz=0; sq=1; ax=(0,1,0); hs=1; blink=i in(n-6,n-5)
        if name=='listo': ar[1]=20*s2; hd=[1.2*c1,2.6*s1,2*s1]; er=[3*s2,-3*s2]
        elif name=='fuerte': k=.5-.5*c1; ar[1]=26*k; hd=[2.5*k,1.5*k,0]; er=[-5*k,5*k]; br=1+.014*k
        elif name=='orgullo': k=abs(math.sin(u)); gz=.11*k; sq=1+.035*(k-.45); ar=[-12*s2,12*s2]; hd=[-2*k,2.4*c1,0]; er=[9*(k-.5),-9*(k-.5)]
        elif name=='ojo': hd=[2.2*s2,1.5*s1,1.5*s1]; ar[1]=0; er=[4*s2,-3*s2]
        elif name=='pena': hd=[2.2*s1,1.0*s1,0]; er=[-3.5*s1,3.5*s1]; br=1+.014*s1
        elif name=='sueno': hd=[2.6*s1,1.6*s1,0]; br=1+.022*s1; er=[-2*s1,2*s1]
        elif name=='comida': hd=[2.4*s2,2*s1,2.5*s1]; ar[1]=-4+4*c1; er=[4*s2,-4*s2]
        elif name=='cuidado': hd=[1*s1,2.4*s1,0]; hs=1+.10*max(0,s2); er=[2*s1,-2*s1]
        mh=rotm((1,0,0),hd[0],neck)@rotm((0,1,0),hd[1],neck)@rotm((0,0,1),hd[2],neck); me_=[mh@rotm((0,1,0),er[j],eb[j]) for j in(0,1)]; ma=[rotm(ax,ar[j],el[j]) for j in(0,1)]
        cz=.62+off[2]; G=Matrix.Translation((0,0,gz))@Matrix.Diagonal((1/math.sqrt(sq),1/math.sqrt(sq),sq,1))
        def defo(p,W):
            wh,we,wa=W; o=p.copy(); z=np.clip(1-np.abs(p[:,2]-cz)/.5,0,1)[:,None]*(1-wh[:,None]); o[:,:2]=p[:,:2]*(1+(br-1)*2.2*z); lift=(br-1)*.55*sg((p[:,2]-.45-off[2])/.5); o[:,2]+=lift; q=o.copy()
            f=lambda m,w:(ap(m,o)-o)*w[:,None]
            q+=f(mh,wh-we[0]-we[1])+f(me_[0],we[0])+f(me_[1],we[1])+f(ma[0],wa[0])+f(ma[1],wa[1]); return ap(G,q).astype(F)
        body.data.vertices.foreach_set('co',defo(V,WV).ravel()); body.data.update(); hair.data.attributes['position'].data.foreach_set('vector',defo(X,WX).ravel()); hair.data.update_tag()
        L=Matrix.Translation((0,0,(br-1)*.55))
        for o,m in ob.items():
            b=o.name.split('.')[0]; b2=b.rstrip('2') if b!='b2' else b
            if b in HEAD: o.matrix_world=G@mh@L@m
            elif b2 in ARM: o.matrix_world=G@ma[1]@L@m
            elif b=='corazon': o.matrix_world=G@L@m@Matrix.Scale(hs,4)
        for o in bl: o.hide_render=not blink
        for o in ob:
            if o.name.split('.')[0] in('ojo','brillo','b2','linea','parpado'): o.hide_render=blink
        f=f'out/H_{name}_{i:02d}.png'; render(f)
        if P['fire']: halo(f)
if __name__=='__main__':
    if sys.argv[1]=='anim':
        for p in sys.argv[2:]: anim(*([p] if ':' not in p else [p.split(':')[0],int(p.split(':')[1])]))
    else:
        for p in sys.argv[3:]: build(p,f'out/HP_{p}.png',int(sys.argv[1]),int(sys.argv[2]))
