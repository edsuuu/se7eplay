<?php

declare(strict_types=1);

test('design system page is not found outside the local environment', function (): void {
    $this->get('/design-system')->assertNotFound();
});
