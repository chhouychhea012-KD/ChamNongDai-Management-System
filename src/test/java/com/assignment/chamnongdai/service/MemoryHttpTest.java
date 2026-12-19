package com.assignment.chamnongdai.service;

import com.assignment.chamnongdai.repository.Store;
import jakarta.servlet.Filter;
import java.nio.file.*;
import java.time.LocalDate;
import java.util.*;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.mock.web.MockHttpSession;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.security.web.csrf.CsrfToken;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.web.context.WebApplicationContext;
import static org.junit.jupiter.api.Assertions.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;

@SpringBootTest
@EnabledIfEnvironmentVariable(named="RUN_DB_TESTS",matches="true")
class MemoryHttpTest {
    @DynamicPropertySource static void storage(DynamicPropertyRegistry properties) {
        properties.add("APP_MEMORY_ROOT", () -> Path.of("target/memory-http-storage").toAbsolutePath().toString());
    }
    @Autowired WebApplicationContext context;
    @Autowired @Qualifier("springSecurityFilterChain") Filter security;
    @Autowired AccountService accounts;
    @Autowired WeddingService weddings;
    @Autowired Store db;

    private record Login(MockHttpSession session, CsrfToken csrf) {}
    private Login login(MockMvc mvc, String email, String password) throws Exception {
        var request = mvc.perform(get("/login").servletPath("/login")).andReturn().getRequest();
        var csrf = (CsrfToken)request.getAttribute(CsrfToken.class.getName());
        var response = mvc.perform(post("/login").servletPath("/login")
            .session((MockHttpSession)request.getSession()).param(csrf.getParameterName(),csrf.getToken())
            .param("username",email).param("password",password)).andReturn();
        assertEquals(302,response.getResponse().getStatus());
        var session = (MockHttpSession)response.getRequest().getSession();
        var next = mvc.perform(get("/dashboard").servletPath("/dashboard").session(session)).andReturn().getRequest();
        var token = (CsrfToken)next.getAttribute(CsrfToken.class.getName());
        token.getToken(); return new Login(session,token);
    }

    @Test void realMvcFormsPersistAndRetrievePhotosWithOwnershipCsrfAndVersions() throws Exception {
        MockMvc mvc = MockMvcBuilders.webAppContextSetup(context).addFilters(security).build();
        String email = UUID.randomUUID()+"@example.test", password = "MemoryHttpFixture123!";
        long owner = accounts.create("Memory HTTP",email,password,"CLIENT");
        db.update("UPDATE app_user SET verified_at=now() WHERE id=?",owner);
        long event = weddings.create(owner,"Memory HTTP ceremony","A","B","Hall",LocalDate.now(),"4000");
        Login login = login(mvc,email,password);
        String path = "/events/" + event + "/memories";
        var index = mvc.perform(get(path).servletPath(path).session(login.session)).andReturn().getResponse();
        assertEquals(200,index.getStatus()); assertTrue(index.getContentAsString().contains("multipart/form-data"));
        assertEquals(403,mvc.perform(multipart(path).file(MemoryStorageTest.photo()).param("caption","No CSRF")
            .servletPath(path).session(login.session)).andReturn().getResponse().getStatus());
        var saved = mvc.perform(multipart(path).file(MemoryStorageTest.photo()).servletPath(path).session(login.session)
            .param("caption","Private photo").param(login.csrf.getParameterName(),login.csrf.getToken())).andReturn().getResponse();
        assertEquals(302,saved.getStatus()); assertEquals(path,saved.getRedirectedUrl());
        var row = db.one("SELECT id FROM event_memory WHERE event_id=? AND removed_at IS NULL",event);
        UUID id = (UUID)row.get("id"); String media = path + "/" + id + "/media";
        var download = mvc.perform(get(media).servletPath(media).session(login.session)).andReturn().getResponse();
        assertEquals(200,download.getStatus()); assertEquals("image/png",download.getContentType());
        assertTrue(download.getHeader("Cache-Control").contains("no-store"));
        assertArrayEquals(MemoryStorageTest.photo().getBytes(),download.getContentAsByteArray());
        var range = mvc.perform(get(media).servletPath(media).session(login.session).header("Range","bytes=0-9")).andReturn().getResponse();
        assertEquals(206,range.getStatus()); assertEquals(10,range.getContentAsByteArray().length);
        String update = path + "/" + id + "/caption";
        assertEquals(302,mvc.perform(post(update).servletPath(update).session(login.session)
            .param("version","0").param("caption","Updated through MVC")
            .param(login.csrf.getParameterName(),login.csrf.getToken())).andReturn().getResponse().getStatus());
        var invalid = mvc.perform(multipart(path).file(new MockMultipartFile("file","bad.mp4","video/mp4",new byte[]{1,2,3}))
            .servletPath(path).session(login.session).param("caption","Preserved caption")
            .param(login.csrf.getParameterName(),login.csrf.getToken())).andReturn().getResponse();
        assertEquals(400,invalid.getStatus()); assertTrue(invalid.getContentAsString().contains("value=\"Preserved caption\""));

        String outsideEmail = UUID.randomUUID()+"@example.test";
        long outside = accounts.create("Other user",outsideEmail,password,"CLIENT");
        db.update("UPDATE app_user SET verified_at=now() WHERE id=?",outside);
        db.update("INSERT INTO event_member(event_id,user_id,role) VALUES(?,?,'MANAGER')",event,outside);
        Login stranger = login(mvc,outsideEmail,password);
        assertEquals(403,mvc.perform(get(media).servletPath(media).session(stranger.session)).andReturn().getResponse().getStatus());
        assertEquals(403,mvc.perform(get(path).servletPath(path).session(stranger.session)).andReturn().getResponse().getStatus());
        assertEquals(302,mvc.perform(get(media).servletPath(media)).andReturn().getResponse().getStatus());
        String remove = path + "/" + id + "/remove";
        assertEquals(302,mvc.perform(post(remove).servletPath(remove).session(login.session).param("version","1")
            .param(login.csrf.getParameterName(),login.csrf.getToken())).andReturn().getResponse().getStatus());
        assertNotEquals(200,mvc.perform(get(media).servletPath(media).session(login.session)).andReturn().getResponse().getStatus());
        // Optional isolated browser rehearsal reuses only these disposable credentials.
        String output = System.getenv("MEMORY_BROWSER_FIXTURE");
        if (output != null) {
            Path destination = Path.of(output); Files.createDirectories(destination.toAbsolutePath().getParent());
            Files.writeString(destination,"{\"email\":\""+email+"\",\"password\":\""+password+"\",\"event\":"+event+"}");
        }
    }
}
