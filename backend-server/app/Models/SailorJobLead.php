<?php

namespace App\Models;

use Illuminate\Database\Eloquent\Model;
use Illuminate\Support\Str;

class SailorJobLead extends Model
{
    protected $table = 'sailor_job_leads';

    protected $fillable = [
        'company', 'role', 'department', 'cruise_line', 'location',
        'source_url', 'source_url_hash', 'apply_url', 'employment_type',
        'compensation', 'currency', 'status', 'requirements', 'notes',
        'last_verified_at', 'integrity_flags', 'source_payload',
    ];

    protected $hidden = ['source_payload'];

    protected $casts = [
        'requirements' => 'array',
        'integrity_flags' => 'array',
        'last_verified_at' => 'datetime',
    ];

    public $incrementing = false;
    protected $keyType = 'string';

    protected static function booted(): void
    {
        static::creating(function (self $lead) {
            $lead->id ??= (string) Str::uuid();
        });
    }
}
