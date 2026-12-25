"""Clothes cut from the body itself, then given their own drape. Every garment vertex remembers the body vertices it came
from (ref, w), so it follows any face, age or weight shape and is posed with the same skeleton."""
import numpy as np, json
ARM=('upperarm','lowerarm','hand','thumb','index','middle','ring','pinky')
def b_y(s): return s.B['spine_02'][1]
def span(P,Q,c,use=None,inner=.040,outer=.085):
    """Values [Q] of the points [P] near the spot [c], replaced by the smooth surface through the points around it."""
    d=np.hypot(P[:,0]-c[0],P[:,2]-c[2]); use=np.ones(len(P),bool) if use is None else use; ring=use&(d>inner*.8)&(d<outer)
    if ring.sum()<12: return Q
    u,v=(P[:,0]-c[0])/outer,(P[:,2]-c[2])/outer; A=np.column_stack([np.ones(len(P)),u,v,u*u,u*v,v*v,u**3,u*u*v,u*v*v,v**3]); fit=A@np.linalg.lstsq(A[ring],Q[ring],rcond=None)[0]
    k=(ss(inner*1.25,inner*.7,d)*use)[:,None]; return Q*(1-k)+fit*k
class Body:
    def __init__(s,sex):
        z=np.load(f'/tmp/mh/out/all_{sex}_0.npz'); s.sex=sex; s.V=z['full'][:13380].astype('f8'); s.W=z['W'][:13380]; s.bn=[str(b) for b in z['bones']]
        s.B={b:z['heads'][i] for i,b in enumerate(s.bn)}; d=json.load(open(f'/tmp/mh/run/{sex}_mesh.json')); s.F=[[p[2] for p in f] for f in d['polys']]
        s.arm=s.W[:,[i for i,b in enumerate(s.bn) if b.split('_')[0] in ARM]].sum(1); s.head=s.W[:,s.bn.index('Head')]
        n=np.zeros_like(s.V)
        for f in s.F:
            p=s.V[f]; q=np.cross(p[2]-p[0],p[-1]-p[1]); n[f]+=q
        s.N=n/np.maximum(np.linalg.norm(n,axis=1,keepdims=True),1e-12)
        if np.mean((s.N*(s.V-s.V.mean(0)))[:,1])<0: s.N*=-1
        E_=edges(s.F); ln=np.bincount(E_[:,0],np.linalg.norm(s.V[E_[:,0]]-s.V[E_[:,1]],axis=1),13380)/np.maximum(np.bincount(E_[:,0],minlength=13380),1); q=s.B['spine_03']; s.skin=s.V.copy(); ctrs=[]
        ch=(s.V[:,1]<q[1]-.04)&(np.abs(s.V[:,0])>.04)&(np.abs(s.V[:,2]-q[2])<.16)&(s.arm<.5)
        s.bump=np.zeros(13380,bool); near=np.full(13380,9.)
        for sg in(1,-1):
            c=np.where(ch&(s.V[:,0]*sg>0))[0]; o=s.V[c[np.argsort(ln[c])[:12]]].mean(0); d_=np.linalg.norm(s.V-o,axis=1); near=np.minimum(near,d_); s.bump|=d_<.034
        # Chest and navel: details of the skin that cloth spans.
        fr=np.where((np.abs(s.V[:,0])<.012)&(s.V[:,1]<b_y(s))&(np.abs(s.V[:,2]-s.B['pelvis'][2]-.12)<.12))[0]
        s.spots=[s.V[(s.V[:,0]*sg>0)&(near<.012)].mean(0) for sg in(1,-1)]+[s.V[fr[np.argsort(ln[fr])[:8]]].mean(0)]
        s.near=near; s.N=np.where((near<.06)[:,None],lap(E_,13380,s.N,300,1.,near>.06),s.N); s.N/=np.linalg.norm(s.N,axis=1,keepdims=True)
        b=s.B; u,h=b['upperarm_l'],b['hand_l']; a=np.abs(s.V[:,0]); s.along=((a-u[0])*(h[0]-u[0])+(s.V[:,2]-u[2])*(h[2]-u[2])+(s.V[:,1]-u[1])*(h[1]-u[1]))/((h-u)**2).sum()
        s.hem=lambda k:b['calf_l'][2]+k*(b['thigh_l'][2]-b['calf_l'][2])
        s.waist=b['pelvis'][2]+.10; s.ankle=b['foot_l'][2]
        inn=s.V[(np.abs(s.V[:,0])<.012)&(s.V[:,2]<s.waist)&(s.arm<.5)]; s.crotch=inn[:,2].min()
        s.pit=b['upperarm_l'][2]-.12
def neck(B,nw,front,back):
    z0=B.B['clavicle_l'][2]+.085; f=1/(1+np.exp((B.V[:,1]-B.B['neck_01'][1])/.012)); dep=back+(front-back)*f
    e=np.sqrt((B.V[:,0]/nw)**2+(np.maximum(z0-B.V[:,2],0)/dep)**2); return np.minimum((e-1)*.06,z0+.01-B.V[:,2])
def top_field(B,kind):
    ax=np.abs(B.V[:,0]);z=B.V[:,2];sh=B.B['upperarm_l'][0];s2=B.B['spine_02'][2]
    P=dict(bra=(.080,.140,.105,.75,s2+.045),tank=(.078,.125,.09,.80,B.waist-.012),stringer=(.088,.165,.15,.70,B.waist-.055),sleeveless=(.072,.095,.05,1.02,B.waist-.05))
    if kind in P:
        nw,f,b,wd,lo=P[kind]; hole=sh*wd+.55*np.maximum(0,B.B['clavicle_l'][2]-(.10 if kind=='stringer' else .075)-z)*(1.5 if kind!='stringer' else .9)
        return np.minimum.reduce([neck(B,nw,f,b),hole-ax,z-lo,(.55-B.arm)*.2,(.5-B.head)*.2])
    nw,f,b,L,lo={'tee':(.070,.092,.05,.31,B.waist-.055),'long':(.064,.07,.035,.955,B.waist-.012),'hoodie':(.068,.085,.03,.955,B.waist-.06),'jacket':(.066,.075,.03,.955,B.waist-.05)}[kind]
    return np.minimum.reduce([neck(B,nw,f,b),z-lo+(B.arm>.5)*2,(L-B.along)*.5+(B.arm<=.5)*2,(.5-B.head)*.2])
def bot_field(B,hem,up=0.): return np.minimum.reduce([B.V[:,2]-hem,B.waist+up-B.V[:,2],(.5-B.arm)*.2])
def cut(F,f,V=None,both=False):
    """Clips the mesh along f=0 with a clean edge. A vertex is a dict {body vertex: weight}. With both, nothing is thrown
    away: the second list tells which faces lie on the f>0 side."""
    V=[{i:1.} for i in range(len(f))] if V is None else list(V); f=list(f); key={}; out=[];side=[]
    def mid(a,b):
        k=(min(a,b),max(a,b))
        if k not in key:
            x,y=k; t=min(.97,max(.03,f[x]/(f[x]-f[y]))); w={}
            for q,m in((V[x],1-t),(V[y],t)):
                for i,c in q.items(): w[i]=w.get(i,0)+c*m
            key[k]=len(V); V.append(w); f.append(0.)
        return key[k]
    for p in F:
        for sg in((1,-1) if both else (1,)):
            if not any(f[i]*sg>0 for i in p): 
                if both and sg==1 and all(f[i]==0 for i in p): out.append(list(p)); side.append(1)
                continue
            q=[]
            for i,a in enumerate(p):
                b=p[(i+1)%len(p)]
                if f[a]*sg>=0 if both else f[a]>0: q.append(a)
                if f[a]*f[b]<0 or (not both and (f[a]>0)!=(f[b]>0)): q.append(mid(a,b))
            q=[v for i,v in enumerate(q) if v!=q[i-1]]
            if len(q)>=3: out.append(q); side.append(1 if sg==1 else 0)
    used=sorted({i for q in out for i in q}); m={v:i for i,v in enumerate(used)}
    return [V[i] for i in used],[[m[i] for i in q] for q in out],np.array(side)
def packed(V):
    """The three strongest body vertices of each garment vertex."""
    r=np.zeros((len(V),3),int); w=np.zeros((len(V),3))
    for i,d in enumerate(V):
        t=sorted(d.items(),key=lambda k:-k[1])[:3]; s_=sum(x for _,x in t)
        for j in range(3): r[i,j],w[i,j]=(t[j][0],t[j][1]/s_) if j<len(t) else (t[0][0],0.)
    return r,w
def lap(E,n,X,it,k=1.,fix=None):
    d=np.maximum(np.bincount(E[:,0],minlength=n),1)
    for _ in range(it):
        q=np.column_stack([np.bincount(E[:,0],X[E[:,1],c],n) for c in range(X.shape[1])])/d[:,None]; q=X*(1-k)+q*k
        X=q if fix is None else np.where(fix[:,None],X,q)
    return X
def edges(F):
    p=np.array([(f[i],f[(i+1)%len(f)]) for f in F for i in range(len(f))]); return np.unique(np.vstack([p,p[:,::-1]]),axis=0)
def drape(src,axis,h,sel,start,taper,nb=40,dz=.012):
    """Radius the cloth hangs at: never tighter than what is above it (h grows downwards), apart from a slow taper."""
    d=src-axis; r=np.linalg.norm(d,axis=1); th=np.arctan2(d[:,1],d[:,0]); ti=((th+np.pi)/(2*np.pi)*nb).astype(int)%nb
    h0=h[sel].min(); hi=((h-h0)/dz).astype(int); nz=int(hi[sel].max())+1; R=np.zeros((nz,nb)); np.maximum.at(R,(np.clip(hi[sel],0,nz-1),ti[sel]),r[sel])
    for _ in range(3): R=np.where(R==0,np.maximum(np.roll(R,1,1),np.roll(R,-1,1)),R)
    for i in range(1,nz):
        if i*dz+h0>start: R[i]=np.maximum(R[i],R[i-1]*(1-taper*dz))
    for _ in range(5): R=(np.roll(R,1,1)+2*R+np.roll(R,-1,1))/4
    for _ in range(3): R[1:-1]=(R[:-2]+2*R[1:-1]+R[2:])/4
    fz=np.clip((h-h0)/dz-.5,0,nz-1.001); a=fz.astype(int); b=fz-a; ft=(th+np.pi)/(2*np.pi)*nb-.5; c=np.floor(ft).astype(int); e=ft-c; g=lambda i,j:R[np.clip(i,0,nz-1),j%nb]
    return (g(a,c)*(1-b)+g(a+1,c)*b)*(1-e)+(g(a,c+1)*(1-b)+g(a+1,c+1)*b)*e, r, d/np.maximum(r,1e-9)[:,None]
def ss(a,b,x): t=np.clip((x-a)/(b-a),0,1); return t*t*(3-2*t)
def garment(B,f,off,loose=0.,legs=None,torso=False,sleeves=0.,gather=0.,taper=.0,wr=.0,zone=None,seed=0,rim=.006,snug=None):
    """off: gap to the skin; loose: how much of the drape is used; gather: cloth pulled in again at hem and cuffs."""
    P,F,_=cut(B.F,f); G=np.zeros(len(F),int)
    if zone is not None: ab,t=packed(P); P,F,G=cut(F,(zone[ab]*t).sum(1),P,True)
    n=len(P); ab,t=packed(P); L=lambda X:(X[ab]*t[...,None]).sum(1)
    S=L(B.V); N=L(B.N); N/=np.linalg.norm(N,axis=1,keepdims=True); arm=L(B.arm[:,None])[:,0]; al=L(B.along[:,None])[:,0]; E=edges(F); x,y,z=S.T; ed=L(f[:,None])[:,0]
    X=lap(E,n,S,10 if not loose else 25,.6,fix=ed<.004); Ns=lap(E,n,N,12); Ns/=np.linalg.norm(Ns,axis=1,keepdims=True); X=X+Ns*off
    if loose:
        g=1-gather*ss(.055,.0,ed) if gather else np.ones(n)
        if torso:
            ax=np.column_stack([np.zeros(n),np.full(n,B.B['spine_02'][1]),z]); bodysel=(B.arm<.3)&(B.V[:,2]<B.pit+.03)&(B.V[:,2]>B.crotch)
            allp=np.vstack([S,B.V]); R,r,u=drape(allp,np.vstack([ax,np.column_stack([np.zeros(13380),np.full(13380,B.B['spine_02'][1]),B.V[:,2]])]),-allp[:,2],np.r_[np.zeros(n,bool),bodysel],-(B.pit+.03),taper)
            k=loose*g*ss(B.pit+.05,B.pit-.03,z)*ss(.5,.2,arm); add=np.maximum(R[:n]-r[:n],0)*k; X+=u[:n]*add[:,None]
        if legs:
            a,b=B.B['thigh_l'],B.B['calf_l']; c=B.B['foot_l']
            def ctr(p):
                q=p[:,2]; m=np.where(q>b[2],a[0]+(b[0]-a[0])*(a[2]-q)/(a[2]-b[2]),b[0]+(c[0]-b[0])*(b[2]-q)/(b[2]-c[2])); w=np.where(q>b[2],a[1]+(b[1]-a[1])*(a[2]-q)/(a[2]-b[2]),b[1]+(c[1]-b[1])*(b[2]-q)/(b[2]-c[2])); return np.column_stack([m*np.sign(p[:,0]),w,q])
            allp=np.vstack([S,B.V]); bs=(B.arm<.3)&(B.V[:,2]<B.crotch+.01)&(B.V[:,2]>B.ankle)
            for sg in(1,-1):
                R,r,u=drape(allp,ctr(allp),-allp[:,2],np.r_[np.zeros(n,bool),bs&(B.V[:,0]*sg>0)],-(B.crotch+.01),taper)
                k=loose*g*ss(B.crotch+.07,B.crotch-.06,z)*(x*sg>0); X+=u[:n]*(np.maximum(R[:n]-r[:n],0)*k)[:,None]
            sg=np.sign(x); low=z<B.crotch-.004; X[:,0]=np.where(low&(X[:,0]*sg<.003),.003*sg,X[:,0])
        if sleeves:
            u0,h0=B.B['upperarm_l'],B.B['hand_l']; el=B.B['lowerarm_l']
            def arx(p):
                q=np.abs(p[:,0]); m=np.column_stack([q,p[:,1],p[:,2]]); d1=el-u0;d2=h0-el; s1=((m-u0)@d1)/(d1@d1); s2=((m-el)@d2)/(d2@d2); c1=u0+s1[:,None]*d1; c2=el+s2[:,None]*d2; o=np.where((s2>0)[:,None],c2,c1); o[:,0]*=np.sign(p[:,0]); return o
            allp=np.vstack([S,B.V]); ala=np.r_[al,B.along]
            for sg in(1,-1):
                C=arx(allp); R,r,_=drape_arm(allp-C,ala,np.r_[np.zeros(n,bool),(B.arm>.6)&(B.V[:,0]*sg>0)&(B.along<1.)],taper)
                k=sleeves*g*ss(.5,.95,arm)*ss(.02,.16,al)*(x*sg>0); d=(allp-C)[:n]; X+=d/np.maximum(np.linalg.norm(d,axis=1),1e-9)[:,None]*(np.maximum(R[:n]-r[:n],0)*k)[:,None]
        if wr:  # soft folds, stronger where the cloth bunches up
            rs=np.random.default_rng(seed); ph=rs.uniform(0,6.28,6); nn=np.zeros(n); an=np.arctan2(y-B.B['spine_02'][1],x)
            bunch=.35+ss(.16,.02,ed)*(gather+.3)+ss(.10,0,np.abs(al-.5))*(arm>.5)*.9+ss(.11,0,np.abs(z-B.B['calf_l'][2]))*(z<B.crotch)*.8
            nn=np.sin(z*95+2.2*np.sin(x*31+ph[0])+2*np.sin(y*27+ph[1]))+.7*np.sin(z*61+al*20*(arm>.5)+3*np.sin(an*3+ph[2]))+.5*np.sin(x*70+z*40+ph[3])
            X+=Ns*(nn*wr*bunch*ss(0,.03,ed))[:,None]
        X=lap(E,n,X,24 if torso and off>.006 else 3,.5,fix=ed<.003)
    pen=((X-S)*N).sum(1); bp=L(B.bump[:,None]*1.)[:,0]>.01; gap=max(.0035,off*.8); X+=N*(np.maximum(gap-pen,0)*~bp)[:,None]
    if torso and off>.006: X=lap(E,n,X,8,.5,fix=ed<.003); X+=N*(np.maximum(.004-((X-S)*N).sum(1),0)*~bp)[:,None]   # no belly button through thick cloth
    nr=L(B.near[:,None])[:,0]
    if (nr<.05).any():   # stretch the cloth over the chest like a sheet: relaxed, but never below the skin
        z_=ss(.15,.09,nr)[:,None]*(ed>.004)[:,None]
        for _ in range(160):
            X=X*(1-z_*.6)+lap(E,n,X,1)*z_*.6; X+=N*(np.maximum(gap-((X-S)*N).sum(1),0)*~bp)[:,None]
        X=X*(1-z_*.5)+lap(E,n,X,3,.6)*z_*.5
    if torso or zone is not None or off<.006:
        for c in B.spots: X[:,1:2]=span(X,X[:,1:2],c,(arm<.4)&(y<B.B['spine_02'][1]))
    if snug is not None: k_=(L(snug[:,None]*1.)[:,0]*ss(.034,.0,ed))[:,None]; X=X*(1-k_)+(S+N*.0035)*k_   # lies on the skin at this edge
    sh=np.ones(n)
    # hem: a rim folded back towards the skin gives the cloth its thickness
    cnt={}
    for q in F:
        for i,a in enumerate(q): cnt[(a,q[(i+1)%len(q)])]=1
    bd=[(a,b) for a,b in cnt if (b,a) not in cnt]; m={}; X2=[];ab2=[];t2=[]
    for v in {i for e_ in bd for i in e_}:
        m[v]=n+len(X2); X2.append(X[v]+(S[v]+N[v]*.001-X[v])*(min(1.,rim/max(1e-6,np.linalg.norm(X[v]-S[v]))) if loose else 1.)); ab2.append(ab[v]); t2.append(t[v])
    owner={}
    for i,q in enumerate(F):
        for j,a in enumerate(q): owner[(a,q[(j+1)%len(q)])]=G[i]
    if X2:
        X=np.vstack([X,X2]); ab=np.vstack([ab,ab2]); t=np.vstack([t,t2]); sh=np.r_[sh,np.full(len(X2),.55)]
        F=F+[[b,a,m[a],m[b]] for a,b in bd]; G=np.r_[G,[owner[e_] for e_ in bd]]
    hid=np.zeros(13380,bool); hid[f>.014]=True; hid|=B.bump&(f>.002)
    return dict(X=X,ref=ab,w=t,F=F,G=np.asarray(G),shade=sh,hide=hid)
def drape_arm(d,al,sel,taper,nb=28,ds=.025):
    r=np.linalg.norm(d,axis=1); th=np.arctan2(d[:,1],d[:,2]); ti=((th+np.pi)/(2*np.pi)*nb).astype(int)%nb; nz=int(1.05/ds)+1; hi=np.clip((al/ds).astype(int),0,nz-1); R=np.zeros((nz,nb)); s=sel&(al>.08); np.maximum.at(R,(hi[s],ti[s]),r[s])
    for _ in range(3): R=np.where(R==0,np.maximum(np.roll(R,1,1),np.roll(R,-1,1)),R)
    for i in range(1,nz): R[i]=np.maximum(R[i],R[i-1]*(1-taper*.6*ds)) if i>5 else R[i]
    for _ in range(6): R=(np.roll(R,1,1)+2*R+np.roll(R,-1,1))/4
    for _ in range(4): R[1:-1]=(R[:-2]+2*R[1:-1]+R[2:])/4
    fz=np.clip(al/ds-.5,0,nz-1.001); a=fz.astype(int); b=fz-a; ft=(th+np.pi)/(2*np.pi)*nb-.5; c=np.floor(ft).astype(int); e=ft-c; g=lambda i,j:R[i,j%nb]
    return (g(a,c)*(1-b)+g(a+1,c)*b)*(1-e)+(g(a,c+1)*(1-b)+g(a+1,c+1)*b)*e,r,None
def bind(B,X,sel):
    ids=np.where(sel)[0]; D=((X[:,None]-B.V[ids][None])**2).sum(-1); o=np.argsort(D,1)[:,:3]; w=1/(np.take_along_axis(D,o,1)+1e-5); return ids[o],w/w.sum(1,keepdims=True)
def grid(B,P,group,sel,closed=False,shade=1.):
    a,b,_=P.shape; X=P.reshape(-1,3); F=[[i*b+j,i*b+(j+1)%b,(i+1)*b+(j+1)%b,(i+1)*b+j] for i in range(a-1) for j in range(b if closed else b-1)]; r,w=bind(B,X,sel)
    return dict(X=X,ref=r,w=w,F=F,G=np.full(len(F),group),shade=np.full(len(X),shade),hide=np.zeros(13380,bool))
def merge(*g):
    o=0;out=dict(X=[],ref=[],w=[],F=[],G=[],shade=[],hide=np.zeros(13380,bool))
    for a in g:
        for k in('X','ref','w','G','shade'): out[k].append(a[k])
        out['F']+=[[i+o for i in f] for f in a['F']]; o+=len(a['X']); out['hide']|=a['hide']
    for k in('X','ref','w','G','shade'): out[k]=np.concatenate(out[k])
    return out
def ray(B,g,x,z,front=True):
    """Front surface of a garment at (x,z)."""
    X=g['X']; s=(X[:,1]<B.B['spine_02'][1]) if front else (X[:,1]>B.B['spine_02'][1]); q=np.where(s)[0]; d=(X[q,0]-x)**2+(X[q,2]-z)**2; o=np.argsort(d)[:4]; w=1/(d[o]+1e-6); return (X[q[o],1]*w).sum()/w.sum()
def hood(B):
    nb=B.B['neck_01']; cl=B.B['clavicle_l'][2]; U=np.linspace(0,1,33); Vv=np.linspace(0,2*np.pi,15)[:-1]; P=np.zeros((33,14,3))
    for i,u in enumerate(U):
        ph=(u-.5)*2*np.pi*.94; bk=np.cos(ph)*.5+.5   # 1 at the back, 0 at the throat
        c=np.array([np.sin(ph)*(.082+.012*np.sin(np.pi*bk)),nb[1]+.004+np.cos(ph)*(.070 if bk>.5 else .078),cl-.012+.062*ss(0,.55,bk)-.020*ss(.6,1,bk)])
        rad=.013+.016*ss(.1,.6,bk)+.012*ss(.6,1,bk); out=np.array([np.sin(ph),np.cos(ph),0])
        for j,v in enumerate(Vv):
            rr=rad*(1+.12*np.sin(3*v+u*9)); P[i,j]=c+out*np.cos(v)*rr*1.05+np.array([0,0,1])*np.sin(v)*rr*(1.25 if np.sin(v)>0 else 1.0+1.6*ss(.6,1,bk))+out*(.030*ss(.6,1,bk)*max(0,-np.sin(v)))
    s=(B.arm<.4)&(B.head<.3)&(B.V[:,2]>cl-.15); return grid(B,P,3,s,True,.92)
def collar(B,h=.05):
    nb=B.B['neck_01'];cl=B.B['clavicle_l'][2]; P=np.zeros((37,5,3))
    for i,u in enumerate(np.linspace(0,1,37)):
        ph=(u-.5)*2*np.pi*.985; bk=np.cos(ph)*.5+.5; z=cl-.004+.060*ss(0,.6,bk); d=np.array([np.sin(ph)*.074,np.cos(ph)*(.068),0])
        for j,(k,q) in enumerate(((0,1.06),(.5,1.03),(1,1.0),(.97,.93),(.45,.93))): P[i,j]=np.array([0,nb[1]+.002,z+h*k*(1-.25*(1-bk))])+d*q
    s=(B.arm<.4)&(B.head<.3)&(B.V[:,2]>cl-.15); return grid(B,P,0,s,False)
def tube(B,pts,r,group,n=6,shade=1.):
    pts=np.array(pts); T=np.gradient(pts,axis=0); T/=np.linalg.norm(T,axis=1,keepdims=True); up=np.array([0,1.,0]); a=np.cross(T,up); a/=np.linalg.norm(a,axis=1,keepdims=True); b=np.cross(T,a); v=np.linspace(0,2*np.pi,n+1)[:-1]
    P=pts[:,None]+r*(np.cos(v)[None,:,None]*a[:,None]+np.sin(v)[None,:,None]*b[:,None]); return grid(B,P,group,(B.arm<.4)&(B.head<.3),True,shade)
def skirt(B,hem):
    s=(B.arm<.3)&(B.V[:,2]<B.waist+.02)&(B.V[:,2]>hem-.05); y0=B.B['pelvis'][1]; q=B.V[s]; nz=16;nt=60; P=np.zeros((nz,nt,3)); zs=np.linspace(B.waist,hem,nz); th=np.linspace(0,2*np.pi,nt+1)[:-1]; prev=None
    for i,z in enumerate(zs):
        m=q[np.abs(q[:,2]-z)<.013]; d=np.column_stack([np.cos(th),np.sin(th)]); sup=(d@(m[:,:2]-[0,y0]).T).max(1)   # support function keeps the ring convex
        r=sup*1.0+.018; r=r if prev is None else np.maximum(r,prev*1.004); prev=r; e=i/(nz-1); r=r+.030*e*e+.007*e*np.cos(th*14)
        k=np.array([1/np.max(np.maximum((d[j]@d.T),1e-3)/np.maximum(sup+.010,1e-3)) for j in range(nt)]) if i<1 else None
        rad=np.array([np.min(np.where(d@d[j]>.2,r/np.maximum(d@d[j],.2),9)) for j in range(nt)]); P[i]=np.column_stack([d*rad[:,None]+[0,y0],np.full(nt,z)])
    g=grid(B,P,0,(B.arm<.3)&(B.V[:,2]<B.waist+.04),True); g['F']=[f[::-1] for f in g['F']]; c=np.array([P.reshape(-1,3)[f].mean(0) for f in g['F']]); g['G']=np.where(c[:,2]>B.waist-.035,1,0); return g
def hijab(B):
    V=B.V; ez=float(np.load(f'/tmp/mh/out/pos_{B.sex}.npz')['eye_z']); fy=V[B.head>.5][:,1].min(); cl=B.B['clavicle_l'][2]
    face=np.sqrt((V[:,0]/.064)**2+((V[:,2]-(ez-.026))/.081)**2); fr=np.where(V[:,1]<fy+.105,(face-1)*.06,.05); fr=np.where((V[:,1]>fy+.045)&(V[:,2]<ez-.08),.05,fr)
    e=1-np.sqrt((V[:,0]/.155)**2+(np.maximum(cl+.03-V[:,2],0)/.115)**2); f=np.minimum.reduce([fr,e*.1,(.6-B.arm)*.2]); 
    keep=(B.near,B.bump); ears=(B.head>.9)&(np.abs(V[:,0])>.062)&(np.abs(V[:,2]-(ez-.02))<.055)&(V[:,1]>fy+.06)&(V[:,1]<fy+.14)
    c=[V[ears&(V[:,0]*sg>0)].mean(0) for sg in(1,-1)]; B.near=np.minimum(*[np.linalg.norm(V-q,axis=1)*1.2 for q in c]); B.bump=np.minimum(*[np.linalg.norm(V-q,axis=1) for q in c])<.036   # stretched over the ears
    g=garment(B,f,.013,loose=.01,rim=.005,wr=.0012,seed=3,snug=(fr<=np.minimum(e*.1,(.6-B.arm)*.2)+.01)&(V[:,2]>cl+.03)); B.near,B.bump=keep; g['hide']=g['hide']|((B.head>.9)&(np.abs(V[:,0])>.066)&(V[:,1]>fy+.062)); return g
def headband(B):
    V=B.V; ez=float(np.load(f'/tmp/mh/out/pos_{B.sex}.npz')['eye_z']); c=ez+.052-(V[:,1]-B.B['Head'][1])*.10; f=np.minimum(.017-np.abs(V[:,2]-c),(B.head-.5)*.1); return garment(B,f,.0055,rim=.003)
def shoe(B):
    import mhclo,glob
    a=mhclo.load(glob.glob('/tmp/mhpack/d/clothes/shoes05/*.mhclo')[0]); z=np.load(f'/tmp/mh/out/all_{B.sex}_0.npz'); from athlete import fit
    X,_=fit(a,z['full'].astype('f8'),z); lo=X[:,2].min(); F=[[c[0] for c in f] for f in a['F']]; r,w=bind(B,X,(B.V[:,2]<B.ankle+.25)); n=len(X)
    V=[{i:1.} for i in range(n)]; V,F,g1=cut(F,.024-(X[:,2]-lo),V,True); i,t=packed(V); X1=(X[i]*t[...,None]).sum(1); top=.088; y=X1[:,1]; V,F,g2=cut(F,X1[:,2]-lo-top-.12*np.maximum(0,B.B['foot_l'][1]-.01-y)*0,V,True)
    i,t=packed(V); X1=(X[i]*t[...,None]).sum(1); G=np.zeros(len(F),int); c=np.array([X1[f][:,2].mean() for f in F])-lo; G[c<.024]=1; G[c>top]=2
    r2,w2=bind(B,X1,(B.V[:,2]<B.ankle+.25)); hid=np.zeros(13380,bool); t=a['dele']; j=0
    while j<len(t):
        if j+2<len(t) and t[j+1]=='-':
            for q in range(int(t[j]),min(13379,int(t[j+2]))+1): hid[q]=True
            j+=3
        else:
            if int(t[j])<13380: hid[int(t[j])]=True
            j+=1
    hid&=B.V[:,2]<B.ankle+.12
    return dict(X=X1,ref=r2,w=w2,F=F,G=G,shade=np.ones(len(X1)),hide=hid,hide_low=hid&(B.V[:,2]<lo+top-.006))
def wardrobe(B):
    hm=B.hem; w_=B.waist; V=B.V; one=np.ones(13380); cl=B.B['clavicle_l'][2]
    a,b,q=B.B['thigh_l'],B.B['calf_l'],B.B['foot_l']; up=V[:,2]>b[2]; k1=(a[2]-V[:,2])/(a[2]-b[2]); k2=(b[2]-V[:,2])/(b[2]-q[2])
    cx=np.where(up,a[0]+(b[0]-a[0])*k1,b[0]+(q[0]-b[0])*k2); cy=np.where(up,a[1]+(b[1]-a[1])*k1,b[1]+(q[1]-b[1])*k2)
    side=np.minimum.reduce([(np.abs(V[:,0])-cx)*2,.017-np.abs(V[:,1]-cy),(w_-V[:,2])+.01])
    G={}
    G['shorts']=garment(B,bot_field(B,hm(.36)),.009,1.05,legs=True,taper=-.45,wr=.0016,seed=1)
    G['shorts_long']=garment(B,bot_field(B,hm(.02)),.010,1.0,legs=True,taper=-.35,wr=.0018,zone=side,seed=2)
    G['tights_short']=garment(B,bot_field(B,hm(.60)),.0045)
    G['leggings']=garment(B,bot_field(B,B.ankle+.045,.02),.0042)
    h2=hm(.52); G['layered']=merge(garment(B,bot_field(B,h2),.0110,1.05,legs=True,taper=-.5,wr=.0014,seed=3),garment(B,np.minimum(bot_field(B,B.ankle+.05),h2+.075-V[:,2]),.0035,zone=one))
    cuff=.05-(V[:,2]-B.ankle-.055); G['joggers']=garment(B,bot_field(B,B.ankle+.055),.008,.8,legs=True,gather=.92,taper=1.0,wr=.0022,zone=np.minimum(cuff,.05),seed=4)
    G['track_pants']=garment(B,bot_field(B,B.ankle+.028),.008,.8,legs=True,gather=.35,taper=1.0,wr=.0018,zone=side,seed=5)
    h3=hm(.66); G['skort']=merge(skirt(B,h3),garment(B,np.minimum(bot_field(B,hm(.56),-.02),h3+.10-V[:,2]),.004,zone=one))
    G['bra']=garment(B,top_field(B,'bra'),.0045,zone=B.B['spine_02'][2]+.078-V[:,2])
    G['tank']=garment(B,top_field(B,'tank'),.0050,.25,torso=True)
    G['stringer']=garment(B,top_field(B,'stringer'),.015,.9,torso=True,taper=.25,wr=.0016,seed=6)
    G['tee']=garment(B,top_field(B,'tee'),.012,.8,torso=True,sleeves=.45,taper=.85,wr=.0017,seed=7)
    G['compression']=garment(B,top_field(B,'long'),.0045,zone=np.minimum(.055-np.abs(V[:,2]-(B.pit+.03))*1.,.03)*0+np.where(B.arm>.5,1,-1)*np.minimum(np.abs(B.arm-.5)*.1+.0001,.05))
    h=garment(B,top_field(B,'hoodie'),.013,.85,torso=True,sleeves=.6,gather=.85,taper=.95,wr=.0026,seed=8)
    def front(h,x,zs,e=.004): return [np.array([x(z) if callable(x) else x,ray(B,h,x(z) if callable(x) else x,z)-e,z]) for z in zs]
    lo=w_-.005; ph=.15; hw=.125; pf=np.minimum.reduce([V[:,2]-lo,lo+ph-V[:,2],hw-.05*ss(lo+.05,lo+ph,V[:,2])-np.abs(V[:,0]),(B.B['spine_02'][1]-.03-V[:,1])])
    def pocket(h):
        P=garment(B,pf,.0); X=P['X']; X[:,1]=np.array([ray(B,h,a,c) for a,_,c in X])-np.where(P['shade']<.9,.001,.0065); P['hide'][:]=False; P['shade']=P['shade']*.96; return P
    cords=lambda h,d:[tube(B,front(h,(lambda s:(lambda z:s*(.026+.012*np.sin((cl-z)*14))))(s),np.linspace(cl-.045,cl-d,12),.005),.0032,1) for s in(1,-1)]
    G['hoodie']=merge(h,hood(B),pocket(h),*cords(h,.19))
    hs=garment(B,top_field(B,'sleeveless'),.012,.85,torso=True,gather=.8,taper=.95,wr=.0022,seed=9); G['hoodie_sleeveless']=merge(hs,hood(B),pocket(hs),*cords(hs,.17))
    u,h_=B.B['upperarm_l'],B.B['hand_l']; t=(np.abs(V[:,0])-u[0])/(h_[0]-u[0]); ay=u[1]+(h_[1]-u[1])*t; az=u[2]+(h_[2]-u[2])*t
    ys=np.minimum.reduce([.016-np.abs(V[:,1]-ay),(V[:,2]-az)*2,(B.arm-.35)*.1])
    j=garment(B,top_field(B,'jacket'),.011,.8,torso=True,sleeves=.55,gather=.8,taper=.95,wr=.0020,seed=10,zone=ys)
    zz=np.linspace(cl-.028,w_-.045,30); y=[p[1] for p in front(j,0.,zz,.0)]; y=np.convolve(np.pad(y,3,'edge'),np.ones(7)/7,'valid'); zp=np.stack([[ [s*.006,yy-(.004 if abs(s)<1 else .001),z] for s in(-1,-.6,.6,1)] for yy,z in zip(y,zz)])
    G['jacket']=merge(j,collar(B),grid(B,zp,2,(B.arm<.4)&(B.head<.3)))
    G['hijab']=hijab(B); G['headband']=headband(B); G['shoes']=shoe(B)
    return G
if __name__=='__main__':
    import sys,pickle; B=Body(sys.argv[1]); G=wardrobe(B); pickle.dump(G,open(f'/tmp/mh/out/clothes_{B.sex}.pkl','wb')); print(B.sex,{k:(len(g['X']),len(g['F'])) for k,g in G.items()})
