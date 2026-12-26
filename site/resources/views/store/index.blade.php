<x-layout title="Loja VIP" layout="store">
    @push('scripts')
        @vite('resources/js/store.js')
        <script type="module">
            import(@js(Vite::asset('resources/js/store.js'))).catch(() => document.querySelector('[data-spawn]').dataset.failed = '');
        </script>
    @endpush

    <x-store.header />

    <main>
        <x-store.hero :ip="config('store.server_ip')" />
        <livewire:store.index />
        <x-store.places />
        <x-store.weapons />
        <x-store.join :ip="config('store.server_ip')" />
    </main>

    <footer class="px-5 py-10 text-sm text-muted sm:px-10">
        <p>67Play. Servidor não oficial, sem vínculo com a Mojang ou a Microsoft.</p>
    </footer>
</x-layout>
