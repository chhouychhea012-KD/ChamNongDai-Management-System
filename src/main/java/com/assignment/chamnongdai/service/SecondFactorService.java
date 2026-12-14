package com.assignment.chamnongdai.service;

import com.assignment.chamnongdai.repository.Store;
import java.nio.ByteBuffer;
import java.nio.charset.StandardCharsets;
import java.security.*;
import java.time.Instant;
import java.util.*;
import javax.crypto.Cipher;
import javax.crypto.Mac;
import javax.crypto.spec.GCMParameterSpec;
import javax.crypto.spec.SecretKeySpec;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.core.env.Environment;
import org.springframework.core.env.Profiles;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class SecondFactorService {
    private static final String ALPHABET="ABCDEFGHIJKLMNOPQRSTUVWXYZ234567";
    private final byte[] key;
    private final Store db;
    private final PasswordEncoder encoder;
    private final SecureRandom random=new SecureRandom();
    private final boolean requireAdmin;
    public SecondFactorService(Store db,PasswordEncoder encoder,@Value("${MFA_ENCRYPTION_KEY:}") String encoded,
        @Value("${MFA_REQUIRE_ADMIN:false}") boolean requireAdmin, Environment environment) {
        this.db=db; this.encoder=encoder;
        this.requireAdmin=requireAdmin || environment.acceptsProfiles(Profiles.of("prod"));
        try { this.key=encoded.isBlank()?null:Base64.getDecoder().decode(encoded); }
        catch(IllegalArgumentException invalid) { throw new IllegalStateException("Configure a 32-byte base64 MFA encryption key"); }
        if ((key!=null && key.length!=32) || (this.requireAdmin && key==null))
            throw new IllegalStateException("Configure a 32-byte base64 MFA encryption key");
    }
    public boolean available() { return key!=null; }
    public boolean requireAdmin() { return requireAdmin; }
    public boolean enrolled(long user) { return db.exists("SELECT id FROM app_user WHERE id=? AND mfa_secret IS NOT NULL",user); }
    private void password(long user,String password) {
        var account=db.one("SELECT password_hash FROM app_user WHERE id=? AND enabled FOR UPDATE",user);
        if (!encoder.matches(password,(String)account.get("password_hash"))) throw new IllegalArgumentException("Current password is incorrect.");
    }
    @Transactional
    public String begin(long user,String password) {
        if (!available()) throw new IllegalArgumentException("Two-factor enrollment is unavailable.");
        password(user,password);
        if (enrolled(user)) throw new IllegalArgumentException("Two-factor authentication is already enabled.");
        StringBuilder seed=new StringBuilder();
        for(int i=0;i<32;i++) seed.append(ALPHABET.charAt(random.nextInt(32)));
        return seed.toString();
    }
    private byte[] crypt(byte[] input,boolean encrypt,long user) {
        if (!available()) throw new IllegalArgumentException("Two-factor service is unavailable.");
        try {
            byte[] iv=new byte[12];
            if (encrypt) random.nextBytes(iv); else System.arraycopy(input,0,iv,0,12);
            Cipher cipher=Cipher.getInstance("AES/GCM/NoPadding");
            cipher.init(encrypt?Cipher.ENCRYPT_MODE:Cipher.DECRYPT_MODE,new SecretKeySpec(key,"AES"),new GCMParameterSpec(128,iv));
            cipher.updateAAD(ByteBuffer.allocate(8).putLong(user).array());
            if (!encrypt) return cipher.doFinal(input,12,input.length-12);
            byte[] result=cipher.doFinal(input);
            return ByteBuffer.allocate(12+result.length).put(iv).put(result).array();
        } catch (GeneralSecurityException ex) { throw new IllegalStateException("Two-factor key is unavailable"); }
    }
    static String code(String seed,long step) {
        ByteBuffer bytes=ByteBuffer.allocate(seed.length()*5/8);
        int bits=0,value=0;
        for (char c:seed.toCharArray()) {
            int digit=ALPHABET.indexOf(c);
            if(digit<0) throw new IllegalArgumentException("Invalid authenticator key");
            value=(value<<5)|digit; bits+=5;
            if(bits>=8) { bits-=8; bytes.put((byte)(value>>bits)); }
        }
        try {
            Mac mac=Mac.getInstance("HmacSHA1");
            mac.init(new SecretKeySpec(bytes.array(),"HmacSHA1"));
            byte[] digest=mac.doFinal(ByteBuffer.allocate(8).putLong(step).array());
            int offset=digest[digest.length-1]&15;
            int number=ByteBuffer.wrap(digest,offset,4).getInt() & 0x7fffffff;
            return String.format(Locale.ROOT,"%06d",number%1000000);
        } catch(GeneralSecurityException ex) { throw new IllegalStateException(ex); }
    }
    private static long validStep(String seed,String input,long last) {
        long current=Instant.now().getEpochSecond()/30;
        if(input!=null && input.matches("[0-9]{6}")) {
            for(long step=current-1;step<=current+1;step++)
                if(step>last && MessageDigest.isEqual(code(seed,step).getBytes(StandardCharsets.US_ASCII),input.getBytes(StandardCharsets.US_ASCII))) return step;
        }
        return -1;
    }
    @Transactional
    public List<String> enroll(long user,UUID session,String seed,String input) {
        if (seed==null || !seed.matches("[A-Z2-7]{32}")) throw new IllegalArgumentException("Start enrollment again.");
        long step=validStep(seed,input,-1);
        if (step<0) throw new IllegalArgumentException("Authenticator code was not accepted.");
        if (db.update("UPDATE app_user SET mfa_secret=?,mfa_last_step=? WHERE id=? AND enabled AND mfa_secret IS NULL",
            crypt(seed.getBytes(StandardCharsets.US_ASCII),true,user),step,user)!=1) throw new IllegalArgumentException("Enrollment no longer available.");
        db.update("UPDATE account_session SET revoked_at=now() WHERE user_id=? AND session_key<>? AND revoked_at IS NULL",user,session);
        completeSession(user, session);
        var codes=new ArrayList<String>();
        for(int i=0;i<8;i++) {
            byte[] bytes=new byte[10]; random.nextBytes(bytes);
            String recovery=HexFormat.of().formatHex(bytes);
            db.update("INSERT INTO mfa_recovery(user_id,digest) VALUES(?,?)",user,IdentityService.digest(recovery));
            codes.add(recovery);
        }
        db.update("INSERT INTO audit_log(actor_id,action,detail,correlation_id) VALUES(?,'MFA_ENABLED','Authenticator enrolled',?)",user,com.assignment.chamnongdai.config.RequestCorrelation.current());
        return codes;
    }
    @Transactional
    public void challenge(long user,UUID session,String input) {
        var account=db.one("SELECT mfa_secret,mfa_last_step FROM app_user WHERE id=? AND enabled AND mfa_secret IS NOT NULL FOR UPDATE",user);
        boolean accepted=false;
        if(input!=null && input.matches("[a-f0-9]{20}"))
            accepted=db.update("UPDATE mfa_recovery SET used_at=now() WHERE user_id=? AND digest=? AND used_at IS NULL",user,IdentityService.digest(input))==1;
        else {
            byte[] secret=crypt((byte[])account.get("mfa_secret"),false,user);
            long step=validStep(new String(secret,StandardCharsets.US_ASCII),input,((Number)account.get("mfa_last_step")).longValue());
            if(step>=0) { db.update("UPDATE app_user SET mfa_last_step=? WHERE id=?",step,user); accepted=true; }
        }
        if(!accepted) throw new IllegalArgumentException("Code was not accepted.");
        completeSession(user, session);
        db.update("INSERT INTO audit_log(actor_id,action,detail,correlation_id) VALUES(?,'MFA_CHALLENGE_PASSED','Second factor accepted',?)",user,com.assignment.chamnongdai.config.RequestCorrelation.current());
    }

    private void completeSession(long user, UUID session) {
        if(db.update("""
            UPDATE account_session SET second_factor_at=now() WHERE session_key=? AND user_id=?
                AND revoked_at IS NULL AND expires_at>now() AND last_seen>now()-interval '30 minutes'
            """,session,user)!=1)
            throw new IllegalArgumentException("Sign in again.");
    }
}

