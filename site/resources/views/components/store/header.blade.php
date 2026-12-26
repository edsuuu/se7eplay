<header x-data="{ isPastHero: false }" x-on:scroll.window.passive="isPastHero = document.getElementById('topo').getBoundingClientRect().bottom < 72"
        x-bind:class="isPastHero ? 'bg-black' : 'bg-transparent'"
        class="fixed inset-x-0 top-0 z-30 flex items-center justify-between gap-3 px-3 py-2 transition-colors duration-300 sm:px-8">
    <a href="#topo" class="flex min-h-11 items-center bg-black/60 px-3 pt-1 pb-2">
        <x-wordmark class="text-4xl" />
        <span class="sr-only">Voltar ao topo</span>
    </a>

    <nav aria-label="Seções" class="flex items-stretch bg-black/60 font-semibold text-white">
        <a href="#vip" class="flex min-h-11 items-center px-3 hover:bg-white/15 sm:px-4">VIP</a>
        <a href="#servidor" class="hidden min-h-11 items-center px-4 hover:bg-white/15 sm:flex">Servidor</a>
        <a href="#entrar" class="flex min-h-11 items-center px-3 hover:bg-white/15 sm:px-4">Como entrar</a>
        <x-theme-toggle class="bg-transparent hover:bg-white/15" />
    </nav>
</header>
