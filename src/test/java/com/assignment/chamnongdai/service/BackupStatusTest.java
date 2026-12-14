package com.assignment.chamnongdai.service;

import java.nio.file.*;
import java.time.*;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import static org.junit.jupiter.api.Assertions.*;

class BackupStatusTest {
    @TempDir Path directory;
    private final Instant now=Instant.parse("2026-12-12T09:20:00Z");
    private final Clock clock=Clock.fixed(now,ZoneOffset.UTC);
    private BackupStatus reader(Path path){return new BackupStatus(path.toString(),"24",clock);}
    private String receipt(Instant time){return "completed_at="+time+"\nsha256="+"aB".repeat(32)+"\n";}

    @Test void reportsCurrentStaleMissingAndUnconfigured() throws Exception {
        Path path=directory.resolve("status.properties");
        var reader=reader(path);
        assertEquals("unconfigured",new BackupStatus("","24",clock).inspect().state());
        assertEquals("missing",reader.inspect().state());
        Files.writeString(path,"\uFEFF"+receipt(now.minus(Duration.ofHours(24))));
        assertEquals("current",reader.inspect().state());assertEquals(24L,reader.inspect().ageHours());
        Files.writeString(path,receipt(now.minus(Duration.ofHours(25))));
        var result=reader.inspect();
        assertEquals("stale",result.state());assertEquals(25L,result.ageHours());
        assertEquals(now.minus(Duration.ofHours(25)),result.completedAt());
    }
    @Test void rejectsInvalidMetadataWithoutDisclosingItsContents() throws Exception {
        Path path=directory.resolve("status.properties");
        for(String value:new String[]{"",receipt(now)+"sha256="+"b".repeat(64),receipt(now).replace("aB","zz"),
                receipt(now).replace("09:20:00Z","16:20:00+07:00"),receipt(now.plusSeconds(1)),
                receipt(now)+"#".repeat(4096),receipt(now)+"unexpected=private",receipt(now).replace("2026","invalid")}) {
            Files.writeString(path,value);
            var report=reader(path).inspect();assertEquals("invalid",report.state());assertNull(report.completedAt());assertNull(report.ageHours());
        }
        assertEquals("invalid",reader(directory).inspect().state());
        assertEquals("invalid",new BackupStatus(path.toString(),"-1",clock).inspect().state());
    }
}
