"""Short loops of each exercise for the watch: data/anim/<id>.webp. Run from the top folder."""
import json
import shutil
import numpy as np
from PIL import Image
from thumbs import DATA, SIZE, raster, scene

OUT = DATA / 'anim'
FRAMES, PIXELS = 6, 180

def main(only=None):
    OUT.mkdir(exist_ok=True)
    for e in json.loads((DATA / 'catalog.json').read_text())[:only]:
        shots = [scene(e['id'], i / FRAMES) for i in range(FRAMES)]
        f = np.array(shots[0][2]['camera']['from'], float)
        f /= np.linalg.norm(f)
        right = np.cross([0, 1, 0], f)
        right /= np.linalg.norm(right)
        turned = [tri @ np.stack([right, np.cross(f, right), f]).T for tri, _, _ in shots]
        # One frame of reference for the whole loop, so the picture does not jump.
        low = np.min([p[..., :2].min((0, 1)) for p in turned], axis=0)
        high = np.max([p[..., :2].max((0, 1)) for p in turned], axis=0)
        scale = SIZE * 0.92 / max(high - low)
        images = []
        for p, (_, color, _) in zip(turned, shots):
            p[..., :2] = (p[..., :2] - (low + high) / 2) * [scale, -scale] + SIZE / 2
            p[..., 2] *= scale
            n = np.cross(p[:, 1] - p[:, 0], p[:, 2] - p[:, 0])
            light = 0.62 + 0.38 * np.abs(n @ [-0.3, -0.5, 0.81]) / (np.linalg.norm(n, axis=1) + 1e-9)
            img = np.zeros((SIZE, SIZE, 4), np.uint8)
            raster(p, np.clip(color * light[:, None], 0, 255).astype(np.uint8), img, np.full((SIZE, SIZE), -1e18))
            images.append(Image.fromarray(img).resize((PIXELS, PIXELS), Image.LANCZOS))
        images[0].save(OUT / f"{e['id']}.webp", save_all=True, append_images=images[1:], duration=330, loop=0, quality=45)
    # The watch app carries its own copy, so it never waits for the phone.
    shutil.copytree(OUT, DATA.parent / 'wear/src/main/assets/anim', dirs_exist_ok=True)
    print('loops:', len(list(OUT.glob('*.webp'))))

if __name__ == '__main__':
    import sys
    main(int(sys.argv[1]) if len(sys.argv) > 1 else None)
