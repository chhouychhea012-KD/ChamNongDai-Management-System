package com.assignment.chamnongdai.service;

import com.assignment.chamnongdai.repository.Store;
import com.assignment.chamnongdai.security.Access;
import java.awt.image.BufferedImage;
import java.io.*;
import java.security.*;
import java.util.*;
import javax.imageio.*;
import javax.imageio.stream.MemoryCacheImageInputStream;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.multipart.MultipartFile;

@Service
@Transactional
public class PrivateImageService {
    private static final int MAX_BYTES=3*1024*1024;
    private final Access access;
    private final Store db;
    private final WeddingService weddings;
    private final int countLimit;
    private final int byteLimit;
    private final Set<String> allowedMediaTypes;
    public PrivateImageService(Access access,Store db,WeddingService weddings,
            @org.springframework.beans.factory.annotation.Value("${APP_PRIVATE_IMAGE_COUNT:10}") int countLimit,
            @org.springframework.beans.factory.annotation.Value("${APP_PRIVATE_IMAGE_BYTES:3145728}") int byteLimit,
            @org.springframework.beans.factory.annotation.Value("${APP_PRIVATE_IMAGE_TYPES:image/png,image/jpeg}") String types) {
        if (countLimit<1 || countLimit>10 || byteLimit<1 || byteLimit>MAX_BYTES)
            throw new IllegalArgumentException("Private image limits exceed the supported storage policy.");
        this.access=access; this.db=db; this.weddings=weddings;
        allowedMediaTypes = Set.copyOf(Arrays.stream(types.split(",", -1)).map(String::strip).toList());
        if (!Set.of("image/png", "image/jpeg").containsAll(allowedMediaTypes))
            throw new IllegalArgumentException("Private images support only PNG and JPEG media types.");
        this.countLimit=countLimit; this.byteLimit=byteLimit;
    }

    private void scope(long event,long actor,String kind,long target,boolean write) {
        String role=access.eventRole(event,actor);
        if(write) {
            var wedding=weddings.lock(event,actor,role);
            weddings.state(wedding,"DRAFT","PREPARING","READY","ACTIVE","RECONCILING");
        }
        boolean manager=Set.of("OWNER","MANAGER").contains(role);
        boolean finance=manager || role.equals("FINANCE");
        boolean allowed=switch(kind) {
            case "PROFILE" -> manager && event==target;
            case "QUOTE" -> finance && db.exists("SELECT id FROM vendor_quote WHERE id=? AND event_id=?",target,event);
            case "EXPENSE" -> finance && db.exists("SELECT id FROM plan_expense WHERE id=? AND event_id=?",target,event);
            case "ITEM" -> finance && db.exists("SELECT id FROM gift_item WHERE id=? AND event_id=?",target,event);
            case "PAYMENT" -> finance && db.exists("SELECT id FROM payment WHERE id=? AND event_id=?",target,event);
            case "VARIANCE" -> (finance || role.equals("CASHIER")) && db.exists("""
                    SELECT c.id FROM shift_count c JOIN cashier_shift s ON s.event_id=c.event_id AND s.id=c.shift_id
                    WHERE c.event_id=? AND c.id=? AND (c.actual_usd<>c.expected_usd OR c.actual_khr<>c.expected_khr)
                    AND (? OR c.counted_by=? OR s.user_id=?)
                    """,event,target,finance,actor,actor) && (!write || pendingVariance(event,target));
            case "TASK" -> db.exists("SELECT id FROM plan_task WHERE id=? AND event_id=? AND (? OR assignee=?)",target,event,manager,actor);
            default -> false;
        };
        if(!allowed) throw new AccessDeniedException("Private image access denied");
    }
    public boolean acceptsImages(long event, long actor, String kind, long target) {
        scope(event, actor, kind, target, false);
        return !"VARIANCE".equals(kind) || pendingVariance(event, target);
    }

    private boolean pendingVariance(long event, long count) {
        return db.exists("""
                SELECT c.id FROM shift_count c JOIN cashier_shift s ON s.event_id=c.event_id AND s.id=c.shift_id
                WHERE c.event_id=? AND c.id=? AND s.status='REVIEW' AND NOT s.recount_requested
                  AND NOT EXISTS (SELECT 1 FROM shift_count later WHERE later.shift_id=c.shift_id AND later.id>c.id)
                """, event, count);
    }

    public List<Map<String,Object>> list(long event,long actor,String kind,long target) {
        scope(event,actor,kind,target,false);
        return db.rows("""
            SELECT i.id,i.caption,i.width,i.height,i.created_at,
                (EXISTS(SELECT 1 FROM adjustment a WHERE a.evidence_image=i.id) OR (i.kind='PAYMENT' AND EXISTS(
                    SELECT 1 FROM payment p WHERE p.id=i.target_id AND p.event_id=i.event_id AND p.status<>'PENDING'))) AS retained
            FROM private_image i WHERE i.event_id=? AND i.kind=? AND i.target_id=? AND i.removed_at IS NULL
            ORDER BY created_at,id
            """,event,kind,target);
    }
    public record Upload(byte[] bytes,String type,int width,int height) {}
    private static String expectedFormat(MultipartFile file) {
        String name = file.getOriginalFilename();
        if (name == null || name.isBlank() || name.lastIndexOf('.') < 1 || name.length() > 255
                || name.indexOf('/') >= 0 || name.indexOf('\\') >= 0 || name.indexOf(':') >= 0
                || name.chars().anyMatch(Character::isISOControl)) {
            throw new IllegalArgumentException("Choose a JPEG or PNG file with a plain filename");
        }
        String extension = name.substring(name.lastIndexOf('.') + 1).toLowerCase(Locale.ROOT);
        String format = switch (extension) {
            case "png" -> "png";
            case "jpeg", "jpg" -> "jpeg";
            default -> throw new IllegalArgumentException("Choose a valid JPEG or PNG");
        };
        String type = file.getContentType();
        if (type != null && !type.equalsIgnoreCase("application/octet-stream")
                && !type.equalsIgnoreCase("image/" + format)) {
            throw new IllegalArgumentException("The image type must match the filename");
        }
        return format;
    }

    static Upload decode(MultipartFile file) throws IOException {
        if(file.isEmpty() || file.getSize()>MAX_BYTES) throw new IllegalArgumentException("Choose a JPEG or PNG up to 3 MB");
        String expected = expectedFormat(file);
        try(var input=file.getInputStream(); var stream=new MemoryCacheImageInputStream(input)) {
            var decoders=ImageIO.getImageReaders(stream);
            if(!decoders.hasNext()) throw new IllegalArgumentException("Choose a valid JPEG or PNG");
            ImageReader reader=decoders.next();
            try {
                String format=Rules.choice(reader.getFormatName().toLowerCase(Locale.ROOT),"jpeg","png");
                if (!format.equals(expected)) throw new IllegalArgumentException("The image type must match the filename");
                reader.setInput(stream,true,true);
                int width=reader.getWidth(0),height=reader.getHeight(0);
                if(width<1||height<1||width>4096||height>4096||(long)width*height>6_000_000)
                    throw new IllegalArgumentException("Image dimensions exceed the allowed size");
                BufferedImage pixels=reader.read(0);
                var output=new ByteArrayOutputStream();
                if(!ImageIO.write(pixels,format,output) || output.size()>MAX_BYTES) throw new IllegalArgumentException("Optimized image exceeds the size limit");
                return new Upload(output.toByteArray(),"image/"+format,width,height);
            } finally { reader.dispose(); }
        } catch(javax.imageio.IIOException ex){ throw new IllegalArgumentException("Could not decode the image"); }
    }
    public UUID upload(long event,long actor,String kind,long target,String caption,MultipartFile file) throws IOException {
        return upload(event,actor,kind,target,caption,file,null);
    }
    public UUID upload(long event,long actor,String kind,long target,String caption,MultipartFile file,String redactions) throws IOException {
        scope(event,actor,kind,target,true);
        if("QUOTE".equals(kind) || "EXPENSE".equals(kind)) PlanEntitlements.event(db,event,"planning");
        if(((Number)db.one("SELECT count(*) AS n FROM private_image WHERE event_id=? AND kind=? AND target_id=? AND removed_at IS NULL",
            event,kind,target).get("n")).longValue()>=countLimit) throw new IllegalArgumentException("This record has reached its image limit.");
        if (file.getSize()>byteLimit) throw new IllegalArgumentException("Image exceeds the configured byte limit.");
        if (!allowedMediaTypes.contains("image/" + expectedFormat(file)))
            throw new IllegalArgumentException("This image format is disabled by the storage policy.");
        var image=decode(file);
        if("PAYMENT".equals(kind))image=EvidenceRedaction.apply(image,redactions);
        if (image.bytes().length>byteLimit) throw new IllegalArgumentException("Image exceeds the configured byte limit.");
        UUID id=UUID.randomUUID();
        String hash;
        try { hash=HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(image.bytes)); }
        catch(NoSuchAlgorithmException ex) {throw new IllegalStateException(ex);}
        db.update("""
            INSERT INTO private_image(id,event_id,kind,target_id,caption,uploaded_by,media_type,width,height,content,sha256)
            VALUES(?,?,?,?,?,?,?,?,?,?,?)
            """,id,event,kind,target,Rules.text(caption,160),actor,image.type,image.width,image.height,image.bytes,hash);
        weddings.auditTarget(event,actor,"PRIVATE_IMAGE_ADDED",kind+" "+target,"PRIVATE_IMAGE",id);
        return id;
    }
    public Map<String,Object> download(long event,long actor,UUID id) {
        var ref=db.one("SELECT kind,target_id FROM private_image WHERE event_id=? AND id=? AND removed_at IS NULL",event,id);
        scope(event,actor,(String)ref.get("kind"),((Number)ref.get("target_id")).longValue(),false);
        return db.one("SELECT content,media_type FROM private_image WHERE event_id=? AND id=? AND removed_at IS NULL",event,id);
    }
    public void remove(long event,long actor,String kind,long target,UUID id) {
        scope(event,actor,kind,target,true);
        if("PAYMENT".equals(kind) && db.exists("SELECT id FROM payment WHERE id=? AND event_id=? AND status<>'PENDING'",target,event))
            throw new IllegalArgumentException("Payment evidence is retained after a decision.");
        if("PAYMENT".equals(kind) && db.exists("SELECT id FROM adjustment WHERE event_id=? AND payment_id=? AND evidence_image=?",event,target,id))
            throw new IllegalArgumentException("This attachment is retained with its adjustment request.");
        if ("VARIANCE".equals(kind)) throw new AccessDeniedException("Variance evidence is retained");
        if(db.update("""
            UPDATE private_image SET removed_at=now() WHERE event_id=? AND kind=? AND target_id=? AND id=? AND removed_at IS NULL
            """,event,kind,target,id)!=1) throw new IllegalArgumentException("Image unavailable");
        if ("PROFILE".equals(kind))
            db.update("UPDATE wedding SET cover_image=NULL WHERE id=? AND cover_image=?",event,id);
        weddings.auditTarget(event,actor,"PRIVATE_IMAGE_REMOVED",kind+" "+target,"PRIVATE_IMAGE",id);
    }
}
