<!DOCTYPE html>
<html lang="{{ str_replace('_', '-', app()->getLocale()) }}" class="dark scheme-dark">
    <head>
        <meta charset="utf-8" />
        <meta name="viewport" content="width=device-width, initial-scale=1.0" />
        <meta name="description" content="67Play - Farme a sua AURA: servidor de Minecraft FullPvP com minas PvP, rankup, plots e armas especiais. Compre seu VIP e receba na hora no jogo." />
        <meta name="theme-color" content="#0a0a0a" />
        <meta property="og:image" content="{{ asset('favicon.png') }}" />

        <title>
            {{ filled($title ?? null) ? $title.' - '.config('app.name', 'Laravel') : config('app.name', 'Laravel') }}
        </title>

        <link rel="icon" href="/favicon.png" type="image/png">
        <link rel="apple-touch-icon" href="/favicon.png">

        @fonts

        @vite(['resources/css/app.css', 'resources/js/app.js'])

        @livewireStyles
    </head>
    <body class="min-h-screen bg-zinc-950">
        @if($layout === 'sidebar')
            <x-sidebar />
        @elseif($layout === 'navbar')
            <flux:header container class="border-b border-zinc-700 bg-zinc-900">
                <x-app-logo href="{{ route('home') }}" class="min-h-11" wire:navigate />
            </flux:header>
        @endif

        <flux:main container>
            {{ $slot }}
        </flux:main>

        @livewireScripts
        @fluxScripts
    </body>
</html>
