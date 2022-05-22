package com.aa.binarb.service.audit;

import org.apache.commons.lang3.exception.ExceptionUtils;

public interface AuditService {
    void audit(Audit audit);

    default void audit(AuditType auditType, String message){
        audit(auditType, message, null, null, null);
    }

    default void audit(AuditType auditType, String message, Throwable exception){
        audit(auditType, message, null, null, exception);
    }

    default void audit(AuditType auditType, String message, Object object){
        audit(auditType, message, null, object, null);
    }

    default void audit(AuditType auditType, String message, String pair, Object object){
        audit(auditType, message, pair, object, null);
    }

    default void audit(AuditType auditType, String message, String pair) {audit(auditType, message, pair, null, null);}

    default void audit(AuditType auditType, String message, String pair, Object object, Throwable exception) {
        Audit audit = Audit.builder().type(auditType)
                .message(message)
                .pair(pair)
                .object(object)
                .exception(exception != null ? ExceptionUtils.getStackTrace(exception) : null)
                .build();
        audit(audit);
    }
}
