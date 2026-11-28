package com.eleven.studyroom.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableField;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableLogic;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

/**
 * 座位 seat。
 *
 * <p><b>注意 row / col 两个字段：</b>ROW 是 MySQL 8.0 保留字，
 * 直接拼进 SQL（{@code SELECT row, col FROM seat}）会语法报错，
 * 因此 {@code @TableField} 的值必须带反引号 `` `row` `` / `` `col` ``，
 * MyBatis-Plus 生成所有 SQL（含 LambdaQueryWrapper）时都会带上引号。</p>
 */
@Data
@TableName("seat")
public class Seat {

    /** 座位 id（即 seatId，提交预约的唯一合法来源） */
    @TableId(type = IdType.AUTO)
    private Long id;

    /** 所属自习室 id【逻辑外键 → room.id】 */
    private Long roomId;

    /** 座位编号，如 A01（uk_room_seatno: room_id + seat_no） */
    private String seatNo;

    /** 行（保留字，必须加反引号） */
    @TableField("`row`")
    private Integer row;

    /** 列（与 row 成对使用，统一加反引号避免踩坑） */
    @TableField("`col`")
    private Integer col;

    /** 1 靠讲台 / 2 靠入口 / 0 无；无数据不展示 */
    private Integer landmark;

    /** 逻辑删除：0 正常 / 1 软删除 */
    @TableLogic
    private Integer isDeleted;
}
