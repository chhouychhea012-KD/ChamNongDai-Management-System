package com.assignment.chamnongdai.service;

import com.assignment.chamnongdai.repository.Store;
import com.assignment.chamnongdai.security.Access;
import com.google.zxing.*;
import com.google.zxing.common.HybridBinarizer;
import com.google.zxing.qrcode.QRCodeReader;
import java.io.*;
import java.nio.charset.StandardCharsets;
import java.security.*;
import java.util.*;
import javax.imageio.ImageIO;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.multipart.MultipartFile;

@Service @Transactional
public class BankQrService {
    private final Store db;private final WeddingService weddings;private final Access access;private final InvitationPaymentInstructions instructions;
    public BankQrService(Store db,WeddingService weddings,Access access,InvitationPaymentInstructions instructions){
        this.db=db;this.weddings=weddings;this.access=access;this.instructions=instructions;
    }
    private void lock(long event,long actor,String... roles){weddings.state(weddings.lock(event,actor,roles),"DRAFT","PREPARING","READY","ACTIVE");}
    public Map<String,Object> page(long event,long actor){
        String role=access.eventRole(event,actor);access.require(event,actor,"OWNER","MANAGER","FINANCE");
        var qr=db.rows("""
                SELECT q.id,q.uploaded_by,q.created_at,a.bank_name,a.account_suffix,a.currency,d.approved,d.reason,
                EXISTS(SELECT 1 FROM bank_qr_publication p JOIN invitation_page ip ON ip.event_id=p.event_id AND ip.version=p.version
                   JOIN invitation_destination dest ON dest.event_id=p.event_id AND dest.version=p.version AND dest.account_id=q.account_id
                   WHERE p.asset_id=q.id AND ip.published AND a.active) published
                FROM bank_qr_asset q JOIN receiving_account a ON a.id=q.account_id LEFT JOIN bank_qr_decision d ON d.asset_id=q.id
                WHERE q.event_id=? ORDER BY q.created_at DESC
                """,event);
        return Map.of("rows",qr,"role",role,"actorId",actor,"enabled",instructions.available(),
                "accounts",db.rows("SELECT id,bank_name,account_suffix,currency FROM receiving_account WHERE event_id=? AND active AND verified_by IS NOT NULL ORDER BY bank_name,id",event));
    }
    public UUID upload(long event,long actor,long account,MultipartFile file) throws IOException{
        lock(event,actor,"OWNER");
        db.one("SELECT id FROM receiving_account WHERE event_id=? AND id=? AND active AND verified_by IS NOT NULL",event,account);
        var image=PrivateImageService.decode(file);
        var bitmap=ImageIO.read(new ByteArrayInputStream(image.bytes()));
        int[] pixels=bitmap.getRGB(0,0,image.width(),image.height(),null,0,image.width());
        String payload;
        try{
            payload=new QRCodeReader().decode(new BinaryBitmap(new HybridBinarizer(new RGBLuminanceSource(image.width(),image.height(),pixels)))).getText();
        }catch(ReaderException unreadable){throw new IllegalArgumentException("Choose an image containing a readable payment QR code.");}
        if(payload.isBlank() || payload.length()>2048 || payload.chars().anyMatch(Character::isISOControl))
            throw new IllegalArgumentException("Unsupported payment QR content.");
        var id=UUID.randomUUID();var ciphertext=instructions.qrImage(event,account,id,image.bytes(),null);
        String digest;
        try{digest=HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(payload.getBytes(StandardCharsets.UTF_8)));}
        catch(NoSuchAlgorithmException impossible){throw new IllegalStateException(impossible);}
        db.update("INSERT INTO bank_qr_asset(id,event_id,account_id,uploaded_by,media_type,content,nonce,payload_hash) VALUES(?,?,?,?,?,?,?,?)",
                id,event,account,actor,image.type(),ciphertext.bytes(),ciphertext.nonce(),digest);
        weddings.auditTarget(event,actor,"BANK_QR_UPLOADED","Account "+account,"RECEIVING_ACCOUNT",account);return id;
    }
    public void review(long event,long actor,UUID id,boolean approved,String identifier,String reason){
        lock(event,actor,"MANAGER","FINANCE");
        var a=db.one("""
                SELECT a.bank_name,a.scope_key,q.uploaded_by FROM bank_qr_asset q JOIN receiving_account a ON a.id=q.account_id
                WHERE q.id=? AND q.event_id=? AND a.active AND a.verified_by IS NOT NULL
                """,id,event);
        if(Objects.equals(a.get("uploaded_by"),actor))throw new AccessDeniedException("An independent QR reviewer is required.");
        reason=Rules.text(reason,300);
        if(approved && !BankService.accountScope((String)a.get("bank_name"),BankService.normalizeIdentifier(identifier)).equals(a.get("scope_key")))
            throw new IllegalArgumentException("The identifier does not match the verified receiving account.");
        var old=db.rows("SELECT * FROM bank_qr_decision WHERE asset_id=?",id);
        if(!old.isEmpty()){
            var d=old.getFirst();
            if(Objects.equals(d.get("reviewer"),actor) && Objects.equals(d.get("approved"),approved) && reason.equals(d.get("reason")))return;
            throw new IllegalArgumentException("Already reviewed.");
        }
        db.update("INSERT INTO bank_qr_decision(asset_id,reviewer,approved,reason) VALUES(?,?,?,?)",id,actor,approved,reason);
        AuditTrail.record(db,event,actor,"BANK_QR_REVIEWED","Destination reviewed","BANK_QR_ASSET",id,approved?"SUCCESS":"REJECTED",null,java.util.Map.of("status",approved?"APPROVED":"REJECTED"),reason);
    }
    public void publish(long event,long actor,UUID id,boolean consent){
        lock(event,actor,"OWNER");PlanEntitlements.event(db,event,"invitations");
        if(!consent)throw new IllegalArgumentException("Explicit publication consent is required.");
        var v=db.one("""
                SELECT ip.version FROM invitation_page ip JOIN invitation_destination dest ON dest.event_id=ip.event_id AND dest.version=ip.version
                JOIN bank_qr_asset q ON q.event_id=ip.event_id AND q.account_id=dest.account_id JOIN bank_qr_decision d ON d.asset_id=q.id AND d.approved
                JOIN receiving_account a ON a.id=q.account_id AND a.active AND a.verified_by IS NOT NULL
                WHERE ip.event_id=? AND ip.published AND q.id=?
                """,event,id);
        db.update("""
                INSERT INTO bank_qr_publication(event_id,version,asset_id,published_by) VALUES(?,?,?,?)
                ON CONFLICT(event_id,version) DO UPDATE SET asset_id=excluded.asset_id,published_by=excluded.published_by,published_at=now()
                """,event,v.get("version"),id,actor);
        weddings.auditTarget(event,actor,"BANK_QR_PUBLISHED","Invitation version "+v.get("version"),"BANK_QR_ASSET",id);
    }
    public void withdraw(long event,long actor){
        lock(event,actor,"OWNER");
        for (var publication:db.rows("DELETE FROM bank_qr_publication WHERE event_id=? RETURNING asset_id,version",event))
            AuditTrail.record(db,event,actor,"BANK_QR_WITHDRAWN","Static QR withdrawn","BANK_QR_ASSET",publication.get("asset_id"),"SUCCESS",java.util.Map.of("version",publication.get("version")),null,null);
    }
    public record Image(String type,byte[] bytes){}
    private Image decrypt(Map<String,Object> row){
        var opened=instructions.qrImage((Long)row.get("event_id"),(Long)row.get("account_id"),(UUID)row.get("id"),(byte[])row.get("content"),(byte[])row.get("nonce"));
        return new Image((String)row.get("media_type"),opened.bytes());
    }
    public Image image(long event,long actor,UUID id){
        access.require(event,actor,"OWNER","MANAGER","FINANCE");
        return decrypt(db.one("SELECT * FROM bank_qr_asset WHERE event_id=? AND id=?",event,id));
    }
    public Image published(long event,int version){
        return decrypt(db.one("""
                SELECT q.* FROM bank_qr_publication p JOIN bank_qr_asset q ON q.id=p.asset_id
                JOIN bank_qr_decision d ON d.asset_id=q.id AND d.approved JOIN receiving_account a ON a.id=q.account_id AND a.active AND a.verified_by IS NOT NULL
                JOIN invitation_page ip ON ip.event_id=p.event_id AND ip.version=p.version AND ip.published
                JOIN invitation_destination dest ON dest.event_id=p.event_id AND dest.version=p.version AND dest.account_id=q.account_id
                WHERE p.event_id=? AND p.version=?
                """,event,version));
    }
}
