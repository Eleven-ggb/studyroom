package com.eleven.studyroom.service;

import com.eleven.studyroom.vo.BannerVO;

import java.util.List;

/**
 * 轮播图服务（契约 C08，公开接口，非分页）。
 */
public interface BannerService {

    /**
     * 查询全部轮播图，按 {@code sort} 升序（同 sort 按 id 升序，保证顺序稳定）。
     */
    List<BannerVO> listAll();
}
