@props([
    'ip',
])

<button type="button" x-data="{ copied: false }"
        x-on:click="getSelection().selectAllChildren($refs.ip); copied = document.execCommand('copy'); setTimeout(() => copied = false, 2000)"
        {{ $attributes->class('pixel-button pixel-button-stone') }}>
    <flux:icon.clipboard variant="mini" x-show="! copied" />
    <flux:icon.check variant="mini" x-show="copied" x-cloak />
    <span x-ref="ip" class="select-all break-all">{{ $ip }}</span>
    <span class="sr-only" role="status" x-text="copied ? 'IP copiado' : 'Copiar IP'">Copiar IP</span>
</button>
