package com.yanxi.ingest.internal.service;

import java.util.List;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import com.yanxi.ingest.internal.entity.AdminAuditLog;
import com.yanxi.ingest.internal.mapper.AdminAuditLogMapper;

import lombok.RequiredArgsConstructor;

/** 审计写入与查询（16.3：谁/何时/改了什么/为什么）。 */
@Service
@RequiredArgsConstructor
public class AuditService {

    private final AdminAuditLogMapper auditMapper;

    @Transactional
    public void record(
            Long operatorId,
            String action,
            String entityType,
            Long entityId,
            String before,
            String after,
            String reason) {
        AdminAuditLog log = new AdminAuditLog();
        log.setOperatorId(operatorId);
        log.setAction(action);
        log.setEntityType(entityType);
        log.setEntityId(entityId);
        log.setBeforeData(before);
        log.setAfterData(after);
        log.setReason(reason);
        auditMapper.insert(log);
    }

    public List<AdminAuditLog> query(String entityType, Long entityId, long limit) {
        return auditMapper.selectList(Wrappers.<AdminAuditLog>lambdaQuery()
                .eq(entityType != null, AdminAuditLog::getEntityType, entityType)
                .eq(entityId != null, AdminAuditLog::getEntityId, entityId)
                .orderByDesc(AdminAuditLog::getId)
                .last("LIMIT " + Math.min(Math.max(limit, 1), 200)));
    }
}
