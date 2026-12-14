package com.assignment.chamnongdai.service;

import com.assignment.chamnongdai.repository.Store;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.security.access.AccessDeniedException;
import static org.junit.jupiter.api.Assertions.*;

@SpringBootTest(properties="INVITATION_PAYMENT_KEY=AAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAA=")
@EnabledIfEnvironmentVariable(named="RUN_DB_TESTS",matches="true")
class Module26To39Test {
    @Autowired Store db; @Autowired FinanceService finance; @Autowired WeddingService weddings;
    @Autowired PlanningService planning; @Autowired AccountService accounts; @Autowired BankService bank;
    @Autowired CashHistoryService history;@Autowired CustodyService custody;@Autowired BankQrService qr;
    @Autowired InvitationService invites;@Autowired InvitationPaymentInstructions instructions;@Autowired PrivateImageService images;
    @Autowired ReviewDetailService details;@Autowired ReviewReminders reminders;@Autowired OperationsReportService reports;
    @Autowired ReviewChanges changes;
    @Autowired PlanningReviews policies;

    @Test void returnedProposalsPreservePolicySnapshotsAndRequireIndependentNewDecisions(){
        long owner=user("Maker"),first=user("Finance"),second=user("Manager");
        long e=weddings.create(owner,"Versioned approvals","A","B","Hall",LocalDate.now(),"4000");
        member(e,owner,first,"FINANCE");member(e,owner,second,"MANAGER");
        policies.configure(e,owner,"SEQUENTIAL",List.of(first,second));
        long original=planning.budget(e,owner,new PlanningService.Allocation("Venue","100","USD","First bid",null,null));
        assertThrows(AccessDeniedException.class,()->changes.request(e,owner,"BUDGET",original,"Own proposal"));
        assertThrows(AccessDeniedException.class,()->changes.request(e,second,"BUDGET",original,"Not my turn"));
        planning.review(e,first,"budget",original,true,"Initial review");
        changes.request(e,second,"BUDGET",original,"Correct the bid");
        changes.request(e,second,"BUDGET",original,"Correct the bid");
        assertEquals("CHANGES_REQUESTED",db.one("WITH "+ReviewProjection.RECORDS+" SELECT state FROM records WHERE event_id=? AND type='BUDGET' AND id=?",e,original).get("state"));
        assertThrows(IllegalArgumentException.class,()->planning.review(e,second,"budget",original,true,"Stale tab"));
        assertThrows(AccessDeniedException.class,()->changes.revisePlanning(e,second,"BUDGET",original,"75","Changed"));
        long fresh=changes.revisePlanning(e,owner,"BUDGET",original,"75","Correct bid");
        assertEquals(fresh,changes.revisePlanning(e,owner,"BUDGET",original,"75","Correct bid"));
        assertThrows(IllegalArgumentException.class,()->changes.revisePlanning(e,owner,"BUDGET",original,"70","Another bid"));
        assertThrows(AccessDeniedException.class,()->planning.review(e,second,"budget",fresh,true,"Need first vote again"));
        planning.review(e,first,"budget",fresh,true,"Checked adjusted bid");
        planning.review(e,second,"budget",fresh,true,"Approved new amount");
        assertEquals(100,value("SELECT (proposal->>'amount')::numeric n FROM review_change_request WHERE event_id=?",e));
        assertEquals(75,value("SELECT (proposal->>'amount')::numeric n FROM review_change_submission WHERE event_id=?",e));
        assertEquals(1,value("SELECT count(*) n FROM budget_allocation WHERE event_id=? AND status='APPROVED'",e));
        assertEquals(0,value("SELECT count(*) n FROM ledger_entry WHERE event_id=?",e));
    }

    @Test void returnedRefundReleasesItsReservationAndCannotPostAgainstTheRejectedVersion(){
        long owner=user("Maker"),reviewer=user("Finance"),cashier=user("Cashier");
        long e=weddings.create(owner,"Returned cash claim","A","B","Hall",LocalDate.now(),"4000");
        member(e,owner,reviewer,"FINANCE");member(e,owner,cashier,"CASHIER");
        weddings.transition(e,owner,"PREPARING");weddings.attest(e,owner,true,true,"Checked deposit.");
        weddings.transition(e,owner,"READY");weddings.transition(e,owner,"ACTIVE");
        long guest=weddings.guest(e,owner,null,"Giver",null,"SHARED",null,1,false);
        finance.open(e,cashier,value("SELECT min(id) n FROM station WHERE event_id=?",e),"0","0");
        long gift=finance.record(e,cashier,guest,UUID.randomUUID().toString(),"10","0","0","0",null,"","","","");
        long payment=value("SELECT id n FROM payment WHERE gift_id=?",gift);
        var original=finance.requestAdjustment(e,cashier,payment,new FinanceService.Proposal("REFUND","8",null,"First request",UUID.randomUUID(),null,null,null,null,null));
        changes.request(e,reviewer,"REFUND",original,"Correct the amount");
        var revised=finance.requestAdjustment(e,cashier,payment,new FinanceService.Proposal("REFUND","9",null,"Reviewed amount",UUID.randomUUID(),null,null,null,null,null));
        assertThrows(AccessDeniedException.class,()->changes.link(e,reviewer,"REFUND",original,revised,"Not the maker"));
        changes.link(e,cashier,"REFUND",original,revised,"Counted the actual amount");
        changes.link(e,cashier,"REFUND",original,revised,"Counted the actual amount");
        assertThrows(IllegalArgumentException.class,()->finance.reviewAdjustment(e,reviewer,original,true,"Stale"));
        finance.reviewAdjustment(e,reviewer,revised,true,"Reviewed independently");
        assertEquals(10,value("SELECT sum(amount) n FROM ledger_entry WHERE event_id=?",e));
        assertEquals(1,value("SELECT count(*) n FROM review_change_submission WHERE event_id=?",e));
    }

    @Autowired GiftIdentityService identities;

    @Test void returnedTransactionAndReadinessRequestsKeepOriginalTargetsAndJournal(){
        long owner=user("Owner"),manager=user("Manager"),cashier=user("Cashier"),reviewer=user("Finance");
        long e=weddings.create(owner,"Review changes","A","B","Hall",LocalDate.now(),"4000");
        member(e,owner,manager,"MANAGER");member(e,owner,cashier,"CASHIER");member(e,owner,reviewer,"FINANCE");
        long account=bank.register(e,owner,"Reception bank","34562345","USD");bank.verifyAccount(e,reviewer,account);
        weddings.transition(e,owner,"PREPARING");weddings.attest(e,manager,true,true,"Setup reviewed");weddings.transition(e,manager,"READY");
        long ready=value("SELECT max(id) n FROM readiness_attestation WHERE event_id=? AND review_kind='READY'",e);
        changes.request(e,owner,"ACTIVATION",ready,"Recheck cashier staffing");
        assertEquals("PREPARING",db.one("SELECT status FROM wedding WHERE id=?",e).get("status"));
        weddings.attest(e,manager,true,true,"Staff confirmed");weddings.transition(e,manager,"READY");
        changes.link(e,manager,"ACTIVATION",ready,value("SELECT max(id) n FROM readiness_attestation WHERE event_id=?",e),"Rechecked staffing");
        weddings.transition(e,owner,"ACTIVE");
        long guest=weddings.guest(e,owner,null,"Giver",null,"SHARED",null,1,false);
        long shift=finance.open(e,cashier,value("SELECT min(id) n FROM station WHERE event_id=?",e),"0","0");
        long gift=finance.record(e,cashier,guest,UUID.randomUUID().toString(),"10","0","5","0","BANK","before","","","",account,null);
        long payment=value("SELECT id n FROM payment WHERE gift_id=? AND method='BANK'",gift);
        changes.request(e,reviewer,"PAYMENT",payment,"Verify transaction amount");
        long replacement=finance.replaceRejected(e,cashier,gift,payment,DigitalPaymentLine.additional("BANK","USD","4",Long.toString(account),"after"),
                UUID.randomUUID(),"Receipt reference corrected");
        changes.link(e,cashier,"PAYMENT",payment,replacement,"Corrected actual statement");
        bank.statement(e,reviewer,account,"after","4",LocalDate.now());finance.verify(e,reviewer,replacement,true,"Settled");
        long identity=identities.request(e,cashier,new GiftIdentityService.Request(gift,0,UUID.randomUUID(),"Other", "SHARED",null,"Transcription"));
        changes.request(e,reviewer,"IDENTITY",identity,"Check guest spelling");
        for(String kind:List.of("CORRECTION","VOID")){
            long id=finance.requestAdjustment(e,cashier,replacement,new FinanceService.Proposal(kind,"4","DECREASE","Statement review",UUID.randomUUID(),null,null,null,null,null));
            changes.request(e,reviewer,kind,id,"Confirm bank amount");
            assertThrows(IllegalArgumentException.class,()->finance.reviewAdjustment(e,reviewer,id,true,"Stale"));
        }
        finance.handover(e,cashier,"USD","6","Named recipient");long transfer=value("SELECT id n FROM handover WHERE event_id=?",e);
        changes.request(e,reviewer,"HANDOVER",transfer,"Correct recipient");
        assertEquals("REJECTED",db.one("SELECT status FROM handover WHERE id=?",transfer).get("status"));
        finance.recoverShift(e,manager,shift,"10","0","Cashier unavailable","Vault");
        long recovery=value("SELECT id n FROM shift_recovery WHERE shift_id=?",shift);
        changes.request(e,reviewer,"RECOVERY",recovery,"Recount before closure");
        assertEquals("OPEN",db.one("SELECT status FROM cashier_shift WHERE id=?",shift).get("status"));
        finance.close(e,cashier,"10","0","Counted at end");
        weddings.transition(e,owner,"RECONCILING");weddings.reviewFinalReport(e,reviewer);weddings.transition(e,owner,"COMPLETED");
        finance.requestAmendment(e,owner,replacement,"DECREASE","1","Correction on statement");
        long amendment=value("SELECT id n FROM adjustment WHERE event_id=? AND prior_report_id IS NOT NULL",e);
        changes.request(e,reviewer,"AMENDMENT",amendment,"Provide new bank evidence");
        assertEquals(1,value("SELECT count(*) n FROM event_final_report WHERE event_id=?",e));
        assertEquals(14,value("SELECT sum(amount) n FROM ledger_entry WHERE event_id=?",e));
        assertEquals(8,value("SELECT count(*) n FROM review_change_request WHERE event_id=?",e));
    }

    @Autowired PaperIntakeService paper;

    @Test void paperRevisionsKeepThePrintedReferenceAndProduceOnePostedReceipt(){
        long owner=user("Owner"),cashier=user("Cashier"),reviewer=user("Finance");
        long e=weddings.create(owner,"Revised contingency slip","A","B","Hall",LocalDate.now(),"4000");
        member(e,owner,cashier,"CASHIER");member(e,owner,reviewer,"FINANCE");
        weddings.transition(e,owner,"PREPARING");weddings.attest(e,owner,true,true,"Contingency paper verified");
        weddings.transition(e,owner,"READY");weddings.transition(e,owner,"ACTIVE");
        long guest=weddings.guest(e,owner,null,"Guest",null,"SHARED",null,1,false);
        long shift=finance.open(e,cashier,value("SELECT min(id) n FROM station WHERE event_id=?",e),"0","0");
        var slip=new PaperIntakeService.Entry("SLIP-123",guest,"7","0",null,"4000");
        long original=paper.submit(e,cashier,slip);
        changes.request(e,reviewer,"PAPER",original,"Recheck amount on printed copy");
        assertThrows(AccessDeniedException.class,()->changes.revisePaper(e,owner,original,"8","0",null,"4000","Changed"));
        assertThrows(IllegalArgumentException.class,()->changes.revisePaper(e,cashier,original,"8","0",null,"0","Invalid"));
        long revised=changes.revisePaper(e,cashier,original,"8","0",null,"4000","Counted original paper");
        assertEquals(original,paper.submit(e,cashier,slip));
        assertEquals(revised,changes.revisePaper(e,cashier,original,"8","0",null,"4000","Counted original paper"));
        assertThrows(IllegalArgumentException.class,()->paper.review(e,reviewer,original,"APPROVED",null,"Stale"));
        assertThrows(AccessDeniedException.class,()->paper.review(e,cashier,revised,"APPROVED",null,"Own paper"));
        assertThrows(IllegalArgumentException.class,()->paper.post(e,cashier,revised));
        paper.review(e,reviewer,revised,"APPROVED",null,"Checked actual original");
        long gift=paper.post(e,cashier,revised);assertEquals(gift,paper.post(e,cashier,revised));
        assertEquals(8,value("SELECT sum(amount) n FROM ledger_entry WHERE event_id=?",e));
        assertEquals(1,value("SELECT count(*) n FROM gift_receipt WHERE event_id=?",e));
        assertEquals(2,value("SELECT count(*) n FROM paper_intake WHERE event_id=? AND paper_code='SLIP-123'",e));
        assertEquals(shift,value("SELECT shift_id n FROM payment WHERE gift_id=?",gift));
        assertThrows(org.springframework.dao.DataAccessException.class,()->db.update("UPDATE paper_intake SET usd=99 WHERE id=?",original));
        assertThrows(org.springframework.dao.DataAccessException.class,()->db.update("UPDATE paper_intake SET state='PENDING' WHERE id=?",revised));
    }

    @Test void staleFinalFormsAndChangesToFrozenCutoffsRequireFreshIndependentSignOff(){
        long owner=user("Owner"),manager=user("Manager"),reviewer=user("Finance");
        long e=weddings.create(owner,"Final revisions","A","B","Hall",LocalDate.now(),"4000");
        member(e,owner,manager,"MANAGER");member(e,owner,reviewer,"FINANCE");
        weddings.transition(e,owner,"PREPARING");weddings.attest(e,owner,true,true,"Procedures checked");
        weddings.transition(e,owner,"READY");weddings.transition(e,owner,"ACTIVE");weddings.transition(e,manager,"RECONCILING");
        long original=(long)weddings.finalTarget(e).get("id");
        changes.request(e,reviewer,"FINALIZATION",original,"Attach the signed count reconciliation");
        assertThrows(IllegalArgumentException.class,()->weddings.reviewFinalReport(e,reviewer,original,0L,0L));
        assertThrows(IllegalArgumentException.class,()->weddings.transition(e,owner,"COMPLETED"));
        assertThrows(AccessDeniedException.class,()->changes.reviseFinal(e,owner,original,"Wrong submitter"));
        long revised=changes.reviseFinal(e,manager,original,"Count totals and custody checked");
        assertEquals(revised,changes.reviseFinal(e,manager,original,"Count totals and custody checked"));
        assertThrows(IllegalArgumentException.class,()->weddings.reviewFinalReport(e,reviewer));
        assertThrows(IllegalArgumentException.class,()->weddings.reviewFinalReport(e,manager,revised,0L,0L));
        assertThrows(IllegalArgumentException.class,()->weddings.reviewFinalReport(e,reviewer,original,0L,0L));
        // A later reconciliation action moves the closing audit cutoff without changing the signed ledger.
        weddings.audit(e,owner,"ITEM_UPDATED","Reconciled final item custody");
        assertThrows(IllegalArgumentException.class,()->weddings.reviewFinalReport(e,reviewer,revised,null,null));
        changes.request(e,reviewer,"FINALIZATION",revised,"Review the later custody action");
        long finalId=changes.reviseFinal(e,manager,revised,"Reviewed updated count and custody");
        var target=weddings.finalTarget(e);
        weddings.reviewFinalReport(e,reviewer,finalId,(long)target.get("proposed_ledger"),(long)target.get("proposed_audit"));
        weddings.transition(e,owner,"COMPLETED");
        assertEquals(1,value("SELECT count(*) n FROM event_final_report WHERE event_id=?",e));
        assertEquals(2,value("SELECT count(*) n FROM review_change_submission WHERE event_id=?",e));
    }

    long user(String name){
        long id=accounts.register(name,UUID.randomUUID()+"@example.test","LocalTestPassword123!");
        db.update("UPDATE app_user SET verified_at=now() WHERE id=?",id);return id;
    }
    long value(String sql,Object... args){return ((Number)db.one(sql,args).get("n")).longValue();}
    void member(long e,long owner,long user,String role){weddings.member(e,owner,(String)db.one("SELECT email FROM app_user WHERE id=?",user).get("email"),role);}

    @Test void correctedDigitalLinesAndHistoricalDestinationsNeedIndependentStatements(){
        long owner=user("Owner"),cashier=user("Cashier"),reviewer=user("Finance"),manager=user("Manager");
        long e=weddings.create(owner,"Transfers","A","B","Hall",LocalDate.now(),"4000");
        member(e,owner,cashier,"CASHIER");member(e,owner,reviewer,"FINANCE");member(e,owner,manager,"MANAGER");
        long account=bank.register(e,owner,"Venue bank","10101234","USD");bank.verifyAccount(e,reviewer,account);
        weddings.transition(e,owner,"PREPARING");weddings.attest(e,owner,true,true,"Checked actual statement");
        weddings.transition(e,owner,"READY");weddings.transition(e,owner,"ACTIVE");
        long guest=weddings.guest(e,owner,null,"Giver",null,"SHARED",null,1,false);
        String giftKey=UUID.randomUUID().toString();
        long gift=finance.record(e,cashier,guest,giftKey,"0","0","12","0","BANK","first","","","",account,null);
        long source=value("SELECT id n FROM payment WHERE gift_id=?",gift);
        finance.verify(e,reviewer,source,false,"Transfer was not received");
        UUID key=UUID.randomUUID();
        var line=DigitalPaymentLine.additional("QR","USD","11",Long.toString(account),"corrected");
        long second=finance.replaceRejected(e,manager,gift,source,line,key,"Updated statement reference");
        assertEquals(second,finance.replaceRejected(e,manager,gift,source,line,key,"Updated statement reference"));
        assertThrows(IllegalArgumentException.class,()->finance.replaceRejected(e,manager,gift,source,line,UUID.randomUUID(),"Changed"));
        assertEquals(gift,finance.record(e,cashier,guest,giftKey,"0","0","12","0","BANK","first","","","",account,null));
        assertThrows(IllegalArgumentException.class,()->finance.verify(e,reviewer,second,true,"No statement"));
        bank.statement(e,reviewer,account,"corrected","11",LocalDate.now());
        assertThrows(IllegalArgumentException.class,()->finance.verify(e,manager,second,true,"Own replacement"));
        finance.verify(e,reviewer,second,true,"Matched exact amount and account");
        assertEquals("REJECTED",db.one("SELECT status FROM payment WHERE id=?",source).get("status"));
        assertEquals(0,value("SELECT count(*) n FROM ledger_entry WHERE payment_id=?",source));
        assertEquals(11,value("SELECT sum(amount) n FROM ledger_entry WHERE payment_id=?",second));
        long legacy=db.insert("INSERT INTO payment(event_id,gift_id,method,currency,amount,fx,status,reference) VALUES(?,?,'BANK','USD',7,4000,'PENDING','historical')",e,gift);
        assertThrows(IllegalArgumentException.class,()->finance.verify(e,reviewer,legacy,true,"No original account"));
        bank.statement(e,reviewer,account,"historical","7",LocalDate.now());
        finance.verify(e,reviewer,legacy,true,"Independently matched old reference",account);
        assertEquals(account,value("SELECT account_id n FROM legacy_payment_match WHERE payment_id=?",legacy));
        assertEquals(1,value("SELECT count(*) n FROM ledger_entry WHERE payment_id=?",legacy));
        assertEquals(18,value("SELECT sum(amount) n FROM ledger_entry WHERE event_id=?",e));
        assertTrue(db.exists("SELECT id FROM notice_outbox WHERE recipient=? AND source_key=?",manager,"decision-payment-"+second+"-CONFIRMED"));
        assertEquals(1,((List<?>)details.detail(e,reviewer,"PAYMENT",second).get("posting")).size());
    }

    @Test @SuppressWarnings("unchecked")
    void scopedCalendarMilestonesAndAssignmentsFollowCivilDates(){
        long owner=user("Owner"),staff=user("Staff"),other=user("Other");
        long e=weddings.create(owner,"Schedule","A","B","Hall",LocalDate.now(),"4000");
        member(e,owner,staff,"RECEPTION");member(e,owner,other,"CASHIER");
        LocalDate due=LocalDate.of(2025,3,3);
        planning.milestone(e,owner,"Prepare",due,staff);planning.milestone(e,owner,"Open",due.plusDays(1),owner);
        long first=value("SELECT id n FROM task_milestone WHERE event_id=? AND name='Prepare'",e);
        long next=value("SELECT id n FROM task_milestone WHERE event_id=? AND name='Open'",e);
        planning.scheduleMilestone(e,owner,next,due,first);
        assertThrows(IllegalArgumentException.class,()->planning.scheduleMilestone(e,owner,first,due,next));
        assertThrows(IllegalArgumentException.class,()->planning.finishMilestone(e,owner,next,true));
        var task=new PlanningService.Task("Receive vendors","Count stands",staff,due,"HIGH",null,first,due.minusDays(1));
        long t=planning.saveTask(e,owner,null,task);
        planning.checklist(e,owner,t,null,"Verify list",false);
        assertThrows(IllegalArgumentException.class,()->planning.taskStatus(e,staff,t,"DONE"));
        assertThrows(AccessDeniedException.class,()->planning.taskStatus(e,other,t,"BLOCKED"));
        planning.taskStatus(e,staff,t,"BLOCKED");
        var mine=(List<Map<String,Object>>)planning.taskBoard(e,staff).get("tasks");
        var week=TaskCalendar.build(mine,"WEEK",due,"BLOCKED",true);
        assertEquals(7,week.days().size());assertEquals(1,week.days().get(due).size());assertEquals(1,week.overdue());
        assertEquals(31,TaskCalendar.build(mine,"MONTH",due,"ALL",false).days().size());
        assertEquals(1,TaskCalendar.build(mine,"DAY",due,"ALL",false).days().size());
        assertTrue(((List<?>)planning.taskBoard(e,other).get("tasks")).isEmpty());
        planning.comment(e,staff,t,"<b>Counted</b>");
        assertTrue(db.exists("SELECT id FROM user_notice WHERE event_id=? AND recipient=? AND source_key LIKE 'task-comment-%'",e,owner));
        assertTrue(db.exists("SELECT id FROM task_assignment_history WHERE task_id=? AND assignee_id=? AND actor_id=?",t,staff,owner));
        assertThrows(IllegalArgumentException.class,()->planning.finishMilestone(e,staff,first,true));
        planning.checklist(e,staff,t,value("SELECT id n FROM task_check WHERE task_id=?",t),"",true);
        planning.taskStatus(e,staff,t,"DONE");planning.finishMilestone(e,staff,first,true);planning.finishMilestone(e,owner,next,true);
        assertThrows(IllegalArgumentException.class,()->planning.finishMilestone(e,staff,first,false));
        assertThrows(IllegalArgumentException.class,()->planning.taskStatus(e,staff,t,"IN_PROGRESS"));
        planning.finishMilestone(e,owner,next,false);planning.finishMilestone(e,staff,first,false);
        planning.taskStatus(e,staff,t,"IN_PROGRESS");
        assertEquals(0,TaskCalendar.build((List<Map<String,Object>>)planning.taskBoard(e,staff).get("tasks"),"DAY",due,"DONE",false).days().get(due).size());
    }

    @Test void scopedShiftHistoryAndWithdrawnTransferRetainOriginalCounts() throws Exception{
        long owner=user("Owner"),cashier=user("Cashier"),financeUser=user("Finance"),outside=user("Outside");
        long e=weddings.create(owner,"Closing register","A","B","Hall",LocalDate.now(),"4000");
        member(e,owner,cashier,"CASHIER");member(e,owner,financeUser,"FINANCE");
        weddings.transition(e,owner,"PREPARING");weddings.attest(e,owner,true,true,"Checked drawers");
        weddings.transition(e,owner,"READY");weddings.transition(e,owner,"ACTIVE");
        long station=value("SELECT min(id) n FROM station WHERE event_id=?",e);
        long shift=finance.open(e,cashier,station,"0","0");
        long guest=weddings.guest(e,owner,null,"Giver",null,"SHARED",null,1,false);
        long gift=finance.record(e,cashier,guest,UUID.randomUUID().toString(),"12","0","0","0",null,"","","","");
        finance.handover(e,cashier,"USD","3","External receiver");
        long transfer=value("SELECT id n FROM handover WHERE event_id=?",e);
        assertThrows(AccessDeniedException.class,()->custody.cancel(e,owner,transfer,"Mistake"));
        custody.cancel(e,cashier,transfer,"Count returned to drawer");custody.cancel(e,cashier,transfer,"Count returned to drawer");
        assertEquals("CANCELLED",history.receipt(e,cashier,transfer).get("status"));
        assertEquals("Count returned to drawer",history.receipt(e,owner,transfer).get("withdrawal_reason"));
        assertThrows(AccessDeniedException.class,()->history.receipt(e,outside,transfer));
        finance.close(e,cashier,"11","0","One dollar short");
        long firstCount=value("SELECT max(id) n FROM shift_count WHERE shift_id=?",shift);
        finance.reviewShiftCount(e,financeUser,shift,firstCount,false,"Recount");
        finance.close(e,cashier,"12","0","Recount complete");
        assertThrows(IllegalArgumentException.class,()->finance.reviewShiftCount(e,financeUser,shift,firstCount,true,"Stale"));
        assertThrows(IllegalArgumentException.class,()->finance.reviewShiftCount(e,financeUser,shift,null,true,"Missing count"));
        var filter=new CashHistoryService.Filter("CLOSED",station,cashier,LocalDate.now().minusDays(1),LocalDate.now().plusDays(1));
        var archive=history.history(e,owner,filter);
        assertEquals(1,archive.shifts().size());assertEquals(2,archive.counts().size());
        assertEquals("One dollar short",archive.counts().getFirst().get("reason"));
        assertEquals("CLOSED",archive.shifts().getFirst().get("status"));
        assertEquals(0,history.history(e,owner,new CashHistoryService.Filter("OPEN",null,null,null,null)).shifts().size());
        assertEquals('P',history.workbook(e,cashier,filter)[0]);
        assertEquals(0,value("SELECT count(*) n FROM financial_exception WHERE event_id=?",e));
        long damaged=db.insert("INSERT INTO payment(event_id,gift_id,method,currency,amount,fx,status,reference) VALUES(?,?,'BANK','USD',4,4000,'CONFIRMED','missing-historical-posting')",e,gift);
        assertEquals(damaged,value("SELECT source_id n FROM financial_exception WHERE event_id=? AND check_name='PAYMENT_POSTING'",e));
        assertEquals(0,value("SELECT count(*) n FROM ledger_entry WHERE payment_id=?",damaged));
    }

    @Test void encryptedPaymentQrAndIrreversibleRedactionRequireIndependentConfirmation() throws Exception{
        long owner=user("Owner"),reviewer=user("Finance"),cashier=user("Cashier");
        LocalDate date=LocalDate.now().plusDays(1);
        long e=weddings.create(owner,"Payment QR","A","B","Hall",date,"4000");
        member(e,owner,reviewer,"FINANCE");member(e,owner,cashier,"CASHIER");
        long account=bank.register(e,owner,"Venue","0011223344","USD");bank.verifyAccount(e,reviewer,account);
        invites.publish(e,owner,new InvitationService.PageForm("Welcome","Dinner","Hall",date,date));
        instructions.publish(e,owner,account,"0011223344",true);
        byte[] png=java.util.Base64.getDecoder().decode(InvitationQr.image("0011223344").split(",",2)[1]);
        var file=new org.springframework.mock.web.MockMultipartFile("file","code.png","image/png",png);
        UUID asset=qr.upload(e,owner,account,file);
        assertFalse(java.util.Arrays.equals(png,(byte[])db.one("SELECT content FROM bank_qr_asset WHERE id=?",asset).get("content")));
        assertThrows(AccessDeniedException.class,()->qr.image(e,cashier,asset));
        assertThrows(AccessDeniedException.class,()->qr.review(e,owner,asset,true,"0011223344","Self"));
        assertThrows(IllegalArgumentException.class,()->qr.review(e,reviewer,asset,true,"55555555","Wrong destination"));
        qr.review(e,reviewer,asset,true,"0011223344","Verified recipient in banking application");
        assertThrows(IllegalArgumentException.class,()->qr.publish(e,owner,asset,false));
        qr.publish(e,owner,asset,true);
        int version=(int)value("SELECT version n FROM invitation_page WHERE event_id=?",e);
        assertArrayEquals(qr.image(e,reviewer,asset).bytes(),qr.published(e,version).bytes());
        assertEquals(true,instructions.forGuest(e,version).get("qrAvailable"));qr.withdraw(e,owner);
        assertThrows(IllegalArgumentException.class,()->qr.published(e,version));
        var masked=EvidenceRedaction.apply(PrivateImageService.decode(file),"0,0,100,50");
        var bitmap=javax.imageio.ImageIO.read(new java.io.ByteArrayInputStream(masked.bytes()));
        assertEquals(0,bitmap.getRGB(0,0)&0xFFFFFF);assertEquals(0xFFFFFF,bitmap.getRGB(0,bitmap.getHeight()-1)&0xFFFFFF);
        assertThrows(IllegalArgumentException.class,()->EvidenceRedaction.apply(PrivateImageService.decode(file),"70,0,90,100"));
        assertEquals(0,value("SELECT count(*) n FROM ledger_entry WHERE event_id=?",e));
    }

    @Test void vendorContractsUseNormalExpenseApprovalAndOriginalCurrencyTotals(){
        long owner=user("Owner"),reviewer=user("Finance"),outside=user("Other");
        LocalDate day=LocalDate.now(java.time.ZoneId.of("Asia/Phnom_Penh"));
        long event=weddings.create(owner,"Contract books","A","B","Hall",day,"4000");
        long otherEvent=weddings.create(owner,"Next ceremony","A","B","Hall",day,"4100");
        member(event,owner,reviewer,"FINANCE");
        planning.categorySetting(event,owner,"Lighting");
        planning.vendor(event,owner,new PlanningService.Vendor("Lamp hire","Lighting","012345678","Phnom Penh","Delivery by noon"));
        long vendor=value("SELECT id n FROM plan_vendor WHERE event_id=?",event);
        planning.reuseVendor(otherEvent,owner,vendor);planning.reuseVendor(otherEvent,owner,vendor);
        assertEquals(1,value("SELECT count(*) n FROM plan_vendor WHERE event_id=? AND source_vendor=?",otherEvent,vendor));
        planning.quote(event,owner,new PlanningService.Quote(vendor,"20 lamps","KHR","80000",day.plusDays(4),"Return next day"));
        planning.quote(event,owner,new PlanningService.Quote(vendor,"10 lamps","USD","15",day.plusDays(4),"Pickup"));
        long quote=value("SELECT id n FROM vendor_quote WHERE event_id=? AND currency='KHR'",event);
        assertEquals(2,((List<?>)planning.finances(event,owner).get("quotes")).size());
        planning.selectQuote(event,owner,quote,"Includes delivery","LIGHT-1");
        planning.contract(event,owner,quote,day,"20000");planning.deliverable(event,owner,quote,null,"Install lamps",day.plusDays(1),null);
        long delivery=value("SELECT id n FROM contract_deliverable WHERE quote_id=?",quote);
        long expense=planning.contractExpense(event,owner,quote,day.plusDays(1));
        assertEquals(expense,planning.contractExpense(event,owner,quote,day.plusDays(1)));
        assertEquals("DRAFT",db.one("SELECT status FROM plan_expense WHERE id=?",expense).get("status"));
        planning.expenseState(event,owner,expense,"PENDING");
        db.update("UPDATE plan_expense SET created_at=now()-interval '3 days' WHERE id=?",expense);
        reminders.send();reminders.send();
        assertEquals(1,value("SELECT count(*) n FROM notice_outbox WHERE event_id=? AND recipient=? AND source_key LIKE 'review-reminder-%'",event,reviewer));
        assertFalse(((List<?>)details.detail(event,reviewer,"EXPENSE",expense).get("decisions")).isEmpty());
        assertThrows(AccessDeniedException.class,()->details.detail(event,outside,"EXPENSE",expense));
        planning.review(event,reviewer,"expense",expense,true,"Checked signed contract");
        planning.pay(event,owner,new PlanningService.Payment(expense,"20000","BANK","Bank paid deposit",null));
        var summary=planning.expenseReport(event,owner,"PARTIALLY_PAID","Lighting",vendor,day,day);
        assertEquals(1,summary.rows().size());assertEquals(60000,((Number)summary.totals().getFirst().get(3)).intValue());
        assertEquals(5,((Number)summary.totals().getFirst().get(4)).intValue());
        assertThrows(IllegalArgumentException.class,()->planning.acceptDelivery(event,owner,quote,"Early"));
        planning.deliverable(event,owner,quote,delivery,null,null,"Installed and tested");
        planning.acceptDelivery(event,owner,quote,"Installation verified");
        assertEquals(true,reports.workbook(event,owner,OperationsReportService.Report.CONTRACTS).rows().iterator().next().getLast());
        assertEquals(0,value("SELECT count(*) n FROM ledger_entry WHERE event_id=?",event));
    }
}
