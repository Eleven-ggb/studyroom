package com.eleven.studyroom.service.impl;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.conditions.update.LambdaUpdateWrapper;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.eleven.studyroom.common.PageResult;
import com.eleven.studyroom.common.enums.AuditAction;
import com.eleven.studyroom.dto.AdminPageQuery;
import com.eleven.studyroom.dto.BannerSaveDTO;
import com.eleven.studyroom.entity.Banner;
import com.eleven.studyroom.exception.BusinessException;
import com.eleven.studyroom.mapper.BannerMapper;
import com.eleven.studyroom.security.LoginUser;
import com.eleven.studyroom.service.AdminBannerService;
import com.eleven.studyroom.service.AuditLogService;
import com.eleven.studyroom.vo.BannerVO;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.util.List;

/**
 * B 端轮播图管理实现（B34 ~ B37）。
 */
@Slf4j
@Service
public class AdminBannerServiceImpl implements AdminBannerService {

    private static final String TARGET_TYPE = "banner";

    @Autowired
    private BannerMapper bannerMapper;
    @Autowired
    private AuditLogService auditLogService;

    @Override
    public PageResult<BannerVO> page(AdminPageQuery query) {
        LambdaQueryWrapper<Banner> wrapper = new LambdaQueryWrapper<>();
        // Banner 的 sort 是 MySQL 关键字（也是列名），用 Lambda 引用列不存在拼接问题
        boolean bySort = AdminPageQuery.SORT_SORT.equals(query.getSort());
        if (bySort) {
            if (query.isAsc()) {
                wrapper.orderByAsc(Banner::getSort).orderByAsc(Banner::getId);
            } else {
                wrapper.orderByDesc(Banner::getSort).orderByDesc(Banner::getId);
            }
        } else {
            if (query.isAsc()) {
                wrapper.orderByAsc(Banner::getCreateTime).orderByAsc(Banner::getId);
            } else {
                wrapper.orderByDesc(Banner::getCreateTime).orderByDesc(Banner::getId);
            }
        }

        Page<Banner> result = bannerMapper.selectPage(
                new Page<>(query.getPage(), query.getPageSize()), wrapper);
        List<BannerVO> rows = result.getRecords().stream()
                .map(AdminBannerServiceImpl::toVO).toList();
        log.debug("[B端轮播图列表] sort={} asc={} total={}",
                query.getSort(), query.isAsc(), result.getTotal());
        return PageResult.of(result.getTotal(), rows);
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public BannerVO create(LoginUser operator, BannerSaveDTO dto, String ip) {
        Banner banner = new Banner();
        banner.setImageUrl(dto.getImageUrl().trim());
        banner.setLinkUrl(blankToNull(dto.getLinkUrl()));
        // 契约 B35：sort 选填，未传时排到「升序末位」。
        // 若用 DB 默认 0，新图会插到所有已有图前面，运营每加一张都得手动调序。
        banner.setSort(dto.getSort() != null ? dto.getSort() : nextSort());
        banner.setCreateTime(LocalDateTime.now());
        bannerMapper.insert(banner);

        auditLogService.record(operator, AuditAction.CREATE_BANNER.getCode(),
                TARGET_TYPE, banner.getId(), banner.getImageUrl(), ip);
        log.info("[新增轮播图] id={} sort={}", banner.getId(), banner.getSort());
        return toVO(banner);
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public BannerVO update(LoginUser operator, Long id, BannerSaveDTO dto, String ip) {
        Banner banner = bannerMapper.selectById(id);
        if (banner == null) {
            throw BusinessException.fail("轮播图不存在");
        }

        int rows = bannerMapper.update(null, new LambdaUpdateWrapper<Banner>()
                .set(Banner::getImageUrl, dto.getImageUrl().trim())
                .set(Banner::getLinkUrl, blankToNull(dto.getLinkUrl()))
                .set(dto.getSort() != null, Banner::getSort, dto.getSort())
                .eq(Banner::getId, id));
        if (rows == 0) {
            throw BusinessException.fail("轮播图更新失败，请重试");
        }

        auditLogService.record(operator, AuditAction.UPDATE_BANNER.getCode(),
                TARGET_TYPE, id, dto.getImageUrl().trim(), ip);
        log.info("[修改轮播图] id={} sort={}", id, dto.getSort());
        return toVO(bannerMapper.selectById(id));
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void delete(LoginUser operator, Long id, String ip) {
        Banner banner = bannerMapper.selectById(id);
        if (banner == null) {
            throw BusinessException.fail("轮播图不存在");
        }

        bannerMapper.deleteById(id);
        auditLogService.record(operator, AuditAction.DELETE_CONTENT.getCode(),
                TARGET_TYPE, id, banner.getImageUrl(), ip);
        log.info("[删除轮播图] id={}", id);
    }

    // ==================== 私有工具 ====================

    /**
     * 取「当前最大 sort + 1」。
     *
     * <p>用 {@code last("LIMIT 1")} 而不是先 count 再遍历：DESC + LIMIT 1 走 {@code idx_sort}
     * 直接返回一行。这是框架提供的固定片段，没有用户输入拼进去。</p>
     *
     * <p>并发新增时两条可能拿到同一个 sort，展示顺序退化成按 id 排（我们所有排序都追加了 id
     * 做次级键），不会报错、也不会丢失记录 —— 对这个场景足够了。</p>
     */
    private int nextSort() {
        Banner last = bannerMapper.selectOne(new LambdaQueryWrapper<Banner>()
                .orderByDesc(Banner::getSort)
                .last("LIMIT 1"));
        return last == null || last.getSort() == null ? 1 : last.getSort() + 1;
    }

    private static String blankToNull(String value) {
        return (value == null || value.isBlank()) ? null : value.trim();
    }

    private static BannerVO toVO(Banner banner) {
        return new BannerVO(banner.getId(), banner.getImageUrl(), banner.getLinkUrl(),
                banner.getSort(), banner.getCreateTime());
    }
}
