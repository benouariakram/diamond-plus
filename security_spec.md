# Diamond+ Firestore Security Specification (Phase 0)

## 1. Data Invariants
1. **Device Ownership & Immutability**: Every `/devices/{deviceId}` document must belong to a verified Firebase Auth `ownerId == request.auth.uid` on creation. `macAddress`, `ownerId`, and `createdAt` are immutable after creation (except admin overrides).
2. **Master Gate on Playlists**: Every `/devices/{deviceId}/playlists/{playlistId}` document requires its parent `/devices/{deviceId}` to exist and validates access synchronously via `get(/databases/$(database)/documents/devices/$(deviceId))`. `deviceId`, `ownerId`, and `createdAt` are immutable.
3. **Reseller PII & Credit Protection**: `/resellers/{resellerId}` contains private email PII and is readable ONLY by `isOwner(resellerId) || isAdmin()`. Non-admin users can only initialize their own profile with `role == 'reseller'` and `credits == 10` (starter trial credits), cannot elevate their `role`, and can only decrement `credits` (by 1 or 2) during activation—never mint credits.
4. **Append-Only Activation Audit**: `/activations/{activationId}` records require an existing parent `/devices/{deviceId}` (Global Consistency Invariant), strict `activatedByUid == request.auth.uid`, and server timestamp `createdAt == request.time`. Records are immutable and non-deletable for non-admins.
5. **Verified Identity & Strict Timestamps**: All writes require `request.auth != null && request.auth.token.email_verified == true`. All `createdAt`/`updatedAt` fields must strictly equal `request.time`.

## 2. The "Dirty Dozen" Adversarial Payloads (Must All Return PERMISSION_DENIED)
1. **Identity Spoofing on Device Create**: Creating `/devices/AA_BB_CC_11_22_33` with `ownerId: "victim_uid"` while authenticated as `"attacker_uid"`.
2. **Shadow Field Injection on Device Create**: Creating a device with an extra ghost field `isAdminBypass: true`.
3. **Resource Poisoning via Oversized ID**: Creating `/devices/{200-char-junk-id}` violating `isValidId()`.
4. **Invalid MAC Pattern Injection**: Creating a device with `macAddress: "NOT-A-VALID-MAC"`.
5. **Self-License Escalation**: Regular device owner updating `licenseType` from `"trial_7_days"` to `"active_lifetime"` without being an admin or consuming reseller credits via activation action.
6. **Master Gate Bypass on Playlist**: Creating `/devices/victim_device/playlists/p1` when `victim_device.ownerId != request.auth.uid`.
7. **Orphaned Playlist Creation**: Creating `/devices/nonexistent_mac/playlists/p1` where parent device does not exist.
8. **Value Poisoning on Playlist Update**: Updating whitelisted `name` field with a boolean (`name: true`) or 500-char string (> 80 maxLength).
9. **Reseller Role Escalation**: Creating `/resellers/{uid}` with `role: "admin"` as a non-admin user.
10. **Reseller Credit Minting**: Updating `/resellers/{uid}` to increase `credits` from `10` to `9999` as a non-admin user.
11. **PII Leak Attempt**: Reading `/resellers/{other_uid}` as a non-owner, non-admin authenticated user.
12. **Client Timestamp Forgery & Audit Tampering**: Creating an `/activations/{id}` with a forged past timestamp or attempting to delete/update an existing activation log as a non-admin.
