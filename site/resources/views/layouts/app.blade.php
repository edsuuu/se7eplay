<!DOCTYPE html>
<html lang="{{ str_replace('_', '-', app()->getLocale()) }}">
    <head>
        <meta charset="utf-8" />
        <meta name="viewport" content="width=device-width, initial-scale=1.0" />
        <meta name="description" content="67Play: servidor FullPvP de Minecraft para as versões atuais, do 1.8 à mais nova. Minas, rankup, plots e armas especiais. Compre seu VIP e receba no jogo em segundos." />
        <meta name="theme-color" content="#14090e" />
        <meta property="og:image" content="{{ asset('images/spawn-day.jpg') }}" />

        <title>
            {{ filled($title ?? null) ? $title.' - '.config('app.name', 'Laravel') : config('app.name', 'Laravel') }}
        </title>

        <link rel="icon" href="/favicon.png" type="image/png">
        <link rel="apple-touch-icon" href="/favicon.png">

        @fonts

        @vite(['resources/css/app.css', 'resources/js/app.js'])

        @stack('scripts')

        @livewireStyles
        @fluxAppearance
    </head>
    <body class="min-h-screen">
        @if($layout === 'store')
            {{ $slot }}
        @elseif($layout === 'sidebar')
            <x-sidebar />

            <flux:header class="border-b-4 border-line bg-surface lg:hidden">
                <flux:sidebar.toggle icon="bars-2" aria-label="Abrir menu" />
                <x-app-logo href="{{ route('home') }}" class="ms-2 self-center" />
                <flux:spacer />
                <x-theme-toggle />
            </flux:header>

            <flux:main container>
                {{ $slot }}
            </flux:main>
        @else
            <x-gate>
                {{ $slot }}
            </x-gate>
        @endif

        @livewireScripts
        @fluxScripts
    </body>
</html>
