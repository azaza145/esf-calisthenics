"""Reads MakeHuman clothes files: every vertex is a mix of three body vertices plus a scaled offset, so an asset follows
any body offset linearly. Also returns the OBJ faces and UVs."""
import numpy as np, os, glob
def load(path):
    d=os.path.dirname(path); ref=[];w=[];off=[];mode=None;sc={};obj=mat=None;dele=[]
    for l in open(path,encoding='utf-8',errors='replace'):
        p=l.split()
        if not p or p[0].startswith('#'): continue
        if p[0] in('x_scale','y_scale','z_scale'): sc[p[0][0]]=(int(p[1]),int(p[2]),float(p[3]));continue
        if p[0]=='obj_file': obj=p[1];continue
        if p[0]=='material': mat=p[1];continue
        if p[0]=='verts': mode='v';continue
        if p[0]=='delete_verts': mode='d';continue
        if mode=='v':
            try: n=[float(x) for x in p]
            except ValueError: continue
            if len(n)==1: ref.append([int(n[0])]*3);w.append([1,0,0]);off.append([0,0,0])
            elif len(n)>=9: ref.append([int(x) for x in n[:3]]);w.append(n[3:6]);off.append(n[6:9])
        elif mode=='d': dele+=p
    V=[];T=[];F=[]
    for l in open(os.path.join(d,obj)):
        p=l.split()
        if not p: continue
        if p[0]=='v': V.append([float(x) for x in p[1:4]])
        elif p[0]=='vt': T.append([float(x) for x in p[1:3]])
        elif p[0]=='f': F.append([tuple(int(x or 0)-1 for x in (q.split('/')+['0'])[:2]) for q in p[1:]])
    tex=[f for f in glob.glob(d+'/*.png') if not any(k in f for k in('_ao','_normal','_bump','_spec'))]
    return dict(ref=np.array(ref),w=np.array(w),off=np.array(off),sc=sc,V=np.array(V),T=np.array(T),F=F,tex=tex,dele=dele)
if __name__=='__main__':
    for f in sorted(glob.glob('hair/*/*.mhclo')+glob.glob('eyebrows/eyebrow00[1-3]/*.mhclo')+glob.glob('eyelashes/*/*.mhclo')+glob.glob('clothes/s*/*.mhclo')+glob.glob('clothes/female_sp*/*.mhclo')):
        a=load(f); print(f.split('/')[1],len(a['ref']),len(a['V']),'max',a['ref'].max() if len(a['ref']) else None,'outside body',(a['ref'].reshape(-1,3)>=13380).any(1).sum(),'faces',len(a['F']),a['sc'].get('x'),[os.path.basename(t) for t in a['tex']])
