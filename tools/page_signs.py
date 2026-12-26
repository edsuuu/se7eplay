"""Monta em page/media os letreiros e os fundos da página com a fonte de Builder.java e as texturas de make_blocks.py.

Uso: python3 tools/page_signs.py           grava os arquivos
     python3 tools/page_signs.py --check   falha se algum arquivo gravado não bater com o código
"""
import re
import sys
from pathlib import Path

from PIL import Image

TILE = 16
SHADOW = 5
MEDIA = Path('page/media')
IMAGES = Path('site/public/images')
SOURCE = Path('plugin/src/se7e/Builder.java').read_text()
FONT = {letter: re.findall('"([X.]+)"', rows) for letter, rows in re.findall(r"Map\.entry\('(.)', new String\[\]\{(\"[X.].*?)\}\)", SOURCE)}
SIGNS = {
    'se7eplay': ['SE7EPLAY'],
    'se7e-play': ['SE7E', 'PLAY'],
    'loja': ['LOJA'],
    'pvp': ['PVP'],
    'mapa': ['MAPA'],
    'testes': ['TESTES'],
    'instalar': ['INSTALAR'],
    'alfabeto': ['AEIJLMNO', 'PRSTVY67'],
}
ATLAS = Image.open(IMAGES / 'blocks.png').convert('RGB')
ATLAS_NAMES = re.findall(r"'(\w+)'", re.search(r'NAMES = \[(.*?)\]', Path('tools/make_blocks.py').read_text(), re.S).group(1))


def tile(name):
    index = ATLAS_NAMES.index(name)
    left, top = index % 8 * TILE, index // 8 * TILE
    return ATLAS.crop((left, top, left + TILE, top + TILE))


def letters(line):
    column = 0
    for letter in line:
        for row, dots in enumerate(FONT[letter]):
            yield from ((column + offset, row) for offset, dot in enumerate(dots) if dot == 'X')
        column += len(FONT[letter][0]) + 1


def sign(lines):
    widths = [sum(len(FONT[letter][0]) + 1 for letter in line) - 1 for line in lines]
    columns, rows = max(widths) + 4, len(lines) * 6 + 3
    image = Image.new('RGB', (columns * TILE, rows * TILE))
    for row in range(rows):
        for column in range(columns):
            is_border = row in (0, rows - 1) or column in (0, columns - 1)
            image.paste(tile('lamp' if is_border else 'red_wool'), (column * TILE, row * TILE))

    blocks = [((columns - width) // 2 + column, index * 6 + 2 + row) for index, (line, width) in enumerate(zip(lines, widths)) for column, row in letters(line)]
    shade = Image.new('RGB', (TILE, TILE), '#4d100d')
    for column, row in blocks:
        image.paste(shade, (column * TILE + SHADOW, row * TILE + SHADOW))
    for column, row in blocks:
        image.paste(tile('gold'), (column * TILE, row * TILE))
    return image


def lit(image, light):
    """A mesma conta de cor de WORLD_FRAGMENT (spawn-shaders.js), para o fundo casar com os quadros do voo."""
    def channel(value, gain):
        color = (value / 255) ** 2.2 * gain
        return round(min(1, color / (color + 0.72) * 1.62) ** (1 / 2.2) * 255)

    result = Image.new('RGB', image.size)
    result.putdata([tuple(channel(value, gain) for value, gain in zip(pixel, light)) for pixel in image.getdata()])
    return result


def wall(pillar_light, lamp_light):
    image = Image.new('RGB', (TILE * 4, TILE))
    image.paste(lit(tile('lamp'), lamp_light), (0, 0))
    for column in range(1, 4):
        image.paste(lit(tile('pillar'), pillar_light), (column * TILE, 0))
    return image


def build():
    files = {f'sign-{name}': sign(lines) for name, lines in SIGNS.items()}
    files['water-day'] = lit(tile('water'), (0.91, 0.90, 0.90))
    files['water-night'] = lit(tile('water'), (1.32, 1.25, 1.25))
    files['wall-day'] = wall((1.0, 0.95, 0.86), (1.15, 1.15, 1.15))
    files['wall-night'] = wall((0.50, 0.33, 0.24), (2.1, 2.1, 2.1))
    files['bricks'] = lit(tile('nether_bricks'), (0.34, 0.34, 0.34))
    files['wool'] = tile('red_wool')
    files['lamp'] = tile('lamp')
    files['blocks'] = Image.open(IMAGES / 'blocks.png').convert('RGBA')
    return files


assert len(FONT) == 17, f'Builder.FONT mudou: {sorted(FONT)}'

files = build()

if '--check' in sys.argv:
    stale = [name for name, image in files.items() if Image.open(MEDIA / f'{name}.png').convert(image.mode).tobytes() != image.tobytes()]
    sys.exit(f'Regenere com tools/page_signs.py: {stale}' if stale else 0)

for name, image in files.items():
    image.save(MEDIA / f'{name}.png', optimize=True)
