package com.assignment.chamnongdai.service;

import java.io.*;
import java.nio.charset.StandardCharsets;
import java.nio.file.*;
import java.nio.file.attribute.BasicFileAttributes;
import java.time.*;
import java.util.*;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

/** Reads an operator-generated receipt; the web process never accesses the encrypted archive. */
@Component
public class BackupStatus {
    public record Report(String state,Instant completedAt,Long ageHours) {}
    private static final int LIMIT=4096;
    private final String source;
    private final String maximumHours;
    private final Clock clock;
    @Autowired
    public BackupStatus(@Value("${APP_BACKUP_STATUS_PATH:}") String source,
                        @Value("${APP_BACKUP_MAX_AGE_HOURS:24}") String maximumHours) {
        this(source,maximumHours,Clock.systemUTC());
    }
    BackupStatus(String source,String maximumHours,Clock clock) {
        this.source=source;this.maximumHours=maximumHours;this.clock=clock;
    }
    public Report inspect() {
        if(source==null || source.isBlank())return empty("unconfigured");
        try {
            var threshold=Duration.ofHours(Long.parseLong(maximumHours));
            if(threshold.isZero() || threshold.isNegative())return empty("invalid");
            Path path=Path.of(source);
            var attrs=Files.readAttributes(path,BasicFileAttributes.class,LinkOption.NOFOLLOW_LINKS);
            if(!attrs.isRegularFile() || attrs.size()>LIMIT)return empty("invalid");
            byte[] bytes;
            try(var stream=Files.newInputStream(path,LinkOption.NOFOLLOW_LINKS)) {bytes=stream.readNBytes(LIMIT+1);}
            if(bytes.length>LIMIT)return empty("invalid");
            String content=new String(bytes,StandardCharsets.UTF_8);
            if(content.startsWith("\uFEFF"))content=content.substring(1);
            var values=new HashMap<String,String>();
            for(String line:content.lines().toList()) {
                if(line.isBlank() || line.stripLeading().startsWith("#"))continue;
                var parts=line.split("=",2);
                if(parts.length!=2 || values.putIfAbsent(parts[0].strip(),parts[1].strip())!=null)return empty("invalid");
            }
            if(!values.keySet().equals(Set.of("completed_at","sha256")) || !values.get("sha256").matches("[0-9a-fA-F]{64}"))
                return empty("invalid");
            var stamp=OffsetDateTime.parse(values.get("completed_at"));
            if(!stamp.getOffset().equals(ZoneOffset.UTC))return empty("invalid");
            var age=Duration.between(stamp.toInstant(),clock.instant());
            if(age.isNegative())return empty("invalid");
            return new Report(age.compareTo(threshold)>0?"stale":"current",stamp.toInstant(),age.toHours());
        } catch(NoSuchFileException missing) {
            return empty("missing");
        } catch(IOException | SecurityException unreadable) {
            return empty("unavailable");
        } catch(IllegalArgumentException | DateTimeException | ArithmeticException malformed) {
            return empty("invalid");
        }
    }
    private Report empty(String state){return new Report(state,null,null);}
}
