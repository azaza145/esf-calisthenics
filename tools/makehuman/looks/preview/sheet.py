from PIL import Image;import sys
o,cols,sc,*f=sys.argv[1:];cols=int(cols);im=[Image.open(x).convert('RGB') for x in f];w,h=im[0].size;W=Image.new('RGB',(w*cols,h*-(-len(f)//cols)))
for i,x in enumerate(im): W.paste(x,(i%cols*w,i//cols*h))
W.resize((int(W.width*float(sc)),int(W.height*float(sc))),Image.LANCZOS).save(o)
