package com.eleven.studyroom.controller;

import com.eleven.studyroom.common.PageResult;
import com.eleven.studyroom.common.Result;
import com.eleven.studyroom.dto.AdminUserQuery;
import com.eleven.studyroom.dto.UpdateUserStatusRequest;
import com.eleven.studyroom.security.UserContext;
import com.eleven.studyroom.service.AdminUserService;
import com.eleven.studyroom.util.WebUtils;
import com.eleven.studyroom.vo.UserVO;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/**
 * B 端用户管理接口（契约 B03 列表 / B04 封禁解封）。
 *
 * <p><b>权限：</b>仅 {@code aud=b} 的管理员可调用。普通用户（aud=c）调用会被
 * {@code JwtAuthenticationFilter} 的端隔离拦成 403 + code=0，
 * 不会进入本 Controller。</p>
 */
@RestController
@RequestMapping("/api/admin/users")
public class AdminUserController {

    @Autowired
    private AdminUserService adminUserService;

    /**
     * GET /api/admin/users —— 用户分页列表（B03）。
     *
     * @param name          昵称模糊，可空
     * @param accountStatus 1 正常 / 0 封禁，可空表示不限
     * @param page          页码，非整数/越界静默归一化
     * @param pageSize      每页条数，默认 10、最大 100
     * @param sort          仅支持 createTime
     * @param order         asc / desc，默认 desc
     */
    @GetMapping
    public Result<PageResult<UserVO>> page(
            @RequestParam(required = false) String name,
            @RequestParam(required = false) Integer accountStatus,
            @RequestParam(required = false) String page,
            @RequestParam(required = false) String pageSize,
            @RequestParam(required = false) String sort,
            @RequestParam(required = false) String order) {

        return Result.success(adminUserService.page(
                AdminUserQuery.from(name, accountStatus, page, pageSize, sort, order)));
    }

    /**
     * PUT /api/admin/users/{id}/status —— 封禁 / 解封用户（B04）。
     *
     * <p>操作人 id 取自 JWT（{@link UserContext#getAdminId()}），不从请求参数取；
     * 封禁时同事务取消该用户全部待使用预约，结果写审计 {@code banUser/unbanUser}。</p>
     */
    @PutMapping("/{id}/status")
    public Result<Void> updateStatus(@PathVariable("id") Long id,
                                     @Valid @RequestBody UpdateUserStatusRequest request,
                                     HttpServletRequest httpRequest) {
        adminUserService.updateStatus(UserContext.require(), id, request.getAccountStatus(),
                WebUtils.getClientIp(httpRequest));
        return Result.success();
    }
}
