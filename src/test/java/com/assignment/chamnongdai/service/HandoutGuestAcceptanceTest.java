package com.assignment.chamnongdai.service;

import com.assignment.chamnongdai.repository.Store;
import java.nio.charset.StandardCharsets;
import java.time.*;
import java.util.*;
import org.junit.jupiter.api.*;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.security.access.AccessDeniedException;
import static org.junit.jupiter.api.Assertions.*;

@SpringBootTest
@EnabledIfEnvironmentVariable(named="RUN_DB_TESTS",matches="true")
class HandoutGuestAcceptanceTest {
    @Autowired AccountService accounts;
    @Autowired WeddingService weddings;
    @Autowired WorkspaceService spaces;
    @Autowired Store db;
    @Autowired GuestDirectoryService directory;
    @Autowired InvitationService invitations;
    @Autowired GuestTransferService transfers;
    @Autowired SeatingService seating;
    @Autowired FinanceService finance;
    @Autowired ReceiptShareService shares;
    @Autowired GiftIdentityService identities;
    @Autowired FamilyHistoryService history;
    @Autowired EventRoleService roles;
    @Autowired NotificationService notifications;
    long event,workspace,owner,guest;
    LocalDate today=LocalDate.now(ZoneId.of("Asia/Phnom_Penh"));
    long user(String label){
        long id=accounts.register(label,UUID.randomUUID()+"@example.test","LocalTestPassword123!");
        db.update("UPDATE app_user SET verified_at=now() WHERE id=?",id);
        return id;
    }
    long member(String role){
        long id=user(role);
        weddings.member(event,owner,(String)db.one("SELECT email FROM app_user WHERE id=?",id).get("email"),role);
        return id;
    }
    long number(String sql,Object... args){return ((Number)db.one(sql,args).values().iterator().next()).longValue();}
    List<?> list(Map<String,Object> view,String key){return (List<?>)view.get(key);}
    @BeforeEach void ceremony(){
        owner=user("Host");
        workspace=spaces.create(owner,new WorkspaceService.Profile("Private family","FAMILY","en","USD",null,null));
        event=weddings.createInWorkspace(workspace,owner,"Family ceremony","Dara","Sophea","Garden",today,"4000");
        guest=weddings.guest(event,owner,null,"សុខ Dara","012345678","SHARED",null,2,false);
        member("MANAGER");
        weddings.transition(event,owner,"PREPARING");
        weddings.attest(event,owner,true,true,"Staff verified readiness");
        weddings.transition(event,owner,"READY");weddings.transition(event,owner,"ACTIVE");
    }
    @Test void profilesGroupsAndFinancialHistoryRespectRoleAndKeepOriginalReferences(){
        long cashier=member("CASHIER"),reception=member("RECEPTION");
        directory.defaults(event,owner);directory.defaults(event,owner);
        assertEquals(10,number("SELECT count(*) FROM guest_group WHERE event_id=? AND name_km IS NOT NULL",event));
        weddings.group(event,owner,"Café");
        assertThrows(IllegalArgumentException.class,()->weddings.group(event,owner,"Cafe\u0301"));
        long group=number("SELECT id FROM guest_group WHERE event_id=? AND name='Café'",event);
        directory.setGroup(event,owner,group,new GuestDirectoryService.GroupSettings("Hosts","គ្រួសារ","SHARED",3,false));
        weddings.guest(event,owner,guest,"សុខ Dara","012345678","SHARED",group,2,false);
        directory.relationship(event,owner,"Neighbor");
        assertThrows(IllegalArgumentException.class,()->weddings.deleteGroup(event,owner,group));
        directory.setGroup(event,owner,group,new GuestDirectoryService.GroupSettings("Hosts","គ្រួសារ","SHARED",3,true));
        assertEquals(group,number("SELECT group_id FROM guest WHERE id=?",guest));
        directory.setGroup(event,owner,group,new GuestDirectoryService.GroupSettings("Hosts","គ្រួសារ","SHARED",3,false));
        long relation=number("SELECT id FROM guest_relationship WHERE event_id=?",event);
        directory.details(event,reception,guest,new GuestDirectoryService.DetailsForm("Cafe\u0301","Lane 7","School","Private note",relation));
        for(String q:List.of("Café","G-"+guest,"012345678","សុខ")){
            var found=new GuestSearch(q,"SHARED",group,"ACTIVE","NEWEST").records(db,event,true,50,0);
            assertEquals(guest,found.getFirst().get("id"));
        }
        assertTrue(new GuestSearch("012345678",null,null,null,null).records(db,event,false,50,0).isEmpty());
        var profile=(Map<?,?>)directory.detail(event,reception,guest).get("guest");
        assertEquals("School",profile.get("company"));assertEquals("Neighbor",profile.get("relationship"));
        assertEquals("Private note",profile.get("guest_note"));assertEquals("Lane 7",profile.get("address"));
        long station=number("SELECT min(id) FROM station WHERE event_id=?",event);
        finance.open(event,owner,station,"0","0");
        long first=finance.record(event,owner,guest,UUID.randomUUID().toString(),"5","4000","0","0",null,"","",null,"");
        finance.record(event,cashier,guest,UUID.randomUUID().toString(),"0","0","0","0",null,"","","Old bowl","");
        assertEquals(1,list(directory.detail(event,cashier,guest),"gifts").size());
        assertFalse(((Map<?,?>)directory.detail(event,cashier,guest).get("guest")).containsKey("guest_note"));
        assertTrue(list(directory.detail(event,reception,guest),"gifts").isEmpty());
        assertEquals(2,list(directory.detail(event,owner,guest),"gifts").size());
        assertThrows(AccessDeniedException.class,()->directory.groupFinancials(event,reception));
        weddings.attendance(event,reception,guest,3,0L,null);
        var summary=directory.groups(event,owner).stream().filter(r->r.get("id").equals(group)).findFirst().orElseThrow();
        assertEquals(1L,summary.get("households"));assertEquals(2L,summary.get("invited"));assertEquals(3L,summary.get("attended"));
        weddings.renameGroup(event,owner,group,"Household");
        directory.commitBulk(event,owner,directory.previewBulk(event,owner,"GROUP",null,List.of(guest)));
        var money=directory.groupFinancials(event,owner).getFirst();
        assertEquals("Café",money.get("name"));assertEquals(5,((Number)money.get("usd")).intValue());
        assertEquals(4000,((Number)money.get("khr")).intValue());
        weddings.archiveGuest(event,owner,guest,true);weddings.archiveGuest(event,owner,guest,false);
        assertEquals(guest,number("SELECT guest_id FROM gift WHERE id=?",first));
        assertEquals(2,number("SELECT count(*) FROM ledger_entry WHERE event_id=?",event));
        assertEquals(2,number("SELECT count(*) FROM gift_receipt WHERE event_id=?",event));
        long target=weddings.guest(event,owner,null,"Other household",null,"BRIDE",null,1,false);
        long otherEvent=weddings.create(owner,"Separate ceremony","A","B","Hall",today,"4000");
        long foreign=weddings.guest(otherEvent,owner,null,"Unrelated",null,"BRIDE",null,1,false);
        assertThrows(IllegalArgumentException.class,()->identities.request(event,owner,new GiftIdentityService.Request(first,0,UUID.randomUUID(),
                "Other household","BRIDE",null,"Family confirmed correct guest",foreign)));
        var correction=new GiftIdentityService.Request(first,0,UUID.randomUUID(),"Other household","BRIDE",null,"Family confirmed correct guest",target);
        String initialShare=shares.issue(event,owner,first);
        long id=identities.request(event,owner,correction);
        assertEquals(0,list(directory.detail(event,owner,target),"gifts").size());
        assertThrows(IllegalArgumentException.class,()->identities.decide(event,owner,id,true,"Verified"));
        long reviewer=number("SELECT user_id FROM event_member WHERE event_id=? AND role='MANAGER'",event);
        identities.decide(event,reviewer,id,true,"Guest register and original record compared");
        assertThrows(IllegalArgumentException.class,()->shares.redeem(initialShare));
        assertEquals(1,list(directory.detail(event,owner,guest),"gifts").size());
        assertEquals(first,((Map<?,?>)list(directory.detail(event,owner,target),"gifts").getFirst()).get("id"));
        assertEquals(guest,number("SELECT guest_id FROM gift WHERE id=?",first));
        assertEquals(2,number("SELECT count(*) FROM ledger_entry WHERE event_id=?",event));
    }
    @Test void attendanceCorrectionAndReservationChangesCanBeReviewedIndependently(){
        long reception=member("RECEPTION");
        weddings.guest(event,owner,guest,"Private household",null,"BRIDE",null,0,false);
        var initial=(Map<?,?>)directory.attendance(event,reception,"",null,null,null,1).get("summary");
        assertNull(initial.get("rate"));
        weddings.group(event,owner,"Family");
        long group=number("SELECT id FROM guest_group WHERE event_id=? AND name='Family'",event);
        weddings.guest(event,owner,guest,"Private household",null,"BRIDE",group,2,false);
        var key=UUID.randomUUID();
        weddings.attendance(event,reception,guest,3,0L,null,key);
        weddings.attendance(event,reception,guest,3,0L,null,key);
        assertThrows(IllegalArgumentException.class,()->weddings.attendance(event,reception,guest,2,0L,"Recount",UUID.randomUUID()));
        assertThrows(IllegalArgumentException.class,()->weddings.attendance(event,reception,guest,2,1L,null,UUID.randomUUID()));
        var live=(Map<?,?>)directory.attendance(event,reception,"",null,null,null,1).get("summary");
        assertEquals(150,((Number)live.get("rate")).intValue());
        weddings.attendance(event,reception,guest,2,1L,"Confirmed private headcount",UUID.randomUUID());
        String csv=directory.attendanceCsv(event,reception,"BRIDE",group,reception,today);
        assertEquals(3,csv.lines().count());assertFalse(csv.contains("private headcount"));
        assertEquals(1,directory.attendanceCsv(event,reception,"BRIDE",group,owner,today).lines().count());
        assertEquals(1,directory.attendanceCsv(event,reception,"BRIDE",group,reception,today.minusDays(1)).lines().count());
        assertEquals(1,directory.attendanceCsv(event,reception,"BRIDE",-1L,reception,today).lines().count());
        assertEquals(1,directory.attendanceCsv(event,reception,"GROOM",null,reception,today).lines().count());
        invitations.publish(event,owner,new InvitationService.PageForm("Dinner","Join us","Garden",today.plusDays(2),today.minusDays(1),
            "GARDEN",List.of(),null,"មង្គល",LocalTime.of(17,30),"INDIGO"));
        String token=invitations.issue(event,owner,guest);
        var published=invitations.visit(token);
        assertEquals("INDIGO",published.get("accent"));assertEquals("មង្គល",published.get("hosts"));
        assertEquals("17:30:00",published.get("start_time").toString());
        assertThrows(IllegalArgumentException.class,()->invitations.respond(token,new InvitationService.ResponseForm("ACCEPTED",1,null)));
        invitations.staffResponse(event,reception,guest,new InvitationService.ResponseForm("ACCEPTED",2,null));
        var dashboard=invitations.dashboard(event,reception,"ACCEPTED","Private",1);
        var stats=(Map<?,?>)dashboard.get("summary");
        assertEquals(1L,stats.get("households"));assertEquals(2L,stats.get("people"));
        assertEquals(100,((Number)stats.get("response_rate")).intValue());
        seating.saveTable(event,owner,new SeatingService.TableForm(null,"T1",2,"West"));
        seating.saveTable(event,owner,new SeatingService.TableForm(null,"T2",2,"East"));
        long first=number("SELECT min(id) FROM seating_table WHERE event_id=?",event),second=number("SELECT max(id) FROM seating_table WHERE event_id=?",event);
        seating.assign(event,reception,new SeatingService.AssignmentForm(guest,first,2));
        for(String code:List.of("G-"+guest,"T-"+first))
            assertEquals(guest,((Map<?,?>)list(seating.directory(event,reception,code,1),"directory").getFirst()).get("id"));
        assertTrue(list(seating.directory(event,reception,"",1,true),"directory").isEmpty());
        invitations.staffResponse(event,reception,guest,new InvitationService.ResponseForm("CANCELLED",0,"Guest called"));
        var row=(Map<?,?>)list(seating.directory(event,reception,"T1",1),"directory").getFirst();
        assertEquals(true,row.get("needs_review"));assertFalse(row.containsKey("amount"));
        assertEquals(guest,new GuestSearch(null,null,null,"CANCELLED",null).records(db,event,false,50,0).getFirst().get("id"));
        assertEquals(reception,number("SELECT actor_id FROM rsvp_history WHERE response='CANCELLED' AND invitation_id=(SELECT id FROM personal_invitation WHERE guest_id=?)",guest));
        seating.assign(event,reception,new SeatingService.AssignmentForm(guest,second,1));
        assertEquals(1L,seating.seatingGroups(event,reception).getFirst().get("seats"));
        assertTrue(seating.export(event,reception).contains("T2"));
        seating.assign(event,reception,new SeatingService.AssignmentForm(guest,null,0));
        assertEquals(1,list(seating.directory(event,reception,"",1,true),"directory").size());
    }
    @Test void correctedImportRetainsCountsAfterStagingCleanup(){
        byte[] bad="name,side\nFirst,GROOM\n=Example,BAD\n".getBytes(StandardCharsets.UTF_8);
        long job=transfers.preview(event,owner,bad);
        var row=transfers.history(event,owner).getFirst();
        assertEquals("Host",row.get("display_name"));assertEquals("INVALID",row.get("status"));
        assertEquals(2,row.get("row_count"));assertEquals(1,row.get("error_count"));assertNotNull(row.get("created_at"));
        var errors=transfers.errorReport(event,owner,job);
        assertTrue(errors.contains("'=Example"));assertTrue(errors.contains("3,"));
        assertThrows(IllegalArgumentException.class,()->transfers.commit(event,owner,job));
        long fixed=transfers.preview(event,owner,"name,side\nFirst,GROOM\nSecond,BRIDE\n".getBytes(StandardCharsets.UTF_8));
        assertEquals(2,transfers.commit(event,owner,fixed));assertEquals(2,transfers.commit(event,owner,fixed));
        db.update("UPDATE guest_import SET created_at=now()-interval '31 days' WHERE event_id=?",event);
        transfers.cleanupStaging();
        var retained=transfers.history(event,owner);
        assertEquals("COMMITTED",retained.getFirst().get("status"));assertEquals(2,retained.getFirst().get("row_count"));
        assertEquals(0,number("SELECT count(*) FROM guest_import_row WHERE job_id IN (?,?)",job,fixed));
        assertEquals(3,number("SELECT count(*) FROM guest WHERE event_id=?",event));
    }
    @Test void initialItemDetailsAndPrivateReceiptSurviveReplayAndHostChanges(){
        long category=number("SELECT id FROM event_item_category WHERE event_id=? AND name='Household'",event);
        String request=UUID.randomUUID().toString();
        long gift=capture(request,category,3);
        assertEquals(gift,capture(request,category,3));assertThrows(IllegalArgumentException.class,()->capture(request,category,4));
        var row=db.one("SELECT i.*,g.giver_name,g.created_at FROM gift_item i JOIN gift g ON g.id=i.gift_id WHERE i.gift_id=?",gift);
        assertEquals(3,row.get("quantity"));assertEquals("BOX",row.get("unit"));assertEquals("Household",row.get("category"));
        assertEquals("សុខ Dara",row.get("giver_name"));assertNotNull(row.get("created_at"));assertNull(row.get("estimated_amount"));
        assertEquals(0,number("SELECT count(*) FROM ledger_entry WHERE event_id=?",event));
        String token=shares.issue(event,owner,gift);
        db.update("UPDATE wedding SET bride='Updated host' WHERE id=?",event);
        var receipt=shares.redeem(token);
        assertEquals("Dara & Sophea",receipt.get("hosts_at_receipt"));assertEquals("Tray (3 BOX · Household)",receipt.get("items"));
        assertEquals("សុខ Dara",receipt.get("giver"));assertFalse(receipt.containsKey("phone"));
        shares.revoke(event,owner,gift);assertThrows(IllegalArgumentException.class,()->shares.redeem(token));
        String next=shares.issue(event,owner,gift);
        db.update("UPDATE receipt_share SET expires_at=now()-interval '1 hour' WHERE gift_id=?",gift);
        assertThrows(IllegalArgumentException.class,()->shares.redeem(next));
        assertEquals(3,number("SELECT count(*) FROM audit_log WHERE event_id=? AND action IN ('RECEIPT_ACCESS_ISSUED','RECEIPT_ACCESS_REVOKED')",event));
    }
    long capture(String key,long category,int quantity){
        return finance.record(event,owner,guest,key,"0","0","0","0",null,"","","Tray","",null,null,List.of(),category,quantity,"BOX");
    }
    @Test void familyBookRevisionsExportsAndOptInRemindersKeepCurrencyAndRecipientsSeparate(){
        history.contact(workspace,owner,new FamilyHistoryService.Contact("Private relative",null,null,null,null));
        long person=number("SELECT id FROM family_contact WHERE workspace_id=?",workspace);
        var outgoing=new FamilyHistoryService.Entry(person,"OUTGOING","Family reunion",today,"USD","12.25","BANK","Household book","WEDDING","Private");
        var incoming=new FamilyHistoryService.Entry(person,"HISTORICAL","Paper book",today,"KHR","4000","CASH","Grandmother's book","WEDDING","Private");
        history.record(workspace,owner,outgoing);history.record(workspace,owner,incoming);
        long entry=number("SELECT id FROM historical_gift WHERE workspace_id=? AND direction='OUTGOING'",workspace);
        var all=history.directory(workspace,owner,"",1);
        assertEquals(2,list(all,"totals").size());
        assertEquals(0,number("SELECT count(*) FROM ledger_entry WHERE event_id=?",event));
        var filter=new FamilyHistoryService.Filter("","OUTGOING","USD","BANK","WEDDING",person,today.getYear(),today,today);
        var exported=history.export(workspace,owner,filter);
        assertEquals(1,exported.size());assertTrue(exported.getFirst().contains("Household book"));
        long another=user("Another member");
        db.update("INSERT INTO workspace_member(workspace_id,user_id,role,family_history) VALUES(?,?,'MEMBER',true)",workspace,another);
        assertThrows(IllegalArgumentException.class,()->history.archive(workspace,another,entry,"Other person"));
        assertThrows(IllegalArgumentException.class,()->history.correct(workspace,owner,entry,"-3","Invalid new amount"));
        history.correct(workspace,owner,entry,"10.25","Corrected expense");
        assertEquals(1,history.versions(workspace,owner,entry).size());
        history.archive(workspace,owner,entry,"Duplicate paper entry");
        assertEquals(2,history.versions(workspace,owner,entry).size());
        assertTrue(history.export(workspace,owner,filter).isEmpty());
        history.reminder(workspace,owner,person,"Family reunion",today);
        notifications.deliver();notifications.deliver();
        long reminder=number("SELECT id FROM family_reminder WHERE workspace_id=?",workspace);
        assertEquals(1,number("SELECT count(*) FROM user_notice WHERE recipient=? AND source_key=?",owner,"family-reminder-"+reminder));
        assertEquals(0,number("SELECT count(*) FROM user_notice WHERE recipient=? AND source_key=?",another,"family-reminder-"+reminder));
        assertEquals(0,number("SELECT count(*) FROM payment WHERE event_id=?",event));
    }
    @Test void reviewedFamilyLinksKeepCompletedReceiptsScopedToTheirEvent(){
        var contact=new FamilyHistoryService.Contact("Contemporary household","គ្រួសារ","0123000","Family","Private note");
        history.contact(workspace,owner,contact);history.contact(workspace,owner,contact);
        long a=number("SELECT min(id) FROM family_contact WHERE workspace_id=?",workspace),b=number("SELECT max(id) FROM family_contact WHERE workspace_id=?",workspace);
        assertEquals(2,list(history.directory(workspace,owner,"គ្រួសារ",1),"contactDirectory").size());
        history.link(workspace,owner,a,event,guest);
        history.alias(workspace,owner,a,b,"Owner reviewed the paper register");
        assertThrows(IllegalArgumentException.class,()->history.alias(workspace,owner,b,a,"Conflicting reverse merge"));
        long delegate=member("VIEWER");
        db.update("INSERT INTO workspace_member(workspace_id,user_id,role,family_history) VALUES(?,?,'MEMBER',true)",workspace,delegate);
        roles.save(event,owner,null,"Review earlier gifts","Private family register",Set.of("gift.read.all"));
        long role=number("SELECT id FROM event_read_role WHERE event_id=? AND name='Review earlier gifts'",event);
        roles.assign(event,owner,delegate,role);
        long station=number("SELECT min(id) FROM station WHERE event_id=?",event);
        finance.open(event,owner,station,"0","0");
        finance.record(event,owner,guest,UUID.randomUUID().toString(),"7","4000","0","0",null,"","",null,"");
        var filter=new FamilyHistoryService.Filter("",null,null,null,null,b,today.getYear(),today,today);
        assertTrue(list(history.directory(workspace,owner,filter,1),"linked").isEmpty());
        // The event-completion workflow has separate acceptance coverage. Exercise this report at its read boundary.
        db.update("UPDATE wedding SET status='COMPLETED' WHERE id=?",event);
        var linked=list(history.directory(workspace,owner,filter,1),"linked");
        assertEquals(2,linked.size());
        assertEquals(2,list(history.directory(workspace,delegate,filter,1),"linked").size());
        var dollars=linked.stream().map(Map.class::cast).filter(r->"USD".equals(r.get("currency"))).findFirst().orElseThrow();
        assertEquals(7,((Number)dollars.get("amount")).intValue());assertEquals("Family ceremony",dollars.get("occasion"));
        assertNotNull(dollars.get("event_date"));
        long familyReader=user("Family member");
        db.update("INSERT INTO workspace_member(workspace_id,user_id,role,family_history) VALUES(?,?,'MEMBER',true)",workspace,familyReader);
        assertTrue(list(history.directory(workspace,familyReader,filter,1),"linked").isEmpty());
        spaces.member(workspace,owner,familyReader,"REVOKE_HISTORY");
        assertThrows(AccessDeniedException.class,()->history.directory(workspace,familyReader,filter,1));
        history.alias(workspace,owner,a,null,"Separate households confirmed");
        assertTrue(list(history.directory(workspace,owner,filter,1),"linked").isEmpty());
        assertEquals(2,list(history.directory(workspace,owner,"",1),"aliasHistory").size());
    }
}
