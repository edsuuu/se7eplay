<button type="button" x-data x-on:click="$flux.dark = ! $flux.dark" x-bind:aria-pressed="$flux.dark" aria-label="Modo noite"
        {{ $attributes->class('grid size-11 cursor-pointer place-items-center bg-black/60 text-white') }}>
    <flux:icon.sun variant="solid" class="hidden dark:block" />
    <flux:icon.moon variant="solid" class="dark:hidden" />
</button>
