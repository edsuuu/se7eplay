"""Fotografa o site para o workflow telas e falha se achar estouro lateral, erro de script ou falha de acessibilidade.

Uso: DB_DATABASE=banco.sqlite python3 tools/screenshots.py http://127.0.0.1:8000 pasta-das-fotos
"""
import os
import re
import sqlite3
import sys
from pathlib import Path

import yaml
from axe_playwright_python.sync_playwright import Axe
from playwright.sync_api import sync_playwright

BASE, SHOTS = sys.argv[1], Path(sys.argv[2])
SIZES = [(375, 812), (768, 1024), (1440, 900)]
TABLES = """
CREATE TABLE IF NOT EXISTS se7e_packages (id TEXT PRIMARY KEY, name TEXT, price REAL, days INTEGER, perks TEXT, sort INTEGER);
CREATE TABLE IF NOT EXISTS se7e_orders (id INTEGER PRIMARY KEY, created_at TEXT DEFAULT CURRENT_TIMESTAMP, nick TEXT,
    package TEXT, price REAL, status TEXT DEFAULT 'pending', delivered_at TEXT);
DELETE FROM se7e_packages;
"""
problems = []


def seed_packages():
    packages = yaml.safe_load(Path('plugin/config.yml').read_text())['store']['packages']
    rows = [(key, item['name'], item['price'], item['days'], '\n'.join(item['perks']), sort) for sort, (key, item) in enumerate(packages.items())]
    with sqlite3.connect(os.environ['DB_DATABASE']) as database:
        database.executescript(TABLES)
        database.executemany('INSERT INTO se7e_packages VALUES (?, ?, ?, ?, ?, ?)', rows)


def clear_packages():
    with sqlite3.connect(os.environ['DB_DATABASE']) as database:
        database.execute('DELETE FROM se7e_packages')


def check(name, condition, detail=''):
    if not condition:
        problems.append(f'{name}: {detail}')


def new_page(browser, size, scheme='light', motion='reduce', state=None, script=True):
    context = browser.new_context(viewport={'width': size[0], 'height': size[1]}, color_scheme=scheme, reduced_motion=motion, storage_state=state,
                                  java_script_enabled=script)
    page = context.new_page()
    page.on('pageerror', lambda error: problems.append(f'{page.url}: erro de script: {error}'))
    page.on('response', lambda response: check(response.url, response.status < 400, f'resposta {response.status}'))
    return page


def shoot(page, name, full=True, axe=True):
    page.evaluate('document.fonts.ready')
    page.wait_for_timeout(300)
    if full:
        page.evaluate("document.querySelectorAll('img[loading=lazy]').forEach((image) => image.loading = 'eager')")
        page.wait_for_function('[...document.images].every((image) => image.complete)')
    page.screenshot(path=SHOTS / f'{name}.jpg', type='jpeg', quality=82, full_page=full)
    wide = page.evaluate('document.documentElement.scrollWidth - document.documentElement.clientWidth')
    check(name, wide <= 0, f'estouro lateral de {wide}px')
    if axe:
        for rule in Axe().run(page).response['violations']:
            nodes = '; '.join(f"{node['target']} {node['any'][0]['message'] if node['any'] else ''}" for node in rule['nodes'][:4])
            check(name, rule['impact'] not in ('serious', 'critical'), f"axe {rule['id']} ({len(rule['nodes'])}): {nodes}")


def open_page(page, path):
    page.goto(BASE + path, wait_until='networkidle')


def guest_screens(browser, size, scheme):
    tag = f'{size[0]}-{scheme}'
    page = new_page(browser, size, scheme)
    open_page(page, '/')
    shoot(page, f'loja-{tag}')
    zoom = page.evaluate("Math.max(...[...document.querySelectorAll('.portal-frame img')].map((image) => Math.max(image.clientWidth / image.naturalWidth, image.clientHeight / image.naturalHeight)))")
    check(f'loja-{tag}', zoom <= 1, f'foto do jogo ampliada {zoom:.2f}x')
    page.get_by_role('button', name='Escolher VIP Ouro').click()
    page.get_by_role('button', name='Escolhido VIP Ouro').wait_for()
    page.locator('#nick').fill('a b')
    page.locator('#nick').blur()
    page.locator('#nick-error').wait_for()
    shoot(page, f'loja-nick-errado-{tag}')
    if scheme == 'light':
        page.locator('#nick').fill('Steve')
        page.get_by_role('button', name='Pagar').click()
        page.get_by_text('VIP Ouro confirmado').wait_for()
        page.locator('#carrinho').scroll_into_view_if_needed()
        shoot(page, f'loja-comprado-{tag}', full=False)
    for name, path in (('design-system', '/design-system'), ('entrar', '/login'), ('cadastro', '/register'), ('esqueci', '/forgot-password')):
        open_page(page, path)
        shoot(page, f'{name}-{tag}')
    page.context.close()


def sign_in(browser):
    page = new_page(browser, SIZES[0])
    open_page(page, '/login')
    page.locator('input[type=email]').fill('admin@admin.com')
    page.locator('input[type=password]').fill('errada')
    page.get_by_role('button', name='Entrar', exact=True).click()
    page.locator('[data-flux-error]:visible').first.wait_for()
    shoot(page, 'entrar-erro-375-light')
    page.locator('input[type=password]').fill('123')
    page.get_by_role('button', name='Entrar', exact=True).click()
    page.wait_for_url('**/dashboard')
    open_page(page, '/settings/security')
    if 'confirm' in page.url:
        shoot(page, 'confirmar-senha-375-light')
        page.locator('input[type=password]').fill('123')
        page.get_by_role('button', name='Confirmar', exact=True).click()
        page.wait_for_url('**/settings/security')
    state = page.context.storage_state()
    page.context.close()
    return state


def account_screens(browser, size, scheme, state):
    tag = f'{size[0]}-{scheme}'
    page = new_page(browser, size, scheme, state=state)
    open_page(page, '/dashboard')
    shoot(page, f'painel-{tag}')
    if size[0] < 1024:
        page.get_by_role('button', name='Abrir menu').click()
        page.wait_for_timeout(500)
        shoot(page, f'menu-{tag}', full=False)
    for name, path in (('perfil', '/settings/profile'), ('seguranca', '/settings/security')):
        open_page(page, path)
        shoot(page, f'{name}-{tag}')
    page.get_by_role('button', name='Ativar verificação em duas etapas').click()
    page.locator('dialog[open] svg').first.wait_for()
    page.wait_for_timeout(1500)
    shoot(page, f'duas-etapas-{tag}', full=False)
    page.context.close()


def scene_screens(browser, size, scheme):
    tag = f'{size[0]}-{scheme}'
    page = new_page(browser, size, scheme, motion='no-preference')
    open_page(page, '/')
    page.locator('[data-spawn][data-ready]').wait_for(timeout=60_000)
    page.wait_for_timeout(1500)
    shoot(page, f'cena-topo-{tag}', full=False, axe=False)
    for step in (0.5, 1):
        page.evaluate("(step) => { const hero = document.getElementById('topo'); scrollTo({ top: (hero.offsetHeight - innerHeight) * step, behavior: 'instant' }) }", step)
        page.wait_for_timeout(4000)
        shoot(page, f'cena-{int(step * 100)}-{tag}', full=False, axe=False)
    for anchor in ('#vip', '#carrinho', '#servidor', '.counter:not(aside)', '#entrar') if scheme == 'light' else ():
        page.evaluate("(anchor) => document.querySelector(anchor).scrollIntoView({ behavior: 'instant' })", anchor)
        page.wait_for_timeout(1200)
        shoot(page, f"rolando-{re.sub('[^a-z]', '', anchor)}-{tag}", full=False, axe=False)
    page.context.close()


def fallback_screens(browser, size, name):
    page = new_page(browser, size, motion='no-preference')
    if name == 'script-falhou':
        page.route('**/store-*.js', lambda route: route.abort())
    open_page(page, '/')
    if name == 'contexto-perdido':
        page.locator('[data-spawn][data-ready]').wait_for(timeout=60_000)
        page.evaluate("document.querySelector('[data-spawn] canvas').getContext('webgl2').getExtension('WEBGL_lose_context').loseContext()")
    page.locator('[data-spawn][data-failed]').wait_for(timeout=60_000)
    page.wait_for_timeout(1000)
    check_hero(page, size, name)
    shoot(page, f'{name}-{size[0]}', full=False)
    page.context.close()


def check_hero(page, size, name):
    height = page.locator('#topo').bounding_box()['height']
    check(f'{name}-{size[0]}', height == size[1], f'a abertura ficou com {height}px')


def scriptless_screens(browser, size):
    page = new_page(browser, size, motion='no-preference', script=False)
    open_page(page, '/')
    check_hero(page, size, 'sem-javascript')
    page.screenshot(path=SHOTS / f'sem-javascript-{size[0]}.jpg', type='jpeg', quality=82)
    page.screenshot(path=SHOTS / f'sem-javascript-inteira-{size[0]}.jpg', type='jpeg', quality=82, full_page=True)
    page.context.close()


def keyboard(browser):
    page = new_page(browser, SIZES[2])
    open_page(page, '/login')
    ring = page.evaluate("getComputedStyle(document.querySelector('input[type=email]:focus')).boxShadow")
    check('teclado', '2px' in ring or '4px' in ring, f'campo sem anel de foco: {ring}')
    open_page(page, '/')
    for _ in range(7):
        page.keyboard.press('Tab')
    shoot(page, 'foco-1440', full=False)
    page.get_by_role('button', name='Modo noite').focus()
    page.keyboard.press('Enter')
    check('teclado', page.evaluate("document.documentElement.classList.contains('dark')"), 'Enter não ligou o modo noite')
    page.locator('.hero [x-ref=ip]').click()
    page.get_by_text('IP copiado').first.wait_for(state='attached', timeout=5000)
    page.context.close()


def main():
    SHOTS.mkdir(parents=True, exist_ok=True)
    seed_packages()

    with sync_playwright() as playwright:
        plain = playwright.chromium.launch()
        state = sign_in(plain)
        for size in SIZES:
            for scheme in ('light', 'dark'):
                guest_screens(plain, size, scheme)
                account_screens(plain, size, scheme, state)
        keyboard(plain)
        for size in SIZES:
            scriptless_screens(plain, size)

        scene = playwright.chromium.launch(args=['--use-angle=swiftshader', '--enable-unsafe-swiftshader'])
        for size in SIZES:
            for scheme in ('light', 'dark'):
                scene_screens(scene, size, scheme)
        fallback_screens(scene, SIZES[2], 'contexto-perdido')
        fallback_screens(scene, SIZES[2], 'script-falhou')
        scene.close()

        blind = playwright.chromium.launch(args=['--disable-3d-apis'])
        for size in (SIZES[0], SIZES[2]):
            fallback_screens(blind, size, 'sem-webgl')
        blind.close()

        clear_packages()
        for size in (SIZES[0], SIZES[2]):
            page = new_page(plain, size)
            open_page(page, '/')
            page.locator('#vip').scroll_into_view_if_needed()
            shoot(page, f'loja-vazia-{size[0]}')
            page.context.close()
        plain.close()

    print('\n'.join(dict.fromkeys(problems)) or 'Nenhum problema.')
    sys.exit(1 if problems else 0)


if __name__ == '__main__':
    main()
