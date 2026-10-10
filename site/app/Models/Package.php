<?php

declare(strict_types=1);

namespace App\Models;

use Illuminate\Database\Eloquent\Model;

/**
 * @property string $id
 * @property string $name
 * @property string $price
 * @property int $days
 * @property string $perks
 * @property int $sort
 */
final class Package extends Model
{
    public $incrementing = false;

    public $timestamps = false;

    protected $table = 'se7e_packages';

    protected $keyType = 'string';

    /**
     * @return array<string, string>
     */
    protected function casts(): array
    {
        return [
            'price' => 'decimal:2',
            'days' => 'integer',
            'sort' => 'integer',
        ];
    }
}
