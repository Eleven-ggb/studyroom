package com.eleven.studyroom.service;

import com.eleven.studyroom.common.PageResult;
import com.eleven.studyroom.dto.AdminRoomQuery;
import com.eleven.studyroom.dto.RoomSaveDTO;
import com.eleven.studyroom.security.LoginUser;
import com.eleven.studyroom.vo.RoomVO;

/**
 * B 端自习室管理（契约 B17 ~ B20）。
 *
 * <p>与 C 端 {@link RoomService} 的分工：C 端只读、只看未删除；B 端要能筛选关闭态、
 * 新增、修改、软删除，并且每个写操作都要落审计。</p>
 */
public interface AdminRoomService {

    /**
     * 分页查询（B17）。
     *
     * <p>支持 name 模糊、categoryId 精确、roomStatus 精确三种筛选，可任意组合。
     * 已软删的自习室不出现在结果里（{@code @TableLogic} 自动追加 is_deleted=0）。</p>
     */
    PageResult<RoomVO> page(AdminRoomQuery query);

    /**
     * 新增自习室（B18）。
     *
     * @throws com.eleven.studyroom.exception.BusinessException 400 分类不存在 / openTime ≥ closeTime
     */
    RoomVO create(LoginUser operator, RoomSaveDTO dto, String ip);

    /**
     * 修改自习室（B19）。
     *
     * @throws com.eleven.studyroom.exception.BusinessException 2003 自习室不存在或已删除；
     *         400 分类不存在 / openTime ≥ closeTime
     */
    RoomVO update(LoginUser operator, Long id, RoomSaveDTO dto, String ip);

    /**
     * 软删除自习室（B20，重点）。
     *
     * <p><b>实现要点：</b></p>
     * <ol>
     *   <li>事务内先 {@code SELECT ... FOR UPDATE} 锁住自习室行，让并发删除串行化；</li>
     *   <li>检查该自习室下是否存在 {@code reserveStatus=0} 的预约，有则 4002；</li>
     *   <li>通过后置 {@code is_deleted=1}，并在<b>同一事务</b>内级联软删其下所有座位；</li>
     *   <li>座位数冗余列归零，避免 B17 列表出现「已删自习室还显示 12 个座位」的残留。</li>
     * </ol>
     *
     * @throws com.eleven.studyroom.exception.BusinessException 2003 不存在；4002 存在未完成预约
     */
    void delete(LoginUser operator, Long id, String ip);
}
