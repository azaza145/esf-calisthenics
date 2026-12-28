# The 3D muscles

Turns the models of BodyParts3D into the body of the app: 102 muscles, tendons, bones and eyes in one file of 2.6 MB.

Source: [BodyParts3D](https://dbarchive.biosciencedbc.jp/en/bodyparts3d/desc.html), © The Database Center for Life Science, [CC BY 4.0](https://dbarchive.biosciencedbc.jp/en/bodyparts3d/lic.html), taken from the copy at https://github.com/Kevin-Mattheus-Moerman/BodyParts3D (STL, 2011 data) on 2026-12-26. The files we make from it are offered under the same terms. The credit stands in the app, under the list of muscles, and in `docs/ASSETS.md`: it must stay.

```bash
pip install numpy scipy trimesh fast-simplification embreex pillow
python mesh.py <BodyParts3D_data> <out>      # joins, cleans and thins out the parts of each muscle (parts.py)
python pack.py <out> ../../core/avatar3d/src/main/assets/anatomy/muscles.bin    # light, fibres, the side each muscle is seen best from
python flat.py <scratch>                     # front.png and back.png, the flat body
node preview/shot.js look.png 600 1200 0 2 3.45 0,0.825,0    # a look at it in a browser, with the shaders of the app
```

- `parts.py`: which pieces make up which muscle, and how deep it lies. Its ids are those of `Anatomy.kt`.
- Layout of `muscles.bin`: see `MuscleMesh.kt`. `names.txt` holds the numbers of the parts, for the flat body.
- After a change run `V35MuscleMeshTest`: every muscle must be in the file, visible from its side and found by a finger.
