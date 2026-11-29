package com.busbuddy.service;

import com.busbuddy.entity.AuditLog;
import com.busbuddy.repository.AuditLogRepository;
import com.busbuddy.security.CustomUserDetails;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Service;

@Service
public class AuditLogService {

    private final AuditLogRepository auditLogRepository;

    public AuditLogService(AuditLogRepository auditLogRepository) {
        this.auditLogRepository = auditLogRepository;
    }

    public void log(String action, String entityType, String entityId, String details) {
        AuditLog entry = new AuditLog();
        Authentication auth = SecurityContextHolder.getContext().getAuthentication();
        if (auth != null && auth.getPrincipal() instanceof CustomUserDetails user) {
            entry.setActorUserId(user.getId());
            entry.setActorEmail(user.getUsername());
            entry.setActorRole(user.getRole());
        } else {
            entry.setActorEmail("system");
            entry.setActorRole("SYSTEM");
        }
        entry.setAction(action);
        entry.setEntityType(entityType);
        entry.setEntityId(entityId);
        entry.setDetails(details);
        auditLogRepository.save(entry);
    }
}
