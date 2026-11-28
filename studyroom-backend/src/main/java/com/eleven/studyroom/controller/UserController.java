package com.eleven.studyroom.controller;

import com.eleven.studyroom.common.Result;
import com.eleven.studyroom.dto.ChangePasswordDTO;
import com.eleven.studyroom.dto.LoginRequest;
import com.eleven.studyroom.dto.RefreshTokenRequest;
import com.eleven.studyroom.dto.RegisterRequest;
import com.eleven.studyroom.dto.UpdateProfileDTO;
import com.eleven.studyroom.security.UserContext;
import com.eleven.studyroom.service.UserService;
import com.eleven.studyroom.vo.LoginVO;
import com.eleven.studyroom.vo.RegisterVO;
import com.eleven.studyroom.vo.TokenPairVO;
import com.eleven.studyroom.vo.UserVO;
import jakarta.validation.Valid;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * C 端账户接口（契约 C01 / C02 / C03 / C04 / C05 / C06 / C07）。
 *
 * <p>Controller 只做「收参 → 取身份 → 调 Service → 包 Result」，不含业务逻辑；
 * 异常一律由 Service 抛出、{@code GlobalExceptionHandler} 统一映射。</p>
 *
 * <p><b>身份来源：</b>所有「当前用户」都由 {@link UserContext} 提供（源自 JWT 的 uid），
 * <b>不接收也不信任</b>请求参数里的 userId（契约 2.5）。</p>
 */
@RestController
@RequestMapping("/api/users")
public class UserController {

    @Autowired
    private UserService userService;

    /**
     * POST /api/users/register —— 用户注册（公开）。
     *
     * <p>成功：200 + code=1 + {id, username, name}；用户名冲突：200 + code=1001；
     * 参数不合法：400 + code=0。</p>
     */
    @PostMapping("/register")
    public Result<RegisterVO> register(@Valid @RequestBody RegisterRequest request) {
        return Result.success(userService.register(request));
    }

    /**
     * POST /api/users/login —— 用户登录，返回双 token（公开）。
     *
     * <p>成功：200 + code=1 + {id, username, name, accessToken, refreshToken}；
     * 密码错：200 + code=1002；封禁：200 + code=1003（不签发 token）。</p>
     */
    @PostMapping("/login")
    public Result<LoginVO> login(@Valid @RequestBody LoginRequest request) {
        return Result.success(userService.login(request));
    }

    /**
     * POST /api/users/refresh —— 令牌续期（公开，凭 refreshToken，不携带 accessToken）。
     *
     * <p>成功：新的双 token（载荷版本 N+1），此前所有令牌立即失效；
     * 失败一律 401（无效/过期/版本不符/重用/并发刷新）。</p>
     */
    @PostMapping("/refresh")
    public Result<TokenPairVO> refresh(@Valid @RequestBody RefreshTokenRequest request) {
        return Result.success(userService.refresh(request.getRefreshToken()));
    }

    /**
     * POST /api/users/logout —— 退出登录（需登录）。
     *
     * <p>递增 tokenVersion，全端下线；即使当前 token 仍在校验通过前有效，
     * 本次调用成功后它也会立刻失效。</p>
     */
    @PostMapping("/logout")
    public Result<Void> logout() {
        userService.logout(UserContext.getUserId());
        return Result.success();
    }

    /**
     * GET /api/users/profile —— 查看个人信息（需登录）。
     *
     * <p>用户 id 取自 JWT 的 uid（{@link UserContext}），忽略任何请求参数传入的 id。</p>
     */
    @GetMapping("/profile")
    public Result<UserVO> profile() {
        return Result.success(userService.getProfile(UserContext.getUserId()));
    }

    /**
     * PUT /api/users/profile —— 修改个人信息（需登录）。
     *
     * <p>name / avatar / phone 均选填（传了才改，传空串表示清空）；
     * 身份取 {@link UserContext} 的 uid，请求体里的 username 会被忽略。</p>
     */
    @PutMapping("/profile")
    public Result<UserVO> updateProfile(@Valid @RequestBody UpdateProfileDTO request) {
        return Result.success(userService.updateProfile(UserContext.getUserId(), request));
    }

    /**
     * POST /api/users/change-password —— 修改密码（需登录）。
     *
     * <p>成功：200 + code=1 + data=null，同时 tokenVersion 自增（全端下线）；
     * 旧密码错误：200 + code=1004；新密码长度不合法：400 + code=0。</p>
     */
    @PostMapping("/change-password")
    public Result<Void> changePassword(@Valid @RequestBody ChangePasswordDTO request) {
        userService.changePassword(UserContext.getUserId(), request);
        return Result.success();
    }
}
