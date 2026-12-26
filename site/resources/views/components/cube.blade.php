@props([
    'tier' => '',
])

<div aria-hidden="true" {{ $attributes->class([
    'cube',
    'cube-copper' => $tier === 'bronze',
    'cube-iron' => $tier === 'prata',
    'cube-gold' => $tier === 'ouro',
    'cube-diamond' => $tier === 'diamante',
    'cube-emerald' => ! in_array($tier, ['bronze', 'prata', 'ouro', 'diamante'], true),
]) }}>
    <i></i><i></i><i></i><i></i><i></i>
</div>
