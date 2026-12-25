"""Close-up pictures of the face: a quarter of the skin photo at its full sharpness, masks, pores and shine."""
import numpy as np,sys; from PIL import Image,ImageFilter
from athlete import *; import mhclo
from athlete import _c
P_='/tmp/mhpack/d/'; OUT='/tmp/mh/assets/'; X0,Y0,SZ=780/1024,408/1024,244/1024   # the face on the body picture
def crop(a,n,mode=Image.LANCZOS):
    h,w=a.shape[:2]; b=(X0*w,Y0*h,(X0+SZ)*w,(Y0+SZ)*h); ch=[a] if a.ndim==2 else [a[...,i] for i in range(a.shape[2])]
    r=[np.asarray(Image.fromarray(np.ascontiguousarray(c,'f4')).resize((n,n),mode,box=b)) for c in ch]; return r[0] if a.ndim==2 else np.stack(r,-1)
def gb(a,s): 
    from scipy.ndimage import gaussian_filter as g; return g(a,s if a.ndim==2 else (s,s,0),mode='nearest')
def run(sex):
    m=maps(sex);A=m['A'];z=shapes(sex);full=z['full'].astype('f8')
    e=mhclo.load(P_+'eyes/low-poly/low-poly.mhclo'); E,_=fit(e,full,z); 
    pos=crop(A[...,:3],512,Image.BILINEAR); lid=np.zeros((512,512),'f4')
    for sg in(1,-1):
        Q=E[E[:,0]*sg>0]; c=(Q.max(0)+Q.min(0))/2; r=np.ptp(Q[:,2])/2; d=np.linalg.norm(pos-c,axis=-1)/r; f=pos[...,1]<c[1]; lid=np.maximum(lid,np.exp(-(np.maximum(d-1.0,0)/.075)**2)*f)
        print(sex,'eye r',r)
    fwd=pos[...,1]-m['front']; ax=np.abs(pos[...,0]); ez=float(m['eye_z']); zz=pos[...,2]
    lips=gb(crop(m['lips'],512),2).clip(0,1); fr=np.exp(-((zz-ez+.028)/.018)**2)*np.exp(-(np.maximum(ax-.02,0)/.022)**2)
    Image.fromarray((np.dstack([lips,gb(lid,1.2),fr]).clip(0,1)*255).astype('u1')).save(OUT+f'facemask_{sex}.jpg',quality=88,subsampling=0)
    ao=np.nan_to_num(crop(m['ao'],512),nan=1).clip(0,1)
    img0=None
    for anc in('african','asian','caucasian'):
        import glob; f=glob.glob(P_+f'skins/young_{anc}_{sex}/*.png')[0]; big=np.asarray(Image.open(f).convert('RGB'),'f4')/255
        im=crop(big,512)*(.62+.38*ao**1.1)[...,None]
        # the photo's own scalp shadow goes, as in the body picture
        cov=m['cov'];H=A[...,4]>.5; y=A[...,1]-m['front']; Z=A[...,2]; ears=blur((m['ears']>.15).astype('f4'),3)>.2
        w=crop(blur(((H&cov&(Z>ez+.045))|(H&cov&(y>.075)&(Z>ez-.07)&~ears)).astype('f4'),6),512)[...,None]
        fore=H&cov&(np.abs(Z-ez-.045)<.008)&(y<.03); fc=np.median((photo(anc,sex)*(.62+.38*m['ao']**1.1)[...,None])[fore],0)
        im=im*(1-w*.92)+fc*.95*(.75+.25*ao[...,None])*w*.92
        Image.fromarray((im.clip(0,1)*255).astype('u1')).save(OUT+f'face_{anc}_{sex}.jpg',quality=88)
        if anc=='caucasian': img0=crop(big,1024)
    L=img0.mean(-1); rng=np.random.default_rng(4)
    lip=np.asarray(Image.fromarray(lips.astype('f4')).resize((1024,1024))); fk=np.asarray(Image.fromarray(fr.astype('f4')).resize((1024,1024))); ld=np.asarray(Image.fromarray(lid.astype('f4')).resize((1024,1024)))
    # height: photo detail, pores (dark dots of uneven size) and the creases of the lips (across them: along u)
    hp=(L-gb(L,6)); hp=hp.clip(-.05,.05)*(1-ld)
    n=gb(rng.standard_normal((1024,1024)),1.6); n/=n.std(); pores=-np.maximum(n-1.0,0); n2=gb(rng.standard_normal((1024,1024)),3.2); n2/=n2.std()
    cr=gb(np.repeat(rng.standard_normal((1024,1)),1024,1)+rng.standard_normal((1024,1024))*3,0); 
    from scipy.ndimage import gaussian_filter as g; cr=g(cr,(2.2,9)); cr/=cr.std()
    h=hp*9+(pores*.55*(.45+.55*fk)+n2*.10)*(1-lip)+cr*.45*lip
    yy,xx=np.mgrid[0:1024,0:1024]/1023; edge=(np.minimum(np.minimum(xx,1-xx+.2),np.minimum(yy,1-yy))/.06).clip(0,1); h=h*edge
    gx=(np.roll(h,-1,1)-np.roll(h,1,1))/2; gy=(np.roll(h,-1,0)-np.roll(h,1,0))/2; k=.55; N=np.dstack([-gx*k,gy*k,np.ones_like(h)]); N/=np.linalg.norm(N,axis=-1,keepdims=True)
    im=Image.fromarray(((N*.5+.5)*255).round().astype('u1')); im.save(OUT+f'facenormal_{sex}.jpg',quality=90,subsampling=0)
    s=lambda a:np.asarray(Image.fromarray(a.astype('f4')).resize((512,512),Image.BILINEAR)); t=np.exp(-(ax/.016)**2)*(fwd<.05)
    ro=.60-.13*t-.05*fr; ro=ro*(1-lips)+.36*lips; ro=ro-.12*lid+s(pores)*-.06; ed=s(edge); ro=ro+(.86-ro)*.9*w[...,0]; ro=ro*ed+.70*(1-ed)   # short hair doesn't shine like skin
    Image.fromarray((np.dstack([np.ones_like(ro),ro.clip(.2,1),np.zeros_like(ro)])*255).astype('u1')).save(OUT+f'facerough_{sex}.jpg',quality=88)
if __name__=='__main__': run(sys.argv[1])
