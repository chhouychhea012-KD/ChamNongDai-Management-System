package com.assignment.chamnongdai.service;

import com.assignment.chamnongdai.repository.Store;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.security.SecureRandom;
import java.time.ZoneId;
import java.util.Base64;
import java.util.HexFormat;
import java.util.Map;
import java.util.UUID;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class IdentityService {
    private final Store db;
    private final AccountService accounts;
    private final PlatformService platform;
    private final AccountMail mail;
    private final PasswordEncoder encoder;
    private final SecureRandom random=new SecureRandom();
    public IdentityService(Store db,AccountService accounts,PlatformService platform,AccountMail mail,PasswordEncoder encoder) {
        this.db=db; this.accounts=accounts; this.platform=platform; this.mail=mail; this.encoder=encoder;
    }
    public boolean mailAvailable() { return mail.available(); }
    public static String digest(String value) {
        try {
            return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(value.getBytes(StandardCharsets.UTF_8)));
        } catch (NoSuchAlgorithmException ex) { throw new IllegalStateException(ex); }
    }
    private String secret() {
        byte[] bytes=new byte[32];
        random.nextBytes(bytes);
        return Base64.getUrlEncoder().withoutPadding().encodeToString(bytes);
    }
    @Transactional
    public long register(String name,String email,String phone,String password,String confirm,String locale,Long acceptedTerms) {
        var maintenance=platform.maintenanceNotice();
        if(maintenance!=null && Boolean.TRUE.equals(maintenance.get("pause_registration")))
            throw new IllegalArgumentException("Public registration is paused during the scheduled maintenance window.");
        Rules.choice(locale, "en", "km");
        if (password == null || !password.equals(confirm)) throw new IllegalArgumentException("Passwords do not match.");
        var terms=platform.published("terms",locale);
        if (terms!=null && !terms.get("id").equals(acceptedTerms))
            throw new IllegalArgumentException("Read and accept the current terms.");
        long id=accounts.register(name,email,password);
        db.update("UPDATE app_user SET phone=?, locale=? WHERE id=?",Rules.optional(phone,40),locale,id);
        if (terms!=null) db.update("INSERT INTO policy_acceptance(user_id,content_id) VALUES(?,?)",id,acceptedTerms);
        if (mailAvailable()) issue(id,PlatformService.email(email),"VERIFY");
        return id;
    }
    @Transactional
    public void invite(long actor,String name,String email,String role) {
        platform.authorize(actor,true);
        if (!mailAvailable()) throw new IllegalArgumentException("Configure mail delivery before inviting accounts.");
        long id=accounts.createManagedAccount(actor,name,email,secret(),role);
        db.update("UPDATE app_user SET lifecycle='PENDING' WHERE id=?",id);
        issue(id,PlatformService.email(email),"SETUP");
    }
    @Transactional
    public void revokeInvitation(long actor,long target) {
        platform.authorize(actor,true);
        if(db.update("""
            UPDATE app_user SET enabled=false,lifecycle='DEACTIVATED' WHERE id=? AND id<>? AND role IN ('CLIENT','ADMIN')
            AND lifecycle='PENDING' AND enabled
            """,target,actor)!=1) throw new IllegalArgumentException("Only a pending account invitation can be revoked.");
        db.update("UPDATE account_token SET used_at=now() WHERE user_id=? AND used_at IS NULL",target);
        db.update("UPDATE account_session SET revoked_at=now() WHERE user_id=? AND revoked_at IS NULL",target);
        AuditTrail.record(db,null,actor,"ACCOUNT_INVITATION_REVOKED","Pending invitation revoked","ACCOUNT",target,"CANCELLED",
                java.util.Map.of("lifecycle","PENDING","enabled",true),java.util.Map.of("lifecycle","DEACTIVATED","enabled",false),null);
    }
    @Transactional
    public void request(String email,String purpose) {
        if (!mailAvailable()) throw new IllegalArgumentException("Account email delivery is unavailable.");
        Rules.choice(purpose,"VERIFY","RESET");
        var users=db.rows("SELECT id,email,verified_at FROM app_user WHERE email=? AND enabled AND lifecycle='ACTIVE' FOR UPDATE",PlatformService.email(email));
        if (users.isEmpty()) return;
        var user=users.getFirst();
        if (purpose.equals("VERIFY") && user.get("verified_at")!=null) return;
        long id=((Number)user.get("id")).longValue();
        if (!db.exists("SELECT id FROM account_token WHERE user_id=? AND purpose=? AND created_at>now()-interval '2 minutes'",id,purpose))
            issue(id,(String)user.get("email"),purpose);
    }
    private void issue(long user,String email,String purpose) {
        db.update("UPDATE account_token SET used_at=now() WHERE user_id=? AND purpose=? AND used_at IS NULL",user,purpose);
        String token=secret();
        db.insert("INSERT INTO account_token(user_id,purpose,digest,destination,expires_at) VALUES(?,?,?,?,now()+interval '30 minutes')",user,purpose,digest(token),purpose.equals("EMAIL_CHANGE")?email:null);
        mail.send(email,purpose,token,(String)db.one("SELECT locale FROM app_user WHERE id=?",user).get("locale"));
    }
    @Transactional
    public void consume(String token,boolean verify,String password,String confirm) {
        if (token==null || !token.matches("[A-Za-z0-9_-]{43}")) throw new IllegalArgumentException("This link is invalid or expired.");
        var rows=db.rows("""
            SELECT t.id,t.user_id,t.purpose,t.destination,u.password_hash FROM account_token t JOIN app_user u ON u.id=t.user_id
            WHERE digest=? AND used_at IS NULL AND expires_at>clock_timestamp() AND u.enabled
            AND ((purpose='SETUP' AND lifecycle='PENDING') OR (purpose<>'SETUP' AND lifecycle='ACTIVE'))
            AND ((? AND purpose IN ('VERIFY','EMAIL_CHANGE')) OR (NOT ? AND purpose IN ('RESET','SETUP'))) FOR UPDATE OF u,t
            """,digest(token),verify,verify);
        if (rows.isEmpty()) throw new IllegalArgumentException("This link is invalid or expired.");
        var row=rows.getFirst();
        long user=((Number)row.get("user_id")).longValue();
        if ("EMAIL_CHANGE".equals(row.get("purpose"))) {
            db.update("UPDATE app_user SET email=?,verified_at=now() WHERE id=?",row.get("destination"),user);
            db.update("UPDATE account_session SET revoked_at=now() WHERE user_id=? AND revoked_at IS NULL",user);
        } else if (verify) db.update("UPDATE app_user SET verified_at=now() WHERE id=?",user);
        else {
            if (password==null || !password.equals(confirm)) throw new IllegalArgumentException("Passwords must match.");
            AccountService.validatePassword(password);
            if (encoder.matches(password, (String)row.get("password_hash")))
                throw new IllegalArgumentException("Choose a password different from your current password.");
            if ("SETUP".equals(row.get("purpose"))) {
                db.update("UPDATE app_user SET password_hash=?,verified_at=now(),lifecycle='ACTIVE' WHERE id=?",encoder.encode(password),user);
            } else {
                db.update("UPDATE app_user SET password_hash=? WHERE id=?",encoder.encode(password),user);
                accounts.passwordNotice(user);
            }
            db.update("UPDATE account_session SET revoked_at=now() WHERE user_id=? AND revoked_at IS NULL",user);
        }
        db.update("UPDATE account_token SET used_at=now() WHERE user_id=? AND used_at IS NULL",user);
        db.update("INSERT INTO audit_log(actor_id,action,detail,correlation_id) VALUES(?,?,'Account credential updated',?)",user,verify?"EMAIL_VERIFIED":"PASSWORD_RESET",com.assignment.chamnongdai.config.RequestCorrelation.current());
    }
    public Map<String,Object> profile(long user) {
        return db.one("SELECT name_km,phone,phone_verified_at,postal_address,locale,timezone,last_login,verified_at,(avatar_png IS NOT NULL) AS has_avatar FROM app_user WHERE id=? AND enabled",user);
    }
    @Transactional
    public void preferences(long user,String nameKm,String phone,String address,String locale,String timezone) {
        Rules.choice(locale,"en","km");
        if (!ZoneId.getAvailableZoneIds().contains(timezone)) throw new IllegalArgumentException("Select a valid timezone.");
        if(phone!=null && !java.util.Objects.equals(Rules.optional(phone,40),db.one("SELECT phone FROM app_user WHERE id=? AND enabled FOR UPDATE",user).get("phone")))
            throw new IllegalArgumentException("Verify the new number through the phone change form.");
        db.update("UPDATE app_user SET name_km=?,postal_address=?,locale=?,timezone=? WHERE id=? AND enabled",
            Rules.optional(nameKm,120),Rules.optional(address,320),locale,timezone,user);
        ScopedSettings.remember(db,"USER",user,user,"locale",locale);
        ScopedSettings.remember(db,"USER",user,user,"timezone",timezone);
        db.update("INSERT INTO audit_log(actor_id,action,detail,correlation_id) VALUES(?,'PROFILE_UPDATED','Preferences changed',?)",user,com.assignment.chamnongdai.config.RequestCorrelation.current());
    }
    @Transactional
    public void revoke(long user,UUID session) {
        db.update("UPDATE account_session SET revoked_at=now() WHERE session_key=? AND user_id=? AND revoked_at IS NULL",session,user);
    }
    @Transactional
    public void presentation(long user,String dates,String numbers,boolean large,boolean contrast,boolean reduced) {
        Rules.choice(dates,"ISO","DMY","MDY");
        Rules.choice(numbers,"PLAIN","GROUPED","KHMER");
        db.update("""
            UPDATE app_user SET date_style=?,number_style=?,large_text=?,high_contrast=?,reduced_motion=?
            WHERE id=? AND enabled
            """,dates,numbers,large,contrast,reduced,user);
        ScopedSettings.remember(db,"USER",user,user,"date_style",dates);
        ScopedSettings.remember(db,"USER",user,user,"number_style",numbers);
        db.update("INSERT INTO audit_log(actor_id,action,detail,correlation_id) VALUES(?,'PROFILE_UPDATED','Display preferences changed',?)",user,com.assignment.chamnongdai.config.RequestCorrelation.current());
    }
    @Transactional
    public void language(String email,String locale){
        var account=db.one("SELECT id FROM app_user WHERE email=? AND enabled FOR UPDATE",email);
        long user=(long)account.get("id");
        db.update("UPDATE app_user SET locale=? WHERE id=?",Rules.choice(locale,"en","km"),user);
        ScopedSettings.remember(db,"USER",user,user,"locale",locale);
    }
    private void reauthenticate(long user,String password) {
        var row=db.one("SELECT password_hash FROM app_user WHERE id=? AND enabled FOR UPDATE",user);
        if(!encoder.matches(password,(String)row.get("password_hash"))) throw new IllegalArgumentException("Current password is incorrect.");
    }
    @Transactional
    public void emailChange(long user,String address,String password) {
        reauthenticate(user,password);
        address=PlatformService.email(address);
        if(db.exists("SELECT id FROM app_user WHERE email=?",address)) throw new IllegalArgumentException("Cannot use this address.");
        if(db.exists("SELECT id FROM account_token WHERE user_id=? AND purpose='EMAIL_CHANGE' AND created_at>now()-interval '2 minutes'",user))
            throw new IllegalArgumentException("Please wait before requesting a new link.");
        issue(user,address,"EMAIL_CHANGE");
    }
    @Transactional
    public void close(long user,String password,boolean confirm) {
        if(!confirm) throw new IllegalArgumentException("Confirm account closure.");
        reauthenticate(user,password);
        if(!db.exists("SELECT id FROM app_user WHERE id=? AND role='CLIENT'",user))
            throw new IllegalArgumentException("Platform staff accounts require administrative review.");
        if(db.exists("SELECT id FROM wedding WHERE owner_id=? AND status<>'ARCHIVED'",user)
            || db.exists("SELECT id FROM workspace WHERE owner_id=? AND kind<>'PERSONAL' AND NOT archived",user)
            || db.exists("SELECT id FROM cashier_shift WHERE user_id=? AND status<>'CLOSED'",user))
            throw new IllegalArgumentException("Transfer ownership and close outstanding shifts before closing your account.");
        db.update("UPDATE app_user SET enabled=false,lifecycle='DEACTIVATED',avatar_png=NULL WHERE id=?",user);
        db.update("UPDATE account_session SET revoked_at=now() WHERE user_id=? AND revoked_at IS NULL",user);
        db.update("UPDATE account_token SET used_at=now() WHERE user_id=? AND used_at IS NULL",user);
        db.update("INSERT INTO audit_log(actor_id,action,detail,correlation_id) VALUES(?,'ACCOUNT_CLOSED','Self-service closure',?)",user,com.assignment.chamnongdai.config.RequestCorrelation.current());
    }
    @Transactional
    public void avatar(long user,org.springframework.web.multipart.MultipartFile file) throws java.io.IOException {
        var upload=PrivateImageService.decode(file);
        var source=javax.imageio.ImageIO.read(new java.io.ByteArrayInputStream(upload.bytes()));
        double factor=Math.min(1.0,256.0/Math.max(source.getWidth(),source.getHeight()));
        var resized=new java.awt.image.BufferedImage(Math.max(1,(int)(source.getWidth()*factor)),Math.max(1,(int)(source.getHeight()*factor)),java.awt.image.BufferedImage.TYPE_INT_ARGB);
        var g=resized.createGraphics();
        try { g.setRenderingHint(java.awt.RenderingHints.KEY_INTERPOLATION,java.awt.RenderingHints.VALUE_INTERPOLATION_BILINEAR);
            g.drawImage(source,0,0,resized.getWidth(),resized.getHeight(),null); } finally { g.dispose(); }
        var bytes=new java.io.ByteArrayOutputStream();
        javax.imageio.ImageIO.write(resized,"png",bytes);
        db.update("UPDATE app_user SET avatar_png=? WHERE id=? AND enabled",bytes.toByteArray(),user);
    }
    public byte[] avatar(long user) {
        return (byte[])db.one("SELECT avatar_png FROM app_user WHERE id=? AND enabled AND avatar_png IS NOT NULL",user).get("avatar_png");
    }
    public void removeAvatar(long user) {db.update("UPDATE app_user SET avatar_png=NULL WHERE id=? AND enabled",user);}
}


