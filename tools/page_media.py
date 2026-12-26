"""Grava para a página o voo da cena 3D da loja, quadro a quadro, e as fotos da loja com um pedido de exemplo.

Uso: DB_DATABASE=banco.sqlite python3 tools/page_media.py http://127.0.0.1:8000 pasta
"""
import io

from PIL import Image
from playwright.sync_api import sync_playwright

from screenshots import SHOTS, clear_packages, open_page, seed_packages

FRAMES = 60
SCALE = 1.5
SHAPES = {
    'paisagem': {'window': (1280, 800), 'frame': (1280, 800), 'quality': 28},
    'retrato': {'window': (540, 960), 'frame': (648, 1152), 'quality': 30},
}
SCHEMES = {'dia': 'light', 'noite': 'dark'}
NICK = 'Lia_2014'


def picture(target, **options):
    return Image.open(io.BytesIO(target.screenshot(**options))).convert('RGB')


def flight(browser, shape, moment):
    size, frame, quality = SHAPES[shape].values()
    folder = SHOTS / 'frames' / f'{moment}-{shape}'
    folder.mkdir(parents=True, exist_ok=True)
    context = browser.new_context(viewport={'width': size[0], 'height': size[1]}, device_scale_factor=SCALE, color_scheme=SCHEMES[moment], reduced_motion='no-preference')
    page = context.new_page()
    page.clock.install()
    open_page(page, '/')
    page.add_style_tag(content='header, .hero-copy, .hero-stage ~ * { visibility: hidden }')
    page.locator('[data-spawn][data-ready]').wait_for(timeout=120_000)
    page.wait_for_timeout(1500)
    page.clock.pause_at(page.evaluate('Date.now()') + 1000)
    sheet = Image.new('RGB', (8 * 240, -(-FRAMES // 8) * (240 * size[1] // size[0])))

    for index in range(FRAMES):
        page.evaluate("(step) => { const hero = document.getElementById('topo'); scrollTo({ top: (hero.offsetHeight - innerHeight) * step, behavior: 'instant' }) }", index / (FRAMES - 1))
        for _ in range(12 if index == FRAMES - 1 else 3):
            page.clock.fast_forward(80)
        shot = picture(page)
        if index == 0:
            shot.save(SHOTS / f'spawn-{moment}-{shape}.webp', quality=72, method=6)
        else:
            shot.resize(frame, Image.LANCZOS).save(folder / f'{index:02}.webp', quality=quality, method=6)
        shot.thumbnail((240, 1000))
        sheet.paste(shot, (index % 8 * 240, index // 8 * shot.height))

    sheet.save(SHOTS / f'folha-{moment}-{shape}.jpg', quality=85)
    context.close()


def shop_page(browser, width, height, scheme='light'):
    context = browser.new_context(viewport={'width': width, 'height': height}, device_scale_factor=2, color_scheme=scheme, reduced_motion='reduce')
    page = context.new_page()
    open_page(page, '/')
    page.evaluate('document.fonts.ready')
    return page


def save_photo(photo, name):
    photo.save(SHOTS / f'{name}.webp', quality=82, method=6)


def save_element(page, selector, name, left=0):
    page.add_style_tag(content='header, a[href="#carrinho"] { display: none !important } #topo { visibility: hidden }')
    page.wait_for_timeout(400)
    photo = picture(page.locator(selector))
    save_photo(photo.crop((left, 2, photo.width, photo.height - 2)), name)


def choose_gold(page):
    page.get_by_role('button', name='Escolher VIP Ouro').click()
    page.get_by_role('button', name='Escolhido VIP Ouro').wait_for()


def type_nick(page, nick):
    page.locator('#nick').fill(nick)
    page.locator('#nick').blur()


def shop(browser):
    for moment, scheme in SCHEMES.items():
        page = shop_page(browser, 1440, 1800, scheme)
        choose_gold(page)
        type_nick(page, NICK)
        save_element(page, '#vip', f'loja-vip-{moment}')
        page.context.close()

        page = shop_page(browser, 375, 812, scheme)
        choose_gold(page)
        page.locator('[data-tier=ouro].step').scroll_into_view_if_needed()
        page.evaluate("scrollTo({ top: document.querySelector('[data-tier=ouro].step').getBoundingClientRect().top + scrollY - 90, behavior: 'instant' })")
        page.wait_for_timeout(600)
        if page.locator('#servidor').bounding_box()['y'] < 812:
            raise SystemExit('loja-celular: a foto pegou a seção com prints do jogo')
        save_photo(picture(page), f'loja-celular-{moment}')
        page.context.close()

    for width in (375, 1200):
        page = shop_page(browser, width, 1800)
        choose_gold(page)
        type_nick(page, NICK)
        page.get_by_role('button', name='Pagar').click()
        page.get_by_text('VIP Ouro confirmado').wait_for()
        left = page.evaluate("""() => {
            const cart = document.getElementById('carrinho');
            const nick = cart.children[1].getBoundingClientRect().left - cart.getBoundingClientRect().left;
            return Math.round((nick - parseFloat(getComputedStyle(cart).paddingLeft)) * devicePixelRatio);
        }""")
        save_element(page, '#carrinho', f'loja-pago-{width}', left)
        page.context.close()

    page = shop_page(browser, 375, 1800)
    choose_gold(page)
    type_nick(page, 'a b')
    page.locator('#nick-error').wait_for()
    save_element(page, '#carrinho', 'loja-nick-errado')
    page.context.close()

    clear_packages()
    for moment, scheme in SCHEMES.items():
        for width in (375, 1440):
            page = shop_page(browser, width, 1800, scheme)
            save_element(page, '#vip', f'loja-fora-do-ar-{moment}-{width}')
            page.context.close()


def main():
    SHOTS.mkdir(parents=True, exist_ok=True)
    seed_packages()
    with sync_playwright() as playwright:
        browser = playwright.chromium.launch()
        shop(browser)
        browser.close()

        browser = playwright.chromium.launch(args=['--use-angle=swiftshader', '--enable-unsafe-swiftshader'])
        for moment in SCHEMES:
            for shape in SHAPES:
                flight(browser, shape, moment)
        browser.close()


if __name__ == '__main__':
    main()
