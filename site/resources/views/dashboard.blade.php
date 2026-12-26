<x-layout :title="__('Dashboard')" layout="sidebar">
    <x-sign level="1" small>CONTA</x-sign>

    <p class="mt-8 max-w-xl text-xl">Olá, {{ auth()->user()->name }}. Para comprar um VIP, você só precisa do seu nick no jogo.</p>

    <div class="mt-8 flex flex-wrap gap-5">
        <a href="{{ route('home') }}#vip" class="pixel-button">Ver os VIPs</a>
        <a href="{{ route('profile.edit') }}" wire:navigate class="pixel-button pixel-button-stone">Editar perfil</a>
    </div>
</x-layout>
