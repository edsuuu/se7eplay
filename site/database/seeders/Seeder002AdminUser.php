<?php

declare(strict_types=1);

namespace Database\Seeders;

use App\Models\User;
use Illuminate\Database\Seeder;
use Illuminate\Support\Facades\Hash;
use Illuminate\Support\Str;

final class Seeder002AdminUser extends Seeder
{
    /**
     * Em produção a conta só é criada se faltar, com a senha do ambiente ou uma aleatória que ninguém vê.
     */
    public function run(): void
    {
        $password = '123';

        if (app()->isProduction()) {
            if (User::query()->where('email', 'admin@admin.com')->exists()) {
                return;
            }

            $password = config()->string('app.admin_seed_password') ?: Str::random(40);
        }

        $admin = User::query()->updateOrCreate(['email' => 'admin@admin.com'], [
            'name' => 'Administrador',
            'password' => Hash::make($password),
            'email_verified_at' => now(),
        ]);

        $admin->assignRole('Administrador');
    }
}
