"""Pictures for the app: data/thumbs/<id>.webp and muscle-<name>.webp. Run from the top folder."""
import json, struct
from pathlib import Path
import numpy as np
from numba import njit
from PIL import Image

DATA = Path(__file__).resolve().parent.parent / 'data'
OUT = DATA / 'thumbs'
SIZE = 360
TYPES = {'depth': '<f4', 'positions': '<f4', 'weld': '<u2', 'indices': '<u2', 'faces': '<u2', 'spans': 'u1', 'bones': 'u1', 'bind': '<f4'}

GROUPS = {
    'Chest': ['Chest'],
    'Back': ['Lats', 'Upper Back', 'Lower Back', 'Traps', 'Neck'],
    'Shoulders': ['Front Delts', 'Side Delts', 'Rear Delts'],
    'Arms': ['Biceps', 'Triceps', 'Forearms'],
    'Core': ['Core', 'Obliques'],
    'Legs': ['Quads', 'Hamstrings', 'Glutes', 'Calves', 'Tibialis', 'Adductors', 'Abductors', 'Hip Flexors'],
}

def arrays(head, blob, start=0):
    return {k: np.frombuffer(blob, TYPES.get(k, '<f4'), n // np.dtype(TYPES.get(k, '<f4')).itemsize, start + o) for k, (o, n) in head['layout'].items() if k != 'uv' and k != 'normals'}

def shared(folder, name):
    head = json.loads((DATA / folder / f'{name}.json').read_text())
    return head, arrays(head, (DATA / folder / f'{name}.bin').read_bytes())

@njit
def raster(tri, color, img, z):
    for t in range(len(tri)):
        (x0, y0, z0), (x1, y1, z1), (x2, y2, z2) = tri[t, 0], tri[t, 1], tri[t, 2]
        area = (x1 - x0) * (y2 - y0) - (x2 - x0) * (y1 - y0)
        if abs(area) < 1e-9: continue
        for y in range(max(int(min(y0, y1, y2)), 0), min(int(max(y0, y1, y2)) + 2, img.shape[0])):
            for x in range(max(int(min(x0, x1, x2)), 0), min(int(max(x0, x1, x2)) + 2, img.shape[1])):
                a = ((x1 - x) * (y2 - y) - (x2 - x) * (y1 - y)) / area
                b = ((x2 - x) * (y0 - y) - (x0 - x) * (y2 - y)) / area
                c = 1 - a - b
                if a < -1e-6 or b < -1e-6 or c < -1e-6: continue
                d = a * z0 + b * z1 + c * z2
                if d > z[y, x]:
                    z[y, x] = d
                    img[y, x, :3] = color[t]
                    img[y, x, 3] = 255

def rgb(c):
    return np.array([c >> 16 & 255, c >> 8 & 255, c & 255], float)

def turn(p, q):
    v, w = np.array(q[:3]), q[3]
    return p + 2 * np.cross(v, np.cross(v, p) + w * p)

def box(a, b, width, depth):
    up = b - a
    up /= np.linalg.norm(up) + 1e-9
    side = np.cross(up, [0, 0, 1] if abs(up[2]) < 0.9 else [1, 0, 0])
    side /= np.linalg.norm(side)
    front = np.cross(up, side)
    c = [e + side * sx * width / 2 + front * sz * depth / 2 for e in (a, b) for sx, sz in ((-1, -1), (1, -1), (1, 1), (-1, 1))]
    quads = [(0, 1, 2, 3), (4, 5, 6, 7), (0, 1, 5, 4), (1, 2, 6, 5), (2, 3, 7, 6), (3, 0, 4, 7)]
    return np.array([[c[i] for i in t] for q in quads for t in ((q[0], q[1], q[2]), (q[0], q[2], q[3]))])

def scene(ident, at=0.5):
    """Triangles of one moment of an exercise, their colours, and the clip header."""
    blob = (DATA / 'clips' / f'{ident}-male.bin').read_bytes()
    start = struct.unpack_from('<I', blob, 4)[0]
    head = json.loads(blob[8:start])
    clip = arrays(head, blob, start)
    rig_head, rig = shared('rigs', head['rig'])
    path = head['paths']['good']
    joints = len(rig_head['joints'])
    poses = clip[path].reshape(-1, joints, 3, 4)
    depth = clip['depth']
    key = int(round(float(depth[int(at * (len(depth) - 1))]) * (len(poses) - 1)))
    pose = poses[key]
    owner = np.repeat(np.arange(len(rig['spans'])), rig['spans'])
    moved = np.einsum('nij,nj->ni', pose[rig['bones']], rig['bind'].reshape(-1, 4))
    points = np.stack([np.bincount(owner, moved[:, i], len(rig['spans'])) for i in range(3)], 1)
    source = rig['weld'][rig['indices']].reshape(-1, 3)
    faces = clip['faces']
    rest = np.ones(len(source), bool)
    rest[faces] = False
    body = points[source[np.concatenate([np.flatnonzero(rest), faces])]]
    colors = np.concatenate([np.tile(rgb(c), (n // 3, 1)) for n, c in zip(head['counts'], head['colors'])])
    tris, cols = [body], [colors]

    def add(name, place):
        h, a = shared('equipment', name)
        mesh = place(a['positions'].reshape(-1, 3))[a['indices'].reshape(-1, 3)]
        tris.append(mesh)
        cols.append(np.concatenate([np.tile(rgb(c), (n // 3, 1)) for n, c in zip(h['counts'], h['colors'])]))

    if head.get('stationary'): add(head['stationary'], lambda p: p)
    for name, *v in head.get('pieces', []): add(name, lambda p: turn(p, v[3:]) + v[:3])
    if head.get('rigid'):
        places = clip[path + 'Rigid'].reshape(len(poses), -1, 7)[key]
        for name, v in zip(head['rigid'], places): add(name, lambda p: turn(p, v[3:]) + v[:3])
    if head.get('prop'):
        if head.get('propJoints'):
            for joint in head['propJoints']:
                m = pose[rig_head['joints'].index(joint)]
                add(head['prop'], lambda p: p @ m[:, :3].T + m[:, 3])
        elif path + 'Bar' in clip:
            bar = clip[path + 'Bar'].reshape(-1, 3)[key]
            add(head['prop'], lambda p: p + bar)
    ends = clip[path + 'Parts'].reshape(len(poses), -1)[key] if path + 'Parts' in clip else []
    n = 0
    for part in head.get('parts', []):
        if len(part) == 10:
            e = np.array(part[4:10])
        else:
            e, n = np.array(ends[n:n + 6]), n + 6
        mesh = box(e[:3], e[3:], part[1], part[2])
        tris.append(mesh)
        cols.append(np.tile(rgb(int(part[3])), (len(mesh), 1)))
    return np.concatenate(tris), np.concatenate(cols), head

def body_of(ident):
    """The body alone at the first frame, with its triangles in the order of the rig."""
    blob = (DATA / 'clips' / f'{ident}-male.bin').read_bytes()
    start = struct.unpack_from('<I', blob, 4)[0]
    head = json.loads(blob[8:start])
    faces = arrays(head, blob, start)['faces']
    tri = scene(ident, 0)[0][:sum(head['counts']) // 3]
    rest = np.ones(len(tri), bool)
    rest[faces] = False
    back = np.empty_like(tri)
    back[np.concatenate([np.flatnonzero(rest), faces])] = tri
    return back, back, head

def draw(tri, color, view, name, size=SIZE // 2 + 60, mask=False):
    f = np.array(view, float)
    f /= np.linalg.norm(f)
    right = np.cross([0, 1, 0], f)
    right /= np.linalg.norm(right)
    p = tri @ np.stack([right, np.cross(f, right), f]).T
    low, high = p[..., :2].min((0, 1)), p[..., :2].max((0, 1))
    scale = SIZE * 0.92 / max(high - low)
    p[..., :2] = (p[..., :2] - (low + high) / 2) * [scale, -scale] + SIZE / 2
    p[..., 2] *= scale
    n = np.cross(p[:, 1] - p[:, 0], p[:, 2] - p[:, 0])
    light = 0.62 + 0.38 * np.abs(n @ [-0.3, -0.5, 0.81]) / (np.linalg.norm(n, axis=1) + 1e-9)
    img = np.zeros((SIZE, SIZE, 4), np.uint8)
    raster(p, np.clip(color * light[:, None], 0, 255).astype(np.uint8), img, np.full((SIZE, SIZE), -1e18))
    if mask: img[img[..., 0] == 0] = 0
    Image.fromarray(img).resize((size, size), Image.LANCZOS).save(OUT / f'{name}.webp', quality=80)

def recovery(standing, painted, skin):
    """Front and back of the body for the recovery map: the skin, and one white layer per muscle for the app to tint."""
    for side, z in (('front', 1), ('back', -1)):
        draw(standing, np.tile(skin, (len(standing), 1)), [0, 0, z], f'recovery-{side}', SIZE)
        for muscle, faces in painted.items():
            color = np.zeros((len(standing), 3))
            color[faces] = 255
            draw(standing, color, [0, 0, z], f'recovery-{side}-{muscle}', SIZE, mask=True)

def main(only=None):
    OUT.mkdir(exist_ok=True)
    catalog = json.loads((DATA / 'catalog.json').read_text())
    for e in catalog[:only]:
        tri, color, head = scene(e['id'])
        draw(tri, color, head['camera']['from'], e['id'])
    standing, source, stand_head = body_of('alternating-hammer-curl')
    painted = {}
    for muscle in sorted({m['name'] for e in catalog for m in e['muscles']}):
        donor = next(e for e in catalog if muscle in [m['name'] for m in e['muscles']])
        group = [m['name'] for m in donor['muscles']].index(muscle) + 1
        # The faces are triangles of the rig, so one clip's muscle can be painted on the standing body of another.
        blob = (DATA / 'clips' / f'{donor["id"]}-male.bin').read_bytes()
        start = struct.unpack_from('<I', blob, 4)[0]
        head = json.loads(blob[8:start])
        faces = arrays(head, blob, start)['faces']
        first = sum(head['counts'][1:group]) // 3
        color = np.tile(rgb(stand_head['colors'][0]), (len(source), 1))
        color[faces[first:first + head['counts'][group] // 3]] = rgb(head['colors'][group])
        painted[muscle] = faces[first:first + head['counts'][group] // 3]
        behind = any(w in muscle.lower() for w in ('back', 'lat', 'glute', 'hamstring', 'tricep', 'trap', 'calves', 'rear'))
        draw(standing, color, [0, 0, -1 if behind else 1], f'muscle-{muscle}')
    recovery(standing, painted, rgb(stand_head['colors'][0]))
    # The filter of the app. The same groups are in MainActivity.kt.
    for name, muscles in GROUPS.items():
        color = np.tile(rgb(stand_head['colors'][0]), (len(source), 1))
        for muscle in muscles:
            color[painted[muscle]] = rgb(0xff5a4e)
        draw(standing, color, [0, 0, -1 if name == 'Back' else 1], f'group-{name}')
    print('pictures:', len(list(OUT.glob('*.webp'))))

if __name__ == '__main__':
    import sys
    main(int(sys.argv[1]) if len(sys.argv) > 1 else None)
