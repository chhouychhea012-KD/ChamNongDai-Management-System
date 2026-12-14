package com.assignment.chamnongdai.service;

import com.assignment.chamnongdai.repository.Store;
import java.time.LocalDate;
import java.util.*;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import static org.junit.jupiter.api.Assertions.*;

@SpringBootTest
@EnabledIfEnvironmentVariable(named="RUN_DB_TESTS",matches="true")
class ExpenseCustodyTest {
    @Autowired Store db;
    @Autowired WeddingService weddings;
    @Autowired PlanningService planning;
    @Autowired FinanceService finance;
    @Autowired CustodyService custody;

    @Test void periodApprovalExplicitCustodyAndVerifiedSupplierReturn() {
        String suffix=UUID.randomUUID().toString();
        long owner=user("owner"+suffix),reviewer=user("review"+suffix),manager=user("manager"+suffix);
        LocalDate today=LocalDate.now(java.time.ZoneId.of("Asia/Phnom_Penh"));
        long event=weddings.create(owner,"Expense custody","A","B","Venue",today,"4000");
        weddings.member(event,owner,"review"+suffix+"@example.test","FINANCE");
        weddings.member(event,owner,"manager"+suffix+"@example.test","MANAGER");
        planning.budgetPolicy(event,owner,true);
        planning.budget(event,owner,new PlanningService.Allocation("Catering","80","USD","Approved period",today,today.plusDays(3)));
        planning.review(event,reviewer,"budget",id("SELECT id FROM budget_allocation WHERE event_id=?",event),true,null);
        planning.expense(event,owner,new PlanningService.Expense(null,"Catering","Before budget","USD","25",today,"B1","PENDING",today.minusDays(1)));
        long early=id("SELECT id FROM plan_expense WHERE event_id=?",event);
        assertThrows(IllegalArgumentException.class,()->planning.review(event,reviewer,"expense",early,true,"Outside period"));
        planning.expense(event,owner,new PlanningService.Expense(null,"Catering","Deposit","USD","25",today,"B2","PENDING",today));
        long expense=id("SELECT max(id) AS id FROM plan_expense WHERE event_id=?",event);
        planning.review(event,reviewer,"expense",expense,true,null);
        weddings.attest(event,owner,true,true,"Procedure rehearsal");
        for(String state:List.of("PREPARING","READY","ACTIVE")) weddings.transition(event,owner,state);
        finance.open(event,owner,id("SELECT id FROM station WHERE event_id=?",event),"100","0");
        custody.create(event,owner,"Family cash",reviewer);
        long account=id("SELECT id FROM custody_account WHERE event_id=?",event);
        custody.request(event,owner,null,account,null,null,"USD","50","Receipt to treasurer",UUID.randomUUID());
        long transfer=id("SELECT id FROM handover WHERE event_id=?",event);
        custody.acknowledge(event,reviewer,transfer);
        custody.review(event,manager,transfer,true);
        custody.request(event,reviewer,account,null,null,"Family member","USD","40","Reserved transfer",UUID.randomUUID());
        var payment=new PlanningService.Payment(expense,"20","CASH","Invoice payment",account);
        assertThrows(IllegalArgumentException.class,()->planning.pay(event,reviewer,payment));
        long pending=id("SELECT id FROM handover WHERE event_id=? AND status='PENDING'",event);
        custody.review(event,owner,pending,false);
        assertThrows(IllegalArgumentException.class,()->planning.pay(event,owner,payment));
        planning.pay(event,reviewer,payment);
        planning.pay(event,reviewer,payment);
        assertTrue(db.exists("SELECT id FROM custody_balance WHERE id=? AND usd=30",account));
        planning.returned(event,reviewer,expense,"5","Supplier return","Signed return");
        planning.returned(event,reviewer,expense,"5","Supplier return","Signed return");
        assertTrue(db.exists("SELECT id FROM custody_balance WHERE id=? AND usd=35",account));
        assertTrue(db.exists("SELECT expense_id FROM expense_net_payment WHERE expense_id=? GROUP BY expense_id HAVING sum(amount)=15",expense));
        assertFalse(db.exists("SELECT id FROM ledger_entry WHERE event_id=?",event));
        assertEquals(2,planning.planningReport(event,owner).size());
        planning.budget(event,owner,new PlanningService.Allocation("Catering","100","USD","Updated catering agreement",today,today.plusDays(3)));
        long revision=id("SELECT id FROM budget_allocation WHERE event_id=? AND status='PENDING'",event);
        planning.review(event,reviewer,"budget",revision,true,null);
        assertTrue(db.exists("SELECT id FROM budget_allocation WHERE event_id=? AND amount=80 AND status='APPROVED' AND reviewed_by=?",event,reviewer));
        assertTrue(db.exists("SELECT id FROM budget_allocation WHERE id=? AND amount=100 AND status='APPROVED' AND reason='Updated catering agreement'",revision));
    }
    long user(String name) {
        return db.insert("INSERT INTO app_user(display_name,email,password_hash,role,verified_at) VALUES(?,?,'fixture','CLIENT',now())",name,name+"@example.test");
    }
    long id(String sql,long event){return ((Number)db.one(sql,event).get("id")).longValue();}
}
