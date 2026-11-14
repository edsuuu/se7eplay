"""Gera o pacote de texturas do servidor (server/resourcepack/se7e.zip): a aura dos itens VIP e da armadura vestida.

Item: continua com o modelo do jogo (nada da textura vanilla vai pro pacote) e ganha junto, por cima, uma placa fina um
pouco maior que ele (20x20, 2 pixels de folga em cada lado, pra ponta da espada caber) com o contorno colorido que pulsa,
desenhado em volta do formato do item. Placa achatada: na mão não vira bloquinho nem buga na defesa. Qual item ganha
qual contorno sai do custom_model_data que o plugin põe nele (Weapons.cooldownGroup): "se7e_<id>", ou "se7e_x" pros itens
X (nível 10, o do dono: RGB, amarelo/vermelho/roxo/azul). A maçã dourada encantada tem a aura sempre. Sem o pacote, o item aparece normal.

Armadura vestida (diamante/netherite VIP): textura própria (se7e:<material>_7 amarela, se7e:<material>_x com as cores do dono) com a
borda de cada parte pintada na cor da aura; o plugin troca o asset do equippable do item.

uso: python tools/build_resourcepack.py [caminho do .jar do cliente]   (padrão: .minecraft/versions/26.3/26.3.jar)
O .jar só é lido pra saber o formato (a silhueta) de cada item, as posições de mão/barra e a definição vanilla dele.
"""
import hashlib, io, json, os, sys, zipfile
from PIL import Image

ROOT = os.path.dirname(os.path.dirname(os.path.abspath(__file__)))
JAR = sys.argv[1] if len(sys.argv) > 1 else os.path.expandvars(r'%APPDATA%\.minecraft\versions\26.3\26.3.jar')
OUT = os.path.join(ROOT, 'server', 'resourcepack', 'se7e.zip')

GOLD = ((255, 200, 40), (255, 240, 140))
RGB = [(255, 220, 0), (255, 30, 30), (170, 40, 255), (40, 90, 255)]  # aura do dono (itens X): amarelo, vermelho, roxo, azul
# item VIP (id do plugin) -> item base e as duas cores do contorno (pulsa de uma pra outra)
AURAS = {
    'raio': ('diamond_axe', (90, 230, 255), (255, 255, 255)),          # Machado do Thor: elétrico
    'flechas': ('diamond_sword', (0, 220, 255), (120, 255, 255)),      # VIP7: azul
    'terremoto': ('golden_sword', (255, 120, 20), (150, 80, 20)),      # laranja e marrom
    'platina': ('iron_sword', (200, 240, 255), (255, 255, 255)),       # gelo
    'antimagia': ('netherite_sword', (170, 40, 255), (255, 80, 220)),  # roxo
    **{k: (b, *GOLD) for k, b in {  # itens VII: dourado
        'espada dima 7': 'diamond_sword', 'espada nether 7': 'netherite_sword', 'machado dima 7': 'diamond_axe',
        'pic diamante 7': 'diamond_pickaxe', 'pic netherite 7': 'netherite_pickaxe',
        'elmo dima 7': 'diamond_helmet', 'peito dima 7': 'diamond_chestplate', 'calca dima 7': 'diamond_leggings', 'bota dima 7': 'diamond_boots',
        'arco 7': 'bow',
        'elmo nether 7': 'netherite_helmet', 'peito nether 7': 'netherite_chestplate', 'calca nether 7': 'netherite_leggings',
        'bota nether 7': 'netherite_boots'}.items()},
}
APPLE = ((255, 215, 60), (255, 90, 200))  # maçã dourada encantada: dourado e rosa
ARMOR = {'7': [(255, 200, 40)], 'x': RGB}  # armadura vestida: VII amarela, X com as cores do dono em faixas
FRAMES, PAD = 8, 2
SIZE = 16 + 2 * PAD


def mix(pal, k):
    """Cor no ponto k (0..1) do ciclo pelas cores da paleta, voltando pra primeira."""
    k = (k % 1) * len(pal)
    a, b, f = pal[int(k)], pal[(int(k) + 1) % len(pal)], k - int(k)
    return tuple(round(a[i] + (b[i] - a[i]) * f) for i in range(3))


def ring_of(mask):
    alpha = mask.getchannel('A').load()
    inside = lambda x, y: 0 <= x - PAD < 16 and 0 <= y - PAD < 16 and alpha[x - PAD, y - PAD] > 0
    return [(x, y) for x in range(SIZE) for y in range(SIZE)
            if not inside(x, y) and any(inside(x + dx, y + dy) for dx in (-1, 0, 1) for dy in (-1, 0, 1))]


def outline_rgb(mask):
    """Itens X: 16 quadros com as cores do dono correndo pelo contorno (cada ponto numa fase)."""
    ring, frames = ring_of(mask), 16
    strip = Image.new('RGBA', (SIZE, SIZE * frames), (0, 0, 0, 0))
    px = strip.load()
    for f in range(frames):
        for (x, y) in ring: px[x, y + f * SIZE] = mix(RGB, f / frames + (x + y) / (2 * SIZE)) + (255,)
    return strip


def outline(mask, c1, c2):
    """Faixa de 8 quadros 20x20: anel sólido de 1 pixel colado no item, pulsando entre as duas cores."""
    ring = ring_of(mask)
    strip = Image.new('RGBA', (SIZE, SIZE * FRAMES), (0, 0, 0, 0))
    px = strip.load()
    for f in range(FRAMES):
        k = 1 - abs(f - FRAMES / 2) / (FRAMES / 2)  # 0 -> 1 -> 0
        col = tuple(round(c1[i] + (c2[i] - c1[i]) * k) for i in range(3))
        for (x, y) in ring: px[x, y + f * SIZE] = col + (255,)  # opaco: meio transparente parecia pixel faltando
    return strip


# caixas do boneco na textura de armadura 64x32: (u, v, largura, altura, profundidade)
BOXES = [(0, 0, 8, 8, 8), (32, 0, 8, 8, 8), (16, 16, 8, 12, 4), (40, 16, 4, 12, 4), (0, 16, 4, 12, 4)]


def armor_outline(img, pal):
    """Pinta na cor da aura (várias cores: em faixas na diagonal) a borda de cada face de cada parte (e a volta dos buracos), só onde a armadura tem pixel."""
    img = img.convert('RGBA')
    assert img.size == (64, 32), img.size
    src, out = img.load(), img.copy()
    po = out.load()
    for u, v, w, h, d in BOXES:
        for x0, y0, fw, fh in [(u + d, v, w, d), (u + d + w, v, w, d), (u, v + d, d, h), (u + d, v + d, w, h),
                               (u + d + w, v + d, d, h), (u + 2 * d + w, v + d, w, h)]:
            for x in range(x0, x0 + fw):
                for y in range(y0, y0 + fh):
                    if src[x, y][3] == 0: continue
                    hole = any(x0 <= x + dx < x0 + fw and y0 <= y + dy < y0 + fh and src[x + dx, y + dy][3] == 0
                               for dx, dy in ((1, 0), (-1, 0), (0, 1), (0, -1)))
                    if hole or x in (x0, x0 + fw - 1) or y in (y0, y0 + fh - 1): po[x, y] = pal[(x + y) // 2 % len(pal)] + (255,)
    return out


def png(img):
    buf = io.BytesIO()
    img.save(buf, 'PNG')
    return buf.getvalue()


def main():
    jar = zipfile.ZipFile(JAR)
    load = lambda path: json.loads(jar.read(path))
    gen, hand = load('assets/minecraft/models/item/generated.json'), load('assets/minecraft/models/item/handheld.json')
    display_generated = gen['display']
    display_handheld = {**gen['display'], **hand['display']}
    files = {'pack.mcmeta': json.dumps({'pack': {'description': '§6§l67§e§lPlay §7- Farme a sua AURA', 'min_format': 65, 'max_format': 999}}, indent=2)}

    def aura_model(name, base, c1=None, c2=None):
        """Textura animada do contorno + o modelo da placa; devolve o modelo pra entrar no composite."""
        model = load(f'assets/minecraft/models/item/{base}.json')
        tex = model['textures']['layer0'].split(':')[-1]  # a maçã encantada usa a textura da comum
        mask = Image.open(io.BytesIO(jar.read(f'assets/minecraft/textures/{tex}.png'))).convert('RGBA')
        files[f'assets/se7e/textures/item/{name}.png'] = png(outline(mask, c1, c2) if c1 else outline_rgb(mask))  # sem cor: RGB
        files[f'assets/se7e/textures/item/{name}.png.mcmeta'] = json.dumps({'animation': {'frametime': 2, 'interpolate': True}})
        lo, hi, a, b = -PAD, 16 + PAD, 7.48, 8.52  # placa da frente e de trás, coladas no item (que vai de 7.5 a 8.5)
        files[f'assets/se7e/models/item/{name}.json'] = json.dumps({
            'gui_light': 'front',
            'display': display_handheld if model.get('parent', '').endswith('handheld') else display_generated,
            'textures': {'aura': f'se7e:item/{name}', 'particle': f'se7e:item/{name}'},
            'elements': [{'from': [lo, lo, a], 'to': [hi, hi, b], 'shade': False, 'faces': {
                'south': {'uv': [0, 0, 16, 16], 'texture': '#aura'},
                'north': {'uv': [16, 0, 0, 16], 'texture': '#aura'}}}]}, indent=2)
        return {'type': 'minecraft:model', 'model': f'se7e:item/{name}'}

    cases = {}  # item base -> [(valor do custom_model_data, modelo da aura)]
    for item, (base, c1, c2) in AURAS.items():
        name = 'se7e_' + item.replace(' ', '_')
        cases.setdefault(base, []).append((name, aura_model(name, base, c1, c2)))
    for base in list(cases):  # item X (do dono) de qualquer base: contorno RGB
        cases[base].append(('se7e_x', aura_model(f'se7e_x_{base}', base)))
    # definição do item vanilla: com o custom_model_data do item VIP, o modelo de sempre + a placa da aura; sem, o de sempre
    for base, entries in cases.items():
        vanilla = load(f'assets/minecraft/items/{base}.json')['model']  # armadura: mantém os acabamentos (trims)
        files[f'assets/minecraft/items/{base}.json'] = json.dumps({'model': {
            'type': 'minecraft:select', 'property': 'minecraft:custom_model_data', 'index': 0,
            'cases': [{'when': n, 'model': {'type': 'minecraft:composite', 'models': [vanilla, m]}} for n, m in entries],
            'fallback': vanilla}}, indent=2)
    apple = load('assets/minecraft/items/enchanted_golden_apple.json')['model']
    files['assets/minecraft/items/enchanted_golden_apple.json'] = json.dumps({'model': {
        'type': 'minecraft:composite', 'models': [apple, aura_model('se7e_maca_encantada', 'enchanted_golden_apple', *APPLE)]}}, indent=2)

    # armadura vestida: cópia da vanilla com a borda das partes na cor da aura
    for mat in ('diamond', 'netherite'):
        eq = load(f'assets/minecraft/equipment/{mat}.json')
        for tier, col in ARMOR.items():
            name = f'{mat}_{tier}'
            for layer in ('humanoid', 'humanoid_leggings'):
                img = Image.open(io.BytesIO(jar.read(f'assets/minecraft/textures/entity/equipment/{layer}/{mat}.png')))
                files[f'assets/se7e/textures/entity/equipment/{layer}/{name}.png'] = png(armor_outline(img, col))
            layers = {k: ([{'texture': f'se7e:{name}'}] if k in ('humanoid', 'humanoid_leggings') else v) for k, v in eq['layers'].items()}
            files[f'assets/se7e/equipment/{name}.json'] = json.dumps({**eq, 'layers': layers}, indent=2)

    os.makedirs(os.path.dirname(OUT), exist_ok=True)
    with zipfile.ZipFile(OUT, 'w', zipfile.ZIP_DEFLATED) as z:
        for path, data in sorted(files.items()):
            z.writestr(zipfile.ZipInfo(path, (2026, 1, 1, 0, 0, 0)), data)  # data fixa: o sha1 só muda se o conteúdo mudar
    print(OUT)
    print('sha1', hashlib.sha1(open(OUT, 'rb').read()).hexdigest())


if __name__ == '__main__':
    main()
