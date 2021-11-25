package com.aa.binarb.service.audit;

import java.io.Serializable;

public interface AuditService {
    void audit(Audit audit);

    default void audit(AuditType auditType, String message){
        audit(auditType, message, null);
    }

    default void audit(AuditType auditType, String message, Object object){
        Audit audit = Audit.builder().type(auditType)
                .message(message)
                .object(object)
                .build();
        audit(audit);
    }
}
