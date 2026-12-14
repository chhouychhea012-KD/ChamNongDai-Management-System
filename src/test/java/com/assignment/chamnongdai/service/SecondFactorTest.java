package com.assignment.chamnongdai.service;

import com.assignment.chamnongdai.repository.Store;
import java.time.Instant;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import static org.junit.jupiter.api.Assertions.*;

@SpringBootTest(properties="MFA_ENCRYPTION_KEY=AAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAA=")
@EnabledIfEnvironmentVariable(named="RUN_DB_TESTS",matches="true")
class SecondFactorTest {
    @Autowired SecondFactorService factors; @Autowired AccountService accounts; @Autowired Store db;
    @Test void rfcTimeCodeAndOneUseRecovery() {
        assertEquals("287082",SecondFactorService.code("GEZDGNBVGY3TQOJQGEZDGNBVGY3TQOJQ",1));
        String password="TestFixtureSecret123!";
        long user=accounts.create("OTP user",UUID.randomUUID()+"@example.test",password,"CLIENT");
        UUID session=UUID.randomUUID();
        db.update("INSERT INTO account_session(session_key,user_id) VALUES(?,?)",session,user);
        assertThrows(IllegalArgumentException.class,()->factors.begin(user,"incorrect"));
        String seed=factors.begin(user,password);
        long step=Instant.now().getEpochSecond()/30;
        String previous=SecondFactorService.code(seed,step-1);
        var recovery=factors.enroll(user,session,seed,previous);
        assertEquals(8,recovery.size()); assertTrue(factors.enrolled(user));
        String fresh=SecondFactorService.code(seed,step);
        factors.challenge(user,session,fresh);
        assertThrows(IllegalArgumentException.class,()->factors.challenge(user,session,fresh));
        factors.challenge(user,session,recovery.getFirst());
        assertThrows(IllegalArgumentException.class,()->factors.challenge(user,session,recovery.getFirst()));
    }
}

