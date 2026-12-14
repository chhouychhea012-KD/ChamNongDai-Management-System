package com.assignment.chamnongdai.security;

import com.assignment.chamnongdai.repository.Store;
import com.assignment.chamnongdai.service.AccountService;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import static org.junit.jupiter.api.Assertions.*;

@SpringBootTest
@EnabledIfEnvironmentVariable(named="RUN_DB_TESTS", matches="true")
class LoginSessionsTest {
    @Autowired Store db;
    @Autowired AccountService accounts;
    @Autowired LoginSessions sessions;

    @Test void sessionsBindTheCredentialCheckedAtLoginAndTheCurrentAccountAndRole() {
        String email = UUID.randomUUID() + "@example.test";
        String password = "A local session fixture password";
        long actor = accounts.create("Account session fixture", email, password, "CLIENT");
        String hash = (String)db.one("SELECT password_hash FROM app_user WHERE id=?", actor).get("password_hash");
        var principal = new AccountPrincipal(email, hash, "CLIENT", true);
        var auth = UsernamePasswordAuthenticationToken.authenticated(principal, null, principal.getAuthorities());
        principal.eraseCredentials();
        var started = sessions.start(principal, null);
        assertNotNull(started);
        assertNotNull(sessions.active(started.key(), auth));
        var other = UsernamePasswordAuthenticationToken.authenticated("someone-else@example.test", null, principal.getAuthorities());
        assertNull(sessions.active(started.key(), other));
        db.update("UPDATE app_user SET role='ADMIN' WHERE id=?", actor);
        assertNull(sessions.active(started.key(), auth));
        assertNull(sessions.start(principal, null));
        db.update("UPDATE app_user SET role='CLIENT' WHERE id=?", actor);
        accounts.changePassword(actor, password, "Another local session fixture phrase", "Another local session fixture phrase");
        assertNull(sessions.active(started.key(), auth));
        assertNull(sessions.start(principal, null));
    }
}
