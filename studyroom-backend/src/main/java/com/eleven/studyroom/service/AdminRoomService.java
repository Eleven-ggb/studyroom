package com.eleven.studyroom.service;

import com.eleven.studyroom.common.PageResult;
import com.eleven.studyroom.dto.AdminRoomQuery;
import com.eleven.studyroom.dto.RoomSaveDTO;
import com.eleven.studyroom.security.LoginUser;
import com.eleven.studyroom.vo.RoomVO;

/**
 * B 端自习室管理（契约 B17 ~ B20）。
 *
 * 与 C 端 RoomService 的分工：C 端只读、只看未删除；B 端要能筛选关闭态、
 * 新增、修改、软删除，并且每个写操作都要落审计。
 */
public interface AdminRoomService {

    /**
     * 分页查询（B17）。
     *
     * 支持 name 模糊、categoryId 精确、roomStatus 精确三种筛选，可任意组合。
     * 已软删的自习室不出现在结果里（@TableLogic 自动追加 is_deleted=0）。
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
     * 实现要点：
     * - 事务内先 SELECT ... FOR UPDATE 锁住自习室行，让并发删除串行化；
     * - 检查该自习室下是否存在 reserveStatus=0 的预约，有则 4002；
     * - 通过后置 is_deleted=1，并在同一事务内级联软删其下所有座位；
     * - 座位数冗余列归零，避免 B17 列表出现「已删自习室还显示 12 个座位」的残留。
     *
     * @throws com.eleven.studyroom.exception.BusinessException 2003 不存在；4002 存在未完成预约
     */
    void delete(LoginUser operator, Long id, String ip);
}
