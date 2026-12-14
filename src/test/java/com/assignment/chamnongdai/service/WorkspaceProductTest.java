package com.assignment.chamnongdai.service;

import com.assignment.chamnongdai.repository.Store;
import java.time.LocalDate;
import java.util.*;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.security.access.AccessDeniedException;
import static org.junit.jupiter.api.Assertions.*;

@SpringBootTest
@EnabledIfEnvironmentVariable(named="RUN_DB_TESTS",matches="true")
class WorkspaceProductTest {
    @Autowired Store db;
    @Autowired AccountService accounts;
    @Autowired WorkspaceService workspaces;
    @Autowired WeddingService weddings;
    @Autowired FamilyHistoryService history;
    @Autowired CeremonyService ceremonies;
    @Autowired EventRoleService roles;
    @Autowired ExportJobService exports;
    @Autowired FinanceService finance;
    @Autowired CustodyService custody;
    @Autowired ItemCustodyService items;
    @Autowired com.assignment.chamnongdai.security.Access access;
    private static final String PASSWORD="PrivateFixturePassword123!";
    private long user(String prefix) {return accounts.register(prefix,prefix+"-"+UUID.randomUUID()+"@example.test",PASSWORD);}
    private String email(long id){return (String)db.one("SELECT email FROM app_user WHERE id=?",id).get("email");}
    private long key(String query,Object...args){return ((Number)db.one(query,args).get("id")).longValue();}
    @Test void invitationMustMatchVerifiedIdentityAndTransferRequiresConsent() {
        long owner=user("family"),recipient=user("recipient"),stranger=user("stranger");
        long id=workspaces.create(owner,new WorkspaceService.Profile("Household","FAMILY","km","KHR",null,null));
        String code=workspaces.invite(id,owner,email(recipient),"MEMBER");
        long invite=key("SELECT id FROM workspace_invite WHERE workspace_id=?",id);
        assertEquals(IdentityService.digest(code),db.one("SELECT token_digest FROM workspace_invite WHERE id=?",invite).get("token_digest"));
        assertThrows(IllegalArgumentException.class,()->workspaces.respond(invite,recipient,true,code));
        db.update("UPDATE app_user SET verified_at=now() WHERE id IN (?,?)",recipient,stranger);
        assertThrows(IllegalArgumentException.class,()->workspaces.respond(invite,stranger,true,code));
        String replacement=workspaces.reissue(id,owner,invite);
        assertNotEquals(code,replacement);
        assertThrows(IllegalArgumentException.class,()->workspaces.respond(invite,recipient,true,code));
        assertThrows(IllegalArgumentException.class,()->workspaces.respond(invite,recipient,true,null));
        workspaces.respond(invite,recipient,true,replacement);
        assertThrows(IllegalArgumentException.class,()->workspaces.respond(invite,recipient,true,replacement));
        assertThrows(IllegalArgumentException.class,()->workspaces.reissue(id,owner,invite));
        assertThrows(AccessDeniedException.class,()->history.directory(id,recipient,"",1));
        workspaces.member(id,owner,recipient,"ALLOW_HISTORY");
        assertDoesNotThrow(()->history.directory(id,recipient,"",1));
        assertThrows(IllegalArgumentException.class,()->workspaces.transfer(id,owner,recipient,"incorrect"));
        workspaces.transfer(id,owner,recipient,PASSWORD);
        long transfer=key("SELECT id FROM workspace_transfer WHERE workspace_id=?",id);
        assertThrows(AccessDeniedException.class,()->workspaces.decideTransfer(id,owner,transfer,"ACCEPTED"));
        workspaces.decideTransfer(id,recipient,transfer,"ACCEPTED");
        assertEquals("OWNER",workspaces.scope(id,recipient,false).get("access_role"));
        assertEquals("ADMIN",workspaces.scope(id,owner,false).get("access_role"));
    }

    @Test void workspaceExpiryReissueDeclineAndRevocationStayInScope() {
        long owner=user("inviter"),other=user("other"),recipient=user("invitee");
        db.update("UPDATE app_user SET verified_at=now() WHERE id=?",recipient);
        var profile=new WorkspaceService.Profile("Invite lifecycle","FAMILY","en","USD",null,null);
        long id=workspaces.create(owner,profile),foreign=workspaces.create(other,profile);
        String first=workspaces.invite(id,owner,email(recipient),"ADMIN");
        long invite=key("SELECT id FROM workspace_invite WHERE workspace_id=?",id);
        assertThrows(AccessDeniedException.class,()->workspaces.reissue(id,other,invite));
        assertThrows(IllegalArgumentException.class,()->workspaces.reissue(foreign,other,invite));
        assertThrows(IllegalArgumentException.class,()->workspaces.revoke(foreign,other,invite));
        db.update("UPDATE workspace_invite SET expires_at=now()-interval '1 minute' WHERE id=?",invite);
        assertThrows(IllegalArgumentException.class,()->workspaces.respond(invite,recipient,true,first));
        String revived=workspaces.reissue(id,owner,invite);
        workspaces.respond(invite,recipient,false,revived);
        assertThrows(AccessDeniedException.class,()->workspaces.scope(id,recipient,false));
        String second=workspaces.invite(id,owner,email(recipient),"MEMBER");
        long next=key("SELECT id FROM workspace_invite WHERE workspace_id=? AND status='PENDING'",id);
        workspaces.revoke(id,owner,next);
        assertThrows(IllegalArgumentException.class,()->workspaces.respond(next,recipient,true,second));
        assertThrows(IllegalArgumentException.class,()->workspaces.reissue(id,owner,next));
        long legacy=db.insert("INSERT INTO workspace_invite(workspace_id,email,role,invited_by,expires_at) VALUES(?,?,'MEMBER',?,now()+interval '1 day')",id,email(recipient),owner);
        assertThrows(IllegalArgumentException.class,()->workspaces.respond(legacy,recipient,true,null));
        workspaces.respond(legacy,recipient,true,workspaces.reissue(id,owner,legacy));
        workspaces.member(id,owner,recipient,"MAKE_ADMIN");
        assertEquals("ADMIN",workspaces.scope(id,recipient,false).get("access_role"));
        assertThrows(AccessDeniedException.class,()->workspaces.member(id,recipient,owner,"REMOVE"));
        workspaces.member(id,owner,recipient,"MAKE_MEMBER");
        assertEquals("MEMBER",workspaces.scope(id,recipient,false).get("access_role"));
        assertThrows(AccessDeniedException.class,()->workspaces.edit(id,recipient,profile));
        workspaces.transfer(id,owner,recipient,PASSWORD);
        workspaces.member(id,owner,recipient,"REMOVE");
        assertTrue(db.exists("SELECT 1 FROM workspace_transfer WHERE workspace_id=? AND status='REVOKED'",id));
        assertThrows(AccessDeniedException.class,()->workspaces.scope(id,recipient,false));
    }

    @Test void memberRoleChangeProtectsShiftsPendingHandoverAndNamedCashBalances() {
        long owner=user("custodyowner"),member=user("custodyrecipient"),other=user("thirdparty");
        db.update("UPDATE app_user SET verified_at=now() WHERE id IN (?,?)",member,other);
        long event=weddings.create(owner,"Custody role changes","A","B","Venue",LocalDate.now(),"4000");
        long foreign=weddings.create(other,"Separate event","A","B","Venue",LocalDate.now(),"4000");
        weddings.member(event,owner,email(member),"FINANCE");
        assertThrows(AccessDeniedException.class,()->weddings.changeMemberRole(event,other,member,"FINANCE","VIEWER"));
        assertThrows(IllegalArgumentException.class,()->weddings.changeMemberRole(foreign,other,member,"FINANCE","VIEWER"));
        assertThrows(IllegalArgumentException.class,()->weddings.changeMemberRole(event,owner,member,"VIEWER","CASHIER"));
        weddings.transition(event,owner,"PREPARING");weddings.attest(event,owner,true,true,"Fixture rehearsal");
        weddings.transition(event,owner,"READY");weddings.transition(event,owner,"ACTIVE");
        long station=key("SELECT id FROM station WHERE event_id=?",event);
        weddings.changeMemberRole(event,owner,member,"FINANCE","CASHIER");
        finance.open(event,member,station,"0","0");
        assertThrows(IllegalArgumentException.class,()->weddings.removeMember(event,owner,member));
        finance.close(event,member,"0","0","");
        weddings.changeMemberRole(event,owner,member,"CASHIER","FINANCE");
        finance.open(event,owner,station,"7","0");
        custody.create(event,owner,"Family treasury",member);
        long account=key("SELECT id FROM custody_account WHERE event_id=?",event);
        custody.request(event,owner,null,account,null,"","USD","7","Deposit",UUID.randomUUID());
        long transfer=key("SELECT id FROM handover WHERE event_id=?",event);
        assertThrows(IllegalArgumentException.class,()->weddings.removeMember(event,owner,member));
        assertThrows(IllegalArgumentException.class,()->weddings.member(event,owner,email(member),"RECEPTION"));
        custody.acknowledge(event,member,transfer);
        custody.review(event,member,transfer,true);
        assertThrows(IllegalArgumentException.class,()->weddings.changeMemberRole(event,owner,member,"FINANCE","VIEWER"));
        custody.request(event,member,account,null,null,"Family safe","USD","7","Delivered",UUID.randomUUID());
        custody.review(event,owner,key("SELECT id FROM handover WHERE source_account=?",account),true);
        weddings.changeMemberRole(event,owner,member,"FINANCE","VIEWER");
        assertThrows(AccessDeniedException.class,()->access.permission(event,member,"report.read"));
        assertThrows(AccessDeniedException.class,()->custody.request(event,owner,null,account,null,"","USD","1","Deposit",UUID.randomUUID()));
        weddings.removeMember(event,owner,member);
        assertThrows(AccessDeniedException.class,()->access.eventRole(event,member));
        assertTrue(db.exists("SELECT id FROM handover WHERE id=? AND acknowledged_by=? AND confirmed_by=?",transfer,member,member));
        assertTrue(db.exists("SELECT id FROM cashier_shift WHERE event_id=? AND user_id=? AND status='CLOSED'",event,member));
    }

    @Test void itemCustodyRemainsWithAuthorizedHandlersUntilDeliveryAndReturn() {
        long owner=user("itemowner"),recipient=user("itemreceiver");
        db.update("UPDATE app_user SET verified_at=now() WHERE id=?",recipient);
        long event=weddings.create(owner,"Held item","A","B","Venue",LocalDate.now(),"4000");
        weddings.member(event,owner,email(recipient),"MANAGER");
        weddings.transition(event,owner,"PREPARING");weddings.attest(event,owner,true,true,"Item count");
        weddings.transition(event,owner,"READY");weddings.transition(event,owner,"ACTIVE");
        long guest=weddings.guest(event,owner,null,"Guest",null,"SHARED",null,1,false);
        long gift=finance.record(event,owner,guest,UUID.randomUUID().toString(),"0","0","0","0",null,"","","Tray","");
        long item=key("SELECT id FROM gift_item WHERE gift_id=?",gift);
        long transfer=items.request(event,owner,new ItemCustodyService.Request(item,recipient,"HANDOVER",1,"Move tray","Desk",UUID.randomUUID()));
        assertThrows(IllegalArgumentException.class,()->weddings.changeMemberRole(event,owner,recipient,"MANAGER","FINANCE"));
        items.decide(event,recipient,transfer,"ACCEPTED","");
        assertThrows(IllegalArgumentException.class,()->weddings.removeMember(event,owner,recipient));
        long back=items.request(event,recipient,new ItemCustodyService.Request(item,owner,"RETURN",1,"Return tray","Desk",UUID.randomUUID()));
        items.decide(event,owner,back,"ACCEPTED","");
        weddings.changeMemberRole(event,owner,recipient,"MANAGER","FINANCE");
        assertTrue(db.exists("SELECT 1 FROM item_transfer_decision WHERE transfer_id=? AND actor_id=?",transfer,recipient));
    }

    @Test void exportedWorkbookRequiresCurrentGrantEvenAfterCompletion() {
        long owner=user("owner"),viewer=user("viewer");
        long event=weddings.create(owner,"Report access","A","B","Venue",LocalDate.now(),"4000");
        assertThrows(IllegalArgumentException.class,()->weddings.member(event,owner,email(viewer),"VIEWER"));
        db.update("UPDATE app_user SET verified_at=now() WHERE id=?",viewer);
        weddings.member(event,owner,email(viewer),"VIEWER");
        assertThrows(AccessDeniedException.class,()->exports.list(event,viewer));
        roles.save(event,owner,null,"Accountant","Read only",Set.of("report.read","report.export"));
        long role=key("SELECT id FROM event_read_role WHERE event_id=?",event);
        roles.assign(event,owner,viewer,role);
        UUID id=UUID.randomUUID();
        exports.queue(event,viewer,id,"","ALL");
        exports.queue(event,viewer,id,"","ALL");
        assertThrows(IllegalArgumentException.class,()->exports.queue(event,viewer,id,"different","ALL"));
        for(int i=0;i<10&&!db.exists("SELECT 1 FROM report_export_job WHERE id=? AND status='READY'",id);i++) {
            exports.work();
            try { Thread.sleep(100); } catch(InterruptedException ex){Thread.currentThread().interrupt();fail(ex);}
        }
        assertEquals((byte)'P',exports.download(event,viewer,id)[0]);
        assertEquals(2,key("""
                SELECT count(*) AS id FROM audit_log WHERE event_id=? AND actor_id=? AND created_at IS NOT NULL
                AND action IN ('REPORT_EXPORTED','EXPORT_DOWNLOADED') AND detail::jsonb->>'report'='QUEUED_GIFT_BOOK'
                AND detail::jsonb->>'format'='XLSX' AND detail::jsonb->'filters'->>'side'='ALL'
                AND (detail::jsonb->>'rowCount')::int=(SELECT rows_exported FROM report_export_job WHERE id=?)
                """,event,viewer,id));
        roles.assign(event,owner,viewer,null);
        assertThrows(AccessDeniedException.class,()->exports.download(event,viewer,id));
        assertThrows(IllegalArgumentException.class,()->exports.download(event,owner,id));
        roles.assign(event,owner,viewer,role);
        db.update("UPDATE report_export_job SET expires_at=now()-interval '1 second' WHERE id=?",id);
        assertThrows(IllegalArgumentException.class,()->exports.download(event,viewer,id));
        exports.work();
        assertTrue(db.exists("SELECT id FROM report_export_job WHERE id=? AND status='EXPIRED' AND workbook IS NULL",id));
    }

    @Test void typeFieldsAndMixedCurrencyCaptureEnforceChosenConfiguration() {
        long owner=user("settings");
        long event=weddings.create(owner,"Typed profile","A","B","Venue",LocalDate.now(),"4000");
        long field=db.insert("INSERT INTO ceremony_field(ceremony_code,code,label,kind,position) VALUES('WEDDING',?,'Duration','NUMBER',1)",
            "D"+UUID.randomUUID().toString().replace("-","").substring(0,20));
        ceremonies.fieldValue(event,owner,field,"2.5");
        assertThrows(IllegalArgumentException.class,()->ceremonies.fieldValue(event,owner,field,"many"));
        ceremonies.settings(event,owner,new CeremonyService.Settings(false,true,"KHR","km",false,null,null,null,12));
        assertEquals(false,db.one("SELECT accept_usd FROM wedding WHERE id=?",event).get("accept_usd"));
    }
}
