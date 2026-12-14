# Verified profile phone changes

The profile links to **Manage phone number**. An authenticated account holder enters their current password and the new international number. The number on the account changes after the same signed-in session confirms its six-digit SMS code. Verification revokes all account sessions. Initial registration and older contact numbers remain labeled unverified until the owner completes this process. Only a verified number reserves its canonical E.164 value across accounts.

## Configure the operator's relay

| Environment variable | Value |
|---|---|
| `APP_PHONE_RELAY_URL` | Operator-owned HTTPS endpoint that accepts one JSON POST per request. User information, query strings and fragments are rejected. A literal `127.0.0.1` HTTP endpoint is also available under the demo or test profile. Production requires HTTPS. |
| `APP_PHONE_RELAY_TOKEN` | Secret bearer credential for the relay. Use 16–1024 characters from the ASCII letters, digits and `._~+/=-` alphabet, stored in the deployment secret manager. |
| `APP_PHONE_VERIFY_KEY` | A separately generated 32-byte random secret encoded with standard Base64. All application instances use the same key. Rotating it invalidates outstanding codes. |

Omit all three variables to disable SMS verification. Partial or invalid configuration prevents startup. The relay owns carrier credentials, sender registration, costs, supported destinations and message delivery. Keep codes, destination numbers, bearer credentials and signing keys out of observability data, including reverse proxy and relay request logging.

## Relay contract

Accept `Content-Type: application/json`, `Authorization: Bearer <credential>` and `Idempotency-Key: <request UUID>`. The JSON contains the same UUID in `request_id`, fixed purpose `PROFILE_PHONE_CHANGE`, an E.164 `to` destination, a six-character ASCII `code` (including possible leading zeroes), `locale` of `en` or `km`, and `expires_in_seconds` equal to 600. The operator's relay authenticates the request, deduplicates the UUID and sends the code using the matching language. Respond with HTTP 202 when the relay accepts the request for dispatch. The application discards the response body and follows no redirects. A timeout, error or different status invalidates the challenge. The old number stays on the account.

Codes are valid for ten minutes and permit five unsuccessful guesses. A resend replaces the earlier request. Dispatch attempts are limited per account and normalized destination, with a one-minute cooldown and at most four attempts per hour. The database stores a keyed verification digest bound to the intent, account and destination. Checking a code also requires the issuing session. Terminal challenges clear the destination and verification digest. A periodic cleanup expires stale challenges and removes rate-window metadata after a day. The success audit contains the actor and operation, without the number or code.

## Local verification and deployment acceptance

Set `PG_BIN` and run `python src/test/acceptance/phone_change_http.py`. The fixture starts PostgreSQL, the packaged application and a synthetic relay listening on loopback. It exercises unavailable delivery, wrong credentials, invalid or expired codes, cooldown, resend, cross-account and cross-session use, repeated verification, verified uniqueness and session revocation.

The 13 December 2026 restricted-role run passed all six Java tests and the full loopback HTTP workflow, including the per-account hourly cap and the cross-account destination cooldown. Both the default-disabled and approved profile-retention flows also passed after the migration. Local logs are `target/m03-phone-final.log` and `target/m03-retention-compat.log`.

Delivery on a real handset requires the operator's deployed HTTPS relay and SMS carrier. Validate sender approval, carrier delivery and Khmer message rendering using a consenting test recipient before enabling the relay in production.
