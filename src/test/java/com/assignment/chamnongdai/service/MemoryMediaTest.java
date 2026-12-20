package com.assignment.chamnongdai.service;

import com.assignment.chamnongdai.repository.Store;
import java.nio.file.*;
import java.time.LocalDate;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;
import static org.junit.jupiter.api.Assertions.*;

@SpringBootTest
@EnabledIfEnvironmentVariable(named="RUN_DB_TESTS", matches="true")
class MemoryMediaTest {
    private static final Path ROOT = Path.of("target", "memory-integration-" + UUID.randomUUID()).toAbsolutePath();
    @DynamicPropertySource static void storage(DynamicPropertyRegistry registry) {
        registry.add("APP_MEMORY_ROOT", ROOT::toString);
    }
    @Autowired Store db;
    @Autowired AccountService accounts;
    @Autowired WeddingService weddings;
    @Autowired MemoryService memories;
    @Autowired PlatformTransactionManager transactions;

    private long owner() { return accounts.create("Memory fixture", UUID.randomUUID()+"@example.test", "MemoryFixturePassword123!", "CLIENT"); }
    private long event(long owner) { return weddings.create(owner,"Memory ceremony","A","B","Venue",LocalDate.now(),"4000"); }

    @Test void ownerCanUploadReadEditAndRemoveButOtherPeopleAndEventsCannot() throws Exception {
        long owner = owner(), stranger = owner(), event = event(owner), other = event(stranger);
        db.update("INSERT INTO event_member(event_id,user_id,role) VALUES(?,?,'RECEPTION')",event,stranger);
        UUID id = memories.upload(event,owner,"A family moment",MemoryStorageTest.photo());
        var row = db.one("SELECT * FROM event_memory WHERE id=?", id);
        assertEquals(owner, ((Number)row.get("uploaded_by")).longValue());
        assertEquals(event, ((Number)row.get("event_id")).longValue());
        assertArrayEquals(MemoryStorageTest.photo().getBytes(), memories.media(event,owner,id).resource().getContentAsByteArray());
        assertThrows(AccessDeniedException.class, () -> memories.list(event,stranger,1));
        assertThrows(AccessDeniedException.class, () -> memories.media(event,stranger,id));
        assertThrows(AccessDeniedException.class, () -> memories.upload(event,stranger,"No access",MemoryStorageTest.photo()));
        assertThrows(IllegalArgumentException.class, () -> memories.media(other,stranger,id));
        memories.rename(event,owner,id,0,"Updated caption");
        assertEquals("Updated caption", memories.list(event,owner,1).getFirst().get("caption"));
        assertThrows(IllegalArgumentException.class, () -> memories.rename(event,owner,id,0,"Stale change"));
        memories.remove(event,owner,id,1);
        assertTrue(memories.list(event,owner,1).isEmpty());
        assertFalse(Files.exists(ROOT.resolve(row.get("storage_key") + ".bin")));
        assertThrows(IllegalArgumentException.class, () -> memories.media(event,owner,id));
        assertEquals(3, ((Number)db.one("SELECT count(*) AS n FROM audit_log WHERE event_id=? AND action LIKE 'MEMORY_%'",event).get("n")).intValue());
    }

    @Test void rollbackDiscardsNewBlobAndDatabaseMetadataAndRemovalRollbackKeepsFile() throws Exception {
        long owner = owner(), event = event(owner);
        var tx = new TransactionTemplate(transactions);
        UUID id = tx.execute(status -> {
            try {
                UUID uploaded = memories.upload(event,owner,"Rolled back",MemoryStorageTest.photo());
                status.setRollbackOnly(); return uploaded;
            } catch (Exception failure) { throw new RuntimeException(failure); }
        });
        assertFalse(db.exists("SELECT id FROM event_memory WHERE id=?", id));
        UUID kept = memories.upload(event,owner,"Keep after rollback",MemoryStorageTest.photo());
        tx.executeWithoutResult(status -> { memories.remove(event,owner,kept,0); status.setRollbackOnly(); });
        assertTrue(memories.media(event,owner,kept).resource().exists());
        assertEquals(0, ((Number)memories.list(event,owner,1).getFirst().get("version")).intValue());
    }

    @Test void databaseGuardsForeignKeysTypesIdentityAndHistory() throws Exception {
        long owner = owner(), event = event(owner);
        UUID id = memories.upload(event,owner,"Retained metadata",MemoryStorageTest.photo());
        assertThrows(DataIntegrityViolationException.class, () -> db.update("UPDATE event_memory SET byte_size=0,version=version+1 WHERE id=?",id));
        assertThrows(org.springframework.dao.DataAccessException.class, () -> db.update("UPDATE event_memory SET event_id=?,version=version+1 WHERE id=?",event(owner),id));
        assertThrows(org.springframework.dao.DataAccessException.class, () -> db.update("DELETE FROM event_memory WHERE id=?",id));
        assertThrows(DataIntegrityViolationException.class, () -> db.update("""
            INSERT INTO event_memory(id,event_id,uploaded_by,caption,original_filename,storage_key,media_kind,media_type,byte_size)
            VALUES(?,9223372036854775807,?,'Caption','file.png',?,'PHOTO','image/png',10)
            """,UUID.randomUUID(),owner,UUID.randomUUID()));
    }
}
