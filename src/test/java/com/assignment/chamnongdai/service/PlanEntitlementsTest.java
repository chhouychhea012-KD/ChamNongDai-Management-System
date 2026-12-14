package com.assignment.chamnongdai.service;

import com.assignment.chamnongdai.repository.Store;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.security.access.AccessDeniedException;
import static org.junit.jupiter.api.Assertions.*;

@SpringBootTest
@EnabledIfEnvironmentVariable(named="RUN_DB_TESTS",matches="true")
class PlanEntitlementsTest {
    @Autowired AccountService accounts;
    @Autowired PlatformService platform;
    @Autowired BillingService billing;
    @Autowired WorkspaceService spaces;
    @Autowired InvitationService invites;
    @Autowired SeatingService seating;
    @Autowired PlanningService planning;
    @Autowired OperationsReportService reports;
    @Autowired FamilyHistoryService family;
    @Autowired Store db;

    private long account(String role) {
        return accounts.create(role,UUID.randomUUID()+"@example.test","LocalTestPassword123!",role);
    }
    private long plan(long actor,List<String> features) {
        String tag=UUID.randomUUID().toString();
        platform.savePlan(actor,null,"BUSINESS","0","USD","MONTH",tag,5,50,10,50,3,0,features);
        return (long)db.one("SELECT id FROM plan_version WHERE details=?",tag).get("id");
    }
    @Test void publishingANewerVersionLeavesCurrentSubscribersOnTheirConsentedFeatures() {
        long admin=account("SUPER_ADMIN"),owner=account("CLIENT");
        long space=(long)db.one("SELECT id FROM workspace WHERE owner_id=?",owner).get("id");
        long first=plan(admin,List.of("history"));
        platform.publishPlan(admin,first,false);
        billing.checkout(space,owner,first,"",UUID.randomUUID(),BigDecimal.ZERO,true);
        long second=plan(admin,List.of());
        assertEquals(List.of(),platform.planDraft(admin,second).get("included"));
        platform.publishPlan(admin,second,false);
        assertEquals(List.of("history"),billing.availableFeatures(space,owner));
        assertEquals(List.of("history"),billing.quote(space,owner,second,"").removed());
        assertThrows(org.springframework.dao.DataIntegrityViolationException.class,
            ()->db.update("UPDATE plan_version SET optional_features=ARRAY['planning'] WHERE id=?",first));
        billing.checkout(space,owner,second,"",UUID.randomUUID(),BigDecimal.ZERO,true);
        assertTrue(billing.availableFeatures(space,owner).isEmpty());
        assertThrows(IllegalArgumentException.class,()->family.contact(space,owner,new FamilyHistoryService.Contact("Not entitled",null,null,null,null)));
    }
    @Test void draftPublicationTrialAndExpiryEnforceSelectedModulesWithoutLosingRecords() {
        long admin=account("SUPER_ADMIN"),owner=account("CLIENT"),other=account("CLIENT");
        long space=(long)db.one("SELECT id FROM workspace WHERE owner_id=?",owner).get("id");
        long event=spaces.createEvent(owner,new WorkspaceService.EventForm(space,"WEDDING","Entitlement test","A","B","","Hall",LocalDate.now(),"4000"));
        var filter=new FamilyHistoryService.Filter("",null,null,null,null,null,null,null,null);
        var contact=new FamilyHistoryService.Contact("Family contact",null,null,null,null);
        family.contact(space,owner,contact);
        long key=(long)db.one("SELECT id FROM family_contact WHERE workspace_id=?",space).get("id");
        family.record(space,owner,new FamilyHistoryService.Entry(key,"HISTORICAL","Wedding",LocalDate.now(),"USD","15","CASH","Old book",null,null));
        var page=new InvitationService.PageForm("Family invitation","Hello","Hall",LocalDate.now().plusDays(6),LocalDate.now().plusDays(5));
        invites.publish(event,owner,page);
        long draft=plan(admin,List.of("seating"));
        assertThrows(IllegalArgumentException.class,()->billing.quote(space,owner,draft,""));
        assertThrows(IllegalArgumentException.class,()->plan(admin,List.of("unregistered")));
        assertThrows(AccessDeniedException.class,()->plan(owner,List.of("history")));
        assertEquals(List.of("seating"),platform.planDraft(admin,draft).get("included"));
        platform.publishPlan(admin,draft,false);
        assertThrows(IllegalArgumentException.class,()->platform.savePlan(admin,draft,"BUSINESS","0","USD","MONTH","mutated",5,50,10,50,3,0,List.of("history")));
        var quote=billing.quote(space,owner,draft,"");
        assertEquals(List.of("seating"),quote.included());
        assertEquals(List.of("invitations","planning","history"),quote.removed());
        billing.trial(space,owner,draft,UUID.randomUUID(),true);
        assertThrows(IllegalArgumentException.class,()->invites.draft(event,owner,page));
        assertThrows(IllegalArgumentException.class,()->planning.categorySetting(event,owner,"Entertainment"));
        assertThrows(IllegalArgumentException.class,()->family.contact(space,owner,contact));
        assertThrows(AccessDeniedException.class,()->family.export(space,other,filter));
        assertEquals(1,family.export(space,owner,filter).size());
        seating.saveTable(event,owner,new SeatingService.TableForm(null,"Table A",4,"Hall"));
        db.update("UPDATE workspace_subscription SET ends_at=now()-interval '1 second' WHERE workspace_id=?",space);
        assertThrows(IllegalArgumentException.class,()->seating.saveTable(event,owner,new SeatingService.TableForm(null,"Table B",4,"Hall")));
        assertTrue(seating.export(event,owner).contains("Table A"));
        assertDoesNotThrow(()->reports.workbook(event,owner,OperationsReportService.Report.SEATING));
        assertTrue(db.exists("SELECT id FROM audit_log WHERE event_id=? AND action='OPERATIONS_REPORT_HISTORY_DOWNLOADED'",event));
        invites.unpublish(event,owner);
        long legacy=plan(admin,null);
        platform.publishPlan(admin,legacy,false);
        billing.checkout(space,owner,legacy,"",UUID.randomUUID(),BigDecimal.ZERO,true);
        assertEquals(PlanEntitlements.CATALOG,billing.availableFeatures(space,owner));
        family.contact(space,owner,new FamilyHistoryService.Contact("Another contact",null,null,null,null));
        assertEquals(2,db.rows("SELECT id FROM family_contact WHERE workspace_id=?",space).size());
    }
}
