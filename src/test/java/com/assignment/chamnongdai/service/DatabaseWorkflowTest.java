package com.assignment.chamnongdai.service;
import com.assignment.chamnongdai.repository.Store;
import com.assignment.chamnongdai.security.Access;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import java.time.LocalDate;
import java.math.BigDecimal;
import java.util.UUID;
import static org.junit.jupiter.api.Assertions.*;
@SpringBootTest
@EnabledIfEnvironmentVariable(named="RUN_DB_TESTS",matches="true")
class DatabaseWorkflowTest {
    @Autowired AccountService accounts; @Autowired WeddingService wedding; @Autowired FinanceService finance; @Autowired Store db; @Autowired Access access;
    @Autowired StationRateService stationRates; @Autowired BankService banking; @Autowired CustodyService custody;
    private void assignVerified(long event,long owner,String email,String role) {
        db.update("UPDATE app_user SET verified_at=now() WHERE email=?",email);
        wedding.member(event,owner,email,role);
    }
    @Test
    void failedAccountAuditRollsBackAccountCreation() {
        String email = "audit-" + UUID.randomUUID() + "@example.test";
        assertThrows(org.springframework.dao.DataIntegrityViolationException.class,
                () -> accounts.createManagedAccount(-1, "Test account", email, "LocalTestPassword123!", "ADMIN"));
        assertFalse(db.exists("SELECT id FROM app_user WHERE email=?", email));
    }

    @Test
    void directoryManagementPreservesGiftAndShiftHistory() {
        String suffix = UUID.randomUUID().toString();
        long owner = accounts.register("Owner", "directory-" + suffix + "@example.test", "LocalTestPassword123!");
        long event = wedding.create(owner, "Directory test", "A", "B", "Venue", LocalDate.now(), "4000");
        wedding.group(event, owner, "Family");
        long group = id("SELECT id FROM guest_group WHERE event_id=?", event);
        wedding.renameGroup(event, owner, group, "Friends");
        long guest = wedding.guest(event, owner, null, "Guest", "", "SHARED", group, 1, false);
        assertThrows(IllegalArgumentException.class, () -> wedding.deleteGroup(event, owner, group));
        wedding.guest(event, owner, guest, "Renamed guest", "", "BRIDE", null, 2, false);
        wedding.deleteGroup(event, owner, group);
        assertFalse(db.exists("SELECT id FROM guest_group WHERE id=?", group));

        long station = id("SELECT id FROM station WHERE event_id=?", event);
        wedding.renameStation(event, owner, station, "Front desk");
        String reviewerEmail="review-"+suffix+"@example.test";
        accounts.register("Finance",reviewerEmail,"LocalTestPassword123!");
        wedding.transition(event, owner, "PREPARING");
        assertThrows(IllegalArgumentException.class,()->wedding.transition(event,owner,"READY"));
        assignVerified(event,owner,reviewerEmail,"FINANCE");
        wedding.attest(event,owner,true,true,"Fixture procedure rehearsal");
        wedding.transition(event,owner,"READY");
        wedding.transition(event, owner, "ACTIVE");
        assertThrows(IllegalArgumentException.class, () -> wedding.deleteStation(event, owner, station));
        wedding.station(event, owner, "Temporary");
        long extra = id("SELECT id FROM station WHERE name='Temporary' AND event_id=?", event);
        finance.open(event, owner, station, "0", "0");
        finance.record(event, owner, guest, UUID.randomUUID().toString(), "1", "0", "0", "0",
                "BANK", "", "", "", "");
        assertThrows(IllegalArgumentException.class, () -> wedding.deleteStation(event, owner, station));
        assertThrows(IllegalArgumentException.class, () -> wedding.deleteGuest(event, owner, guest));
        wedding.deleteStation(event, owner, extra);
        long unused = wedding.guest(event, owner, null, "Unused", "", "SHARED", null, 1, false);
        wedding.deleteGuest(event, owner, unused);
        assertFalse(db.exists("SELECT id FROM guest WHERE id=?", unused));
        assertEquals("Renamed guest", db.one("SELECT giver_name FROM gift WHERE event_id=?", event).get("giver_name"));
        assertEquals("Front desk", db.one("SELECT name FROM station WHERE id=?", station).get("name"));
    }

    @Test void separateDigitalLinesReplayInAnyOrderAndVerifyIndependently(){
        String suffix=UUID.randomUUID().toString(),email="multi-review-"+suffix+"@example.test";
        long owner=accounts.register("Owner","multi-"+suffix+"@example.test","LocalTestPassword123!");
        long reviewer=accounts.register("Reviewer",email,"LocalTestPassword123!");
        long event=wedding.create(owner,"Multiple transfers","A","B","Venue",LocalDate.now(),"4000");
        assignVerified(event,owner,email,"FINANCE");
        long station=id("SELECT id FROM station WHERE event_id=?",event);
        long account=banking.register(event,owner,"ABA",suffix+"1111","USD");
        long second=banking.register(event,owner,"ABA",suffix+"2222","USD");
        long riel=banking.register(event,owner,"ABA",suffix+"3333","KHR");
        for(long destination:java.util.List.of(account,second,riel))banking.verifyAccount(event,reviewer,destination);
        long guest=wedding.guest(event,owner,null,"Giver",null,"SHARED",null,1,false);
        wedding.transition(event,owner,"PREPARING");wedding.attest(event,owner,true,true,"Rehearsal");
        wedding.transition(event,owner,"READY");wedding.transition(event,owner,"ACTIVE");
        finance.open(event,owner,station,"0","0");
        var qr=DigitalPaymentLine.additional("QR","USD","4.25",Long.toString(account),"envelope, A");
        var khr=DigitalPaymentLine.additional("BANK","KHR","5000",Long.toString(riel),"riel line");
        String key=UUID.randomUUID().toString();
        var digits=java.util.List.of(qr,khr);
        long gift=finance.record(event,owner,guest,key,"2","0","3","0","BANK","base","","","",second,null,digits);
        assertEquals(gift,finance.record(event,owner,guest,key,"2.00","0","3.00","0","BANK","base","","","",second,null,digits.reversed()));
        var wrong=DigitalPaymentLine.additional("QR","USD","4.25",Long.toString(second),"envelope, A");
        assertThrows(IllegalArgumentException.class,()->finance.record(event,owner,guest,key,"2","0","3","0","BANK","base","","","",second,null,java.util.List.of(wrong,khr)));
        assertThrows(IllegalArgumentException.class,()->finance.record(event,owner,guest,key,"2","0","3","0","BANK","base","","","",second,null,java.util.List.of(qr)));
        assertEquals(1,((Number)db.one("SELECT count(*) n FROM gift_receipt WHERE gift_id=?",gift).get("n")).intValue());
        assertEquals(4,((Number)db.one("SELECT count(*) n FROM payment WHERE gift_id=?",gift).get("n")).intValue());
        assertEquals(1,((Number)db.one("SELECT count(*) n FROM ledger_entry WHERE event_id=?",event).get("n")).intValue());
        var initial=db.one("SELECT usd,pending_usd,pending_khr FROM gift_receipt WHERE gift_id=?",gift);
        assertEquals(0,new BigDecimal("7.25").compareTo((BigDecimal)initial.get("pending_usd")));
        assertEquals(5000,((Number)initial.get("pending_khr")).intValue());
        long payment=id("SELECT id FROM payment WHERE gift_id=? AND method='QR'",gift);
        banking.statement(event,reviewer,account,"envelope, A","4.25",LocalDate.now());
        finance.verify(event,reviewer,payment,true,"Verified first transfer");
        assertEquals(2,((Number)db.one("SELECT count(*) n FROM payment WHERE gift_id=? AND status='PENDING'",gift).get("n")).intValue());
        var latest=db.one("SELECT usd,pending_usd FROM gift_receipt WHERE gift_id=? ORDER BY version DESC LIMIT 1",gift);
        assertEquals(0,new BigDecimal("6.25").compareTo((BigDecimal)latest.get("usd")));
        assertEquals(3,((Number)latest.get("pending_usd")).intValue());
        var mismatched=DigitalPaymentLine.additional("BANK","KHR","4000",Long.toString(account),"wrong currency");
        assertThrows(IllegalArgumentException.class,()->finance.record(event,owner,guest,UUID.randomUUID().toString(),
                "1","0","0","0",null,"","","","",null,null,java.util.List.of(mismatched)));
        assertThrows(IllegalArgumentException.class,()->finance.record(event,owner,guest,UUID.randomUUID().toString(),
                "0","0","0","0",null,"","","","",null,null,java.util.Collections.nCopies(11,qr)));
        assertThrows(org.springframework.dao.DataIntegrityViolationException.class,()->finance.record(event,owner,guest,UUID.randomUUID().toString(),
                "1","0","0","0",null,"","","","",null,null,java.util.List.of(qr)));
        assertEquals(1,((Number)db.one("SELECT count(*) n FROM gift WHERE event_id=?",event).get("n")).intValue());
        assertEquals(2,((Number)db.one("SELECT count(*) n FROM ledger_entry WHERE event_id=?",event).get("n")).intValue());
        String oldKey=UUID.randomUUID().toString();
        long older=finance.record(event,owner,guest,oldKey,"0","0","2","0","BANK","legacy reference","","","",account,null);
        String oldHash=GiftInput.parse(guest,"0","0","2","0","BANK","legacy reference","","","").fingerprint();
        db.update("UPDATE gift SET request_hash=? WHERE id=?",oldHash,older);
        assertEquals(older,finance.record(event,owner,guest,oldKey,"0","0","2.00","0","BANK","legacy reference","","","",account,null));
        assertThrows(IllegalArgumentException.class,()->finance.record(event,owner,guest,oldKey,"0","0","2","0","BANK","legacy reference","","","",second,null));
        var atFirst=DigitalPaymentLine.additional("QR","USD","5",Long.toString(account),"shared reference");
        var atSecond=DigitalPaymentLine.additional("QR","USD","5",Long.toString(second),"shared reference");
        String separateKey=UUID.randomUUID().toString();
        long shared=finance.record(event,owner,guest,separateKey,"0","0","0","0",null,"","","","",null,null,java.util.List.of(atFirst,atSecond));
        assertEquals(shared,finance.record(event,owner,guest,separateKey,"0","0","0","0",null,"","","","",null,null,java.util.List.of(atSecond,atFirst)));
        assertThrows(IllegalArgumentException.class,()->finance.record(event,owner,guest,separateKey,"0","0","0","0",null,"","","","",null,null,java.util.List.of(atFirst,atFirst)));

    }

    @Test void stationRestrictionsAndRateSchedulesPreserveEarlierPostings(){
        String suffix=UUID.randomUUID().toString(),email="rate-review-"+suffix+"@example.test";
        long owner=accounts.register("Owner","rate-owner-"+suffix+"@example.test","LocalTestPassword123!");
        long reviewer=accounts.register("Finance",email,"LocalTestPassword123!");
        long event=wedding.create(owner,"Station and rates","A","B","Venue",LocalDate.now(),"4000");
        assignVerified(event,owner,email,"FINANCE");
        long station=id("SELECT id FROM station WHERE event_id=?",event);
        var original=new StationRateService.StationForm(station,"ENTRY","Door","Entrance","BRIDE",true,true,true,false);
        stationRates.saveStation(event,owner,original);
        stationRates.saveStation(event,owner,new StationRateService.StationForm(null,"DESK","Desk",null,null,true,true,true,true));
        assertThrows(IllegalArgumentException.class,()->stationRates.saveStation(event,owner,
            new StationRateService.StationForm(null,"entry","Duplicate",null,null,true,true,true,true)));
        wedding.transition(event,owner,"PREPARING");wedding.attest(event,owner,true,true,"Rehearsal");wedding.transition(event,owner,"READY");
        wedding.transition(event,owner,"ACTIVE");
        long guest=wedding.guest(event,owner,null,"Giver",null,"SHARED",null,1,false);
        long account=banking.register(event,owner,"Manual bank",suffix,"USD");banking.verifyAccount(event,reviewer,account);
        long shift=finance.open(event,owner,station,"0","0");
        var disabled=new StationRateService.StationForm(station,"NEW","Renamed","Hall","GROOM",false,false,false,false);
        assertThrows(IllegalArgumentException.class,()->stationRates.saveStation(event,owner,disabled));
        assertThrows(IllegalArgumentException.class,()->finance.record(event,owner,guest,UUID.randomUUID().toString(),"0","0","3","0","QR","blocked","","",""));
        String request=UUID.randomUUID().toString();
        long gift=finance.record(event,owner,guest,request,"1","4000","3","0","BANK","pending","","","");
        var summary=stationRates.stations(event,owner).stream().filter(row->row.get("id").equals(station)).findFirst().orElseThrow();
        assertEquals(1,((Number)summary.get("pending")).intValue());
        assertEquals(4000,((BigDecimal)summary.get("confirmed_khr")).intValueExact());
        assertEquals(1,((BigDecimal)summary.get("expected_usd")).intValueExact());
        var tomorrow=java.time.LocalDateTime.now(java.time.ZoneId.of("Asia/Phnom_Penh")).plusDays(1);
        stationRates.setRate(event,owner,"6000",tomorrow,"Tomorrow");
        long scheduled=id("SELECT id FROM event_rate_history WHERE event_id=? AND source='Tomorrow'",event);
        assertEquals(6000,((BigDecimal)db.one("SELECT event_fx_at(?,now()+interval '2 days') AS fx",event).get("fx")).intValueExact());
        stationRates.cancelRate(event,owner,scheduled,"Changed forecast");
        stationRates.setRate(event,owner,"5000",null,"Accounting desk");
        assertThrows(IllegalArgumentException.class,()->stationRates.setRate(event,owner,"5500",tomorrow.minusDays(2),"Retroactive overwrite"));
        long next=finance.record(event,owner,guest,UUID.randomUUID().toString(),"0","5000","0","0",null,"","","","");
        assertEquals(4000,((BigDecimal)db.one("SELECT fx FROM payment WHERE gift_id=? LIMIT 1",gift).get("fx")).intValueExact());
        assertEquals(5000,((BigDecimal)db.one("SELECT fx FROM payment WHERE gift_id=?",next).get("fx")).intValueExact());
        assertEquals(2,((java.util.List<?>)stationRates.rates(event,owner,null,null).get("rateTotals")).size());
        assertTrue(((java.util.List<?>)stationRates.rates(event,owner,LocalDate.now().plusDays(10),null).get("rateTotals")).isEmpty());
        finance.close(event,owner,"1","9000","");
        stationRates.saveStation(event,owner,disabled);
        assertThrows(IllegalArgumentException.class,()->finance.open(event,owner,station,"0","0"));
        assertEquals(gift,finance.record(event,owner,guest,request,"1","4000","3","0","BANK","pending","","",""));
        assertEquals("ENTRY",db.one("SELECT station_code_at_receipt FROM gift WHERE id=?",gift).get("station_code_at_receipt"));
        assertEquals("Door",db.one("SELECT station_name_at_open FROM cashier_shift WHERE id=?",shift).get("station_name_at_open"));
    }

    @Test
    void banknoteCountsRetainArithmeticAndRevisions(){
        String suffix=UUID.randomUUID().toString(),email="counter-review-"+suffix+"@example.test";
        long owner=accounts.register("Owner","counter-"+suffix+"@example.test","LocalTestPassword123!");
        long reviewer=accounts.register("Reviewer",email,"LocalTestPassword123!");
        long event=wedding.create(owner,"Count rehearsal","A","B","Hall",LocalDate.now(),"4000");
        assignVerified(event,owner,email,"FINANCE");
        wedding.transition(event,owner,"PREPARING");
        wedding.attest(event,owner,true,true,"Fixture procedure rehearsal");
        wedding.transition(event,owner,"READY");
        wedding.transition(event,owner,"ACTIVE");
        long shift=finance.open(event,owner,id("SELECT id FROM station WHERE event_id=?",event),"21.25","5000");
        var count=new BanknoteCount();
        count.getUsdNotes().put(20,"-1");
        assertThrows(IllegalArgumentException.class,()->finance.closeWithNotes(event,owner,count,""));
        count.getUsdNotes().put(20,"1");
        count.getUsdNotes().put(3,"1");
        assertThrows(IllegalArgumentException.class,()->finance.closeWithNotes(event,owner,count,""));
        count.getUsdNotes().remove(3);
        count.setUsdOther(".25");
        assertThrows(IllegalArgumentException.class,()->finance.closeWithNotes(event,owner,count,""));
        count.setUsdOther("0.25");
        count.getKhrNotes().put(1000,"5");
        assertThrows(IllegalArgumentException.class,()->finance.closeWithNotes(event,owner,count,""));
        assertFalse(db.exists("SELECT id FROM shift_count WHERE shift_id=?",shift));
        finance.closeWithNotes(event,owner,count,"One dollar short");
        finance.reviewShift(event,reviewer,shift,false,"Recount bills independently");
        count.getUsdNotes().put(1,"1");
        finance.closeWithNotes(event,owner,count,"");
        var rows=db.rows("SELECT actual_usd, usd_other, usd_notes->>'1' AS ones, khr_notes->>'1000' AS thousands FROM shift_count WHERE shift_id=? ORDER BY id",shift);
        assertEquals(2,rows.size());
        assertEquals(new BigDecimal("20.25"),rows.getFirst().get("actual_usd"));
        assertNull(rows.getFirst().get("ones"));
        assertEquals("1",rows.getLast().get("ones"));
        assertEquals("5",rows.getLast().get("thousands"));
        assertEquals(new BigDecimal("0.25"),rows.getLast().get("usd_other"));
        assertEquals("CLOSED",db.one("SELECT status FROM cashier_shift WHERE id=?",shift).get("status"));
        assertFalse(db.exists("SELECT id FROM ledger_entry WHERE event_id=?",event));
    }

    @Test
    void moneyReturnHasSeparateEvidenceAndRecountRetainsFirstSubmission(){
        String unique=UUID.randomUUID().toString();
        String financeEmail="review-"+unique+"@example.test";
        long owner=accounts.register("Owner","couple-"+unique+"@example.test","LocalTestPassword123!");
        long reviewer=accounts.register("Reviewer",financeEmail,"LocalTestPassword123!");
        long event=wedding.create(owner,"Refund test","A","B","Venue",LocalDate.now(),"4000");
        assignVerified(event,owner,financeEmail,"FINANCE");
        long guest=wedding.guest(event,owner,null,"Guest",null,"SHARED",null,1,false);
        wedding.transition(event,owner,"PREPARING");
        wedding.attest(event,owner,true,true,"Fixture procedure rehearsal");
        wedding.transition(event,owner,"READY");
        wedding.transition(event,owner,"ACTIVE");
        long station=id("SELECT id FROM station WHERE event_id=?",event);
        long shift=finance.open(event,owner,station,"0","0");
        long receiving=banking.register(event,owner,"Fixture bank",unique,"USD");
        banking.verifyAccount(event,reviewer,receiving);
        long gift=finance.record(event,owner,guest,UUID.randomUUID().toString(),"20","0","5","0",
                "BANK",unique,"","","");
        long bank=id("SELECT id FROM payment WHERE gift_id=? AND method='BANK'",gift);
        assertThrows(IllegalArgumentException.class,()->finance.verify(event,owner,bank,true,"Self review"));
        finance.verify(event,reviewer,bank,false,"No matching deposit");
        long cash=id("SELECT id FROM payment WHERE gift_id=? AND method='CASH'",gift);
        UUID correctionKey=UUID.randomUUID();
        finance.requestAdjustment(event,owner,cash,"REFUND","10","DECREASE","Duplicate envelope",correctionKey);
        finance.requestAdjustment(event,owner,cash,"REFUND","10","DECREASE","Duplicate envelope",correctionKey);
        assertThrows(IllegalArgumentException.class,()->finance.requestAdjustment(event,owner,cash,"REFUND","9","DECREASE","Duplicate envelope",correctionKey));
        long adjustment=id("SELECT id FROM adjustment WHERE payment_id=?",cash);
        assertThrows(IllegalArgumentException.class,()->finance.handover(event,owner,"USD","11","Custodian"));
        assertThrows(IllegalArgumentException.class,()->finance.executeRefund(event,owner,adjustment,"return-01"));
        finance.reviewAdjustment(event,reviewer,adjustment,true,"Confirmed duplicate envelope");
        assertEquals(0,new BigDecimal("20").compareTo((BigDecimal)db.one(
                "SELECT expected_usd FROM cashier_shift_balance WHERE id=?",shift).get("expected_usd")));
        assertThrows(IllegalArgumentException.class,()->finance.close(event,owner,"20","0",""));
        finance.flagRefund(event,owner,adjustment,"Check signed acknowledgment");
        long inquiry=id("SELECT id FROM refund_inquiry WHERE adjustment_id=?",adjustment);
        assertThrows(IllegalArgumentException.class,()->finance.executeRefund(event,owner,adjustment,"return-01"));
        assertThrows(IllegalArgumentException.class,()->finance.resolveRefund(event,owner,inquiry,"NOT_RETURNED","Own inquiry"));
        finance.resolveRefund(event,reviewer,inquiry,"RESUME","Signed return confirmed independently");
        finance.executeRefund(event,owner,adjustment,"return-01");
        finance.executeRefund(event,owner,adjustment,"return-01");
        assertEquals(0,new BigDecimal("10").compareTo((BigDecimal)db.one(
                "SELECT expected_usd FROM cashier_shift_balance WHERE id=?",shift).get("expected_usd")));
        assertEquals("PARTIALLY_REFUNDED",db.one("SELECT financial_status FROM gift_financial_status WHERE gift_id=?",gift).get("financial_status"));
        finance.requestAdjustment(event,owner,cash,"REFUND","1","DECREASE","Requested second return");
        long unused=id("SELECT id FROM adjustment WHERE payment_id=? AND status='PENDING'",cash);
        finance.reviewAdjustment(event,reviewer,unused,true,"Prepared");
        finance.flagRefund(event,owner,unused,"Return was abandoned before payout");
        long cancel=id("SELECT id FROM refund_inquiry WHERE adjustment_id=?",unused);
        finance.resolveRefund(event,reviewer,cancel,"NOT_RETURNED","Count and recipient confirm no payout");
        assertEquals("CANCELLED",db.one("SELECT status FROM adjustment WHERE id=?",unused).get("status"));
        assertFalse(db.exists("SELECT id FROM ledger_entry WHERE adjustment_id=?",unused));
        finance.close(event,owner,"9","0","One dollar short");
        finance.reviewShift(event,reviewer,shift,false,"Count the float again");
        assertThrows(IllegalArgumentException.class,()->finance.record(event,owner,guest,UUID.randomUUID().toString(),
                "1","0","0","0","BANK","","","",""));
        finance.close(event,owner,"10","0","");
        assertEquals(2,((Number)db.one("SELECT count(*) AS n FROM shift_count WHERE shift_id=?",shift).get("n")).intValue());
        assertEquals(3,((Number)db.one("SELECT count(*) AS n FROM gift_receipt WHERE gift_id=?",gift).get("n")).intValue());
        assertEquals(0,new BigDecimal("20").compareTo((BigDecimal)db.one(
                "SELECT usd FROM gift_receipt WHERE gift_id=? AND version=1",gift).get("usd")));
        wedding.transition(event,owner,"RECONCILING");
        wedding.reviewFinalReport(event,reviewer);
        wedding.transition(event,owner,"COMPLETED");
        assertEquals(0,new BigDecimal("10").compareTo((BigDecimal)db.one(
                "SELECT counted_usd FROM event_final_report WHERE event_id=?",event).get("counted_usd")));
    }

    @Test
    void internalHandoverAndBankReferenceScopes(){
        String unique=UUID.randomUUID().toString();
        String financeEmail="custodian-"+unique+"@example.test";
        long owner=accounts.register("Owner","sender-"+unique+"@example.test","LocalTestPassword123!");
        long reviewer=accounts.register("Custodian",financeEmail,"LocalTestPassword123!");
        long event=wedding.create(owner,"Custody test","A","B","Venue",LocalDate.now(),"4000");
        assignVerified(event,owner,financeEmail,"FINANCE");
        wedding.transition(event,owner,"PREPARING");
        wedding.attest(event,owner,true,true,"Fixture procedure rehearsal");
        wedding.transition(event,owner,"READY");
        wedding.transition(event,owner,"ACTIVE");
        long shift=finance.open(event,owner,id("SELECT id FROM station WHERE event_id=?",event),"500","0");
        custody.create(event,owner,"Treasury",reviewer);
        long account=id("SELECT id FROM custody_account WHERE event_id=?",event);
        UUID key=UUID.randomUUID();
        custody.request(event,owner,null,account,null,"","USD","500","Deposit",key);
        custody.request(event,owner,null,account,null,"","USD","500.00","Deposit",key);
        assertThrows(IllegalArgumentException.class,()->custody.request(event,owner,null,account,null,"","USD","1","Deposit",UUID.randomUUID()));
        long transfer=id("SELECT id FROM handover WHERE event_id=?",event);
        assertThrows(IllegalArgumentException.class,()->custody.review(event,reviewer,transfer,true));
        custody.acknowledge(event,reviewer,transfer);
        custody.review(event,reviewer,transfer,true);
        custody.review(event,reviewer,transfer,true);
        assertEquals(0,new BigDecimal("-500").compareTo((BigDecimal)db.one("SELECT amount FROM cash_movement WHERE reference_id=? AND kind='HANDOVER_OUT'",transfer).get("amount")));
        assertEquals(0,new BigDecimal("500").compareTo((BigDecimal)db.one("SELECT amount FROM custody_movement WHERE handover_id=?",transfer).get("amount")));
        assertFalse(db.exists("SELECT id FROM ledger_entry WHERE event_id=?",event));
        finance.close(event,owner,"0","0","");
        long first=banking.register(event,owner,"Bank One",unique,"USD");
        long second=banking.register(event,owner,"Bank Two",unique,"USD");
        banking.verifyAccount(event,reviewer,first);banking.verifyAccount(event,reviewer,second);
        long guest=wedding.guest(event,owner,null,"Guest",null,"SHARED",null,1,false);
        String giftKey=UUID.randomUUID().toString();
        long gift=finance.record(event,owner,guest,giftKey,"0","0","7","0","BANK","abc","","","",first,null);
        assertThrows(IllegalArgumentException.class,()->finance.record(event,owner,guest,giftKey,"0","0","7","0","BANK","abc","","","",second,null));
        assertThrows(org.springframework.dao.DataIntegrityViolationException.class,()->finance.record(event,owner,guest,
                UUID.randomUUID().toString(),"0","0","7","0","BANK","ABC","","","",first,null));
        finance.record(event,owner,guest,UUID.randomUUID().toString(),"0","0","7","0","BANK","abc","","","",second,null);
        banking.statement(event,reviewer,second,"abc","7",LocalDate.now());
        long payment=id("SELECT id FROM payment WHERE gift_id=?",gift);
        assertThrows(IllegalArgumentException.class,()->finance.verify(event,reviewer,payment,true,"Wrong receiving account"));
        banking.statement(event,reviewer,first,"ABC","7",LocalDate.now());
        finance.verify(event,reviewer,payment,true,"Matched account and amount");
        assertEquals(0,new BigDecimal("500").compareTo((BigDecimal)db.one("SELECT usd FROM custody_balance WHERE id=?",account).get("usd")));
        assertEquals(0,BigDecimal.ZERO.compareTo((BigDecimal)db.one("SELECT handed_usd FROM event_closing_balance WHERE event_id=?",event).get("handed_usd")));
        banking.statement(event,reviewer,first,"statement-only-private-9988","3",LocalDate.now());
        finance.record(event,owner,guest,UUID.randomUUID().toString(),"0","0","7","0","BANK","different-amount","","","",first,null);
        banking.statement(event,reviewer,first,"different-amount","8",LocalDate.now());
        var book=banking.reconciliation(event,owner);
        assertEquals(2,book.sheets().size());
        String bankRows=book.sheets().stream().map(sheet->sheet.rows().toString()).collect(java.util.stream.Collectors.joining(" "));
        assertTrue(bankRows.contains("NO_PAYMENT"));assertTrue(bankRows.contains("AWAITING_REVIEW"));assertTrue(bankRows.contains("DISCREPANCY"));
        assertFalse(bankRows.contains("statement-only-private"));assertFalse(bankRows.contains(unique));assertTrue(bankRows.contains("9988"));

    }

    @Test
    void controlledCloseAndPostArchiveCorrectionPreserveOldEvidence(){
        String unique=UUID.randomUUID().toString();
        long owner=accounts.register("Owner","archived-"+unique+"@example.test","LocalTestPassword123!");
        String cashierEmail="clerk-"+unique+"@example.test",reviewEmail="final-"+unique+"@example.test";
        long cashier=accounts.register("Cashier",cashierEmail,"LocalTestPassword123!");
        long reviewer=accounts.register("Finance",reviewEmail,"LocalTestPassword123!");
        long event=wedding.create(owner,"Recovered shift","A","B","Venue",LocalDate.now(),"4000");
        assignVerified(event,owner,cashierEmail,"CASHIER");assignVerified(event,owner,reviewEmail,"FINANCE");
        long receiving=banking.register(event,owner,"Fixture bank",unique,"USD");
        banking.verifyAccount(event,reviewer,receiving);
        wedding.transition(event,owner,"PREPARING");wedding.attest(event,owner,true,true,"Fixture procedure rehearsal");
        wedding.transition(event,owner,"READY");wedding.transition(event,owner,"ACTIVE");
        long station=id("SELECT id FROM station WHERE event_id=?",event);
        long shift=finance.open(event,cashier,station,"10","0");
        long guest=wedding.guest(event,owner,null,"Guest",null,"SHARED",null,1,false);
        long gift=finance.record(event,cashier,guest,UUID.randomUUID().toString(),"0","0","12","0","BANK",unique,"","","");
        assertEquals("PENDING_VERIFICATION",db.one("SELECT financial_status FROM gift_financial_status WHERE gift_id=?",gift).get("financial_status"));
        long payment=id("SELECT id FROM payment WHERE gift_id=?",gift);
        banking.statement(event,reviewer,receiving,unique,"12",LocalDate.now());
        finance.verify(event,reviewer,payment,true,"Matched statement");
        finance.recoverShift(event,owner,shift,"9","0","Cashier unavailable, witnessed count","Family treasurer");
        long request=id("SELECT id FROM shift_recovery WHERE shift_id=?",shift);
        assertThrows(IllegalArgumentException.class,()->finance.reviewShift(event,reviewer,shift,true,""));
        assertThrows(IllegalArgumentException.class,()->finance.decideRecovery(event,owner,request,true,"Own review"));
        finance.decideRecovery(event,reviewer,request,false,"Second count requested");
        assertEquals("OPEN",db.one("SELECT status FROM cashier_shift WHERE id=?",shift).get("status"));
        finance.recoverShift(event,owner,shift,"10","0","Counted with family treasurer","Family treasurer");
        long replacement=id("SELECT id FROM shift_recovery WHERE shift_id=? AND status='PENDING'",shift);
        finance.decideRecovery(event,reviewer,replacement,true,"Cash independently counted");
        assertEquals("Family treasurer",db.one("SELECT closing_custodian FROM cashier_shift WHERE id=?",shift).get("closing_custodian"));
        wedding.transition(event,owner,"RECONCILING");wedding.reviewFinalReport(event,reviewer);
        wedding.transition(event,owner,"COMPLETED");wedding.transition(event,owner,"ARCHIVED","Reviewed report retained by owner");
        long original=id("SELECT id FROM event_final_report WHERE event_id=?",event);
        finance.requestAmendment(event,owner,payment,"DECREASE","2","Statement correction memo");
        long amendment=id("SELECT id FROM adjustment WHERE prior_report_id=?",original);
        assertThrows(org.springframework.security.access.AccessDeniedException.class,()->finance.decideAmendment(event,owner,amendment,true,"Own review"));
        finance.decideAmendment(event,reviewer,amendment,true,"Checked revised bank record");
        finance.decideAmendment(event,reviewer,amendment,true,"Checked revised bank record");
        assertEquals("ARCHIVED",db.one("SELECT status FROM wedding WHERE id=?",event).get("status"));
        assertEquals(0,new BigDecimal("12").compareTo((BigDecimal)db.one("SELECT usd FROM event_final_report WHERE id=?",original).get("usd")));
        assertEquals(0,new BigDecimal("10").compareTo((BigDecimal)db.one("SELECT usd FROM event_final_report WHERE prior_report_id=? AND amendment_id=?",original,amendment).get("usd")));
        assertEquals(3,((Number)db.one("SELECT count(*) AS n FROM gift_receipt WHERE gift_id=?",gift).get("n")).intValue());
    }

    @Autowired GiftBookService giftBook;
    @Autowired GiftIdentityService identities;
    @Autowired ItemInventoryService inventory;

    @Test
    void filterScopesAndIdentityAmendmentsPreserveCashAndEarlierReceipts(){
        String unique=UUID.randomUUID().toString();
        long owner=accounts.register("Owner","filters-"+unique+"@example.test","LocalTestPassword123!");
        String email="checker-"+unique+"@example.test";
        long reviewer=accounts.register("Checker",email,"LocalTestPassword123!");
        long event=wedding.create(owner,"Filter test","A","B","Hall",LocalDate.now(),"4000");
        assignVerified(event,owner,email,"FINANCE");
        wedding.group(event,owner,"Friends");
        long group=id("SELECT id FROM guest_group WHERE event_id=?",event);
        long guest=wedding.guest(event,owner,null,"Dara","", "BRIDE",group,1,false);
        long dest=banking.register(event,owner,"Fixture bank",unique,"USD");banking.verifyAccount(event,reviewer,dest);
        wedding.transition(event,owner,"PREPARING");wedding.attest(event,owner,true,true,"Ready to rehearse");
        wedding.transition(event,owner,"READY");wedding.transition(event,owner,"ACTIVE");
        long desk=id("SELECT id FROM station WHERE event_id=?",event);
        finance.open(event,owner,desk,"0","0");
        long gift=finance.record(event,owner,guest,UUID.randomUUID().toString(),"7","4000","3","0","BANK","ref-"+unique,"","Vase","");
        finance.record(event,owner,guest,UUID.randomUUID().toString(),"0","0","0","0","BANK","","","Flowers","");
        wedding.guest(event,owner,guest,"Changed guest","","GROOM",null,1,false);
        var today=LocalDate.now(java.time.ZoneId.of("Asia/Phnom_Penh"));
        var filter=new GiftFilter("Dar","BRIDE","PARTIALLY_CONFIRMED","KHR","CASH","Friends",desk,owner,today,today,"NAME");
        var result=giftBook.report(event,filter);
        assertEquals(1,result.gifts().size());
        assertEquals(0,BigDecimal.ZERO.compareTo((BigDecimal)result.totals().get("usd")));
        assertEquals(0,new BigDecimal("4000").compareTo((BigDecimal)result.totals().get("khr")));
        assertEquals(0,BigDecimal.ONE.compareTo((BigDecimal)result.totals().get("equivalent")));
        assertEquals(result.totals(),giftBook.directory(event,filter,null,51,0).totals());
        assertTrue(giftBook.directory(event,filter,reviewer,51,0).rows().isEmpty());
        assertEquals(1,result.methods().size());
        var bankOnly=new GiftFilter(null,null,null,"USD","BANK",null,null,null,null,null,null);
        assertEquals(0,new BigDecimal("3").compareTo((BigDecimal)giftBook.summary(event,bankOnly,null).get("pending_usd")));
        var form=new GiftIdentityService.Request(gift,0,UUID.randomUUID(),"Corrected giver","GROOM",null,"Household requested correction");
        long request=identities.request(event,owner,form);
        assertEquals(request,identities.request(event,owner,form));
        assertThrows(IllegalArgumentException.class,()->identities.decide(event,owner,request,true,"Own decision"));
        identities.decide(event,reviewer,request,true,"Verified with household");
        identities.decide(event,reviewer,request,true,"Verified with household");
        assertEquals("Corrected giver",giftBook.gift(event,gift).get("giver_name"));
        assertEquals("Dara",db.one("SELECT giver_name FROM gift WHERE id=?",gift).get("giver_name"));
        assertEquals("Dara",db.one("SELECT giver FROM gift_receipt WHERE gift_id=? AND version=1",gift).get("giver"));
        assertEquals("Corrected giver",db.one("SELECT giver FROM gift_receipt WHERE gift_id=? AND version=2",gift).get("giver"));
        assertTrue(giftBook.report(event,filter).gifts().isEmpty());
        var journal=giftBook.journal(event,true,new GiftBookService.JournalFilter("KHR","ALL","ALL","",today,today,1,"RECEIPT",desk,owner,null));
        assertEquals(1,journal.size());assertEquals("RECEIPT",journal.getFirst().get("kind"));
        long source=((Number)journal.getFirst().get("payment_id")).longValue();
        assertEquals(1,giftBook.journal(event,true,new GiftBookService.JournalFilter("ALL","ALL","ALL","",today,today,1,"RECEIPT",desk,owner,source)).size());
        assertTrue(giftBook.journal(event,true,new GiftBookService.JournalFilter("ALL","ALL","ALL","",today,today,1,"REFUND",desk,owner,null)).isEmpty());
        var digital=giftBook.journal(event,false,new GiftBookService.JournalFilter("ALL","BANK","ALL","",null,null,1));
        assertNotNull(digital.getFirst().get("account_suffix"));assertEquals(4,digital.getFirst().get("account_suffix").toString().length());
        var unfiltered=giftBook.directory(event,GiftFilter.all(),null,20,0).rows().stream()
                .filter(row->row.get("id").equals(gift)).findFirst().orElseThrow();
        assertEquals("BANK, CASH",unfiltered.get("payment_methods"));assertNotNull(unfiltered.get("recorded_local"));
        long item=id("SELECT id FROM gift_item WHERE gift_id=?",gift);
        var updated=new ItemInventoryService.Update(item,"Other",2,"","USD","RECEIVED","","","Counted two vases","Ceramic vase",1L);
        inventory.update(event,owner,updated);
        assertThrows(IllegalArgumentException.class,()->inventory.update(event,owner,updated));
        assertEquals("Vase",db.one("SELECT before_values->>'description' AS name FROM item_history WHERE item_id=?",item).get("name"));
        assertEquals("2 × Ceramic vase",db.one("SELECT items FROM gift_receipt WHERE gift_id=? AND version=3",gift).get("items"));
        inventory.category(event,owner,null,"Porcelain",true,"សេរ៉ាមិច","PAIR");
        long porcelain=id("SELECT id FROM event_item_category WHERE event_id=? AND name='Porcelain'",event);
        var valued=new ItemInventoryService.Update(item,"Porcelain",3,"12.75","USD","STORED","Cabinet","","Appraisal","Ceramic vase",2L,today,"Signed family appraisal");
        inventory.update(event,owner,valued);
        assertThrows(IllegalArgumentException.class,()->inventory.category(event,owner,porcelain,"Porcelain",false,null,null));
        var filtered=inventory.list(event,owner,"",porcelain,"STORED",1);
        var grouped=(java.util.Map<?,?>)((java.util.List<?>)filtered.get("inventoryTotals")).getFirst();
        assertEquals("PAIR",grouped.get("unit"));assertEquals(3,((Number)grouped.get("units")).intValue());
        assertEquals(new BigDecimal("12.75"),grouped.get("estimated_usd"));
        var persisted=db.one("SELECT valuation_date,valuation_source,unit FROM gift_item WHERE id=?",item);
        assertEquals(today,((java.sql.Date)persisted.get("valuation_date")).toLocalDate());
        assertEquals("Signed family appraisal",persisted.get("valuation_source"));
        assertThrows(IllegalArgumentException.class,()->inventory.update(event,owner,new ItemInventoryService.Update(
                item,"Porcelain",3,"25","USD","STORED","Cabinet","","Changed estimate","Ceramic vase",3L)));
        assertTrue(((java.util.List<?>)inventory.list(event,owner,"",porcelain,"RETURNED",1).get("inventoryTotals")).isEmpty());
        assertEquals(2,((Number)db.one("SELECT count(*) AS n FROM ledger_entry WHERE event_id=?",event).get("n")).intValue());
    }

    private long id(String query, long event) {
        return ((Number) db.one(query, event).get("id")).longValue();
    }
    @Test void mixedGiftReconciliationAndArchive(){
        String suffix=UUID.randomUUID().toString();String ownerEmail="owner-"+suffix+"@example.test",cashEmail="cash-"+suffix+"@example.test",finEmail="finance-"+suffix+"@example.test";
        long owner=accounts.register("Owner",ownerEmail,"LocalTestPassword123!");long cashier=accounts.register("Cashier",cashEmail,"LocalTestPassword123!");long reviewer=accounts.register("Finance",finEmail,"LocalTestPassword123!");
        long event=wedding.create(owner,"Test wedding","Bride","Groom","Venue",LocalDate.now(),"4000");
        assertThrows(org.springframework.security.access.AccessDeniedException.class,()->access.eventRole(event,cashier));
        assignVerified(event,owner,cashEmail,"CASHIER");assignVerified(event,owner,finEmail,"FINANCE");
        long guest=wedding.guest(event,owner,null,"Guest",null,"GROOM",null,2,false);wedding.transition(event,owner,"PREPARING");wedding.attest(event,owner,true,true,"Fixture procedure rehearsal");
        wedding.transition(event,owner,"READY");wedding.transition(event,owner,"ACTIVE");
        long station=((Number)db.one("SELECT id FROM station WHERE event_id=?",event).get("id")).longValue();finance.open(event,cashier,station,"0","0");
        long receiving=banking.register(event,owner,"Fixture bank",suffix,"USD");
        banking.verifyAccount(event,reviewer,receiving);
        String key=UUID.randomUUID().toString();long gift=finance.record(event,cashier,guest,key,"50","100000","20","0","BANK","BANK-"+suffix,"","","");
        assertEquals(gift,finance.record(event,cashier,guest,key,"50","100000","20","0","BANK","BANK-"+suffix,"","",""));
        long bank=((Number)db.one("SELECT id FROM payment WHERE gift_id=? AND method='BANK'",gift).get("id")).longValue();
        assertThrows(IllegalArgumentException.class,()->finance.verify(event,reviewer,bank,true,"Missing statement"));
        banking.statement(event,reviewer,receiving,"BANK-"+suffix,"20",LocalDate.now());
        finance.verify(event,reviewer,bank,true,"Matched bank statement");
        finance.verify(event,reviewer,bank,true,"Matched bank statement");
        assertThrows(IllegalArgumentException.class,()->finance.verify(event,reviewer,bank,false,"Disputed"));
        assertThrows(IllegalArgumentException.class,()->finance.record(event,cashier,guest,key,"60","100000","20","0","BANK","BANK-"+suffix,"","",""));
        assertEquals(2,((Number)db.one("SELECT count(*) AS n FROM gift_receipt WHERE gift_id=?",gift).get("n")).intValue());
        assertEquals(0,new BigDecimal("70").compareTo((BigDecimal)db.one("SELECT sum(amount) AS total FROM ledger_entry WHERE event_id=? AND currency='USD'",event).get("total")));
        wedding.transition(event,owner,"RECONCILING");assertThrows(IllegalArgumentException.class,()->wedding.transition(event,owner,"COMPLETED"));finance.close(event,cashier,"50","100000","");
        assertThrows(IllegalArgumentException.class,()->wedding.transition(event,owner,"COMPLETED"));
        wedding.reviewFinalReport(event,reviewer);
        wedding.transition(event,owner,"COMPLETED");wedding.transition(event,owner,"ARCHIVED","Reviewed report retained by owner");
        assertEquals("ARCHIVED",db.one("SELECT status FROM wedding WHERE id=?",event).get("status"));
    }
}
