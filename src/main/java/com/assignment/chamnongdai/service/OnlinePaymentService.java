package com.assignment.chamnongdai.service;

import com.assignment.chamnongdai.repository.Store;
import com.assignment.chamnongdai.security.Access;
import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.SecureRandom;
import java.util.Base64;
import java.util.HexFormat;
import java.util.List;
import java.util.Map;
import java.util.function.Function;
import java.util.stream.Collectors;
import javax.crypto.Cipher;
import javax.crypto.spec.GCMParameterSpec;
import javax.crypto.spec.SecretKeySpec;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Online bank payments. A payment becomes PAID only inside {@link #settle}, which accepts nothing but an
 * {@link PaymentProvider.Outcome} that a provider adapter authenticated with the bank. A guest's browser,
 * return URL or form can never mark a payment paid.
 */
@Service
public class OnlinePaymentService {
    private static final SecureRandom RANDOM = new SecureRandom();
    private static final String ALPHABET = "ABCDEFGHJKLMNPQRSTUVWXYZ23456789";

    private final Store db;
    private final WeddingService weddings;
    private final Access access;
    private final Map<String, PaymentProvider> providers;
    private final SecretKeySpec key;

    public OnlinePaymentService(Store db, WeddingService weddings, Access access, List<PaymentProvider> providers,
                                @Value("${PAYMENT_SECRET_KEY:}") String secret) {
        this.db = db;
        this.weddings = weddings;
        this.access = access;
        this.providers = providers.stream().collect(Collectors.toMap(PaymentProvider::code, Function.identity()));
        if (secret.isBlank()) key = null;
        else {
            byte[] bytes;
            try { bytes = Base64.getDecoder().decode(secret); }
            catch (IllegalArgumentException e) { throw new IllegalStateException("PAYMENT_SECRET_KEY must be base64"); }
            if (bytes.length != 32) throw new IllegalStateException("PAYMENT_SECRET_KEY must be 32 bytes");
            key = new SecretKeySpec(bytes, "AES");
        }
    }

    /** True once the owner has saved credentials, switched the provider on, and the bank adapter exists. */
    public boolean available(long event, String provider) {
        var p = providers.get(provider);
        return p != null && p.implemented() && key != null && db.exists(
                "SELECT 1 FROM payment_provider_config WHERE event_id=? AND provider=? AND enabled", event, provider);
    }

    public List<String> offered(long event) {
        return providers.keySet().stream().sorted().filter(p -> available(event, p)).toList();
    }

    // ---- owner configuration (OWNER only; secrets never leave the server) ----

    /** Owner view: never includes the secret, only whether one is stored. */
    public List<Map<String, Object>> configs(long event, long actor) {
        access.require(event, actor, "OWNER");
        return providers.values().stream().sorted(java.util.Comparator.comparing(PaymentProvider::code)).map(p -> {
            var rows = db.rows("SELECT merchant_id, enabled, secret_cipher IS NOT NULL AS has_secret, updated_at "
                    + "FROM payment_provider_config WHERE event_id=? AND provider=?", event, p.code());
            var row = new java.util.LinkedHashMap<String, Object>();
            row.put("provider", p.code());
            row.put("implemented", p.implemented());
            row.put("merchantId", rows.isEmpty() ? "" : rows.getFirst().get("merchant_id"));
            row.put("hasSecret", !rows.isEmpty() && Boolean.TRUE.equals(rows.getFirst().get("has_secret")));
            row.put("enabled", !rows.isEmpty() && Boolean.TRUE.equals(rows.getFirst().get("enabled")));
            return (Map<String, Object>) row;
        }).toList();
    }

    public boolean canStoreSecrets() { return key != null; }

    @Transactional
    public void saveConfig(long event, long actor, String provider, String merchantId, String secret, boolean enable) {
        weddings.lock(event, actor, "OWNER");
        var p = providers.get(provider);
        if (p == null) throw new IllegalArgumentException("Unknown payment provider");
        if (key == null) throw new IllegalArgumentException("Payment credentials cannot be stored until the server has a payment key");
        merchantId = merchantId == null ? "" : merchantId.strip();
        if (merchantId.length() > 80) throw new IllegalArgumentException("Merchant ID is too long");
        secret = secret == null ? "" : secret.strip();
        if (secret.length() > 500) throw new IllegalArgumentException("Secret is too long");
        var old = db.rows("SELECT secret_nonce, secret_cipher FROM payment_provider_config WHERE event_id=? AND provider=?", event, provider);
        byte[] nonce = old.isEmpty() ? null : (byte[]) old.getFirst().get("secret_nonce");
        byte[] sealed = old.isEmpty() ? null : (byte[]) old.getFirst().get("secret_cipher");
        if (!secret.isEmpty()) {
            nonce = new byte[12];
            RANDOM.nextBytes(nonce);
            sealed = seal(Cipher.ENCRYPT_MODE, secret.getBytes(StandardCharsets.UTF_8), nonce, event, provider);
        }
        if (enable && (merchantId.isEmpty() || sealed == null)) throw new IllegalArgumentException("Enter the merchant ID and secret before turning this on");
        if (enable && !p.implemented()) throw new IllegalArgumentException("This payment method is not available yet.");
        db.update("""
            INSERT INTO payment_provider_config(event_id,provider,merchant_id,secret_nonce,secret_cipher,enabled,updated_by,updated_at)
            VALUES(?,?,?,?,?,?,?,now())
            ON CONFLICT (event_id,provider) DO UPDATE SET merchant_id=EXCLUDED.merchant_id, secret_nonce=EXCLUDED.secret_nonce,
              secret_cipher=EXCLUDED.secret_cipher, enabled=EXCLUDED.enabled, updated_by=EXCLUDED.updated_by, updated_at=now()
            """, event, provider, merchantId.isEmpty() ? null : merchantId, nonce, sealed, enable, actor);
        weddings.auditTarget(event, actor, "PAYMENT_PROVIDER_CONFIGURED", provider + (enable ? " enabled" : " saved"), "EVENT", event);
    }

    private PaymentProvider.Credentials credentials(long event, String provider) {
        var rows = db.rows("SELECT merchant_id, secret_nonce, secret_cipher FROM payment_provider_config WHERE event_id=? AND provider=? AND enabled", event, provider);
        if (rows.isEmpty() || key == null) throw new IllegalArgumentException("This payment method is not available yet.");
        var r = rows.getFirst();
        var secret = new String(seal(Cipher.DECRYPT_MODE, (byte[]) r.get("secret_cipher"), (byte[]) r.get("secret_nonce"), event, provider), StandardCharsets.UTF_8);
        return new PaymentProvider.Credentials((String) r.get("merchant_id"), secret);
    }

    // ---- guest checkout ----

    /**
     * Starts a payment for an existing PENDING declaration. The amount and currency come from the stored
     * declaration, never from the request, so a guest cannot change them after creation.
     */
    @Transactional
    public Map<String, Object> start(long event, java.util.UUID declaration, String provider, String returnBase, String callbackUrl) {
        var p = providers.get(provider);
        if (p == null || !available(event, provider)) throw new IllegalArgumentException("This payment method is not available yet.");
        var d = db.one("SELECT amount, currency, status FROM gift_declaration WHERE event_id=? AND id=? FOR UPDATE", event, declaration);
        if (!"PENDING".equals(d.get("status"))) throw new IllegalArgumentException("This gift is already handled");
        if (db.exists("SELECT 1 FROM online_payment WHERE event_id=? AND declaration_id=? AND status IN ('PENDING','PROCESSING','PAID')", event, declaration))
            throw new IllegalArgumentException("A payment for this gift is already in progress");
        var amount = (BigDecimal) d.get("amount");
        var currency = (String) d.get("currency");
        var ref = newReference();
        long id = db.insert("INSERT INTO online_payment(reference,event_id,declaration_id,provider,currency,amount,expires_at) VALUES(?,?,?,?,?,?,now()+interval '30 minutes')",
                ref, event, declaration, provider, currency, amount);
        var order = new PaymentProvider.Order(ref, currency, amount, returnBase + "/" + ref, callbackUrl, "Chamnongdai " + ref);
        var checkout = p.create(order, credentials(event, provider));
        db.update("UPDATE online_payment SET redirect_url=?, provider_txn_id=?, status='PROCESSING', updated_at=now() WHERE id=?", checkout.redirectUrl(), checkout.providerTxnId(), id);
        record(id, "CREATE", "create:" + ref, "PROCESSING");
        return Map.of("reference", ref, "redirectUrl", checkout.redirectUrl());
    }

    /**
     * Handles a bank callback. The adapter authenticates it; only then is the result settled. Unauthenticated
     * or mismatched callbacks change nothing and are reported as errors.
     */
    @Transactional
    public String callback(String provider, java.util.Map<String, String> headers, String body) {
        var p = providers.get(provider);
        if (p == null || !p.implemented()) throw new IllegalArgumentException("Unknown payment callback");
        var ref = p.referenceOf(body);
        var pay = db.one("SELECT id, event_id FROM online_payment WHERE reference=? AND provider=?", ref, provider);
        var outcome = p.authenticateCallback(headers, body, credentials(((Number) pay.get("event_id")).longValue(), provider));
        return settle(((Number) pay.get("id")).longValue(), "CALLBACK", body, outcome);
    }

    /** Re-checks a payment with the bank itself (used when the guest returns, and for stuck payments). */
    @Transactional
    public String refresh(String reference) {
        var pay = db.one("SELECT * FROM online_payment WHERE reference=? FOR UPDATE", reference);
        if (!"PROCESSING".equals(pay.get("status"))) return (String) pay.get("status");
        long event = ((Number) pay.get("event_id")).longValue();
        var provider = (String) pay.get("provider");
        var p = providers.get(provider);
        var order = new PaymentProvider.Order(reference, (String) pay.get("currency"), (BigDecimal) pay.get("amount"), "", "", "");
        var outcome = p.queryStatus(order, (String) pay.get("provider_txn_id"), credentials(event, provider));
        return settle(((Number) pay.get("id")).longValue(), "STATUS_CHECK", reference + outcome.state() + outcome.providerTxnId(), outcome);
    }

    /** The only place a payment can become PAID. Idempotent and amount-checked. */
    String settle(long id, String source, String rawPayload, PaymentProvider.Outcome outcome) {
        var pay = db.one("SELECT * FROM online_payment WHERE id=? FOR UPDATE", id);
        var status = (String) pay.get("status");
        String hash = sha256(rawPayload);
        boolean fresh = db.update("INSERT INTO online_payment_event(online_payment_id,source,payload_hash,outcome) VALUES(?,?,?,?) ON CONFLICT DO NOTHING",
                id, source, hash, outcome.state()) == 1;
        if (!fresh) return status;                                   // duplicate callback: no second effect
        if (!pay.get("reference").equals(outcome.reference()))
            throw new IllegalArgumentException("Payment reference mismatch");
        if (List.of("PAID", "FAILED", "CANCELLED", "EXPIRED").contains(status)) return status;
        switch (outcome.state()) {
            case "PAID" -> {
                if (outcome.providerTxnId() == null || outcome.providerTxnId().isBlank()
                        || outcome.amount() == null || outcome.amount().compareTo((BigDecimal) pay.get("amount")) != 0
                        || !pay.get("currency").equals(outcome.currency())) {
                    db.update("UPDATE online_payment SET status='FAILED', failure_reason='Amount or currency did not match', updated_at=now() WHERE id=?", id);
                    return "FAILED";
                }
                db.update("UPDATE online_payment SET status='PAID', provider_txn_id=?, verified_at=now(), updated_at=now() WHERE id=?",
                        outcome.providerTxnId(), id);
                return "PAID";
            }
            case "FAILED", "CANCELLED", "EXPIRED" -> {
                db.update("UPDATE online_payment SET status=?, updated_at=now() WHERE id=?", outcome.state(), id);
                return outcome.state();
            }
            default -> { return status; }
        }
    }

    /** Guest-safe view for the return page: only server-verified status, and only for this wedding's own payment. */
    public Map<String, Object> guestView(long event, String reference) {
        if (reference == null || !reference.matches("CND[A-Z0-9]{13}")) throw new IllegalArgumentException("This payment could not be found");
        var rows = db.rows("SELECT status, amount, currency, provider, redirect_url FROM online_payment WHERE reference=? AND event_id=?", reference, event);
        if (rows.isEmpty()) throw new IllegalArgumentException("This payment could not be found");
        var r = new java.util.HashMap<String, Object>(rows.getFirst());
        var url = (String) r.get("redirect_url");
        r.put("redirect_url", url != null && url.startsWith("https://") && "PROCESSING".equals(r.get("status")) ? url : null);
        return r;
    }

    /** Owner dashboard: online payments by provider and status. */
    public List<Map<String, Object>> summary(long event, long actor) {
        access.require(event, actor, "OWNER", "MANAGER", "FINANCE");
        return db.rows("SELECT provider, status, currency, count(*) AS payments, sum(amount) AS total FROM online_payment WHERE event_id=? GROUP BY provider, status, currency ORDER BY provider, status, currency", event);
    }

    public List<Map<String, Object>> recent(long event, long actor) {
        access.require(event, actor, "OWNER", "MANAGER", "FINANCE");
        return db.rows("""
            SELECT p.reference, p.provider, p.status, p.currency, p.amount, p.provider_txn_id, p.created_at, p.verified_at, d.guest_name
            FROM online_payment p JOIN gift_declaration d ON d.event_id=p.event_id AND d.id=p.declaration_id
            WHERE p.event_id=? ORDER BY p.created_at DESC LIMIT 100""", event);
    }

    private void record(long id, String source, String raw, String outcome) {
        db.update("INSERT INTO online_payment_event(online_payment_id,source,payload_hash,outcome) VALUES(?,?,?,?) ON CONFLICT DO NOTHING", id, source, sha256(raw), outcome);
    }

    private static String newReference() {
        var sb = new StringBuilder("CND");
        for (int i = 0; i < 13; i++) sb.append(ALPHABET.charAt(RANDOM.nextInt(ALPHABET.length())));
        return sb.toString();
    }

    private static String sha256(String s) {
        try { return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(s.getBytes(StandardCharsets.UTF_8))); }
        catch (java.security.GeneralSecurityException e) { throw new IllegalStateException(e); }
    }

    private byte[] seal(int mode, byte[] content, byte[] nonce, long event, String provider) {
        try {
            var cipher = Cipher.getInstance("AES/GCM/NoPadding");
            cipher.init(mode, key, new GCMParameterSpec(128, nonce));
            cipher.updateAAD(("online-payment/" + event + "/" + provider).getBytes(StandardCharsets.US_ASCII));
            return cipher.doFinal(content);
        } catch (java.security.GeneralSecurityException e) {
            throw new IllegalStateException("Payment credentials could not be processed");
        }
    }
}
