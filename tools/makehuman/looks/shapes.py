import os,sys
SEX=sys.argv[1];PART=int(sys.argv[2]);sys.argv=['x','/tmp/mh/run']
src=open('/tmp/pr22/tools/makehuman/build.py').read().split("def render(path):")[0]
hook='''    global LASTFULL
    k_=h.shape_key_add(name="MIX_",from_mix=True); LASTFULL=np.empty(len(k_.data)*3,'f4'); k_.data.foreach_get('co',LASTFULL); LASTFULL=LASTFULL.reshape(-1,3).astype('f8'); h.shape_key_remove(k_)
'''
a='    rig = HumanService.add_builtin_rig(h, "game_engine")\n'; assert a in src
import numpy as np
exec(src.replace(a,hook+a)); exec(open('/tmp/pr22/tools/makehuman/morphs.py').read())
fg=open('/tmp/mh/facegen.py').read(); exec(fg[fg.index('def lr('):fg.index('base=_snapshot')])
ALL={**{k:(m,d,e) for k,(m,d,e) in SHAPES.items()},**{k:(c,1.25 if k=='power' else 1.,e) for k,(c,e) in F.items()}}
root,body=build(SEX,BODIES[SEX]); base=_snapshot(root,body); full=LASTFULL
print('match',np.abs(full[:13380]-base['body']).max(),full.shape)
bn=[b.name for b in root.data.bones]
from mathutils.kdtree import KDTree
kd=KDTree(13380); [kd.insert(v,i) for i,v in enumerate(full[:13380])]; kd.balance()
near=np.array([i if i<13380 else kd.find(full[i])[1] for i in range(len(full))]); W=base['wb'][near]
hk=np.array([1. if n in('Head','neck_01') else 0. for n in bn])
out={}
if PART==0:
    me=body.data;uv=me.uv_layers.active.data
    out=dict(full=full,W=W.astype('f4'),near=near,heads=base['heads'],bones=np.array(bn),eyes=base['eyes'],we=base['we'])
for n in list(ALL)[PART::4]:
    c,d,e=ALL[n]; s=_snapshot(*build(SEX,{**BODIES[SEX],**c},d,e)); mv=s['heads']-base['heads']
    f=LASTFULL-full-W@mv; y=s['eyes']-base['eyes']-base['we']@mv
    if n=='old': f*=(W@base['keep'])[:,None]
    elif n in F and n!='power': f*=(W@hk)[:,None]
    out['s|'+n]=f.astype('f4'); out['e|'+n]=y.astype('f4')
np.savez(f'/tmp/mh/out/all_{SEX}_{PART}.npz',**out); print('OK',len(out))
