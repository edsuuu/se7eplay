<div class="mx-auto max-w-6xl">
    <section class="rounded-2xl bg-gradient-to-b from-emerald-950 via-zinc-900 to-zinc-950 px-6 py-12 text-center text-white">
        <h1 class="font-mono text-5xl font-black tracking-widest drop-shadow-[4px_4px_0_#000] sm:text-7xl">
            <span class="text-[#55ff55]">Se7e</span><span>Play</span>
        </h1>
        <p class="mt-4 text-zinc-300">FullPvP • Minas PvP • Rankup • Plots • Armas especiais</p>
        <div class="mt-6 inline-flex items-center gap-2 rounded-lg border border-white/10 bg-black/40 px-4 py-2 font-semibold">
            IP: <span class="font-mono text-amber-400">{{ $serverIp }}</span>
        </div>
    </section>

    <div class="mt-8 grid gap-6 lg:grid-cols-[1fr_340px]">
        <section>
            <h2 class="mb-4 font-mono text-lg font-bold uppercase tracking-wider text-amber-500">Loja VIP</h2>

            <div class="grid gap-4 sm:grid-cols-2 xl:grid-cols-3">
                @foreach ($cards as $card)
                    <article wire:key="package-{{ $card['id'] }}" @class([
                        'flex flex-col gap-3 rounded-xl border bg-zinc-900 p-5 text-white',
                        'border-amber-500' => $card['isPermanent'],
                        'border-white/10' => ! $card['isPermanent'],
                    ])>
                        <h3 class="text-lg font-bold text-amber-400">{{ $card['name'] }}</h3>
                        <p class="text-3xl font-black">
                            {{ $card['price'] }}
                            <span class="text-sm font-normal text-zinc-400">{{ $card['duration'] }}</span>
                        </p>
                        <ul class="flex-1 list-disc space-y-1 pl-5 text-sm text-zinc-300">
                            @foreach ($card['perks'] as $perk)
                                <li>{{ $perk }}</li>
                            @endforeach
                        </ul>
                        <button type="button" wire:click="addToCart('{{ $card['id'] }}')"
                                class="cursor-pointer rounded-lg bg-[#55ff55] px-4 py-2.5 font-bold text-emerald-950 hover:brightness-110">
                            Adicionar ao carrinho
                        </button>
                    </article>
                @endforeach
            </div>
        </section>

        <aside class="h-fit rounded-xl border border-white/10 bg-zinc-900 p-5 text-white lg:sticky lg:top-6" aria-live="polite">
            <h2 class="mb-4 font-mono text-lg font-bold uppercase tracking-wider text-amber-500">Carrinho</h2>

            @if ($isCartEmpty)
                <p class="text-sm text-zinc-400">Seu carrinho está vazio.</p>
            @else
                <ul>
                    @foreach ($cartItems as $item)
                        <li wire:key="cart-{{ $item['index'] }}" class="flex items-center justify-between gap-2 border-b border-white/10 py-2 text-sm">
                            <span>{{ $item['name'] }}</span>
                            <span class="flex items-center gap-3">
                                {{ $item['price'] }}
                                <button type="button" wire:click="removeFromCart({{ $item['index'] }})"
                                        class="cursor-pointer text-red-400 hover:text-red-300" aria-label="Remover {{ $item['name'] }}">
                                    remover
                                </button>
                            </span>
                        </li>
                    @endforeach
                </ul>
            @endif

            <div class="my-4 flex justify-between text-lg font-bold">
                <span>Total</span>
                <span>{{ $total }}</span>
            </div>

            <label for="nick" class="mb-1 block text-sm text-zinc-400">Seu nick no Minecraft</label>
            <input id="nick" type="text" wire:model="nick" maxlength="16" placeholder="Ex: Steve" autocomplete="off"
                   class="w-full rounded-lg border border-white/10 bg-black/40 px-3 py-2.5 text-white focus:outline-2 focus:outline-[#55ff55]">
            @error('nick')
                <p class="mt-2 text-sm text-red-400">{{ $message }}</p>
            @enderror

            <button type="button" wire:click="checkout" wire:loading.attr="disabled" @disabled($isCartEmpty)
                    class="mt-4 w-full cursor-pointer rounded-lg bg-amber-500 px-4 py-3 font-black text-amber-950 hover:brightness-110 disabled:cursor-not-allowed disabled:opacity-50">
                <span wire:loading.remove wire:target="checkout">Pagar</span>
                <span wire:loading wire:target="checkout">Processando...</span>
            </button>

            @error('cart')
                <p class="mt-3 text-sm text-red-400">{{ $message }}</p>
            @enderror

            @if ($hasSuccessMessage)
                <p class="mt-3 text-sm font-semibold text-[#55ff55]">{{ $successMessage }}</p>
            @endif

            <p class="mt-4 text-xs text-zinc-500">O VIP é entregue automaticamente no servidor em poucos segundos, mesmo se você estiver offline.</p>
        </aside>
    </div>
</div>
