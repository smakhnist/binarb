package com.aa.binarb.service.audit;

import lombok.Builder;
import lombok.ToString;

@Builder
@ToString
public class Audit {
    private AuditType type;
    private String pair;
    private String message;
    private Exception exception;
    private Object object;
}
