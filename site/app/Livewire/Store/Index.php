<?php

declare(strict_types=1);

namespace App\Livewire\Store;

use App\Models\Order;
use App\Models\Package;
use Illuminate\Contracts\View\View;
use Illuminate\Database\Eloquent\Collection;
use Illuminate\Support\Facades\DB;
use Illuminate\Support\Facades\Log;
use Illuminate\Support\Facades\RateLimiter;
use Livewire\Component;
use Throwable;

final class Index extends Component
{
    /**
     * @var array<int, string>
     */
    public array $cart = [];

    public string $nick = '';

    public string $successMessage = '';

    public function mount(): void
    {
        $this->cart = [];
        $this->successMessage = '';
    }

    public function addToCart(string $packageId): void
    {
        if (! Package::query()->whereKey($packageId)->exists()) {
            return;
        }

        $this->cart[] = $packageId;
        $this->successMessage = '';
    }

    public function removeFromCart(int $index): void
    {
        unset($this->cart[$index]);
        $this->cart = array_values($this->cart);
    }

    /**
     * Pagamento ainda é simulado (STORE_FAKE_PAYMENT): o pedido entra como "paid" e o servidor
     * Minecraft entrega o VIP sozinho lendo a tabela se7e_orders.
     */
    public function checkout(): void
    {
        $this->validate(
            ['nick' => ['required', 'regex:/^[A-Za-z0-9_]{3,16}$/']],
            ['nick.required' => 'Digite seu nick do Minecraft.', 'nick.regex' => 'Nick inválido: use de 3 a 16 letras, números ou _.'],
        );

        $packages = $this->cartPackages();

        if ($packages->isEmpty()) {
            $this->addError('cart', 'Seu carrinho está vazio.');

            return;
        }

        $rateKey = 'store-checkout:'.request()->ip();

        if (RateLimiter::tooManyAttempts($rateKey, 5)) {
            $this->addError('cart', 'Muitos pedidos seguidos. Aguarde um minuto.');

            return;
        }

        RateLimiter::hit($rateKey, 60);

        $status = config('store.fake_payment') ? 'paid' : 'pending';

        try {
            DB::transaction(function () use ($packages, $status): void {
                foreach ($this->cart as $packageId) {
                    $package = $packages->get($packageId);

                    if (is_null($package)) {
                        continue;
                    }

                    Order::query()->create([
                        'nick' => $this->nick,
                        'package' => $packageId,
                        'price' => $package->price,
                        'status' => $status,
                    ]);
                }
            });
        } catch (Throwable $exception) {
            Log::channel('daily')->error('[ERRO] falha ao salvar o pedido da loja', [
                'exception' => $exception,
                'message' => $exception->getMessage(),
                'file' => $exception->getFile(),
                'line' => $exception->getLine(),
                'nick' => $this->nick,
                'cart' => $this->cart,
            ]);

            $this->addError('cart', 'Não foi possível concluir o pedido. Tente de novo.');

            return;
        }

        Log::channel('daily')->info('[INFO] pedido da loja criado', [
            'nick' => $this->nick,
            'cart' => $this->cart,
            'status' => $status,
            'ip' => request()->ip(),
        ]);

        $this->successMessage = $status === 'paid'
            ? 'Pagamento aprovado! O VIP chega em '.$this->nick.' em alguns segundos, mesmo offline.'
            : 'Pedido criado! Aguardando a confirmação do pagamento.';
        $this->cart = [];
    }

    public function render(): View
    {
        $packages = Package::query()->orderBy('sort')->get()->keyBy('id');

        $cartItems = [];
        $total = 0.0;

        foreach ($this->cart as $index => $packageId) {
            $package = $packages->get($packageId);

            if (is_null($package)) {
                continue;
            }

            $total += (float) $package->price;
            $cartItems[] = [
                'index' => $index,
                'name' => $package->name,
                'price' => $this->money((float) $package->price),
            ];
        }

        $cards = [];

        foreach ($packages as $package) {
            $cards[] = [
                'id' => $package->id,
                'name' => $package->name,
                'price' => $this->money((float) $package->price),
                'duration' => $package->days > 0 ? $package->days.' dias' : 'para sempre',
                'perks' => explode("\n", (string) $package->perks),
                'isPermanent' => $package->days === 0,
            ];
        }

        return view('livewire.store.index', [
            'cards' => $cards,
            'cartItems' => $cartItems,
            'total' => $this->money($total),
            'isCartEmpty' => empty($cartItems),
            'hasSuccessMessage' => $this->successMessage !== '',
            'serverIp' => config('store.server_ip'),
        ]);
    }

    /**
     * @return Collection<string, Package>
     */
    private function cartPackages(): Collection
    {
        return Package::query()->whereIn('id', $this->cart)->get()->keyBy('id');
    }

    private function money(float $value): string
    {
        return 'R$ '.number_format($value, 2, ',', '.');
    }
}
