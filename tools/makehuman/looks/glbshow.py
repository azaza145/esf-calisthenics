"""Renders the athletes exactly as the app builds them (GLB from Kotlin). mode: full | bust | a pose name."""
import bpy,sys,math,os; from mathutils import Matrix,Vector,Quaternion
mode,src,outp=sys.argv[1:4]; ids=sys.argv[4].split(','); size=[int(x) for x in os.environ.get('SIZE','0x0').split('x')]
def lin(c): return (c/255)**2.2
for s in ids:
    bpy.ops.wm.read_factory_settings(use_empty=True); scn=bpy.context.scene; bpy.ops.import_scene.gltf(filepath=f'{src}/{s}.glb')
    hair,brow,lash,eye,rgb,brgb=open(f'{src}/{s}.txt').read().split('|'); rgb=int(rgb);brgb=int(brgb); rig=[o for o in bpy.data.objects if o.type=='ARMATURE'][0]
    tex={'MI_Body':f'{src}/{s}.png','MI_Hair':f'/tmp/mh/assets/{hair}.webp','MI_Brows':f'/tmp/mh/assets/{brow}.webp','MI_Lashes':f'/tmp/mh/assets/{lash}.webp','MI_Eyes':f'/tmp/mh/assets/eye_{eye}.jpg'}
    for m in bpy.data.materials:
        n=m.name.split('.')[0]
        if n not in tex: continue
        nt=m.node_tree; b=[x for x in nt.nodes if x.type=='BSDF_PRINCIPLED'][0]
        [nt.nodes.remove(x) for x in list(nt.nodes) if x not in(b,) and x.type!='OUTPUT_MATERIAL']
        t=nt.nodes.new('ShaderNodeTexImage'); t.image=bpy.data.images.load(tex[n]); mx=nt.nodes.new('ShaderNodeMix'); mx.data_type='RGBA'; mx.blend_type='MULTIPLY'; mx.inputs[0].default_value=1; mx.clamp_result=False
        g={'MI_Hair':5.5,'MI_Brows':5.}.get(n); br=brgb if n=='MI_Brows' else rgb
        f=[lin((br>>k)&255)*g for k in(16,8,0)] if g else ([.02]*3 if n=='MI_Lashes' else [1,1,1]); nt.links.new(t.outputs['Color'],mx.inputs['A'] if 'A' in mx.inputs else mx.inputs[6]); mx.inputs[7].default_value=(*f,1); nt.links.new(mx.outputs[2],b.inputs['Base Color'])
        if n in('MI_Hair','MI_Brows','MI_Lashes'): 
            if n=='MI_Hair':
                c=nt.nodes.new('ShaderNodeMath'); c.operation='GREATER_THAN'; c.inputs[1].default_value=.42; nt.links.new(t.outputs['Alpha'],c.inputs[0]); nt.links.new(c.outputs[0],b.inputs['Alpha'])
            else: nt.links.new(t.outputs['Alpha'],b.inputs['Alpha'])
        b.inputs['Roughness'].default_value={'MI_Body':.6,'MI_Eyes':.3}.get(n,.62); b.inputs['Specular IOR Level'].default_value=.3
    w=os.environ.get('MORPH')
    if w:
        for o in bpy.data.objects:
            if o.type=='MESH' and o.data.shape_keys:
                for k,v in zip(o.data.shape_keys.key_blocks[1:],w.split(',')): k.value=float(v)
    P=rig.pose.bones
    def turn(name,axis,deg):
        b=P[name]; M=b.matrix.copy(); L=Matrix.Translation(M.to_translation()); b.matrix=L@Matrix.Rotation(math.radians(deg),4,axis)@L.inverted()@M; bpy.context.view_layer.update()
    # rig space is Blender Z up after import
    A={'full':32,'bust':38}.get(mode)
    if A: turn('upperarm_l','Y',A); turn('upperarm_r','Y',-A)
    elif mode=='hang': [turn(*t) for t in(('upperarm_l','Y',-118),('upperarm_r','Y',118),('thigh_l','X',-35),('thigh_r','X',-35),('calf_l','X',60),('calf_r','X',60))]
    elif mode=='squat': [turn(*t) for t in(('thigh_l','X',-85),('thigh_r','X',-85),('calf_l','X',110),('calf_r','X',110),('spine_01','X',25),('upperarm_l','X',-70),('upperarm_r','X',-70))]
    elif mode=='lsit': [turn(*t) for t in(('thigh_l','X',-88),('thigh_r','X',-88),('upperarm_l','Y',42),('upperarm_r','Y',-42))]
    rig.rotation_mode='XYZ'; r=float(os.environ.get('ROT','.45')); rig.rotation_euler=(rig.rotation_euler[0],rig.rotation_euler[1],r)
    scn.render.engine='CYCLES';c=scn.cycles;c.samples=int(os.environ.get('SPP','20'));c.use_denoising=True;c.device='CPU';c.transparent_max_bounces=16;c.max_bounces=4;scn.render.threads_mode='FIXED';scn.render.threads=1
    W=size if size[0] else ([480,560] if mode=='bust' else [420,860]); scn.render.resolution_x,scn.render.resolution_y=W; scn.render.film_transparent=True; scn.view_settings.view_transform='Standard'
    w=bpy.data.worlds.new('w');scn.world=w;w.use_nodes=True;w.node_tree.nodes['Background'].inputs[0].default_value=(.27,.29,.36,1);w.node_tree.nodes['Background'].inputs[1].default_value=.85
    for rot,e,cc in(((.95,0,-.6),3.2,(1,.95,.88)),((1.1,0,2.5),2.4,(.75,.85,1)),((1.35,0,.9),.7,(1,1,1))):
        L=bpy.data.objects.new('s',bpy.data.lights.new('s','SUN'));L.data.energy=e;L.data.color=cc;L.data.angle=.15;L.rotation_euler=rot;scn.collection.objects.link(L)
    ez=(rig.matrix_world@P['Head'].head).z+.055; cam=bpy.data.objects.new('c',bpy.data.cameras.new('c'));scn.collection.objects.link(cam);scn.camera=cam;cam.rotation_euler=(math.pi/2,0,0);cam.data.sensor_fit='VERTICAL';cam.data.sensor_height=24
    cam.data.lens=85 if mode=='bust' else 60; cam.location=(0,-1.62,ez-.01) if mode=='bust' else (0,-5.6 if mode=='hang' else -5.2,1.1 if mode=='hang' else .93)
    scn.render.image_settings.file_format='PNG';scn.render.image_settings.color_mode='RGBA';scn.render.filepath=f'{outp}{s}.png';bpy.ops.render.render(write_still=True)
