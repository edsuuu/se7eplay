<div class="grid min-h-svh max-lg:grid-rows-[auto_1fr] lg:grid-cols-[1fr_minmax(30rem,38rem)]">
    <a href="{{ route('home') }}" class="relative flex items-end overflow-hidden bg-[url(/images/spawn-day.jpg)] bg-cover bg-center p-5 max-lg:h-48 sm:p-8 lg:sticky lg:top-0 lg:h-svh dark:bg-[url(/images/spawn-night.jpg)]">
        <x-wordmark class="text-[clamp(5rem,13vw,13rem)]" />
        <span class="sr-only">Voltar para a loja</span>
    </a>

    <main class="gate-form relative flex flex-col bg-paper lg:justify-center px-5 py-12 sm:px-12">
        <x-theme-toggle class="absolute top-4 right-4 max-lg:-top-44" />
        {{ $slot }}
    </main>
</div>
