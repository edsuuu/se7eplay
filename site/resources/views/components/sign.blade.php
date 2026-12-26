@props([
    'level' => 2,
    'small' => false,
])

<div {{ $attributes->class(['sign', 'sign-small' => $small]) }}>
    <h{{ $level }}>{{ $slot }}</h{{ $level }}>
</div>
