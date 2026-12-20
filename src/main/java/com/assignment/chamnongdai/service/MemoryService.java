package com.assignment.chamnongdai.service;

import com.assignment.chamnongdai.repository.Store;
import com.assignment.chamnongdai.security.Access;
import java.io.IOException;
import java.util.*;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.core.io.Resource;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;
import org.springframework.web.multipart.MultipartFile;

@Service
@Transactional
public class MemoryService {
    private static final Logger LOG = LoggerFactory.getLogger(MemoryService.class);
    private final Store db;
    private final Access access;
    private final WeddingService weddings;
    private final MemoryStorage storage;
    private final int countLimit;
    private final long eventBytes;
    public MemoryService(Store db, Access access, WeddingService weddings, MemoryStorage storage,
                         @Value("${APP_MEMORY_EVENT_COUNT:100}") int countLimit,
                         @Value("${APP_MEMORY_EVENT_BYTES:524288000}") long eventBytes) {
        if (countLimit < 1 || countLimit > 1000 || eventBytes < 1)
            throw new IllegalArgumentException("Invalid event memory quota.");
        this.db = db; this.access = access; this.weddings = weddings; this.storage = storage;
        this.countLimit = countLimit; this.eventBytes = eventBytes;
    }

    @Transactional(readOnly = true)
    public List<Map<String,Object>> list(long event, long actor, int page) {
        access.require(event, actor, "OWNER");
        if (page < 1 || page > 100000) throw new IllegalArgumentException("Invalid memory page.");
        return db.rows("""
            SELECT id,caption,original_filename,media_kind,media_type,byte_size,created_at,version
            FROM event_memory WHERE event_id=? AND removed_at IS NULL
            ORDER BY created_at DESC,id LIMIT 25 OFFSET ?
            """, event, (page - 1) * 24);
    }

    private void cleanup(UUID key) {
        try { storage.discard(key); }
        catch (IOException failure) { LOG.warn("Private memory blob cleanup needs an operator retry for key {}", key); }
    }

    @Transactional(rollbackFor = IOException.class)
    public UUID upload(long event, long actor, String caption, MultipartFile file) throws IOException {
        weddings.lock(event, actor, "OWNER");
        String title = Rules.text(caption, 160);
        var quota = db.one("SELECT count(*) AS n,coalesce(sum(byte_size),0) AS bytes FROM event_memory WHERE event_id=? AND removed_at IS NULL", event);
        if (((Number)quota.get("n")).longValue() >= countLimit)
            throw new IllegalArgumentException("This event has reached its memory count limit.");
        long used = ((Number)quota.get("bytes")).longValue();
        if (file.getSize() > eventBytes - used)
            throw new IllegalArgumentException("This event has reached its memory storage limit.");
        var saved = storage.save(file);
        TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
            @Override public void afterCompletion(int status) { if (status != STATUS_COMMITTED) cleanup(saved.key()); }
        });
        if (saved.size() > eventBytes - used)
            throw new IllegalArgumentException("This event has reached its memory storage limit.");
        UUID id = UUID.randomUUID();
        db.update("""
            INSERT INTO event_memory(id,event_id,uploaded_by,caption,original_filename,storage_key,media_kind,media_type,byte_size)
            VALUES(?,?,?,?,?,?,?,?,?)
            """, id, event, actor, title, saved.name(), saved.key(), saved.kind(), saved.type(), saved.size());
        weddings.auditTarget(event, actor, "MEMORY_UPLOADED", "Private ceremony memory", "EVENT_MEMORY", id);
        return id;
    }

    public void rename(long event, long actor, UUID id, int version, String caption) {
        weddings.lock(event, actor, "OWNER");
        if (db.update("UPDATE event_memory SET caption=?,version=version+1 WHERE event_id=? AND id=? AND version=? AND removed_at IS NULL",
                Rules.text(caption, 160), event, id, version) != 1)
            throw new IllegalArgumentException("This memory changed or is unavailable. Refresh the page and try again.");
        weddings.auditTarget(event, actor, "MEMORY_CAPTION_UPDATED", "Private memory caption updated", "EVENT_MEMORY", id);
    }

    public void remove(long event, long actor, UUID id, int version) {
        weddings.lock(event, actor, "OWNER");
        var row = db.one("SELECT storage_key FROM event_memory WHERE event_id=? AND id=? AND version=? AND removed_at IS NULL", event, id, version);
        if (db.update("UPDATE event_memory SET removed_at=now(),version=version+1 WHERE event_id=? AND id=? AND version=? AND removed_at IS NULL", event, id, version) != 1)
            throw new IllegalArgumentException("This memory changed or is unavailable. Refresh the page and try again.");
        UUID key = (UUID)row.get("storage_key");
        TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
            @Override public void afterCommit() { cleanup(key); }
        });
        weddings.auditTarget(event, actor, "MEMORY_REMOVED", "Private memory removed", "EVENT_MEMORY", id);
    }

    public record Media(Resource resource, String type, String filename) {}
    @Transactional(readOnly = true)
    public Media media(long event, long actor, UUID id) throws IOException {
        access.require(event, actor, "OWNER");
        var row = db.one("SELECT storage_key,media_type,original_filename,byte_size FROM event_memory WHERE event_id=? AND id=? AND removed_at IS NULL", event, id);
        return new Media(storage.read((UUID)row.get("storage_key"), ((Number)row.get("byte_size")).longValue()),
            (String)row.get("media_type"), (String)row.get("original_filename"));
    }
    public long fileLimit() { return storage.limit(); }
}
