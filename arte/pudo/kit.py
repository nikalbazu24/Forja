import bpy, numpy as np, math, time
from skimage import measure
from mathutils import Matrix, Euler, Vector
F=np.float32
def srgb(h):
    h=h.lstrip('#'); c=[int(h[i:i+2],16)/255 for i in(0,2,4)]
    return np.array([x/12.92 if x<=.04045 else((x+.055)/1.055)**2.4 for x in c],F)
# ---- campos de distancia: se funden con suavidad, por eso no hay piezas pegadas ----
def smin(a,b,k): h=np.clip(.5+.5*(b-a)/k,0,1); return b*(1-h)+a*h-k*h*(1-h)
def smax(a,b,k): return -smin(-a,-b,k)
def R(rx=0,ry=0,rz=0): return np.array(Euler((math.radians(rx),math.radians(ry),math.radians(rz))).to_matrix(),F)
def ell(p,c,r,rot=None):
    q=p-np.array(c,F)
    if rot is not None: q=q@rot   # q en el marco local
    r=np.array(r,F); k0=np.linalg.norm(q/r,axis=-1); k1=np.linalg.norm(q/(r*r),axis=-1)+1e-6
    return k0*(k0-1)/k1
def cone(p,a,b,ra,rb):
    a=np.array(a,F);b=np.array(b,F);ba=b-a;h=np.clip(((p-a)@ba)/(ba@ba),0,1)
    return np.linalg.norm(p-a-h[...,None]*ba,axis=-1)-(ra+(rb-ra)*h)
def cr(pts,n=6):
    P=[np.array(x,float) for x in pts]; P=[2*P[0]-P[1]]+P+[2*P[-1]-P[-2]]; o=[]
    for i in range(1,len(P)-2):
        a,b,c,d=P[i-1:i+3]
        for t in np.linspace(0,1,n,endpoint=False): o.append(.5*(2*b+(c-a)*t+(2*a-5*b+4*c-d)*t*t+(3*b-a-3*c+d)*t**3))
    return o+[P[-2]]
def tube(p,pts,n=6):
    q=cr(pts,n); d=None
    for a,b in zip(q,q[1:]):
        e=cone(p,a[:3],b[:3],a[3],b[3]); d=e if d is None else np.minimum(d,e)
    return d
class Tr:
    """Gira un grupo (la cabeza) alrededor de un punto."""
    def __init__(s,piv=(0,0,0),rx=0,ry=0,rz=0,mv=(0,0,0)): s.c=np.array(piv,F); s.m=R(rx,ry,rz); s.v=np.array(mv,F)
    def inv(s,p): return (p-s.c-s.v)@s.m+s.c
    def fwd(s,p): return (np.asarray(p,F)-s.c)@s.m.T+s.c+s.v
    def mat(s): return Matrix.Translation(Vector((s.c+s.v).tolist()))@Matrix(s.m.tolist()).to_4x4()@Matrix.Translation(Vector((-s.c).tolist()))
def mesh(fn,lo,hi,h,name,mat,col=None,smooth=0):
    ax=[np.arange(a,b+h,h,dtype=F) for a,b in zip(lo,hi)]; sh=[len(a) for a in ax]; D=np.empty(sh,F)
    for i in range(0,sh[0],24):
        g=np.stack(np.meshgrid(ax[0][i:i+24],ax[1],ax[2],indexing='ij'),-1); D[i:i+24]=fn(g)
    v,f,_,_=measure.marching_cubes(D,0,spacing=(h,h,h)); v=(v+np.array(lo)).astype(F); f=f[:,::-1]
    m=bpy.data.meshes.new(name); m.from_pydata(v.tolist(),[],f.tolist()); m.update()
    m.polygons.foreach_set('use_smooth',[True]*len(m.polygons))
    if col is not None:
        c=np.ones((len(v),4),F); c[:,:3]=col(v); a=m.color_attributes.new('Col','FLOAT_COLOR','POINT'); a.data.foreach_set('color',c.ravel())
    o=bpy.data.objects.new(name,m); bpy.context.collection.objects.link(o); m.materials.append(mat); 
    if (m.polygons[0].normal.dot(Vector(v[f[0]].mean(0).tolist())-Vector(v.mean(0).tolist())))<0: m.flip_normals()
    return o
def paint(base,layers):
    """layers: (campo, color, suavidad); negativo = adentro"""
    def f(v):
        c=np.repeat(srgb(base)[None],len(v),0)
        for d,h,s in layers:
            w=np.clip(.5-d(v)/(2*s),0,1); w=(w*w*(3-2*w))[:,None]; c=c*(1-w)+srgb(h)*w
        return c
    return f
def mat(name,color=None,rough=.5,sheen=0,sss=0,coat=0,emit=None,es=0,bump=0,bs=60,metal=0,trans=0,sssc=(1,.35,.2)):
    m=bpy.data.materials.new(name); m.use_nodes=True; nt=m.node_tree; b=nt.nodes['Principled BSDF']; I=b.inputs
    if color is None: a=nt.nodes.new('ShaderNodeVertexColor'); a.layer_name='Col'; nt.links.new(a.outputs[0],I['Base Color'])
    else: I['Base Color'].default_value=(*srgb(color).tolist(),1)
    I['Roughness'].default_value=rough; I['Metallic'].default_value=metal; I['Transmission Weight'].default_value=trans
    I['Sheen Weight'].default_value=sheen; I['Sheen Roughness'].default_value=.45; I['Sheen Tint'].default_value=(1,.85,.7,1)
    I['Subsurface Weight'].default_value=sss; I['Subsurface Radius'].default_value=sssc; I['Subsurface Scale'].default_value=.06
    I['Coat Weight'].default_value=coat; I['Coat Roughness'].default_value=.08
    if emit: I['Emission Color'].default_value=(*srgb(emit).tolist(),1); I['Emission Strength'].default_value=es
    if bump:
        n=nt.nodes.new('ShaderNodeTexNoise'); n.inputs['Scale'].default_value=bs; n.inputs['Detail'].default_value=3; u=nt.nodes.new('ShaderNodeBump'); u.inputs['Strength'].default_value=bump; u.inputs['Distance'].default_value=.01
        nt.links.new(n.outputs[0],u.inputs['Height']); nt.links.new(u.outputs[0],I['Normal'])
    return m
def sphere(c,r,mt,name='s',scale=(1,1,1),rot=(0,0,0),M=None):
    bpy.ops.mesh.primitive_uv_sphere_add(segments=64,ring_count=32,radius=r); o=bpy.context.object; o.name=name
    W=Matrix.Translation(Vector(c))@Euler([math.radians(a) for a in rot]).to_matrix().to_4x4()@Matrix.Diagonal((*scale,1))
    o.matrix_world=(M@W) if M else W; o.data.materials.append(mt); bpy.ops.object.shade_smooth(); return o
def reset():
    bpy.ops.wm.read_factory_settings(use_empty=True)
def light(loc,to,size,power,color=(1,1,1)):
    d=bpy.data.lights.new('l','AREA'); d.size=size; d.energy=power; d.color=color; o=bpy.data.objects.new('l',d); bpy.context.collection.objects.link(o)
    o.location=loc; o.rotation_euler=(Vector(to)-Vector(loc)).to_track_quat('-Z','Y').to_euler(); return o
def studio(res=640,samples=40,target=(0,0,1.2),dist=9,az=-14,el=6,scale=2.9,ground=False):
    s=bpy.context.scene; s.render.engine='CYCLES'; s.cycles.samples=samples; s.cycles.use_denoising=True; s.cycles.denoiser='OPENIMAGEDENOISE'
    s.cycles.max_bounces=6; s.render.resolution_x=s.render.resolution_y=res; s.render.film_transparent=True; s.render.threads_mode='AUTO'
    s.view_settings.view_transform='Standard'; s.view_settings.look='None'
    s.render.image_settings.file_format='PNG'; s.render.image_settings.color_mode='RGBA'
    w=bpy.data.worlds.new('w'); s.world=w; w.use_nodes=True; w.node_tree.nodes['Background'].inputs[0].default_value=(.92,.95,1,1); w.node_tree.nodes['Background'].inputs[1].default_value=.50
    c=bpy.data.cameras.new('c'); o=bpy.data.objects.new('c',c); bpy.context.collection.objects.link(o); s.camera=o; c.type='PERSP'; c.lens=85
    a,e=math.radians(az),math.radians(el); T=Vector(target); o.location=T+Vector((math.sin(a)*math.cos(e),-math.cos(a)*math.cos(e),math.sin(e)))*dist
    o.rotation_euler=(T-o.location).to_track_quat('-Z','Y').to_euler(); c.sensor_width=36; c.lens=36*dist/scale
    light((-3.4,-4.2,5.2),T,2.2,330,(1,.95,.88)); light((4.2,-3,2.4),T,4,60,(.82,.9,1)); light((2.6,3.6,4.4),T,2,210,(1,.80,.62)); light((-3.4,3,2.4),T,2,140,(1,.88,.8))
    if ground:
        bpy.ops.mesh.primitive_plane_add(size=30); g=bpy.context.object; g.is_shadow_catcher=True
def render(path): bpy.context.scene.render.filepath=path; t=time.time(); bpy.ops.render.render(write_still=True); print(path,round(time.time()-t,1),'s',flush=True)

def attr(o,name,fn):
    m=o.data; n=len(m.vertices); v=np.empty(n*3,F); m.vertices.foreach_get('co',v); v=v.reshape(-1,3); c=np.ones((n,4),F); c[:,:3]=fn(v)
    a=m.color_attributes.new(name,'FLOAT_COLOR','POINT'); a.data.foreach_set('color',c.ravel())
def glow(m,name,strength):
    nt=m.node_tree; b=nt.nodes['Principled BSDF']; a=nt.nodes.new('ShaderNodeVertexColor'); a.layer_name=name; nt.links.new(a.outputs[0],b.inputs['Emission Color']); b.inputs['Emission Strength'].default_value=strength
def front(fn):
    """y de la superficie visible desde el frente en (x,z)"""
    def g(x,z):
        ys=np.arange(-1.3,.5,.004,dtype=F); d=fn(np.stack([np.full_like(ys,x),ys,np.full_like(ys,z)],-1)); i=np.argmax(d<0); return float(ys[i])
    return g
def on(fn,pts,name,mt,M,lift=0,h=.006,n=8):
    """trazo que sigue la superficie de la cara"""
    y=front(fn); q=[(x,y(x,z)-lift,z,r) for x,z,r in pts]
    A=np.array(q); lo=A[:,:3].min(0)-.06; hi=A[:,:3].max(0)+.06
    o=mesh(lambda p:tube(p,q,n),lo,hi,h,name,mt); o.matrix_world=M; return o
def eyes(P,fn,M,ex,ez,r,skin,browc,iris=('#2E130B','#9A4A22'),depth=.105,browz=.27,furmat=None,sq=1.12):
    ink=mat('ink',P.get('arcc','#24120E'),.6); hl=mat('hl','#FFFFFF',.3,emit='#FFFFFF',es=1.5); im=mat('iris',None,.5); im.node_tree.nodes['Principled BSDF'].inputs['Specular IOR Level'].default_value=.15; lm=furmat
    y=front(fn)
    for s in(-1,1):
        t=P['eye']
        if t in('feliz','dormido'):
            k=1 if t=='feliz' else -1; w=r*.78; zz=ez+(-.05 if k>0 else -.02)
            on(fn,[(s*ex-w,zz,.010),(s*ex-w*.55,zz+k*w*.55,.021),(s*ex,zz+k*w*.75,.025),(s*ex+w*.55,zz+k*w*.55,.021),(s*ex+w,zz,.010)],'arco',ink,M,.002)
        else:
            c=(s*ex,y(s*ex,ez)+depth,ez); lx,lz=P['look']; g=np.array((lx-s*.05,-1,lz),F); g/=np.linalg.norm(g)
            def ec(v,g=g):
                n=v/np.linalg.norm(v,axis=1,keepdims=True); a=np.degrees(np.arccos(np.clip(n@g,-1,1))); cc=np.repeat(srgb('#FFFFFF')[None],len(v),0)
                w=np.clip((50-a)/2.2,0,1)[:,None]; tt=np.clip((n[:,2:3]-g[2])*-1.3+.15,0,1); ir=srgb(iris[0])*(1-tt)+srgb(iris[1])*tt; cc=cc*(1-w)+ir*w
                w=np.clip((34-a)/2.2,0,1)[:,None]; return cc*(1-w)+srgb('#0E0504')*w
            R3=(r,r*.84,r*sq); b=r*1.35
            o=mesh(lambda p:ell(p,(0,0,0),R3),(-b,-b,-b),(b,b,b),.006,'ojo',im,ec); o.matrix_world=M@Matrix.Translation(Vector(c))
            gp=np.array(c)+np.array((g[0]*r,-r*.84*.98,g[2]*r*sq))
            sphere((gp[0]-r*.26,gp[1]+.012,gp[2]+r*.40),r*.20,hl,'brillo',(1,.4,1),M=M); sphere((gp[0]+r*.24,gp[1]+.010,gp[2]-r*.30),r*.09,hl,'b2',(1,.4,1),M=M)
            for up,val in((1,P.get('lid',0)),(-1,P.get('low',0))):
                if val<=0: continue
                an=P.get('lida',0) if up>0 else 0; zc=up*(r*sq)*(1-2*val); L=tuple(q*1.075 for q in R3)
                o=mesh(lambda p:smax(ell(p,(0,0,0),L),-(up*(p[...,2]-zc-math.tan(math.radians(an))*s*p[...,0])),.012),(-b,-b,-b),(b,b,b),.007,'parpado',lm,paint(skin,[])); o.matrix_world=M@Matrix.Translation(Vector(c))
        a,dz=P['brow'][:2]
        if s>0 and len(P['brow'])>2: a,dz=P['brow'][2:]
        q=[]
        for u,hh,rr in((-.095,-.012,.012),(-.035,.016,.027),(.04,.018,.028),(.105,-.016,.012)): q.append((s*(ex+u*r/.185),ez+browz+dz+hh+math.tan(math.radians(a))*-u,rr))
        on(fn,q,'ceja',mat('ceja',browc,.75,sheen=.2),M,.004)
def mouth_cut(d,p,P,c,w=.17,h=.135):
    if P['mouth']!='abierta': return d
    return smax(d,-cav(p,c,w,h),.018)
def cav(p,c,w,h): return smax(ell(p,c,(w,.17,h)),p[...,2]-(c[2]+.0+1.3*(p[...,0]-c[0])**2),.012)
def mouth(P,fn,M,c,w=.17,h=.135,k=1):
    t=P['mouth']; ink=mat('inkb','#4A1C18',.5)
    if t=='abierta': sphere((c[0],c[1]+.15,c[2]-h*.74),w*.52,mat('l','#F0736C',.4,coat=.3,sss=.2),'lengua',(1,.72,.62),M=M)
    elif t=='sonrisa': on(fn,[(-.105*k,c[2]+.012,.010),(-.05*k,c[2]-.03,.017),(0,c[2]-.042,.018),(.05*k,c[2]-.03,.017),(.105*k,c[2]+.012,.010)],'boca',ink,M)
    elif t=='pena': on(fn,[(-.085*k,c[2]-.06,.010),(-.04*k,c[2]-.022,.017),(0,c[2]-.012,.018),(.04*k,c[2]-.022,.017),(.085*k,c[2]-.06,.010)],'boca',ink,M)
    elif t=='lado': on(fn,[(-.075*k,c[2]-.03,.010),(-.02*k,c[2]-.035,.017),(.05*k,c[2]-.022,.018),(.11*k,c[2]+.018,.010)],'boca',ink,M)
    elif t=='apretada':
        y=front(fn); g=mat('dientes',None,.3,coat=.6); yy=y(0,c[2]-.03); f=lambda p:smax(np.sqrt(np.maximum(np.abs(p[...,0])-.075,0)**2+(p[...,2]-.5*p[...,0]**2-0)**2)-.042,np.abs(fn(p+np.array((0,0,c[2]-.03),F)))-.012,.012)
        o=mesh(f,(-.16,yy-.06,-.08),(.16,yy+.14,.10),.005,'dientes',g,paint('#FFFDF6',[(lambda v:-(np.sqrt(np.maximum(np.abs(v[:,0])-.075,0)**2+(v[:,2]-.5*v[:,0]**2)**2)-.031),'#4A1C18',.004),(lambda v:np.minimum(np.abs(v[:,2]-.5*v[:,0]**2)-.0035,np.min([np.abs(v[:,0]-a)-.0035 for a in(-.05,0,.05)],0)),'#C9B7A6',.003)])); o.matrix_world=M@Matrix.Translation(Vector((0,0,c[2]-.03)))
    elif t=='o': on(fn,[(-.012,c[2]-.03,.026),(.012,c[2]-.03,.026)],'boca',ink,M)
def show(path,bg='#F0F0F2'):
    pass

def legs(d,p,P,x=.185,foot=(.135,.17,.085),r=(.165,.125)):
    for s in(-1,1):
        if P.get('sit'):
            d=smin(d,cone(p,(s*.15,-.05,.17),(s*(x+.05),-.46,.13),r[0]*.95,r[1]),.08); d=smin(d,ell(p,(s*(x+.06),-.56,.17),(foot[0],foot[2]*1.15,foot[1])),.05)
        else: d=smin(d,cone(p,(s*(x-.015),.02,.32),(s*x,-.02,.09),*r),.07); d=smin(d,ell(p,(s*(x+.005),-.07,.075),foot),.05)
    return d
def dumbbell(P,M=None):
    if 'db' not in P: return
    x,y,z,a=P['db']; g=mat('goma','#26262C',.55); st=mat('acero','#C9CCD4',.25,metal=1); rd=mat('rojo','#E0432A',.4,coat=.3)
    W=Matrix.Translation(Vector((x,y,z)))@Euler((0,math.radians(a),0)).to_matrix().to_4x4()
    mesh(lambda p:cone(p,(-.2,0,0),(.2,0,0),.034,.034),(-.3,-.1,-.1),(.3,.1,.1),.01,'barra',st).matrix_world=W
    def pl(p,x0,w,rad): q=np.sqrt(p[...,1]**2+p[...,2]**2); return smax(q-rad,np.abs(p[...,0]-x0)-w,.025)
    for s in(-1,1):
        mesh(lambda p:pl(p,s*.215,.05,.17),(s*.215-.1,-.22,-.22),(s*.215+.1,.22,.22),.0085,'disco',g).matrix_world=W
        mesh(lambda p:pl(p,s*.295,.035,.125),(s*.295-.08,-.18,-.18),(s*.295+.08,.18,.18),.0085,'disco2',rd).matrix_world=W
