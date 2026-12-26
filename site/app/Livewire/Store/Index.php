<?php

declare(strict_types=1);

namespace App\Livewire\Store;

use App\Models\Order;
use App\Models\Package;
use Illuminate\Contracts\View\View;
use Illuminate\Support\Facades\Log;
use Illuminate\Support\Facades\RateLimiter;
use Illuminate\Support\Str;
use Livewire\Attributes\Locked;
use Livewire\Component;
use Throwable;

final class Index extends Component
{
    #[Locked]
    public string $packageId = '';

    public string $nick = '';

    #[Locked]
    public string $successMessage = '';

    /**
     * Um VIP por pedido: a cada entrega o plugin troca o cargo e, se o VIP for outro, recomeça
     * o prazo do zero, então VIPs diferentes no mesmo pedido fariam o jogador pagar por um que nunca usa.
     */
    public function selectPackage(string $packageId): void
    {
        if (! Package::query()->whereKey($packageId)->exists()) {
            return;
        }

        $this->packageId = $packageId;
        $this->successMessage = '';
        $this->resetErrorBag('cart');
        $this->dispatch('tier-selected', tier: $this->tier($packageId));
    }

    public function updatedNick(): void
    {
        $this->nick = mb_trim($this->nick);
        $this->validateOnly('nick');
    }

    /**
     * Pagamento ainda é simulado (STORE_FAKE_PAYMENT): o pedido entra como "paid" e o servidor
     * Minecraft entrega o VIP sozinho lendo a tabela se7e_orders.
     */
    public function checkout(): void
    {
        $this->nick = mb_trim($this->nick);
        $this->validate();

        $package = Package::query()->find($this->packageId);

        if (is_null($package)) {
            $this->addError('cart', 'Escolha um VIP antes de pagar.');

            return;
        }

        $rateKey = 'store-checkout:'.request()->ip();

        if (RateLimiter::tooManyAttempts($rateKey, 5)) {
            $this->addError('cart', 'Muitos pedidos seguidos. Aguarde um minuto.');

            return;
        }

        RateLimiter::hit($rateKey, 60);

        $status = config()->boolean('store.fake_payment') ? 'paid' : 'pending';

        try {
            Order::query()->create([
                'nick' => $this->nick,
                'package' => $package->id,
                'price' => $package->price,
                'status' => $status,
            ]);
        } catch (Throwable $exception) {
            Log::channel('daily')->error('[ERRO] falha ao salvar o pedido da loja', [
                'exception' => $exception,
                'message' => $exception->getMessage(),
                'file' => $exception->getFile(),
                'line' => $exception->getLine(),
                'nick' => $this->nick,
                'package' => $package->id,
            ]);

            $this->addError('cart', 'Não foi possível concluir o pedido. Tente de novo.');

            return;
        }

        Log::channel('daily')->info('[INFO] pedido da loja criado', [
            'nick' => $this->nick,
            'package' => $package->id,
            'status' => $status,
            'ip' => request()->ip(),
        ]);

        $this->successMessage = $status === 'paid'
            ? $package->name.' confirmado! Ele chega para '.$this->nick.' em alguns segundos, mesmo offline.'
            : 'Pedido criado! Aguardando a confirmação do pagamento.';
        $this->packageId = '';
    }

    public function render(): View
    {
        $packages = Package::query()->orderBy('sort')->get();

        $cards = [];
        $selectedName = '';
        $selectedTag = '';
        $total = $this->money(0);

        foreach ($packages as $package) {
            $price = $this->money((float) $package->price);
            $isSelected = $package->id === $this->packageId;

            if ($isSelected) {
                $selectedName = $package->name;
                $selectedTag = Str::after($package->name, 'VIP ');
                $total = $price;
            }

            $cards[] = [
                'id' => $package->id,
                'tier' => $this->tier($package->id),
                'name' => $package->name,
                'price' => $price,
                'duration' => $package->days.' dias',
                'perks' => explode("\n", (string) $package->perks),
                'isSelected' => $isSelected,
            ];
        }

        return view('livewire.store.index', [
            'cards' => $cards,
            'selectedName' => $selectedName,
            'selectedTag' => $selectedTag,
            'selectedTier' => $this->tier($this->packageId),
            'total' => $total,
            'hasSelection' => $selectedName !== '',
            'hasSuccessMessage' => $this->successMessage !== '',
            'isFakePayment' => config()->boolean('store.fake_payment'),
        ]);
    }

    /**
     * @return array<string, array<int, string>>
     */
    protected function rules(): array
    {
        return ['nick' => ['required', 'regex:/^[A-Za-z0-9_]{3,16}$/']];
    }

    /**
     * @return array<string, string>
     */
    protected function messages(): array
    {
        return [
            'nick.required' => 'Digite seu nick do Minecraft.',
            'nick.regex' => 'Nick inválido: use de 3 a 16 letras, números ou _, sem espaços.',
        ];
    }

    private function tier(string $packageId): string
    {
        return Str::after($packageId, 'vip-');
    }

    private function money(float $value): string
    {
        return 'R$ '.number_format($value, 2, ',', '.');
    }
}
