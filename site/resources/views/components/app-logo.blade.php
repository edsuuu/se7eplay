@props([
    'sidebar' => false,
])

@if($sidebar)
    <flux:sidebar.brand :name="config('app.name')" {{ $attributes }}>
        <x-slot name="logo" class="size-8">
            <img src="/favicon.png" alt="" class="size-8">
        </x-slot>
    </flux:sidebar.brand>
@else
    <flux:brand :name="config('app.name')" {{ $attributes }}>
        <x-slot name="logo" class="size-8">
            <img src="/favicon.png" alt="" class="size-8">
        </x-slot>
    </flux:brand>
@endif
