package com.eleven.studyroom.service;

import com.eleven.studyroom.common.PageResult;
import com.eleven.studyroom.dto.AdminCreateDTO;
import com.eleven.studyroom.dto.AdminPageQuery;
import com.eleven.studyroom.dto.AdminUpdateDTO;
import com.eleven.studyroom.security.LoginUser;
import com.eleven.studyroom.vo.AdminVO;

/**
 * B 端管理员管理（契约 B05 列表 / B06 新增 / B07 修改启停）。
 *
 * <p><b>管理员没有删除接口</b>（契约 5.2 明确）：删除会让 audit_log.admin_id 指向不存在的行，
 * 历史审计失去责任人。以「停用」替代，数据保留、登录被拒。</p>
 */
public interface AdminAccountService {

    /** 管理员分页列表（B05） */
    PageResult<AdminVO> page(AdminPageQuery query);

    /**
     * 新增管理员（B06）。
     *
     * <p>{@code pwdChangeRequired} 强制置 1：新账号必须首登改密，否则初始密码会长期有效。
     * 该字段不接受客户端传值。</p>
     *
     * @throws com.eleven.studyroom.exception.BusinessException 1008 用户名已存在
     */
    AdminVO create(LoginUser operator, AdminCreateDTO dto, String ip);

    /**
     * 修改 / 启停管理员（B07）。
     *
     * @throws com.eleven.studyroom.exception.BusinessException 1007 停用自己；
     *         400 两个字段都没传 / 管理员不存在（code=0）
     */
    AdminVO update(LoginUser operator, Long id, AdminUpdateDTO dto, String ip);
}
