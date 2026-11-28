package com.eleven.studyroom.service.impl;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.eleven.studyroom.entity.Banner;
import com.eleven.studyroom.mapper.BannerMapper;
import com.eleven.studyroom.service.BannerService;
import com.eleven.studyroom.vo.BannerVO;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;

import java.util.List;

/**
 * 轮播图服务实现。
 */
@Service
public class BannerServiceImpl implements BannerService {

    @Autowired
    private BannerMapper bannerMapper;

    @Override
    public List<BannerVO> listAll() {
        // 契约：按 sort 升序；sort 允许重复（idx_sort 非唯一），因此补 id 升序做稳定排序，
        // 否则同 sort 的多条在不同次查询里顺序可能漂移，前端轮播会「跳帧」。
        List<Banner> banners = bannerMapper.selectList(new LambdaQueryWrapper<Banner>()
                .orderByAsc(Banner::getSort)
                .orderByAsc(Banner::getId));

        return banners.stream()
                .map(b -> new BannerVO(b.getId(), b.getImageUrl(), b.getLinkUrl(), b.getSort(), b.getCreateTime()))
                .toList();
    }
}
