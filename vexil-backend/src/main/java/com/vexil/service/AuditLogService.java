package com.vexil.service;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.vexil.model.AuditLog;
import com.vexil.model.Flag;
import com.vexil.repository.AuditLogRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Slf4j
@Service
@RequiredArgsConstructor
public class AuditLogService {

    private final AuditLogRepository auditLogRepository;
    private final ObjectMapper objectMapper;

    @Transactional
    public void logChange(String flagKey, String action, String username, Object oldState, Object newState) {
        try {
            String oldStateJson = oldState != null ? objectMapper.writeValueAsString(oldState) : null;
            String newStateJson = newState != null ? objectMapper.writeValueAsString(newState) : null;

            AuditLog logEntry = AuditLog.builder()
                    .flagKey(flagKey)
                    .action(action)
                    .modifiedBy(username)
                    .previousState(oldStateJson)
                    .newState(newStateJson)
                    .build();

            auditLogRepository.save(logEntry);
            log.info("AuditLog created. Action: [{}], Flag: [{}], User: [{}]", action, flagKey, username);
        } catch (Exception e) {
            log.error("Failed to write audit log for flag {}", flagKey, e);
        }
    }

    public Page<AuditLog> getLogs(Pageable pageable) {
        return auditLogRepository.findAllByOrderByCreatedAtDesc(pageable);
    }

    public Page<AuditLog> getLogsForFlag(String flagKey, Pageable pageable) {
        return auditLogRepository.findByFlagKeyOrderByCreatedAtDesc(flagKey, pageable);
    }
}
