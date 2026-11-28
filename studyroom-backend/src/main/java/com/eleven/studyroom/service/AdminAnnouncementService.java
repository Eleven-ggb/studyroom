package com.eleven.studyroom.service;

import com.eleven.studyroom.common.PageResult;
import com.eleven.studyroom.dto.AdminPageQuery;
import com.eleven.studyroom.dto.AnnouncementSaveDTO;
import com.eleven.studyroom.security.LoginUser;
import com.eleven.studyroom.vo.AnnouncementVO;

/**
 * B 端公告管理（契约 B38 ~ B42）。
 *
 * <p><b>发布态是独立动作：</b>新建/修改永远是草稿编辑，发布走 B41 单独接口。
 * 这样能保证「publishStatus=1 的行一定有 publishTime」，不会出现半发布态。</p>
 *
 * <p>公告是物理删除（无 is_deleted 列），删除写审计 {@code deleteContent}。</p>
 */
public interface AdminAnnouncementService {

    /** 公告分页列表（B38），含草稿；默认按 publishTime 倒序 */
    PageResult<AnnouncementVO> page(String title, Integer publishStatus, AdminPageQuery query);

    /** 新建公告草稿（B39），publishStatus=0 */
    AnnouncementVO create(LoginUser operator, AnnouncementSaveDTO dto, String ip);

    /** 修改公告（B40），不改发布态 */
    AnnouncementVO update(LoginUser operator, Long id, AnnouncementSaveDTO dto, String ip);

    /**
     * 发布公告（B41）：置 publishStatus=1 并写 publishTime，审计 {@code publishContent}。
     *
     * <p>重复发布是幂等的：已发布的公告不会刷新 publishTime，
     * 否则手滑再点一次就会把公告顶到列表最前面。</p>
     */
    AnnouncementVO publish(LoginUser operator, Long id, String ip);

    /** 删除公告（B42），物理删除 + 审计 {@code deleteContent} */
    void delete(LoginUser operator, Long id, String ip);
}
