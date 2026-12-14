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
class OperationsReportTest {
    @Autowired Store db;
    @Autowired WeddingService weddings;
    @Autowired OperationsReportService reports;
    @Test void everyCatalogQueryAndWorkbookUsesTheEventBoundary() {
        long owner=create("owner"),outsider=create("outsider");
        long event=weddings.create(owner,"Reports","A","B","Venue",LocalDate.now(),"4000");
        for(var report:OperationsReportService.Report.values()){
            assertNotNull(reports.page(event,owner,report,1).get("rows"));
            assertFalse(reports.workbook(event,owner,report).headers().isEmpty());
            assertThrows(AccessDeniedException.class,()->reports.page(event,outsider,report,1));
            assertThrows(AccessDeniedException.class,()->reports.workbook(event,outsider,report));
        }
    }
    private long create(String name){
        return db.insert("INSERT INTO app_user(display_name,email,password_hash,role) VALUES(?,?,'locked-fixture','CLIENT')",
            name,UUID.randomUUID()+"@example.test");
    }
}
