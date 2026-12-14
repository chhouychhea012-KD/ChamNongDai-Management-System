package com.assignment.chamnongdai.security;

import com.assignment.chamnongdai.repository.Store;
import com.assignment.chamnongdai.service.AccountService;
import com.assignment.chamnongdai.service.IdentityService;
import jakarta.servlet.Filter;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.mock.web.MockHttpSession;
import org.springframework.security.web.csrf.CsrfToken;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.web.context.WebApplicationContext;

import static org.junit.jupiter.api.Assertions.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;

@SpringBootTest(properties="APP_REQUIRE_VERIFIED_EMAIL=true")
@EnabledIfEnvironmentVariable(named="RUN_DB_TESTS",matches="true")
class VerifiedLoginPolicyTest {
    @Autowired WebApplicationContext context;
    @Autowired @Qualifier("springSecurityFilterChain") Filter security;
    @Autowired AccountService accounts;
    @Autowired Store db;

    @Test
    void requiredPolicyDeniesLoginUntilAnUnexpiredSingleUseTokenIsConsumed() throws Exception {
        var mvc=MockMvcBuilders.webAppContextSetup(context).addFilters(security).build();
        String email=UUID.randomUUID()+"@example.test", password=UUID.randomUUID().toString();
        long user=accounts.register("Verification fixture",email,password);
        var session=new MockHttpSession();
        assertEquals("/login?error",login(mvc,email,password,session));
        String token=UUID.randomUUID()+"-sample";
        db.insert("INSERT INTO account_token(user_id,purpose,digest,expires_at) VALUES(?,'VERIFY',?,now()-interval '1 hour')",
            user,IdentityService.digest(token));
        verify(mvc,session,token);
        assertNull(db.one("SELECT verified_at FROM app_user WHERE id=?",user).get("verified_at"));
        String fresh=UUID.randomUUID()+"-sample";
        db.insert("INSERT INTO account_token(user_id,purpose,digest,expires_at) VALUES(?,'VERIFY',?,now()+interval '1 hour')",
            user,IdentityService.digest(fresh));
        verify(mvc,session,fresh);
        assertNotNull(db.one("SELECT used_at FROM account_token WHERE digest=?",IdentityService.digest(fresh)).get("used_at"));
        assertEquals("/dashboard",login(mvc,email,password,session));
    }

    private CsrfToken csrf(MockMvc mvc,MockHttpSession session) throws Exception {
        var request=mvc.perform(get("/login").servletPath("/login").session(session)).andReturn().getRequest();
        return (CsrfToken)request.getAttribute(CsrfToken.class.getName());
    }

    private String login(MockMvc mvc,String email,String password,MockHttpSession session) throws Exception {
        var token=csrf(mvc,session);
        return mvc.perform(post("/login").servletPath("/login").session(session)
            .param(token.getParameterName(),token.getToken()).param("username",email).param("password",password))
            .andReturn().getResponse().getRedirectedUrl();
    }

    private void verify(MockMvc mvc,MockHttpSession session,String value) throws Exception {
        var token=csrf(mvc,session);
        mvc.perform(post("/verify-email").servletPath("/verify-email").session(session)
            .param(token.getParameterName(),token.getToken()).param("token",value)).andReturn();
    }
}
