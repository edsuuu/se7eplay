<?php

declare(strict_types=1);

use App\Livewire\Store\Index;
use App\Models\Order;
use Illuminate\Database\Schema\Blueprint;
use Illuminate\Support\Facades\DB;
use Illuminate\Support\Facades\Schema;
use Livewire\Livewire;

// as tabelas da loja são criadas pelo plugin do servidor (Database.java), então o teste monta uma cópia delas
beforeEach(function (): void {
    Schema::create('se7e_packages', function (Blueprint $table): void {
        $table->string('id', 32)->primary();
        $table->string('name', 64);
        $table->decimal('price', 10, 2);
        $table->integer('days');
        $table->text('perks');
        $table->integer('sort')->default(0);
    });

    Schema::create('se7e_orders', function (Blueprint $table): void {
        $table->id();
        $table->dateTime('created_at')->useCurrent();
        $table->string('nick', 16);
        $table->string('package', 32);
        $table->decimal('price', 10, 2);
        $table->string('status')->default('pending');
        $table->dateTime('delivered_at')->nullable();
    });

    DB::table('se7e_packages')->insert(['id' => 'vip-bronze', 'name' => 'VIP Bronze', 'price' => 10, 'days' => 30, 'perks' => "Tag [Bronze]\n/fly na plot", 'sort' => 0]);

    config(['store.fake_payment' => true]);
});

test('shows the vip store', function (): void {
    $this->get(route('home'))
        ->assertOk()
        ->assertSee('VIP Bronze');
});

test('checkout creates one paid order for the chosen vip', function (): void {
    Livewire::test(Index::class)
        ->call('selectPackage', 'vip-bronze')
        ->assertDispatched('tier-selected', tier: 'bronze')
        ->set('nick', ' Steve ')
        ->call('checkout')
        ->assertHasNoErrors();

    $order = Order::query()->sole();

    expect($order->nick)->toBe('Steve')
        ->and($order->package)->toBe('vip-bronze')
        ->and($order->status)->toBe('paid');
});

test('checkout rejects an invalid nick or a missing vip', function (): void {
    Livewire::test(Index::class)
        ->call('selectPackage', 'vip-bronze')
        ->set('nick', 'a b')
        ->call('checkout')
        ->assertHasErrors('nick');

    Livewire::test(Index::class)
        ->call('selectPackage', 'vip-inexistente')
        ->set('nick', 'Steve')
        ->call('checkout')
        ->assertHasErrors('cart');

    expect(Order::query()->count())->toBe(0);
});

test('simulated payment is never on in production', function (string $environment, bool $isFakePayment): void {
    $server = $_SERVER;

    try {
        $_SERVER['APP_ENV'] = $environment;
        $_SERVER['STORE_FAKE_PAYMENT'] = 'true';
        config(['store' => require config_path('store.php')]);
    } finally {
        $_SERVER = $server;
    }

    $store = Livewire::test(Index::class);
    $isFakePayment ? $store->assertSee('Pagamento de teste') : $store->assertDontSee('Pagamento de teste');

    $store->call('selectPackage', 'vip-bronze')
        ->set('nick', 'Steve')
        ->call('checkout')
        ->assertHasNoErrors();

    $isFakePayment ? $store->assertSee('confirmado!') : $store->assertDontSee('confirmado!');

    expect(Order::query()->sole()->status)->toBe($isFakePayment ? 'paid' : 'pending');
})->with([
    'production' => ['production', false],
    'local' => ['local', true],
]);
