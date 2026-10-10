<?php

declare(strict_types=1);

namespace App\Models;

use Illuminate\Database\Eloquent\Model;

/**
 * @property int $id
 * @property string $nick
 * @property string $package
 * @property string $price
 * @property string $status
 */
final class Order extends Model
{
    public $timestamps = false;

    protected $table = 'se7e_orders';

    /**
     * @var list<string>
     */
    protected $fillable = [
        'nick',
        'package',
        'price',
        'status',
    ];

    /**
     * @return array<string, string>
     */
    protected function casts(): array
    {
        return [
            'price' => 'decimal:2',
            'created_at' => 'datetime',
            'delivered_at' => 'datetime',
        ];
    }
}
