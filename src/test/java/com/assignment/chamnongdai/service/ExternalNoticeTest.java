package com.assignment.chamnongdai.service;

import com.assignment.chamnongdai.repository.Store;
import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpServer;
import java.io.IOException;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicReference;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.transaction.annotation.Transactional;
import static org.junit.jupiter.api.Assertions.*;

@SpringBootTest
@Transactional
@EnabledIfEnvironmentVariable(named="RUN_DB_TESTS",matches="true")
class ExternalNoticeTest {
    @Autowired Store db;
    @Autowired AccountService accounts;

    private static void respond(HttpExchange request, int code, String value) throws IOException {
        byte[] data=value.getBytes(StandardCharsets.US_ASCII);
        request.sendResponseHeaders(code,data.length);
        try (var out=request.getResponseBody()) { out.write(data); }
    }

    @Test void confirmedSubscriptionsRespectQuietTimeConsentProviderStatusAndIdempotency() throws Exception {
        var server=HttpServer.create(new InetSocketAddress("127.0.0.1",0),0);
        var result=new AtomicReference<>("UNAVAILABLE");
        List<String> calls=new ArrayList<>();
        String grant="a-consented-provider-grant";
        server.createContext("/claim", h -> {
            String body=new String(h.getRequestBody().readAllBytes(),StandardCharsets.US_ASCII);
            boolean permitted="Bearer test-only-relay-secret".equals(h.getRequestHeaders().getFirst("Authorization")) &&
                body.contains("grant="+grant) && body.contains("account=");
            respond(h,permitted ? 200 : 403,permitted ? "opaque-alias-"+(body.contains("SMS")?"sms":"telegram") : "");
        });
        server.createContext("/deliver", h -> {
            String body=new String(h.getRequestBody().readAllBytes(),StandardCharsets.US_ASCII);
            calls.add(body);
            respond(h,result.get().equals("UNAVAILABLE") ? 503 : 200,result.get());
        });
        server.start();
        try {
            var relay=new NoticeRelay("http://127.0.0.1:"+server.getAddress().getPort(),"test-only-relay-secret","SMS,TELEGRAM","test");
            var service=new ExternalNotices(db,relay);
            long user=accounts.create("Notices",UUID.randomUUID()+"@example.test","SecureNotice123!","CLIENT");
            long other=accounts.create("Other",UUID.randomUUID()+"@example.test","SecureNotice123!","CLIENT");
            assertThrows(IllegalArgumentException.class,()->service.subscribe(user,"SMS",grant,false));
            assertThrows(IllegalArgumentException.class,()->service.subscribe(user,"SMS","unconfirmed-provider-grant",true));
            assertTrue(service.subscriptions(user).isEmpty());
            service.subscribe(user,"SMS",grant,true);
            long notice=db.insert("INSERT INTO user_notice(recipient,message,source_key) VALUES(?,'Private amount and guest','relay-fixture')",user);
            UUID subscription=(UUID)service.subscriptions(user).getFirst().get("id");
            assertThrows(IllegalArgumentException.class,()->service.revoke(other,subscription));
            assertTrue(service.recent(other).isEmpty());
            db.update("""
                INSERT INTO notice_preference(user_id,email_enabled,quiet_start,quiet_end)
                SELECT ?,false,(clock.t-interval '5 minutes')::time,(clock.t+interval '5 minutes')::time
                FROM (SELECT (now() AT TIME ZONE notice_display_value(?,NULL,'timezone'))::time AS t) clock
                """,user,user);
            service.deliverNext();
            assertTrue(calls.isEmpty());
            db.update("UPDATE notice_preference SET quiet_start=NULL,quiet_end=NULL WHERE user_id=?",user);
            for (String status : List.of("UNAVAILABLE","PENDING","DELIVERED")) {
                result.set(status);
                db.update("UPDATE external_notice_delivery SET next_attempt=now() WHERE notice_id=?",notice);
                service.deliverNext();
                assertEquals(status,service.recent(user).getFirst().get("status"));
            }
            assertEquals(3,calls.size());
            assertEquals(1,calls.stream().distinct().count());
            assertTrue(calls.getFirst().contains("template=INBOX_NOTICE"));
            assertFalse(calls.getFirst().contains("Private"));
            service.deliverNext();
            assertEquals(3,calls.size());
            service.revoke(user,subscription);
            service.subscribe(user,"TELEGRAM",grant,true);
            long second=db.insert("INSERT INTO user_notice(recipient,message,source_key) VALUES(?,'Sensitive','relay-follow-up')",user);
            result.set("FAILED");
            service.deliverNext();
            assertEquals("FAILED",db.one("SELECT status FROM external_notice_delivery WHERE notice_id=?",second).get("status"));
            assertTrue(calls.getLast().contains("channel=TELEGRAM"));
            long third=db.insert("INSERT INTO user_notice(recipient,message,source_key) VALUES(?,'Private','relay-cancel')",user);
            service.revoke(user,(UUID)service.subscriptions(user).getFirst().get("id"));
            service.deliverNext();
            assertEquals("DISABLED",db.one("SELECT status FROM external_notice_delivery WHERE notice_id=?",third).get("status"));
            assertEquals(4,calls.size());
        } finally {
            server.stop(0);
        }
    }
}
