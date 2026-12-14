package com.assignment.chamnongdai.service;

import java.nio.file.Files;
import java.nio.file.Path;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.springframework.mock.env.MockEnvironment;
import static org.junit.jupiter.api.Assertions.*;

class InvitationMailTest {
    @TempDir Path inbox;
    @Test void accountLinksAndInvitationPreviewsUseTheChosenKhmerCopy() throws Exception {
        var env=new MockEnvironment().withProperty("APP_DEV_MAIL_DIR",inbox.toString()).withProperty("server.address","127.0.0.1");
        env.setActiveProfiles("demo");
        var mail=new AccountMail(env);
        String token="K".repeat(43);
        mail.sendGuestInvitation("guest@example.test",token,false,"km");
        mail.send("account@example.test","VERIFY",token,"km");
        try (var paths=Files.list(inbox)) {
            var messages=paths.map(path->{try{return Files.readString(path);}catch(java.io.IOException e){throw new java.io.UncheckedIOException(e);}}).toList();
            assertTrue(messages.stream().anyMatch(m->m.contains(AccountMail.invitationCopy(false,"km").subject()) && m.contains("/invite/"+token)));
            assertTrue(messages.stream().anyMatch(m->m.contains("ផ្ទៀងផ្ទាត់អ៊ីមែល") && m.contains("/verify-email?token="+token)));
        }
    }
    @Test void privateLocalMailboxReceivesGuestLinkAndProductionRemainsDisabled() throws Exception {
        var env=new MockEnvironment().withProperty("APP_DEV_MAIL_DIR",inbox.toAbsolutePath().toString())
                .withProperty("server.address","127.0.0.1").withProperty("server.port","9117");
        env.setActiveProfiles("prod");
        var mail=new AccountMail(env);
        String token="a".repeat(43);
        assertFalse(mail.available());
        assertThrows(IllegalArgumentException.class,()->mail.sendGuestInvitation("guest@example.test",token,true));
        env.setActiveProfiles("demo");
        mail.sendGuestInvitation("guest@example.test",token,true);
        try(var files=Files.list(inbox)) {
            String body=Files.readString(files.findFirst().orElseThrow());
            assertTrue(body.contains("Purpose: REMINDER"));assertTrue(body.contains("/invite/"+token));
        }
    }
}
