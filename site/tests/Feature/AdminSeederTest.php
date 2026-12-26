<?php

declare(strict_types=1);

use App\Models\User;
use Illuminate\Support\Facades\Hash;

test('production seeder uses the configured password or a random one', function (string $configured): void {
    app()->instance('env', 'production');
    config(['app.admin_seed_password' => $configured]);

    $this->artisan('db:seed', ['--force' => true])->assertSuccessful();

    $admin = User::query()->sole();

    expect(Hash::check('123', $admin->password))->toBeFalse()
        ->and(Hash::check($configured, $admin->password))->toBe($configured !== '')
        ->and($admin->hasRole('Administrador'))->toBeTrue();
})->with(['', 'senha-do-ambiente']);

test('production seeder leaves an existing account untouched', function (): void {
    $user = User::factory()->unverified()->create(['email' => 'admin@admin.com', 'name' => 'Steve']);

    app()->instance('env', 'production');
    config(['app.admin_seed_password' => 'senha-do-ambiente']);

    $this->artisan('db:seed', ['--force' => true])->assertSuccessful();

    $current = $user->fresh();

    expect($current->name)->toBe('Steve')
        ->and($current->password)->toBe($user->password)
        ->and($current->hasVerifiedEmail())->toBeFalse()
        ->and($current->hasRole('Administrador'))->toBeFalse();
});

test('seeder keeps the documented account outside production', function (): void {
    $this->seed();

    expect(Hash::check('123', User::query()->sole()->password))->toBeTrue();
});
