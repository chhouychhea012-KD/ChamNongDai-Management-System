package com.assignment.chamnongdai.service;

import com.assignment.chamnongdai.controller.MemoryController;
import com.assignment.chamnongdai.repository.Store;
import com.assignment.chamnongdai.security.Access;
import java.math.BigDecimal;
import java.sql.DriverManager;
import java.util.*;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfSystemProperty;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.datasource.SingleConnectionDataSource;
import org.springframework.security.access.AccessDeniedException;
import static org.junit.jupiter.api.Assertions.*;

/** Opt-in isolated PostgreSQL check. No Spring startup, application jobs, migrations, or live database access. */
@EnabledIfSystemProperty(named="platform.test.url", matches="jdbc:postgresql://127\\.0\\.0\\.1:55449/sa_review")
class SuperAdminOverviewDatabaseTest {
    private static long number(Map<String,Object> row,String key) { return ((Number)row.get(key)).longValue(); }
    private static long user(Store db,String role) {
        String suffix=UUID.randomUUID().toString();
        return db.insert("INSERT INTO app_user(email,display_name,password_hash,role) VALUES(?,?,?,?)",
            suffix+"@example.test","Isolated "+role,"not-a-login-credential",role);
    }
    private static long space(Store db,long actor) { return number(db.one("SELECT id FROM workspace WHERE owner_id=? AND kind='PERSONAL'",actor),"id"); }
    private static long invoice(Store db,long space,long plan,long owner,String currency,String amount) {
        return db.insert("INSERT INTO billing_invoice(workspace_id,plan_id,request_key,consented_by,currency,subtotal,total,status) VALUES(?,?,?,?,?,?,?,'PAID')",
            space,plan,UUID.randomUUID(),owner,currency,new BigDecimal(amount),new BigDecimal(amount));
    }
    private static void subscription(Store db,long space,long plan,long invoice,String status,String start,String end) {
        // The two SQL interval expressions are fixed test fixture constants, never request input.
        db.update("INSERT INTO workspace_subscription(workspace_id,plan_id,invoice_id,status,starts_at,ends_at) VALUES(?,?,?,?,now()+interval '"+start+"',now()+interval '"+end+"')",
            space,plan,invoice,status);
    }

    @Test void realSqlKeepsCurrenciesAndRefundsCorrectAndDoesNotGrantEventAccess() throws Exception {
        try (var connection=DriverManager.getConnection(System.getProperty("platform.test.url"),"sa_review","")) {
            connection.setAutoCommit(false);
            try {
                var db=new Store(new JdbcTemplate(new SingleConnectionDataSource(connection,true)));
                var platform=new PlatformService(db);
                var overview=new SuperAdminOverview(db,platform,new NotificationService(db));
                long admin=user(db,"SUPER_ADMIN"), normal=user(db,"ADMIN"), client=user(db,"CLIENT"), trial=user(db,"CLIENT");
                long space=space(db,client), trialSpace=space(db,trial), adminSpace=space(db,admin), normalSpace=space(db,normal);
                long event=db.insert("INSERT INTO wedding(owner_id,name,bride,groom,venue,event_date,fx) VALUES(?,'Isolated celebration','A','B','Fixture venue',current_date+7,4000)",client);
                long plan=db.insert("INSERT INTO plan_version(code,price,currency,period,details,event_limit,guest_limit,staff_limit,export_limit,author_id) VALUES('PRO',150,'USD','MONTH','Fixture',20,100,20,20,?)",admin);
                long paid=invoice(db,space,plan,client,"USD","150");
                long trialInvoice=invoice(db,trialSpace,plan,trial,"USD","0");
                long futureInvoice=invoice(db,adminSpace,plan,admin,"USD","150");
                long expiredInvoice=invoice(db,normalSpace,plan,normal,"USD","150");
                subscription(db,space,plan,paid,"ACTIVE","-1 day","1 day");
                subscription(db,trialSpace,plan,trialInvoice,"TRIAL","-1 day","1 day");
                subscription(db,adminSpace,plan,futureInvoice,"ACTIVE","1 day","2 days");
                subscription(db,normalSpace,plan,expiredInvoice,"ACTIVE","-2 days","-1 day");
                db.insert("INSERT INTO billing_invoice(workspace_id,plan_id,request_key,consented_by,currency,subtotal,total,status) VALUES(?,?,?,?,'USD',150,150,'OPEN')",space,plan,UUID.randomUUID(),client);
                db.insert("INSERT INTO billing_invoice(workspace_id,plan_id,request_key,consented_by,currency,subtotal,total,status,effective_at,preceding_invoice) VALUES(?,?,?,?,'USD',150,150,'SCHEDULED',now()+interval '2 days',?)",
                    adminSpace,plan,UUID.randomUUID(),admin,futureInvoice);
                long payment=db.insert("INSERT INTO billing_payment(invoice_id,amount,currency,reference,verified_by) VALUES(?,150,'USD',?,?)",paid,UUID.randomUUID().toString(),admin);
                for (String amount:List.of("20","10")) db.insert("INSERT INTO billing_refund(payment_id,amount,reference,verified_by) VALUES(?,?,?,?)",payment,new BigDecimal(amount),UUID.randomUUID().toString(),admin);
                long khrSpace=db.insert("INSERT INTO workspace(owner_id,name,kind) VALUES(?,'Isolated KHR workspace','FAMILY')",client);
                long khrInvoice=invoice(db,khrSpace,plan,client,"KHR","400000");
                db.insert("INSERT INTO billing_payment(invoice_id,amount,currency,reference,verified_by) VALUES(?,400000,'KHR',?,?)",khrInvoice,UUID.randomUUID().toString(),admin);
                db.insert("INSERT INTO support_ticket(name,email,subject,message) VALUES('Fixture','fixture@example.test','Fixture','Fixture')");
                db.insert("INSERT INTO support_ticket(name,email,subject,message,status) VALUES('Fixture','fixture@example.test','Fixture','Fixture','RESOLVED')");
                db.insert("INSERT INTO audit_log(actor_id,action,detail) VALUES(?,'TEST_PLATFORM_ACTION','sensitive-detail-must-not-leak')",admin);
                db.insert("INSERT INTO audit_log(event_id,actor_id,action,detail) VALUES(?,?,'PRIVATE_EVENT_SENTINEL','private-finance-detail')",event,client);
                db.insert("INSERT INTO user_notice(recipient,message,source_key) VALUES(?,'Fixture',?)",admin,UUID.randomUUID().toString());

                var model=overview.load(admin);
                @SuppressWarnings("unchecked") var stats=(Map<String,Object>)model.get("controlStats");
                assertEquals(4,number(stats,"users")); assertEquals(5,number(stats,"workspaces"));
                assertEquals(1,number(stats,"events")); assertEquals(1,number(stats,"active_subscriptions"));
                assertEquals(1,number(stats,"trials")); assertEquals(1,number(stats,"open_invoices"));
                assertEquals(1,number(stats,"scheduled_invoices")); assertEquals(2,number(stats,"tickets"));
                assertEquals(1,number(stats,"open_tickets")); assertEquals(1,number(stats,"activity"));
                assertEquals(1L,model.get("controlUnread"));
                @SuppressWarnings("unchecked") var revenue=(List<Map<String,Object>>)model.get("platformRevenue");
                assertEquals(2,revenue.size());
                var usd=revenue.stream().filter(r->"USD".equals(r.get("currency"))).findFirst().orElseThrow();
                var khr=revenue.stream().filter(r->"KHR".equals(r.get("currency"))).findFirst().orElseThrow();
                assertEquals(0,new BigDecimal("150").compareTo((BigDecimal)usd.get("total")));
                assertEquals(0,new BigDecimal("30").compareTo((BigDecimal)usd.get("refunded")));
                assertEquals(0,new BigDecimal("120").compareTo((BigDecimal)usd.get("net")));
                assertEquals(0,new BigDecimal("400000").compareTo((BigDecimal)khr.get("net")));
                @SuppressWarnings("unchecked") var plans=(List<Map<String,Object>>)model.get("subscriptionPlans");
                assertEquals(2,number(plans.getFirst(),"total"));
                @SuppressWarnings("unchecked") var growth=(List<Map<String,Object>>)model.get("growth");
                assertEquals(14,growth.size());
                assertEquals(4,growth.stream().mapToLong(r->number(r,"users")).sum());
                assertEquals(5,growth.stream().mapToLong(r->number(r,"workspaces")).sum());
                assertEquals(1,growth.stream().mapToLong(r->number(r,"events")).sum());
                assertFalse(model.toString().contains("sensitive-detail-must-not-leak"));
                assertFalse(model.toString().contains("PRIVATE_EVENT_SENTINEL"));
                assertFalse(model.toString().contains("not-a-login-credential"));
                assertThrows(AccessDeniedException.class,()->overview.load(normal));
                assertThrows(AccessDeniedException.class,()->overview.load(client));
                var access=new Access(db);
                assertThrows(AccessDeniedException.class,()->access.require(event,admin,"OWNER","FINANCE"));
                String email=(String)db.one("SELECT email FROM app_user WHERE id=?",admin).get("email");
                assertThrows(AccessDeniedException.class,()->new MemoryController(access,db,null).owner(event,()->email));
            } finally {
                // Roll back fixtures even when assertions fail; immutable source history is never deleted.
                connection.rollback();
            }
        }
    }
}
