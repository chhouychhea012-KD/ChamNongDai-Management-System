package com.assignment.chamnongdai.service;

import com.assignment.chamnongdai.repository.Store;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.LinkedHashSet;
import java.util.Set;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.dao.DataAccessException;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;

@Service
public class OperationsHealth {
    private static final Logger LOG=LoggerFactory.getLogger(OperationsHealth.class);
    private final Store db;
    private final BackupStatus backup;
    private final long minimumBytes;
    private Set<String> previous=Set.of();

    public OperationsHealth(Store db,BackupStatus backup,@Value("${APP_MIN_FREE_BYTES:268435456}") long minimumBytes) {
        if (minimumBytes<0) throw new IllegalArgumentException("Free disk threshold must be nonnegative.");
        this.db=db; this.backup=backup; this.minimumBytes=minimumBytes;
    }

    public Set<String> alerts() {
        var alerts=new LinkedHashSet<String>();
        try {
            var workers=db.one("""
                SELECT EXISTS(SELECT 1 FROM notice_delivery WHERE status='DEAD_LETTER' OR
                    (status IN ('UNAVAILABLE','RETRY_WAIT','QUEUED') AND next_attempt<now()-interval '1 hour')) AS mail,
                    EXISTS(SELECT 1 FROM notice_outbox WHERE delivered_at IS NULL AND created_at<now()-interval '15 minutes') AS inbox,
                    EXISTS(SELECT 1 FROM report_export_job WHERE status='RUNNING' AND lease_until<now()-interval '15 minutes') AS exports
                """);
            workers.forEach((code,active)->{if (Boolean.TRUE.equals(active)) alerts.add(code);});
        } catch (DataAccessException e) {
            alerts.add("database");
        }
        if (!"current".equals(backup.inspect().state())) alerts.add("backup");
        try {
            if (Files.getFileStore(Path.of(System.getProperty("java.io.tmpdir"))).getUsableSpace()<minimumBytes) alerts.add("disk");
        } catch (IOException e) { alerts.add("disk"); }
        return Set.copyOf(alerts);
    }

    @Scheduled(initialDelayString="${app.health.poll-ms:60000}",fixedDelayString="${app.health.poll-ms:60000}")
    public synchronized void poll() {
        var active=alerts();
        for (String code:active) if (!previous.contains(code)) LOG.warn("event=operations_health component={} state=alert",code);
        for (String code:previous) if (!active.contains(code)) LOG.info("event=operations_health component={} state=recovered",code);
        previous=active;
    }
}
