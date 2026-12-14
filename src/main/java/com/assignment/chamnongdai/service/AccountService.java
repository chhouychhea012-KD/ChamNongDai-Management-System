package com.assignment.chamnongdai.service;
import com.assignment.chamnongdai.repository.Store;
import java.nio.charset.StandardCharsets;
import java.util.Locale;
import java.util.Set;
import java.util.UUID;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
@Service
public class AccountService {
    private static final Set<String> COMMON_PASSWORDS = Set.of("password1234", "password12345",
        "password123456", "123456789012", "qwertyuiop123", "administrator", "letmeinletmein");
    private final Store db;
    private final PasswordEncoder encoder;

    public AccountService(Store db, PasswordEncoder encoder) {
        this.db = db;
        this.encoder = encoder;
    }

    public static boolean bcryptInputFits(CharSequence password) {
        return password != null && password.length() <= 72
            && password.toString().getBytes(StandardCharsets.UTF_8).length <= 72;
    }

    static void validatePassword(String password) {
        if (!bcryptInputFits(password) || password.codePointCount(0, password.length()) < 12)
            throw new IllegalArgumentException("Password must be at least 12 characters and at most 72 UTF-8 bytes");
        if (password.isBlank() || password.codePoints().distinct().limit(2).count() < 2
                || COMMON_PASSWORDS.contains(password.strip().toLowerCase(Locale.ROOT)))
            throw new IllegalArgumentException("Choose a less predictable password or a longer passphrase.");
    }

    @Transactional
    public void changePassword(long actor, String currentPassword, String newPassword, String confirm) {
        var account = db.one("SELECT password_hash FROM app_user WHERE id=? AND enabled FOR UPDATE", actor);
        if (!encoder.matches(currentPassword, (String) account.get("password_hash"))) {
            throw new IllegalArgumentException("Current password is incorrect.");
        }
        if (newPassword == null || !newPassword.equals(confirm)) throw new IllegalArgumentException("New passwords must match.");
        validatePassword(newPassword);
        if (currentPassword.equals(newPassword)) throw new IllegalArgumentException("Choose a password different from your current password.");
        db.update("UPDATE app_user SET password_hash=? WHERE id=?", encoder.encode(newPassword), actor);
        db.update("UPDATE account_session SET revoked_at=now() WHERE user_id=? AND revoked_at IS NULL", actor);
        db.update("UPDATE account_token SET used_at=now() WHERE user_id=? AND used_at IS NULL", actor);
        db.update("INSERT INTO audit_log(actor_id,action,detail,correlation_id) VALUES(?, 'PASSWORD_CHANGED', 'User changed password',?)", actor,com.assignment.chamnongdai.config.RequestCorrelation.current());
        passwordNotice(actor);
    }

    void passwordNotice(long user) {
        db.update("INSERT INTO user_notice(recipient,message,source_key) VALUES(?,?,?)", user,
            "Your account password was changed. If you did not make this change, contact support.",
            "password-change-" + UUID.randomUUID());
    }

    @Transactional
    public void rename(long actor, long target, String name) {
        if (db.update("UPDATE app_user SET display_name=? WHERE id=?", Rules.text(name, 120), target) != 1)
            throw new IllegalArgumentException("Account not found.");
        AuditTrail.target(db,null,actor,"ACCOUNT_RENAMED",Long.toString(target),"ACCOUNT",target);
    }

    @Transactional
    public long createManagedAccount(long actor, String name, String email, String password, String role) {
        long id = create(name, email, password, Rules.choice(role, "ADMIN", "CLIENT"));
        AuditTrail.record(db,null,actor,"ACCOUNT_CREATED",Long.toString(id),"ACCOUNT",id,"SUCCESS",null,java.util.Map.of("role",role),null);
        return id;
    }

    @Transactional
    public long register(String name, String email, String password) {
        long id=create(name,email,password,"CLIENT");
        AuditTrail.target(db,null,id,"ACCOUNT_REGISTERED",Long.toString(id),"ACCOUNT",id);
        return id;
    }
    @Transactional
    public long create(String name, String email, String password, String role) {
        name = Rules.text(name, 120);
        email = PlatformService.email(email);
        validatePassword(password);
        Rules.choice(role, "CLIENT", "ADMIN", "SUPER_ADMIN");
        if (db.exists("SELECT id FROM app_user WHERE email=?", email))
            throw new IllegalArgumentException("Email already registered");
        return db.insert("INSERT INTO app_user(display_name,email,password_hash,role) VALUES(?,?,?,?)",
            name, email, encoder.encode(password), role);
    }
}
