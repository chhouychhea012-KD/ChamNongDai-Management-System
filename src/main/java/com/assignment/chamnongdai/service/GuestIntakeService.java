package com.assignment.chamnongdai.service;

import com.assignment.chamnongdai.repository.Store;
import com.assignment.chamnongdai.security.Access;
import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.security.SecureRandom;
import java.text.Normalizer;
import java.util.Base64;
import java.util.HexFormat;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import javax.crypto.Cipher;
import javax.crypto.spec.GCMParameterSpec;
import javax.crypto.spec.SecretKeySpec;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** Guest QR recording: event link management, public declarations and the owner review queue. */
@Service
@Transactional
public class GuestIntakeService {
    private static final SecureRandom RANDOM = new SecureRandom();
    private static final String UNAVAILABLE = "This recording link is not available.";
    private final Store db;
    private final WeddingService weddings;
    private final RequestLimits limits;
    private final Access access;
    private final SecretKeySpec key;

    public GuestIntakeService(Store db, WeddingService weddings, RequestLimits limits, Access access,
                              @Value("${QR_LINK_KEY:}") String secret) {
        if (secret.isBlank()) key = null;
        else {
            byte[] bytes;
            try {
                bytes = Base64.getDecoder().decode(secret);
            } catch (IllegalArgumentException invalid) {
                throw new IllegalArgumentException("Configure a base64 QR link encryption key.");
            }
            if (bytes.length != 32) throw new IllegalArgumentException("Configure a 32-byte QR link encryption key.");
            key = new SecretKeySpec(bytes, "AES");
        }
        this.access = access;
        this.db = db;
        this.weddings = weddings;
        this.limits = limits;
    }

    public record Form(String requestKey, String name, String kind, String currency, String amount,
                       String phone, String message) {}

    // ---- Owner: link management -------------------------------------------------------------

    /** Issues a new link and revokes the previous one. The raw token is returned once and never stored. */
    public String issue(long event, long actor) {
        weddings.state(weddings.lock(event, actor, "OWNER"), "DRAFT", "PREPARING", "READY", "ACTIVE");
        db.update("UPDATE gift_intake_link SET revoked_at=now(),revoked_by=? WHERE event_id=? AND revoked_at IS NULL",
                actor, event);
        byte[] bytes = new byte[32];
        RANDOM.nextBytes(bytes);
        String token = Base64.getUrlEncoder().withoutPadding().encodeToString(bytes);
        byte[] nonce = null, sealed = null;
        if (key != null) {
            nonce = new byte[12];
            RANDOM.nextBytes(nonce);
            sealed = seal(Cipher.ENCRYPT_MODE, token.getBytes(StandardCharsets.US_ASCII), nonce, event);
        }
        long id = db.insert("INSERT INTO gift_intake_link(event_id,token_digest,created_by,token_nonce,token_cipher) VALUES(?,?,?,?,?)",
                event, digest(token), actor, nonce, sealed);
        weddings.auditTarget(event, actor, "GIFT_QR_ISSUED", "Guest recording link issued", "GIFT_INTAKE_LINK", id);
        return token;
    }

    public void revoke(long event, long actor) {
        weddings.lock(event, actor, "OWNER");
        var active = db.rows("SELECT id FROM gift_intake_link WHERE event_id=? AND revoked_at IS NULL", event);
        if (active.isEmpty()) throw new IllegalArgumentException("There is no active recording link.");
        db.update("UPDATE gift_intake_link SET revoked_at=now(),revoked_by=? WHERE event_id=? AND revoked_at IS NULL",
                actor, event);
        weddings.auditTarget(event, actor, "GIFT_QR_REVOKED", "Guest recording link revoked", "GIFT_INTAKE_LINK",
                active.getFirst().get("id"));
    }

    /** Active link metadata for the owner screen (never the token). Null when none is active. */
    @Transactional(readOnly = true)
    public Map<String, Object> active(long event, long actor) {
        access.require(event, actor, "OWNER");
        var rows = db.rows("SELECT id,created_at FROM gift_intake_link WHERE event_id=? AND revoked_at IS NULL", event);
        return rows.isEmpty() ? null : rows.getFirst();
    }

    /** The active link's token, for the owner only. Null when none is active or it cannot be recovered. */
    @Transactional(readOnly = true)
    public String activeToken(long event, long actor) {
        access.require(event, actor, "OWNER");
        if (key == null) return null;
        var rows = db.rows("SELECT token_nonce,token_cipher FROM gift_intake_link WHERE event_id=? AND revoked_at IS NULL AND token_cipher IS NOT NULL", event);
        if (rows.isEmpty()) return null;
        try {
            return new String(seal(Cipher.DECRYPT_MODE, (byte[]) rows.getFirst().get("token_cipher"),
                    (byte[]) rows.getFirst().get("token_nonce"), event), StandardCharsets.US_ASCII);
        } catch (IllegalStateException unreadable) {
            return null;
        }
    }

    private byte[] seal(int mode, byte[] content, byte[] nonce, long event) {
        try {
            var cipher = Cipher.getInstance("AES/GCM/NoPadding");
            cipher.init(mode, key, new GCMParameterSpec(128, nonce));
            cipher.updateAAD(("gift-intake/" + event).getBytes(StandardCharsets.US_ASCII));
            return cipher.doFinal(content);
        } catch (java.security.GeneralSecurityException failure) {
            throw new IllegalStateException("QR link unavailable.", failure);
        }
    }

    // ---- Public: guest page and submission -------------------------------------------------

    /** Public-safe event details only; no internal ids. */
    @Transactional(readOnly = true)
    public Map<String, Object> open(String token) {
        var link = resolve(token);
        var safe = new java.util.HashMap<String, Object>();
        for (String key : List.of("name", "bride", "groom", "event_date", "ceremony_code", "host_name"))
            safe.put(key, link.get(key));
        return safe;
    }

    /** Stores a pending declaration and returns its short reference. Safe to retry with the same request key. */
    public String submit(String token, Form form, String client) {
        var link = resolve(token);
        long event = ((Number) link.get("event_id")).longValue();
        long linkId = ((Number) link.get("link_id")).longValue();
        if (!limits.allow("give-ip:" + client, 20, 600) || !limits.allow("give-link:" + linkId, 600, 3600))
            throw new IllegalArgumentException("Too many submissions. Please wait a few minutes and try again.");
        UUID key;
        try {
            key = UUID.fromString(form.requestKey());
        } catch (RuntimeException invalid) {
            throw new IllegalArgumentException("Please reload the page and try again.");
        }
        String name = Normalizer.normalize(Rules.text(form.name(), 160), Normalizer.Form.NFC);
        String kind = Rules.choice(form.kind(), "NEW", "RETURN");
        String currency = Rules.choice(form.currency(), "USD", "KHR");
        BigDecimal amount = Rules.money(form.amount(), currency, true);
        String phone = Rules.optional(form.phone(), 40);
        if (phone != null && !phone.matches("[0-9+() -]{6,40}")) throw new IllegalArgumentException("Invalid phone number");
        String message = Rules.optional(form.message(), 300);

        var same = db.rows("SELECT id FROM gift_declaration WHERE event_id=? AND request_key=?", event, key);
        if (!same.isEmpty()) return reference(same.getFirst().get("id"));
        var recent = db.rows("""
                SELECT id FROM gift_declaration WHERE event_id=? AND link_id=? AND lower(guest_name)=lower(?)
                  AND giver_kind=? AND currency=? AND amount=? AND status='PENDING'
                  AND created_at>now()-interval '10 minutes' ORDER BY created_at LIMIT 1
                """, event, linkId, name, kind, currency, amount);
        if (!recent.isEmpty()) return reference(recent.getFirst().get("id"));

        UUID id = UUID.randomUUID();
        int inserted = db.update("""
                INSERT INTO gift_declaration(id,event_id,link_id,request_key,guest_name,phone,giver_kind,currency,amount,message)
                VALUES(?,?,?,?,?,?,?,?,?,?) ON CONFLICT (event_id,request_key) DO NOTHING
                """, id, event, linkId, key, name, phone, kind, currency, amount, message);
        if (inserted == 0)
            id = (UUID) db.one("SELECT id FROM gift_declaration WHERE event_id=? AND request_key=?", event, key).get("id");
        return reference(id);
    }

    // ---- Owner: review queue and gift kind ------------------------------------------------

    @Transactional(readOnly = true)
    public List<Map<String, Object>> declarations(long event, long actor, String status) {
        access.require(event, actor, "OWNER", "MANAGER", "CASHIER", "FINANCE");
        String filter = status == null || status.isBlank() ? null : Rules.choice(status, "PENDING", "RECORDED", "REJECTED");
        return db.rows("""
                SELECT id,guest_name,phone,giver_kind,currency,amount,message,status,gift_id,created_at,reviewed_at,decision_note
                FROM gift_declaration WHERE event_id=? AND (?::text IS NULL OR status=?)
                ORDER BY created_at DESC,id LIMIT 200
                """, event, filter, filter);
    }

    public void reject(long event, long actor, UUID declaration, String note) {
        weddings.lock(event, actor, "OWNER", "MANAGER");
        int changed = db.update("""
                UPDATE gift_declaration SET status='REJECTED',reviewed_by=?,reviewed_at=now(),decision_note=?
                WHERE event_id=? AND id=? AND status='PENDING'
                """, actor, Rules.optional(note, 300), event, declaration);
        if (changed != 1) throw new IllegalArgumentException("This declaration was already reviewed.");
        weddings.auditTarget(event, actor, "GIFT_DECLARATION_REJECTED", "Guest declaration rejected",
                "GIFT_DECLARATION", declaration.toString());
    }

    /** Links a pending declaration to the gift staff recorded through the normal workflow. Safe to repeat. */
    public void markRecorded(long event, long actor, UUID declaration, long gift) {
        weddings.lock(event, actor, "OWNER", "MANAGER", "CASHIER");
        int changed = db.update("""
                UPDATE gift_declaration SET status='RECORDED',gift_id=?,reviewed_by=?,reviewed_at=now()
                WHERE event_id=? AND id=? AND status='PENDING'
                """, gift, actor, event, declaration);
        if (changed != 1) {
            if (db.exists("SELECT 1 FROM gift_declaration WHERE event_id=? AND id=? AND status='RECORDED' AND gift_id=?",
                    event, declaration, gift)) return;
            throw new IllegalArgumentException("This declaration was already reviewed.");
        }
        weddings.auditTarget(event, actor, "GIFT_DECLARATION_RECORDED", "Guest declaration linked to gift " + gift,
                "GIFT_DECLARATION", declaration.toString());
    }

    /** Sets New/Return once on a gift; it is never overwritten with a different value. */
    public void setKind(long event, long actor, long gift, String kind) {
        weddings.lock(event, actor, "OWNER", "MANAGER", "CASHIER");
        String value = Rules.choice(kind, "NEW", "RETURN");
        if (db.update("UPDATE gift SET giver_kind=? WHERE event_id=? AND id=? AND giver_kind IS NULL", value, event, gift) == 1)
            return;
        if (db.exists("SELECT 1 FROM gift WHERE event_id=? AND id=? AND giver_kind=?", event, gift, value)) return;
        throw new IllegalArgumentException("This gift already has a type or was not found.");
    }

    /** A pending declaration for prefilling the staff recording form. */
    @Transactional(readOnly = true)
    public Map<String, Object> pendingDeclaration(long event, long actor, UUID id) {
        access.require(event, actor, "OWNER", "MANAGER", "CASHIER");
        var rows = db.rows("""
                SELECT id,guest_name,giver_kind,currency,amount,message FROM gift_declaration
                WHERE event_id=? AND id=? AND status='PENDING'
                """, event, id);
        if (rows.isEmpty()) throw new IllegalArgumentException("This declaration was already reviewed.");
        return rows.getFirst();
    }

    /** After staff record a gift: store New/Return and close the guest declaration it came from. */
    public void afterRecord(long event, long actor, long gift, String kind, String declaration) {
        UUID id = null;
        if (declaration != null && !declaration.isBlank()) {
            try {
                id = UUID.fromString(declaration.trim());
            } catch (RuntimeException invalid) {
                throw new IllegalArgumentException("Invalid selection");
            }
        }
        String chosen = kind == null || kind.isBlank() ? null : kind;
        if (chosen == null && id != null)
            chosen = (String) db.one("SELECT giver_kind FROM gift_declaration WHERE event_id=? AND id=?", event, id).get("giver_kind");
        if (chosen != null) setKind(event, actor, gift, chosen);
        if (id != null) markRecorded(event, actor, id, gift);
    }

    // ---- internals ------------------------------------------------------------------------

    private Map<String, Object> resolve(String token) {
        if (token == null || !token.matches("[A-Za-z0-9_-]{43}")) throw new IllegalArgumentException(UNAVAILABLE);
        var rows = db.rows("""
                SELECT l.id AS link_id,w.id AS event_id,w.name,w.bride,w.groom,w.event_date,w.ceremony_code,w.host_name
                FROM gift_intake_link l JOIN wedding w ON w.id=l.event_id
                WHERE l.token_digest=? AND l.revoked_at IS NULL AND w.status='ACTIVE'
                """, digest(token));
        if (rows.isEmpty()) throw new IllegalArgumentException(UNAVAILABLE);
        return rows.getFirst();
    }

    /** Event of an active link; throws when the link is not available. */
    public long eventOf(String token) {
        return ((Number) resolve(token).get("event_id")).longValue();
    }

    /** The still-waiting declaration that a guest's reference (shown after sending) points to, on this link only. */
    public UUID declarationOf(String token, String reference, String client) {
        var link = resolve(token);
        if (!limits.allow("give-pay:" + client, 30, 600)) throw new IllegalArgumentException("Too many submissions. Please wait a few minutes and try again.");
        if (reference == null || !reference.matches("[A-Fa-f0-9]{8}")) throw new IllegalArgumentException(UNAVAILABLE);
        var rows = db.rows("SELECT id FROM gift_declaration WHERE link_id=? AND status='PENDING' AND upper(substr(replace(id::text,'-',''),1,8))=upper(?)",
                ((Number) link.get("link_id")).longValue(), reference);
        if (rows.size() != 1) throw new IllegalArgumentException(UNAVAILABLE);
        return (UUID) rows.getFirst().get("id");
    }

    private static String reference(Object id) {
        return id.toString().replace("-", "").substring(0, 8).toUpperCase();
    }

    private static String digest(String token) {
        try {
            return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256")
                    .digest(("gift-intake:" + token).getBytes(StandardCharsets.US_ASCII)));
        } catch (NoSuchAlgorithmException unavailable) {
            throw new IllegalStateException(unavailable);
        }
    }
}
