<?php

namespace App\Models;

use Illuminate\Database\Eloquent\Model;
use Illuminate\Support\Str;

class SailorJobSource extends Model
{
    protected $table = 'sailor_job_sources';

    protected $fillable = [
        'source_set', 'employer', 'source_type', 'source_url',
        'source_url_hash', 'active', 'max_pages', 'last_checked_at',
        'last_http_status', 'last_error',
    ];

    protected $casts = [
        'active' => 'boolean',
        'last_checked_at' => 'datetime',
    ];

    public $incrementing = false;
    protected $keyType = 'string';

    protected static function booted(): void
    {
        static::creating(function (self $source) {
            $source->id ??= (string) Str::uuid();
        });
    }
}
