# Position/arm/head/normal-free maps in UV space per sex, from tex.py's rasteriser.
import sys,os,json; sys.argv=['x','/tmp/mh/run']; os.environ['MPFB_SRC']='/tmp/mh/mpfb2/src'
s=open('/tmp/pr22/tools/makehuman/tex.py').read().split('for sex in ["male"')[0]; exec(s)
sex=os.environ['SEX']; d=json.load(open(f'/tmp/mh/run/{sex}_mesh.json')); B,V,dom=d['bones'],np.array(d['verts'],np.float32),d['dom']
arm=np.array([1. if b.startswith(('upperarm','lowerarm','hand','thumb','index','middle','ring','pinky')) else 0. for b in dom],np.float32)
cont=np.load(f'/tmp/mh/out/all_{sex}_0.npz'); W=cont['W'][:13380]; bn=[str(b) for b in cont['bones']]; arm=W[:,[j for j,b in enumerate(bn) if b.split('_')[0] in('upperarm','lowerarm','hand','thumb','index','middle','ring','pinky')]].sum(1).astype(np.float32)
side=np.array([ (np.dot(v-np.array(B['upperarm_l' if v[0]>0 else 'upperarm_r']),np.array(B['hand_l' if v[0]>0 else 'hand_r'])-np.array(B['upperarm_l' if v[0]>0 else 'upperarm_r']))/np.sum((np.array(B['hand_l'])-np.array(B['upperarm_l']))**2)) for v in V],np.float32)
head=np.array([1. if b=='Head' else 0. for b in dom],np.float32)
A,cov=raster(d,np.column_stack([V,arm,head,side]))
R={n:region(n) for n in('lips','eyelids','ears','fingernails','toenails')}
ao=np.asarray(Image.open(f'/tmp/mh/run/{sex}_ao.png').convert('L').resize((RES,RES)),np.float32)/255
eyes=np.array(d['eyes']); np.savez(f'/tmp/mh/out/pos_{sex}.npz',A=A,cov=cov,ao=ao,eye_z=eyes[:,2].mean(),front=V[np.array(dom)=='Head'][:,1].min(),**R,**{'b_'+k:np.array(v) for k,v in B.items()})
print(sex,'ok',cov.mean())
