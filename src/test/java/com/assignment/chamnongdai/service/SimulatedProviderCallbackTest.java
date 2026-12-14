package com.assignment.chamnongdai.service;

import com.assignment.chamnongdai.repository.Store;
import java.io.ByteArrayOutputStream;
import java.io.DataOutputStream;
import java.io.IOException;
import java.math.BigDecimal;
import java.security.MessageDigest;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.HexFormat;
import java.util.UUID;
import javax.crypto.KeyGenerator;
import javax.crypto.Mac;
import javax.crypto.SecretKey;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.transaction.annotation.Transactional;
import static org.junit.jupiter.api.Assertions.*;

/** AT-053 uses a synthetic protocol, temporary receipt storage and real PostgreSQL finance services. */
@SpringBootTest
@EnabledIfEnvironmentVariable(named="RUN_DB_TESTS",matches="true")
@Transactional
class SimulatedProviderCallbackTest {
    @Autowired Store db;
    @Autowired AccountService accounts;
    @Autowired WeddingService weddings;
    @Autowired BankService banking;
    @Autowired FinanceService finance;

    private record Callback(UUID providerEvent,long ceremony,long payment,long account,String currency,String amount,String reference,String status) {
        byte[] body() throws IOException {
            var buffer=new ByteArrayOutputStream();
            try(var out=new DataOutputStream(buffer)) {
                out.writeUTF(providerEvent.toString());out.writeLong(ceremony);out.writeLong(payment);out.writeLong(account);
                out.writeUTF(currency);out.writeUTF(amount);out.writeUTF(reference);out.writeUTF(status);
            }
            return buffer.toByteArray();
        }
    }
    private static byte[] sign(SecretKey key,Callback callback) throws Exception {
        var mac=Mac.getInstance("HmacSHA256");mac.init(key);
        return mac.doFinal(callback.body());
    }
    private void receive(SecretKey verificationKey,long reviewer,Callback callback,byte[] signature) throws Exception {
        if(!MessageDigest.isEqual(sign(verificationKey,callback),signature))
            throw new IllegalArgumentException("Invalid synthetic signature");
        var expected=db.one("""
            SELECT p.currency,p.amount,p.reference,p.receiving_account_id FROM payment p JOIN receiving_account a
            ON a.event_id=p.event_id AND a.id=p.receiving_account_id AND a.active AND a.verified_at IS NOT NULL
            WHERE p.event_id=? AND p.id=? FOR UPDATE OF p
            """,callback.ceremony,callback.payment);
        if(!"SETTLED".equals(callback.status) || !expected.get("receiving_account_id").equals(callback.account)
                || !expected.get("currency").equals(callback.currency) || !expected.get("reference").equals(callback.reference)
                || ((BigDecimal)expected.get("amount")).compareTo(new BigDecimal(callback.amount))!=0)
            throw new IllegalArgumentException("Callback does not match the expected transfer");

        var fingerprint=HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(callback.body()));
        int claimed=db.update("INSERT INTO pg_temp.callback_receipt(id,fingerprint) VALUES(?,?) ON CONFLICT(id) DO NOTHING",
            callback.providerEvent,fingerprint);
        if(claimed==1) {
            banking.statement(callback.ceremony,reviewer,callback.account,callback.reference,callback.amount,LocalDate.now(ZoneId.of("Asia/Phnom_Penh")));
        } else if(!fingerprint.equals(db.one("SELECT fingerprint FROM pg_temp.callback_receipt WHERE id=?",callback.providerEvent).get("fingerprint"))) {
            throw new IllegalArgumentException("Provider event already identifies a different transfer");
        }
        // Exact replays reach the existing idempotent decision path and retain its original reason and reviewer.
        finance.verify(callback.ceremony,reviewer,callback.payment,true,"Synthetic provider event "+callback.providerEvent);
    }

    @Test void authenticatedSettlementPostsOnceAndRejectsForgedOrMismatchedCallbacks() throws Exception {
        db.update("CREATE TEMP TABLE callback_receipt(id uuid PRIMARY KEY,fingerprint text NOT NULL) ON COMMIT DROP");
        var keys=KeyGenerator.getInstance("HmacSHA256");
        SecretKey key=keys.generateKey(),wrongKey=keys.generateKey();
        String suffix=UUID.randomUUID().toString(),email="reviewer-"+suffix+"@example.test";
        long owner=accounts.register("Fixture owner","owner-"+suffix+"@example.test","SyntheticPayment123!");
        long reviewer=accounts.register("Fixture reviewer",email,"SyntheticPayment123!");
        db.update("UPDATE app_user SET verified_at=now() WHERE id=?",reviewer);
        long event=weddings.create(owner,"Synthetic callback","A","B","Venue",LocalDate.now(),"4000");
        weddings.member(event,owner,email,"FINANCE");
        weddings.transition(event,owner,"PREPARING");weddings.attest(event,owner,true,true,"Synthetic rehearsal");
        weddings.transition(event,owner,"READY");weddings.transition(event,owner,"ACTIVE");
        long account=banking.register(event,owner,"Synthetic bank",suffix,"USD");banking.verifyAccount(event,reviewer,account);
        long guest=weddings.guest(event,owner,null,"Guest",null,"SHARED",null,1,false);
        long payment=record(event,owner,guest,account,"fixture-one");
        UUID eventId=UUID.randomUUID();
        var valid=new Callback(eventId,event,payment,account,"USD","7.00","fixture-one","SETTLED");
        assertThrows(IllegalArgumentException.class,()->receive(key,reviewer,valid,sign(wrongKey,valid)));
        for(var invalid:new Callback[]{
                new Callback(eventId,event,payment,account+1,"USD","7.00","fixture-one","SETTLED"),
                new Callback(eventId,event,payment,account,"KHR","7","fixture-one","SETTLED"),
                new Callback(eventId,event,payment,account,"USD","8.00","fixture-one","SETTLED"),
                new Callback(eventId,event,payment,account,"USD","7.00","fixture-two","SETTLED"),
                new Callback(eventId,event,payment,account,"USD","7.00","fixture-one","PENDING")})
            assertThrows(IllegalArgumentException.class,()->receive(key,reviewer,invalid,sign(key,invalid)));
        assertFalse(db.exists("SELECT id FROM ledger_entry WHERE event_id=?",event));
        assertFalse(db.exists("SELECT id FROM pg_temp.callback_receipt"));
        receive(key,reviewer,valid,sign(key,valid));
        receive(key,reviewer,valid,sign(key,valid));
        long second=record(event,owner,guest,account,"fixture-two");
        var reused=new Callback(eventId,event,second,account,"USD","7.00","fixture-two","SETTLED");
        assertThrows(IllegalArgumentException.class,()->receive(key,reviewer,reused,sign(key,reused)));
        assertEquals("PENDING",db.one("SELECT status FROM payment WHERE id=?",second).get("status"));
        assertEquals("CONFIRMED",db.one("SELECT status FROM payment WHERE id=?",payment).get("status"));
        assertEquals(1,db.rows("SELECT id FROM bank_statement_line WHERE event_id=?",event).size());
        assertEquals(1,db.rows("SELECT id FROM pg_temp.callback_receipt").size());
        var posted=db.rows("SELECT currency,amount,payment_id FROM ledger_entry WHERE event_id=?",event);
        assertEquals(1,posted.size());assertEquals(payment,posted.getFirst().get("payment_id"));
        assertEquals("USD",posted.getFirst().get("currency"));assertEquals(0,new BigDecimal("7").compareTo((BigDecimal)posted.getFirst().get("amount")));
    }
    private long record(long event,long owner,long guest,long account,String reference) {
        long gift=finance.record(event,owner,guest,UUID.randomUUID().toString(),"0","0","7","0","BANK",reference,"","","",account,null);
        return (long)db.one("SELECT id FROM payment WHERE event_id=? AND gift_id=?",event,gift).get("id");
    }
}
