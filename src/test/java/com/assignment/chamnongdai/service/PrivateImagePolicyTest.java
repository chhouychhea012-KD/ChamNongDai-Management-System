package com.assignment.chamnongdai.service;

import com.assignment.chamnongdai.repository.Store;
import com.assignment.chamnongdai.security.Access;
import java.awt.image.BufferedImage;
import java.io.ByteArrayOutputStream;
import java.time.LocalDate;
import java.util.UUID;
import javax.imageio.ImageIO;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.transaction.annotation.Transactional;
import static org.junit.jupiter.api.Assertions.*;

@SpringBootTest
@Transactional
@EnabledIfEnvironmentVariable(named="RUN_DB_TESTS",matches="true")
class PrivateImagePolicyTest {
    @Autowired Store db;
    @Autowired Access access;
    @Autowired AccountService accounts;
    @Autowired WeddingService weddings;

    private boolean purge(UUID image, int days) {
        return Boolean.TRUE.equals(db.one("SELECT purge_removed_private_image(?,?,?) AS purged",
            image, days, "approved-fixture-policy").get("purged"));
    }

    @Test void removedMediaObeysTypeCountAndHoldingPeriodWhileFinancialEvidenceIsRetained() throws Exception {
        long owner = accounts.create("Image policy", UUID.randomUUID()+"@example.test", "PrivatePolicy123!", "CLIENT");
        long event = weddings.create(owner,"Media retention","A","B","Venue",LocalDate.now(),"4000");
        var images = new PrivateImageService(access, db, weddings, 1, 4096, "image/png");
        var buffer = new ByteArrayOutputStream();
        ImageIO.write(new BufferedImage(5,5,BufferedImage.TYPE_INT_RGB), "png", buffer);
        var png = new MockMultipartFile("file","profile.png","image/png",buffer.toByteArray());
        var jpeg = new MockMultipartFile("file","profile.jpg","image/jpeg",new byte[]{1});
        assertThrows(IllegalArgumentException.class, () -> images.upload(event, owner, "PROFILE",event,"Portrait",jpeg));
        UUID image = images.upload(event, owner, "PROFILE",event,"Portrait",png);
        assertThrows(IllegalArgumentException.class, () -> images.upload(event, owner, "PROFILE",event,"Extra",png));
        assertFalse(purge(image,0));
        images.remove(event,owner,"PROFILE",event,image);
        assertFalse(purge(image,7));
        db.update("UPDATE wedding SET cover_image=? WHERE id=?",image,event);
        assertFalse(purge(image,0));
        db.update("UPDATE wedding SET cover_image=NULL WHERE id=?",event);
        UUID financial = UUID.randomUUID();
        db.update("""
            INSERT INTO private_image(id,event_id,kind,target_id,caption,uploaded_by,media_type,width,height,content,sha256,removed_at)
            SELECT ?,event_id,'PAYMENT',target_id,caption,uploaded_by,media_type,width,height,content,sha256,removed_at
            FROM private_image WHERE id=?
            """,financial,image);
        assertFalse(purge(financial,0));
        assertTrue(purge(image,0));
        assertFalse(purge(image,0));
        assertTrue(db.exists("SELECT image_id FROM private_image_purge WHERE image_id=? AND policy_version=?", image, "approved-fixture-policy"));
    }
}
