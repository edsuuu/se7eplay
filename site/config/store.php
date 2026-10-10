<?php

declare(strict_types=1);

return [
    'fake_payment' => (bool) env('STORE_FAKE_PAYMENT', false),
    'server_ip' => env('STORE_SERVER_IP', ''),
];
