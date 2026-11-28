package com.eleven.studyroom.service;

import com.eleven.studyroom.dto.AdminLoginRequest;
import com.eleven.studyroom.dto.ChangePasswordDTO;
import com.eleven.studyroom.security.LoginUser;
import com.eleven.studyroom.vo.AdminLoginVO;

/**
 * B 端管理员账户服务（契约 B01 登录 / B02 改密）。
 *
 * <p>用户管理（B03/B04）、管理员管理（B05~B07）、审计日志（B08）分别由
 * {@link AdminUserService} / {@link AdminAccountService} / {@link AdminAuditService} 承担 ——
 * 一个类塞几十个接口的「上帝服务」既难读也难测。</p>
 */
public interface AdminService {

    /**
     * 管理员登录（契约 B01）。
     *
     * @throws com.eleven.studyroom.exception.BusinessException 1002 用户名或密码错误（200）、
     *         1005 管理员已停用（403）
     */
    AdminLoginVO login(AdminLoginRequest request);

    /**
     * 管理员修改密码（契约 B02）。
     *
     * <p><b>行为要点：</b>成功后 {@code pwdChangeRequired=0} 且 {@code tokenVersion+1}，
     * 当前 token 立即失效，必须重新登录 —— 这是「改密即全端下线」的实现方式，
     * 也是首登强制改密流程能闭环的关键：改完必须用新密码重新登录，
     * 才能拿到 {@code pwdChangeRequired=0} 的新 token。</p>
     *
     * <p>首登强改密的管理员<b>只能</b>调本接口（其余接口被拦成 403+1006），
     * 该例外由 {@code SecurityPaths.isAdminPasswordChangeApi} 放行。</p>
     *
     * @param operator 当前管理员（取自 JWT）
     * @param ip       操作 IP
     * @throws com.eleven.studyroom.exception.BusinessException 1004 旧密码错误
     */
    void changePassword(LoginUser operator, ChangePasswordDTO request, String ip);
}
