<?php

declare(strict_types=1);

use Illuminate\Support\Facades\Route;

Route::view('/', 'store.index')->name('home');

Route::middleware(['auth', 'verified'])->group(function (): void {
    Route::view('dashboard', 'dashboard')->name('dashboard');
});

if (app()->isLocal()) {
    Route::view('design-system', 'design-system')->name('design-system');
}

require __DIR__.'/settings.php';
