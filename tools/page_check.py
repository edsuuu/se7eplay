"""Confere e fotografa a página do projeto, servida em /se7eplay/ como no GitHub Pages.

Uso: python3 tools/page_check.py pasta-das-fotos
"""
import io
import re
import statistics
import sys
import tempfile
import threading
from functools import partial
from http.server import SimpleHTTPRequestHandler, ThreadingHTTPServer
from pathlib import Path

from axe_playwright_python.sync_playwright import Axe
from PIL import Image, ImageChops, ImageStat
from playwright.sync_api import sync_playwright

SHOTS = Path(sys.argv[1])
PAGE = Path('page').resolve()
SIZES = [(320, 700), (375, 812), (768, 1024), (1440, 900)]
STEPS = ('paid', 'delivering', 'delivered')
MEGABYTE = 1_000_000
problems = []


class QuietHandler(SimpleHTTPRequestHandler):
    def log_message(self, *_):
        pass


def serve():
    root = tempfile.mkdtemp()
    Path(root, 'se7eplay').symlink_to(PAGE)
    server = ThreadingHTTPServer(('127.0.0.1', 0), partial(QuietHandler, directory=root))
    threading.Thread(target=server.serve_forever, daemon=True).start()
    return f'http://127.0.0.1:{server.server_port}/se7eplay/'


def check(name, condition, detail=''):
    if not condition:
        problems.append(f'{name}: {detail}')


def open_page(browser, name, size, scheme='light', motion='no-preference', script=True):
    context = browser.new_context(viewport={'width': size[0], 'height': size[1]}, color_scheme=scheme, reduced_motion=motion, java_script_enabled=script)
    page = context.new_page()
    requests = []
    page.on('request', lambda request: requests.append(request.url))
    page.on('console', lambda message: check(name, message.type not in ('error', 'warning'), f'console: {message.text}'))
    page.on('pageerror', lambda error: check(name, False, f'erro de script: {error}'))
    page.on('response', lambda response: check(name, response.status < 400, f'{response.status} em {response.url}'))
    page.goto(BASE, wait_until='networkidle')
    label = page.locator('.button-gold').inner_text().strip()
    check(name, label.startswith('Ver o código') and 'códigono' not in label, f'botão escrito {label!r}')
    outside = [url for url in requests if not url.startswith((BASE, 'data:', 'blob:'))]
    check(name, not outside, f'pedido a outro domínio: {outside}')
    return page, requests


def scroll_flight(page, step):
    page.evaluate("(step) => { const track = document.querySelector('.flight'); scrollTo({ top: (track.offsetHeight - innerHeight) * step, behavior: 'instant' }) }", step)
    page.wait_for_timeout(500)


def snapshot(page):
    return Image.open(io.BytesIO(page.screenshot())).convert('RGB')


def no_overflow(page, name):
    wide = page.evaluate('document.documentElement.scrollWidth - document.documentElement.clientWidth')
    check(name, wide <= 0, f'rolagem lateral de {wide}px')


def walk(page):
    """Passa pela página inteira para carregar as fotos e escrever os letreiros."""
    height = page.evaluate('document.documentElement.scrollHeight')
    for top in range(0, height, page.viewport_size['height'] // 2):
        page.evaluate("(top) => scrollTo({ top, behavior: 'instant' })", top)
        page.wait_for_timeout(120)
    page.wait_for_function('[...document.images].every((image) => image.complete && image.naturalWidth > 0)')
    page.wait_for_timeout(1500)


def static_files():
    html = (PAGE / 'index.html').read_text()
    ids = set(re.findall(r'\sid="([^"]+)"', html))
    for link in re.findall(r'(?:href|src|srcset)="([^"]+)"', html):
        if link.startswith('#'):
            check('links', link[1:] in ids, f'{link} não existe')
        elif not link.startswith('https://'):
            check('links', (PAGE / link).is_file(), f'{link} não existe')
    for tag in re.findall(r'<img[^>]+>', html):
        check('imagens', all(re.search(rf'\s{name}="[^"]+"', tag) for name in ('alt', 'width', 'height')), tag)

    preview = PAGE / re.search(r'og:image" content="https://edsuuu.github.io/se7eplay/([^"]+)"', html).group(1)
    check('prévia', preview.suffix == '.jpg' and Image.open(preview).size == (1200, 630), f'{preview.name} não é JPG de 1200x630')

    text = re.sub(r'<head>.*?</head>|<[^>]+>', ' ', html, flags=re.S)
    check('texto', all(word in text for word in ('simulado', 'Mojang', 'Microsoft')), 'falta um aviso')
    check('texto', '67Play' in text and text.count('Se7ePlay') <= 1 and 'Skyblock' not in text, 'nome ou gênero errado')

    forbidden = {'pvp.jpg', 'mina.jpg', 'loja.jpg'} | {file.name for file in Path('prints').rglob('*') if file.is_file()}
    check('imagens', not [file for file in PAGE.rglob('*') if file.name in forbidden], 'print do jogo na página')

    light = sum(file.stat().st_size for file in PAGE.rglob('*') if file.suffix in ('.html', '.css', '.js', '.woff2'))
    check('peso', light <= 250_000, f'HTML, CSS, JS e letras com {light} bytes')
    for folder in (PAGE / 'media/frames').iterdir():
        frames = sorted(folder.iterdir())
        weight = sum(frame.stat().st_size for frame in frames)
        check('peso', weight <= 3.5 * MEGABYTE, f'{folder.name} com {weight} bytes')
        check('voo', len(frames) == int(re.search(r'data-frames="(\d+)"', html).group(1)) - 1, f'{folder.name} com {len(frames)} quadros')
        images = [Image.open(frame).convert('RGB').resize((160, 100)) for frame in frames]
        jumps = [sum(ImageStat.Stat(ImageChops.difference(before, after)).mean) for before, after in zip(images, images[1:])]
        check('voo', max(jumps) <= 3 * statistics.median(jumps), f'{folder.name} salta no quadro {jumps.index(max(jumps)) + 2}')


def screens(browser, engine, size, scheme):
    name = f'{engine}-{size[0]}-{scheme}'
    page, requests = open_page(browser, name, size, scheme)
    first = sum((PAGE / url.removeprefix(BASE).split('?')[0]).stat().st_size for url in requests if not url.endswith('/') and '/frames/' not in url)
    check(name, first <= 900_000, f'primeira tela com {first} bytes')
    no_overflow(page, name)
    page.wait_for_timeout(1200)

    views = []
    for step in (0, 0.25, 0.5, 0.75, 1):
        scroll_flight(page, step)
        views.append(snapshot(page))
        if engine == 'chromium':
            views[-1].save(SHOTS / f'{name}-voo-{int(step * 100):03}.jpg', quality=88)
    check(name, all(sum(ImageStat.Stat(ImageChops.difference(before, after)).mean) > 5 for before, after in zip(views, views[1:])), 'o voo não anda com a rolagem')
    red, green, blue = views[-1].getpixel((size[0] - 8, size[1] // 2))
    check(name, blue > red and blue > green, f'o voo não termina na água: {(red, green, blue)}')

    walk(page)
    no_overflow(page, name)
    hidden = page.evaluate("[...document.querySelectorAll('.sign img')].filter((image) => image.getAnimations().some((writing) => writing.playState !== 'finished')).map((image) => image.alt)")
    check(name, not hidden, f'letreiros sem escrever: {hidden}')
    if engine != 'chromium' and size[0] not in (375, 1440):
        page.context.close()
        return
    for section in ('loja', 'pvp', 'mapa', 'testes', 'instalar'):
        page.locator(f'#{section}').screenshot(path=SHOTS / f'{name}-{section}.jpg', type='jpeg', quality=85)
    page.locator('.foot').screenshot(path=SHOTS / f'{name}-rodape.jpg', type='jpeg', quality=85)
    if engine == 'chromium':
        for rule in Axe().run(page).response['violations']:
            nodes = '; '.join(str(node['target']) for node in rule['nodes'][:4])
            check(name, rule['impact'] not in ('serious', 'critical'), f"axe {rule['id']}: {nodes}")
    page.context.close()


def order(browser, engine):
    page, _ = open_page(browser, f'{engine}-pedido', (1440, 900))
    page.evaluate("""() => {
        const status = document.querySelector('[data-cell=status]');
        window.seen = [];
        new MutationObserver(() => window.seen.push(status.textContent)).observe(status, { childList: true });
        status.scrollIntoView({ block: 'center', behavior: 'instant' });
    }""")
    page.wait_for_timeout(3000)
    page.get_by_role('button', name='Repetir').click()
    for step in STEPS:
        if engine == 'chromium':
            page.screenshot(path=SHOTS / f'pedido-{step}.jpg', type='jpeg', quality=88)
        page.wait_for_timeout(900)
    page.wait_for_timeout(1000)
    seen = page.evaluate('window.seen')
    check(f'{engine}-pedido', seen == [*STEPS, *STEPS], f'a linha passou por {seen}')
    page.context.close()


def keyboard(browser, engine):
    """O WebKit do Playwright só leva o Tab aos links com Alt, como o Safari de fábrica."""
    page, _ = open_page(browser, f'{engine}-teclado', (1440, 900))
    wanted = ['Pular para o conteúdo', '67Play', 'Código no GitHub', 'Ver o código no GitHub', 'Como instalar', 'Repetir']
    for index, text in enumerate(wanted):
        page.keyboard.press('Alt+Tab' if engine == 'webkit' else 'Tab')
        found = page.evaluate("[document.activeElement.textContent.trim(), getComputedStyle(document.activeElement).outlineWidth, getComputedStyle(document.activeElement).outlineStyle]")
        check(f'{engine}-teclado', found == [text, '4px', 'solid'], f'esperava {text}, veio {found}')
        if engine == 'chromium' and index in (0, 3, 5):
            page.wait_for_timeout(700)
            snapshot(page).save(SHOTS / f'foco-{index}.jpg', quality=88)
    page.context.close()


def still(browser, engine, size, script):
    name = f"{engine}-{size[0]}-{'parado' if script else 'sem-js'}"
    page, requests = open_page(browser, name, size, motion='reduce' if script else 'no-preference', script=script)
    check(name, not [url for url in requests if '/frames/' in url], 'baixou quadros do voo')
    height = page.locator('#topo').bounding_box()['height']
    check(name, height == size[1], f'abertura com {height}px')
    for selector, count in (('.sign img', 7), ('.log li', 4), ('[data-steps] li', 3)):
        items = page.locator(selector).all()
        check(name, len(items) == count and all(item.is_visible() for item in items), f'{selector} escondido')
    check(name, page.locator('[data-cell=status]').text_content() == 'delivered', 'pedido fora de delivered')
    check(name, page.locator('[data-repeat]').is_hidden(), 'Repetir sem função')
    no_overflow(page, name)
    for image in page.locator('img').all():
        image.scroll_into_view_if_needed()
    page.wait_for_load_state('networkidle')
    if script:
        page.wait_for_timeout(500)
        blank = page.evaluate("[...document.images].filter((image) => !image.complete || !image.naturalWidth).map((image) => image.currentSrc)")
        check(name, not blank, f'imagens vazias: {blank}')
    if engine == 'chromium':
        page.screenshot(path=SHOTS / f'{name}.jpg', type='jpeg', quality=85, full_page=True)
    page.context.close()


SHOTS.mkdir(parents=True, exist_ok=True)
BASE = serve()
static_files()

with sync_playwright() as playwright:
    for engine in ('chromium', 'firefox', 'webkit'):
        browser = getattr(playwright, engine).launch()
        for size in SIZES:
            for scheme in ('light', 'dark'):
                screens(browser, engine, size, scheme)
        for size in (SIZES[1], SIZES[3]):
            still(browser, engine, size, script=True)
            still(browser, engine, size, script=False)
        order(browser, engine)
        keyboard(browser, engine)
        browser.close()

print('\n'.join(dict.fromkeys(problems)) or 'Nenhum problema.')
sys.exit(1 if problems else 0)
