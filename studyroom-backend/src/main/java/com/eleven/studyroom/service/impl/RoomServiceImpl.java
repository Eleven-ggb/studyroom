package com.eleven.studyroom.service.impl;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.eleven.studyroom.common.BizCode;
import com.eleven.studyroom.common.PageResult;
import com.eleven.studyroom.common.enums.ReservationStatus;
import com.eleven.studyroom.dto.RoomQuery;
import com.eleven.studyroom.entity.Reservation;
import com.eleven.studyroom.entity.Room;
import com.eleven.studyroom.entity.RoomCategory;
import com.eleven.studyroom.entity.Seat;
import com.eleven.studyroom.entity.TimeSlotDictionary;
import com.eleven.studyroom.exception.BusinessException;
import com.eleven.studyroom.mapper.ReservationMapper;
import com.eleven.studyroom.mapper.RoomCategoryMapper;
import com.eleven.studyroom.mapper.RoomMapper;
import com.eleven.studyroom.mapper.SeatMapper;
import com.eleven.studyroom.service.RoomService;
import com.eleven.studyroom.service.support.ReserveTimeRules;
import com.eleven.studyroom.service.support.RoomVoAssembler;
import com.eleven.studyroom.vo.RoomVO;
import com.eleven.studyroom.vo.SeatMapVO;
import com.eleven.studyroom.vo.SeatVO;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.BeanUtils;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;

import java.time.LocalDate;
import java.util.List;
import java.util.Objects;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;

/**
 * 自习室查询服务实现。
 *
 * <p><b>三个实现要点：</b></p>
 * <ol>
 *   <li><b>分页用插件，不手写 LIMIT</b>：{@code selectPage} 由 {@code PaginationInnerInterceptor}
 *       自动改写为 {@code LIMIT ?,?} 并执行 count，total 才是「满足条件的总条数」而非当前页条数。</li>
 *   <li><b>categoryName 批量派生，不做 N+1</b>：一页 10 条就查 10 次分类表是最常见的性能坑，
 *       这里先收集本页的 categoryId 去重，再一次性 {@code selectByIds}。</li>
 *   <li><b>isNew 在内存里算</b>：不写进 SQL（DATEDIFF 用不上索引且不可移植），
 *       反正只对当前页的 10 条求值，成本可以忽略。</li>
 * </ol>
 */
@Slf4j
@Service
public class RoomServiceImpl implements RoomService {

    @Autowired
    private RoomMapper roomMapper;
    @Autowired
    private RoomCategoryMapper roomCategoryMapper;
    @Autowired
    private SeatMapper seatMapper;
    @Autowired
    private ReservationMapper reservationMapper;
    @Autowired
    private ReserveTimeRules reserveTimeRules;
    @Autowired
    private RoomVoAssembler roomVoAssembler;

    @Override
    public PageResult<RoomVO> page(RoomQuery query) {
        // 注意：Page 的 current 必须 ≥1，normalize 已在 RoomQuery 里保证
        Page<Room> page = new Page<>(query.getPage(), query.getPageSize());

        LambdaQueryWrapper<Room> wrapper = new LambdaQueryWrapper<Room>()
                // 模糊查询：name 为 null 时条件不拼进 SQL（第一个参数是 boolean 开关）
                .like(query.getName() != null, Room::getName, query.getName())
                .eq(query.getCategoryId() != null, Room::getCategoryId, query.getCategoryId());

        // 排序：契约 2.6 只允许 createTime，方向由 order 控制；
        // 追加 id 作为次级排序键，避免 createTime 相同的记录在翻页时重复/漏出
        if (query.isAsc()) {
            wrapper.orderByAsc(Room::getCreateTime).orderByAsc(Room::getId);
        } else {
            wrapper.orderByDesc(Room::getCreateTime).orderByDesc(Room::getId);
        }

        // is_deleted=0 由 @TableLogic 自动追加，无需手写
        Page<Room> result = roomMapper.selectPage(page, wrapper);
        log.debug("[自习室列表] name={} categoryId={} page={} size={} total={}",
                query.getName(), query.getCategoryId(), query.getPage(), query.getPageSize(), result.getTotal());

        return PageResult.of(result.getTotal(),
                roomVoAssembler.toVOList(result.getRecords(), loadCategoryNames(result.getRecords())));
    }

    @Override
    public RoomVO getDetail(Long roomId) {
        // selectById 已被逻辑删除插件改写为 WHERE id=? AND is_deleted=0，
        // 因此「不存在」与「已软删」都会返回 null，统一映射为 2003（契约 C13）
        Room room = roomMapper.selectById(roomId);
        if (room == null) {
            log.debug("[自习室详情] 不存在或已软删 roomId={}", roomId);
            throw BusinessException.of(BizCode.ROOM_NOT_AVAILABLE);
        }
        return roomVoAssembler.toVO(room, loadCategoryName(room.getCategoryId()));
    }

    /**
     * 座位图（契约 C14）。
     *
     * <p><b>为什么用两次单表查询而不是一条 JOIN：</b>座位表和预约表都是一次性取全量，
     * JOIN 反而要在 SQL 里去重（一个座位最多一条有效预约，但历史数据不保证），
     * 而且 {@code seat} 带 {@code @TableLogic}、自定义 JOIN 里它不生效需要手写条件，
     * 容易漏。这里先取座位、再取「该室该日该时段的有效预约 seatId 集合」，
     * 在内存里做 O(1) 命中判断，代码更直白且 SQL 都能走索引（idx_room / idx_room_date）。</p>
     *
     * <p>两个查询都是单表条件查询，按约定留在 Service 层用 Wrapper 完成。</p>
     */
    @Override
    public SeatMapVO getSeatMap(Long roomId, LocalDate reserveDate, Integer timeSlot) {
        // 1) 自习室可预约性：不存在 / 已软删 / 已关闭都归 2003（契约 2.4 明确 2003 适用于座位图）
        Room room = roomMapper.selectById(roomId);
        if (room == null || !Integer.valueOf(1).equals(room.getRoomStatus())) {
            log.debug("[座位图] 自习室不存在/已软删/已关闭 roomId={}", roomId);
            throw BusinessException.of(BizCode.ROOM_NOT_AVAILABLE);
        }

        // 2) 日期 D0~D6 → 2005；3) 时段合法/未开始/落在开放区间 → 2006
        reserveTimeRules.assertDateInWindow(reserveDate);
        TimeSlotDictionary slot = reserveTimeRules.requireBookableSlot(room, reserveDate, timeSlot);

        // 4) 全部未软删座位（is_deleted=0 由 @TableLogic 自动追加）
        //    排序按行、列，保证前端拿到的矩阵顺序稳定；id 兜底避免同坐标重复时翻页抖动
        List<Seat> seats = seatMapper.selectList(new LambdaQueryWrapper<Seat>()
                .eq(Seat::getRoomId, roomId)
                .orderByAsc(Seat::getRow)
                .orderByAsc(Seat::getCol)
                .orderByAsc(Seat::getId));

        // 5) 该时段已被占用的座位 id 集合
        Set<Long> reservedSeatIds = loadReservedSeatIds(roomId, reserveDate, timeSlot);

        List<SeatVO> seatVOs = seats.stream()
                .map(seat -> toSeatVO(seat, reservedSeatIds.contains(seat.getId())))
                .toList();

        SeatMapVO map = new SeatMapVO();
        map.setRoomId(room.getId());
        map.setRoomName(room.getName());
        map.setReserveDate(reserveDate);
        map.setTimeSlot(slot.getCode());
        map.setSlotName(slot.getName());
        map.setStartTime(slot.getStartTime());
        map.setEndTime(slot.getEndTime());
        map.setSeats(seatVOs);

        log.debug("[座位图] roomId={} date={} slot={} seats={} reserved={}",
                roomId, reserveDate, timeSlot, seatVOs.size(), reservedSeatIds.size());
        return map;
    }

    // ==================== 私有工具 ====================

    /** 单个分类名 */
    private String loadCategoryName(Long categoryId) {
        if (categoryId == null) {
            return "";
        }
        RoomCategory category = roomCategoryMapper.selectById(categoryId);
        return category == null ? "" : category.getName();
    }

    /** 批量分类名：id → name */
    private Map<Long, String> loadCategoryNames(List<Room> rooms) {
        Set<Long> categoryIds = rooms.stream()
                .map(Room::getCategoryId)
                .filter(Objects::nonNull)
                .collect(Collectors.toSet());
        if (categoryIds.isEmpty()) {
            return Map.of();
        }
        List<RoomCategory> categories = roomCategoryMapper.selectByIds(categoryIds);
        return categories.stream()
                .collect(Collectors.toMap(RoomCategory::getId, RoomCategory::getName, (a, b) -> a));
    }

    /**
     * 查「该自习室 + 该日期 + 该时段」已被有效占用的座位 id。
     *
     * <p><b>有效占用 = {@code reserve_status IN (0,4)}</b>（待使用 + 已签到）：
     * 已签到的人还坐在那儿，若只认 0，座位图会把正在使用的座位画成「可选」，
     * 用户点下去虽然会被唯一索引挡住（2001），但体验上等于系统在骗人。
     * 该口径必须与生成列 {@code active_key} 的表达式（{@code IN (0,4)}）严格一致。</p>
     *
     * <p>取消/完成/释放的记录生成列已被 DB 置 NULL，本就不占用座位；
     * 这里显式带上条件只是为了让 SQL 能走 {@code idx_room_date}，不必扫全表再过滤。</p>
     *
     * <p>{@code select(Reservation::getSeatId)} 只取一列，避免把整行（含 created 等）拉回来。</p>
     */
    private Set<Long> loadReservedSeatIds(Long roomId, LocalDate reserveDate, Integer timeSlot) {
        List<Reservation> reserved = reservationMapper.selectList(new LambdaQueryWrapper<Reservation>()
                .select(Reservation::getSeatId)
                .eq(Reservation::getRoomId, roomId)
                .eq(Reservation::getReserveDate, reserveDate)
                .eq(Reservation::getTimeSlot, timeSlot)
                .in(Reservation::getReserveStatus,
                        ReservationStatus.PENDING.getCode(), ReservationStatus.CHECKED_IN.getCode()));
        return reserved.stream()
                .map(Reservation::getSeatId)
                .filter(Objects::nonNull)
                .collect(Collectors.toSet());
    }

    /** 座位实体 → VO，并打上可视化状态 */
    private SeatVO toSeatVO(Seat seat, boolean reserved) {
        SeatVO vo = new SeatVO();
        BeanUtils.copyProperties(seat, vo);
        vo.setSeatVisualStatus(reserved ? SeatVO.RESERVED : SeatVO.AVAILABLE);
        return vo;
    }
}
