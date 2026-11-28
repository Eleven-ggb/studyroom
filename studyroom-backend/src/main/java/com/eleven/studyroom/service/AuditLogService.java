package com.eleven.studyroom.service;

import com.eleven.studyroom.security.LoginUser;

/**
 * 审计日志服务 —— B 端所有「增删改」动作的统一落库入口。
 *
 * <p><b>为什么要单独抽一个 Service：</b>审计是横切关注点，如果每个业务类各自
 * {@code new AuditLog()} 再拼 JSON，会出现三种不一致：target 的 JSON 结构不同、
 * 有的忘记记 IP、序列化失败时有的抛异常有的吞掉。集中到一处后，
 * 「审计长什么样」只有一个答案，后续接 B08 审计日志查询也能保证数据可用。</p>
 *
 * <p><b>失败策略：只记日志、不抛异常。</b>审计写入失败不该让用户的删除操作回滚 ——
 * 业务已经成功了，这时候报错反而会造成「页面提示失败但其实删掉了」。
 * 代价是极端情况下会丢一条审计，用 error 日志兜底人工排查。</p>
 */
public interface AuditLogService {

    /**
     * 记录一条审计日志。
     *
     * @param operator   操作人（取自 JWT 的 LoginUser，含 id 与姓名快照）
     * @param action     动作名，取值见接口文档附录 C（createRoom / updateSeat / …）
     * @param targetType 目标类型，如 room / seat / user
     * @param targetId   目标 id
     * @param targetName 目标名称快照（自习室名、座位编号、用户名）
     * @param ip         操作 IP
     */
    void record(LoginUser operator, String action, String targetType,
                Long targetId, String targetName, String ip);
}
