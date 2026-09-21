package com.yanxi.ingest.internal.mapper;

import org.apache.ibatis.annotations.Mapper;
import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.yanxi.ingest.internal.entity.AdminAuditLog;

/** op_admin_audit_log Mapper。 */
@Mapper
public interface AdminAuditLogMapper extends BaseMapper<AdminAuditLog> {}
