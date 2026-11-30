package com.eleven.studyroom.service.impl;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.conditions.update.LambdaUpdateWrapper;
import com.eleven.studyroom.common.BizCode;
import com.eleven.studyroom.common.enums.ReservationStatus;
import com.eleven.studyroom.dto.SeatGenerateDTO;
import com.eleven.studyroom.dto.SeatUpdateDTO;
import com.eleven.studyroom.entity.Reservation;
import com.eleven.studyroom.entity.Room;
import com.eleven.studyroom.entity.Seat;
import com.eleven.studyroom.exception.BusinessException;
import com.eleven.studyroom.mapper.ReservationMapper;
import com.eleven.studyroom.mapper.RoomMapper;
import com.eleven.studyroom.mapper.SeatMapper;
import com.eleven.studyroom.security.LoginUser;
import com.eleven.studyroom.service.AdminSeatService;
import com.eleven.studyroom.service.AuditLogService;
import com.eleven.studyroom.vo.SeatGenerateResultVO;
import com.eleven.studyroom.vo.SeatImportResultVO;
import com.eleven.studyroom.vo.SeatVO;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.BeanUtils;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.multipart.MultipartFile;

import java.io.IOException;
import java.nio.ByteBuffer;
import java.nio.charset.CharacterCodingException;
import java.nio.charset.Charset;
import java.nio.charset.CodingErrorAction;
import java.nio.charset.StandardCharsets;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * B 端座位管理实现（契约 B21 ~ B25）。
 *
 * <p><b>本类最核心的一个认知：软删的座位依然占着唯一键。</b>
 * {@code uk_room_seatno(room_id, seat_no)} 不包含 is_deleted，所以「删除座位后重新生成
 * 同编号」一定会撞 1062。解决办法不是删旧插新（历史预约会失去 seat_id 归属），
 * 而是把那一行复活 —— {@link SeatMapper#revive} 是唯一能更新到已删行的入口，
 * 因为 MyBatis-Plus 会给所有自动生成的 UPDATE 追加 {@code AND is_deleted=0}。</p>
 *
 * <p><b>座位数冗余列 total_seats 的维护点</b>：generate / import / delete 三个写操作
 * 结束后都调用 {@link #refreshTotalSeats(Long)} 重新计数，而不是 ±1 增减 ——
 * 增减在并发或补数据场景下会漂移，重算永远对。</p>
 */
@Slf4j
@Service
public class AdminSeatServiceImpl implements AdminSeatService {

    private static final String ACTION_GENERATE_SEATS = "generateSeats";
    private static final String ACTION_IMPORT_SEATS = "importSeats";
    private static final String ACTION_UPDATE_SEAT = "updateSeat";
    private static final String ACTION_DELETE_SEAT = "deleteSeat";
    private static final String TARGET_SEAT = "seat";
    private static final String TARGET_ROOM = "room";

    /** CSV 单次最多行数：超过基本是导错了文件，早失败比写半个库好 */
    private static final int IMPORT_MAX_ROWS = 5000;
    /** 座位编号列宽（字符数），与 DDL varchar(20) 对齐 */
    private static final int SEAT_NO_MAX_LENGTH = 20;
    /** 生成座位的合法行列上限，与 SeatGenerateDTO 的 @Max 保持一致 */
    private static final int MAX_ROW_COL = 200;

    @Autowired
    private RoomMapper roomMapper;
    @Autowired
    private SeatMapper seatMapper;
    @Autowired
    private ReservationMapper reservationMapper;
    @Autowired
    private AuditLogService auditLogService;

    // ==================== B21 座位列表 ====================

    @Override
    public List<SeatVO> listByRoom(Long roomId) {
        // 契约要求同时校验 room.isDeleted=0：自习室软删后座位已被级联软删，
        // 这里先判自习室是为了给出 2003 而不是一个空数组（后者会让前端以为「还没排座位」）
        Room room = roomMapper.selectById(roomId);
        if (room == null) {
            throw BusinessException.of(BizCode.ROOM_NOT_AVAILABLE);
        }
        List<Seat> seats = seatMapper.selectList(new LambdaQueryWrapper<Seat>()
                .eq(Seat::getRoomId, roomId)
                .orderByAsc(Seat::getRow)
                .orderByAsc(Seat::getCol)
                .orderByAsc(Seat::getId));
        return seats.stream().map(this::toVO).toList();
    }

    // ==================== B22 批量生成 ====================

    @Override
    @Transactional(rollbackFor = Exception.class)
    public SeatGenerateResultVO generate(LoginUser operator, Long roomId, SeatGenerateDTO dto, String ip) {
        // 用 FOR UPDATE 拿自习室：两个运营同时点「生成」时串行化，避免它们都判定「编号不存在」后一起插
        Room room = roomMapper.selectByIdForUpdate(roomId);
        if (room == null) {
            throw BusinessException.of(BizCode.ROOM_NOT_AVAILABLE);
        }

        int rows = dto.getRows();
        int cols = dto.getCols();
        int total = rows * cols;
        Set<Integer> skip = toIndexSet(dto.getSkipSeats());
        Set<Integer> lecture = toIndexSet(dto.getLectureArea());
        Set<Integer> entrance = toIndexSet(dto.getEntranceArea());
        String prefix = dto.getPrefix() == null ? "" : dto.getPrefix().trim();

        // 序号补零宽度：40 个座位 → A01；100 个 → A001。至少 2 位，保证 A01 这种常见观感
        int width = Math.max(2, String.valueOf(total).length());

        // 一次取出该自习室全部座位（含已软删），用于判断编号占用情况
        Map<String, Seat> existing = new HashMap<>();
        for (Seat seat : seatMapper.selectAllByRoomIncludeDeleted(roomId)) {
            existing.putIfAbsent(seat.getSeatNo(), seat);
        }

        int inserted = 0;
        int revived = 0;
        int skipped = 0;
        for (int r = 1; r <= rows; r++) {
            for (int c = 1; c <= cols; c++) {
                int index = (r - 1) * cols + c;
                if (skip.contains(index)) {
                    continue;
                }
                String seatNo = prefix + String.format("%0" + width + "d", index);
                if (seatNo.length() > SEAT_NO_MAX_LENGTH) {
                    throw new BusinessException(BizCode.FAIL.getCode(),
                            "生成的座位编号超过 " + SEAT_NO_MAX_LENGTH + " 个字符：" + seatNo, HttpStatus.BAD_REQUEST);
                }
                int landmark = lecture.contains(index) ? 1 : (entrance.contains(index) ? 2 : 0);

                Seat old = existing.get(seatNo);
                if (old == null) {
                    seatMapper.insert(newSeat(roomId, seatNo, r, c, landmark));
                    inserted++;
                } else if (isDeleted(old)) {
                    // 复活：保住原 id，历史预约仍然指向这张物理座位
                    seatMapper.revive(old.getId(), roomId, r, c, landmark);
                    revived++;
                } else {
                    // 已存在且未删除：不覆盖运营手工改过的行列/landmark
                    skipped++;
                }
            }
        }

        refreshTotalSeats(roomId);
        auditLogService.record(operator, ACTION_GENERATE_SEATS, TARGET_ROOM, roomId, room.getName(), ip);
        log.info("[B端生成座位] roomId={} rows={} cols={} prefix={} 新增={} 复活={} 跳过={}",
                roomId, rows, cols, prefix, inserted, revived, skipped);
        return new SeatGenerateResultVO(inserted + revived);
    }

    // ==================== B23 CSV 导入 ====================

    @Override
    @Transactional(rollbackFor = Exception.class)
    public SeatImportResultVO importCsv(LoginUser operator, Long roomId, MultipartFile file, String ip) {
        Room room = roomMapper.selectByIdForUpdate(roomId);
        if (room == null) {
            throw BusinessException.of(BizCode.ROOM_NOT_AVAILABLE);
        }
        if (file == null || file.isEmpty()) {
            throw new BusinessException(BizCode.FAIL.getCode(), "CSV 文件不能为空", HttpStatus.BAD_REQUEST);
        }

        String content = readAsText(file);
        String[] lines = content.split("\\r?\\n");
        if (lines.length > IMPORT_MAX_ROWS + 1) {
            throw new BusinessException(BizCode.FAIL.getCode(),
                    "单次最多导入 " + IMPORT_MAX_ROWS + " 行", HttpStatus.BAD_REQUEST);
        }

        Map<String, Seat> existing = new HashMap<>();
        for (Seat seat : seatMapper.selectAllByRoomIncludeDeleted(roomId)) {
            existing.putIfAbsent(seat.getSeatNo(), seat);
        }

        int imported = 0;
        int failed = 0;
        boolean firstDataLine = true;
        Set<String> seenInFile = new HashSet<>();

        for (String rawLine : lines) {
            String line = rawLine == null ? "" : rawLine.trim();
            if (line.isEmpty()) {
                continue;
            }
            String[] cells = line.split(",", -1);
            // 表头识别：只对第一行有效，避免把某个座位编号恰好叫 seatNo 的行误判（概率极低但成本也极低）
            if (firstDataLine && isHeader(cells)) {
                firstDataLine = false;
                continue;
            }
            firstDataLine = false;

            String seatNo = cleanCell(cells, 0);
            if (!isValidRow(cells, seatNo)) {
                failed++;
                continue;
            }
            int row = Integer.parseInt(cleanCell(cells, 1));
            int col = Integer.parseInt(cleanCell(cells, 2));
            int landmark = cells.length >= 4 && !cleanCell(cells, 3).isEmpty()
                    ? Integer.parseInt(cleanCell(cells, 3)) : 0;
            if (landmark < 0 || landmark > 2 || row > MAX_ROW_COL || col > MAX_ROW_COL) {
                failed++;
                continue;
            }
            // 文件内重复：只能算一次，否则第二个同号会撞唯一键
            if (!seenInFile.add(seatNo)) {
                failed++;
                continue;
            }

            Seat old = existing.get(seatNo);
            try {
                if (old == null) {
                    seatMapper.insert(newSeat(roomId, seatNo, row, col, landmark));
                    imported++;
                } else if (isDeleted(old)) {
                    seatMapper.revive(old.getId(), roomId, row, col, landmark);
                    imported++;
                } else {
                    // 库里已有同号且未删除：不覆盖，计失败，由运营确认后手工处理
                    failed++;
                }
            } catch (DuplicateKeyException ex) {
                // 并发导入/生成的极端情况：唯一键兜底
                log.warn("[B端导入座位] 唯一键冲突 roomId={} seatNo={}", roomId, seatNo);
                failed++;
            }
        }

        if (imported == 0 && failed == 0) {
            throw new BusinessException(BizCode.FAIL.getCode(), "CSV 内容为空或无可解析的数据行", HttpStatus.BAD_REQUEST);
        }

        refreshTotalSeats(roomId);
        auditLogService.record(operator, ACTION_IMPORT_SEATS, TARGET_ROOM, roomId, room.getName(), ip);
        log.info("[B端导入座位] roomId={} 成功={} 失败={}", roomId, imported, failed);
        return new SeatImportResultVO(imported, failed);
    }

    // ==================== B24 编辑 ====================

    @Override
    @Transactional(rollbackFor = Exception.class)
    public SeatVO update(LoginUser operator, Long seatId, SeatUpdateDTO dto, String ip) {
        Seat seat = seatMapper.selectByIdForUpdate(seatId);
        if (seat == null) {
            throw BusinessException.fail("座位不存在");
        }
        String seatNo = dto.getSeatNo().trim();
        if (seatNo.isEmpty()) {
            throw new BusinessException(BizCode.FAIL.getCode(), "座位编号不能为空", HttpStatus.BAD_REQUEST);
        }

        Seat patch = new Seat();
        patch.setId(seatId);
        patch.setSeatNo(seatNo);
        patch.setRow(dto.getRow());
        patch.setCol(dto.getCol());
        patch.setLandmark(dto.getLandmark());
        try {
            seatMapper.updateById(patch);
        } catch (DuplicateKeyException ex) {
            // uk_room_seatno 冲突：同自习室已有同号座位
            throw new BusinessException(BizCode.FAIL.getCode(),
                    "座位编号在该自习室已存在：" + seatNo, HttpStatus.BAD_REQUEST);
        }

        auditLogService.record(operator, ACTION_UPDATE_SEAT, TARGET_SEAT, seatId, seatNo, ip);
        log.info("[B端编辑座位] id={} seatNo={} row={} col={} landmark={}",
                seatId, seatNo, dto.getRow(), dto.getCol(), dto.getLandmark());

        Seat updated = seatMapper.selectById(seatId);
        return toVO(updated);
    }

    // ==================== B25 软删除 ====================

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void delete(LoginUser operator, Long seatId, String ip) {
        // 1) 加排他行锁（当前读），并发删除同一座位会在此排队
        Seat seat = seatMapper.selectByIdForUpdate(seatId);
        if (seat == null) {
            throw BusinessException.fail("座位不存在");
        }

        // 2) 存在有效占用（待使用 0 或已签到 4）则禁止删除（契约 4004）。
        //    含已签到：人还在座位上，删座位会让签到记录失去座位关联
        long activeCount = reservationMapper.selectCount(new LambdaQueryWrapper<Reservation>()
                .eq(Reservation::getSeatId, seatId)
                .in(Reservation::getReserveStatus,
                        ReservationStatus.PENDING.getCode(), ReservationStatus.CHECKED_IN.getCode()));
        if (activeCount > 0) {
            log.info("[B端删除座位] 拒绝：存在 {} 条未完成预约 seatId={}", activeCount, seatId);
            throw BusinessException.of(BizCode.SEAT_HAS_ACTIVE_RESERVATION);
        }

        // 3) 软删（@TableLogic → UPDATE seat SET is_deleted=1 WHERE id=? AND is_deleted=0）
        int rows = seatMapper.deleteById(seatId);
        if (rows == 0) {
            throw BusinessException.fail("座位删除失败，请重试");
        }

        // 4) 刷新所属自习室座位数
        refreshTotalSeats(seat.getRoomId());

        auditLogService.record(operator, ACTION_DELETE_SEAT, TARGET_SEAT, seatId, seat.getSeatNo(), ip);
        log.info("[B端删除座位] 成功 id={} seatNo={} roomId={}", seatId, seat.getSeatNo(), seat.getRoomId());
    }

    // ==================== 私有工具 ====================

    /**
     * 按真实未删座位数重算 total_seats。
     *
     * <p>用重算而非 ±1：generate/import 可能复活座位、可能跳过已存在的，
     * 加减法需要精确知道每种分支的实际影响，很容易漏；一次 COUNT 更贵但绝不会错。</p>
     */
    private void refreshTotalSeats(Long roomId) {
        long count = seatMapper.selectCount(new LambdaQueryWrapper<Seat>().eq(Seat::getRoomId, roomId));
        // 注意：这里的 Wrapper 更新会自动带 is_deleted=0；自习室已删时影响 0 行，属预期
        roomMapper.update(null, new LambdaUpdateWrapper<Room>()
                .set(Room::getTotalSeats, (int) count)
                .eq(Room::getId, roomId));
    }

    private Seat newSeat(Long roomId, String seatNo, int row, int col, int landmark) {
        Seat seat = new Seat();
        seat.setRoomId(roomId);
        seat.setSeatNo(seatNo);
        seat.setRow(row);
        seat.setCol(col);
        seat.setLandmark(landmark);
        seat.setIsDeleted(0);
        return seat;
    }

    private SeatVO toVO(Seat seat) {
        SeatVO vo = new SeatVO();
        BeanUtils.copyProperties(seat, vo);
        // B21 不返回可视化状态（那是 C14 座位图的字段），显式置 null 表明「后台无此概念」
        vo.setSeatVisualStatus(null);
        return vo;
    }

    private static boolean isDeleted(Seat seat) {
        return seat.getIsDeleted() != null && seat.getIsDeleted() == 1;
    }

    private static Set<Integer> toIndexSet(List<Integer> list) {
        return list == null ? Set.of() : new HashSet<>(list);
    }

    /**
     * 读取上传文件文本。
     *
     * <p><b>为什么先尝试 UTF-8 再退回 GBK：</b>Windows 上的 Excel「另存为 CSV」默认是
     * GBK（简体中文环境），而 macOS/在线表格导出是 UTF-8。用 UTF-8 严格解码
     * （遇到非法字节直接抛异常）可以可靠区分两者，而不是靠 BOM —— 很多导出工具不写 BOM。</p>
     */
    private static String readAsText(MultipartFile file) {
        byte[] bytes;
        try {
            bytes = file.getBytes();
        } catch (IOException e) {
            throw new BusinessException(BizCode.FAIL.getCode(), "文件读取失败", HttpStatus.BAD_REQUEST);
        }
        // UTF-8 BOM 必须剥掉，否则第一行第一个字段会带上 \uFEFF，座位编号永远匹配不上
        if (bytes.length >= 3 && (bytes[0] & 0xFF) == 0xEF
                && (bytes[1] & 0xFF) == 0xBB && (bytes[2] & 0xFF) == 0xBF) {
            return new String(bytes, 3, bytes.length - 3, StandardCharsets.UTF_8);
        }
        try {
            return StandardCharsets.UTF_8.newDecoder()
                    .onMalformedInput(CodingErrorAction.REPORT)
                    .onUnmappableCharacter(CodingErrorAction.REPORT)
                    .decode(ByteBuffer.wrap(bytes))
                    .toString();
        } catch (CharacterCodingException e) {
            log.debug("[B端导入座位] 非 UTF-8 编码，按 GBK 重试");
            return new String(bytes, Charset.forName("GBK"));
        }
    }

    private static boolean isHeader(String[] cells) {
        if (cells.length == 0) {
            return false;
        }
        String first = cleanCell(cells, 0).toLowerCase();
        return "seatno".equals(first) || "seat_no".equals(first)
                || "编号".equals(first) || "座位编号".equals(first);
    }

    private static String cleanCell(String[] cells, int index) {
        if (index >= cells.length || cells[index] == null) {
            return "";
        }
        String cell = cells[index].trim();
        // 去掉 Excel 导出常见的包裹引号
        if (cell.length() >= 2 && cell.charAt(0) == '"' && cell.charAt(cell.length() - 1) == '"') {
            cell = cell.substring(1, cell.length() - 1).trim();
        }
        return cell;
    }

    /** 行列必须是正整数；编号非空且不超长。landmark 在调用处单独校验范围 */
    private static boolean isValidRow(String[] cells, String seatNo) {
        if (seatNo.isEmpty() || seatNo.length() > SEAT_NO_MAX_LENGTH) {
            return false;
        }
        if (cells.length < 3) {
            return false;
        }
        try {
            int row = Integer.parseInt(cleanCell(cells, 1));
            int col = Integer.parseInt(cleanCell(cells, 2));
            return row >= 1 && col >= 1;
        } catch (NumberFormatException e) {
            return false;
        }
    }
}
