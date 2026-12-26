<x-layout title="Design system" layout="store">
    <main class="mx-auto max-w-[88rem] px-5 py-16 sm:px-10">
        <div class="flex items-start justify-between gap-6">
            <x-sign level="1">DESIGN</x-sign>
            <x-theme-toggle />
        </div>

        <h2 class="pixel-text mt-20 text-5xl">Cores</h2>
        <div class="mt-6 grid grid-cols-2 gap-4 sm:grid-cols-4 lg:grid-cols-8">
            <div><div class="h-24 border-4 border-line bg-paper"></div><p class="mt-2">paper</p></div>
            <div><div class="h-24 border-4 border-line bg-surface"></div><p class="mt-2">surface</p></div>
            <div><div class="h-24 border-4 border-line bg-ink"></div><p class="mt-2">ink</p></div>
            <div><div class="h-24 border-4 border-line bg-muted"></div><p class="mt-2">muted</p></div>
            <div><div class="h-24 border-4 border-line bg-wool"></div><p class="mt-2">wool</p></div>
            <div><div class="h-24 border-4 border-line bg-gold"></div><p class="mt-2">gold</p></div>
            <div><div class="h-24 border-4 border-line bg-sun"></div><p class="mt-2">sun</p></div>
            <div><div class="h-24 border-4 border-line bg-emerald-block"></div><p class="mt-2">emerald-block</p></div>
        </div>

        <h2 class="pixel-text mt-20 text-5xl">Letra</h2>
        <p class="pixel-text mt-6 text-8xl">Jersey 10 para título, preço de placa e comando</p>
        <p class="mt-6 max-w-2xl text-xl leading-relaxed">Hanken Grotesk para tudo que é de ler: descrição, lista, formulário e aviso.</p>

        <h2 class="pixel-text mt-20 text-5xl">Placas</h2>
        <div class="mt-6 flex flex-wrap items-end gap-8">
            <x-sign level="3">PORTAL</x-sign>
            <x-sign level="3" small>PEQUENA</x-sign>
            <span class="inline-block bg-black px-4 py-2"><x-wordmark class="text-7xl" /></span>
        </div>
        <pre tabindex="0" class="mt-6 overflow-x-auto bg-black p-4 text-white"><code>&lt;x-sign&gt;PORTAL&lt;/x-sign&gt;   &lt;x-sign small&gt;PEQUENA&lt;/x-sign&gt;   &lt;x-wordmark /&gt;</code></pre>

        <h2 class="pixel-text mt-20 text-5xl">Botões</h2>
        <div class="mt-6 flex flex-wrap items-center gap-6">
            <button type="button" class="pixel-button">Principal</button>
            <button type="button" class="pixel-button pixel-button-stone">Secundário</button>
            <button type="button" class="pixel-button pixel-button-tier" data-tier="diamante">Escolhido</button>
            <button type="button" class="pixel-button" disabled>Desabilitado</button>
            <x-copy-ip ip="localhost" />
        </div>
        <pre tabindex="0" class="mt-6 overflow-x-auto bg-black p-4 text-white"><code>class="pixel-button"   class="pixel-button pixel-button-stone"   class="pixel-button pixel-button-tier" data-tier="ouro"</code></pre>

        <h2 class="pixel-text mt-20 text-5xl">Blocos dos VIPs</h2>
        <p class="mt-4 text-muted">Passe o mouse para virar o bloco.</p>
        <div class="mt-6 grid gap-4 sm:grid-cols-2 lg:grid-cols-4">
            @foreach (['bronze', 'prata', 'ouro', 'diamante'] as $tier)
                <div class="step" data-tier="{{ $tier }}">
                    <div class="step-top"><x-cube :tier="$tier" /></div>
                    <p class="pixel-text p-5 text-4xl text-(--tier-text)">{{ $tier }}</p>
                </div>
            @endforeach
        </div>
        <pre tabindex="0" class="mt-6 overflow-x-auto bg-black p-4 text-white"><code>&lt;div data-tier="ouro"&gt; &lt;x-cube tier="ouro" /&gt; &lt;/div&gt;</code></pre>

        <h2 class="pixel-text mt-20 text-5xl">Portal e chat</h2>
        <div class="mt-6 grid items-center gap-10 md:grid-cols-2">
            <div class="max-w-md"><div class="portal portal-frame"><div class="portal"><img src="/images/pvp.jpg" alt=""></div></div></div>
            <p class="chat" data-tier="ouro"><span class="text-(--tier)">[Ouro] Steve</span>: bora x1</p>
        </div>

        <h2 class="pixel-text mt-20 text-5xl">Formulário</h2>
        <div class="mt-6 max-w-md space-y-6">
            <flux:input label="E-mail" type="email" placeholder="steve@example.com" />
            <flux:button variant="primary">Entrar</flux:button>
        </div>
    </main>
</x-layout>
