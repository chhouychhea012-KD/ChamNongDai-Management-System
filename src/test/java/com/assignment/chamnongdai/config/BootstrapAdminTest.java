package com.assignment.chamnongdai.config;

import com.assignment.chamnongdai.repository.Store;
import com.assignment.chamnongdai.service.AccountService;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.Mockito.*;

class BootstrapAdminTest {
    @Test
    void passwordCanBeRemovedAfterInitialization() throws Exception {
        Store db = mock(Store.class);
        AccountService accounts = mock(AccountService.class);
        when(db.exists("SELECT id FROM app_user WHERE role='SUPER_ADMIN'")).thenReturn(true);
        new BootstrapAdmin().bootstrap(db, accounts, "owner@example.test", "").run(null);
        verifyNoInteractions(accounts);
    }

    @Test
    void firstInitializationStillRequiresBothCredentials() {
        var runner = new BootstrapAdmin().bootstrap(mock(Store.class), mock(AccountService.class),
                "owner@example.test", "");
        assertThrows(IllegalArgumentException.class, () -> runner.run(null));
    }
}
