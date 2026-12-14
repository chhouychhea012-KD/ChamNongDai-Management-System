package com.assignment.chamnongdai.service;

import com.assignment.chamnongdai.repository.Store;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.security.access.AccessDeniedException;
import static org.junit.jupiter.api.Assertions.*;

@SpringBootTest
@EnabledIfEnvironmentVariable(named="RUN_DB_TESTS",matches="true")
class PlatformWorkflowTest {
    @Autowired AccountService accounts;
    @Autowired IdentityService identity;
    @Autowired PlatformService platform;
    @Autowired WeddingService weddings;
    @Autowired Store db;
    @Autowired org.springframework.security.crypto.password.PasswordEncoder encoder;
    private long account(String role) {
        return accounts.create("Test account",UUID.randomUUID()+"@example.test","LocalTestPassword123!",role);
    }
    @Test void ownerPublishesPolicyAndClientMustAcceptCurrentVersion() {
        long admin=account("ADMIN"), owner=account("SUPER_ADMIN");
        long doc=platform.draft(admin,"terms","km","Test terms","Approved synthetic content");
        assertThrows(AccessDeniedException.class,()->platform.publish(admin,doc));
        platform.publish(owner,doc);
        assertEquals(doc,platform.published("terms","km").get("id"));
        String address=UUID.randomUUID()+"@example.test";
        assertThrows(IllegalArgumentException.class,()->identity.register("Client",address,"","LocalTestPassword123!","LocalTestPassword123!","km",null));
        long client=identity.register("Client",address,"","LocalTestPassword123!","LocalTestPassword123!","km",doc);
        assertTrue(db.exists("SELECT user_id FROM policy_acceptance WHERE content_id=? AND user_id=?",doc,client));
        assertThrows(AccessDeniedException.class,()->platform.tickets(client,"",1));
    }
    @Test void passwordResetRevokesSessionsAndTokenHasSingleUse() {
        long client=account("CLIENT");
        UUID session=UUID.randomUUID();
        db.update("INSERT INTO account_session(session_key,user_id) VALUES(?,?)",session,client);
        String token=java.util.Base64.getUrlEncoder().withoutPadding().encodeToString(UUID.randomUUID().toString().substring(0,32).getBytes());
        db.insert("INSERT INTO account_token(user_id,purpose,digest,expires_at) VALUES(?,'RESET',?,now()+interval '1 minute')",client,IdentityService.digest(token));
        String expired = java.util.Base64.getUrlEncoder().withoutPadding().encodeToString(UUID.randomUUID().toString().substring(0,32).getBytes());
        db.insert("INSERT INTO account_token(user_id,purpose,digest,expires_at) VALUES(?,'RESET',?,now()-interval '1 second')",client,IdentityService.digest(expired));
        assertThrows(IllegalArgumentException.class,()->identity.consume(expired,false,"RejectedSecret123!","RejectedSecret123!"));
        assertTrue(db.exists("SELECT session_key FROM account_session WHERE session_key=? AND revoked_at IS NULL",session));
        identity.consume(token,false,"ReplacementSecret123!","ReplacementSecret123!");
        assertTrue(db.exists("SELECT session_key FROM account_session WHERE session_key=? AND revoked_at IS NOT NULL",session));
        assertThrows(IllegalArgumentException.class,()->identity.consume(token,false,"ReplacementSecret123!","ReplacementSecret123!"));
    }
    @Test void triageAndReplacePlan() {
        long admin=account("ADMIN"),owner=account("SUPER_ADMIN");
        String subject="Question "+UUID.randomUUID();
        platform.contact("Visitor","visitor@example.test",subject,"Test request");
        long ticket=((Number)db.one("SELECT id FROM support_ticket WHERE subject=?",subject).get("id")).longValue();
        platform.triage(admin,ticket,"RESOLVED","Checked",true);
        assertEquals(admin,platform.ticket(admin,ticket).get("assigned_to"));
        assertEquals(1,platform.notes(admin,ticket).size());
        assertThrows(AccessDeniedException.class,()->platform.plan(admin,"PRO","10","USD","MONTH","Test",1,3,2,4));
        platform.plan(owner,"PRO","10","USD","MONTH",subject,1,3,2,4);
        long plan=((Number)db.one("SELECT id FROM plan_version WHERE details=?",subject).get("id")).longValue();
        platform.publishPlan(owner,plan,false);
        assertTrue(platform.publicPlans().stream().anyMatch(p->p.get("id").equals(plan)));
        platform.publishPlan(owner,plan,true);
        assertFalse(platform.publicPlans().stream().anyMatch(p->p.get("id").equals(plan)));
    }
    @Test void localMailConfirmsNewAddressAndClosureRetainsAccount(@org.junit.jupiter.api.io.TempDir java.nio.file.Path temp) throws Exception {
        var env=new org.springframework.mock.env.MockEnvironment().withProperty("server.address","127.0.0.1").withProperty("APP_DEV_MAIL_DIR",temp.toString());
        env.setActiveProfiles("demo");
        var mail=new AccountMail(env);
        assertTrue(mail.available());
        long client=account("CLIENT");
        String next=UUID.randomUUID()+"@example.test";
        new IdentityService(db,accounts,platform,mail,encoder).emailChange(client,next,"LocalTestPassword123!");
        String text;
        try(var files=java.nio.file.Files.list(temp)){text=java.nio.file.Files.readString(files.findFirst().orElseThrow());}
        String token=text.substring(text.indexOf("?token=")+7).strip();
        assertFalse(db.exists("SELECT id FROM app_user WHERE email=?",next));
        identity.consume(token,true,null,null);
        assertTrue(db.exists("SELECT id FROM app_user WHERE email=? AND verified_at IS NOT NULL",next));
        identity.close(client,"LocalTestPassword123!",true);
        assertTrue(db.exists("SELECT id FROM app_user WHERE id=? AND NOT enabled AND lifecycle='DEACTIVATED'",client));
        env.setActiveProfiles("demo","prod");
        assertFalse(mail.available());
    }
    @Test void mixedBulkSelectionRollsBackAndStatusReasonsAreRequired() {
        long admin=account("ADMIN"), client=account("CLIENT"), owner=account("SUPER_ADMIN");
        assertThrows(AccessDeniedException.class,()->platform.bulk(admin,java.util.List.of(client,owner),false,"Review"));
        assertTrue(db.exists("SELECT id FROM app_user WHERE id=? AND enabled",client));
        assertThrows(IllegalArgumentException.class,()->platform.status(admin,client,false,""));
        platform.bulk(admin,java.util.List.of(client),false,"Account review");
        assertTrue(db.exists("SELECT id FROM app_user WHERE id=? AND NOT enabled AND lifecycle='SUSPENDED'",client));
    }
    @Test void closurePreservesArchivedEventsAndHistoricalAudit() {
        long owner=account("CLIENT");
        long event=weddings.create(owner,"Archived fixture","A","B","Venue",java.time.LocalDate.now(),"4000");
        assertThrows(IllegalArgumentException.class,()->identity.close(owner,"LocalTestPassword123!",true));
        db.update("UPDATE wedding SET status='ARCHIVED' WHERE id=?",event);
        identity.close(owner,"LocalTestPassword123!",true);
        assertTrue(db.exists("SELECT id FROM app_user WHERE id=? AND NOT enabled AND lifecycle='DEACTIVATED'",owner));
        assertTrue(db.exists("SELECT id FROM wedding WHERE id=? AND owner_id=? AND status='ARCHIVED'",event,owner));
        assertTrue(db.exists("SELECT id FROM audit_log WHERE event_id=? AND actor_id=? AND action='WEDDING_CREATED'",event,owner));
    }
    @Test void revokingPendingAccountInvalidatesSetupLinkAndRetainsAudit() {
        long superAdmin=account("SUPER_ADMIN"),admin=account("ADMIN"),pending=account("ADMIN");
        db.update("UPDATE app_user SET lifecycle='PENDING' WHERE id=?",pending);
        String token=java.util.Base64.getUrlEncoder().withoutPadding().encodeToString(UUID.randomUUID().toString().substring(0,32).getBytes());
        db.insert("INSERT INTO account_token(user_id,purpose,digest,expires_at) VALUES(?,'SETUP',?,now()+interval '1 minute')",pending,IdentityService.digest(token));
        assertThrows(AccessDeniedException.class,()->identity.revokeInvitation(admin,pending));
        assertThrows(IllegalArgumentException.class,()->identity.revokeInvitation(superAdmin,admin));
        identity.revokeInvitation(superAdmin,pending);
        assertThrows(IllegalArgumentException.class,()->identity.consume(token,false,"ReplacementSecret123!","ReplacementSecret123!"));
        assertTrue(db.exists("SELECT id FROM app_user WHERE id=? AND lifecycle='DEACTIVATED' AND NOT enabled",pending));
        assertTrue(db.exists("SELECT id FROM audit_log WHERE actor_id=? AND action='ACCOUNT_INVITATION_REVOKED' AND detail=?",superAdmin,Long.toString(pending)));
    }
    @Test void auditCountUsesFullFilteredPlatformScope() {
        long actor=account("SUPER_ADMIN");
        String tag="TEST_"+UUID.randomUUID().toString();
        db.update("INSERT INTO audit_log(actor_id,action,detail) SELECT ?,?,'Fixture' FROM generate_series(1,29)",actor,tag);
        long event=weddings.create(actor,"Count fixture","A","B","Venue",java.time.LocalDate.now(),"4000");
        weddings.audit(event,actor,tag,"Outside platform scope");
        assertEquals(29,platform.auditCount(actor,tag));
        assertEquals(4,platform.auditTrail(actor,tag,2).size());
        assertEquals(0,platform.auditCount(actor,tag+"_absent"));
    }

    @Test void pendingInvitationsRequireSetupAndAResetDoesNotChangeVerification() {
        long pending = account("CLIENT");
        db.update("UPDATE app_user SET lifecycle='PENDING' WHERE id=?", pending);
        String reset = issueTestToken(pending, "RESET");
        String verify = issueTestToken(pending, "VERIFY");
        String replacement = "A separate fixture passphrase";
        assertThrows(IllegalArgumentException.class, () -> identity.consume(reset, false, replacement, replacement));
        assertThrows(IllegalArgumentException.class, () -> identity.consume(verify, true, null, null));
        identity.consume(issueTestToken(pending, "SETUP"), false, replacement, replacement);
        assertTrue(db.exists("SELECT id FROM app_user WHERE id=? AND lifecycle='ACTIVE' AND verified_at IS NOT NULL", pending));
        assertThrows(IllegalArgumentException.class, () -> identity.consume(reset, false, replacement, replacement));

        long active = account("CLIENT");
        String activeReset = issueTestToken(active, "RESET");
        assertThrows(IllegalArgumentException.class, () -> identity.consume(activeReset, false, "LocalTestPassword123!", "LocalTestPassword123!"));
        identity.consume(activeReset, false, replacement, replacement);
        assertTrue(db.exists("SELECT id FROM app_user WHERE id=? AND lifecycle='ACTIVE' AND verified_at IS NULL", active));
        assertTrue(db.exists("SELECT id FROM user_notice WHERE recipient=? AND source_key LIKE 'password-change-%'", active));
    }

    @Test void passwordChangeNotifiesAndQueuesOptedInMailOnlyOnSuccess() {
        long user = account("CLIENT");
        String current = "LocalTestPassword123!";
        String replacement = "Another long fixture phrase";
        UUID session = UUID.randomUUID();
        db.update("UPDATE app_user SET verified_at=now() WHERE id=?", user);
        db.update("INSERT INTO account_session(session_key,user_id) VALUES(?,?)", session, user);
        db.update("INSERT INTO notice_preference(user_id,email_enabled) VALUES(?,true)", user);
        for (var unsafe : java.util.List.of("bbbbbbbbbbbb", "password1234", "😁".repeat(6), "ក".repeat(25), current)) {
            assertThrows(IllegalArgumentException.class, () -> accounts.changePassword(user, current, unsafe, unsafe));
        }
        assertThrows(IllegalArgumentException.class, () -> accounts.changePassword(user, "x".repeat(73), replacement, replacement));
        assertFalse(db.exists("SELECT id FROM user_notice WHERE recipient=?", user));
        accounts.changePassword(user, current, replacement, replacement);
        assertTrue(db.exists("SELECT session_key FROM account_session WHERE session_key=? AND revoked_at IS NOT NULL", session));
        assertTrue(db.exists("""
            SELECT d.id FROM notice_delivery d JOIN user_notice n ON n.id=d.notice_id
            WHERE d.recipient=? AND n.source_key LIKE 'password-change-%'
            """, user));
    }

    private String issueTestToken(long user, String purpose) {
        var token = java.util.Base64.getUrlEncoder().withoutPadding().encodeToString(
            UUID.randomUUID().toString().substring(0, 32).getBytes(java.nio.charset.StandardCharsets.US_ASCII));
        db.insert("INSERT INTO account_token(user_id,purpose,digest,expires_at) VALUES(?,?,?,now()+interval '10 minutes')",
            user, purpose, IdentityService.digest(token));
        return token;
    }
}

