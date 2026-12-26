"""Gera em site/public/images as texturas 16x16 (desenho próprio) da loja e da cena 3D do spawn."""
import random
import struct
import sys
import zlib

TILE, COLS = 16, 8
NAMES = [
    'quartz', 'pillar', 'pillar_top', 'chiseled', 'lamp', 'glowstone', 'stone_bricks', 'nether_bricks',
    'grass_top', 'grass_side', 'dirt', 'leaves', 'log', 'planks', 'red_wool', 'gold',
    'iron', 'diamond', 'copper', 'emerald', 'lapis', 'coal', 'water', 'glass',
    'chest_side', 'chest_front', 'beacon', 'log_top', 'smooth_quartz', 'leaves_light', 'cloud', 'white',
]


def rgb(value):
    return tuple(int(value[i:i + 2], 16) for i in (0, 2, 4))


def noise(name, colors, weights=None):
    rnd = random.Random(name)
    return [[rnd.choices(colors, weights)[0] for _ in range(TILE)] for _ in range(TILE)]


def bevel(tile, light, dark):
    for i in range(TILE):
        tile[0][i] = tile[i][0] = light
    for i in range(TILE):
        tile[15][i] = tile[i][15] = dark
    return tile


def bricks(name, base, mortar, light, height=8):
    tile = noise(name, base)
    for y in range(TILE):
        row = y // height
        for x in range(TILE):
            shifted = (x + (0 if row % 2 == 0 else 8)) % 16
            if y % height == height - 1 or shifted == 15:
                tile[y][x] = mortar
            elif y % height == 0 or shifted == 0:
                tile[y][x] = light
    return tile


def metal(name, light, mid, dark, edge):
    tile = [[mid] * TILE for _ in range(TILE)]
    rnd = random.Random(name)
    for y in range(TILE):
        for x in range(TILE):
            if (x + y) % 11 in (2, 3):
                tile[y][x] = light
            elif rnd.random() < 0.12:
                tile[y][x] = dark
    for i in range(TILE):
        tile[0][i] = tile[i][0] = light
        tile[15][i] = tile[i][15] = edge
        tile[1][i] = light if i % 5 else mid
        tile[14][i] = dark
    tile[0][15] = tile[15][0] = mid
    return tile


def gem(name, light, mid, dark, edge):
    tile = [[mid] * TILE for _ in range(TILE)]
    for y in range(TILE):
        for x in range(TILE):
            ring = min(x, y, 15 - x, 15 - y)
            top = x + y < 15
            tile[y][x] = {0: edge, 1: light if top else dark, 2: mid, 3: dark if top else light}.get(ring, mid)
            if ring > 3 and (x - y) % 7 == 0:
                tile[y][x] = light
    return tile


def lamp():
    dark, frame, glow, hot, core = map(rgb, ('5b321a', '8a5228', 'd98e3f', 'f7c777', 'fff0c4'))
    tile = [[dark] * TILE for _ in range(TILE)]
    for y in range(TILE):
        for x in range(TILE):
            dx, dy = abs(x - 7.5), abs(y - 7.5)
            d = dx + dy
            if d < 2.5:
                tile[y][x] = core
            elif d < 5:
                tile[y][x] = hot
            elif d < 7:
                tile[y][x] = glow
            elif d < 8.5:
                tile[y][x] = frame
            elif d > 11:
                tile[y][x] = glow if d < 13.5 else hot
            if min(x, y, 15 - x, 15 - y) == 0:
                tile[y][x] = dark
    return tile


def glowstone():
    tile = noise('glowstone', list(map(rgb, ('8a5f33', 'a9783f', 'c9954d'))))
    rnd = random.Random(5)
    for _ in range(13):
        x, y = rnd.randrange(15), rnd.randrange(15)
        for ox, oy, color in ((0, 0, 'fff3c9'), (1, 0, 'ffdc8f'), (0, 1, 'f6c56b'), (1, 1, 'e0a24e')):
            tile[y + oy][x + ox] = rgb(color)
    return tile


def quartz(name):
    tile = noise(name, list(map(rgb, ('ece6dc', 'efe9e0', 'e8e1d6'))), [5, 3, 2])
    return bevel(tile, rgb('f6f1ea'), rgb('d3c9ba'))


def pillar():
    shades = ['cfc4b3', 'f4efe7', 'eae3d8', 'ded5c6', 'f1ebe2', 'e6dfd3', 'd6ccbc', 'efe9df']
    return [[rgb(shades[x % 8]) for x in range(TILE)] for _ in range(TILE)]


def chiseled():
    tile = quartz('chiseled')
    for y in range(3, 13):
        for x in range(3, 13):
            ring = min(x - 3, y - 3, 12 - x, 12 - y)
            tile[y][x] = rgb({0: 'cdc2b1', 1: 'f6f1ea', 2: 'd9cfc0'}.get(ring, 'efe9df'))
    return tile


def grass_side():
    tile = noise('dirt', list(map(rgb, ('7a5638', '86603f', '6b4a30', '916a47'))))
    green = list(map(rgb, ('5f9a3c', '6dab45', '548b35')))
    rnd = random.Random(3)
    for x in range(TILE):
        for y in range(rnd.choice((3, 3, 4, 5))):
            tile[y][x] = rnd.choice(green)
    return tile


def leaves(name, colors):
    return noise(name, list(map(rgb, colors)), [4, 4, 3, 1])


def log(top=False):
    if top:
        tile = noise('log_top', [rgb('b8935a'), rgb('a98450')])
        for y in range(TILE):
            for x in range(TILE):
                ring = min(x, y, 15 - x, 15 - y)
                if ring == 0:
                    tile[y][x] = rgb('5b4327')
                elif ring in (3, 6):
                    tile[y][x] = rgb('8d6b3d')
        return tile
    rnd = random.Random(8)
    columns = [rnd.choice(('6b5030', '5b4327', '7a5d39', '4d381f')) for _ in range(TILE)]
    return [[rgb(columns[x] if rnd.random() > .12 else '5b4327') for x in range(TILE)] for _ in range(TILE)]


def planks():
    tile = noise('planks', list(map(rgb, ('b58d55', 'bf975e', 'a98250'))))
    for y in range(TILE):
        for x in range(TILE):
            if y % 4 == 3 or x == (4 if y // 4 % 2 else 12):
                tile[y][x] = rgb('7f5f36')
    return tile


def wool():
    tile = noise('wool', list(map(rgb, ('96241f', 'a02a24', '8b1f1b'))))
    for y in range(TILE):
        for x in range(TILE):
            if (x + y * 2) % 6 == 0:
                tile[y][x] = rgb('b0342c')
    return tile


def water():
    tile = noise('water', list(map(rgb, ('3563c9', '3b6cd3', '3159b8'))))
    for y in range(TILE):
        for x in range(TILE):
            if (x * 3 + y) % 13 == 0:
                tile[y][x] = rgb('6f9bee')
    return tile


def glass():
    tile = [[(255, 255, 255, 14)] * TILE for _ in range(TILE)]
    for i in range(TILE):
        for y, x in ((0, i), (15, i), (i, 0), (i, 15)):
            tile[y][x] = (222, 240, 246, 150)
    for x, y in ((3, 5), (4, 4), (5, 3), (3, 7), (4, 6), (5, 5)):
        tile[y][x] = (255, 255, 255, 120)
    return tile


def chest(front):
    tile = noise('chest', list(map(rgb, ('1b2b2e', '223538', '152224'))))
    bevel(tile, rgb('2f474b'), rgb('0c1416'))
    for x in range(TILE):
        tile[5][x] = rgb('0c1416')
    if front:
        for y in range(4, 9):
            for x in range(6, 10):
                tile[y][x] = rgb('62d6a4' if 5 <= y <= 7 and x in (7, 8) else 'c9a24a')
    return tile


def beacon():
    tile = [[rgb('bff4ee')] * TILE for _ in range(TILE)]
    for y in range(TILE):
        for x in range(TILE):
            ring = min(x, y, 15 - x, 15 - y)
            tile[y][x] = rgb({0: '8fb9bd', 1: 'd9fbf7', 2: '6fd8d2', 3: 'a5f3ec'}.get(ring, 'f4fffd'))
    return tile


TILES = {
    'quartz': quartz('quartz'),
    'smooth_quartz': quartz('smooth'),
    'pillar': pillar(),
    'pillar_top': chiseled(),
    'chiseled': chiseled(),
    'lamp': lamp(),
    'glowstone': glowstone(),
    'stone_bricks': bricks('stone', list(map(rgb, ('7b7a78', '858482', '72716f'))), rgb('504f4d'), rgb('97958f')),
    'nether_bricks': bricks('nether', list(map(rgb, ('341a20', '3c1f25', '2c151a'))), rgb('190b0f'), rgb('4b2830'), height=4),
    'grass_top': noise('grass', list(map(rgb, ('629d3f', '6dab45', '588f38', '78b64e'))), [4, 3, 3, 1]),
    'grass_side': grass_side(),
    'dirt': noise('dirt', list(map(rgb, ('7a5638', '86603f', '6b4a30', '916a47')))),
    'leaves': leaves('leaves', ('3f7a2c', '4a8a34', '346623', '5fa042')),
    'leaves_light': leaves('birch', ('6b9a45', '7aab50', '5b863a', '93c061')),
    'log': log(),
    'log_top': log(top=True),
    'planks': planks(),
    'red_wool': wool(),
    'gold': metal('gold', *map(rgb, ('ffe88a', 'f7c93c', 'dd9f22', 'a86c14'))),
    'iron': metal('iron', *map(rgb, ('ffffff', 'dfe2e4', 'bfc5c9', '8b9298'))),
    'copper': metal('copper', *map(rgb, ('ffb08a', 'd9703f', 'b5532a', '7c3417'))),
    'diamond': gem('diamond', *map(rgb, ('d6fffb', '6fe8e0', '2fb8b6', '1b8587'))),
    'emerald': gem('emerald', *map(rgb, ('b2ffc9', '3fd874', '16a64c', '0b7434'))),
    'lapis': gem('lapis', *map(rgb, ('7f9df0', '2c50bd', '1d3a96', '142a70'))),
    'coal': gem('coal', *map(rgb, ('3b3b40', '1d1d20', '111113', '09090a'))),
    'water': water(),
    'glass': glass(),
    'chest_side': chest(False),
    'chest_front': chest(True),
    'beacon': beacon(),
    'cloud': [[(255, 255, 255)] * TILE for _ in range(TILE)],
    'white': [[(255, 255, 255)] * TILE for _ in range(TILE)],
}

SINGLES = ['red_wool', 'lamp', 'stone_bricks', 'nether_bricks', 'copper', 'iron', 'gold', 'diamond', 'emerald']


def chunk(kind, data):
    return struct.pack('>I', len(data)) + kind + data + struct.pack('>I', zlib.crc32(kind + data))


def write(path, names, columns):
    rows = len(names) // columns
    pixels = bytearray()
    for y in range(rows * TILE):
        pixels.append(0)
        for x in range(columns * TILE):
            color = TILES[names[y // TILE * columns + x // TILE]][y % TILE][x % TILE]
            pixels.extend(color if len(color) == 4 else (*color, 255))
    header = struct.pack('>IIBBBBB', columns * TILE, rows * TILE, 8, 6, 0, 0, 0)
    with open(path, 'wb') as output:
        output.write(b'\x89PNG\r\n\x1a\n' + chunk(b'IHDR', header) + chunk(b'IDAT', zlib.compress(bytes(pixels), 9)) + chunk(b'IEND', b''))


target = sys.argv[1] if len(sys.argv) > 1 else 'site/public/images'
write(f'{target}/blocks.png', NAMES, COLS)
for single in SINGLES:
    write(f'{target}/block-{single}.png', [single], 1)
