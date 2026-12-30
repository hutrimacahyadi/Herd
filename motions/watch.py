"""Muscle pictures for the watch and the phone, with the same outlines on both. Run after thumbs.py, from the top folder."""
import numpy as np
from numba import njit
from PIL import Image, ImageDraw
from thumbs import DATA, GROUPS, body_of, rgb

OUT = DATA.parent / 'wear/src/main/assets/watch'
SIZE, FINE = 420, 1260

@njit
def raster(tri, shade, light, z):
    for t in range(len(tri)):
        (x0, y0, z0), (x1, y1, z1), (x2, y2, z2) = tri[t, 0], tri[t, 1], tri[t, 2]
        area = (x1 - x0) * (y2 - y0) - (x2 - x0) * (y1 - y0)
        if abs(area) < 1e-9: continue
        for y in range(max(int(min(y0, y1, y2)), 0), min(int(max(y0, y1, y2)) + 2, FINE)):
            for x in range(max(int(min(x0, x1, x2)), 0), min(int(max(x0, x1, x2)) + 2, FINE)):
                a = ((x1 - x) * (y2 - y) - (x2 - x) * (y1 - y)) / area
                b = ((x2 - x) * (y0 - y) - (x0 - x) * (y2 - y)) / area
                c = 1 - a - b
                if a < -1e-6 or b < -1e-6 or c < -1e-6: continue
                d = a * z0 + b * z1 + c * z2
                if d > z[y, x]:
                    z[y, x] = d
                    light[y, x] = a * shade[t, 0] + b * shade[t, 1] + c * shade[t, 2]

def normals(tri):
    """Averaged over the triangles that meet in a point, so no facets show."""
    _, index = np.unique(tri.reshape(-1, 3).round(5), axis=0, return_inverse=True)
    index = index.reshape(-1)
    face = np.cross(tri[:, 1] - tri[:, 0], tri[:, 2] - tri[:, 0])
    summed = np.zeros((index.max() + 1, 3))
    np.add.at(summed, index, np.repeat(face, 3, 0))
    summed /= np.linalg.norm(summed, axis=1, keepdims=True) + 1e-12
    return summed[index].reshape(-1, 3, 3)

# Outlines of the left half on the 420 px picture, traced along the grooves of the body; the right half is mirrored.
SHAPES = {
    'upper-front': {
        'Neck': '182,110 205,126 207,172 192,170 181,140',
        'Traps': '178,138 160,150 136,166 160,172 188,174 185,155',
        'Chest': '208,182 182,176 158,178 138,194 124,230 133,248 152,262 176,266 197,262 208,252',
        'Front Delts': '148,174 124,182 106,205 98,232 92,256 106,252 121,232 134,198',
        'Side Delts': '140,170 110,171 87,186 77,210 76,238 83,260 92,256 98,232 106,205 122,184',
        'Biceps': '120,250 104,259 87,274 77,300 84,320 100,316 117,294 124,270',
        'Forearms': '80,324 69,348 65,384 76,398 94,392 111,358 116,322 98,324',
        'Core': '208,270 184,270 171,292 167,332 173,368 192,398 208,404',
        'Obliques': '164,276 142,270 134,300 138,340 134,374 158,384 168,368 163,330',
    },
    'upper-back': {
        'Neck': '208,100 194,106 192,135 208,140',
        'Traps': '208,112 193,118 188,140 162,155 131,170 160,183 180,207 195,246 208,282',
        'Rear Delts': '130,171 105,175 87,195 84,232 95,250 112,228 134,204 153,183',
        'Upper Back': '156,187 136,206 125,231 144,237 170,231 189,240 179,209 164,192',
        'Lats': '125,238 168,236 192,248 206,286 206,318 186,342 159,362 146,343 138,308 128,268',
        'Lower Back': '208,304 191,330 170,372 182,394 208,400',
        'Triceps': '112,240 91,254 81,282 81,316 94,321 111,300 122,270 125,244',
        'Forearms': '82,326 70,348 65,384 77,398 95,390 111,356 117,326 99,328',
    },
    'legs-front': {
        'Hip Flexors': '151,16 166,38 190,70 200,60 181,24',
        'Quads': '163,38 140,58 123,100 117,145 126,175 145,194 169,190 184,162 195,122 198,94 184,70',
        'Adductors': '208,78 196,80 185,70 191,96 197,138 204,108',
        'Abductors': '146,38 130,55 118,96 130,84 147,52',
        'Calves': '170,230 186,250 185,290 175,318 165,298 162,252',
        'Tibialis': '138,230 127,256 132,300 142,344 154,338 152,290 150,242',
    },
    'legs-back': {
        'Glutes': '208,22 182,10 152,30 139,60 141,88 163,100 190,99 206,86',
        'Abductors': '150,22 132,52 127,90 139,86 146,50',
        'Adductors': '208,90 196,94 193,130 197,150 205,120',
        'Hamstrings': '141,98 126,126 128,168 139,199 153,189 170,199 189,170 196,122 201,100 170,105',
        'Calves': '139,230 130,256 132,286 146,300 160,288 172,299 186,284 187,250 176,230 160,218',
    },
}


def shape(text, solid):
    """A rounded outline and its mirror image, clipped to the body."""
    p = np.array([v.split(',') for v in text.split()], float) * FINE / SIZE
    n, t = len(p), np.linspace(0, 1, 12, endpoint=False)[:, None]
    curve = []
    for i in range(n):
        a, b, c, d = p[i - 1], p[i], p[(i + 1) % n], p[(i + 2) % n]
        curve.extend(0.5 * (2 * b + (c - a) * t + (2 * a - 5 * b + 4 * c - d) * t ** 2 + (3 * b - a - 3 * c + d) * t ** 3))
    img = Image.new('L', (FINE, FINE))
    draw = ImageDraw.Draw(img)
    draw.polygon([(x, y) for x, y in curve], fill=255)
    draw.polygon([(FINE - x, y) for x, y in curve], fill=255)
    return (np.asarray(img) > 127) & solid

def save(value, mask, name, folder=OUT, size=SIZE, faded=True):
    img = np.zeros((FINE, FINE, 4), np.uint8)
    img[mask, :3] = np.clip(value[mask], 0, 255).astype(np.uint8)
    img[mask, 3] = 255
    # Fade out at the bottom, where the title sits.
    fade = np.clip((1 - np.linspace(0, 1, FINE)) / 0.3, 0, 1)[:, None]
    if name.startswith('legs'): fade = fade * np.clip(np.linspace(0, 1, FINE) / 0.12, 0, 1)[:, None]
    if faded: img[..., 3] = (img[..., 3] * fade).astype(np.uint8)
    Image.fromarray(img).resize((size, size), Image.LANCZOS).save(folder / f'{name}.webp', quality=92)

def moved(text, source, target):
    """An outline traced on one view, placed on another. A view is its centre and height on the body."""
    p = np.array([v.split(',') for v in text.split()], float)
    x = (p[:, 0] - SIZE / 2) * source[1] / target[1] + SIZE / 2
    y = SIZE / 2 + (target[0] - source[0] + (p[:, 1] - SIZE / 2) * source[1] / SIZE) * SIZE / target[1]
    return ' '.join(f'{a},{b}' for a, b in zip(x, y))


def main():
    OUT.mkdir(parents=True, exist_ok=True)
    phone = DATA / 'thumbs'
    phone.mkdir(exist_ok=True)
    body, _, _ = body_of('alternating-hammer-curl')
    low, high = body[..., 1].min(), body[..., 1].max()
    height = high - low
    middle = (body[..., 0].min() + body[..., 0].max()) / 2
    views = {'upper': (high - 0.23 * height, 0.50 * height), 'legs': (low + 0.29 * height, 0.58 * height),
             'full': ((low + high) / 2, height / 0.92)}
    smooth = normals(body)
    white = np.array([255, 255, 255]) * 1.15
    blue = rgb(0x1e90ff) * 1.15
    full = {}
    for side, turn in (('front', 1), ('back', -1)):
        axes = np.array([[turn, 0, 0], [0, 1, 0], [0, 0, turn]], float)
        n = smooth @ axes.T
        key = np.array([-0.45, 0.55, 0.7]) / np.linalg.norm([-0.45, 0.55, 0.7])
        shade = 0.28 + 0.62 * np.clip(n @ key, 0, 1) + 0.35 * (1 - np.abs(n[..., 2])) ** 2
        for view, (centre, span) in views.items():
            p = body @ axes.T
            p[..., 0] = (p[..., 0] - middle * turn) * FINE / span + FINE / 2
            p[..., 1] = (centre - p[..., 1]) * FINE / span + FINE / 2
            p[..., 2] *= FINE / span
            light = np.zeros((FINE, FINE))
            z = np.full((FINE, FINE), -1e18)
            raster(p, shade, light, z)
            solid = z > -1e18
            skin = light[..., None] * rgb(0xc9c4d6)
            if view != 'full':
                save(skin, solid, f'{view}-{side}')
                for muscle, outline in SHAPES[f'{view}-{side}'].items():
                    save(light[..., None] * white, shape(outline, solid), f'{view}-{side}-{muscle}')
                continue
            masks = {}
            for part in ('upper', 'legs'):
                for muscle, outline in SHAPES[f'{part}-{side}'].items():
                    mask = shape(moved(outline, views[part], views['full']), solid)
                    masks[muscle] = masks.get(muscle, False) | mask
            save(skin, solid, f'recovery-{side}', phone, 360, False)
            for muscle, mask in masks.items():
                save(light[..., None] * white, mask, f'recovery-{side}-{muscle}', phone, 360, False)
            full[side] = (light, solid, skin, masks)

    def picture(side, muscles, name):
        light, solid, skin, masks = full[side]
        img = skin.copy()
        for muscle in muscles:
            if muscle in masks:
                img[masks[muscle]] = (light[..., None] * blue)[masks[muscle]]
        save(img, solid, name, phone, 240, False)

    for muscle in sorted(set(full['front'][3]) | set(full['back'][3])):
        behind = any(w in muscle.lower() for w in ('back', 'lat', 'glute', 'hamstring', 'tricep', 'trap', 'calves', 'rear'))
        picture('back' if behind else 'front', [muscle], f'muscle-{muscle}')
    for group, muscles in GROUPS.items():
        picture('back' if group == 'Back' else 'front', muscles, f'group-{group}')
    print('watch pictures:', len(list(OUT.glob('*.webp'))))


if __name__ == '__main__':
    main()
