package com.eleven.studyroom.service;

import com.eleven.studyroom.dto.SeatGenerateDTO;
import com.eleven.studyroom.dto.SeatUpdateDTO;
import com.eleven.studyroom.security.LoginUser;
import com.eleven.studyroom.vo.SeatGenerateResultVO;
import com.eleven.studyroom.vo.SeatImportResultVO;
import com.eleven.studyroom.vo.SeatVO;
import org.springframework.web.multipart.MultipartFile;

import java.util.List;

/**
 * B 端座位管理（契约 B21 ~ B25）。
 *
 * <p><b>一条贯穿全类的约束：{@code uk_room_seatno(room_id, seat_no)} 不含 is_deleted。</b>
 * 也就是说被软删的座位仍然占着编号，重新生成/导入同编号会撞唯一键。
 * 因此本类统一采用「先看到已删行 → 再复活它」的策略（见 {@code SeatMapper.revive}），
 * 而不是「删了再插」—— 后者会让历史预约的 seat_id 指向不存在的记录。</p>
 */
public interface AdminSeatService {

    /**
     * 座位列表（B21，非分页）。
     *
     * <p>按 row/col/id 排序，保证前端矩阵渲染稳定。只返回未软删的座位。</p>
     *
     * @throws com.eleven.studyroom.exception.BusinessException 2003 自习室不存在或已删除
     */
    List<SeatVO> listByRoom(Long roomId);

    /**
     * 批量生成座位（B22）。
     *
     * <p>编号规则 {@code prefix + 两位以上序号}，序号 {@code (row-1)*cols+col}。
     * 已存在且未删除的编号跳过，已软删的编号复活，其余插入。</p>
     *
     * @return 实际落库数量（新增 + 复活）
     * @throws com.eleven.studyroom.exception.BusinessException 2003 自习室不存在
     */
    SeatGenerateResultVO generate(LoginUser operator, Long roomId, SeatGenerateDTO dto, String ip);

    /**
     * CSV 导入座位（B23）。
     *
     * <p>每行格式 {@code 座位编号,行,列[,landmark]}；表头行自动识别并跳过。
     * 单行非法只计入 failed，不影响其余行入库。</p>
     *
     * @throws com.eleven.studyroom.exception.BusinessException 400 文件为空 / 无法解析
     */
    SeatImportResultVO importCsv(LoginUser operator, Long roomId, MultipartFile file, String ip);

    /**
     * 编辑座位（B24）。只允许改 seatNo / row / col / landmark，seatId 不可变。
     *
     * @throws com.eleven.studyroom.exception.BusinessException code=0 座位不存在；
     *         400 新编号与该自习室其他座位冲突
     */
    SeatVO update(LoginUser operator, Long seatId, SeatUpdateDTO dto, String ip);

    /**
     * 软删除座位（B25，重点）。
     *
     * <p>事务内 {@code SELECT ... FOR UPDATE} 加行锁，存在 {@code reserveStatus=0}
     * 的预约则 4004；通过后置 is_deleted=1 并刷新所属自习室的座位数。</p>
     *
     * @throws com.eleven.studyroom.exception.BusinessException code=0 座位不存在；4004 存在未完成预约
     */
    void delete(LoginUser operator, Long seatId, String ip);
}
