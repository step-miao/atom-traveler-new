package com.atomtraveler.mapper;

import com.atomtraveler.domain.AdminAuditLog;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;

import java.util.List;
import java.util.Map;

@Mapper
public interface AdminAuditLogMapper {

    int insert(AdminAuditLog log);

    List<AdminAuditLog> findPage(Map<String, Object> params);

    long count(Map<String, Object> params);
}
