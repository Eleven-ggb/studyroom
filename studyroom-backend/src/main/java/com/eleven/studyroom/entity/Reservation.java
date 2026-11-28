package com.eleven.studyroom.entity;

import com.baomidou.mybatisplus.annotation.FieldStrategy;
import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableField;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

import java.time.LocalDate;
import java.time.LocalDateTime;

/**
 * 预约 reservation（核心表：双 STORED 生成列唯一索引防超卖）。
 *
 * <p><b>1. 生成列绝不能进 SQL 的 SET/VALUES：</b>
 * {@code active_key}、{@code user_active_key} 是 MySQL STORED 生成列，
 * 由 DB 按 reserve_status/seat_id/user_id/reserve_date/time_slot 自动计算。
 * 一旦出现在 INSERT 或 UPDATE 中，MySQL 直接报 <b>ERROR 3105</b>（The value specified for
 * generated column is not allowed）。因此这里用
 * {@code insertStrategy/updateStrategy = NEVER} 双保险把它从写入语句里彻底排除，
 * 同时 {@code select = false} 避免无谓地把生成列读回来。</p>
 *
 * <p><b>2. 关于乐观锁：</b>本表<b>没有 version 列</b>（DDL 里 search 不到 version，
 * 只有 user/admin 的 token_version，那是 JWT 吊销版本号）。
 * 并发正确性由「数据库唯一索引 + CAS UPDATE」保证：
 * {@code UPDATE reservation SET reserve_status=2 WHERE id=? AND user_id=? AND reserve_status=0}，
 * 判定 affectedRows。硬加 @Version 会生成不存在的列导致 SQL 报错，故不加。</p>
 *
 * <p><b>3. 唯一键冲突映射（契约 2.8）：</b>捕获 1062 后，
 * 命中 uk_user_active → 2004；命中 uk_active → 2001；两索引同时冲突只报 2004。</p>
 */
@Data
@TableName("reservation")
public class Reservation {

    /** 预约 id */
    @TableId(type = IdType.AUTO)
    private Long id;

    /** 用户 id（身份来源取 JWT uid，不取请求参数） */
    private Long userId;

    /** 自习室 id（提交时须与 seat.room_id 一致，否则 HTTP 400） */
    private Long roomId;

    /** 座位 id（唯一键以此为准，无 seat_no 冗余字段） */
    private Long seatId;

    /** 预约自然日 */
    private LocalDate reserveDate;

    /** 时段编码 1/2/3 */
    private Integer timeSlot;

    /** 0 待使用 / 1 已完成 / 2 已取消 / 3 已释放 */
    private Integer reserveStatus;

    /** 结单时刻（普通字段，非生成列）；仅 reserve_status=1 有值 */
    private LocalDateTime settleTime;

    /** 创建时间 */
    private LocalDateTime createTime;

    /**
     * 生成列 active_key：seatId_reserveDate_timeSlot，仅 reserve_status=0 时非 NULL。
     * 唯一索引 uk_active 由此保证「一座位一时段仅一个有效预约」。
     * 只读，永不写。
     */
    @TableField(value = "active_key", insertStrategy = FieldStrategy.NEVER,
            updateStrategy = FieldStrategy.NEVER, select = false)
    private String activeKey;

    /**
     * 生成列 user_active_key：userId_reserveDate_timeSlot，仅 reserve_status=0 时非 NULL。
     * 唯一索引 uk_user_active 由此保证「一用户一天一时段仅一个有效预约」。
     * 只读，永不写。
     */
    @TableField(value = "user_active_key", insertStrategy = FieldStrategy.NEVER,
            updateStrategy = FieldStrategy.NEVER, select = false)
    private String userActiveKey;
}
