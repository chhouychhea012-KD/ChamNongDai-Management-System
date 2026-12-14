package com.assignment.chamnongdai.service;

import com.assignment.chamnongdai.repository.Store;
import java.time.LocalDate;
import java.util.Map;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.transaction.annotation.Transactional;
import static org.junit.jupiter.api.Assertions.*;

@SpringBootTest
@Transactional
@EnabledIfEnvironmentVariable(named="RUN_DB_TESTS",matches="true")
class ScopedSettingsTest {
    @Autowired Store db;
    @Autowired ScopedSettings display;
    @Autowired SettingsGovernance policy;
    @Autowired WorkspaceService spaces;
    @Autowired WeddingService weddings;
    @Autowired FinanceService finance;
    @Autowired NotificationService notices;

    record User(long id,String email){}
    User user(String role){
        String email=UUID.randomUUID()+"@example.test";
        return new User(db.insert("INSERT INTO app_user(display_name,email,password_hash,role,verified_at) VALUES('Settings fixture',?,'fixture',?,now())",email,role),email);
    }
    long event(User owner){
        return weddings.create(owner.id(),"Policy event","A","B","Hall",LocalDate.now(),"4000");
    }
    Map<String,String> preferences(User user,long event){
        var req=new MockHttpServletRequest();
        req.setUserPrincipal(user::email);
        req.setServletPath("/events/"+event+"/dashboard");
        return display.requestValues(req);
    }
    @Test void scopedPresentationUsesOnlyAccessibleContextsAndAuditsConfirmedResets(){
        var owner=user("CLIENT");var stranger=user("CLIENT");var admin=user("SUPER_ADMIN");
        long workspace=spaces.create(owner.id(),new WorkspaceService.Profile("Family table","FAMILY","en","USD",null,null));
        long event=spaces.createEvent(owner.id(),new WorkspaceService.EventForm(workspace,"WEDDING","Day","A","B",null,"Hall",LocalDate.now(),"4000"));
        var global=new ScopedSettings.Scope("PLATFORM",0);
        var household=new ScopedSettings.Scope("WORKSPACE",workspace);
        var ceremony=new ScopedSettings.Scope("EVENT",event);
        var person=new ScopedSettings.Scope("USER",owner.id());
        display.change(global,admin.id(),"timezone","Europe/Paris",false,false);
        display.change(household,owner.id(),"timezone","Asia/Phnom_Penh",false,false);
        display.change(household,owner.id(),"locale","km",false,false);
        display.change(ceremony,owner.id(),"date_style","DMY",false,false);
        display.change(ceremony,owner.id(),"timezone","America/New_York",false,false);
        assertEquals("America/New_York",preferences(owner,event).get("timezone"));
        assertEquals("Europe/Paris",preferences(stranger,event).get("timezone"));
        assertEquals("km",preferences(owner,event).get("locale"));
        assertEquals("DMY",preferences(owner,event).get("date_style"));
        display.change(person,owner.id(),"timezone","Etc/UTC",false,false);
        display.change(person,owner.id(),"number_style","KHMER",false,false);
        assertEquals("Etc/UTC",preferences(owner,event).get("timezone"));
        assertEquals("KHMER",preferences(owner,event).get("number_style"));
        assertThrows(IllegalArgumentException.class,()->display.change(person,owner.id(),"timezone",null,true,false));
        assertThrows(AccessDeniedException.class,()->display.change(person,stranger.id(),"locale","km",false,false));
        assertThrows(AccessDeniedException.class,()->display.change(ceremony,stranger.id(),"locale","km",false,false));
        display.change(person,owner.id(),"timezone",null,true,true);
        assertEquals("America/New_York",preferences(owner,event).get("timezone"));
        display.change(ceremony,owner.id(),"timezone",null,true,true);
        assertEquals("Asia/Phnom_Penh",preferences(owner,event).get("timezone"));
        assertTrue(db.exists("""
            SELECT id FROM display_setting_change WHERE scope='EVENT' AND target=? AND actor=? AND setting='timezone'
            AND operation='RESET' AND value IS NULL AND effective_before='America/New_York' AND effective_after='Asia/Phnom_Penh' AND effective_at IS NOT NULL
            """,event,owner.id()));
    }
    @Test void catalogChangesPreserveLocalizedUsedNamesAndFinancialOptionsOnEarlierEvents(){
        var owner=user("CLIENT");var admin=user("SUPER_ADMIN");long earlier=event(owner);
        assertThrows(AccessDeniedException.class,()->policy.preset(owner.id(),"RELATION","NEAR","Neighbor","អ្នកជិតខាង",true));
        policy.preset(admin.id(),"RELATION","NEAR","Nearby","អ្នកជិតខាង",true);
        policy.apply(earlier,owner.id());
        policy.preset(admin.id(),"RELATION","NEAR","Neighbor","អ្នកជិតខាង",false);
        policy.preset(admin.id(),"METHOD","BANK","Bank transfer","ធនាគារ",false);
        policy.preset(admin.id(),"CURRENCY","USD","US dollar","ដុល្លារ",false);
        assertThrows(IllegalArgumentException.class,()->policy.preset(admin.id(),"CURRENCY","KHR","Riel","រៀល",false));
        assertThrows(IllegalArgumentException.class,()->policy.preset(admin.id(),"METHOD","OTHER","Other","ផ្សេង",true));
        long later=event(owner);policy.apply(later,owner.id());policy.apply(earlier,owner.id());
        assertTrue(db.exists("SELECT id FROM guest_relationship WHERE event_id=? AND master_code='NEAR' AND label='Nearby' AND name_km='អ្នកជិតខាង'",earlier));
        assertFalse(db.exists("SELECT id FROM guest_relationship WHERE event_id=? AND master_code='NEAR'",later));
        assertTrue(SettingsGovernance.paymentMethods(db,earlier).contains("BANK"));
        assertFalse(SettingsGovernance.paymentMethods(db,later).contains("BANK"));
        assertTrue(db.exists("SELECT id FROM wedding WHERE id=? AND accept_khr AND NOT accept_usd AND base_currency='KHR'",later));
        assertTrue(db.exists("SELECT id FROM master_preset_revision WHERE actor=? AND code='NEAR' AND before_value->>'name_en'='Nearby' AND after_value->>'active'='false'",admin.id()));
    }
    @Test void receiptPrefixAndExactCountReviewAreVersionedAndLockedAfterActivation(){
        var owner=user("CLIENT");var checker=user("CLIENT");long event=event(owner);
        weddings.member(event,owner.id(),checker.email(),"FINANCE");
        policy.financial(event,owner.id(),"WED","ALL_COUNTS",false,false);
        assertThrows(IllegalArgumentException.class,()->policy.financial(event,owner.id(),null,null,true,false));
        policy.financial(event,owner.id(),null,null,true,true);
        policy.financial(event,owner.id(),"BOOK","ALL_COUNTS",false,false);
        weddings.transition(event,owner.id(),"PREPARING");
        weddings.attest(event,owner.id(),true,true,"Local verification");
        weddings.transition(event,owner.id(),"READY");weddings.transition(event,owner.id(),"ACTIVE");
        assertThrows(IllegalArgumentException.class,()->policy.financial(event,owner.id(),"OTHER","VARIANCE",false,false));
        long guest=weddings.guest(event,owner.id(),null,"Family","", "SHARED",null,1,false);
        long gift=finance.record(event,owner.id(),guest,UUID.randomUUID().toString(),"0","0","0","0","BANK","","","Vase","");
        assertEquals("BOOK-"+event+"-"+gift,db.one("SELECT receipt_code FROM gift_receipt WHERE gift_id=?",gift).get("receipt_code"));
        long station=(long)db.one("SELECT id FROM station WHERE event_id=?",event).get("id");
        long shift=finance.open(event,owner.id(),station,"0","0");
        finance.close(event,owner.id(),"0","0","");
        assertTrue(db.exists("SELECT id FROM cashier_shift WHERE id=? AND status='REVIEW'",shift));
        assertThrows(IllegalArgumentException.class,()->finance.reviewShift(event,owner.id(),shift,true,""));
        finance.reviewShift(event,checker.id(),shift,true,"");
        assertTrue(db.exists("SELECT id FROM cashier_shift WHERE id=? AND reviewed_by=? AND status='CLOSED'",shift,checker.id()));
        assertTrue(db.exists("SELECT id FROM event_policy_revision WHERE event_id=? AND actor=? AND after_value->>'receipt_prefix'='BOOK' AND effective_at IS NOT NULL",event,owner.id()));
    }
    @Test void scopedNoticeLanguageAndRetentionPreserveOnlyExpiredArchivedTextAndDeduplication(){
        var owner=user("CLIENT");var stranger=user("CLIENT");long event=event(owner);
        display.change(new ScopedSettings.Scope("EVENT",event),owner.id(),"locale","km",false,false);
        assertEquals("km",db.one("SELECT notice_display_value(?,?,'locale') AS language",owner.id(),event).get("language"));
        assertEquals("en",db.one("SELECT notice_display_value(?,?,'locale') AS language",stranger.id(),event).get("language"));
        display.change(new ScopedSettings.Scope("USER",owner.id()),owner.id(),"locale","en",false,false);
        assertEquals("en",db.one("SELECT notice_display_value(?,?,'locale') AS language",owner.id(),event).get("language"));
        long old=notice(owner,"old"),recent=notice(owner,"recent"),unarchived=notice(owner,"unarchived");
        long withheld=notice(owner,"withheld");
        for(long id:new long[]{old,recent,withheld,unarchived}) notices.update(id,owner.id(),"ARCHIVE");
        db.update("UPDATE user_notice SET archived_at=now()-interval '45 days' WHERE id IN (?,?,?)",old,withheld,unarchived);
        notices.update(unarchived,owner.id(),"RESTORE");
        db.update("INSERT INTO notice_delivery(notice_id,recipient,status) VALUES(?,?,'DEAD_LETTER')",withheld,owner.id());
        new NoticeRetention(db,0).expire();
        assertNull(db.one("SELECT redacted_at FROM user_notice WHERE id=?",old).get("redacted_at"));
        var retention=new NoticeRetention(db,30);retention.expire();retention.expire();
        assertTrue(db.exists("SELECT id FROM user_notice WHERE id=? AND source_key='old' AND archived AND message='Archived notice text expired.' AND redacted_at IS NOT NULL",old));
        for(long id:new long[]{recent,unarchived,withheld})
            assertTrue(db.exists("SELECT id FROM user_notice WHERE id=? AND message='Original notice' AND redacted_at IS NULL",id));
    }
    long notice(User owner,String source){
        return db.insert("INSERT INTO user_notice(recipient,message,source_key) VALUES(?,'Original notice',?)",owner.id(),source);
    }
}
