"""Gera o server-icon.png (64x64) do 67Play em pixel art: 67 dourado grande / PLAY amarelo, com sombra."""
import struct, sys, zlib

FONT = {
    'S': [".XXX", "X...", ".XX.", "...X", "XXX."], 'E': ["XXX", "X..", "XX.", "X..", "XXX"],
    '7': ["XXX", "..X", ".X.", ".X.", ".X."], '6': ["XXX", "X..", "XXX", "X.X", "XXX"], 'P': ["XXX.", "X..X", "XXX.", "X...", "X..."],
    'L': ["X..", "X..", "X..", "X..", "XXX"], 'A': [".XX.", "X..X", "XXXX", "X..X", "X..X"],
    'Y': ["X.X", "X.X", ".X.", ".X.", ".X."],
}
SIZE, SCALE = 64, 3
img = [[(0, 0, 0, 0)] * SIZE for _ in range(SIZE)]

# fundo: quadrado escuro arredondado com leve degradê verde
for y in range(SIZE):
    for x in range(SIZE):
        corner = min(x, SIZE - 1 - x) + min(y, SIZE - 1 - y)
        if corner < 3:
            continue
        g = 12 + y // 4
        img[y][x] = (20 + y // 3, g, 30 + y // 2, 255)  # roxo escuro (a aura)


def width(text):
    return sum(len(FONT[c][0]) for c in text) + len(text) - 1


def draw(text, top, color, SCALE=SCALE):
    x0 = (SIZE - width(text) * SCALE) // 2
    for shadow, col in ((1, (0, 0, 0, 255)), (0, color)):
        x = x0
        for c in text:
            glyph = FONT[c]
            for r, row in enumerate(glyph):
                for k, ch in enumerate(row):
                    if ch != 'X':
                        continue
                    for dy in range(SCALE):
                        for dx in range(SCALE):
                            px, py = x + k * SCALE + dx + shadow * 2, top + r * SCALE + dy + shadow * 2
                            if 0 <= px < SIZE and 0 <= py < SIZE:
                                img[py][px] = col
            x += (len(glyph[0]) + 1) * SCALE


draw("67", 6, (255, 170, 0, 255), 5)
draw("PLAY", 40, (255, 255, 85, 255))

raw = b''.join(b'\x00' + b''.join(struct.pack('4B', *p) for p in row) for row in img)
def chunk(tag, data):
    return struct.pack('>I', len(data)) + tag + data + struct.pack('>I', zlib.crc32(tag + data) & 0xffffffff)
png = b'\x89PNG\r\n\x1a\n' + chunk(b'IHDR', struct.pack('>IIBBBBB', SIZE, SIZE, 8, 6, 0, 0, 0)) + chunk(b'IDAT', zlib.compress(raw, 9)) + chunk(b'IEND', b'')
out = sys.argv[1] if len(sys.argv) > 1 else 'server-icon.png'
open(out, 'wb').write(png)
assert png[:8] == b'\x89PNG\r\n\x1a\n' and len(img) == 64 and all(len(r) == 64 for r in img)
print('ok', out)
