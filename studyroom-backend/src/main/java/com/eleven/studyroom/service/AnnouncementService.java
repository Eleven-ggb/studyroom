package com.eleven.studyroom.service;

import com.eleven.studyroom.common.PageResult;
import com.eleven.studyroom.dto.ContentViewQuery;
import com.eleven.studyroom.vo.AnnouncementPublicVO;

/**
 * C 端公告浏览（C18 列表 / C19 详情）。
 *
 * 与 B 端 AdminAnnouncementService 的区别只有一个但很关键：
 * 这里只暴露 publishStatus=1 的数据。草稿在 C 端等同于不存在（4001），
 * 不能因为前端猜到了 id 就漏出去。
 */
public interface AnnouncementService {

    /** 公告列表，仅已发布 */
    PageResult<AnnouncementPublicVO> page(ContentViewQuery query);

    /**
     * 公告详情，仅已发布。
     *
     * @throws com.eleven.studyroom.exception.BusinessException 4001 不存在 / 未发布
     */
    AnnouncementPublicVO detail(Long id);
}
