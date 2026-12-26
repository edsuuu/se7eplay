@props([
    'ip',
])

<section id="entrar" class="px-5 py-24 sm:px-10 lg:py-32">
    <div class="mx-auto max-w-[88rem]">
        <x-sign>ENTRAR</x-sign>

        <ol class="mt-14 grid gap-10 lg:grid-cols-3">
            <li class="border-t-8 border-ink pt-5">
                <h3 class="pixel-text text-5xl">1. Abra o jogo</h3>
                <p class="mt-4 text-lg leading-relaxed text-muted">Qualquer versão do 1.8 até a mais nova, original ou pirata. Não precisa de mod.</p>
            </li>
            <li class="border-t-8 border-ink pt-5">
                <h3 class="pixel-text text-5xl">2. Adicione o IP</h3>
                <p class="mt-4 text-lg leading-relaxed text-muted">Em Multijogador, escolha Adicionar servidor e cole o endereço.</p>
                @if ($ip !== '')
                    <x-copy-ip :ip="$ip" class="mt-6" />
                @endif
            </li>
            <li class="border-t-8 border-ink pt-5">
                <h3 class="pixel-text text-5xl">3. Crie sua senha</h3>
                <p class="mt-4 text-lg leading-relaxed text-muted">Na primeira vez, digite no chat do jogo (conta original entra direto):</p>
                <p class="chat mt-6"><code>/register senha senha</code></p>
            </li>
        </ol>
    </div>
</section>
