package com.assignment.chamnongdai.service;

import com.assignment.chamnongdai.repository.Store;
import java.nio.charset.StandardCharsets;
import java.time.LocalDate;
import java.util.UUID;
import java.util.concurrent.*;
import org.junit.jupiter.api.*;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.web.server.ResponseStatusException;
import static org.junit.jupiter.api.Assertions.*;

@SpringBootTest(properties="INVITATION_PAYMENT_KEY=YWFhYWFhYWFhYWFhYWFhYWFhYWFhYWFhYWFhYWFhYWE=")
@EnabledIfEnvironmentVariable(named="RUN_DB_TESTS",matches="true")
class GuestOperationsTest {
    @Autowired AccountService accounts;
    @Autowired WeddingService weddings;
    @Autowired Store db;
    @Autowired InvitationService invitations;
    @Autowired GuestTransferService transfers;
    @Autowired SeatingService seating;
    @Autowired GuestDirectoryService directory;
    @Autowired BankService bank;
    @Autowired InvitationPaymentInstructions destinations;
    @org.springframework.test.context.bean.override.mockito.MockitoBean AccountMail mail;
    long owner,event,guest;
    LocalDate date=LocalDate.now().plusYears(1);
    @BeforeEach void setup() {
        owner=accounts.register("Owner","guest-"+UUID.randomUUID()+"@example.test","LocalTestPassword123!");
        event=weddings.create(owner,"Guest ceremony","A","B","Venue",date,"4000");
        guest=weddings.guest(event,owner,null,"Guest",null,"SHARED",null,2,false);
    }
    long value(String query,Object... args) {return ((Number)db.one(query,args).values().iterator().next()).longValue();}

    @Test void revocableScopedInvitationsKeepAttendanceAndResponseIndependent() {
        invitations.publish(event,owner,new InvitationService.PageForm("Join us","Family dinner","Hall",date,date));
        String first=invitations.issue(event,owner,guest);
        assertEquals("Guest",invitations.visit(first).get("name"));
        assertThrows(IllegalArgumentException.class,()->invitations.respond(first,new InvitationService.ResponseForm("ACCEPTED",3,"")));
        var response=new InvitationService.ResponseForm("ACCEPTED",2,"");
        invitations.respond(first,response);invitations.respond(first,response);
        assertEquals(1,value("SELECT count(*) FROM rsvp_history h JOIN personal_invitation i ON i.id=h.invitation_id WHERE i.event_id=?",event));
        assertEquals(0,value("SELECT attended FROM guest WHERE id=?",guest));
        String replacement=invitations.issue(event,owner,guest);
        assertThrows(ResponseStatusException.class,()->invitations.visit(first));
        assertEquals("ACCEPTED",invitations.visit(replacement).get("response"));
        invitations.revoke(event,owner,guest);
        assertThrows(ResponseStatusException.class,()->invitations.respond(replacement,response));
    }
    @Test void guestCanOnlySeeConsentedProfilePhotosInThePublishedRevision() {
        UUID selected=UUID.randomUUID(),privateProof=UUID.randomUUID();
        byte[] png=java.util.Base64.getDecoder().decode("iVBORw0KGgoAAAANSUhEUgAAAAEAAAABCAAAAAA6fptVAAAACklEQVR4nGOoBwAAgQCA05RTSgAAAABJRU5ErkJggg==");
        for(var image:new UUID[]{selected,privateProof}) db.update("""
                INSERT INTO private_image(id,event_id,kind,target_id,caption,uploaded_by,media_type,width,height,content,sha256)
                VALUES(?,?,?,?,?,?,'image/png',1,1,?,encode(sha256(?),'hex'))
                """,image,event,image.equals(selected)?"PROFILE":"EXPENSE",event,"Test image",owner,png,png);
        assertThrows(IllegalArgumentException.class,()->invitations.publish(event,owner,
                new InvitationService.PageForm("Gallery","Message","Hall",date,date,"GARDEN",java.util.List.of(privateProof),"Photo approved")));
        invitations.publish(event,owner,new InvitationService.PageForm("Gallery","Message","Hall",date,date,"GARDEN",java.util.List.of(selected),"Permission from couple"));
        String token=invitations.issue(event,owner,guest);
        assertEquals(selected,invitations.gallery(token).getFirst().get("image_id"));
        assertArrayEquals(png,(byte[])invitations.photo(token,selected).get("content"));
        assertThrows(ResponseStatusException.class,()->invitations.photo(token,privateProof));
        db.update("UPDATE private_image SET removed_at=now() WHERE id=?",selected);
        assertThrows(ResponseStatusException.class,()->invitations.photo(token,selected));
    }
    @Test void accountInstructionsRequireConsentIndependentVerificationAndExactIdentifier() {
        String email="review-"+UUID.randomUUID()+"@example.test";
        long finance=accounts.register("Verifier",email,"LocalTestPassword123!");
        db.update("UPDATE app_user SET verified_at=now() WHERE id=?",finance);
        weddings.member(event,owner,email,"FINANCE");
        long account=bank.register(event,owner,"Test bank","ABCD-1001","USD");
        invitations.publish(event,owner,new InvitationService.PageForm("Join us","Dinner","Garden",date,date));
        String token=invitations.issue(event,owner,guest);
        assertNull(invitations.bankInstructions(token));
        assertThrows(IllegalArgumentException.class,()->destinations.publish(event,owner,account,"ABCD-1001",true));
        bank.verifyAccount(event,finance,account);
        assertThrows(IllegalArgumentException.class,()->destinations.publish(event,owner,account,"ABCD-1002",true));
        assertThrows(IllegalArgumentException.class,()->destinations.publish(event,owner,account,"ABCD-1001",false));
        destinations.publish(event,owner,account,"ABCD-1001",true);
        assertEquals("ABCD1001",invitations.bankInstructions(token).get("identifier"));
        destinations.withdraw(event,owner);assertNull(invitations.bankInstructions(token));
    }
    @Test void optedInMailAttemptsAreRetrySafeAndGuestCanOptOut() {
        invitations.publish(event,owner,new InvitationService.PageForm("Join us","Dinner","Garden",date,date));
        invitations.consent(event,owner,guest,"guest@example.test","Written permission from guest",true);
        UUID key=UUID.randomUUID();
        assertThrows(IllegalArgumentException.class,()->invitations.prepareDelivery(event,owner,guest,false,key));
        org.mockito.Mockito.when(mail.available()).thenReturn(true);
        var attempt=invitations.prepareDelivery(event,owner,guest,false,key);
        assertEquals("guest@example.test",attempt.recipient());assertNotNull(attempt.token());
        invitations.finishDelivery(attempt.id(),"DEMO_MAILBOX");
        var summary=(java.util.Map<?,?>)invitations.dashboard(event,owner,"","",1).get("summary");
        assertEquals(0L,summary.get("submitted"));assertEquals(0L,summary.get("acknowledged"));
        assertNull(invitations.prepareDelivery(event,owner,guest,false,key).token());
        assertThrows(IllegalArgumentException.class,()->invitations.prepareDelivery(event,owner,guest,true,UUID.randomUUID()));
        invitations.unsubscribe(attempt.token());
        assertFalse((Boolean)invitations.visit(attempt.token()).get("email_allowed"));
        assertThrows(IllegalArgumentException.class,()->invitations.prepareDelivery(event,owner,guest,true,UUID.randomUUID()));
    }
    @Test void reminderConsentAndSubmissionCountsReflectActualDispatchOutcomes(){
        invitations.publish(event,owner,new InvitationService.PageForm("Join us","Dinner","Garden",date,date));
        invitations.consent(event,owner,guest,"inbox@example.test","Guest requested reminders",true);
        org.mockito.Mockito.when(mail.available()).thenReturn(true);
        var first=invitations.prepareDelivery(event,owner,guest,false,UUID.randomUUID());
        invitations.finishDelivery(first.id(),"SUBMITTED");
        var summary=(java.util.Map<?,?>)invitations.dashboard(event,owner,"","",1).get("summary");
        assertEquals(1L,summary.get("submitted"));assertEquals(0L,summary.get("acknowledged"));
        db.update("UPDATE invitation_delivery SET created_at=now()-interval '11 minutes' WHERE id=?",first.id());
        var reminder=invitations.prepareDelivery(event,owner,guest,true,UUID.randomUUID());
        invitations.finishDelivery(reminder.id(),"UNKNOWN");
        assertEquals("UNKNOWN",((java.util.Map<?,?>)((java.util.List<?>)invitations.dashboard(event,owner,"","",1).get("directory")).getFirst()).get("dispatch_status"));
        invitations.acknowledge(reminder.token());invitations.respond(reminder.token(),new InvitationService.ResponseForm("DECLINED",0,null));
        db.update("UPDATE invitation_delivery SET created_at=now()-interval '11 minutes' WHERE id=?",reminder.id());
        assertThrows(IllegalArgumentException.class,()->invitations.prepareDelivery(event,owner,guest,true,UUID.randomUUID()));
    }
    @Test void previewIsScopedAtomicAndSingleUse() {
        long job=transfers.preview(event,owner,"side,invited,name,phone\nSHARED,2,\"សុខ, Dara\",\n".getBytes(StandardCharsets.UTF_8));
        assertEquals(1,value("SELECT count(*) FROM guest WHERE event_id=?",event));
        long other=weddings.create(owner,"Other","A","B","Hall",date,"4000");
        assertThrows(IllegalArgumentException.class,()->transfers.commit(other,owner,job));
        assertEquals(1,transfers.commit(event,owner,job));assertEquals(1,transfers.commit(event,owner,job));
        assertTrue(transfers.export(event,owner,new GuestSearch("Dara",null,null,null,null)).contains("\"សុខ, Dara\""));
        long errors=transfers.preview(event,owner,"name,side\nNew,GROOM\nGuest,BRIDE".getBytes(StandardCharsets.UTF_8));
        assertThrows(IllegalArgumentException.class,()->transfers.commit(event,owner,errors));
        assertEquals(2,value("SELECT count(*) FROM guest WHERE event_id=?",event));
    }
    @Test void retainedGroupSnapshotAndStagingExpiry() {
        weddings.group(event,owner,"Host family");
        long group=value("SELECT id FROM guest_group WHERE event_id=? AND name='Host family'",event);
        weddings.guest(event,owner,guest,"Guest",null,"SHARED",group,2,false);
        long gift=db.insert("INSERT INTO gift(event_id,guest_id,giver_name,side,created_by,request_key) VALUES(?,?,?,?,?,?)",event,guest,"Guest","SHARED",owner,UUID.randomUUID());
        weddings.renameGroup(event,owner,group,"New display name");
        assertEquals("Host family",db.one("SELECT guest_group_at_receipt FROM gift WHERE id=?",gift).get("guest_group_at_receipt"));
        long job=transfers.preview(event,owner,"name,side,group\nDara,SHARED,New display name".getBytes(StandardCharsets.UTF_8));
        db.update("UPDATE guest_import SET created_at=now()-interval '31 days' WHERE id=?",job);
        transfers.cleanupStaging();
        assertEquals(0,value("SELECT count(*) FROM guest_import_row WHERE job_id=?",job));
        assertThrows(IllegalArgumentException.class,()->transfers.commit(event,owner,job));
    }
    @Test void bulkArchiveIsAtomicOnStaleRowsAndRetainsGuestIdentity(){
        long other=weddings.guest(event,owner,null,"Other household",null,"GROOM",null,1,false);
        var ids=java.util.List.of(guest,other);
        var preview=directory.previewBulk(event,owner,"ARCHIVE",null,ids);
        assertThrows(AccessDeniedException.class,()->directory.commitBulk(event,-1,preview));
        weddings.archiveGuest(event,owner,other,true);
        assertThrows(IllegalArgumentException.class,()->directory.commitBulk(event,owner,preview));
        assertTrue(db.exists("SELECT id FROM guest WHERE id=? AND NOT archived",guest));
        weddings.archiveGuest(event,owner,other,false);
        directory.commitBulk(event,owner,directory.previewBulk(event,owner,"ARCHIVE",null,ids));
        assertEquals(2,value("SELECT count(*) FROM guest WHERE event_id=? AND archived",event));
        directory.commitBulk(event,owner,directory.previewBulk(event,owner,"RESTORE",null,ids));
        assertTrue(db.exists("SELECT id FROM guest WHERE event_id=? AND id=? AND NOT archived",event,guest));
        assertTrue(db.exists("SELECT id FROM guest WHERE event_id=? AND id=? AND NOT archived",event,other));
    }
    @Test void tableSideAndVipSurviveLegacyFormsAndAreIncludedInExports(){
        seating.saveTable(event,owner,new SeatingService.TableForm(null,"East table",5,"Hall","GROOM",true));
        long table=value("SELECT id FROM seating_table WHERE event_id=?",event);
        seating.saveTable(event,owner,new SeatingService.TableForm(table,"East table",6,"Hall"));
        var row=seating.printPlan(event,owner).getFirst();
        assertEquals("GROOM",row.get("side"));assertEquals(true,row.get("vip"));
        assertTrue(seating.export(event,owner).contains("GROOM"));
        assertThrows(IllegalArgumentException.class,()->seating.saveTable(event,owner,new SeatingService.TableForm(table,"East table",6,"Hall","OTHER",false)));
    }
    @Test void concurrentSeatingPreservesCapacityAndRejectsForeignTable() throws Exception {
        long second=weddings.guest(event,owner,null,"Second",null,"GROOM",null,1,false);
        seating.saveTable(event,owner,new SeatingService.TableForm(null,"First",1,null));
        long table=value("SELECT id FROM seating_table WHERE event_id=?",event);
        var start=new CountDownLatch(1);
        try(var pool=Executors.newFixedThreadPool(2)) {
            var results=new java.util.ArrayList<Future<Boolean>>();
            for(long guestId : new long[]{guest,second}) results.add(pool.submit(()->{
                start.await();
                try {seating.assign(event,owner,new SeatingService.AssignmentForm(guestId,table,1));return true;}
                catch(IllegalArgumentException full){return false;}
            }));
            start.countDown();
            assertNotEquals(results.get(0).get(10,TimeUnit.SECONDS),results.get(1).get(10,TimeUnit.SECONDS));
        }
        assertEquals(1,value("SELECT sum(seats) FROM seat_assignment WHERE table_id=?",table));
        assertThrows(IllegalArgumentException.class,()->seating.deleteTable(event,owner,table));
        long other=weddings.create(owner,"Other","A","B","Venue",date,"4000");
        long unrelated=weddings.guest(other,owner,null,"Other guest",null,"BRIDE",null,1,false);
        assertThrows(IllegalArgumentException.class,()->seating.assign(other,owner,new SeatingService.AssignmentForm(unrelated,table,1)));
        assertThrows(AccessDeniedException.class,()->seating.directory(event,-1,"",1));
    }
}
