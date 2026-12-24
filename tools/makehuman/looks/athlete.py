"""One number in, one athlete out. dna() picks the parts, skin() paints the texture, build_mesh() mixes the shapes."""
import numpy as np, os, sys, glob, colorsys
from PIL import Image, ImageFilter
sys.path.insert(0,'/tmp/mh'); import mhclo
P='/tmp/mhpack/d/'; RES=1024
TRAITS=['jaw','narrow','long','round','cheeks','nose_wide','nose_long','nose_snub','lips','mouth_wide','eyes_big','eyes_tilt','brow_heavy']
HAIRC={'black':(.035,.03,.03),'darkbrown':(.10,.062,.04),'brown':(.20,.12,.07),'auburn':(.30,.12,.05),'blond':(.47,.35,.21),'platinum':(.62,.57,.49),'grey':(.42,.42,.43),
 'red':(.55,.06,.06),'blue':(.05,.13,.36),'violet':(.33,.10,.52),'teal':(.03,.40,.40)}
OUT=[(.80,.98,.24),(.16,.71,.97),(1.,.33,.44),(1.,.70,.0),(.70,.53,1.),(.15,.78,.66),(.93,.93,.95),(.09,.09,.11),(.78,.10,.13),(.13,.19,.42)]
HAIR_M=['none','buzz','fade','short01','short02','short04','afro01','ponytail01','long01']; HAIR_F=['ponytail01','braid01','long01','afro01','short01','short02','short04']
def dna(seed,sex=None,**over): return {**_dna(seed,sex),**over}
def _dna(seed,sex=None):
    r=np.random.default_rng(seed); pick=lambda a,p=None:a[r.choice(len(a),p=None if p is None else np.array(p)/sum(p))]
    sex=sex or pick(['male','female']); anc=pick(['african','asian','caucasian']); mix=pick(['african','asian','caucasian'])
    a={k:0. for k in('african','asian','caucasian')}; m=r.uniform(0,.45); a[anc]+=.95*(1-m); a[mix]+=.95*m
    w=dict(a)
    for t in r.permutation(TRAITS)[:r.integers(4,8)]: w[t]=float(r.uniform(.2,.75))*(.4 if t=='brow_heavy' else 1)
    if w.get('narrow',0) and w.get('jaw',0): del w['narrow' if sex=='male' else 'jaw']
    if w.get('long',0) and w.get('round',0): del w['round']
    if w.get('nose_long',0) and w.get('nose_snub',0): del w['nose_snub']
    b=r.random(); 
    if b<.25: w['power']=float(r.uniform(.15,.45))
    elif b<.75: w['light']=float(r.uniform(.25,.7))
    elif b<.6: w['heavy']=float(r.uniform(.15,.35))
    if r.random()<.08: w['old']=float(r.uniform(.3,.55))
    dark=a['african']+a['asian']>.5
    hc=pick(['black','darkbrown'],[3,1]) if dark else pick(['black','darkbrown','brown','auburn','blond'],[1,3,3,1,2])
    if r.random()<.10: hc=pick(['platinum','red','blue','violet','teal'])
    if 'old' in w: hc='grey'
    if sex=='male': hair=pick(HAIR_M,[1,2,3,3,2,3,(3 if anc=='african' else .3),.7,.4])
    else: hair=pick(HAIR_F,[4,3,3,(3 if anc=='african' else .3),1,1,1])
    top=pick(['bare','tank','tee','long'],[3,3,3,1]) if sex=='male' else pick(['crop','tank','tee','long'],[4,3,1.5,1.5]); c1=int(r.integers(10)); c2=int((c1+r.integers(1,10))%10); c3=pick([7,7,9,6,c2]); c3=c3 if c3!=c1 else (6 if c1==7 else 7)
    return dict(seed=seed,sex=sex,anc=anc,w=w,tone=float(r.uniform(-1,1)),mix=m,mixanc=mix,hair=hair,hairc=hc,brow=int(r.integers(1,13)),lash=1+int(r.integers(4)),
      beard=pick(['none','stubble','short','full','goatee','moustache'],[4,3,2.5,1.5,1.2,.6]) if sex=='male' else 'none',
      eye=pick(['brown','brownlight'],[3,1]) if dark else pick(['brown','brownlight','blue','green','grey','bluegreen','deepblue'],[3,2,2,1.5,1,1,1]),
      top=top,c1=c1,c2=c2,c3=c3,shoe=pick(['none','white','black','c1','c2'],[1,3,2,2,2]),
      bottom=pick(['shorts','mid','leggings','shortleg'],[4,3,2,2]) if sex=='male' else pick(['mid','leggings','short'],[2,4,1.5]),
      stripe=pick(['none','side','band','chest','two'],[2,3,2,2,2]),height=float(r.normal(.985 if sex=='male' else 1.03,.025)))
_c={}
def cached(k,f):
    if k not in _c: _c[k]=f()
    return _c[k]
def blur(x,r): return np.asarray(Image.fromarray((x.clip(0,1)*255).astype('u1')).filter(ImageFilter.GaussianBlur(r)),'f4')/255
def sstep(a,b,x): t=np.clip((x-a)/(b-a),0,1); return t*t*(3-2*t)
def photo(anc,sex):
    f=glob.glob(P+f'skins/young_{anc}_{sex}/*.png')[0]; return cached(f,lambda:np.asarray(Image.open(f).convert('RGB').resize((RES,RES),Image.LANCZOS),'f4')/255)
def maps(sex): return cached('m'+sex,lambda:dict(np.load(f'/tmp/mh/out/pos_{sex}.npz')))
def garments(d,x,y,z,arm,head,along,m):
    """Soft cloth masks from body positions; works for pixels and for vertices."""
    kn=m['b_calf_l'][2];hp=m['b_thigh_l'][2];pv=m['b_pelvis'][2];an=m['b_foot_l'][2];cl=m['b_clavicle_l'][2];s2=m['b_spine_02'][2]
    top_z=pv+.10; bz={'shorts':kn+.42*(hp-kn),'mid':kn+.10*(hp-kn),'short':kn+.66*(hp-kn),'shortleg':kn+.66*(hp-kn),'leggings':an+.155}[d['bottom']]
    body=sstep(.52,.48,arm)*(head<.5); bot=body*sstep(bz-.0012,bz+.0012,z)*sstep(top_z+.0012,top_z-.0012,z)
    ax=np.abs(x); sh=np.abs(m['b_upperarm_l'][0]); t=d['top']; front=sstep(.03,-.03,y-m['b_neck_01'][1]); zt=cl+.085
    fd,bd=({'crop':.150,'tank':.140}.get(t,.095),.105 if t in('crop','tank') else .05); dep=bd+(fd-bd)*front; nw={'crop':.082,'tank':.080}.get(t,.070)
    e=np.sqrt((ax/nw)**2+(np.maximum(zt-z,0)/dep)**2); neck=sstep(.99,1.01,e)*(z<zt+.03)
    if t=='bare': tp=np.zeros_like(z)
    else:
        lo=s2+.045 if t=='crop' else top_z-.02; aw=sstep(.48,.52,arm); core=(head<.5)*sstep(lo,lo+.002,z)*neck; tp=body*core
        if t in('crop','tank'):
            wd=sh*(.80 if t=='tank' else .74); arm_hole=wd+.35*np.maximum(0,cl-.075-z)**1.0*1.6; tp=tp*sstep(arm_hole+.0015,arm_hole-.0015,ax)
        else: L_=.30 if t=='tee' else .93; tp=(1-aw)*core+aw*sstep(L_,L_-.003,along)
    return bot,tp
def skin(d):
    m=maps(d['sex']);A=m['A'];x,y,z,arm,head,along=(A[...,i] for i in range(6)); cov=m['cov'];r=np.random.default_rng(d['seed']+7)
    img=photo(d['anc'],d['sex'])*(1-d['mix'])+photo(d['mixanc'],d['sex'])*d['mix']
    img=img*(1+.13*d['tone'])*np.array([1,1-.02*d['tone'],1-.05*d['tone']],'f4')
    ao=m['ao'];img=img*(.62+.38*ao**1.1)[...,None]
    fwd=y-m['front']; ez=m['eye_z'];ax=np.abs(x);H=head>.5;hc=np.array(HAIRC[d['hairc']],'f4')
    n=np.asarray(Image.fromarray((r.random((RES,RES//5))*255).astype('u1')).resize((RES,RES),Image.BILINEAR),'f4')/255; fine=r.random((RES,RES)).astype('f4')
    ears=blur((m['ears']>.15).astype('f4'),3)>.2
    # scalp hair: a fade is dense on top and thins towards the ears
    line=ez+.060-np.minimum(fwd,.08)*.33+.006*np.cos(ax*60); sc=H&cov&((z>line)|((fwd>.088)&(z>ez-.045-(fwd-.088)*.7)))&~ears; sm=blur(sc.astype('f4'),5)
    # The photos carry a shaved scalp of their own: even it out to forehead colour first.
    fore=H&cov&(np.abs(z-ez-.045)<.008)&(fwd<.03); fc=np.median(img[fore],0) if fore.any() else np.array([.6,.45,.38]); wide=blur((H&cov&(z>ez+.045)|H&cov&(fwd>.075)&(z>ez-.07)&~ears).astype('f4'),6)[...,None]
    img=img*(1-wide*.92)+fc*(.9+.2*fine[...,None]*.5)*(.75+.25*ao[...,None])*wide*.92
    hd=d['hair']; dens={'none':.10,'buzz':.80}.get(hd,.90)
    if hd=='fade': dens=.12+.86*sstep(ez+.012,ez+.075,z)
    k=(sm*dens*(.72+.45*fine)).clip(0,1)[...,None]; img=img*(1-k)+hc*(.7+.9*n[...,None])*k
    if d['beard']!='none':
        hc=hc if d['hairc'] in('black','darkbrown','brown','auburn','blond','grey') else np.array(HAIRC['darkbrown'],'f4')
        lips=blur((m['lips']>.2).astype('f4'),2); mz=z[(m['lips']>.5)&cov].mean(); jaw=m['b_Head'][2]
        area=H&cov&(fwd<.105)&(z<mz+.008+.75*np.maximum(0,ax-.036))&~ears
        edge=blur((area&(z>mz-.075)).astype('f4'),9)
        mous=np.exp(-((z-mz-.0165)/.0065)**2)*(ax<.031)*(fwd<.04); chin=np.exp(-(ax/.020)**4)*(z<mz-.010)
        g={'stubble':np.maximum(edge*.30,mous*.30),'short':np.maximum(edge*.72,mous*.75),'full':np.maximum(edge*1.,mous),'goatee':np.maximum(edge*chin,mous)*.95+edge*.12,'moustache':mous+edge*.10}[d['beard']]
        g=blur(g.clip(0,1).astype('f4'),1.5)*(1-lips*.97)*((fine>.25)*.35+.68)
        g=g.clip(0,1)[...,None]; img=img*(1-g)+hc*(.7+.8*n[...,None])*g
    bot,tp=garments(d,x,y,z,arm,head,along,m)
    if d.get('wbot'): bot=bot*0;tp=tp*0 #NOCLOTH
    c1=np.array(OUT[d['c1']]);c2=np.array(OUT[d['c2']])
    def fabric(c): return c*(.50+.50*ao[...,None]**1.2)*(.94+.08*fine[...,None])
    fao=blur(ao,7)[...,None]; fabric=lambda c:c*(.52+.48*fao**1.2)*(.95+.07*fine[...,None]); cb=fabric(np.array(OUT[d['c3']])); ct=fabric(c1)
    acc=fabric(c2); yy=np.abs(y-m['b_calf_l'][1])
    if d['stripe']=='side': s=((ax>m['b_thigh_l'][0]*.9)&(np.abs(y-m['b_thigh_l'][1]+.005)<.014)&(z<m['b_thigh_l'][2]+.12))[...,None]; cb=np.where(s,acc,cb)
    if d['stripe'] in('band','two'): cb=np.where((z>m['b_pelvis'][2]+.062)[...,None],acc,cb)
    if d['stripe']=='chest': ct=np.where((np.abs(z-m['b_spine_03'][2]-.02-.0*ax)<.022)[...,None],acc,ct)
    bot=(bot*cov)[...,None];tp=(tp*cov)[...,None]; img=img*(1-tp)+ct*tp; img=img*(1-bot)+cb*bot
    c=cov.copy(); 
    for _ in range(10):
        a=np.zeros_like(img);q=np.zeros(c.shape,'f4')
        for s,v in((1,0),(-1,0),(1,1),(-1,1)): a+=np.roll(img,s,v)*np.roll(c,s,v)[...,None];q+=np.roll(c,s,v)
        g=(~c)&(q>0); img[g]=a[g]/q[g][:,None]; c|=g
    return img.clip(0,1)
def shapes(sex):
    def f():
        z={}; [z.update(np.load(g)) for g in sorted(glob.glob(f'/tmp/mh/out/all_{sex}_*.npz'))]; return z
    return cached('s'+sex,f)
def mixed(d): 
    z=shapes(d['sex']); return z['full']+sum(w*z['s|'+k].astype('f8') for k,w in d['w'].items() if w>0)
def pose(z,F,pts,W,drop):
    """Lowers the arms from the A-pose; same weights as the game skeleton."""
    bn=[str(b) for b in z['bones']]; out=pts.copy()
    for sd,sg in(('_l',1),('_r',-1)):
        ids=[i for i,b in enumerate(bn) if b.endswith(sd) and b.split('_')[0] in('upperarm','lowerarm','hand','thumb','index','middle','ring','pinky')]
        p=z['heads'][bn.index('upperarm'+sd)]; t=np.radians(drop)*sg; R=np.array([[np.cos(t),0,np.sin(t)],[0,1,0],[-np.sin(t),0,np.cos(t)]])
        w=W[:,ids].sum(1,keepdims=True); out=out*(1-w)+((out-p)@R.T+p)*w
    return out
def fit(a,F,z):
    """Asset vertices on body F, and their bone weights."""
    ax={'x':0,'y':2,'z':1}; s={k:abs(F[v[0]][ax[k]]-F[v[1]][ax[k]])/v[2] for k,v in a['sc'].items()}
    o=a['off']; V=(F[a['ref']]*a['w'][...,None]).sum(1)+np.column_stack([o[:,0]*s['x'],-o[:,2]*s['z'],o[:,1]*s['y']])
    W=(z['W'][a['ref']]*a['w'][...,None]).sum(1); return V,W/np.maximum(W.sum(1,keepdims=True),1e-6)
