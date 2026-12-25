"""Packs everything a realistic athlete can be made of: body, shapes, hair, brows, lashes, eyes and clothes.
The app mixes one athlete out of it (AthleteAssembler in core/domain). Little endian, glTF axes, see [pos] and [delta]."""
import numpy as np,struct,json,pickle,glob,sys,os; sys.path.insert(0,'/tmp/mh'); import mhclo
from clothes import Body,bind,span; from athlete import *; from athlete import _c
from face import X0,Y0,SZ
OUT='/tmp/mh/assets/'; os.makedirs(OUT,exist_ok=True)
AGE=['heavy','light','soft','old']; FACE=['african','asian','caucasian','jaw','narrow','long','round','cheeks','nose_wide','nose_long','nose_snub','lips','mouth_wide','eyes_big','eyes_tilt','brow_heavy','power']
HAIR=['short01','short04','afro01','ponytail01','braid01','long01','bob02']
yup=lambda v:np.column_stack([v[:,0],v[:,2],-v[:,1]])
class W:
    def __init__(s): s.b=bytearray()
    def u8(s,v): s.b+=struct.pack('<B',v)
    def u16(s,v): s.b+=struct.pack('<H',v)
    def arr(s,a,t): s.b+=np.ascontiguousarray(a).astype(t).tobytes()
    def st(s,x): e=x.encode(); s.u16(len(e)); s.b+=e
    def pos(s,v): q=np.round((yup(v)-[0,.9,0])*20000); assert np.abs(q).max()<32767; s.arr(q,'<i2')
    def delta(s,v): q=np.round(yup(v)*100000); assert np.abs(q).max()<32767,np.abs(v).max(); s.arr(q,'<i2')
def split(F,uv=None):
    """Triangles, with vertices split where the texture has a seam: (source vertex, uv, triangles)."""
    key={};src=[];T=[];tri=[]
    for f in F:
        q=[]
        for c in f:
            k=c if uv is not None else (c,0)
            if k not in key: key[k]=len(src); src.append(k[0]); T.append(uv[k[1]] if uv is not None else (0,0))
            q.append(key[k])
        tri+=[(q[0],q[i],q[i+1]) for i in range(1,len(q)-1)]
    return np.array(src),np.array(T,'f8'),np.array(tri)
def pack(sex):
    z=shapes(sex); B=Body(sex); full=z['full'].astype('f8'); bn=B.bn; w=W(); w.b+=b'ESFA'; w.u8(1)
    g=open(f'/tmp/mh/base/real_{sex}.glb','rb').read(); n=struct.unpack('<I',g[12:16])[0]; j=json.loads(g[20:20+n]); buf=g[28+n:]
    sk=j['skins'][0]; nd=j['nodes']; assert sorted(sk['joints'])==list(range(53)); w.st(','.join(json.dumps(x,separators=(',',':')) for x in nd[:53])); rootn=[c for c in nd[55]['children'] if c<53]; assert len(rootn)==1; w.u8(rootn[0]); assert 'translation' not in nd[55] and 'rotation' not in nd[55]
    w.u8(53); w.arr(np.array(sk['joints']),'u1'); a=j['accessors'][sk['inverseBindMatrices']]; v=j['bufferViews'][a['bufferView']]; w.b+=buf[v['byteOffset']:v['byteOffset']+53*64]
    names=[nd[i]['name'] for i in sk['joints']]; col=[bn.index(x) for x in names]; WT=z['W'][:13380][:,col]
    o=np.argsort(-WT,1)[:,:4]; ww=np.take_along_axis(WT,o,1); ww/=ww.sum(1,keepdims=True); q=np.floor(ww*255).astype(int); q[:,0]+=255-q.sum(1)
    w.u16(13380); w.pos(full[:13380]); w.arr(o,'u1'); w.arr(q,'u1')
    # Shapes move the chest and the belly as smooth areas: clothes follow the same points and would show every detail of the skin.
    front=(B.arm<.4)&(B.V[:,1]<B.B['spine_02'][1])
    def smooth(d):
        d=d.astype('f8')
        for c in B.spots: d=span(B.V,d,c,front)
        return d
    for k in AGE: w.delta(smooth(z['s|'+k][:13380]))
    w.u8(len(FACE))
    for k in FACE:
        d=smooth(z['s|'+k][:13380]); i=np.where(np.abs(d).max(1)>2e-5)[0]; w.st(k); w.u16(len(i)); w.arr(i,'<u2'); w.delta(d[i])
    # parts
    P=[]
    def part(name,X,ref,wt,uv,tri,zones,shade,hide=None,low=None,own=None):
        p=W(); p.st(name); p.u16(len(X)); p.pos(X); p.arr(ref,'<u2'); q=np.round(wt[:,:2]*255).clip(0,255); q[:,1]=np.minimum(q[:,1],255-q[:,0]); p.arr(q,'u1'); p.u8(uv is not None)
        if uv is not None: p.arr(np.round(np.column_stack([uv[:,0],1-uv[:,1]]).clip(0,1)*65535),'<u2')
        p.arr(np.round(shade*255).clip(0,255),'u1'); zs=sorted(set(zones)); p.u8(len(zs))
        for k in zs: t=tri[zones==k]; p.u8(k); p.u16(len(t)); p.arr(t,'<u2')
        for h in(hide,low):
            p.u8(h is not None)
            if h is not None: p.arr(np.packbits(h,bitorder='little'),'u1')
        p.u8(own is not None)
        if own is not None: [p.delta(own[k]) for k in AGE+FACE]
        P.append(p.b); print(sex,name,len(X),len(tri),len(p.b)//1024,'KB')
    d=json.load(open(f'/tmp/mh/run/{sex}_mesh.json')); uv=[];F=[]
    ix={}
    for p in d['polys']:
        f=[]
        for u,v_,i in p:
            k=(round(u,6),round(v_,6))
            if k not in ix: ix[k]=len(uv);uv.append((u,v_))
            f.append((i,ix[k]))
        F.append(f)
    s,T,tri=split(F,uv); # the front of the face has a picture of its own (face.py): zone 1, with its own points and texture places
    fu=(T[:,0]-X0)/SZ; fv=(1-T[:,1]-Y0)/SZ; ins=(fu>.004)&(fu<.996)&(fv>.004)&(fv<.996); zf=ins[tri].all(1); ids=np.unique(tri[zf]); new=np.full(len(s),-1); new[ids]=len(s)+np.arange(len(ids))
    s=np.append(s,s[ids]); T=np.vstack([T,np.column_stack([fu[ids],1-fv[ids]])]); tri=tri.copy(); tri[zf]=new[tri[zf]]
    one=np.column_stack([np.ones(len(s)),np.zeros((len(s),2))]); part('body',full[s],np.column_stack([s]*3),one,T,tri,zf.astype(int),np.ones(len(s)))
    X,cr,cw,cu,ct,long_=crop(B,full,sex,s,T,tri); part('crop',X,cr,cw,cu,ct,np.zeros(len(ct),int),long_)
    def asset(name,path):
        a=mhclo.load(path); X,_=fit(a,full,z)
        if name.startswith('brow'):   # brows of the pack slant down to the nose, which looks angry: turn them to a calm arch, on the forehead
            from scipy.interpolate import LinearNDInterpolator as LI; V=full[:13380]; q=(B.head>.9)&(V[:,1]<np.sort(X[:,1])[-1]+.02)&(np.abs(V[:,2]-X[:,2].mean())<.05); sf=LI(V[q][:,[0,2]],V[q][:,1]); y0=sf(X[:,0],X[:,2])
            for sg in(1,-1):
                i=X[:,0]*sg>0; x=X[i,0]*sg; zz=X[i,2]; lo_,hi_=np.quantile(x,.02),np.quantile(x,.98); t=(x-lo_)/(hi_-lo_); a_=np.array([x[t<.22].mean(),zz[t<.22].mean()]); b_=np.array([x[(t>.5)&(t<.75)].mean(),zz[(t>.5)&(t<.75)].mean()]); an=np.arctan2(b_[1]-a_[1],b_[0]-a_[0]); r=np.clip((np.radians(10 if sex=='female' else 8))-an,-.14,.05); c=np.array([x.mean(),zz.mean()]); dx,dz=x-c[0],zz-c[1]; X[i,0]=sg*(c[0]+dx*np.cos(r)-dz*np.sin(r)); X[i,2]=c[1]+dx*np.sin(r)+dz*np.cos(r)+(.0016 if sex=='female' else .0008)
                if sg>0: print(name,'slant',np.degrees(an).round(1))
            y1=sf(X[:,0],X[:,2]); X[:,1]+=np.where(np.isfinite(y1-y0),y1-y0,0)
        s,T,tri=split(a['F'],a['T']); r=a['ref'].copy(); wt=a['w'].copy(); bad=(r>=13380).any(1)|(wt<-1e-6).any(1)|(np.abs(wt.sum(1)-1)>.02)
        own=None
        if name=='eyes': own={k:(z['s|'+k].astype('f8')[a['ref']]*a['w'][...,None]).sum(1)[s] for k in AGE+FACE}; bad[:]=True; sel=B.head>.98
        else: sel=(B.arm<.4)&(B.V[:,2]>B.waist)
        if bad.any(): r[bad],wt[bad]=bind(B,X[bad],sel)
        o=np.argsort(-wt,1); r=np.take_along_axis(r,o,1); wt=np.take_along_axis(wt,o,1); part(name,X[s],r[s],wt[s],T,tri,np.zeros(len(tri),int),np.ones(len(s)),own=own); return (a['tex'] or [''])[0]
    tex={'eyes':asset('eyes',P_+'eyes/low-poly/low-poly.mhclo')}
    for i in range(1,13): tex[f'brow{i:02d}']=asset(f'brow{i:02d}',P_+f'eyebrows/eyebrow{i:03d}/eyebrow{i:03d}.mhclo')
    for i in(1,2): tex[f'lash{i:02d}']=asset(f'lash{i:02d}',P_+f'eyelashes/eyelashes0{i}/eyelashes0{i}.mhclo')
    for h in HAIR: tex[h]=asset(h,glob.glob(P_+f'hair/{h}/*.mhclo')[0])
    from clothes import edges
    for k,c in pickle.load(open(f'/tmp/mh/out/clothes_{sex}.pkl','rb')).items():
        s=np.arange(len(c['X'])); tri=[];zn=[]
        for f,gk in zip(c['F'],c['G']): 
            for i in range(1,len(f)-1): tri.append((f[0],f[i],f[i+1])); zn.append(gk)
        E=edges(c['F']); X=c['X']; nb=np.column_stack([np.bincount(E[:,0],X[E[:,1],q_],len(X)) for q_ in range(3)])/np.maximum(np.bincount(E[:,0],minlength=len(X)),1)[:,None]
        N=np.zeros_like(X)
        for t in tri: q_=np.cross(X[t[1]]-X[t[0]],X[t[2]]-X[t[0]]); N[list(t)]+=q_
        N/=np.maximum(np.linalg.norm(N,axis=1,keepdims=True),1e-12); conc=((nb-X)*N).sum(1); shade=c['shade']*(1-np.clip(conc*70,-.06,.35)); shade=np.clip(shade/1.06,.4,1)
        o=np.argsort(-c['w'],1); part('wear_'+k,X,np.take_along_axis(c['ref'],o,1),np.take_along_axis(c['w'],o,1),None,np.array(tri),np.array(zn),shade,c['hide'],c.get('hide_low'))
    w.u16(len(P)); [w.b.extend(p) for p in P]; open(OUT+f'parts_{sex}.bin','wb').write(w.b); print(sex,len(w.b)//1024,'KB'); return tex
P_='/tmp/mhpack/d/'
def over_line(x,y,z,m,sex):
    """Metres above the hairline: rounded at the forehead, a little back at the temples, down to the sideburns and the neck."""
    from scipy.interpolate import PchipInterpolator as PI
    k=.007 if sex=='male' else .003; fwd=y-m['front']
    line=PI([-.02,.020,.036,.050,.062,.073,.082,.092,.130,.260],[.056,.056,.058+k*.5,.058+k,.050+k*.5,.026,-.012,-.040,-.095,-.186])(fwd.clip(-.02,.26))
    return z-m['eye_z']-line+(.008 if sex=='female' else .003)*(1-sstep(.05,.075,fwd))
def crop(B,full,sex,s,T,tri):
    """The scalp for short hair: shade = how long the hair is, uv = metres from the crown on a map laid over the head (0.5 m wide)."""
    m=maps(sex); V=full[:13380]; ears=blur((m['ears']>.15).astype('f4'),3); R_=ears.shape[0]
    e=np.zeros(len(V)); px=(T[:,0]*(R_-1)).astype(int).clip(0,R_-1); py=((1-T[:,1])*(R_-1)).astype(int).clip(0,R_-1); np.maximum.at(e,s,ears[py,px])
    d=over_line(V[:,0],V[:,1],V[:,2],m,sex); on=(B.head>.5)&(e<.2)
    t=s[tri][np.unique(np.sort(s[tri],1),axis=0,return_index=True)[1]]; t=t[on[t].all(1)&(d[t]>0).any(1)]
    # Each triangle in four, so that the hairline is smooth.
    pts={};new=[]
    def at(i,j): return pts.setdefault((min(i,j),max(i,j)),len(pts))
    for i,j,k in t: q=at(i,i),at(j,j),at(k,k),at(i,j),at(j,k),at(k,i); new+=[(q[0],q[3],q[5]),(q[3],q[1],q[4]),(q[5],q[4],q[2]),(q[3],q[4],q[5])]
    ids=np.array(list(pts)); X=V[ids].mean(1); d=d[ids].mean(1); wt=np.column_stack([np.where(ids[:,0]==ids[:,1],1,.5),np.where(ids[:,0]==ids[:,1],0,.5),np.zeros(len(ids))])
    c=np.array([0,np.percentile(X[:,1],62),X[:,2].max()-.085]); q=X-c; q/=np.linalg.norm(q,axis=1,keepdims=True); a=np.arccos(q[:,2].clip(-1,1))*.095; f=np.arctan2(q[:,1],q[:,0]); uv=np.column_stack([a*np.cos(f),a*np.sin(f)])/.5+.5
    return X,np.column_stack([ids,ids[:,0]]),wt,uv,np.array(new),sstep(-.002,.018,d)
def textures(sex,tex):
    m=maps(sex);A=m['A'];x,y,z,arm,head,along=(A[...,i] for i in range(6)); cov=m['cov']; ez=m['eye_z'];ax=np.abs(x);H=head>.5;fwd=y-m['front']; fine=np.random.default_rng(1).random((RES,RES)).astype('f4')
    ears=blur((m['ears']>.15).astype('f4'),3)>.2; ao=m['ao']
    d_=over_line(x,y,z,m,sex)+.0022*np.sin(x*210+1)+.0016*np.sin(x*390+z*120); sc=H&cov&(d_>0)&~ears; nb=lambda a,r:blur(a.astype('f4')*cov,r)/np.maximum(blur(cov.astype('f4'),r),.02); sm=nb(sc,5)*(.06+.94*sstep(.50,.99,nb(sc,16))**1.3)   # hair gets thinner towards the forehead
    zz=np.where(cov,z,0); c=cov.copy()   # height beyond the seams too, where the picture is blended
    for _ in range(12):
        for d,v in((1,0),(-1,0),(1,1),(-1,1)): r_=np.roll(c,d,v)&~c; zz[r_]=np.roll(zz,d,v)[r_]; c|=r_
    c=blur(cov.astype('f4'),5)>.93; sm=np.where(c,sm,0)   # the same along the seam at the back of the head, or skin shows as a line
    for _ in range(30):
        for d,v in((1,0),(-1,0),(1,1),(-1,1)): r_=np.roll(c,d,v)&~c; sm[r_]=np.roll(sm,d,v)[r_]; c|=r_
    fore=H&cov&(np.abs(z-ez-.045)<.008)&(fwd<.03); wide=blur((H&cov&(z>ez+.045)|H&cov&(fwd>.075)&(z>ez-.07)&~ears).astype('f4'),6)[...,None]
    lips=blur((m['lips']>.2).astype('f4'),2); mz=z[(m['lips']>.5)&cov].mean(); area=H&cov&(fwd<.105)&(z<mz+.008+.75*np.maximum(0,ax-.036))&~ears; edge=nb(area&(z>mz-.075),9)
    mous=(np.exp(-((z-mz-.0165)/.0065)**2)*(ax<.031)*(fwd<.04)*H).astype('f4'); chin=np.exp(-(ax/.020)**4)*(z<mz-.010)
    keep=1-lips*.97; save=lambda a,n:Image.fromarray((np.stack(a,-1).clip(0,1)*255).astype('u1')).resize((512,512),Image.LANCZOS).save(OUT+n,quality=88,subsampling=0)
    save([sm,sm*(.34+.64*sstep(ez-.030,ez+.055,zz)),blur(edge,1.5)*keep],f'hairmask_{sex}.jpg'); save([blur(np.maximum(edge*chin,mous),1.5)*keep,blur(mous,1.5)*keep,np.zeros_like(mous)],f'beardmask_{sex}.jpg')
    d=dict(top='crop' if sex=='female' else 'bare',bottom='short'); bot,tp=garments(d,x,y,z,arm,head,along,m); u=np.maximum(bot,tp)[...,None]*cov[...,None]
    for anc in('african','asian','caucasian'):
        img=photo(anc,sex)*(.62+.38*ao**1.1)[...,None]; fc=np.median(img[fore],0); img=img*(1-wide*.92)+fc*(.9+.1*fine[...,None])*(.75+.25*ao[...,None])*wide*.92
        img=img*(1-u)+np.array([.10,.10,.12])*u*(.6+.4*ao[...,None]); c=cov.copy()
        for _ in range(8):
            a=np.zeros_like(img);q=np.zeros(c.shape,'f4')
            for s,v in((1,0),(-1,0),(1,1),(-1,1)): a+=np.roll(img,s,v)*np.roll(c,s,v)[...,None];q+=np.roll(c,s,v)
            g=(~c)&(q>0); img[g]=a[g]/q[g][:,None]; c|=g
        img[~c]=img[c].mean(0); Image.fromarray((img.clip(0,1)*255).astype('u1')).save(OUT+f'skin_{anc}_{sex}.jpg',quality=86)
    if sex=='male':
        for k,p in tex.items():
            if k=='eyes': continue
            size=768 if k in HAIR else 256; a=np.asarray(Image.open(p).convert('RGBA').resize((size,size),Image.LANCZOS),'f4')/255; L=a[...,:3].mean(-1); al=(a[...,3]>.3).astype('f4')
            q=lambda x:np.asarray(Image.fromarray((x*255).astype('u1')).filter(ImageFilter.GaussianBlur(size//60)),'f4')/255
            lo=q(L*al)/np.maximum(q(al),.02); kk=((L+.02)/(lo+.02)).clip(.3,2.2); big=(lo/max(1e-3,L[al>0].mean())).clip(.6,1.5); v=(kk**1.5*big**.5/2.2).clip(0,1) if k in HAIR else np.full_like(L,.45); v=np.where(al>0,v,.45)
            im=Image.fromarray((np.dstack([v,v,v,a[...,3]])*255).astype('u1'),'RGBA'); im.save(OUT+k+'.webp',quality=72,alpha_quality=70,exact=True,method=5)
        # the iris of the photo in natural colours: fibres from the photo, a warm ring at the pupil and a dark rim
        yy,xx=np.mgrid[0:512,0:512]/512; base=dict(brown=(.30,.150,.070),brownlight=(.52,.33,.13),blue=(.36,.52,.68),green=(.40,.46,.24),grey=(.50,.55,.58),bluegreen=(.30,.52,.52),deepblue=(.18,.32,.58))
        for e in base:
            a=np.asarray(Image.open(P_+f'eyes/materials/grey_eye.png').convert('RGB').resize((512,512),Image.LANCZOS),'f4')/255; out=a*np.array([1.0,.975,.96],'f4')*1.0
            for cx,cy in((102/350,248/350),(248/350,104/350)):
                r=np.hypot(xx-cx,yy-cy)/.129; k_=.1165/.129; mi=lambda q,c_:((c_+(q-c_)*k_)*512).astype(int).clip(0,511); L=a.mean(-1)[mi(yy,cy),mi(xx,cx)]; q=(r<1.12); f=(L/ .60).clip(.25,1.5)**1.35; c=np.array(base[e])[None,None]*f[...,None]; w=np.exp(-((r-.42)/.16)**2)[...,None]*(.5 if e!='brown' else .35); c=c*(1-w)+np.array([.55,.36,.14])*f[...,None]*w*.9
                rim=1-.78*sstep(.74,1.0,r); c=c*rim[...,None]*(1+.35*(yy-cy)[...,None]/.1165*(r<1)[...,None]); c=c*(1-sstep(.36,.31,r)[...,None])+.008*sstep(.36,.31,r)[...,None]; k=sstep(1.08,.98,r)[...,None]; out=out*(1-k)+c*k
            Image.fromarray((out.clip(0,1)*255).astype('u1')).save(OUT+f'eye_{e}.jpg',quality=90)
if __name__=='__main__': t=pack(sys.argv[1]); textures(sys.argv[1],t); import face; face.run(sys.argv[1])
