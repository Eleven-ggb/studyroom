package com.eleven.studyroom.service;

import com.eleven.studyroom.dto.ChangePasswordDTO;
import com.eleven.studyroom.dto.LoginRequest;
import com.eleven.studyroom.dto.RegisterRequest;
import com.eleven.studyroom.dto.UpdateProfileDTO;
import com.eleven.studyroom.vo.LoginVO;
import com.eleven.studyroom.vo.RegisterVO;
import com.eleven.studyroom.vo.TokenPairVO;
import com.eleven.studyroom.vo.UserVO;

/**
 * C 端账户服务（注册 / 登录 / 续期 / 登出 / 个人信息）。
 *
 * <p>身份一律由调用方从 {@code UserContext} 取出后传入，Service 内部不读 ThreadLocal，
 * 便于单测直接调用。</p>
 */
public interface UserService {

    /**
     * 注册。
     *
     * @throws com.eleven.studyroom.exception.BusinessException code=1001 用户名已存在（HTTP 200）
     */
    RegisterVO register(RegisterRequest request);

    /**
     * 登录，签发双 token。
     *
     * @throws com.eleven.studyroom.exception.BusinessException 1002 用户名或密码错误、1003 账号已被封禁
     *         （两者 HTTP 均为 200，不签发 token）
     */
    LoginVO login(LoginRequest request);

    /**
     * 令牌续期（契约 C03）：校验 refreshToken → 校验版本一致 → 版本 +1 → 签发新双 token。
     *
     * <p>成功后此前所有令牌（含未过期的 accessToken）立即失效，客户端必须原子替换。
     * 并发刷新靠 CAS（WHERE token_version = 旧值）保证只有一个成功，其余一律 401。</p>
     *
     * @throws com.eleven.studyroom.exception.BusinessException 401 refreshToken 无效/过期/版本不符/重用
     */
    TokenPairVO refresh(String refreshToken);

    /**
     * 登出（契约 C04）：递增 tokenVersion，全端下线。
     *
     * @param userId 当前登录用户 id（取自 token）
     */
    void logout(Long userId);

    /**
     * 查看个人信息（契约 C06）。
     *
     * @param userId 当前登录用户 id（取自 token，忽略请求参数）
     */
    UserVO getProfile(Long userId);

    /**
     * 修改个人信息（契约 C07）。
     *
     * <p>name / avatar / phone 均为选填，语义是「传了才改」：</p>
     * <ul>
     *   <li>字段缺省（null）→ 保持原值；</li>
     *   <li>字段传空串 → 清空（phone/avatar 落库 NULL，name 落库空串）；</li>
     *   <li>username 不可改，DTO 里没有该字段，前端多传会被忽略。</li>
     * </ul>
     *
     * @param userId 当前登录用户 id（取自 token，绝不从请求体取）
     * @return 更新后的用户信息
     * @throws com.eleven.studyroom.exception.BusinessException 401 用户不存在 / 登录态失效
     */
    UserVO updateProfile(Long userId, UpdateProfileDTO request);

    /**
     * 修改密码（契约 C05）。
     *
     * <p><b>成功后必须递增 tokenVersion</b>：其他设备上的旧 token 在下次请求时因版本不符被 401，
     * 即「改密即全端下线，需重新登录」。本次响应仍是 200 + data=null，
     * 客户端应在收到成功后主动清本地 token 并跳登录页（否则下一次请求才会 401）。</p>
     *
     * @param userId 当前登录用户 id（取自 token）
     * @throws com.eleven.studyroom.exception.BusinessException 1004 旧密码错误（HTTP 200）、401 登录态失效
     */
    void changePassword(Long userId, ChangePasswordDTO request);
}
