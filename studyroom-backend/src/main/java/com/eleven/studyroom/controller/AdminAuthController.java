package com.eleven.studyroom.controller;

import com.eleven.studyroom.common.Result;
import com.eleven.studyroom.dto.AdminLoginRequest;
import com.eleven.studyroom.dto.ChangePasswordDTO;
import com.eleven.studyroom.security.UserContext;
import com.eleven.studyroom.service.AdminService;
import com.eleven.studyroom.util.WebUtils;
import com.eleven.studyroom.vo.AdminLoginVO;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * B 端账户接口（契约 B01 登录 / B02 改密）。
 *
 * <p>{@code /api/admin/login} 在 {@code SecurityPaths} 中公开；改密接口需 token，
 * 但它是<b>首登强制改密时唯一放行的接口</b>（否则改密流程死锁：不能改密 → 不能访问 →
 * 永远改不了密）。B 端只签发 accessToken，无 refreshToken。</p>
 */
@RestController
@RequestMapping("/api/admin")
public class AdminAuthController {

    @Autowired
    private AdminService adminService;

    /**
     * POST /api/admin/login —— 管理员登录。
     *
     * <p>成功：200 + code=1 + 管理员信息与 accessToken（载荷 aud=b / aid / tokenVersion）；
     * 密码错：200 + code=1002；已停用：403 + code=1005；
     * 需强制改密：登录放行，返回 pwdChangeRequired=1，访问其他接口时才 403+1006。</p>
     */
    @PostMapping("/login")
    public Result<AdminLoginVO> login(@Valid @RequestBody AdminLoginRequest request) {
        return Result.success(adminService.login(request));
    }

    /**
     * POST /api/admin/change-password —— 管理员改密（B02）。
     *
     * <p>成功后 {@code pwdChangeRequired=0} 且 {@code tokenVersion+1}，
     * 当前 token 立即失效，前端应跳回登录页用新密码重新登录。</p>
     */
    @PostMapping("/change-password")
    public Result<Void> changePassword(@Valid @RequestBody ChangePasswordDTO request,
                                       HttpServletRequest httpRequest) {
        adminService.changePassword(UserContext.require(), request,
                WebUtils.getClientIp(httpRequest));
        return Result.success();
    }
}
