<div x-data="{ isCartVisible: false }" @class(['pb-24 lg:pb-0' => $hasSelection])>
    <section class="rounded-2xl bg-gradient-to-b from-emerald-950 via-zinc-900 to-zinc-950 px-4 py-8 text-center text-white sm:px-6">
        <h1 class="font-mono text-4xl font-black tracking-wider drop-shadow-[4px_4px_0_#000] sm:text-6xl sm:tracking-widest">
            <span class="text-[#ffaa00]">67</span><span>Play</span>
        </h1>
        <p class="mt-3 text-zinc-300">FullPvP • Minas PvP • Rankup • Plots • Armas especiais</p>
        @if ($hasServerIp)
            <div class="mt-5 inline-flex max-w-full items-center gap-2 rounded-lg border border-white/10 bg-black/40 px-4 py-2 font-semibold">
                IP: <span class="select-all break-all font-mono text-[#55ff55]">{{ $serverIp }}</span>
            </div>
        @endif
    </section>

    <div class="mt-8 grid gap-6 lg:grid-cols-[1fr_340px]">
        <section>
            <h2 class="mb-2 font-mono text-lg font-bold uppercase tracking-wider text-[#55ff55]">Loja VIP</h2>
            <p class="mb-4 text-sm text-zinc-300">Todo VIP libera a Loja VIP, com itens encantados até VII, e chega no jogo em segundos.</p>

            <div class="grid gap-4 sm:grid-cols-2">
                @forelse ($cards as $card)
                    <article wire:key="package-{{ $card['id'] }}" @class([
                        'flex flex-col gap-3 rounded-xl border-2 bg-zinc-900 p-5 text-white',
                        'border-[#55ff55]' => $card['isSelected'],
                        'border-white/10' => ! $card['isSelected'],
                    ])>
                        <h3 class="text-lg font-bold">{{ $card['name'] }}</h3>
                        <p class="text-3xl font-black">
                            {{ $card['price'] }}
                            <span class="text-sm font-normal text-zinc-400">por {{ $card['duration'] }}</span>
                        </p>
                        <ul class="flex-1 list-disc space-y-1 pl-5 text-sm text-zinc-300">
                            @foreach ($card['perks'] as $perk)
                                <li>{{ $perk }}</li>
                            @endforeach
                        </ul>
                        <button type="button" wire:click="selectPackage('{{ $card['id'] }}')" aria-pressed="@json($card['isSelected'])"
                                @class([
                                    'min-h-11 cursor-pointer rounded-lg px-4 py-2.5 font-bold',
                                    'bg-[#55ff55] text-emerald-950 hover:brightness-110' => ! $card['isSelected'],
                                    'border-2 border-[#55ff55] text-[#55ff55]' => $card['isSelected'],
                                ])>
                            @if ($card['isSelected'])
                                Escolhido ✓
                            @else
                                Escolher
                            @endif
                            <span class="sr-only">{{ $card['name'] }}</span>
                        </button>
                    </article>
                @empty
                    <p class="text-zinc-300 sm:col-span-2">Loja indisponível no momento, volte em instantes.</p>
                @endforelse
            </div>
        </section>

        <aside id="carrinho" x-intersect:enter="isCartVisible = true" x-intersect:leave="isCartVisible = false" class="h-fit w-full scroll-mt-6 rounded-xl border border-white/10 bg-zinc-900 p-5 text-white md:mx-auto md:max-w-md lg:sticky lg:top-6 lg:max-w-none">
            <h2 class="mb-4 font-mono text-lg font-bold uppercase tracking-wider text-[#55ff55]">Seu pedido</h2>

            @if ($hasSelection)
                <p class="flex justify-between gap-2 border-b border-white/10 pb-2">
                    <span>{{ $selectedName }}</span>
                    <span>{{ $total }}</span>
                </p>
            @else
                <p class="text-sm text-zinc-400">Escolha um VIP para continuar.</p>
            @endif

            <p class="my-4 flex justify-between text-lg font-bold">
                <span>Total</span>
                <span>{{ $total }}</span>
            </p>

            <label for="nick" class="mb-1 block text-sm text-zinc-300">Seu nick no Minecraft (exatamente como você entra no jogo)</label>
            <input id="nick" type="text" wire:model.live.blur="nick" maxlength="16" placeholder="Ex: Steve"
                   autocomplete="off" autocapitalize="none" autocorrect="off" spellcheck="false" aria-describedby="nick-error"
                   @error('nick') aria-invalid="true" @enderror
                   class="min-h-11 w-full rounded-lg border border-white/10 bg-black/40 px-3 py-2.5 text-white focus:outline-2 focus:outline-[#55ff55]">
            @error('nick')
                <p id="nick-error" role="alert" class="mt-2 text-sm text-red-400">{{ $message }}</p>
            @enderror

            @if ($hasSuccessMessage)
                <p role="status" class="mt-4 rounded-lg bg-emerald-950 p-3 text-sm font-semibold text-[#55ff55]">{{ $successMessage }}</p>
            @endif

            <button type="button" wire:click="checkout" wire:loading.attr="disabled" @disabled(! $hasSelection)
                    class="mt-4 min-h-11 w-full cursor-pointer rounded-lg bg-[#55ff55] px-4 py-3 font-black text-emerald-950 hover:brightness-110 disabled:cursor-not-allowed disabled:opacity-50">
                <span wire:loading.remove wire:target="checkout">Pagar</span>
                <span wire:loading wire:target="checkout">Processando...</span>
            </button>

            @error('cart')
                <p role="alert" class="mt-3 text-sm text-red-400">{{ $message }}</p>
            @enderror

            @if ($isFakePayment)
                <p class="mt-4 text-xs text-zinc-400">Pagamento de teste: nenhum valor é cobrado.</p>
            @endif
            <p class="mt-2 text-xs text-zinc-400">O VIP é entregue automaticamente no servidor em poucos segundos, mesmo se você estiver offline.</p>
        </aside>
    </div>

    <footer class="mt-10 border-t border-white/10 pt-6 text-center text-sm text-zinc-400">
        <p>© 67Play - Farme a sua AURA @if ($hasServerIp) • IP: <span class="font-mono">{{ $serverIp }}</span> @endif</p>
        <p class="mt-1">Servidor não oficial, sem vínculo com a Mojang ou a Microsoft.</p>
    </footer>

    @if ($hasSelection)
        <a href="#carrinho" x-show="! isCartVisible" class="fixed inset-x-0 bottom-0 z-20 flex min-h-16 items-center justify-between gap-3 border-t border-white/10 bg-zinc-950/95 px-4 pt-2 pb-[max(0.5rem,env(safe-area-inset-bottom))] text-white backdrop-blur lg:hidden">
            <span class="min-w-0">
                <span class="block truncate font-bold">{{ $selectedName }}</span>
                <span class="text-sm text-zinc-300">{{ $total }}</span>
            </span>
            <span class="shrink-0 rounded-lg bg-[#55ff55] px-4 py-3 font-bold text-emerald-950">Finalizar</span>
        </a>
    @endif
</div>
