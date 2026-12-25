"""GLB from the app's assembler + its pictures and tints, in one file that Filament's viewer can load."""
import sys,json,struct,io
from PIL import Image
A='/tmp/mh/assets/'; lin=lambda rgb,g:[(((rgb>>s)&255)/255)**2.2*g for s in(16,8,0)]
def embed(src,s,out,assets=A,maps={}):
    g=open(f'{src}/{s}.glb','rb').read(); n=struct.unpack('<I',g[12:16])[0]; j=json.loads(g[20:20+n]); b=bytearray(g[28+n:])
    hair,brow,lash,eye,rgb,brgb=open(f'{src}/{s}.txt').read().split('|'); sex='female' if s.startswith('-') else 'male'
    j['images']=[];j['textures']=[];j['samplers']=[dict(magFilter=9729,minFilter=9987,wrapS=10497,wrapT=10497)]
    def tex(im,fmt='PNG'):
        o=io.BytesIO(); im.save(o,fmt,**(dict(quality=92) if fmt=='JPEG' else {})); 
        while len(b)%4: b.append(0)
        j['bufferViews'].append(dict(buffer=0,byteOffset=len(b),byteLength=o.tell())); b.extend(o.getvalue()); j['images'].append(dict(bufferView=len(j['bufferViews'])-1,mimeType='image/'+fmt.lower())); j['textures'].append(dict(source=len(j['images'])-1,sampler=0)); return dict(index=len(j['textures'])-1)
    for m in j['materials']:
        p=m['pbrMetallicRoughness']; k=m['name']
        if k=='MI_Body':
            p['baseColorTexture']=tex(Image.open(f'{src}/{s}.png').convert('RGB'),'JPEG')
            if maps.get('normal'): m['normalTexture']=dict(tex(Image.open(maps['normal'].format(sex=sex)).convert('RGB')),scale=maps.get('scale',1))
            if maps.get('rough'): p['metallicRoughnessTexture']=tex(Image.open(maps['rough'].format(sex=sex)).convert('RGB')); p['roughnessFactor']=1
        elif k=='MI_Face':
            p['baseColorTexture']=tex(Image.open(f'{src}/{s}.face.png').convert('RGB'),'JPEG'); m['normalTexture']=dict(tex(Image.open(f'{assets}facenormal_{sex}.jpg'),'PNG'),scale=maps.get('scale',1)); p['metallicRoughnessTexture']=tex(Image.open(f'{assets}facerough_{sex}.jpg'),'PNG')
        elif k=='MI_Eyes': p['baseColorTexture']=tex(Image.open(f'{assets}eye_{eye}.jpg')); p['roughnessFactor']=maps.get('eye',p['roughnessFactor'])
        elif k=='MI_Crop': p['baseColorTexture']=tex(Image.open(f'{src}/strands.png').convert('RGBA')); p['baseColorFactor']=lin(int(rgb),1.6)+[1]
        elif k in('MI_Hair','MI_Brows','MI_Lashes'):
            f={'MI_Hair':hair,'MI_Brows':brow,'MI_Lashes':lash}[k]; p['baseColorTexture']=tex(Image.open(f'{assets}{f}.webp').convert('RGBA')); t=lin(int(rgb),5.5) if k=='MI_Hair' else lin(int(brgb),5) if k=='MI_Brows' else [.02]*3; p['baseColorFactor']=t+[1]
            if k=='MI_Hair': p['roughnessFactor']=maps.get('hair',p['roughnessFactor'])
    if not maps.get('morphs'):
        for me in j['meshes']: me.pop('weights',0); [p.pop('targets',0) for p in me['primitives']]
    while len(b)%4: b.append(0)
    j['buffers'][0]['byteLength']=len(b); h=json.dumps(j).encode(); h+=b' '*(-len(h)%4)
    open(out,'wb').write(b'glTF'+struct.pack('<II',2,28+len(h)+len(b))+struct.pack('<I',len(h))+b'JSON'+h+struct.pack('<I',len(b))+b'BIN\0'+b)
if __name__=='__main__':
    for s in sys.argv[3].split(','): embed(sys.argv[1],s,f'{sys.argv[2]}{s}.glb',maps=json.loads(sys.argv[4]) if len(sys.argv)>4 else {})
