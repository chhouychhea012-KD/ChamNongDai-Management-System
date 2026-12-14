# Optional SMS and Telegram inbox alerts

The private inbox is available to every signed-in user. The installation may offer SMS, Telegram, or both through an operator-authorized delivery relay. The relay verifies control of the recipient's phone or Telegram account and implements the contract below. The default configuration has no outbound channel.

Set `APP_NOTICE_RELAY_CHANNELS` to `SMS`, `TELEGRAM`, or `SMS,TELEGRAM`. Set `APP_NOTICE_RELAY_URL` to the relay's HTTPS base URL and load `APP_NOTICE_RELAY_TOKEN` from the installation's secret store. Plain HTTP is available only on a literal loopback address under the demo or test profile. Production requires HTTPS. Use a randomly generated bearer credential of at least 16 characters. The application sends the bearer credential only to the configured endpoint and does not follow redirects.

## Connecting an account

The provider issues a high-entropy, short-lived, one-use connection grant after verifying the destination and obtaining consent. The signed-in recipient opens Notifications, chooses the channel, enters the grant and confirms consent. The relay must bind that grant to a single application account and prevent reuse for another account. Repeated claims by the same account must be idempotent so transport failures do not strand an unused subscription. Never put the grant or a phone number in a URL.

| Request | Fields sent as a UTF-8 URL-encoded POST body | Expected response |
|---|---|---|
| `claim` | `channel`, `grant`, `account` (local numeric user ID) | HTTP 200 and a stable opaque subscriber alias of 8–120 ASCII letters, digits, hyphens or underscores after verification. Reject expired, reused, invalid or unauthorized grants. |
| `deliver` | `channel`, `subscription` (alias), `delivery_id` (UUID), `template=INBOX_NOTICE`, `locale=en` or `km` | HTTP 200 with exactly one status. Return `DELIVERED` after provider delivery confirmation, `PENDING` while waiting, or `FAILED` for a definitive rejection. Repeated requests with the same delivery ID must return its current state and must never send a second message. |

The relay renders a generic inbox alert in the chosen language and links to the installation's approved public inbox URL. The request excludes guest identities, amounts, private notice text and sign-in links. Each channel subscription receives only notices created after the user connects it. Disconnecting a channel cancels its outstanding application deliveries. If a provider has already accepted a message, its own withdrawal and delivery rules apply.

The worker respects quiet periods in the recipient's effective time zone. Unavailable transport, invalid status responses and network timeouts leave the job eligible for retry. A confirmed delivery or definitive refusal is terminal. Users can see recent outcomes in Notifications. At the deployment, obtain real channel authorization, test opt-in and revocation with a consenting recipient, compare the reported delivery with the provider receipt and rehearse an ambiguous response using the same delivery ID.

The service and provider protocol tests run in `ExternalNoticeTest`. Run `python src/test/acceptance/notice_relay_http.py` with `PG_BIN` set to exercise the real consent, delivery status and revocation forms with a private loopback HTTP fixture.
