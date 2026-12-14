package com.assignment.chamnongdai.service;

import com.assignment.chamnongdai.repository.Store;
import java.nio.charset.StandardCharsets;
import java.security.*;
import java.util.*;
import javax.crypto.Cipher;
import javax.crypto.spec.*;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@Transactional
public class InvitationPaymentInstructions {
    private final Store db;
    private final WeddingService weddings;
    private final SecretKeySpec key;
    private final SecureRandom random=new SecureRandom();
    public InvitationPaymentInstructions(Store db,WeddingService weddings,@Value("${INVITATION_PAYMENT_KEY:}") String secret) {
        this.db=db;this.weddings=weddings;
        if(secret.isBlank()) {key=null;return;}
        byte[] bytes;
        try {bytes=Base64.getDecoder().decode(secret);} catch(IllegalArgumentException invalid) {throw new IllegalArgumentException("Configure a base64 invitation payment encryption key.");}
        if(bytes.length!=32) throw new IllegalArgumentException("Configure a 32-byte invitation payment encryption key.");
        key=new SecretKeySpec(bytes,"AES");
        Arrays.fill(bytes,(byte)0);
    }
    public boolean available(){return key!=null;}
    record ProtectedQr(byte[] nonce,byte[] bytes){}
    ProtectedQr qrImage(long event,long account,UUID asset,byte[] content,byte[] nonce){
        if(key==null)throw new IllegalArgumentException("Configure invitation payment encryption before using bank QR images.");
        boolean encrypt=nonce==null;
        if(encrypt){nonce=new byte[12];random.nextBytes(nonce);}
        try{
            var cipher=Cipher.getInstance("AES/GCM/NoPadding");
            cipher.init(encrypt?Cipher.ENCRYPT_MODE:Cipher.DECRYPT_MODE,key,new GCMParameterSpec(128,nonce));
            cipher.updateAAD((event+"/qr/"+account+"/"+asset).getBytes(StandardCharsets.US_ASCII));
            return new ProtectedQr(nonce,cipher.doFinal(content));
        }catch(GeneralSecurityException invalid){throw new IllegalStateException("Bank QR image unavailable.",invalid);}
    }
    public List<Map<String,Object>> accounts(long event,long actor) {
        weddings.lock(event,actor,"OWNER");
        return db.rows("SELECT id,bank_name,account_suffix,currency FROM receiving_account WHERE event_id=? AND active AND verified_by IS NOT NULL ORDER BY bank_name,id",event);
    }
    private byte[] crypt(int mode,byte[] content,byte[] nonce,long event,int version,long account) throws GeneralSecurityException {
        var cipher=Cipher.getInstance("AES/GCM/NoPadding");
        cipher.init(mode,key,new GCMParameterSpec(128,nonce));
        cipher.updateAAD((event+"/"+version+"/"+account).getBytes(StandardCharsets.US_ASCII));
        return cipher.doFinal(content);
    }
    public void publish(long event,long actor,long account,String identifier,boolean consent) {
        weddings.state(weddings.lock(event,actor,"OWNER"),"DRAFT","PREPARING","READY","ACTIVE");
        PlanEntitlements.event(db,event,"invitations");
        if(!available() || !consent) throw new IllegalArgumentException("Publishing a bank destination requires encryption and explicit owner consent.");
        var destination=db.one("SELECT bank_name,scope_key FROM receiving_account WHERE event_id=? AND id=? AND active AND verified_by IS NOT NULL",event,account);
        identifier=BankService.normalizeIdentifier(identifier);
        if(!BankService.accountScope((String)destination.get("bank_name"),identifier).equals(destination.get("scope_key")))
            throw new IllegalArgumentException("The identifier does not match the verified receiving account.");
        int version=((Number)db.one("SELECT version FROM invitation_page WHERE event_id=? AND published",event).get("version")).intValue();
        byte[] nonce=new byte[12];random.nextBytes(nonce);
        try {
            var encrypted=crypt(Cipher.ENCRYPT_MODE,identifier.getBytes(StandardCharsets.US_ASCII),nonce,event,version,account);
            db.update("""
                    INSERT INTO invitation_destination(event_id,version,account_id,published_by,encrypted_identifier,nonce)
                    VALUES(?,?,?,?,?,?) ON CONFLICT(event_id,version) DO UPDATE SET account_id=excluded.account_id,
                    published_by=excluded.published_by,encrypted_identifier=excluded.encrypted_identifier,nonce=excluded.nonce,published_at=now()
                    """,event,version,account,actor,encrypted,nonce);
        } catch(GeneralSecurityException ex){throw new IllegalStateException("Unable to protect invitation instructions.",ex);}
        weddings.auditTarget(event,actor,"INVITATION_BANK_PUBLISHED","Account "+account+" / invitation version "+version,"RECEIVING_ACCOUNT",account);
    }
    public void withdraw(long event,long actor) {
        weddings.state(weddings.lock(event,actor,"OWNER"),"DRAFT","PREPARING","READY","ACTIVE");
        db.update("DELETE FROM invitation_destination WHERE event_id=? AND version=(SELECT version FROM invitation_page WHERE event_id=?)",event,event);
        weddings.auditTarget(event,actor,"INVITATION_BANK_WITHDRAWN","Invitation instructions withdrawn","INVITATION_PAGE",event);
    }
    Map<String,Object> forGuest(long event,int version) {
        if(key==null) return null;
        var rows=db.rows("""
                SELECT a.id,a.bank_name,a.currency,d.nonce,d.encrypted_identifier FROM invitation_destination d
                JOIN receiving_account a ON a.event_id=d.event_id AND a.id=d.account_id AND a.active AND a.verified_by IS NOT NULL
                WHERE d.event_id=? AND d.version=?
                """,event,version);
        if(rows.isEmpty()) return null;
        var r=rows.getFirst();
        try {
            byte[] plain=crypt(Cipher.DECRYPT_MODE,(byte[])r.get("encrypted_identifier"),(byte[])r.get("nonce"),event,version,((Number)r.get("id")).longValue());
            boolean qr=db.exists("SELECT 1 FROM bank_qr_publication p JOIN bank_qr_asset a ON a.id=p.asset_id WHERE p.event_id=? AND p.version=? AND a.account_id=?",event,version,r.get("id"));
            return Map.of("bank",r.get("bank_name"),"currency",r.get("currency"),"identifier",new String(plain,StandardCharsets.US_ASCII),"qrAvailable",qr);
        } catch(GeneralSecurityException unavailable) {return null;}
    }
}
