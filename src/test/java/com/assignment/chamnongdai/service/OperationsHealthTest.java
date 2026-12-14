package com.assignment.chamnongdai.service;

import com.assignment.chamnongdai.repository.Store;
import java.util.Map;
import java.util.Set;
import org.junit.jupiter.api.Test;
import org.springframework.dao.DataAccessResourceFailureException;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.*;

class OperationsHealthTest {
    @Test void staleBackupFailedWorkerDiskPressureAndConnectionLossProduceSafeComponentNames() {
        var db=mock(Store.class);
        var backup=mock(BackupStatus.class);
        when(backup.inspect()).thenReturn(new BackupStatus.Report("stale",null,null));
        when(db.one(anyString())).thenReturn(Map.of("mail",true,"inbox",false,"exports",true));
        assertEquals(Set.of("mail","exports","disk","backup"),new OperationsHealth(db,backup,Long.MAX_VALUE).alerts());
        when(db.one(anyString())).thenThrow(new DataAccessResourceFailureException("private diagnostic"));
        when(backup.inspect()).thenReturn(new BackupStatus.Report("current",null,null));
        assertEquals(Set.of("database"),new OperationsHealth(db,backup,0).alerts());
        reset(db);
        when(db.one(anyString())).thenReturn(Map.of("mail",false,"inbox",false,"exports",false));
        assertTrue(new OperationsHealth(db,backup,0).alerts().isEmpty());
    }
}
