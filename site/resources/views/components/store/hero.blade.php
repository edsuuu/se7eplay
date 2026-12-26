@props([
    'ip',
])

<section id="topo" class="hero relative" data-spawn data-blocks="{{ asset('images/blocks.png') }}">
    <div class="hero-stage">
        <canvas aria-hidden="true"></canvas>
    </div>

    <div class="hero-copy flex flex-col justify-end px-5 pb-8 sm:px-10 sm:pb-10">
        <h1><x-wordmark class="hero-title -ml-[0.03em] block" /></h1>

        <div class="mt-6 flex flex-col gap-5 text-white lg:flex-row lg:items-end lg:justify-between">
            <p class="max-w-xl bg-black/65 px-4 py-3 text-lg leading-snug font-semibold sm:text-xl">
                FullPvP para o Minecraft de hoje, com o combate de antigamente. Entre do 1.8 até a versão mais nova.
            </p>

            <div class="flex flex-wrap gap-4">
                <a href="#vip" class="pixel-button">Ver os VIPs</a>
                @if ($ip !== '')
                    <x-copy-ip :ip="$ip" />
                @endif
            </div>
        </div>
    </div>
</section>
