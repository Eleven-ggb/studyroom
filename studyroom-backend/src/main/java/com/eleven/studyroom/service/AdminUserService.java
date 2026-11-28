package com.eleven.studyroom.service;

import com.eleven.studyroom.common.PageResult;
import com.eleven.studyroom.dto.AdminUserQuery;
import com.eleven.studyroom.security.LoginUser;
import com.eleven.studyroom.vo.UserVO;

/**
 * B 端用户管理（契约 B03 列表 / B04 封禁解封）。
 *
 * <p>与 {@link AdminService} 的分工：那边是「管理员自己的账户」（登录/改密），
 * 这边是「平台终端用户的运营管理」。两者混在一个类里会让审计观感变模糊 ——
 * 一个是「我改自己」，一个是「我处置别人」。</p>
 */
public interface AdminUserService {

    /**
     * 用户分页列表（B03）。
     *
     * <p>支持昵称模糊与状态精确筛选，默认按 createTime 倒序（最新注册的在最前）。</p>
     */
    PageResult<UserVO> page(AdminUserQuery query);

    /**
     * 封禁 / 解封用户（B04）。
     *
     * <p><b>封禁的重点在于级联：</b>同一事务内批量 CAS 取消该用户所有
     * {@code reserveStatus=0} 的预约。不取消的话，被封禁用户占着的座位会一直锁到时段结束，
     * 期间别人约不了、管理员也删不掉自习室（B20 会报 4002）—— 等于一个人把整间房拖住。</p>
     *
     * <p>解封<b>不</b>恢复已取消的预约：那些座位早被别人订走了，回滚会造成双重占用。</p>
     *
     * @param operator      当前操作的管理员（取自 token）
     * @param targetUserId  目标用户 id
     * @param accountStatus 0 封禁 / 1 解封
     * @param ip            操作 IP
     */
    void updateStatus(LoginUser operator, Long targetUserId, Integer accountStatus, String ip);
}
