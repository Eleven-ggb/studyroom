package com.eleven.studyroom.service.impl;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.conditions.update.LambdaUpdateWrapper;
import com.eleven.studyroom.common.BizCode;
import com.eleven.studyroom.common.enums.AuditAction;
import com.eleven.studyroom.dto.AdminLoginRequest;
import com.eleven.studyroom.dto.ChangePasswordDTO;
import com.eleven.studyroom.entity.Admin;
import com.eleven.studyroom.exception.BusinessException;
import com.eleven.studyroom.mapper.AdminMapper;
import com.eleven.studyroom.security.LoginUser;
import com.eleven.studyroom.service.AdminService;
import com.eleven.studyroom.service.AuditLogService;
import com.eleven.studyroom.util.JwtUtil;
import com.eleven.studyroom.vo.AdminLoginVO;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpStatus;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;

/**
 * B 端管理员账户服务实现（B01 登录 / B02 改密）。
 */
@Slf4j
@Service
public class AdminServiceImpl implements AdminService {

    /** 启用 */
    private static final int STATUS_ENABLED = 1;
    /** 不需要强制改密 */
    private static final int PWD_CHANGE_NOT_REQUIRED = 0;

    @Autowired
    private AdminMapper adminMapper;
    @Autowired
    private AuditLogService auditLogService;
    @Autowired
    private PasswordEncoder passwordEncoder;
    @Autowired
    private JwtUtil jwtUtil;

    @Override
    public AdminLoginVO login(AdminLoginRequest request) {
        String username = request.getUsername() == null ? "" : request.getUsername().trim();

        Admin admin = adminMapper.selectOne(new LambdaQueryWrapper<Admin>()
                .eq(Admin::getUsername, username));

        // 用户名不存在与密码错误同码，避免枚举管理员账号
        if (admin == null || !passwordEncoder.matches(request.getPassword(), admin.getPassword())) {
            log.info("[管理员登录] 失败（账号或密码不匹配） username={}", username);
            throw BusinessException.of(BizCode.LOGIN_FAILED);
        }

        // 契约 B01：停用管理员登录 → 403 + 1005
        if (admin.getAdminStatus() == null || admin.getAdminStatus() != STATUS_ENABLED) {
            log.info("[管理员登录] 拒绝（管理员已停用） id={}", admin.getId());
            throw BusinessException.of(BizCode.ADMIN_DISABLED, HttpStatus.FORBIDDEN);
        }

        int tokenVersion = admin.getTokenVersion() == null ? 0 : admin.getTokenVersion();
        // B 端不签发 refreshToken（契约 B01），过期只能重新登录
        String accessToken = jwtUtil.createAdminAccessToken(admin.getId(), tokenVersion);

        log.info("[管理员登录] 成功 id={} username={} pwdChangeRequired={}",
                admin.getId(), username, admin.getPwdChangeRequired());
        // pwdChangeRequired=1 时登录本身放行，但访问其他接口会被过滤器拦成 403+1006
        return new AdminLoginVO(admin.getId(), admin.getUsername(), admin.getName(),
                admin.getAdminStatus(), admin.getPwdChangeRequired(), accessToken);
    }

    @Override
    public void changePassword(LoginUser operator, ChangePasswordDTO request, String ip) {
        Admin admin = adminMapper.selectById(operator.getId());
        if (admin == null) {
            // token 指向已不存在的管理员（脏 token / 库被清），只能要求重新登录
            throw BusinessException.unauthorized("登录状态已失效，请重新登录");
        }

        // 旧密码错误 → 200 + 1004（契约 B02），不是 400 也不是 401：
        // 401 会被前端当成「登录过期」直接踢走，这里应当留在改密页提示「旧密码错误」
        if (!passwordEncoder.matches(request.getOldPassword(), admin.getPassword())) {
            log.info("[管理员改密] 旧密码不匹配 aid={}", admin.getId());
            throw BusinessException.of(BizCode.OLD_PASSWORD_ERROR);
        }

        String encoded = passwordEncoder.encode(request.getNewPassword());
        // 一条 UPDATE 同时完成三件事：换哈希、清强制改密标记、令牌版本自增。
        // CAS 条件 WHERE password = 旧哈希 防并发互相覆盖（两个标签页同时改密时，
        // 后者会因旧哈希已变而 0 行 → 1004，而不是把前者的新密码悄悄覆盖掉）。
        int rows = adminMapper.update(null, new LambdaUpdateWrapper<Admin>()
                .set(Admin::getPassword, encoded)
                .set(Admin::getPwdChangeRequired, PWD_CHANGE_NOT_REQUIRED)
                .setSql("token_version = token_version + 1")
                .eq(Admin::getId, admin.getId())
                .eq(Admin::getPassword, admin.getPassword()));
        if (rows == 0) {
            log.info("[管理员改密] 并发冲突，旧密码已失效 aid={}", admin.getId());
            throw BusinessException.of(BizCode.OLD_PASSWORD_ERROR);
        }

        // 审计与业务不一定同事务（本方法没有 @Transactional，单条 UPDATE 本身就是原子的），
        // 这里仍按「业务成功后才写」的顺序，避免出现「改密失败却留了审计」
        auditLogService.record(operator, AuditAction.CHANGE_PASSWORD.getCode(),
                "admin", admin.getId(), admin.getUsername(), ip);
        log.info("[管理员改密] 成功，pwdChangeRequired 已清零且 token 全部失效 aid={}", admin.getId());
    }
}
