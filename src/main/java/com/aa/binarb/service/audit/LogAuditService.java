package com.aa.binarb.service.audit;

import lombok.extern.slf4j.Slf4j;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Service;

@Slf4j
@Service
@ConditionalOnProperty(name = "binarb.kafka.enable", havingValue = "false")
public class LogAuditService implements AuditService {
    @Override
    public void audit(Audit audit) {
        log.info("" + audit);
    }
}
