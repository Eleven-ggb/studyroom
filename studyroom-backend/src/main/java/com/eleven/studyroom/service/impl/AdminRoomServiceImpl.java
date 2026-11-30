package com.eleven.studyroom.service.impl;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.conditions.update.LambdaUpdateWrapper;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.eleven.studyroom.common.BizCode;
import com.eleven.studyroom.common.PageResult;
import com.eleven.studyroom.common.enums.ReservationStatus;
import com.eleven.studyroom.dto.AdminRoomQuery;
import com.eleven.studyroom.dto.RoomSaveDTO;
import com.eleven.studyroom.entity.Reservation;
import com.eleven.studyroom.entity.Room;
import com.eleven.studyroom.entity.RoomCategory;
import com.eleven.studyroom.entity.Seat;
import com.eleven.studyroom.exception.BusinessException;
import com.eleven.studyroom.mapper.ReservationMapper;
import com.eleven.studyroom.mapper.RoomCategoryMapper;
import com.eleven.studyroom.mapper.RoomMapper;
import com.eleven.studyroom.mapper.SeatMapper;
import com.eleven.studyroom.security.LoginUser;
import com.eleven.studyroom.service.AdminRoomService;
import com.eleven.studyroom.service.AuditLogService;
import com.eleven.studyroom.service.support.RoomVoAssembler;
import com.eleven.studyroom.vo.RoomVO;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.stream.Collectors;

/**
 * B 端自习室管理实现（契约 B17 ~ B20）。
 *
 * <p><b>软删除的并发正确性</b>是这一层的核心，两个容易写错的地方：</p>
 * <ol>
 *   <li><b>不能用 {@code selectById} 做前置检查</b>：它是快照读，两个并发 DELETE 会同时
 *       看到 is_deleted=0 并通过校验。必须用 {@code SELECT ... FOR UPDATE}（当前读）
 *       让第二个请求阻塞，等第一个提交后重新读到「已删除」。</li>
 *   <li><b>total_seats 必须在软删自习室之前更新</b>：MyBatis-Plus 会给 Wrapper 更新
 *       自动追加 {@code AND is_deleted=0}，自习室一旦 is_deleted=1，再想更新它的
 *       total_seats 会命中 0 行、静默失败。</li>
 * </ol>
 */
@Slf4j
@Service
public class AdminRoomServiceImpl implements AdminRoomService {

    private static final String ACTION_CREATE_ROOM = "createRoom";
    private static final String ACTION_UPDATE_ROOM = "updateRoom";
    private static final String ACTION_DELETE_ROOM = "deleteRoom";
    private static final String TARGET_TYPE = "room";

    @Autowired
    private RoomMapper roomMapper;
    @Autowired
    private RoomCategoryMapper roomCategoryMapper;
    @Autowired
    private SeatMapper seatMapper;
    @Autowired
    private ReservationMapper reservationMapper;
    @Autowired
    private AuditLogService auditLogService;
    @Autowired
    private RoomVoAssembler roomVoAssembler;

    // ==================== B17 列表 ====================

    @Override
    public PageResult<RoomVO> page(AdminRoomQuery query) {
        Page<Room> page = new Page<>(query.getPage(), query.getPageSize());
        LambdaQueryWrapper<Room> wrapper = new LambdaQueryWrapper<Room>()
                .like(query.getName() != null, Room::getName, query.getName())
                .eq(query.getCategoryId() != null, Room::getCategoryId, query.getCategoryId())
                .eq(query.getRoomStatus() != null, Room::getRoomStatus, query.getRoomStatus());

        // 排序：契约默认 createTime desc；追加 id 作次级键，避免同秒创建的记录翻页时重复/漏出
        if (query.isAsc()) {
            wrapper.orderByAsc(Room::getCreateTime).orderByAsc(Room::getId);
        } else {
            wrapper.orderByDesc(Room::getCreateTime).orderByDesc(Room::getId);
        }

        Page<Room> result = roomMapper.selectPage(page, wrapper);
        log.debug("[B端自习室列表] name={} categoryId={} roomStatus={} page={} size={} total={}",
                query.getName(), query.getCategoryId(), query.getRoomStatus(),
                query.getPage(), query.getPageSize(), result.getTotal());
        return PageResult.of(result.getTotal(),
                roomVoAssembler.toVOList(result.getRecords(), loadCategoryNames(result.getRecords())));
    }

    // ==================== B18 新增 ====================

    @Override
    @Transactional(rollbackFor = Exception.class)
    public RoomVO create(LoginUser operator, RoomSaveDTO dto, String ip) {
        assertTimeRange(dto);
        RoomCategory category = requireCategory(dto.getCategoryId());

        Room room = new Room();
        room.setName(dto.getName().trim());
        room.setCategoryId(dto.getCategoryId());
        room.setLocation(normalizeText(dto.getLocation()));
        room.setCoverImage(blankToNull(dto.getCoverImage()));
        room.setOpenTime(dto.getOpenTime());
        room.setCloseTime(dto.getCloseTime());
        room.setDescription(normalizeText(dto.getDescription()));
        room.setRoomStatus(dto.getRoomStatus());
        // 新建自习室还没有座位；后续 generate/import/delete 会把它刷新成真实座位数
        room.setTotalSeats(0);
        room.setIsDeleted(0);
        // 显式给创建时间：DB 默认值也会填，但显式赋值后可以直接回写 VO，省一次回查
        room.setCreateTime(LocalDateTime.now());

        roomMapper.insert(room);
        auditLogService.record(operator, ACTION_CREATE_ROOM, TARGET_TYPE, room.getId(), room.getName(), ip);
        log.info("[B端新增自习室] id={} name={} categoryId={} 操作人={}",
                room.getId(), room.getName(), room.getCategoryId(), operator == null ? null : operator.getId());
        return roomVoAssembler.toVO(room, category.getName());
    }

    // ==================== B19 修改 ====================

    @Override
    @Transactional(rollbackFor = Exception.class)
    public RoomVO update(LoginUser operator, Long id, RoomSaveDTO dto, String ip) {
        Room room = roomMapper.selectById(id);
        if (room == null) {
            // 与 C13 同码：不存在与已软删对调用方是同一件事
            throw BusinessException.of(BizCode.ROOM_NOT_AVAILABLE);
        }
        assertTimeRange(dto);
        RoomCategory category = requireCategory(dto.getCategoryId());

        // 用 UpdateWrapper 逐字段 set 而不是 updateById：
        // ① coverImage 传空时要能写成 NULL（updateById 会跳过 null 字段，导致清不掉封面）；
        // ② 避免把实体里不该动的 total_seats / is_deleted 一起 SET。
        roomMapper.update(null, new LambdaUpdateWrapper<Room>()
                .set(Room::getName, dto.getName().trim())
                .set(Room::getCategoryId, dto.getCategoryId())
                .set(Room::getLocation, normalizeText(dto.getLocation()))
                .set(Room::getCoverImage, blankToNull(dto.getCoverImage()))
                .set(Room::getOpenTime, dto.getOpenTime())
                .set(Room::getCloseTime, dto.getCloseTime())
                .set(Room::getDescription, normalizeText(dto.getDescription()))
                .set(Room::getRoomStatus, dto.getRoomStatus())
                .eq(Room::getId, id));

        auditLogService.record(operator, ACTION_UPDATE_ROOM, TARGET_TYPE, id, dto.getName().trim(), ip);
        log.info("[B端修改自习室] id={} name={} roomStatus={}", id, dto.getName(), dto.getRoomStatus());

        // 回查一次保证返回的是落库后的真实值（createTime/totalSeats 等未在 DTO 里）
        Room updated = roomMapper.selectById(id);
        return roomVoAssembler.toVO(updated, category.getName());
    }

    // ==================== B20 软删除 ====================

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void delete(LoginUser operator, Long id, String ip) {
        // 1) 加排他行锁（当前读）：并发的第二个删除会阻塞在这里，等锁释放后读到 is_deleted=1 → null
        Room room = roomMapper.selectByIdForUpdate(id);
        if (room == null) {
            throw BusinessException.of(BizCode.ROOM_NOT_AVAILABLE);
        }

        // 2) 存在待使用预约则禁止删除（契约 4002）
        long activeCount = countActiveReservationsByRoom(id);
        if (activeCount > 0) {
            log.info("[B端删除自习室] 拒绝：存在 {} 条未完成预约 roomId={}", activeCount, id);
            throw BusinessException.of(BizCode.ROOM_HAS_ACTIVE_RESERVATION);
        }

        // 3) 座位数归零 —— 必须在软删自习室之前（见类注释第 2 点）
        roomMapper.update(null, new LambdaUpdateWrapper<Room>()
                .set(Room::getTotalSeats, 0)
                .eq(Room::getId, id));

        // 4) 软删自习室（@TableLogic → UPDATE room SET is_deleted=1 WHERE id=? AND is_deleted=0）
        int roomRows = roomMapper.deleteById(id);
        if (roomRows == 0) {
            // 理论不可达（已持锁且读到 is_deleted=0），保留以暴露「锁没生效」这类异常
            throw BusinessException.fail("自习室删除失败，请重试");
        }

        // 5) 同事务级联软删其下所有座位：一条 UPDATE ... WHERE room_id=? AND is_deleted=0
        int seatRows = seatMapper.delete(new LambdaQueryWrapper<Seat>().eq(Seat::getRoomId, id));

        // 6) 复核一次：行锁只能串行化「删除」，挡不住并发「下单」在检查之后插入。
        //    这里再确认一次，若真有漏网的就整笔回滚（宁可删不掉，也不能留下孤儿预约）。
        long again = countActiveReservationsByRoom(id);
        if (again > 0) {
            log.warn("[B端删除自习室] 复核发现新增未完成预约 {} 条，回滚 roomId={}", again, id);
            throw BusinessException.of(BizCode.ROOM_HAS_ACTIVE_RESERVATION);
        }

        auditLogService.record(operator, ACTION_DELETE_ROOM, TARGET_TYPE, id, room.getName(), ip);
        log.info("[B端删除自习室] 成功 id={} name={} 级联软删座位 {} 个", id, room.getName(), seatRows);
    }

    // ==================== 私有工具 ====================

    /**
     * 该自习室下「有效占用」的预约数：{@code reserve_status IN (0,4)}。
     *
     * <p>含已签到(4)：人正在里面用，此时删自习室必须拦住（4002）。
     * 若只数 0，运营删完自习室才会发现有人还在签到状态，数据就断链了。</p>
     */
    private long countActiveReservationsByRoom(Long roomId) {
        return reservationMapper.selectCount(new LambdaQueryWrapper<Reservation>()
                .eq(Reservation::getRoomId, roomId)
                .in(Reservation::getReserveStatus,
                        ReservationStatus.PENDING.getCode(), ReservationStatus.CHECKED_IN.getCode()));
    }

    /** 分类必须存在，否则前端下拉框传了脏 id 也能建出自习室，后续 JOIN 出空白 */
    private RoomCategory requireCategory(Long categoryId) {
        RoomCategory category = roomCategoryMapper.selectById(categoryId);
        if (category == null) {
            throw new BusinessException(BizCode.FAIL.getCode(),
                    "分类不存在：" + categoryId, HttpStatus.BAD_REQUEST);
        }
        return category;
    }

    /**
     * openTime 必须早于 closeTime（契约 B18 的 400 分支）。
     *
     * <p>不允许相等：open=close 意味着开放时长为 0，所有时段都落不进区间，
     * 建出来的自习室一个座位也约不了，属于配置错误而非合法边界。</p>
     */
    private void assertTimeRange(RoomSaveDTO dto) {
        if (dto.getOpenTime() == null || dto.getCloseTime() == null) {
            return; // 已由 @NotNull 拦成 400，这里只防御内部调用
        }
        if (!dto.getOpenTime().isBefore(dto.getCloseTime())) {
            throw new BusinessException(BizCode.FAIL.getCode(),
                    "开放开始时间必须早于结束时间", HttpStatus.BAD_REQUEST);
        }
    }

    /** 批量分类名：id → name（一页 N 条只查一次，避免 N+1） */
    private Map<Long, String> loadCategoryNames(List<Room> rooms) {
        Set<Long> categoryIds = rooms.stream()
                .map(Room::getCategoryId)
                .filter(Objects::nonNull)
                .collect(Collectors.toSet());
        if (categoryIds.isEmpty()) {
            return Map.of();
        }
        return roomCategoryMapper.selectByIds(categoryIds).stream()
                .collect(Collectors.toMap(RoomCategory::getId, RoomCategory::getName, (a, b) -> a));
    }

    /** 去掉首尾空白；null 视为空串（DB 这些列是 NOT NULL DEFAULT ''） */
    private static String normalizeText(String raw) {
        return raw == null ? "" : raw.trim();
    }

    /** 空串转 null：coverImage 是选填列，存空串会让前端误以为「有封面但地址为空」 */
    private static String blankToNull(String raw) {
        if (raw == null) {
            return null;
        }
        String trimmed = raw.trim();
        return trimmed.isEmpty() ? null : trimmed;
    }
}
