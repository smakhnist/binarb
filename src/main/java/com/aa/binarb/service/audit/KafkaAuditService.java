package com.aa.binarb.service.audit;

import lombok.RequiredArgsConstructor;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.kafka.core.KafkaTemplate;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;

@ConditionalOnProperty(name = "binarb.kafka.enable", havingValue = "true", matchIfMissing = true)
@Service
@RequiredArgsConstructor
public class KafkaAuditService implements AuditService {
    private static final String AUDIT_MESSAGE_KEY = "audit";
    private static final String HEALTH_CHECK_MESSAGE_KEY = "health-check";

    private final KafkaTemplate<String, Audit> kafkaTemplate;
    private final KafkaTemplate<String, String> healthCheckTemplate;

    @Value("${binarb.audit.kafka.topicName}")
    private String topicName;

    @Scheduled(fixedDelayString = "${kafka.healthCheckDelayMilliseconds}")
    private void healthCheckScheduled() {
        healthCheckTemplate.send(topicName, HEALTH_CHECK_MESSAGE_KEY, "health-check");
    }

    public void audit(Audit audit) {
        kafkaTemplate.send(topicName, AUDIT_MESSAGE_KEY, audit);
    }
}
