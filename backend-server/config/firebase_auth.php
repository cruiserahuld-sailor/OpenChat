<?php

return [
    // Firebase ID tokens are accepted only for this project and this single allowlisted owner UID.
    // Leave owner_uid empty until the owner has completed Firebase Authentication setup.
    'project_id' => env('FIREBASE_PROJECT_ID', ''),
    'owner_uid' => env('SAILOR_ONE_OWNER_FIREBASE_UID', ''),
];
