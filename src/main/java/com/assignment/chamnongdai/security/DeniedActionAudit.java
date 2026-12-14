package com.assignment.chamnongdai.security;

import com.assignment.chamnongdai.repository.Store;
import com.assignment.chamnongdai.service.AuditTrail;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

@Service
public class DeniedActionAudit {
    private final Store db;

    public DeniedActionAudit(Store db) { this.db=db; }

    @Transactional(propagation=Propagation.REQUIRES_NEW)
    public void record(String authenticatedAccount,String operation,Long event,Long workspace) {
        var accounts=db.rows("SELECT id FROM app_user WHERE email=?",authenticatedAccount);
        if(accounts.isEmpty()) return;
        long actor=(Long)accounts.getFirst().get("id");
        if(workspace!=null) {
            AuditTrail.workspace(db,workspace,actor,"ACCESS_DENIED","WORKSPACE",workspace,"DENIED",operation,null,null,null);
        } else {
            // Unauthorized tenant IDs never enter another tenant's journal.
            AuditTrail.record(db,event,actor,"ACCESS_DENIED",operation,event==null?"PERMISSION":"EVENT",
                    event==null?operation:event,"DENIED",null,null,null);
        }
    }
}
