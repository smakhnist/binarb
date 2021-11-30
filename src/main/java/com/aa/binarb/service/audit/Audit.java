package com.aa.binarb.service.audit;

import lombok.Builder;
import lombok.Data;
import lombok.ToString;

@Builder
@ToString
@Data
public class Audit {
    private AuditType type;
    private String pair;
    private String message;
    private String exception;
    private Object object;
}
