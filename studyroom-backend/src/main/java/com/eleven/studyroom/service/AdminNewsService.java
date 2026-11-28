package com.eleven.studyroom.service;

import com.eleven.studyroom.common.PageResult;
import com.eleven.studyroom.dto.AdminPageQuery;
import com.eleven.studyroom.dto.NewsSaveDTO;
import com.eleven.studyroom.security.LoginUser;
import com.eleven.studyroom.vo.NewsVO;

/**
 * B 端资讯管理（契约 B43 ~ B47）。
 *
 * <p>与公告的差别：多一个 {@code coverImage} 和 {@code viewCount}，且删除时要级联清理
 * {@code view_record} 中 {@code target_type='news'} 的记录 —— 浏览记录是多态表，
 * 光删资讯会留下孤儿行，导致「同一访客同一天」的阅读量去重失效
 * （记录还在，去重逻辑认为已看过，viewCount 就永远涨不上去）。</p>
 */
public interface AdminNewsService {

    /** 资讯分页列表（B43），含草稿；默认按 publishTime 倒序 */
    PageResult<NewsVO> page(String title, Integer publishStatus, AdminPageQuery query);

    /** 新建资讯草稿（B44），publishStatus=0、viewCount=0 */
    NewsVO create(LoginUser operator, NewsSaveDTO dto, String ip);

    /** 修改资讯（B45），不改发布态与阅读量 */
    NewsVO update(LoginUser operator, Long id, NewsSaveDTO dto, String ip);

    /**
     * 发布资讯（B46）：置 publishStatus=1 并写 publishTime，审计 {@code publishContent}。
     *
     * <p>重复发布幂等：不刷新 publishTime。</p>
     */
    NewsVO publish(LoginUser operator, Long id, String ip);

    /** 删除资讯（B47）：物理删除 + 级联 view_record + 审计 {@code deleteContent} */
    void delete(LoginUser operator, Long id, String ip);
}
