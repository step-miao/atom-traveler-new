package com.atomtraveler.account;

import com.atomtraveler.domain.AdminAuditLog;
import com.atomtraveler.logging.RequestIdFilter;
import com.atomtraveler.mapper.AdminAuditLogMapper;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

import static net.logstash.logback.argument.StructuredArguments.kv;

/**
 * 失败的管理员操作在独立事务中写入审计，避免业务事务回滚时丢失失败记录。
 */
@Service
public class AdminAuditFailureRecorder {

    private static final Logger log = LoggerFactory.getLogger(AdminAuditFailureRecorder.class);

    private final AdminAuditLogMapper auditLogMapper;

    public AdminAuditFailureRecorder(AdminAuditLogMapper auditLogMapper) {
        this.auditLogMapper = auditLogMapper;
    }

    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public void recordFailure(Long operatorId, Long targetId, String action, String errorCode) {
        if (operatorId == null || action == null) {
            return;
        }
        try {
            AdminAuditLog auditLog = new AdminAuditLog();
            auditLog.setOperatorUserId(operatorId);
            auditLog.setTargetUserId(targetId);
            auditLog.setAction(action);
            auditLog.setResult("FAILURE");
            auditLog.setErrorCode(truncate(errorCode == null ? "unknown" : errorCode, 64));
            auditLog.setRequestId(RequestIdFilter.currentRequestId());
            auditLog.setBeforeValue(null);
            auditLog.setAfterValue(null);
            auditLogMapper.insert(auditLog);
        } catch (Exception ex) {
            // 失败操作审计写入失败不应掩盖原始错误，但必须留下错误日志
            log.error("audit write failed",
                    kv("module", "admin"),
                    kv("event", "admin.audit_write_failed"),
                    kv("result", "failure"),
                    kv("error_code", ex.getClass().getSimpleName()),
                    kv("target_user_id", targetId),
                    ex);
        }
    }

    private String truncate(String value, int maxLength) {
        return value.length() <= maxLength ? value : value.substring(0, maxLength);
    }
}
