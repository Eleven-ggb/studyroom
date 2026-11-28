package com.eleven.studyroom.security;

import com.eleven.studyroom.common.BizCode;
import com.eleven.studyroom.entity.Admin;
import com.eleven.studyroom.entity.User;
import com.eleven.studyroom.exception.BusinessException;
import com.eleven.studyroom.mapper.AdminMapper;
import com.eleven.studyroom.mapper.UserMapper;
import com.eleven.studyroom.util.JwtUtil;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.userdetails.UserDetails;
import org.springframework.security.core.userdetails.UserDetailsService;
import org.springframework.security.core.userdetails.UsernameNotFoundException;
import org.springframework.stereotype.Service;

/**
 * 自定义用户加载器 —— JWT 鉴权的「实时权威数据源」。
 *
 * <p><b>为什么必须实时查库：</b>JWT 是无状态的，签发后无法撤回。
 * 若不查库，封禁/停用/改密后旧 token 仍然有效，这是权限事故。
 * 因此每次请求都按 token 里的 uid/aid 回表，取 {@code tokenVersion} 与状态字段。</p>
 *
 * <p><b>校验优先级（契约 2.5，必须严格遵守）：</b></p>
 * <ol>
 *   <li>账号状态：用户 {@code account_status=0} → 403+1003；
 *       管理员 {@code admin_status=0} → 403+1005；</li>
 *   <li>管理员 {@code pwd_change_required=1} 且访问非改密接口 → 403+1006；</li>
 *   <li>最后才比对 tokenVersion（由调用方 {@code JwtAuthenticationFilter} 执行）。</li>
 * </ol>
 * <p>顺序不能反：先比版本会让「已被封禁但版本恰好也变了」的请求返回 401，
 * 前端只会当作登录过期，用户永远看不到「账号已被封禁」的提示。</p>
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class CustomUserDetailsService implements UserDetailsService {

    /** 账号正常 */
    private static final int STATUS_NORMAL = 1;
    /** 需要强制改密 */
    private static final int PWD_CHANGE_REQUIRED = 1;

    /** C 端 principal 前缀 */
    public static final String USER_PREFIX = JwtUtil.AUD_USER + ":";
    /** B 端 principal 前缀 */
    public static final String ADMIN_PREFIX = JwtUtil.AUD_ADMIN + ":";

    private final UserMapper userMapper;
    private final AdminMapper adminMapper;

    /**
     * 按 principal 加载（格式 {@code c:1} / {@code b:1}）。
     *
     * <p>保留该接口实现的意义：它让本类可被任何标准 Spring Security 组件复用
     * （如后续接入 {@code DaoAuthenticationProvider} 做密码登录），
     * 同时强制所有身份加载都走同一处状态校验逻辑。</p>
     */
    @Override
    public UserDetails loadUserByUsername(String principal) throws UsernameNotFoundException {
        if (principal == null) {
            throw new UsernameNotFoundException("principal 不能为空");
        }
        try {
            if (principal.startsWith(ADMIN_PREFIX)) {
                // 走该入口视为非改密接口，从严处理
                return loadAdmin(Long.valueOf(principal.substring(ADMIN_PREFIX.length())), false);
            }
            if (principal.startsWith(USER_PREFIX)) {
                return loadUser(Long.valueOf(principal.substring(USER_PREFIX.length())));
            }
        } catch (NumberFormatException e) {
            throw new UsernameNotFoundException("principal 格式非法：" + principal, e);
        }
        throw new UsernameNotFoundException("principal 前缀非法：" + principal);
    }

    /**
     * 加载 C 端用户并校验状态。
     *
     * @param uid JWT 中的 uid
     * @return 登录主体
     * @throws BusinessException 账号不存在 → 401；已封禁 → 403 + 1003
     */
    public LoginUser loadUser(Long uid) {
        User user = userMapper.selectById(uid);
        if (user == null) {
            // 用户不做物理删除，查不到说明 token 指向了不存在的账号（脏 token / 库被清）
            log.warn("[鉴权] uid={} 对应用户不存在", uid);
            throw BusinessException.unauthorized("登录状态已失效，请重新登录");
        }
        if (user.getAccountStatus() == null || user.getAccountStatus() != STATUS_NORMAL) {
            // 状态优先于版本校验：必须先返回 1003，前端才知道要提示「账号已被封禁」
            log.info("[鉴权] 拒绝：用户已封禁 uid={}", uid);
            throw BusinessException.of(BizCode.ACCOUNT_BANNED, HttpStatus.FORBIDDEN);
        }
        int tokenVersion = user.getTokenVersion() == null ? 0 : user.getTokenVersion();
        return new LoginUser(user.getId(), JwtUtil.AUD_USER, tokenVersion, user.getName());
    }

    /**
     * 加载 B 端管理员并校验状态。
     *
     * @param aid             JWT 中的 aid
     * @param pwdChangeAllowed 当前请求是否为首登强制改密的放行接口（B02）
     * @throws BusinessException 不存在 → 401；已停用 → 403 + 1005；需强改密 → 403 + 1006
     */
    public LoginUser loadAdmin(Long aid, boolean pwdChangeAllowed) {
        Admin admin = adminMapper.selectById(aid);
        if (admin == null) {
            log.warn("[鉴权] aid={} 对应管理员不存在", aid);
            throw BusinessException.unauthorized("登录状态已失效，请重新登录");
        }
        if (admin.getAdminStatus() == null || admin.getAdminStatus() != STATUS_NORMAL) {
            log.info("[鉴权] 拒绝：管理员已停用 aid={}", aid);
            throw BusinessException.of(BizCode.ADMIN_DISABLED, HttpStatus.FORBIDDEN);
        }
        if (admin.getPwdChangeRequired() != null
                && admin.getPwdChangeRequired() == PWD_CHANGE_REQUIRED
                && !pwdChangeAllowed) {
            // 停用校验优先于强改密校验，避免停用账号还能通过改密「自救」
            log.info("[鉴权] 拒绝：管理员需强制改密 aid={}", aid);
            throw BusinessException.of(BizCode.PASSWORD_CHANGE_REQUIRED, HttpStatus.FORBIDDEN);
        }
        int tokenVersion = admin.getTokenVersion() == null ? 0 : admin.getTokenVersion();
        return new LoginUser(admin.getId(), JwtUtil.AUD_ADMIN, tokenVersion, admin.getName());
    }
}
