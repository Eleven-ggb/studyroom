package com.eleven.studyroom.service.impl;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.conditions.update.LambdaUpdateWrapper;
import com.eleven.studyroom.common.BizCode;
import com.eleven.studyroom.dto.ChangePasswordDTO;
import com.eleven.studyroom.dto.LoginRequest;
import com.eleven.studyroom.dto.RegisterRequest;
import com.eleven.studyroom.dto.UpdateProfileDTO;
import com.eleven.studyroom.entity.User;
import com.eleven.studyroom.exception.BusinessException;
import com.eleven.studyroom.mapper.UserMapper;
import com.eleven.studyroom.service.UserService;
import com.eleven.studyroom.util.JwtUtil;
import com.eleven.studyroom.vo.LoginVO;
import com.eleven.studyroom.vo.RegisterVO;
import com.eleven.studyroom.vo.TokenPairVO;
import com.eleven.studyroom.vo.UserVO;
import io.jsonwebtoken.Claims;
import io.jsonwebtoken.JwtException;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.http.HttpStatus;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * C 端账户服务实现。
 *
 * <p><b>几处刻意为之的设计：</b></p>
 * <ol>
 *   <li><b>注册不做「先查后写」</b>：并发下双写只有一个能过，真正兜底的是唯一键 uk_username，
 *       捕获 1062 转 1001（契约 2.8 禁止竞态检查）。</li>
 *   <li><b>登录先验口令再查状态</b>：否则用任意密码就能探出「该账号存在且被封禁」。</li>
 *   <li><b>续期用 CAS 递增版本</b>：{@code UPDATE ... SET token_version=? WHERE id=? AND token_version=?}，
 *       影响行数为 0 说明已被别人刷新过 → 401，天然挡住并发刷新与旧 refreshToken 重用。</li>
 * </ol>
 */
@Slf4j
@Service
public class UserServiceImpl implements UserService {

    /** 用户名长度下限（契约 C01） */
    private static final int USERNAME_MIN = 3;
    /** 用户名长度上限（契约 C01） */
    private static final int USERNAME_MAX = 20;
    /** 账号正常 */
    private static final int STATUS_NORMAL = 1;

    @Autowired
    private UserMapper userMapper;
    @Autowired
    private PasswordEncoder passwordEncoder;
    @Autowired
    private JwtUtil jwtUtil;

    @Override
    @Transactional(rollbackFor = Exception.class)
    public RegisterVO register(RegisterRequest request) {
        String username = normalizeUsername(request.getUsername());

        User user = new User();
        user.setUsername(username);
        // bcrypt cost=12，绝不明文入库
        user.setPassword(passwordEncoder.encode(request.getPassword()));
        // 注册阶段不采集昵称，DDL 为 NOT NULL DEFAULT ''，显式给空串避免依赖 DB 默认值
        user.setName("");
        user.setPhone(normalizePhone(request.getPhone()));
        user.setAccountStatus(STATUS_NORMAL);
        user.setTokenVersion(0);

        try {
            userMapper.insert(user);
        } catch (DuplicateKeyException e) {
            // uk_username 冲突 → 1001（HTTP 200）
            log.info("[注册] 用户名冲突 username={}", username);
            throw BusinessException.of(BizCode.USERNAME_EXISTS);
        }

        log.info("[注册] 成功 id={} username={}", user.getId(), username);
        return new RegisterVO(user.getId(), user.getUsername(), user.getName());
    }

    @Override
    public LoginVO login(LoginRequest request) {
        String username = normalizeUsername(request.getUsername());

        User user = userMapper.selectOne(new LambdaQueryWrapper<User>()
                .eq(User::getUsername, username));

        // 用户不存在与密码错误返回同一业务码，避免用户名枚举
        if (user == null || !passwordEncoder.matches(request.getPassword(), user.getPassword())) {
            log.info("[登录] 失败（账号或密码不匹配） username={}", username);
            throw BusinessException.of(BizCode.LOGIN_FAILED);
        }

        // 口令正确后才校验状态：封禁返回 200 + 1003，且不签发 token
        if (user.getAccountStatus() == null || user.getAccountStatus() != STATUS_NORMAL) {
            log.info("[登录] 拒绝（账号已封禁） id={} username={}", user.getId(), username);
            throw BusinessException.of(BizCode.ACCOUNT_BANNED);
        }

        int tokenVersion = user.getTokenVersion() == null ? 0 : user.getTokenVersion();
        String accessToken = jwtUtil.createAccessToken(user.getId(), tokenVersion);
        String refreshToken = jwtUtil.createRefreshToken(user.getId(), tokenVersion);

        log.info("[登录] 成功 id={} username={} tokenVersion={}", user.getId(), username, tokenVersion);
        return new LoginVO(user.getId(), user.getUsername(), user.getName(), accessToken, refreshToken);
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public TokenPairVO refresh(String refreshToken) {
        // ---------- 1. 验签 + 有效期 ----------
        Claims claims;
        try {
            claims = jwtUtil.parse(refreshToken);
        } catch (JwtException | IllegalArgumentException e) {
            log.debug("[续期] refreshToken 解析失败: {}", e.getMessage());
            throw BusinessException.unauthorized("刷新令牌无效或已过期，请重新登录");
        }

        // ---------- 2. 必须是 refresh 类型、必须是 C 端 ----------
        if (!JwtUtil.TYPE_REFRESH.equals(JwtUtil.readType(claims))) {
            throw BusinessException.unauthorized("刷新令牌无效，请重新登录");
        }
        if (!JwtUtil.AUD_USER.equals(JwtUtil.readAud(claims))) {
            throw BusinessException.unauthorized("刷新令牌无效，请重新登录");
        }
        Long userId = JwtUtil.readUid(claims);
        Integer claimVersion = JwtUtil.readTokenVersion(claims);
        if (userId == null || claimVersion == null) {
            throw BusinessException.unauthorized("刷新令牌无效，请重新登录");
        }

        // ---------- 3. 实时查账号状态（状态优先于版本） ----------
        User user = userMapper.selectById(userId);
        if (user == null) {
            throw BusinessException.unauthorized("登录状态已失效，请重新登录");
        }
        if (user.getAccountStatus() == null || user.getAccountStatus() != STATUS_NORMAL) {
            log.info("[续期] 拒绝：账号已封禁 id={}", userId);
            throw BusinessException.of(BizCode.ACCOUNT_BANNED, HttpStatus.FORBIDDEN);
        }

        // ---------- 4. 版本一致性 + CAS 递增（N → N+1） ----------
        int currentVersion = user.getTokenVersion() == null ? 0 : user.getTokenVersion();
        if (claimVersion != currentVersion) {
            // 旧 refreshToken 重用 / 已被登出 / 已被其他设备刷新
            log.info("[续期] 版本不符 id={} claim={} db={}", userId, claimVersion, currentVersion);
            throw BusinessException.unauthorized("刷新令牌已失效，请重新登录");
        }
        int nextVersion = currentVersion + 1;
        int rows = userMapper.update(null, new LambdaUpdateWrapper<User>()
                .set(User::getTokenVersion, nextVersion)
                .eq(User::getId, userId)
                .eq(User::getTokenVersion, currentVersion));
        if (rows == 0) {
            // 并发刷新：另一个请求先完成了递增，本次作废（契约：禁止并发刷新）
            log.info("[续期] 并发刷新被拒绝 id={}", userId);
            throw BusinessException.unauthorized("刷新令牌已失效，请重新登录");
        }

        log.info("[续期] 成功 id={} tokenVersion {} -> {}", userId, currentVersion, nextVersion);
        // 载荷版本均为 N+1，此前所有令牌立即失效
        return new TokenPairVO(
                jwtUtil.createAccessToken(userId, nextVersion),
                jwtUtil.createRefreshToken(userId, nextVersion));
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void logout(Long userId) {
        // 全端下线：版本自增，旧 token 在下次请求时因版本不符被 401
        int rows = userMapper.update(null, new LambdaUpdateWrapper<User>()
                .setSql("token_version = token_version + 1")
                .eq(User::getId, userId));
        if (rows == 0) {
            throw BusinessException.unauthorized("登录状态已失效，请重新登录");
        }
        log.info("[登出] 成功 id={}", userId);
    }

    @Override
    public UserVO getProfile(Long userId) {
        User user = userMapper.selectById(userId);
        if (user == null) {
            throw BusinessException.unauthorized("登录状态已失效，请重新登录");
        }
        return new UserVO(user.getId(), user.getUsername(), user.getName(), user.getPhone(),
                user.getAvatar(), user.getAccountStatus(), user.getCreateTime());
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public UserVO updateProfile(Long userId, UpdateProfileDTO request) {
        LambdaUpdateWrapper<User> update = new LambdaUpdateWrapper<User>().eq(User::getId, userId);

        // 只有「字段出现过」才进 SET 子句 —— 这是 PATCH 语义（契约：均为选填）。
        // 若一律 set，未传的字段会被写成 NULL，等于把「没提这个字段」误解成「清空它」。
        boolean changed = false;
        if (request.getName() != null) {
            update.set(User::getName, request.getName().trim());
            changed = true;
        }
        if (request.getAvatar() != null) {
            String avatar = blankToNull(request.getAvatar());
            if (avatar == null) {
                // 显式置 NULL 必须走 setSql：MyBatis-Plus 的 set(column, null)
                // 会生成 <if test="... != null"> 包裹的片段，值恰好为 null 时整段被跳过，
                // 结果「想清空却什么也没改」。setSql 直接拼字面量，行为确定。
                update.setSql("avatar = NULL");
            } else {
                update.set(User::getAvatar, avatar);
            }
            changed = true;
        }
        if (request.getPhone() != null) {
            String phone = blankToNull(request.getPhone());
            if (phone == null) {
                update.setSql("phone = NULL");
            } else {
                update.set(User::getPhone, phone);
            }
            changed = true;
        }

        if (changed) {
            // 影响行数为 0 说明用户已不存在（物理上没有删除入口，兜底用）
            int rows = userMapper.update(null, update);
            if (rows == 0) {
                throw BusinessException.unauthorized("登录状态已失效，请重新登录");
            }
            log.info("[个人信息] 更新成功 id={}", userId);
        }
        // 统一回查一次：既返回权威值（含未改动字段），也能带上 create_time 等非更新列
        return getProfile(userId);
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void changePassword(Long userId, ChangePasswordDTO request) {
        User user = userMapper.selectById(userId);
        if (user == null) {
            throw BusinessException.unauthorized("登录状态已失效，请重新登录");
        }

        // 旧密码校验失败 → 200 + 1004（契约 C05），不是 400 也不是 401：
        // 401 会被前端当成「登录过期」直接踢下线，而这里应当提示「旧密码错误」并留在页面
        if (!passwordEncoder.matches(request.getOldPassword(), user.getPassword())) {
            log.info("[改密] 旧密码不匹配 id={}", userId);
            throw BusinessException.of(BizCode.OLD_PASSWORD_ERROR);
        }

        String encoded = passwordEncoder.encode(request.getNewPassword());
        // CAS：WHERE password = 旧哈希，防并发改密把对方的修改覆盖掉；
        // 同时 token_version 自增，实现「改密即全端下线」
        int rows = userMapper.update(null, new LambdaUpdateWrapper<User>()
                .set(User::getPassword, encoded)
                .setSql("token_version = token_version + 1")
                .eq(User::getId, userId)
                .eq(User::getPassword, user.getPassword()));
        if (rows == 0) {
            // 极端并发：另一个请求刚改过密码，本次旧密码已失效
            log.info("[改密] 并发冲突，旧密码已失效 id={}", userId);
            throw BusinessException.of(BizCode.OLD_PASSWORD_ERROR);
        }
        log.info("[改密] 成功并已全端下线 id={}", userId);
    }

    // ==================== 私有工具 ====================

    /**
     * 用户名归一化：去首尾空格后重新校验长度。
     *
     * <p>为什么还要再校验一次：{@code @Size} 校验的是<b>原始值</b>，
     * 若用户提交 {@code "  a  "}，原始长度 5 能通过校验，trim 后只剩 1 个字符，
     * 会写出违反契约（3-20）的数据。这里补齐缺口，按参数错误返回 400。</p>
     */
    private String normalizeUsername(String raw) {
        String username = raw == null ? "" : raw.trim();
        if (username.length() < USERNAME_MIN || username.length() > USERNAME_MAX) {
            throw new BusinessException(BizCode.FAIL.getCode(), "用户名需为 3-20 个字符", HttpStatus.BAD_REQUEST);
        }
        return username;
    }

    /** 手机号：空串归一化为 null，避免出现空字符串与 NULL 两种「空」 */
    private String normalizePhone(String phone) {
        return blankToNull(phone);
    }

    /** 去首尾空格；空串归一化为 null（DB 里只保留一种「空」） */
    private static String blankToNull(String raw) {
        if (raw == null) {
            return null;
        }
        String trimmed = raw.trim();
        return trimmed.isEmpty() ? null : trimmed;
    }
}
