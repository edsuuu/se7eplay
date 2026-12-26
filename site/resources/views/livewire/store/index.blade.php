<section id="vip" x-data="{ isCartVisible: false }" class="px-5 pt-20 pb-24 sm:px-10 lg:pt-28">
    <div class="mx-auto max-w-[88rem]">
        <div class="lg:max-w-[46%]">
            <x-sign>VIP</x-sign>
            <p class="mt-8 max-w-lg text-xl leading-relaxed">Todo VIP paga 30% a menos nas lojas do servidor, entra na Loja VIP, com itens encantados até VII, e usa o <code class="font-pixel text-2xl whitespace-nowrap">/venderautomatico</code>.</p>
        </div>

        <div class="steps mt-12 grid items-stretch gap-4 sm:grid-cols-2 min-[72rem]:grid-cols-4">
            @forelse ($cards as $card)
                <article wire:key="package-{{ $card['id'] }}" data-tier="{{ $card['tier'] }}" @class(['step', 'step-chosen' => $card['isSelected']])>
                    <div class="step-top">
                        <x-cube :tier="$card['tier']" />
                    </div>

                    <div class="flex flex-1 flex-col p-6">
                        <h3 class="pixel-text text-5xl text-(--tier-text)">{{ $card['name'] }}</h3>
                        <p class="mt-4 text-3xl font-extrabold">{{ $card['price'] }}</p>
                        <p class="text-muted">{{ $card['duration'] }}</p>

                        <ul class="mt-5 mb-7 flex-1 space-y-2.5 leading-snug">
                            @foreach ($card['perks'] as $perk)
                                <li class="border-t-2 border-line pt-2.5">{{ $perk }}</li>
                            @endforeach
                        </ul>

                        <button type="button" wire:click="selectPackage('{{ $card['id'] }}')" aria-pressed="@json($card['isSelected'])"
                                @class(['pixel-button', 'pixel-button-tier' => $card['isSelected']])>
                            @if ($card['isSelected'])
                                <flux:icon.check variant="mini" />
                                Escolhido
                            @else
                                Escolher
                            @endif
                            <span class="sr-only">{{ $card['name'] }}</span>
                        </button>
                    </div>
                </article>
            @empty
                <p class="text-xl sm:col-span-2">A loja está fora do ar agora. Volte daqui a pouco.</p>
            @endforelse
        </div>

        @if (count($cards) > 0)
            <aside id="carrinho" aria-label="Seu pedido" data-tier="{{ $selectedTier }}"
                   x-intersect:enter.threshold.40="isCartVisible = true" x-intersect:leave.threshold.40="isCartVisible = false"
                   class="counter mt-4 grid scroll-mt-24 gap-8 p-6 text-white sm:p-10 lg:grid-cols-[1.1fr_1fr_1fr] lg:gap-12">
                <div>
                    <h3 class="pixel-text chat-shadow text-4xl">Assim no chat</h3>
                    <p class="chat mt-5">
                        @if ($hasSelection)
                            <span class="text-(--tier)">[{{ $selectedTag }}] <span x-text="$wire.nick || 'SeuNick'">SeuNick</span></span>: bora x1
                        @else
                            <span class="text-zinc-300" x-text="$wire.nick || 'SeuNick'">SeuNick</span>: bora x1
                        @endif
                    </p>
                    <p class="mt-4 text-white/80">O VIP chega em segundos, mesmo com você offline.</p>
                </div>

                <div>
                    <label for="nick" class="pixel-text chat-shadow block text-4xl">Seu nick</label>
                    <input id="nick" type="text" wire:model.live.blur="nick" maxlength="16" placeholder="Steve"
                           autocomplete="off" autocapitalize="none" autocorrect="off" spellcheck="false" aria-describedby="nick-help nick-error"
                           @error('nick') aria-invalid="true" @enderror
                           class="mt-5 min-h-14 w-full border-4 border-[#8d8a86] bg-black px-4 font-pixel text-3xl text-white placeholder:text-white/45 focus:border-gold focus:outline-none">
                    <p id="nick-help" class="mt-3 text-white/80">Igual ao que você usa para entrar no jogo.</p>
                    @error('nick')
                        <p id="nick-error" role="alert" class="mt-2 font-semibold text-[#ff9c94]">{{ $message }}</p>
                    @enderror
                </div>

                <div class="flex flex-col">
                    <h3 class="pixel-text chat-shadow text-4xl">Total</h3>
                    <p class="mt-4 text-4xl font-extrabold">{{ $total }}</p>
                    <p class="mt-1 text-white/80">
                        @if ($hasSelection)
                            {{ $selectedName }}
                        @elseif (! $hasSuccessMessage)
                            Escolha um VIP para continuar.
                        @endif
                    </p>

                    <button type="button" wire:click="checkout" wire:loading.attr="disabled" @disabled(! $hasSelection) class="pixel-button mt-6 w-full">
                        <span wire:loading.remove wire:target="checkout">Pagar</span>
                        <span wire:loading wire:target="checkout">Enviando pedido</span>
                    </button>

                    @error('cart')
                        <p role="alert" class="mt-3 font-semibold text-[#ff9c94]">{{ $message }}</p>
                    @enderror

                    @if ($hasSuccessMessage)
                        <p role="status" class="mt-4 bg-[#0b4a22] p-4 font-semibold">{{ $successMessage }}</p>
                    @endif

                    @if ($isFakePayment)
                        <p class="mt-4 text-sm text-white/80">Pagamento de teste: nenhum valor é cobrado.</p>
                    @endif
                </div>
            </aside>
        @endif
    </div>

    @if ($hasSelection)
        <a href="#carrinho" x-show="! isCartVisible" x-cloak data-tier="{{ $selectedTier }}"
           class="fixed inset-x-0 bottom-0 z-20 flex min-h-18 items-center justify-between gap-3 border-t-4 border-(--tier) bg-zinc-950 px-5 pt-2 pb-[max(0.5rem,env(safe-area-inset-bottom))] text-white sm:px-10">
            <span class="min-w-0">
                <span class="pixel-text block truncate text-3xl text-(--tier)">{{ $selectedName }}</span>
                <span class="font-semibold">{{ $total }}</span>
            </span>
            <span class="pixel-button min-h-11 shrink-0">Finalizar</span>
        </a>
    @endif
</section>
