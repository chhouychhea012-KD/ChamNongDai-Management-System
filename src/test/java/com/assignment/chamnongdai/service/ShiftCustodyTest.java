package com.assignment.chamnongdai.service;

import com.assignment.chamnongdai.repository.Store;
import java.time.LocalDate;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.security.access.AccessDeniedException;
import static org.junit.jupiter.api.Assertions.*;

@SpringBootTest
@EnabledIfEnvironmentVariable(named="RUN_DB_TESTS",matches="true")
class ShiftCustodyTest {
    @Autowired AccountService accounts;
    @Autowired WeddingService weddings;
    @Autowired FinanceService finance;
    @Autowired Store db;
    private record Event(long id,long station,long cashier,long receiver,long outsider) {}
    private Event fixture() {
        String tag=UUID.randomUUID().toString(),email="custodian-"+tag+"@example.test";
        long cashier=accounts.register("Cashier","cashier-"+tag+"@example.test","CustodyFixture123!");
        long receiver=accounts.register("Receiver",email,"CustodyFixture123!");
        long outsider=accounts.register("Outside","outside-"+tag+"@example.test","CustodyFixture123!");
        db.update("UPDATE app_user SET verified_at=now() WHERE id=?",receiver);
        long id=weddings.create(cashier,"Shift custody","A","B","Venue",LocalDate.now(),"4000");
        weddings.member(id,cashier,email,"FINANCE");
        weddings.transition(id,cashier,"PREPARING");weddings.attest(id,cashier,true,true,"Fixture");
        weddings.transition(id,cashier,"READY");weddings.transition(id,cashier,"ACTIVE");
        return new Event(id,(long)db.one("SELECT id FROM station WHERE event_id=?",id).get("id"),cashier,receiver,outsider);
    }
    @Test void ordinaryCloseRecordsProvenanceAndRequiresRealReceiptOnlyFromRecipient() {
        Event e=fixture();
        assertThrows(AccessDeniedException.class,()->finance.open(e.id,e.cashier,e.station,"4","0","Float",e.outsider));
        long shift=finance.open(e.id,e.cashier,e.station,"4","0","Family safe",e.receiver);
        var opening=db.one("SELECT opening_source,opening_from,user_id FROM cashier_shift WHERE id=?",shift);
        assertEquals("Family safe",opening.get("opening_source"));assertEquals(e.receiver,opening.get("opening_from"));assertEquals(e.cashier,opening.get("user_id"));
        assertThrows(AccessDeniedException.class,()->finance.close(e.id,e.cashier,"4","0","",e.outsider,"Outside"));
        finance.close(e.id,e.cashier,"4","0","",e.receiver,"Front safe");
        var closing=db.one("SELECT * FROM final_shift_custody WHERE event_id=?",e.id);
        long count=(long)closing.get("count_id");
        assertEquals("Front safe",closing.get("destination"));assertNull(closing.get("received_at"));
        assertEquals(1L,weddings.blockers(e.id).get("custody_receipts"));
        assertThrows(IllegalArgumentException.class,()->weddings.removeMember(e.id,e.cashier,e.receiver));
        assertThrows(AccessDeniedException.class,()->finance.acknowledgeClosingCash(e.id,e.cashier,count,true));
        assertThrows(AccessDeniedException.class,()->finance.acknowledgeClosingCash(e.id,e.outsider,count,true));
        assertThrows(IllegalArgumentException.class,()->finance.acknowledgeClosingCash(e.id,e.receiver,count,false));
        finance.acknowledgeClosingCash(e.id,e.receiver,count,true);finance.acknowledgeClosingCash(e.id,e.receiver,count,true);
        assertEquals(0L,weddings.blockers(e.id).get("custody_receipts"));
        assertEquals(1,db.rows("SELECT * FROM shift_custody_receipt WHERE count_id=?",count).size());
        assertThrows(IllegalArgumentException.class,()->finance.retainClosingCash(e.id,e.cashier,count,"Wrong recipient",true));
        weddings.removeMember(e.id,e.cashier,e.receiver);
        assertTrue(db.exists("SELECT count_id FROM shift_custody_receipt WHERE count_id=? AND received_by=?",count,e.receiver));
        assertFalse(db.exists("SELECT id FROM ledger_entry WHERE event_id=?",e.id));
        assertFalse(db.exists("SELECT id FROM custody_movement WHERE event_id=?",e.id));
    }
    @Test void denominationVarianceKeepsFinalDeclarationAndAllowsCashierToWithdrawUndeliveredHandoff() {
        Event e=fixture();
        long shift=finance.open(e.id,e.cashier,e.station,"5","0","Float",null);
        var notes=new BanknoteCount();notes.getUsdNotes().put(1,"4");
        finance.closeWithNotes(e.id,e.cashier,notes,"One dollar short",e.receiver,"Count room");
        assertFalse(db.exists("SELECT count_id FROM final_shift_custody WHERE event_id=?",e.id));
        finance.reviewShift(e.id,e.receiver,shift,false,"Count again");
        notes.getUsdNotes().put(1,"5");
        finance.closeWithNotes(e.id,e.cashier,notes,"",e.receiver,"Count room");
        long count=(long)db.one("SELECT count_id FROM final_shift_custody WHERE event_id=?",e.id).get("count_id");
        assertEquals(2,db.rows("SELECT id FROM shift_count WHERE event_id=? AND holder_id=?",e.id,e.receiver).size());
        assertThrows(AccessDeniedException.class,()->finance.retainClosingCash(e.id,e.receiver,count,"Still held",true));
        finance.retainClosingCash(e.id,e.cashier,count,"Recipient left before pickup",true);
        assertThrows(AccessDeniedException.class,()->finance.acknowledgeClosingCash(e.id,e.receiver,count,true));
        var corrected=db.one("SELECT * FROM final_shift_custody WHERE count_id=?",count);
        assertEquals(e.cashier,corrected.get("holder_id"));assertNull(corrected.get("received_at"));assertNotNull(corrected.get("withdrawn_at"));
        assertEquals(0L,weddings.blockers(e.id).get("custody_receipts"));
        finance.open(e.id,e.cashier,e.station,"0","0");finance.close(e.id,e.cashier,"0","0","");
        assertEquals(1,db.rows("SELECT count_id FROM final_shift_custody WHERE event_id=?",e.id).size());
    }
}
