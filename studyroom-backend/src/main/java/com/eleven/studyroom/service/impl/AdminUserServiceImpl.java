package com.eleven.studyroom.service.impl;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.conditions.update.LambdaUpdateWrapper;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.eleven.studyroom.common.PageResult;
import com.eleven.studyroom.common.enums.AuditAction;
import com.eleven.studyroom.dto.AdminUserQuery;
import com.eleven.studyroom.entity.Reservation;
import com.eleven.studyroom.entity.User;
import com.eleven.studyroom.exception.BusinessException;
import com.eleven.studyroom.mapper.ReservationMapper;
import com.eleven.studyroom.mapper.UserMapper;
import com.eleven.studyroom.security.LoginUser;
import com.eleven.studyroom.service.AdminUserService;
import com.eleven.studyroom.service.AuditLogService;
import com.eleven.studyroom.vo.UserVO;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;

/**
 * B 端用户管理实现（B03 / B04）。
 */
@Slf4j
@Service
public class AdminUserServiceImpl implements AdminUserService {

    /** 待使用（有效预约） */
    private static final int RESERVE_STATUS_PENDING = 0;
    /** 已取消 */
    private static final int RESERVE_STATUS_CANCELED = 2;
    /** 封禁 */
    private static final int USER_STATUS_BANNED = 0;

    @Autowired
    private UserMapper userMapper;
    @Autowired
    private ReservationMapper reservationMapper;
    @Autowired
    private AuditLogService auditLogService;

    // ==================== B03 列表 ====================

    @Override
    public PageResult<UserVO> page(AdminUserQuery query) {
        LambdaQueryWrapper<User> wrapper = new LambdaQueryWrapper<User>()
                .like(query.getName() != null, User::getName, query.getName())
                .eq(query.getAccountStatus() != null, User::getAccountStatus, query.getAccountStatus());

        // 默认 createTime desc；追加 id 次级键，避免同秒注册的用户翻页重复/漏行
        if (query.isAsc()) {
            wrapper.orderByAsc(User::getCreateTime).orderByAsc(User::getId);
        } else {
            wrapper.orderByDesc(User::getCreateTime).orderByDesc(User::getId);
        }

        Page<User> result = userMapper.selectPage(
                new Page<>(query.getPage(), query.getPageSize()), wrapper);

        List<UserVO> rows = result.getRecords().stream().map(AdminUserServiceImpl::toVO).toList();
        log.debug("[B端用户列表] name={} accountStatus={} page={} size={} total={}",
                query.getName(), query.getAccountStatus(), query.getPage(), query.getPageSize(),
                result.getTotal());
        return PageResult.of(result.getTotal(), rows);
    }

    // ==================== B04 封禁 / 解封 ====================

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void updateStatus(LoginUser operator, Long targetUserId, Integer accountStatus, String ip) {
        User target = userMapper.selectById(targetUserId);
        if (target == null) {
            // 契约 B04：目标用户不存在按 code=0（派生），HTTP 200
            throw BusinessException.fail("用户不存在");
        }

        int rows = userMapper.update(null, new LambdaUpdateWrapper<User>()
                .set(User::getAccountStatus, accountStatus)
                .eq(User::getId, targetUserId));
        if (rows == 0) {
            throw BusinessException.fail("用户状态更新失败，请重试");
        }

        boolean ban = accountStatus == USER_STATUS_BANNED;
        if (ban) {
            // 契约 B04：封禁时同事务批量 CAS 取消待使用预约。
            // 只更新 reserve_status=0 的行，生成列 active_key/user_active_key 由 MySQL 自动变 NULL，
            // 座位立即释放（绝不能手写生成列，MySQL ERROR 3105）。
            // 注意：这里不加 user 维度之外的任何条件 —— 该用户所有待使用预约都要清掉，
            // 否则被封禁账号仍会一直占座到时段结束。
            int canceled = reservationMapper.update(null, new LambdaUpdateWrapper<Reservation>()
                    .set(Reservation::getReserveStatus, RESERVE_STATUS_CANCELED)
                    .eq(Reservation::getUserId, targetUserId)
                    .eq(Reservation::getReserveStatus, RESERVE_STATUS_PENDING));
            log.info("[封禁] 用户 {} 的 {} 条待使用预约已取消", targetUserId, canceled);
        }

        auditLogService.record(operator,
                ban ? AuditAction.BAN_USER.getCode() : AuditAction.UNBAN_USER.getCode(),
                "user", target.getId(), target.getUsername(), ip);
        log.info("[封禁/解封] 操作人={} 目标用户={} accountStatus={}",
                operator.getId(), targetUserId, accountStatus);
    }

    // ==================== 私有工具 ====================

    private static UserVO toVO(User user) {
        return new UserVO(user.getId(), user.getUsername(), user.getName(), user.getPhone(),
                user.getAvatar(), user.getAccountStatus(), user.getCreateTime());
    }
}
