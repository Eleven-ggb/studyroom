package com.eleven.studyroom.service.impl;

import com.eleven.studyroom.entity.AuditLog;
import com.eleven.studyroom.mapper.AuditLogMapper;
import com.eleven.studyroom.security.LoginUser;
import com.eleven.studyroom.service.AuditLogService;
import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;

import java.time.LocalDateTime;
import java.util.LinkedHashMap;
import java.util.Map;

/**
 * 审计日志实现。
 *
 * <p><b>同步写还是异步写：</b>这里选同步。审计和业务在同一个事务里（调用方都是
 * {@code @Transactional}），业务回滚时审计也一起回滚 —— 这恰恰是对的：删除失败
 * 却留下一条「已删除」的审计，比没有审计更糟。异步（{@code @Async}）会脱离事务，
 * 反而制造这种幽灵记录。</p>
 *
 * <p>代价是每次写操作多一条 INSERT、多几毫秒。B 端管理后台的写频率（每天几十次）
 * 完全不需要为这点开销引入消息队列或线程池。</p>
 */
@Slf4j
@Service
public class AuditLogServiceImpl implements AuditLogService {

    @Autowired
    private AuditLogMapper auditLogMapper;
    @Autowired
    private ObjectMapper objectMapper;

    @Override
    public void record(LoginUser operator, String action, String targetType,
                       Long targetId, String targetName, String ip) {
        try {
            AuditLog auditLog = new AuditLog();
            auditLog.setAdminId(operator == null ? null : operator.getId());
            // 冗余姓名快照：管理员改名或停用后，历史审计仍能显示当时的操作人
            auditLog.setAdminName(operator == null ? null : operator.getName());
            auditLog.setAction(action);
            auditLog.setTarget(buildTargetJson(targetType, targetId, targetName));
            auditLog.setIp(ip);
            // 显式给时间：DB 默认值也能填，但显式赋值后同一方法内即可用于日志输出
            auditLog.setCreateTime(LocalDateTime.now());
            auditLogMapper.insert(auditLog);
            log.info("[审计] adminId={} action={} target={}:{} ip={}",
                    auditLog.getAdminId(), action, targetType, targetId, ip);
        } catch (Exception ex) {
            // 审计失败不阻断业务（见接口注释），但要留下足够线索供人工补录
            log.error("[审计] 写入失败 action={} target={}:{} operator={}",
                    action, targetType, targetId,
                    operator == null ? null : operator.getId(), ex);
        }
    }

    /**
     * 拼 {@code {"type":"room","id":1,"name":"静音自习室 A"}}。
     *
     * <p><b>关于字段顺序：</b>{@code audit_log.target} 是 MySQL 的 JSON 列，写入时数据库会把
     * 对象键规范化成字母序（读出来是 {@code {"id":..,"name":..,"type":..}}），
     * 所以 Java 侧无论用 Map、record 还是手拼都改变不了存储后的顺序 —— 前端按下标取字段
     * 才会踩坑，按 key 取则完全无影响。这里用 {@link LinkedHashMap} 保持源码可读性即可。</p>
     *
     * <p>序列化失败时降级成手拼的最简 JSON，至少保住 type 和 id —— 审计缺字段好过整条丢失。</p>
     */
    private String buildTargetJson(String targetType, Long targetId, String targetName) {
        Map<String, Object> payload = new LinkedHashMap<>();
        payload.put("type", targetType);
        payload.put("id", targetId);
        payload.put("name", targetName);
        try {
            return objectMapper.writeValueAsString(payload);
        } catch (JsonProcessingException e) {
            log.warn("[审计] target 序列化失败，降级存储 type={} id={}", targetType, targetId);
            return "{\"type\":\"" + targetType + "\",\"id\":" + targetId + "}";
        }
    }
}
