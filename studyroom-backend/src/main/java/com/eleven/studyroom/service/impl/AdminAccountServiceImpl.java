package com.eleven.studyroom.service.impl;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.conditions.update.LambdaUpdateWrapper;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.eleven.studyroom.common.BizCode;
import com.eleven.studyroom.common.PageResult;
import com.eleven.studyroom.common.enums.AuditAction;
import com.eleven.studyroom.dto.AdminCreateDTO;
import com.eleven.studyroom.dto.AdminPageQuery;
import com.eleven.studyroom.dto.AdminUpdateDTO;
import com.eleven.studyroom.entity.Admin;
import com.eleven.studyroom.exception.BusinessException;
import com.eleven.studyroom.mapper.AdminMapper;
import com.eleven.studyroom.security.LoginUser;
import com.eleven.studyroom.service.AdminAccountService;
import com.eleven.studyroom.service.AuditLogService;
import com.eleven.studyroom.vo.AdminVO;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.http.HttpStatus;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Objects;

/**
 * B 端管理员管理实现（B05 / B06 / B07）。
 */
@Slf4j
@Service
public class AdminAccountServiceImpl implements AdminAccountService {

    /** 启用 */
    private static final int STATUS_ENABLED = 1;
    /** 停用 */
    private static final int STATUS_DISABLED = 0;
    /** 新增账号默认需强制改密 */
    private static final int PWD_CHANGE_REQUIRED = 1;
    private static final String TARGET_TYPE = "admin";

    @Autowired
    private AdminMapper adminMapper;
    @Autowired
    private AuditLogService auditLogService;
    @Autowired
    private PasswordEncoder passwordEncoder;

    // ==================== B05 列表 ====================

    @Override
    public PageResult<AdminVO> page(AdminPageQuery query) {
        LambdaQueryWrapper<Admin> wrapper = new LambdaQueryWrapper<>();
        // 只有 createTime 一种排序字段（AdminPageQuery 已校验），这里按方向分支即可
        if (query.isAsc()) {
            wrapper.orderByAsc(Admin::getCreateTime).orderByAsc(Admin::getId);
        } else {
            wrapper.orderByDesc(Admin::getCreateTime).orderByDesc(Admin::getId);
        }

        Page<Admin> result = adminMapper.selectPage(
                new Page<>(query.getPage(), query.getPageSize()), wrapper);
        List<AdminVO> rows = result.getRecords().stream().map(AdminAccountServiceImpl::toVO).toList();
        log.debug("[B端管理员列表] page={} size={} total={}",
                query.getPage(), query.getPageSize(), result.getTotal());
        return PageResult.of(result.getTotal(), rows);
    }

    // ==================== B06 新增 ====================

    @Override
    @Transactional(rollbackFor = Exception.class)
    public AdminVO create(LoginUser operator, AdminCreateDTO dto, String ip) {
        String username = dto.getUsername().trim();
        String name = dto.getName().trim();

        // 先查一次给出友好错误码；并发下仍可能撞唯一键，故下面还要 catch DuplicateKeyException
        if (adminMapper.exists(new LambdaQueryWrapper<Admin>().eq(Admin::getUsername, username))) {
            throw BusinessException.of(BizCode.ADMIN_USERNAME_EXISTS);
        }

        Admin admin = new Admin();
        admin.setUsername(username);
        admin.setPassword(passwordEncoder.encode(dto.getPassword()));
        admin.setName(name);
        admin.setAdminStatus(STATUS_ENABLED);
        // 契约 B06：新增账号一律首登强制改密，不接受客户端传值
        admin.setPwdChangeRequired(PWD_CHANGE_REQUIRED);
        admin.setTokenVersion(0);
        admin.setCreateTime(LocalDateTime.now());

        try {
            adminMapper.insert(admin);
        } catch (DuplicateKeyException e) {
            // 并发新增同名账号：唯一键是最终裁决者
            log.info("[新增管理员] 并发撞唯一键 username={}", username);
            throw BusinessException.of(BizCode.ADMIN_USERNAME_EXISTS);
        }

        auditLogService.record(operator, AuditAction.CREATE_ADMIN.getCode(),
                TARGET_TYPE, admin.getId(), username, ip);
        log.info("[新增管理员] 成功 id={} username={} operator={}", admin.getId(), username, operator.getId());
        return toVO(admin);
    }

    // ==================== B07 修改 / 启停 ====================

    @Override
    @Transactional(rollbackFor = Exception.class)
    public AdminVO update(LoginUser operator, Long id, AdminUpdateDTO dto, String ip) {
        if (dto.getName() == null && dto.getAdminStatus() == null) {
            throw new BusinessException(BizCode.FAIL.getCode(),
                    "请至少提供 name 或 adminStatus", HttpStatus.BAD_REQUEST);
        }

        Admin admin = adminMapper.selectById(id);
        if (admin == null) {
            throw BusinessException.fail("管理员不存在");
        }

        // 契约 B07：不能停用当前登录账号。允许「改自己名字」，但一旦把自己停用就再也没人能
        // 登进来改回去了（除非直接改库），所以这条必须硬拦。
        boolean disablingSelf = Objects.equals(operator.getId(), id)
                && dto.getAdminStatus() != null
                && dto.getAdminStatus() == STATUS_DISABLED;
        if (disablingSelf) {
            log.info("[修改管理员] 拒绝停用自己 aid={}", id);
            throw BusinessException.of(BizCode.CANNOT_DISABLE_SELF);
        }

        LambdaUpdateWrapper<Admin> update = new LambdaUpdateWrapper<Admin>()
                .eq(Admin::getId, id);
        if (dto.getName() != null) {
            update.set(Admin::getName, dto.getName().trim());
        }
        if (dto.getAdminStatus() != null) {
            update.set(Admin::getAdminStatus, dto.getAdminStatus());
        }
        int rows = adminMapper.update(null, update);
        if (rows == 0) {
            throw BusinessException.fail("管理员信息更新失败，请重试");
        }

        // 回查以返回权威数据（name 可能被 trim、状态可能被并发改动）
        Admin updated = adminMapper.selectById(id);
        auditLogService.record(operator, AuditAction.UPDATE_ADMIN.getCode(),
                TARGET_TYPE, id, updated.getUsername(), ip);
        log.info("[修改管理员] id={} 操作人={} adminStatus={} name={}",
                id, operator.getId(), updated.getAdminStatus(), updated.getName());
        return toVO(updated);
    }

    // ==================== 私有工具 ====================

    private static AdminVO toVO(Admin admin) {
        AdminVO vo = new AdminVO();
        vo.setId(admin.getId());
        vo.setUsername(admin.getUsername());
        vo.setName(admin.getName());
        vo.setAdminStatus(admin.getAdminStatus());
        vo.setPwdChangeRequired(admin.getPwdChangeRequired());
        vo.setCreateTime(admin.getCreateTime());
        return vo;
    }
}
