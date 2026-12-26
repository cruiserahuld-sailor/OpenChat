<?php

namespace App\Models;

use Illuminate\Database\Eloquent\Model;
use Illuminate\Support\Str;

class SailorActionRequest extends Model
{
    protected $table = 'sailor_action_requests';

    protected $fillable = [
        'action_type', 'status', 'input', 'result', 'failure_reason',
        'approved_at', 'executed_at',
    ];

    protected $casts = [
        'input' => 'array',
        'result' => 'array',
        'approved_at' => 'datetime',
        'executed_at' => 'datetime',
    ];

    public $incrementing = false;
    protected $keyType = 'string';

    protected static function booted(): void
    {
        static::creating(function (self $action) {
            $action->id ??= (string) Str::uuid();
        });
    }
}
