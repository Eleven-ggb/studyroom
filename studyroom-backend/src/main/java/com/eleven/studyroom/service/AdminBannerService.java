package com.eleven.studyroom.service;

import com.eleven.studyroom.common.PageResult;
import com.eleven.studyroom.dto.AdminPageQuery;
import com.eleven.studyroom.dto.BannerSaveDTO;
import com.eleven.studyroom.security.LoginUser;
import com.eleven.studyroom.vo.BannerVO;

/**
 * B 端轮播图管理（契约 B34 ~ B37）。
 *
 * <p>轮播图是<b>物理删除</b>（无 is_deleted 列）：它就是一张图和链接，删了没有历史价值，
 * 也不想让「已下线但仍在库里」的图有机会被漏加条件的接口重新查出来。</p>
 */
public interface AdminBannerService {

    /**
     * 轮播图分页列表（B34）。
     *
     * <p>默认按 {@code sort} 升序 —— 这是运营手工维护的展示顺序，
     * 与其它列表按时间倒序（最新在前）的口径不同。</p>
     */
    PageResult<BannerVO> page(AdminPageQuery query);

    /** 新增轮播图（B35）；sort 未传时排到末尾 */
    BannerVO create(LoginUser operator, BannerSaveDTO dto, String ip);

    /** 修改轮播图（B36） */
    BannerVO update(LoginUser operator, Long id, BannerSaveDTO dto, String ip);

    /** 删除轮播图（B37），写审计 {@code deleteContent} */
    void delete(LoginUser operator, Long id, String ip);
}
